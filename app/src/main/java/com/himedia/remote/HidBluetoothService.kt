package com.himedia.remote

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.bluetooth.*
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ActivityCompat
import java.lang.reflect.Method
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * HID Bluetooth 服务（反射版）
 *
 * 使用反射调用 BluetoothHidDevice API，这样即使编译 SDK < 28 也能构建，
 * 运行时在 Android 9.0+ 设备上正常工作。
 *
 * 核心职责：
 * 1. 获取 BluetoothHidDevice Profile 代理
 * 2. 注册 HID 设备（SDP 配置）
 * 3. 管理连接状态
 * 4. 发送 HID 报告（键盘 / 消费者控制 / 鼠标）
 */
class HidBluetoothService : Service() {

    companion object {
        private const val TAG = "HidBluetoothService"

        // BluetoothProfile.HID_DEVICE constant
        const val HID_DEVICE_PROFILE = 4

        // Report types
        const val REPORT_TYPE_INPUT: Byte = 1
        const val REPORT_TYPE_OUTPUT: Byte = 2
        const val REPORT_TYPE_FEATURE: Byte = 3

        // Subclass constants
        const val SUBCLASS1_COMBO = 0x40  // Keyboard + Mouse + Consumer
    }

    private val binder = LocalBinder()
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    // Bluetooth 组件（用 Any? 存储反射获取的对象）
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var hidDevice: Any? = null  // 实际类型是 BluetoothHidDevice
    private var hostDevice: BluetoothDevice? = null

    // 反射 Method 缓存
    private var methodRegisterApp: Method? = null
    private var methodUnregisterApp: Method? = null
    private var methodConnect: Method? = null
    private var methodDisconnect: Method? = null
    private var methodSendReport: Method? = null
    private var methodGetConnectedDevices: Method? = null
    private var methodCloseProfileProxy: Method? = null

    // 状态
    @Volatile private var isRegistered = false
    @Volatile private var isConnected = false

    // 回调监听
    private val callbacks = mutableListOf<HidCallback>()

    // SDP 配置（用反射构造）
    private var sdpSettings: Any? = null
    private var outQos: Any? = null

    // HID 回调（用反射构造）
    private var hidCallback: Any? = null

    // Profile 服务监听（用反射构造）
    private var serviceListener: Any? = null

    // QoS 设置参数
    private val qosParams = arrayOf(
        0x01.toByte(),   // Service type: Best Effort
        800,              // Token rate
        9,                // Token bucket size
        0,                // Peak bandwidth (no limit)
        11250,            // Latency (microseconds)
        11250             // Delay variation
    )

    inner class LocalBinder : Binder() {
        fun getService(): HidBluetoothService = this@HidBluetoothService
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service onCreate, SDK_INT=${Build.VERSION.SDK_INT}")
        initReflection()
        initBluetooth()
    }

    override fun onBind(intent: Intent?): IBinder {
        return binder
    }

    override fun onDestroy() {
        super.onDestroy()
        disconnect()
        unregisterHidApp()
        try {
            val adapter = bluetoothAdapter
            val hid = hidDevice
            if (adapter != null && hid != null) {
                methodCloseProfileProxy?.invoke(adapter, HID_DEVICE_PROFILE, hid)
            }
        } catch (e: Exception) {
            Log.w(TAG, "closeProfileProxy failed: ${e.message}")
        }
        executor.shutdown()
        Log.d(TAG, "Service onDestroy")
    }

    // ========== 反射初始化 ==========

