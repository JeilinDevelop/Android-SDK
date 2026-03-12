package com.jlcs.jxcamerasample.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.enums.WorkMode
import cn.com.jeilintech.sdk.manager.communicator.JxCommunicator
import com.jlcs.jxcamerasample.adapter.CameraGalleryAdapter
import com.jlcs.jxcamerasample.app.AppConstants
import com.jlcs.jxcamerasample.ui.fragment.AppFragment
import com.jlcs.jxcamerasample.databinding.FragmentCameraGalleryBinding
import com.jlcs.jxcamerasample.ui.AppActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CameraGalleryFragment :
    AppFragment<AppActivity>() {

    private var _binding: FragmentCameraGalleryBinding? = null
    private val binding get() = _binding!!

    private lateinit var galleryAdapter: CameraGalleryAdapter

    private var ssid: String? = null
    private var communicator: JxCommunicator? = null

    companion object {
        fun newInstance(ssid: String?): CameraGalleryFragment {
            return CameraGalleryFragment().apply {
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
        _binding = FragmentCameraGalleryBinding.inflate(inflater, container, false)
        return _binding?.root
    }

    override fun initView() {
        ssid = arguments?.getString("ssid")
        ssid ?: return
        communicator = JxCameraSDK.getInstance().getDeviceCommunicator()

        galleryAdapter = CameraGalleryAdapter(
            requireActivity()
        )
        galleryAdapter.setOnGalleryListener(object : CameraGalleryAdapter.OnGalleryListener {
            override fun onGallerySelected(
                recyclerView: RecyclerView?,
                position: Int,
                positions: MutableList<Int>
            ): Boolean {
                return true
            }

            override fun onImagePreview(
                recyclerView: RecyclerView?,
                position: Int
            ): Boolean {
                return true
            }

            override fun onVideoPlay(
                recyclerView: RecyclerView?,
                position: Int
            ): Boolean {
                return true
            }
        })
        binding.recyclerView.layoutManager = GridLayoutManager(requireActivity(), 3)
        binding.recyclerView.adapter = galleryAdapter


        binding.refreshLayout.apply {
            // 设置可上拉加载更多，即使不满一屏
            setEnableLoadMoreWhenContentNotFull(true)

//            // 如果需要在没有更多数据时隐藏底部加载布局
            setEnableFooterFollowWhenNoMoreData(true)

            setOnRefreshListener {
                pageIndex = 0

                lifecycleScope.launch {
                    if (AppConstants.workMode != WorkMode.Storage) {
                        val result = setWorkMode(WorkMode.Storage)
                        if (result == 0) {
                            getSDAndFileInfo()
                            loadData(true)
                        } else {
                            binding.refreshLayout.finishRefresh(false)
                        }
                    } else {
                        getSDAndFileInfo()
                        loadData(true)
                    }
                }
            }

            setOnLoadMoreListener {
                pageIndex++
                lifecycleScope.launch {
                    if (AppConstants.workMode != WorkMode.Storage) {
                        val result = setWorkMode(WorkMode.Storage)
                        if (result == 0) {
                            loadData(false)
                        } else {
                            binding.refreshLayout.finishLoadMore(false)
                        }
                    } else {
                        loadData(false)
                    }
                }
            }
        }
    }

    override fun initData() {
        lifecycleScope.launch(Dispatchers.IO) {
            val result = setWorkMode(WorkMode.Storage)
            if (result == 0) {
                withContext(Dispatchers.Main) {
                    binding.refreshLayout.autoRefresh()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private suspend fun setWorkMode(workMode: WorkMode): Int {
        return withContext(Dispatchers.IO) {
            delay(500)
            communicator?.setWorkMode(workMode.name)
                ?.fold(
                    onSuccess = {
                        if (it.result == 0) {
                            AppConstants.workMode = workMode
                        }
                        it.result ?: -1
                    },
                    onFailure = { -1 }
                ) ?: -1
        }
    }

    private var totalSizeStr = "0"
    private var freeSizeStr = "0"
    private var numJpgs = 0
    private var numAvis = 0

    private suspend fun getSDAndFileInfo() {
        withContext(Dispatchers.IO) {
            val baseResult = communicator?.getSDInfo()
            baseResult?.onSuccess { result ->
                if (result.result == 0) {
                    freeSizeStr = formatStorageSizeFromSector(result.freeSize.toLong())
                    totalSizeStr = formatStorageSizeFromSector(result.totalSize.toLong())
                    withContext(Dispatchers.Main) {
                        binding.numTv.text =
                            "存储：可用${freeSizeStr}/总共${totalSizeStr}  图片：${numJpgs}张  视频：${numAvis}条"
                    }
                }
            }

            val fileInfoResult = communicator?.getDirFileInfo()
            fileInfoResult?.onSuccess { result ->
                numJpgs = result.numJpgs
                numAvis = result.numAvis
                numAvis += result.numMp4
                withContext(Dispatchers.Main) {
                    binding.numTv.text =
                        "存储：可用${freeSizeStr}/总共${totalSizeStr}  图片：${numJpgs}张  视频：${numAvis}条"
                }
            }
        }
    }

    private fun formatStorageSizeFromSector(sectors: Long): String {
        val bytes = sectors * 512L
        val mb = bytes / 1024.0 / 1024.0
        return if (mb >= 1024) {
            String.format("%.2fG", mb / 1024)
        } else {
            String.format("%.0fM", mb)
        }
    }

    private var pageIndex = 0
    private val pageSize = 16
    private fun loadData(isRefresh: Boolean) {
        // 模拟网络请求
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val fileResult =
                    communicator?.getFilePage(pageIndex = pageIndex, pageSize = pageSize)
                fileResult?.onSuccess { result ->
                    withContext(Dispatchers.Main) {
                        if (isRefresh) {
                            galleryAdapter.setData(result.fs.toMutableList())
                            binding.refreshLayout.finishRefresh()
                        } else {
                            if (result.fs.isEmpty()) {
                                // 没有新数据
                                pageIndex--
                                binding.refreshLayout.finishLoadMore() // 先结束加载动画
                                binding.refreshLayout.setNoMoreData(true) // 再设置无更多数据状态
                            } else {
                                galleryAdapter.addData(result.fs.toMutableList())
                                if (result.fs.size < pageSize) {
                                    // 最后一页
                                    binding.refreshLayout.finishLoadMore() // 先结束加载动画
                                    binding.refreshLayout.setNoMoreData(true) // 再设置无更多数据状态
                                } else {
                                    binding.refreshLayout.finishLoadMore(true)
                                }
                            }
                        }
                    }
                }?.onFailure {
                    withContext(Dispatchers.Main) {
                        if (isRefresh) {
                            binding.refreshLayout.finishRefresh(false)
                        } else {
                            binding.refreshLayout.finishLoadMore(false)
                            pageIndex-- // 加载失败，页码回退
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (isRefresh) {
                        binding.refreshLayout.finishRefresh(false)
                    } else {
                        binding.refreshLayout.finishLoadMore(false)
                        pageIndex-- // 加载失败，页码回退
                    }
                }
            }
        }
    }

}