package com.jlcs.jxcamerasample.ui

import android.view.View
import com.jlcs.jxcamerasample.app.BaseActivity

abstract class AppActivity : BaseActivity() {

    override fun getLayoutView(): View? {
        return null
    }
    override fun getLayoutId() = 0

}