    private fun initReflection() {
        try {
            // 缓存所有需要反射调用的方法
            val hidClass = Class.forName("android.bluetooth.BluetoothHidDevice")
            val callbackClass = Class.forName("android.bluetooth.BluetoothHidDevice\$Callback")
            val listenerClass = Class.forName("android.bluetooth.BluetoothProfile\$ServiceListener")
            val sdpClass = Class.forName("android.bluetooth.BluetoothHidDeviceAppSdpSettings")
            val qosClass = Class.forName("android.bluetooth.BluetoothHidDeviceAppQosSettings")

            // BluetoothHidDevice methods
            methodRegisterApp = hidClass.getMethod(
                "registerApp",
                sdpClass, qosClass, qosClass,
                java.util.concurrent.Executor::class.java,
                callbackClass
            )
            methodUnregisterApp = hidClass.getMethod("unregisterApp")
            methodConnect = hidClass.getMethod("connect", BluetoothDevice::class.java)
            methodDisconnect = hidClass.getMethod("disconnect", BluetoothDevice::class.java)
            methodSendReport = hidClass.getMethod(
                "sendReport",
                BluetoothDevice::class.java,
                Byte::class.javaPrimitiveType,
                ByteArray::class.java
            )
            methodGetConnectedDevices = hidClass.getMethod("getConnectedDevices")
            methodCloseProfileProxy = BluetoothAdapter::class.java.getMethod(
                "closeProfileProxy",
                Int::class.javaPrimitiveType,
                BluetoothProfile::class.java
            )

            // 构造 SDP 设置
            val sdpCtor = sdpClass.getConstructor(
                String::class.java,  // name
                String::class.java,  // description
                String::class.java,  // provider
                Byte::class.javaPrimitiveType,  // subclass
                ByteArray::class.java   // descriptor
            )
            sdpSettings = sdpCtor.newInstance(
                HidConfig.NAME,
                HidConfig.DESCRIPTION,
                HidConfig.PROVIDER,
                SUBCLASS1_COMBO.toByte(),
                HidConfig.COMBO_DESCRIPTOR
            )

            // 构造 QoS 设置（output）
            val qosCtor = qosClass.getConstructor(
                Byte::class.javaPrimitiveType,  // service type
                Int::class.javaPrimitiveType,   // token rate
                Int::class.javaPrimitiveType,   // token bucket size
                Int::class.javaPrimitiveType,   // peak bandwidth
                Int::class.javaPrimitiveType,   // latency
                Int::class.javaPrimitiveType    // delay variation
            )
            outQos = qosCtor.newInstance(*qosParams)

            Log.d(TAG, "Reflection init successful")

        } catch (e: ClassNotFoundException) {
            Log.e(TAG, "BluetoothHidDevice class not found (need Android 9.0+): ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Reflection init failed: ${e.message}")
        }
    }

    // ========== 蓝牙初始化 ==========

    @SuppressLint("MissingPermission")
    private fun initBluetooth() {
        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter

        if (bluetoothAdapter == null) {
            Log.e(TAG, "Bluetooth not supported on this device")
            return
        }

        if (!bluetoothAdapter!!.isEnabled) {
            Log.w(TAG, "Bluetooth is not enabled")
        }

        // 构造 ServiceListener
        createServiceListener()
        registerServiceListener()
    }

    private fun createServiceListener() {
        try {
            val listenerClass = Class.forName("android.bluetooth.BluetoothProfile\$ServiceListener")

            // 使用 Proxy 创建动态代理
            val proxy = java.lang.reflect.Proxy.newProxyInstance(
                this.javaClass.classLoader,
                arrayOf(listenerClass),
                ServiceListenerInvocationHandler()
            )
            serviceListener = proxy

        } catch (e: Exception) {
            Log.e(TAG, "createServiceListener failed: ${e.message}")
        }
    }

    private fun registerServiceListener() {
        try {
            val adapter = bluetoothAdapter ?: return
            val method = adapter.javaClass.getMethod(
                "getProfileProxy",
                android.content.Context::class.java,
                Class.forName("android.bluetooth.BluetoothProfile\$ServiceListener"),
                Int::class.javaPrimitiveType
            )
            val result = method.invoke(adapter, this, serviceListener, HID_DEVICE_PROFILE)
            Log.d(TAG, "getProfileProxy result: $result")
        } catch (e: Exception) {
            Log.e(TAG, "registerServiceListener failed: ${e.message}")
        }
    }

    // ========== ServiceListener 处理器 ==========

    inner class ServiceListenerInvocationHandler : java.lang.reflect.InvocationHandler {
        override fun invoke(proxy: Any?, method: Method, args: Array<out Any?>?): Any {
            val methodName = method.name
            Log.d(TAG, "ServiceListener.$methodName called")

            when (methodName) {
                "onServiceConnected" -> {
                    val profile = args?.getOrNull(0) as? Int ?: -1
                    val proxy_obj = args?.getOrNull(1)
                    if (profile == HID_DEVICE_PROFILE && proxy_obj != null) {
                        hidDevice = proxy_obj
                        Log.d(TAG, "HID Device profile connected")
                        // 延迟一下确保 proxy 完全就绪
                        executor.execute {
                            Thread.sleep(500)
                            registerHidApp()
                        }
                    }
                }
                "onServiceDisconnected" -> {
                    val profile = args?.getOrNull(0) as? Int ?: -1
                    if (profile == HID_DEVICE_PROFILE) {
                        hidDevice = null
                        isRegistered = false
                        isConnected = false
                        Log.d(TAG, "HID Device profile disconnected")
                    }
                }
            }
            return Unit
        }
    }

