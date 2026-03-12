package com.jlcs.jxcamerasample.ui.fragment

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaPlayer
import android.net.Network
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.lifecycle.lifecycleScope
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.enums.WorkMode
import cn.com.jeilintech.sdk.listener.JxCameraConnectListener
import cn.com.jeilintech.sdk.listener.JxNetworkStateListener
import cn.com.jeilintech.sdk.manager.network.model.NetworkInfo
import cn.com.jeilintech.sdk.manager.network.model.TransportType
import cn.com.jeilintech.sdk.manager.result.BatteryLevel
import cn.com.jeilintech.sdk.widget.MjpegView
import cn.com.jeilintech.sdk.widget.MjpegViewError
import cn.com.jeilintech.sdk.widget.MjpegViewStateListener
import com.alibaba.fastjson2.JSON
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.PermissionLists
import com.hjq.toast.Toaster
import com.jlcs.jxcamerasample.R
import com.jlcs.jxcamerasample.app.AppConstants
import com.jlcs.jxcamerasample.databinding.FragmentCameraHomeBinding
import com.jlcs.jxcamerasample.ui.AppActivity
import com.jlcs.jxcamerasample.ui.CameraActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

class CameraHomeFragment :
    AppFragment<AppActivity>(),
    JxNetworkStateListener {

    private val TAG: String = javaClass.simpleName

    private val networkPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        mutableListOf(
            PermissionLists.getAccessFineLocationPermission(),
            PermissionLists.getAccessCoarseLocationPermission(),
            PermissionLists.getNearbyWifiDevicesPermission()
        )
    } else {
        mutableListOf(
            PermissionLists.getAccessFineLocationPermission(),
            PermissionLists.getAccessCoarseLocationPermission()
        )
    }

    private var _binding: FragmentCameraHomeBinding? = null
    private val binding get() = _binding!!

    private var isAppInForeground = false

    private var shutter = 0

    // -1 异常 0默认/停止 1开始 2..播放中
    private var mjpegStatus = 0

    private var mjpegDrawRect: Rect? = null
    private var mjpegFrameW: Int = 0
    private var mjpegFrameH: Int = 0

    private val photoPlayer by lazy {
        MediaPlayer.create(requireActivity(), R.raw.photo_sound)
    }
    private val videoSound by lazy {
        MediaPlayer.create(requireActivity(), R.raw.video_sound)
    }
    private var isSocketConnected = false

    private var ssid: String? = null

    companion object Companion {
        fun newInstance(ssid: String?): CameraHomeFragment {
            return CameraHomeFragment().apply {
                arguments = Bundle().apply {
                    putString("ssid", ssid)
                }
            }
        }
    }

    override fun getLayoutView(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): View? {
        _binding = FragmentCameraHomeBinding.inflate(inflater, container, false)
        return _binding?.root
    }

    override fun initView() {
        ssid = arguments?.getString("ssid")
        ssid ?: return
        isAppInForeground = true

        binding.wifiConnectBtn.setOnClickListener {
            run {
                val intent = Intent(Settings.ACTION_WIFI_SETTINGS)
                startActivity(intent)
            }
        }

        binding.remotePhotoIv.setOnClickListener {
            run {
                switchWorkMode(WorkMode.PhotoCapture)
            }
        }

        binding.remoteVideoIv.setOnClickListener {
            run {
                switchWorkMode(WorkMode.VideoCapture)
            }
        }


        binding.remoteRecordIv.setOnClickListener {
            run {
                var activity = requireActivity() as CameraActivity
                activity.bottomNavigationEnabled(false)

                    stopStream()
                    if (currentWorkMode == WorkMode.PhotoCapture) {
                        shutter = 1
                        photoPlayer.start()
                    }
                    if (currentWorkMode == WorkMode.VideoCapture) {
                        shutter = if (shutter == 0) {
                            1
                        } else {
                            0
                        }
                        videoSound.start()
                    }
                    recordStatus = 1
                    updateControlButton()
                    lifecycleScope.launch(Dispatchers.IO) {
                        val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
                        val shutterResult = httpCommunicator?.setShutter(shutter)
                        shutterResult?.onSuccess { shutterResult ->
                            withContext(Dispatchers.Main) {
                                if (shutterResult.result == 0) {
                                    if (currentWorkMode == WorkMode.VideoCapture) {
                                        if (shutter == 1) {
                                            recordSeconds = 0
                                            startRecordTimer()
                                        } else {
                                            activity.bottomNavigationEnabled(true)
                                            stopRecordTimer()
                                        }
                                    } else {
                                        activity.bottomNavigationEnabled(true)
                                        shutter = 0
                                        recordStatus = 0
                                    }
                                } else {
                                    activity.bottomNavigationEnabled(true)
                                    var message = shutterResult.caption ?: shutterResult.msg
                                    if (message == null) {
                                        message = if (currentWorkMode == WorkMode.PhotoCapture) {
                                            "拍照失败，请检查SD卡"
                                        } else {
                                            "录制失败，请检查SD卡"
                                        }
                                    }
                                    Toaster.show(message)
                                    if (currentWorkMode == WorkMode.PhotoCapture) {
                                        shutter = 0
                                        recordStatus = 0
                                    } else {
                                        if (shutter == 1) {
                                            shutter = 0
                                            recordStatus = 0
                                        } else {
                                            stopRecordTimer()
                                        }
                                    }
                                }
                                startStream(currentWorkMode, true)
                            }
                        }?.onFailure {
                            withContext(Dispatchers.Main) {
                                recordStatus = 0
                                startStream(currentWorkMode, true)
                                activity.bottomNavigationEnabled(true)
                            }
                        }
                    }
            }
        }

        val workMode = AppConstants.workMode
        if (workMode != null && (workMode == WorkMode.PhotoCapture || workMode == WorkMode.VideoCapture)) {
            currentWorkMode = workMode
        }
    }

    private fun switchWorkMode(workMode: WorkMode) {
        stopStream()
        startStream(workMode)
    }

    override fun initData() {
        binding.mjpegview.isAdjustHeight = true
        binding.mjpegview.setMode(MjpegView.MODE_FIT_WIDTH)
//        binding.mjpegview.setUrl(JxCameraSDK.getInstance().getMjpegUrl())
        binding.mjpegview.setRecycleBitmap(true)
        binding.mjpegview.setStateChangeListener(object : MjpegViewStateListener {
            override fun onStreamDownloadStart() {
                Log.d(TAG, "StateChangeListener onStreamDownloadStart")
                mjpegStatus = 1
            }

            override fun onStreamDownloadStop() {
                Log.d(TAG, "StateChangeListener onStreamDownloadStop")
                mjpegStatus = 0
                post {
                    updateControlButton()
                }
            }

            override fun onServerConnected() {
                Log.d(TAG, "StateChangeListener onServerConnected")
                mjpegStatus = 2
                postDelayed({
                    if (isAppInForeground) {
                        updateControlButton()
                    }
                }, 500)
            }

            override fun onMeasurementChanged(rect: Rect) {
                Log.d(TAG, "StateChangeListener onMeasurementChanged")
                mjpegStatus = 3
                mjpegDrawRect = Rect(rect)
                post {
                    updateControlButton()
                }
            }

            override fun onNewFrame(image: Bitmap) {
//                Log.d(TAG, "StateChangeListener onNewFrame")
                mjpegStatus = 4
                mjpegFrameW = image.width
                mjpegFrameH = image.height
//                runOnUiThread {
//                    updateControlButton()
//                }
            }

            override fun onError(error: MjpegViewError) {
                Log.d(TAG, "StateChangeListener onError errorCode = " + error.errorCode.toString())
                mjpegStatus = -1
//                runOnUiThread {
//                    updateControlButton()
//                }
            }
        })

        JxCameraSDK.getInstance().setCameraConnectListener(object : JxCameraConnectListener {
            override fun onCameraConnected() {
                Log.d(TAG, "Socket Connected to server")
                isSocketConnected = true
//                socketUtil?.send("1111112222223333333")
            }

            override fun onCameraMessage(message: String) {
                if (message != null && message.isNotEmpty()) {
                    val parseObject = JSON.parseObject(message)
                    val eventFlag = parseObject.contains("Event")
                    if (eventFlag) {
                        var value = parseObject.getIntValue("Event")
                        when (value) {
                            1 -> {
                                if (shutter == 1) {
                                    shutter = 0
                                }
                                post {
                                    stopRecordTimer()
                                }
                            }

                            2 -> {
                                post {}
                            }

                            3 -> {
                                post {}
                            }

                            4 -> {
                                post {
                                    if (mjpegStatus == -1) {
                                        removeCallbacks(reStartPreviewRunnable)
                                        post(reStartPreviewRunnable)
                                    }
                                }
                            }

                            5 -> {
                                post {}
                            }

                            6 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(), "Device no power", Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            7 -> {
                                post {}
                            }

                            10 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(), "SD Card error", Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            11 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(), "SD Card full", Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            12 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(), "SD Card inserted", Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            13 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(), "SD Card Remove", Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            15 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(), "SD Card red fail", Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            16 -> {
                                post {
                                    Toast.makeText(
                                        requireActivity(),
                                        "SD Card write protect",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            17 -> {
                            }
                        }
                    }
                }
            }

            override fun onCameraConnectError(errorMessage: String) {
                Log.d(TAG, "Socket Connection failed: $errorMessage")
                isSocketConnected = false
            }

            override fun onDisconnected(errorMessage: String) {
                Log.d(TAG, "Socket Disconnected: $errorMessage")
                isSocketConnected = false
            }
        })
//        socketUtil?.setWifiConnected(true)
//        socketUtil?.connect()
        checkAndRequestWifiPermission()
    }

    private var isFirst = true
    private var isSetDateTime = false
    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume：显示")
        isAppInForeground = true
        JxCameraSDK.getInstance().getJxNetworkManager().getNetworkInfo(this)
    }

    fun initAppState() {
        binding.mjpegview.visibility = View.VISIBLE
        binding.noCameraTv.visibility = View.GONE
        binding.progressbar.visibility = View.GONE
        startStream(currentWorkMode)
        requestRecordStatus()
        if (isFirst) {
            startStatusLoopJob()
        }

        isFirst = false
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "onPause：隐藏或切走")
        isAppInForeground = false
        stopStream()

        if (currentWorkMode == WorkMode.VideoCapture && recordStatus >= 1) {
            lifecycleScope.launch(Dispatchers.IO) {
                val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
                httpCommunicator?.setShutter(0)
            }
            stopRecordTimer()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        stopStatusLoopJob()
        Log.d(TAG, "onDestroy")
        JxCameraSDK.getInstance().getJxNetworkManager().removeNetworkStateListener(this)
        Log.d(TAG, "Before calling socketUtil?.close()")
        JxCameraSDK.getInstance().closeCamera()
        Log.d(TAG, "After calling socketUtil?.close()")
    }

    private fun checkAndRequestWifiPermission() {
        if (!XXPermissions.isGrantedPermissions(requireActivity(), networkPermissions)) {
            XXPermissions.with(requireActivity()).permissions(networkPermissions)
                .request { grantedList, deniedList ->
                    if (deniedList.isEmpty()) {
                        checkNetworkAndUpdateState()
                    }
                }
        } else {
            checkNetworkAndUpdateState()
        }
    }

    private fun checkNetworkAndUpdateState() {
        JxCameraSDK.getInstance().getJxNetworkManager().addNetworkStateListener(this)
    }

    fun updateControlButton() {
        if (mjpegStatus > 1) {
            if (binding.mjpegview.isGone) {
                binding.mjpegview.visibility = View.VISIBLE
            }
            binding.remoteRecordIv.isEnabled = true
            binding.remoteRecordIv.imageTintList = null
            if (recordStatus >= 1) {

                binding.remotePhotoIv.isEnabled = false
                binding.remotePhotoIv.imageTintList =
                    ContextCompat.getColorStateList(requireActivity(), R.color.gray)
                binding.remoteVideoIv.isEnabled = false
                binding.remoteVideoIv.imageTintList =
                    ContextCompat.getColorStateList(requireActivity(), R.color.gray)
            } else {

                binding.remotePhotoIv.isEnabled = true
                binding.remoteVideoIv.isEnabled = true

                if (currentWorkMode == WorkMode.VideoCapture) {
                    binding.remotePhotoIv.imageTintList =
                        ContextCompat.getColorStateList(requireActivity(), R.color.gray)
                    binding.remoteVideoIv.imageTintList = null
                } else {
                    binding.remotePhotoIv.imageTintList = null
                    binding.remoteVideoIv.imageTintList =
                        ContextCompat.getColorStateList(requireActivity(), R.color.gray)
                }
            }
        } else {
            binding.remoteRecordIv.isEnabled = false
            binding.remoteRecordIv.imageTintList =
                ContextCompat.getColorStateList(
                    requireActivity(),
                    R.color.common_transparent_color
                )
            if (currentWorkMode == WorkMode.PhotoCapture) {
                binding.remotePhotoIv.isEnabled = false
                binding.remotePhotoIv.imageTintList =
                    ContextCompat.getColorStateList(requireActivity(), R.color.gray)
            }
            if (currentWorkMode == WorkMode.VideoCapture) {
                binding.remoteVideoIv.isEnabled = false
                binding.remoteVideoIv.imageTintList =
                    ContextCompat.getColorStateList(requireActivity(), R.color.gray)
            }
        }
    }

    // 0 停止/默认 1准备 2开始 3录制中
    private var recordStatus = 0
    private var recordSeconds = 0
    private val recordRunnable = object : Runnable {
        override fun run() {
            recordStatus = 3
            recordSeconds++
            val minutes = recordSeconds / 60
            val remainingSeconds = recordSeconds % 60
            val formattedTime = String.format("%02d:%02d", minutes, remainingSeconds)
            binding.recordTimeTv.text = formattedTime
            postDelayed(this, 1000) // 每秒执行一次
        }
    }

    private fun startRecordTimer() {
        removeCallbacks(recordRunnable)
        shutter = 1
        recordStatus = 2
        binding.recordTimeTv.visibility = View.VISIBLE
        post(recordRunnable)
    }

    private fun stopRecordTimer() {
        if (recordStatus >= 1) {
            removeCallbacks(recordRunnable)
            shutter = 0
            recordStatus = 0
            binding.recordTimeTv.visibility = View.GONE
        }
    }

    private fun requestRecordStatus() {
        lifecycleScope.launch(Dispatchers.IO) {
            val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
            val recordStatus = httpCommunicator?.getRecordingStatus()
            recordStatus?.onSuccess { recordStatus ->
                withContext(Dispatchers.Main) {
                    if (recordStatus.result == 0) {
                        if (recordStatus.aviRecording == 1 || recordStatus.mp4Recording == 1) {
                            recordSeconds = recordStatus.time / 1000
                            startRecordTimer()
                        }
                    }
                }
            }
        }
    }

    private val reStartPreviewRunnable = Runnable {
        if (recordStatus >= 2) {
            if (currentWorkMode == WorkMode.VideoCapture) {
                stopRecordTimer()
            }
        }
        if (isAppInForeground) {
            startStream(currentWorkMode, true)
        }
    }

    private var statusLoopJob: Job? = null
    private var isUpdateTime = false
    private fun startStatusLoopJob() {
        statusLoopJob?.cancel()

        statusLoopJob = lifecycleScope.launch(Dispatchers.IO) {
            delay(3000)

            val loopInterval = 1500L // 越小调度越及时

            val now = System.currentTimeMillis()

            var nextWifiTime = now + 0L
            var nextBatteryTime = now + 2000L
            var nextAliveTime = now + 4000L
            var nextUpdateTime = now + 6000L

            val wifiInterval = 5000L
            val batteryInterval = 12000L
            val aliveInterval = 22000L

            while (isActive) {
                if (currentNetwork == null) {
                    Log.d(TAG, "没有网络")
                    delay(loopInterval)
                    continue
                }
                val currentTime = System.currentTimeMillis()

                val jitter = (500L..1000L).random()

                if (currentTime >= nextBatteryTime && isAppInForeground) {
                    try {
                        requestBatteryStatus()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    nextBatteryTime = currentTime + batteryInterval + jitter
                    delay(jitter)
                }

                if (currentTime >= nextAliveTime) {
                    try {
                        requestAliveAck()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    nextAliveTime = currentTime + aliveInterval + jitter
                }

                if (currentTime > nextUpdateTime) {
                    if (!isUpdateTime) {
                        try {
                            isUpdateTime = true
                            updateDataTimeYYMMDDhhmm()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                delay(loopInterval)
            }
        }
    }

    private fun stopStatusLoopJob() {
        statusLoopJob?.cancel()
        statusLoopJob = null
    }

    private suspend fun requestBatteryStatus() {
        val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
        val batteryStatus = httpCommunicator?.getBatteryStatus()
        batteryStatus?.onSuccess { batteryStatus ->
            if (batteryStatus.result == 0) {
                withContext(Dispatchers.Main) {
                    binding.barBatteryLl.visibility = View.VISIBLE
                    var level = batteryStatus.level
                    level?.let {
                        binding.chargeingIv.visibility = if (it >= BatteryLevel.CHARGING_FLAG) {
                            level = it - 128
                            View.VISIBLE
                        } else {
                            View.INVISIBLE
                        }
                        val chargeImageId = when (level) {
                            1 -> R.drawable.icon_battery_state_1
                            2 -> R.drawable.icon_battery_state_2
                            3 -> R.drawable.icon_battery_state_3
                            else -> R.drawable.icon_battery_state_0
                        }
                        binding.batteryLevelIv.setImageResource(chargeImageId)
                    }
                }
            }
        }
    }

    private suspend fun requestAliveAck() {
        val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
        httpCommunicator?.aliveAck()
    }

    private val MAX_RECONNECT_ATTEMPTS: Int = 3 // 最大重连次数
    private var reconnectAttempts = 0
    private var currentWorkMode = WorkMode.PhotoCapture
    private fun startStream(workMode: WorkMode, isRecord: Boolean = false) {
        if (isRecord) {
            binding.mjpegview.startStream(workMode)
            return
        }
        reconnectAttempts = 0
        startStreamIng(workMode)
    }

    private fun startStreamIng(workMode: WorkMode) {
        val appWorkMode = AppConstants.workMode
        if (appWorkMode != null && appWorkMode == workMode) {
            if (!isAppInForeground || !isAdded || view == null) {
                return
            }
            if (workMode == WorkMode.VideoCapture) {
                binding.remotePhotoIv.imageTintList =
                    ContextCompat.getColorStateList(requireActivity(), R.color.gray)
                binding.remoteVideoIv.imageTintList = null
            } else {
                binding.remotePhotoIv.imageTintList = null
                binding.remoteVideoIv.imageTintList =
                    ContextCompat.getColorStateList(requireActivity(), R.color.gray)
            }
            binding.mjpegview.startStream(workMode)
            return
        } else {
            lifecycleScope.launch(Dispatchers.IO) {
                val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
                val result = httpCommunicator?.setWorkMode(workMode.name)
                result?.onSuccess { result ->
                    if (result.result == 0) {
                        currentWorkMode = workMode
                        AppConstants.workMode = workMode

                        withContext(Dispatchers.Main) {
                            // 检查 Fragment 是否仍然活跃
                            if (!isAppInForeground || !isAdded || view == null) {
                                return@withContext
                            }
                            if (workMode == WorkMode.VideoCapture) {
                                binding.remotePhotoIv.imageTintList =
                                    ContextCompat.getColorStateList(
                                        requireActivity(),
                                        R.color.gray
                                    )
                                binding.remoteVideoIv.imageTintList = null
                            } else {
                                binding.remotePhotoIv.imageTintList = null
                                binding.remoteVideoIv.imageTintList =
                                    ContextCompat.getColorStateList(
                                        requireActivity(),
                                        R.color.gray
                                    )
                            }
                            binding.mjpegview.startStream(workMode)
                        }
//                }
                    } else {
                        if (reconnectAttempts <= MAX_RECONNECT_ATTEMPTS) {
                            postDelayed({
                                startStreamIng(workMode)
                                reconnectAttempts++
                            }, 2000)
                        }
                    }
                }?.onFailure {
                    Log.e(TAG, "setWorkMode failed: ${it.message}")
                    if (reconnectAttempts <= MAX_RECONNECT_ATTEMPTS) {
                        postDelayed({
                            startStreamIng(workMode)
                            reconnectAttempts++
                        }, 2000)
                    }
                }
            }
        }
    }

    private fun stopStream() {
        if (mjpegStatus != 0) {
            binding.mjpegview.stopStream()
        }
    }

    private fun updateDataTimeYYMMDDhhmm() {
        lifecycleScope.launch(Dispatchers.IO) {
            val httpCommunicator = JxCameraSDK.getInstance().getDeviceCommunicator()
            httpCommunicator?.setTimeDate(Date())
        }
    }

    private var currentNetwork: Network? = null
    private val IP_PREFIX = "192.168.1"

    override fun onNetworkConnected(
        network: Network,
        networkInfo: NetworkInfo
    ) {
        Log.d(TAG, "onNetworkConnected: $network, networkInfo:${networkInfo.ipAddress}")
        networkConnected(network, networkInfo)
    }

    override fun onNetworkDisconnected(network: Network) {
        Log.d(TAG, "onNetworkDisconnected: $network")
        if (currentNetwork == network) {
            networkDisconnected()
        }
    }

    override fun onNetworkInfo(network: Network?, networkInfo: NetworkInfo?) {
        Log.d(TAG, "onNetworkInfo: $network, networkInfo:${networkInfo?.ipAddress}")
        if (network != null && networkInfo != null) {
            networkConnected(network, networkInfo)
        } else {
            networkDisconnected()
        }
    }

    override fun onNetworkChanged(
        network: Network,
        networkInfo: NetworkInfo
    ) {
        Log.d(TAG, "onNetworkInfo: $network, networkInfo:${networkInfo.ipAddress}")
    }

    override fun onNetworkUnavailable() {
        Log.d(TAG, "onNetworkUnavailable")
        networkDisconnected()
    }

    fun networkConnected(network: Network, networkInfo: NetworkInfo) {
        Log.d(TAG, "networkConnected, networkInfo:${networkInfo.ipAddress}")
        if (networkInfo.transportType != TransportType.WIFI) return
        networkInfo.ssid ?: return
        if (networkInfo.ipAddress?.startsWith(IP_PREFIX) == false) return
        if (networkInfo.ssid == this.ssid) {
            currentNetwork = network
            JxCameraSDK.getInstance().connectCamera(network)
            post {
                if (isAppInForeground) {
                    binding.mjpegview.visibility = View.VISIBLE
                    binding.noCameraTv.visibility = View.GONE
                    binding.wifiConnectBtn.visibility = View.GONE
                    binding.progressbar.visibility = View.GONE

                    startStream(currentWorkMode)
                    if (currentWorkMode == WorkMode.VideoCapture) {
                        requestRecordStatus()
                    }
                    startStatusLoopJob()
                }
            }
        }
    }

    fun networkDisconnected() {
        Log.d(TAG, "networkDisconnected")
        currentNetwork = null
        JxCameraSDK.getInstance().closeCamera()
        post {
            if (isAppInForeground) {
//                binding.mjpegview.visibility = View.GONE
//                binding.noCameraTv.visibility = View.VISIBLE
                binding.wifiConnectBtn.visibility = View.VISIBLE
                binding.progressbar.visibility = View.GONE
                stopStream()
            }
        }
    }

}
