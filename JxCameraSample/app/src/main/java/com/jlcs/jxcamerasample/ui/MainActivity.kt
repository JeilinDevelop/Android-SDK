package com.jlcs.jxcamerasample.ui

import android.content.Intent
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.config.SDKConfig
import cn.com.jeilintech.sdk.enums.LogLevel
import cn.com.jeilintech.sdk.enums.WorkMode
import cn.com.jeilintech.sdk.listener.JxNetworkStateListener
import cn.com.jeilintech.sdk.manager.entity.HttpConfig
import cn.com.jeilintech.sdk.manager.network.model.NetworkInfo
import cn.com.jeilintech.sdk.manager.network.model.TransportType
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.PermissionLists
import com.hjq.toast.Toaster
import com.jlcs.jxcamerasample.app.AppConstants
import com.jlcs.jxcamerasample.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity(), JxNetworkStateListener {

    private val TAG = javaClass.simpleName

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

    private lateinit var binding: ActivityMainBinding
    private var ssid: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        JxCameraSDK.getInstance().registerNetworkCallback()
        JxCameraSDK.getInstance().getJxNetworkManager()
            .addNetworkStateListener(this)

        binding.openWifiBtn.setOnClickListener {
            if (!XXPermissions.isGrantedPermissions(this@MainActivity, networkPermissions)) {
                XXPermissions.with(this).permissions(networkPermissions)
                    .request { grantedList, deniedList ->
                        if (deniedList.isEmpty()) {
                            openWifiSetting()
                        }
                    }
            } else {
                openWifiSetting()
            }
        }

        binding.cameraConnectBtn.setOnClickListener {
            run {
                if (!ensureWifiEnabled()) {
                    return@run
                }
                if (!XXPermissions.isGrantedPermissions(this@MainActivity, networkPermissions)) {
                    XXPermissions.with(this).permissions(networkPermissions)
                        .request { grantedList, deniedList ->
                            if (deniedList.isEmpty()) {
                                connectCamera()
                            }
                        }
                } else {
                    connectCamera()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        JxCameraSDK.getInstance().getJxNetworkManager().getNetworkInfo(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        JxCameraSDK.getInstance().unregisterNetworkCallback()
        JxCameraSDK.getInstance().getJxNetworkManager().removeNetworkStateListener(this)
    }

    fun openWifiSetting() {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS)
        startActivity(intent)
    }

    private fun ensureWifiEnabled(): Boolean {
        val wifiManager = getSystemService(WIFI_SERVICE) as WifiManager

        if (!wifiManager.isWifiEnabled) {
            Toaster.show("请打开手机Wi-Fi后连接相机")
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }
            startActivity(intent)
            return false
        }
        return true
    }

    fun connectCamera() {
        currentNetwork?.let { network ->
            lifecycleScope.launch(Dispatchers.IO) {
//                        delay(2000)
//                        hideDialog()
                val config = HttpConfig(connectTimeout = 3000, readTimeout = 3000)
                val result = JxCameraSDK.Companion.getInstance().verifyCamera(network, config)
                when (result.result) {
                    0 -> {
                        val config = HttpConfig(connectTimeout = 40000, readTimeout = 40000)
                        JxCameraSDK.Companion.getInstance().switchCamera(network, config)
                        getCurrentWorkMode()

                    }

                    -210 -> {
                        withContext(Dispatchers.Main) {
                        }
                    }

                    else -> {
                        withContext(Dispatchers.Main) {
                            Toaster.show("相机验证失败，请尝试换个方式")
                        }
                    }
                }
            }
        } ?: run {
            Toaster.show("相机连接不可用，请换个方式")
        }
    }

    suspend fun getCurrentWorkMode() {
        val communicator = JxCameraSDK.Companion.getInstance().getDeviceCommunicator()
        val currentWorkMode = communicator?.getCurrentWorkMode()
        currentWorkMode?.onSuccess {
            AppConstants.setModeType(it.mode.toString())
            val workMode = AppConstants.workMode
            if (workMode != null && (workMode == WorkMode.PhotoCapture || workMode == WorkMode.VideoCapture)) {
                setWorkMode(workMode)
            } else {
                setWorkMode(WorkMode.PhotoCapture)
            }
        }?.onFailure {
//            withContext(Dispatchers.Main) {
//                hideDialog()
//                toast(it.message)
//            }
            setWorkMode(WorkMode.PhotoCapture)
            println("获取失败：${it.message}")
        }
    }


    suspend fun setWorkMode(workMode: WorkMode) {
        val communicator = JxCameraSDK.Companion.getInstance().getDeviceCommunicator()
        val result = communicator?.setWorkMode(workMode.name)
        result?.onSuccess { result ->
            AppConstants.setModeType(workMode.name)
            withContext(Dispatchers.Main) {
                if (result.result == 0) {
                    goCameraHome()
                }
            }
        }?.onFailure {
            withContext(Dispatchers.Main) {
                Toaster.show(it.message)
            }
        }
    }

    fun goCameraHome() {
        ssid ?: return
        val intent = Intent(this@MainActivity, CameraActivity::class.java)
        intent.putExtra("ssid", ssid)
        startActivity(intent)
    }


    var wifiStatus = 0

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
        lifecycleScope.launch {
            wifiStatus = 1
            binding.cameraNameTv.text = networkInfo.ssid
            binding.cameraStatusTv.text = "已连接"
            ssid = networkInfo.ssid
            currentNetwork = network
        }
    }

    fun networkDisconnected() {
        Log.d(TAG, "networkDisconnected")
        currentNetwork = null
        lifecycleScope.launch {
            wifiStatus = 0
            binding.cameraStatusTv.text = "未连接"
        }
    }

}