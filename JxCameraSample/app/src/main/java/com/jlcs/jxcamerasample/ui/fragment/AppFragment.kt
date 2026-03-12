package com.jlcs.jxcamerasample.ui.fragment

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jlcs.jxcamerasample.app.BaseFragment
import com.jlcs.jxcamerasample.ui.AppActivity

abstract class AppFragment<A : AppActivity> : BaseFragment<A>() {

    override fun getLayoutView(inflater: LayoutInflater, container: ViewGroup?): View? = null

    override fun getLayoutId() = 0

}