    // ========== HID Callback 处理器 ==========

    inner class CallbackInvocationHandler : java.lang.reflect.InvocationHandler {
        override fun invoke(proxy: Any?, method: Method, args: Array<out Any?>?): Any {
            val methodName = method.name
            Log.d(TAG, "Callback.$methodName called")

            when (methodName) {
                "onAppStatusChanged" -> {
                    val registered = args?.getOrNull(1) as? Boolean ?: false
                    isRegistered = registered
                    Log.d(TAG, "App status: registered=$registered")
                    callbacks.forEach { it.onAppStatusChanged(registered) }
                }
                "onConnectionStateChanged" -> {
                    val device = args?.getOrNull(0) as? BluetoothDevice
                    val state = args?.getOrNull(1) as? Int ?: 0
                    when (state) {
                        BluetoothProfile.STATE_CONNECTED -> {
                            isConnected = true
                            hostDevice = device
                            Log.d(TAG, "HID connected to: ${device?.name}")
                            callbacks.forEach { it.onConnected(device) }
                        }
                        BluetoothProfile.STATE_DISCONNECTED -> {
                            isConnected = false
                            Log.d(TAG, "HID disconnected")
                            callbacks.forEach { it.onDisconnected() }
                        }
                        BluetoothProfile.STATE_CONNECTING -> {
                            Log.d(TAG, "HID connecting...")
                            callbacks.forEach { it.onConnecting() }
                        }
                    }
                }
                "onGetReport" -> {
                    Log.d(TAG, "onGetReport")
                }
                "onSetReport" -> {
                    Log.d(TAG, "onSetReport")
                }
                "onReportError" -> {
                    Log.w(TAG, "onReportError")
                }
            }
            return Unit
        }
    }

    // ========== HID 应用注册 ==========

