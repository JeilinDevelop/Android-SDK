# JxCamera SDK 使用文档

## 目录

- [1. SDK 简介](#1-sdk-简介)
- [2. 快速开始](#2-快速开始)
- [3. 核心功能](#3-核心功能)
- [4. API 参考](#4-api-参考)
- [5. 使用示例](#5-使用示例)
- [6. 注意事项](#6-注意事项)

## 1. SDK 简介

JxCamera SDK 是一个用于连接和控制智能相机的 Android 开发工具包，提供 WiFi 和蓝牙两种通信方式。

### 1.1 主要功能模块

- 网络管理 (`JxNetworkManager`)：WiFi 连接管理、网络状态监听。
- 蓝牙管理 (`JxBleManager`)：BLE 设备扫描、连接、数据读写。
- 相机控制 (`JxCameraSDK`)：相机验证、模式切换、拍照录像控制。
- 配置管理 (`JxConfigManager`)：SDK 全局配置。

## 2. 快速开始

### 2.1 添加依赖

在 `build.gradle` 中添加：

```gradle
dependencies {
    implementation("cn.com.jeilintech.sdk:jxcamera-sdk:1.0.3")
}
```

### 2.2 权限配置

在 `AndroidManifest.xml` 中添加必要权限：

```xml
<!-- WiFi 连接相关 -->
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.INTERNET" />

<!-- 蓝牙相关 (Android 12+) -->
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />

<!-- Android 13+ 附近设备权限 -->
<uses-permission android:name="android.permission.NEARBY_WIFI_DEVICES" />
```

### 2.3 初始化 SDK

在应用程序启动时初始化 SDK（如在 `Application` 或 `SplashActivity` 中）：

```kotlin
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
JxCameraSDK.init(application, sdkConfig)

// 设置是否使用 SSL
JxCameraSDK.getInstance().setUseSSL(false)
```

### 2.4 注册网络回调

在需要使用网络的 `Activity`/`Fragment` 中：

```kotlin
override fun onResume() {
    super.onResume()
    JxCameraSDK.getInstance().registerNetworkCallback()
}

override fun onDestroy() {
    super.onDestroy()
    JxCameraSDK.getInstance().unregisterNetworkCallback()
}
```

## 3. 核心功能

### 3.1 WiFi 相机连接流程

步骤 1：验证相机

```kotlin
lifecycleScope.launch(Dispatchers.IO) {
    val config = HttpConfig(connectTimeout = 3000, readTimeout = 3000)
    val result = JxCameraSDK.getInstance().verifyCamera(network, config)

    when (result.result) {
        0 -> {
            // 验证成功，切换到相机
            val switchConfig = HttpConfig(connectTimeout = 40_000, readTimeout = 40_000)
            JxCameraSDK.getInstance().switchCamera(network, switchConfig)
        }
        -210 -> {
            // SSL 错误，需要关闭加密传输
            toast("请关闭加密传输并重试")
        }
        else -> {
            toast("相机验证失败")
        }
    }
}
```

步骤 2：获取相机信息并设置工作模式

```kotlin
suspend fun getCurrentWorkMode() {
    val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()
    val currentWorkMode = communicator?.getCurrentWorkMode()

    currentWorkMode?.onSuccess {
        AppConstants.setModeType(it.mode.toString())
        // 根据工作模式执行相应操作
    }?.onFailure {
        println("获取失败：${it.message}")
    }
}
```

步骤 3：切换工作模式

```kotlin
suspend fun setWorkMode(workMode: WorkMode) {
    val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()
    val result = communicator?.setWorkMode(workMode.name)

    result?.onSuccess {
        if (result.result == 0) {
            // 模式切换成功
            goCameraHome()
        }
    }?.onFailure {
        toast(it.message)
    }
}
```

### 3.2 网络状态监听

实现 `JxNetworkStateListener` 接口监听网络状态变化：

```kotlin
class MyFragment : Fragment(), JxNetworkStateListener {

    override fun onNetworkConnected(network: Network, networkInfo: NetworkInfo) {
        Log.d(TAG, "网络已连接: ${networkInfo.ssid}, IP: ${networkInfo.ipAddress}")
    }

    override fun onNetworkDisconnected(network: Network) {
        Log.d(TAG, "网络断开")
    }

    override fun onNetworkInfo(network: Network?, networkInfo: NetworkInfo?) {
        Log.d(TAG, "网络信息更新")
    }

    override fun onNetworkChanged(network: Network, networkInfo: NetworkInfo) {
        Log.d(TAG, "网络变化")
    }

    override fun onNetworkUnavailable() {
        Log.d(TAG, "网络不可用")
    }
}

// 注册监听器
override fun initData() {
    JxCameraSDK.getInstance().getJxNetworkManager()
        .addNetworkStateListener(this)
}

// 移除监听器
override fun onDestroyView() {
    super.onDestroyView()
    JxCameraSDK.getInstance().getJxNetworkManager()
        .removeNetworkStateListener(this)
}
```

### 3.3 MjpegView（可选）	

SDK提供了一个MjpegView，如果需要可以使用，使用方式如下，

步骤1，在xml里定义：

```xml
<LinearLayout
    android:id="@+id/mjpeg_layout"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical">

    <cn.com.jeilintech.sdk.widget.MjpegView
        android:id="@+id/mjpegview"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:background="#000" />
</LinearLayout>
```

步骤2，在页面里初始化

```kotlin
binding.mjpegview.isAdjustHeight = true
binding.mjpegview.setMode(MjpegView.MODE_FIT_WIDTH)
//        binding.mjpegview.setUrl(JxCameraSDK.getInstance().getMjpegUrl())
binding.mjpegview.setRecycleBitmap(true)
binding.mjpegview.setStateChangeListener(object : MjpegViewStateListener {
    override fun onStreamDownloadStart() {
        Log.d(TAG, "StateChangeListener onStreamDownloadStart")
    }

    override fun onStreamDownloadStop() {
        Log.d(TAG, "StateChangeListener onStreamDownloadStop")
    }

    override fun onServerConnected() {
        Log.d(TAG, "StateChangeListener onServerConnected")
    }

    override fun onMeasurementChanged(rect: Rect) {
        Log.d(TAG, "StateChangeListener onMeasurementChanged")
    }

    override fun onNewFrame(image: Bitmap) {
//                Log.d(TAG, "StateChangeListener onNewFrame")
    }

    override fun onError(error: MjpegViewError) {
        Log.d(TAG, "StateChangeListener onError errorCode = " + error.errorCode.toString())
    }
})
```

binding.mjpegview.setUrl默认不需要设置，View初始化完成后里会主动获取实时流的地址，使用前提是SDK初始化完成，并且切换到相机网络后。

### 3.4 蓝牙连接（可选）

扫描蓝牙设备：

```kotlin
JxCameraSDK.getInstance().getJxBleManager().startScan(object : JxBleScanListener {
    override fun onLeScan(device: BleDevice, count: Int) {
        val mac = device.deviceAddress?.replace(":", "")
        val name = device.deviceName ?: ""
        val rssi = device.rssi
        Log.d(TAG, "发现设备：$name, MAC: $mac, RSSI: $rssi")
    }

    override fun onScanStart() {
        Log.d(TAG, "开始扫描")
    }

    override fun onLeScanComplete(bleDeviceList: List<BleDevice>, bleDeviceDuplicateRemovalList: List<BleDevice>) {
        Log.d(TAG, "扫描完成")
    }

    override fun onScanFail(type: BleScanFailType, msg: String) {
        Log.e(TAG, "扫描失败：$msg")
    }
})
```

连接蓝牙设备：

```kotlin
JxCameraSDK.getInstance().getJxBleManager().connect(bleDevice, object : JxBleConnectListener {
    override fun onConnectStart(device: BleDevice) {
        Log.d(TAG, "开始连接")
    }

    override fun onConnectSuccess(device: BleDevice, gatt: BluetoothGatt?) {
        Log.d(TAG, "连接成功")
    }

    override fun onConnectFail(device: BleDevice, type: BleConnectFailType, msg: String) {
        Log.e(TAG, "连接失败：$msg")
    }

    override fun onDisconnect(isActiveDisConnected: Boolean, device: BleDevice, gatt: BluetoothGatt?, status: Int) {
        Log.d(TAG, "断开连接")
    }
})
```

### 3.5 设备控制

```kotlin
lifecycleScope.launch(Dispatchers.IO) {
    val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()

    // 获取电池状态
    val batteryResult = communicator?.getBatteryStatus()
    batteryResult?.onSuccess { battery ->
        Log.d(TAG, "电池电量：${battery.level}")
    }

    // 拍照
    val shutterResult = communicator?.setShutter(1) // 1=拍照，2=开始录像，3=停止录像
    shutterResult?.onSuccess {
        Log.d(TAG, "拍照成功")
    }

    // 获取 SD 卡信息
    val sdInfoResult = communicator?.getSDInfo()
    sdInfoResult?.onSuccess { sdInfo ->
        Log.d(TAG, "SD 卡容量：${sdInfo.totalSize}")
    }
}
```

## 4. API 参考

### 4.1 JxCameraSDK 主要方法

| 方法                                 | 说明                   |
| ------------------------------------ | ---------------------- |
| `init(context, config)`              | 初始化 SDK             |
| `getInstance()`                      | 获取单例实例           |
| `registerNetworkCallback()`          | 注册网络回调           |
| `unregisterNetworkCallback()`        | 注销网络回调           |
| `verifyCamera(network, config)`      | 验证相机连接           |
| `switchCamera(network, config)`      | 切换到相机网络         |
| `connectCamera(network)`             | 连接相机               |
| `closeCamera()`                      | 关闭相机连接           |
| `getDeviceCommunicator()`            | 获取设备通信器         |
| `getJxBleManager()`                  | 获取蓝牙管理器         |
| `getJxNetworkManager()`              | 获取网络管理器         |
| `setUseSSL(enabled)`                 | 设置是否使用 SSL       |
| `setCameraConnectListener(listener)` | 设置相机连接监听器     |
| `getBaseUrl`                         | 获取相机 HTTP 基础 URL |
| `getMjpegUrl()`                      | 获取 MJPEG 视频流 URL  |
| `getFileThumbUrl()`                  | 获取文件缩略图URL      |
| `getFileDownloadUrl()`               | 获取文件下载URL        |

### 4.2 JxCommunicator 主要方法

| 方法                            | 返回值                  | 说明                                       |
| ------------------------------- | ----------------------- | ------------------------------------------ |
| `getCurrentWorkMode()`          | `CurrentWorkModeResult` | 获取当前工作模式                           |
| `setWorkMode(mode: String)`     | `BaseResult`            | 设置工作模式                               |
| `getBatteryStatus()`            | `BatteryStatus`         | 获取电池状态                               |
| `setShutter(value: Int)`        | `ShutterResult`         | 快门控制（1=拍照，2=开始录像，3=停止录像） |
| `getMiscInfo()`                 | `MiscInfoResult`        | 获取设备信息                               |
| `getSDInfo()`                   | `SDInfoResult`          | 获取 SD 卡信息                             |
| `getFilePage(page, type, size)` | `FileResult`            | 获取文件列表                               |
| `delete(fid: String)`           | `BaseResult`            | 删除文件                                   |
| `downloadFile(url, path)`       | `File`                  | 下载文件                                   |
| `setTimeDate()`                 | `BaseResult`            | 设置时间                                   |
| `setAtName(name: String)`       | `BaseResult`            | 设置设备名称                               |

### 4.3 配置类

`SDKConfig` - SDK 全局配置

```kotlin
val config = SDKConfig(
    logLevel: LogLevel,           // 日志级别
    connectTimeout: Int,          // 连接超时 (ms)
    readTimeout: Int,             // 读取超时 (ms)
    retryCount: Int,              // 重试次数
    autoReconnect: Boolean,       // 自动重连
    reconnectAttempts: Int,       // 重连次数
    reconnectInterval: Long,      // 重连间隔 (ms)
    maxReconnectAttempts: Int     // 最大重连次数
)
```

`HttpConfig` - HTTP 请求配置

```kotlin
val config = HttpConfig(
    connectTimeout: Int?,         // 连接超时 (ms)
    readTimeout: Int?             // 读取超时 (ms)
)
```

### 4.4 枚举类型

- `WorkMode` - 工作模式
- `PhotoCapture` - 拍照模式
- `VideoCapture` - 录像模式
- `Storage` - 存储模式
- `Setup` - 设置模式
- `LogLevel` - 日志级别 (`VERBOSE`, `DEBUG`, `INFO`, `WARN`, `ERROR`)

## 5. 使用示例

### 5.1 完整连接流程

```kotlin
class CameraConnectionActivity : AppCompatActivity(), NetworkStateListener {

    private var currentNetwork: Network? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. 初始化 SDK
        val sdkConfig = SDKConfig.builder()
            .setLogLevel(LogLevel.DEBUG)
            .setConnectTimeout(10_000)
            .setReadTimeout(10_000)
            .build()
        JxCameraSDK.init(application, sdkConfig)

        // 2. 注册网络监听
        JxCameraSDK.getInstance().registerNetworkCallback()
        JxCameraSDK.getInstance().getJxNetworkManager()
            .addNetworkStateListener(this)
    }

    // 3. 监听网络状态
    override fun onNetworkConnected(network: Network, networkInfo: NetworkInfo) {
        if (networkInfo.ssid == "MyCamera" &&
            networkInfo.ipAddress?.startsWith("192.168.1") == true
        ) {
            currentNetwork = network
            connectToCamera()
        }
    }

    private fun connectToCamera() {
        lifecycleScope.launch(Dispatchers.IO) {
            // 验证相机
            val verifyConfig = HttpConfig(3_000, 3_000)
            val verifyResult = JxCameraSDK.getInstance()
                .verifyCamera(currentNetwork, verifyConfig)

            if (verifyResult.result == 0) {
                // 切换到相机
                val switchConfig = HttpConfig(40_000, 40_000)
                JxCameraSDK.getInstance().switchCamera(currentNetwork, switchConfig)

                // 获取工作模式
                val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()
                val workMode = communicator?.getCurrentWorkMode()

                withContext(Dispatchers.Main) {
                    toast("相机连接成功")
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        JxCameraSDK.getInstance().getJxNetworkManager()
            .removeNetworkStateListener(this)
        JxCameraSDK.getInstance().unregisterNetworkCallback()
    }
}
```

### 5.2 拍照功能

```kotlin
suspend fun takePhoto() {
    val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()

    // 确保在拍照模式
    val workMode = communicator?.getCurrentWorkMode()
    if (workMode?.mode != WorkMode.PhotoCapture) {
        communicator?.setWorkMode(WorkMode.PhotoCapture.name)
    }

    // 拍照
    val result = communicator?.setShutter(1)
    result?.onSuccess {
        if (it.result == 0) {
            toast("拍照成功")
        }
    }?.onFailure {
        toast("拍照失败：${it.message}")
    }
}
```

### 5.3 获取相册文件列表

```kotlin
suspend fun getGalleryFiles() {
    val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()

    // pageIndex: 页码 (从 0 开始)
    // type: 文件类型 (-1=全部，0=图片，1=视频)
    // pageSize: 每页数量
    val result = communicator?.getFilePage(0, -1, 16)

    result?.onSuccess { fileResult ->
        val files = fileResult.files
        Log.d(TAG, "文件数量：${files.size}")
        files.forEach { file ->
            Log.d(TAG, "文件：${file.fileName}, 大小：${file.fileSize}")
        }
    }?.onFailure {
        Log.e(TAG, "获取文件失败：${it.message}")
    }
}
```

### 5.4 下载文件

```kotlin
suspend fun downloadFile(fileId: String, savePath: String) {
    val communicator = JxCameraSDK.getInstance().getDeviceCommunicator()
    val baseUrl = JxCameraSDK.getInstance().getBaseUrl()

    val url = "$baseUrl/Storage?Download=$fileId"
    val result = communicator?.downloadFile(url, savePath)

    result?.onSuccess { file ->
        toast("下载成功：${file.absolutePath}")
    }?.onFailure {
        toast("下载失败：${it.message}")
    }
}
```

## 6. 注意事项

### 6.1 权限处理

- Android 10 以下需要申请存储权限。
- Android 12+ 需要蓝牙扫描和连接权限。
- Android 13+ 需要附近设备权限。
- 建议使用权限框架（如 `XXPermissions`）处理动态权限。

### 6.2 网络连接

- 相机 IP 地址通常以 `192.168.1.*` 开头。
- 验证阶段使用较短超时（3 秒），切换后使用较长超时（40 秒）。
- 需要监听网络状态变化并及时更新 UI。
- 高级Android 存在多个Network，需要使用是相机的Network，可以根据ssid和ip来校验



### 6.3 线程模型

- SDK 的 `verifyCamera`、`switchCamera` 等方法应在 `IO` 线程调用。
- 结果回调需要在主线程更新 UI。
- 使用 Kotlin 协程时注意 `Dispatcher` 切换。

### 6.4 生命周期管理

- 在 `onResume` 注册网络回调。
- 在 `onDestroy` 注销监听器和回调。
- 及时清理资源，避免内存泄漏。

### 6.5 SSL 配置

如果相机不支持 HTTPS，需要关闭 SSL：

```kotlin
JxCameraSDK.getInstance().setUseSSL(false)
```

### 6.6 常见错误码

| 错误码 | 含义              |
| ------ | ----------------- |
| `0`    | 成功              |
| `-210` | SSL 连接错误      |
| `-211` | 连接异常          |
| `-212` | 网络请求失败      |
| `-213` | JSON 解析失败     |
| `-214` | HTTP 响应码非 200 |

### 6.7 其他 

