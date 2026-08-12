package com.himedia.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.himedia.remote.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), HidBluetoothService.HidCallback {

    companion object {
        private const val TAG = "MainActivity"
    }

    private lateinit var binding: ActivityMainBinding

    private var hidService: HidBluetoothService? = null
    private var serviceBound = false

    // 权限请求
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            Toast.makeText(this, "蓝牙权限已授予", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "需要蓝牙权限才能使用遥控器功能", Toast.LENGTH_LONG).show()
        }
    }

    // 开启蓝牙
    private val bluetoothEnableLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            Toast.makeText(this, "蓝牙已开启", Toast.LENGTH_SHORT).show()
        }
    }

    // Service 连接
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as HidBluetoothService.LocalBinder
            hidService = binder.getService()
            serviceBound = true
            hidService?.addCallback(this@MainActivity)
            updateConnectionStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            hidService = null
            serviceBound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        checkPermissions()
        bindService()
        setupUI()
        updateConnectionStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (serviceBound) {
            hidService?.removeCallback(this)
            unbindService(serviceConnection)
            serviceBound = false
        }
    }

    // ========== 权限检查 ==========

    private fun checkPermissions() {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            permissions.add(Manifest.permission.BLUETOOTH)
            permissions.add(Manifest.permission.BLUETOOTH_ADMIN)
        }

        val needRequest = permissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (needRequest) {
            permissionLauncher.launch(permissions.toTypedArray())
        }

        // 检查蓝牙是否开启
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter != null && !adapter.isEnabled) {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            bluetoothEnableLauncher.launch(intent)
        }
    }

    // ========== 绑定服务 ==========

    private fun bindService() {
        val intent = Intent(this, HidBluetoothService::class.java)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    // ========== UI 设置 ==========

    @SuppressLint("ClickableViewAccessibility")
    private fun setupUI() {
        // 刷新按钮
        binding.btnRefresh.setOnClickListener {
            checkBluetoothState()
        }

        // 断开按钮
        binding.btnDisconnect.setOnClickListener {
            hidService?.disconnect()
        }

        // ===== 方向键（触摸按下=按下，松开=释放）=====
        binding.btnUp.setOnTouchListener { _, event ->
            handleDirectionalTouch(event, HidConfig.KEY_UP)
            true
        }
        binding.btnDown.setOnTouchListener { _, event ->
            handleDirectionalTouch(event, HidConfig.KEY_DOWN)
            true
        }
        binding.btnLeft.setOnTouchListener { _, event ->
            handleDirectionalTouch(event, HidConfig.KEY_LEFT)
            true
        }
        binding.btnRight.setOnTouchListener { _, event ->
            handleDirectionalTouch(event, HidConfig.KEY_RIGHT)
            true
        }

        // ===== 确认键 (OK) =====
        binding.btnOk.setOnTouchListener { _, event ->
            handleKeyTouchDown(event) {
                hidService?.sendEnter()
            }
            true
        }

        // ===== 底部功能键 =====
        binding.btnHome.setOnClickListener { hidService?.sendHome() }
        binding.btnBack.setOnClickListener { hidService?.sendBack() }
        binding.btnMenu.setOnClickListener { hidService?.sendMenu() }
        binding.btnPower.setOnClickListener { hidService?.sendPower() }

        // ===== 媒体控制 =====
        binding.btnPlayPause.setOnClickListener { hidService?.sendPlayPause() }
        binding.btnStop.setOnClickListener { hidService?.sendStop() }
        binding.btnNext.setOnClickListener { hidService?.sendNextTrack() }
        binding.btnPrev.setOnClickListener { hidService?.sendPrevTrack() }

        // ===== 音量控制 =====
        binding.btnVolUp.setOnClickListener { hidService?.sendVolumeUp() }
        binding.btnVolDown.setOnClickListener { hidService?.sendVolumeDown() }
        binding.btnMute.setOnClickListener { hidService?.sendMute() }

        // ===== 红蓝自定义键 =====
        binding.btnRed.setOnClickListener { hidService?.sendRedKey() }
        binding.btnBlue.setOnClickListener { hidService?.sendBlueKey() }

        // ===== 触控板区域 =====
        var lastX = 0f
        var lastY = 0f
        binding.touchpad.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                    performHapticFeedback(android.R.id.content)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.x - lastX).toInt().coerceIn(-127, 127).toByte()
                    val dy = (event.y - lastY).toInt().coerceIn(-127, 127).toByte()
                    lastX = event.x
                    lastY = event.y
                    if (dx != 0.toByte() || dy != 0.toByte()) {
                        hidService?.sendMouseMove(dx, dy)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    hidService?.sendMouseClick(1)
                }
            }
            true
        }
    }

    /**
     * 处理方向键的触摸事件
     */
    private fun handleDirectionalTouch(event: MotionEvent, key: Byte) {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                performHapticFeedback(android.R.id.content)
                hidService?.sendKey(key, true)
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                hidService?.sendKey(key, false)
            }
        }
    }

    /**
     * 处理单击型按键（按下即触发）
     */
    private fun handleKeyTouchDown(event: MotionEvent, action: () -> Unit) {
        if (event.action == MotionEvent.ACTION_DOWN) {
            performHapticFeedback(android.R.id.content)
            action()
        }
    }

    // ========== 蓝牙状态检查 ==========

    @SuppressLint("MissingPermission")
    private fun checkBluetoothState() {
        val adapter = BluetoothAdapter.getDefaultAdapter()

        if (adapter == null) {
            binding.tvStatus.text = "❌ 此设备不支持蓝牙"
            return
        }

        if (!adapter.isEnabled) {
            binding.tvStatus.text = "⚠️ 蓝牙未开启\n请在系统设置中开启蓝牙"
            // 请求开启蓝牙
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            bluetoothEnableLauncher.launch(intent)
            return
        }

        // 检查权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
                return
            }
        }

        // 显示已配对设备
        val bondedDevices = adapter.bondedDevices
        if (bondedDevices.isNullOrEmpty()) {
            binding.tvStatus.text = "⚠️ 未找到已配对设备\n请先在系统蓝牙设置中配对海美迪盒子"
            binding.tvDevices.text = ""
        } else {
            val deviceList = bondedDevices.joinToString("\n") { device ->
                "• ${device.name ?: "未知设备"} (${device.address})"
            }
            binding.tvDevices.text = deviceList

            // 自动连接第一个已配对设备
            val targetDevice = bondedDevices.firstOrNull {
                val name = (it.name ?: "").lowercase()
                name.contains("himedia") || name.contains("himedia") ||
                name.contains("q10") || name.contains("h7") ||
                name.contains("android") || name.contains("box")
            } ?: bondedDevices.first()

            binding.tvStatus.text = "📡 正在连接: ${targetDevice.name ?: "未知设备"}..."
            hidService?.connect(targetDevice)
        }
    }

    // ========== HidCallback 实现 ==========

    override fun onAppStatusChanged(registered: Boolean) {
        runOnUiThread {
            updateConnectionStatus()
            if (registered) {
                Toast.makeText(this, "✅ HID 设备注册成功", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onConnecting() {
        runOnUiThread {
            binding.tvStatus.text = "🔄 正在连接..."
        }
    }

    override fun onConnected(device: BluetoothDevice?) {
        runOnUiThread {
            binding.tvStatus.text = "✅ 已连接: ${device?.name ?: "未知设备"}"
            Toast.makeText(this, "已连接到 ${device?.name}", Toast.LENGTH_SHORT).show()
            binding.scrollRemote.visibility = android.view.View.VISIBLE
        }
    }

    override fun onDisconnected() {
        runOnUiThread {
            binding.tvStatus.text = "⚠️ 已断开连接"
            binding.scrollRemote.visibility = android.view.View.GONE
        }
    }

    private fun updateConnectionStatus() {
        val service = hidService
        if (service == null) {
            binding.tvStatus.text = "⏳ 服务未启动..."
            return
        }

        if (!service.isHidRegistered()) {
            binding.tvStatus.text = "⚠️ HID 设备未注册\n请确保：\n• Android 版本 ≥ 9.0\n• 蓝牙已开启\n• 已授予蓝牙权限"
            binding.scrollRemote.visibility = android.view.View.GONE
            return
        }

        if (service.isHidConnected()) {
            val device = service.getConnectedDevice()
            binding.tvStatus.text = "✅ 已连接: ${device?.name ?: "已连接"}"
            binding.scrollRemote.visibility = android.view.View.VISIBLE
        } else {
            binding.tvStatus.text = "📡 HID 已就绪\n请先在系统蓝牙设置中配对海美迪盒子\n然后点击「刷新设备」按钮"
            binding.scrollRemote.visibility = android.view.View.GONE
        }
    }
}
