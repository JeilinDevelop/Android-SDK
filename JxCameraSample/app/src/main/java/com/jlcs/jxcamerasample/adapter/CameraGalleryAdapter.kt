package com.jlcs.jxcamerasample.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.manager.result.RemoteFileInfo
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.jlcs.jxcamerasample.R
import com.jlcs.jxcamerasample.databinding.ItemGalleryBinding
import java.util.Locale.getDefault

class CameraGalleryAdapter(
    context: Context
) : AppAdapter<RemoteFileInfo>(context),
    BaseAdapter.OnItemClickListener {

    enum class ViewMode {
        NORNAL_MODE,
        SELECT_MODE
    }

    private var viewMode: ViewMode = ViewMode.NORNAL_MODE

    val MIN_EXPECTED_SIZE = 1 * 1024 // 至少1KB

    fun setViewMode(mode: ViewMode) {
        this.viewMode = mode
        notifyDataSetChanged() // 刷新适配器以应用新的视图模式
    }


    /** 当前选中条目位置 */
    private var selectedPositions = mutableListOf<Int>()

    /** 导航栏监听对象 */
    private var listener: OnGalleryListener? = null

    init {
        setOnItemClickListener(this)
    }

    fun getSelectedPositions(): MutableList<Int> {
        return selectedPositions
    }

    fun setSelectedPositions(positions: MutableList<Int>) {
        if (selectedPositions == positions) {
            return
        }
        selectedPositions.map {
            notifyItemChanged(it)
        }
        selectedPositions = positions
        positions.map {
            notifyItemChanged(it)
        }
    }

    /**
     * 设置导航栏监听
     */
    fun setOnGalleryListener(listener: OnGalleryListener?) {
        this.listener = listener
    }

    /**
     * [BaseAdapter.OnItemClickListener]
     */
    override fun onItemClick(recyclerView: RecyclerView?, itemView: View?, position: Int) {
        if (viewMode == ViewMode.NORNAL_MODE) {
            val item = getItem(position)
            if (isVideoFile(item.name)) {
                listener?.onVideoPlay(recyclerView, position)
            } else {
                listener?.onImagePreview(recyclerView, position)
            }
        } else {
            if (selectedPositions.contains(position)) {
                selectedPositions.remove(position)
            } else {
                selectedPositions.add(position)
            }
            if (listener == null) {
                notifyItemChanged(position)
                return
            }
            if (listener!!.onGallerySelected(recyclerView, position, selectedPositions)) {
                notifyItemChanged(position)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemGalleryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )

        return ViewHolder(binding)
    }

    inner class ViewHolder(private val binding: ItemGalleryBinding) : AppViewHolder(binding.root) {
        override fun onBindView(position: Int) {
            val item = getItem(position)
            val thumbUrl = JxCameraSDK.getInstance().getFileThumbUrl(item.fid)

            Glide.with(binding.thumbIv)
                .load(thumbUrl)
                .skipMemoryCache(true)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .placeholder(R.drawable.image_loading_ic)
                .error(R.drawable.image_error_ic)
                .into(binding.thumbIv)

            // Set file size text
            binding.sizeTv.text = formatSize(item.size)

            // Determine if the file is a video or an image based on its extension
            val isVideo = isVideoFile(item.name)

            // Show/hide video play icon based on file type
            binding.videoPlayIv.visibility = if (isVideo) View.VISIBLE else View.GONE

        }
    }

    fun isVideoFile(fileName: String): Boolean {
        val lowerCaseFileName = fileName.lowercase(getDefault())
        return lowerCaseFileName.endsWith(".mp4") ||
                lowerCaseFileName.endsWith(".avi") ||
                lowerCaseFileName.endsWith(".mkv") ||
                lowerCaseFileName.endsWith(".mov") ||
                lowerCaseFileName.endsWith(".flv") ||
                lowerCaseFileName.endsWith(".wmv")
    }

    fun formatSize(fileSize: Long): String {
        var sizeInBytes = fileSize
        if (sizeInBytes < 0) {
            sizeInBytes = 0
        }

        val sizeInMB = sizeInBytes.toDouble() / (1024 * 1024)
        return if (sizeInMB >= 1024) {
            // 转成 GB
            val sizeInGB = sizeInMB / 1024
            String.format("%.2fG", sizeInGB)
        } else {
            // MB
            String.format("%.2fM", sizeInMB)
        }
    }

    /**
     * Tab 监听器
     */
    interface OnGalleryListener {

        /**
         * Tab 被选中了
         */
        fun onGallerySelected(
            recyclerView: RecyclerView?,
            position: Int,
            positions: MutableList<Int>
        ): Boolean

        fun onImagePreview(
            recyclerView: RecyclerView?,
            position: Int
        ): Boolean

        fun onVideoPlay(
            recyclerView: RecyclerView?,
            position: Int
        ): Boolean
    }
}