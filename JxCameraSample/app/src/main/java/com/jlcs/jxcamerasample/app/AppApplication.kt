package com.jlcs.jxcamerasample.app

import android.app.Application
import android.content.Context
import androidx.core.content.ContextCompat
import cn.com.jeilintech.sdk.JxCameraSDK
import cn.com.jeilintech.sdk.config.SDKConfig
import cn.com.jeilintech.sdk.enums.LogLevel
import com.hjq.toast.Toaster
import com.jlcs.jxcamerasample.R
import com.scwang.smart.refresh.footer.BallPulseFooter
import com.scwang.smart.refresh.footer.ClassicsFooter
import com.scwang.smart.refresh.header.ClassicsHeader
import com.scwang.smart.refresh.header.MaterialHeader
import com.scwang.smart.refresh.layout.SmartRefreshLayout
import com.scwang.smart.refresh.layout.api.RefreshFooter
import com.scwang.smart.refresh.layout.api.RefreshHeader
import com.scwang.smart.refresh.layout.api.RefreshLayout
import com.scwang.smart.refresh.layout.listener.DefaultRefreshFooterCreator
import com.scwang.smart.refresh.layout.listener.DefaultRefreshHeaderCreator


class AppApplication : Application() {

    companion object {
        private val TAG = javaClass.simpleName
    }

    override fun onCreate() {
        super.onCreate()
        Toaster.init(this)

        // 设置全局的 Header 构建器
        SmartRefreshLayout.setDefaultRefreshHeaderCreator { context: Context, layout: RefreshLayout ->
            MaterialHeader(context).setColorSchemeColors(
                ContextCompat.getColor(
                    context,
                    R.color.common_accent_color
                )
            )
        }
        // 设置全局的 Footer 构建器
        SmartRefreshLayout.setDefaultRefreshFooterCreator { context: Context, layout: RefreshLayout ->
            BallPulseFooter(context)
        }

//        //设置全局的Header构建器
//        SmartRefreshLayout.setDefaultRefreshHeaderCreator { context, layout ->
//            layout.setPrimaryColorsId(R.color.common_accent_color, android.R.color.white) //全局设置主题颜色
//            ClassicsHeader(context) //.setTimeFormat(new DynamicTimeFormat("更新于 %s"));//指定为经典Header，默认是 贝塞尔雷达Header
//        }
////
//        //设置全局的Footer构建器
//        SmartRefreshLayout.setDefaultRefreshFooterCreator { context: Context, layout: RefreshLayout -> //指定为经典Footer，默认是 BallPulseFooter
//            ClassicsFooter(context).setDrawableSize(20F)
//        }

        // 设置全局初始化器
        SmartRefreshLayout.setDefaultRefreshInitializer { context: Context, layout: RefreshLayout ->
            // 刷新头部是否跟随内容偏移
            layout.setEnableHeaderTranslationContent(true)
                // 刷新尾部是否跟随内容偏移
                .setEnableFooterTranslationContent(true)
                // 加载更多是否跟随内容偏移
                .setEnableFooterFollowWhenNoMoreData(true)
                // 内容不满一页时是否可以上拉加载更多
                .setEnableLoadMoreWhenContentNotFull(false)
                // 仿苹果越界效果开关
                .setEnableOverScrollDrag(false)
        }

        // 创建 SDK 配置
        val sdkConfig = SDKConfig.builder()
            .setLogLevel(LogLevel.VERBOSE)           // 日志级别
            .setConnectTimeout(10_000)               // 连接超时 (毫秒)
            .setReadTimeout(10_000)                  // 读取超时 (毫秒)
            .setRetryCount(3)                        // 重试次数
            .setAutoReconnect(true)                  // 自动重连
            .setReconnectAttempts(5)                 // 重连尝试次数
            .setReconnectInterval(2_000)             // 重连间隔 (毫秒)
            .setMaxReconnectAttempts(10)             // 最大重连次数
            .build()

        // 初始化 SDK
        JxCameraSDK.init(this, sdkConfig)

        // 设置是否使用 SSL
        JxCameraSDK.getInstance().setUseSSL(false)
    }
}
