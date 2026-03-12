package com.jlcs.jxcamerasample.app

import cn.com.jeilintech.sdk.enums.WorkMode

object AppConstants {
    var workMode: WorkMode? = null

    var launchTime: Long? = null

    fun getLaunchTime(): Long {
        return launchTime ?: System.currentTimeMillis()
    }

    fun setModeType(mode: String) {
        this.workMode = getWorkMode(mode)
    }

    fun getWorkMode(mode: String): WorkMode {
        return when (mode) {
            "PhotoCapture" -> WorkMode.PhotoCapture
            "VideoCapture" -> WorkMode.VideoCapture
            "Storage" -> WorkMode.Storage
            "Setup" -> WorkMode.Setup
            else -> WorkMode.PhotoCapture
        }
    }

}