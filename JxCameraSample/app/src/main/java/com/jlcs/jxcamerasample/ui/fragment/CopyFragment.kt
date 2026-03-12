package com.jlcs.jxcamerasample.ui.fragment

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jlcs.jxcamerasample.ui.fragment.AppFragment
import com.jlcs.jxcamerasample.databinding.FragmentCopyBinding
import com.jlcs.jxcamerasample.ui.CameraActivity


class CopyFragment : AppFragment<CameraActivity>() {
    private var _binding: FragmentCopyBinding? = null
    private val binding get() = _binding!!

    companion object {
        fun newInstance(): CopyFragment {
            return CopyFragment()
        }
    }

    override fun getLayoutView(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): View? {
        _binding = FragmentCopyBinding.inflate(inflater, container, false)
        return _binding?.root
    }

    override fun initView() {
        binding.text.text = "hah"
    }

    override fun initData() {}


    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}