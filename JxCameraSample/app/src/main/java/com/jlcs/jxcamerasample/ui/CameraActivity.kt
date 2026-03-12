package com.jlcs.jxcamerasample.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Network
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.listener.JxNetworkStateListener
import cn.com.jeilintech.sdk.manager.network.model.NetworkInfo
import cn.com.jeilintech.sdk.manager.network.model.TransportType
import com.hjq.toast.Toaster
import com.jlcs.jxcamerasample.R
import com.jlcs.jxcamerasample.adapter.NavigationAdapter
import com.jlcs.jxcamerasample.ui.AppActivity
import com.jlcs.jxcamerasample.app.BaseActivity
import com.jlcs.jxcamerasample.databinding.ActivityCameraBinding
import com.jlcs.jxcamerasample.app.BaseFragment
import com.jlcs.jxcamerasample.ui.fragment.CameraGalleryFragment
import com.jlcs.jxcamerasample.ui.fragment.CameraHomeFragment
import com.jlcs.polaroid.ui.fragment.CameraSettingFragment

class CameraActivity : AppActivity(),
    NavigationAdapter.OnNavigationListener, JxNetworkStateListener {

    private val TAG: String = javaClass.simpleName

    companion object {
        private const val INTENT_KEY_IN_FRAGMENT_INDEX: String = "fragmentIndex"
        private const val WIFI_SETTINGS_REQUEST_CODE = 1002

        @JvmOverloads
        fun start(
            context: Context, fragmentIndex: Int
        ) {
            val intent = Intent(context, MainActivity::class.java)
            intent.putExtra(INTENT_KEY_IN_FRAGMENT_INDEX, fragmentIndex)
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private val viewPager: ViewPager2? by lazy { findViewById(R.id.vp_home_pager) }
    private val navigationView: RecyclerView? by lazy { findViewById(R.id.rv_home_navigation) }
    private var navigationAdapter: NavigationAdapter? = null
    private var pagerAdapter: MyPagerAdapter? = null

    private var ssid: String? = null

    private lateinit var binding: ActivityCameraBinding


    override fun getLayoutView(): View {
        binding = ActivityCameraBinding.inflate(layoutInflater)
        return binding.root
    }

    override fun initView() {
        ssid = getString("ssid")
        navigationAdapter = NavigationAdapter(this).apply {
            addItem(
                NavigationAdapter.MenuItem(
                    getString(R.string.camera_nav_index),
                    ContextCompat.getDrawable(this@CameraActivity, R.drawable.camera_home_selector)
                )
            )
            addItem(
                NavigationAdapter.MenuItem(
                    getString(R.string.camera_nav_gellery),
                    ContextCompat.getDrawable(this@CameraActivity, R.drawable.camera_photo_selector)
                )
            )
            addItem(
                NavigationAdapter.MenuItem(
                    getString(R.string.camera_nav_setting),
                    ContextCompat.getDrawable(
                        this@CameraActivity,
                        R.drawable.camera_setting_selector
                    )
                )
            )
            setOnNavigationListener(this@CameraActivity)
            navigationView?.adapter = this
        }

        viewPager?.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                // position 就是当前显示的 Fragment 索引
                currentPageIndex = position
            }
        })
        viewPager?.isUserInputEnabled = false  // 禁用滑动

    }

    override fun initData() {
        pagerAdapter = MyPagerAdapter(this, ssid).apply {
            viewPager?.adapter = this
        }
        onNewIntent(intent)

        JxCameraSDK.getInstance().getJxNetworkManager().addNetworkStateListener(this)
    }

    private var currentPageIndex = 0

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pagerAdapter?.let {
            switchFragment(getInt(INTENT_KEY_IN_FRAGMENT_INDEX))
        }
    }

    class MyPagerAdapter(
        activity: BaseActivity,
        private val ssid: String?
    ) :
        FragmentStateAdapter(activity) {
        override fun getItemCount(): Int = 3  // 3个页面

        override fun createFragment(position: Int): BaseFragment<*> {
            return when (position) {
                0 -> CameraHomeFragment.newInstance(ssid)
                1 -> CameraGalleryFragment.newInstance(ssid)
                else -> CameraSettingFragment.newInstance()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        viewPager?.let {
            // 保存当前 Fragment 索引位置
            outState.putInt(INTENT_KEY_IN_FRAGMENT_INDEX, it.currentItem)
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        // 恢复当前 Fragment 索引位置
        switchFragment(savedInstanceState.getInt(INTENT_KEY_IN_FRAGMENT_INDEX))
    }

    private fun switchFragment(fragmentIndex: Int) {
        if (fragmentIndex == -1) {
            return
        }
        when (fragmentIndex) {
            0, 1, 2 -> {
                viewPager?.currentItem = fragmentIndex
                navigationAdapter?.setSelectedPosition(fragmentIndex)
            }
        }
    }

    /**
     * [NavigationAdapter.OnNavigationListener]
     */
    override fun onNavigationItemSelected(position: Int): Boolean {
        if (!navEnabled) {
            return false
        }
        return when (position) {
            0, 1, 2 -> {
                viewPager?.currentItem = position
                true
            }

            else -> false
        }
    }

    private var isUserCloseBle = false
    override fun onDestroy() {
        super.onDestroy()
        viewPager?.adapter = null
        navigationView?.adapter = null
        navigationAdapter?.setOnNavigationListener(null)
        JxCameraSDK.getInstance().getJxNetworkManager().removeNetworkStateListener(this)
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
            post {
                Toaster.show("相机WiFi断开连接")
                finish()
            }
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
//        post {
//            toast("相机WiFi不可用")
//            if (AppConstants.APP_FLAG == DeviceMode.WIFI) {
//                finish()
//            }
//        }
    }

    fun networkConnected(network: Network, networkInfo: NetworkInfo) {
        Log.d(TAG, "networkConnected, networkInfo:${networkInfo.ipAddress}")
        if (networkInfo.transportType != TransportType.WIFI) return
        networkInfo.ssid ?: return
        if (networkInfo.ipAddress?.startsWith(IP_PREFIX) == false) return
        if (networkInfo.ssid == this.ssid) {
            Log.d(
                TAG,
                "Network connected: $network,ssid = ${networkInfo.ssid}, this.ssid = ${this.ssid}"
            )
            currentNetwork = network
            JxCameraSDK.getInstance().connectCamera(network)
        }
    }

    fun networkDisconnected() {
        Log.d(TAG, "networkDisconnected")
        currentNetwork = null
        JxCameraSDK.getInstance().closeCamera()
    }

    private var navEnabled = true
    fun bottomNavigationEnabled(enabled: Boolean) {
        navEnabled = enabled
        binding.rvHomeNavigation.isEnabled = enabled
        binding.rvHomeNavigation.isClickable = enabled
        binding.rvHomeNavigation.alpha = if (enabled) 1f else 0.5f
    }
}