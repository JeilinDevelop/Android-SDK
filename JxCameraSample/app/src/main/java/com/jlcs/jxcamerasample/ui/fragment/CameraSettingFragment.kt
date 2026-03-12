package com.jlcs.polaroid.ui.fragment

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.enums.WorkMode
import cn.com.jeilintech.sdk.manager.communicator.JxCommunicator
import com.hjq.bar.OnTitleBarListener
import com.hjq.bar.TitleBar
import com.jlcs.jxcamerasample.adapter.BaseAdapter
import com.jlcs.jxcamerasample.adapter.CameraSettingAdapter
import com.jlcs.jxcamerasample.app.AppConstants
import com.jlcs.jxcamerasample.databinding.FragmentCameraSettingBinding
import com.jlcs.jxcamerasample.ui.AppActivity
import com.jlcs.jxcamerasample.ui.fragment.AppFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CameraSettingFragment :
    AppFragment<AppActivity>() {

    private var _binding: FragmentCameraSettingBinding? = null
    private val binding get() = _binding!!

    private var language = "Chinese"
    private lateinit var cameraSettingAdapter: CameraSettingAdapter
    private var communicator: JxCommunicator? = null

    companion object {
        fun newInstance(): CameraSettingFragment {
            return CameraSettingFragment()
        }
    }

    override fun getLayoutView(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): View? {
        _binding = FragmentCameraSettingBinding.inflate(inflater, container, false)
        return _binding?.root
    }

    override fun initView() {
        communicator = JxCameraSDK.getInstance().getDeviceCommunicator()
        binding.titleBar.setOnTitleBarListener(object : OnTitleBarListener {
            override fun onLeftClick(titleBar: TitleBar) {
                finish()
            }

            override fun onTitleClick(titleBar: TitleBar) {
            }

            override fun onRightClick(titleBar: TitleBar) {
            }

        })

        cameraSettingAdapter = CameraSettingAdapter(requireActivity())
        cameraSettingAdapter.setOnItemClickListener(object : BaseAdapter.OnItemClickListener {
            override fun onItemClick(recyclerView: RecyclerView?, itemView: View?, position: Int) {

            }
        })
        binding.recyclerView.adapter = cameraSettingAdapter
        val dividerItemDecoration = DividerItemDecoration(
            requireActivity(),
            LinearLayoutManager.VERTICAL
        )
        binding.recyclerView.addItemDecoration(dividerItemDecoration)

        binding.refreshLayout.apply {
            // 设置可上拉加载更多，即使不满一屏
            setEnableLoadMore(false)

            setOnRefreshListener {
                lifecycleScope.launch {
                    val result = setModeByResult(WorkMode.Setup)
                    if (result == 0) {
                        getListData()
                    }
                }
            }
        }
    }

    override fun initData() {

    }

    override fun onResume() {
        super.onResume()
    }

    override fun onFragmentResume(first: Boolean) {
        super.onFragmentResume(first)
        binding.refreshLayout.autoRefresh()
    }

    private suspend fun getListData() {
        if (menuList == null || dictList == null) {
            getSettingListData()
        }
        getSettingValueData()
        cameraSettingAdapter.setData(menuList?.toMutableList())
    }

    private suspend fun setModeByResult(workMode: WorkMode): Int {
        return withContext(Dispatchers.IO) {
            val baseResult = communicator?.setWorkMode(workMode.name)
            val result = baseResult?.getOrNull()?.result
            if (result == 0) {
                AppConstants.workMode = WorkMode.Setup
            }
            result ?: -1
        }
    }

    private var menuList: List<Map<String, Any>>? = null
    private var dictList: List<Map<String, String>>? = null
    private var settingMap: MutableMap<String, Any>? = null

    private var menuDescription = "Menu Description"
    private var menu = "Menu"
    private suspend fun getSettingListData() {
        withContext(Dispatchers.IO) {
            val menuResult = communicator?.getMenuJson()
            menuResult?.onSuccess { menuResult ->
                if (menuResult.containsKey(menuDescription)) {
                    val menuDescriptionDict = menuResult[menuDescription] as Map<String, Any>
                    menuList =
                        menuDescriptionDict[menu] as List<Map<String, Any>>
                    val dictResult = communicator?.getDicJson()
                    dictResult?.onSuccess { dictResult ->
                        if (dictResult.containsKey("Dic")) {
                            dictList = dictResult["Dic"] as List<Map<String, String>>
                            cameraSettingAdapter.dictList = dictList
                        }
                    }
                }
            }

        }
    }

    private suspend fun getSettingValueData() {
        withContext(Dispatchers.IO) {
            val settingResult = communicator?.getAllSettingsList()
            settingResult?.onSuccess { settingResult ->
                settingMap = settingResult.toMutableMap()
                cameraSettingAdapter.settingMap = settingMap
                withContext(Dispatchers.Main) {
                    binding.refreshLayout.finishRefresh()
                }
            }
        }
    }


}