    private fun registerHidApp() {
        try {
            val hid = hidDevice ?: return
            val sdp = sdpSettings ?: return
            val qos = outQos

            // 创建 Callback 代理
            val callbackClass = Class.forName("android.bluetooth.BluetoothHidDevice\$Callback")
            val callbackProxy = java.lang.reflect.Proxy.newProxyInstance(
                this.javaClass.classLoader,
                arrayOf(callbackClass),
                CallbackInvocationHandler()
            )
            hidCallback = callbackProxy

            val result = methodRegisterApp?.invoke(
                hid, sdp, null, qos, executor, callbackProxy
            )
            Log.d(TAG, "registerApp result: $result")

        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException during registerApp: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "registerApp failed: ${e.message}")
        }
    }

    private fun unregisterHidApp() {
        try {
            val hid = hidDevice ?: return
            methodUnregisterApp?.invoke(hid)
            isRegistered = false
            isConnected = false
        } catch (e: Exception) {
            Log.w(TAG, "unregisterApp failed: ${e.message}")
        }
    }

    // ========== 连接管理 ==========

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        val hid = hidDevice ?: run {
            Log.e(TAG, "HID device not ready")
            return
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "BLUETOOTH_CONNECT permission not granted")
            return
        }

        // 先确保已配对
        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            Log.d(TAG, "Device not paired, attempting to pair...")
            try {
                device.createBond()
            } catch (e: Exception) {
                Log.w(TAG, "createBond failed: ${e.message}")
            }
        }

        try {
            val result = methodConnect?.invoke(hid, device)
            Log.d(TAG, "connect result: $result")
        } catch (e: Exception) {
            Log.e(TAG, "connect failed: ${e.message}")
        }
    }

    fun disconnect() {
        val hid = hidDevice
        val device = hostDevice
        if (hid != null && device != null) {
            try {
                methodDisconnect?.invoke(hid, device)
            } catch (e: Exception) {
                Log.w(TAG, "disconnect failed: ${e.message}")
            }
        }
    }

    // ========== 发送报告 ==========

    @SuppressLint("MissingPermission")
    private fun sendReportInternal(reportId: Int, report: ByteArray) {
        val hid = hidDevice ?: return
        val device = hostDevice ?: run {
            Log.w(TAG, "No host device connected")
            return
        }

        try {
            val result = methodSendReport?.invoke(
                hid, device, reportId.toByte(), report
            ) as? Boolean
            if (result == false) {
                Log.w(TAG, "sendReport(reportId=$reportId) returned false")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "sendReport failed: ${e.message}")
        }
    }

    /**
     * 发送键盘按键事件
     */
    fun sendKey(key: Byte, pressed: Boolean = true) {
        val report = HidConfig.buildKeyboardReport(if (pressed) key else 0)
        sendReportInternal(HidConfig.REPORT_ID_KEYBOARD, report)
    }

    /**
     * 发送按键单击（按下+释放）
     */
    fun sendKeyClick(key: Byte) {
        sendKey(key, true)
        executor.execute {
            Thread.sleep(50)
            sendKey(key, false)
        }
    }

    /**
     * 发送消费者控制按键
     */
    fun sendConsumerKey(bitPosition: Int) {
        // 按下
        var mask = HidConfig.setConsumerBit(0, bitPosition, true)
        sendReportInternal(HidConfig.REPORT_ID_CONSUMER, HidConfig.buildConsumerReport(mask))

        // 延迟后释放
        executor.execute {
            Thread.sleep(50)
            mask = HidConfig.setConsumerBit(0, bitPosition, false)
            sendReportInternal(HidConfig.REPORT_ID_CONSUMER, HidConfig.buildConsumerReport(mask))
        }
    }

    /**
     * 发送鼠标移动
     */
    fun sendMouseMove(dx: Byte, dy: Byte, buttons: Byte = 0) {
        val report = HidConfig.buildMouseReport(buttons, dx, dy, 0)
        sendReportInternal(HidConfig.REPORT_ID_MOUSE, report)
    }

    /**
     * 发送鼠标点击
     */
    fun sendMouseClick(button: Byte = 1) {
        sendMouseMove(0, 0, button)
        executor.execute {
            Thread.sleep(30)
            sendMouseMove(0, 0, 0)
        }
    }

    // ========== 便捷方法 ==========

    fun sendDirectionUp() = sendKeyClick(HidConfig.KEY_UP)
    fun sendDirectionDown() = sendKeyClick(HidConfig.KEY_DOWN)
    fun sendDirectionLeft() = sendKeyClick(HidConfig.KEY_LEFT)
    fun sendDirectionRight() = sendKeyClick(HidConfig.KEY_RIGHT)
    fun sendEnter() = sendKeyClick(HidConfig.KEY_ENTER)

    fun sendHome() = sendConsumerKey(HidConfig.CONSUMER_BIT_HOME)
    fun sendBack() = sendConsumerKey(HidConfig.CONSUMER_BIT_BACK)
    fun sendMenu() = sendConsumerKey(HidConfig.CONSUMER_BIT_MENU)
    fun sendPower() = sendConsumerKey(HidConfig.CONSUMER_BIT_POWER)

    fun sendVolumeUp() = sendConsumerKey(HidConfig.CONSUMER_BIT_VOL_UP)
    fun sendVolumeDown() = sendConsumerKey(HidConfig.CONSUMER_BIT_VOL_DOWN)
    fun sendMute() = sendConsumerKey(HidConfig.CONSUMER_BIT_MUTE)

    fun sendPlayPause() = sendConsumerKey(HidConfig.CONSUMER_BIT_PLAY_PAUSE)
    fun sendStop() = sendConsumerKey(HidConfig.CONSUMER_BIT_STOP)
    fun sendNextTrack() = sendConsumerKey(HidConfig.CONSUMER_BIT_NEXT)
    fun sendPrevTrack() = sendConsumerKey(HidConfig.CONSUMER_BIT_PREV)

    fun sendRedKey() = sendConsumerKey(HidConfig.CONSUMER_BIT_RED)
    fun sendBlueKey() = sendConsumerKey(HidConfig.CONSUMER_BIT_BLUE)

    // ========== 状态查询 ==========

    fun isHidRegistered(): Boolean = isRegistered
    fun isHidConnected(): Boolean = isConnected
    fun getConnectedDevice(): BluetoothDevice? = hostDevice

    fun getHidDevice(): Any? = hidDevice

    // ========== 回调注册 ==========

    fun addCallback(callback: HidCallback) {
        callbacks.add(callback)
    }

    fun removeCallback(callback: HidCallback) {
        callbacks.remove(callback)
    }

    /**
     * HID 状态回调接口
     */
    interface HidCallback {
        fun onAppStatusChanged(registered: Boolean) {}
        fun onConnecting() {}
        fun onConnected(device: BluetoothDevice?) {}
        fun onDisconnected() {}
    }
}
