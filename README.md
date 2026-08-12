# 海美迪 H7 四代 蓝牙遥控器 App

一款 Android 手机 App，通过蓝牙 HID 协议模拟海美迪 H7 四代原装蓝牙遥控器的所有按键功能。

## 功能特性

### ✅ 完全支持（标准蓝牙 HID）
| 按键 | 说明 |
|------|------|
| ⏻ 电源键 | 开关机 |
| ▲▼◀▶ 方向键 | 上下左右导航 |
| OK 确认键 | 确认/选择 |
| ⌂ 主页键 | 返回主界面 |
| ← 返回键 | 返回上一级 |
| ☰ 菜单键 | 调出菜单 |
| 🔊 音量 + / - | 音量调节 |
| 🔇 静音键 | 静音切换 |
| ⏯ 播放/暂停 | 媒体控制 |
| ⏹ 停止 | 停止播放 |
| ⏭ 下一曲 | 下一首 |
| ⏮ 上一曲 | 上一首 |
| 🔴 红键 | 一键直达（自定义） |
| 🔵 蓝键 | 一键直达（自定义） |

### 🖱️ 额外功能
- **触控板模式**：手指在触控区域滑动 = 鼠标移动，点击 = 确认
- 替代了原装遥控器的"空中鼠标"功能

### ⚠️ 部分支持
- **语音键**：由于海美迪语音协议未公开，语音功能需要通过盒子端内置语音入口实现

## 技术原理

```
┌─────────────┐         Bluetooth HID          ┌─────────────┐
│  Android    │  ──────────────────────────▶   │  海美迪 H7  │
│  手机 App   │    标准 HID 报告协议           │   四代盒子   │
└─────────────┘                                └─────────────┘
```

App 利用 Android 9.0+ 开放的 `BluetoothHidDevice` API，将手机注册为一个标准的蓝牙 HID 输入设备（类似蓝牙键盘/鼠标），通过发送标准 HID 报告来模拟遥控器按键。

### HID 报告描述符结构

| Report ID | 类型 | 字节数 | 功能 |
|-----------|------|--------|------|
| 1 | Keyboard | 8 | 方向键、确认键、功能键 |
| 2 | Consumer Control | 2 | 音量、媒体、主页、菜单、电源、红蓝键 |
| 3 | Mouse | 4 | 触控板鼠标 |

## 使用说明

### 前置条件
- **手机**：Android 9.0 及以上
- **机顶盒**：海美迪 H7 四代（或其他支持蓝牙 HID 输入的 Android 设备）
- **蓝牙**：手机蓝牙已开启

### 配对步骤

1. **盒子端准备**
   - 进入 设置 → 蓝牙遥控 → 添加设备
   - 盒子进入配对等待状态

2. **手机端操作**
   - 打开本 App
   - 确保手机蓝牙已开启
   - 在系统蓝牙设置中搜索并配对海美迪盒子
   - 配对成功后，App 会自动连接

3. **开始使用**
   - 连接成功后，遥控界面自动显示
   - 点击对应按钮即可控制盒子

### 红蓝键设置

在盒子端进入 设置 → 一键直达，为红键和蓝键分别设置快捷功能（如打开直播软件、视频App等）。

## 项目结构

```
HimediaRemote/
├── build.gradle                    # 根级 Gradle 配置
├── settings.gradle                 # 项目设置
├── README.md                      # 本文件
├── gradle/wrapper/
│   └── gradle-wrapper.properties  # Gradle 版本配置
└── app/
    ├── build.gradle               # App 模块配置
    ├── proguard-rules.pro        # 混淆规则
    └── src/main/
        ├── AndroidManifest.xml    # 清单文件
        ├── java/com/himedia/remote/
        │   ├── HimediaRemoteApp.kt    # Application 类
        │   ├── HidConfig.kt           # HID 描述符 & 键码映射
        │   ├── HidBluetoothService.kt # 核心蓝牙 HID 服务
        │   └── MainActivity.kt        # 主界面 & 事件处理
        └── res/
            ├── layout/
            │   └── activity_main.xml  # 遥控界面布局
            ├── values/
            │   ├── strings.xml
            │   ├── colors.xml
            │   └── themes.xml
            └── mipmap-hdpi/          # 图标资源
```

## 构建方法

### 方式一：Android Studio（推荐）
1. 用 Android Studio 打开本项目文件夹
2. 等待 Gradle 同步完成
3. 点击 **Build → Build Bundle(s) / APK(s) → Build APK(s)**
4. 构建完成后，APK 位于 `app/build/outputs/apk/debug/app-debug.apk`

### 方式二：命令行构建
```bash
# 1. 安装 Android SDK（需要 Android SDK 34 + Build Tools 34.0.0）
# 2. 设置环境变量
export ANDROID_HOME=/path/to/android-sdk
export PATH=$PATH:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin

# 3. 接受许可证
yes | sdkmanager --licenses

# 4. 构建
cd HimediaRemote
./gradlew assembleDebug

# 5. APK 输出位置
ls app/build/outputs/apk/debug/
```

### 方式三：一键构建脚本
```bash
chmod +x build_apk.sh
./build_apk.sh
```

## 故障排查

| 问题 | 解决方案 |
|------|----------|
| App 提示"HID 设备未注册" | 确保手机 Android 版本 ≥ 9.0，蓝牙已开启 |
| 搜不到盒子 | 盒子需进入"添加设备"配对模式 |
| 配对成功但按键无响应 | 检查盒子端是否识别为输入设备；尝试重新配对 |
| 某些键不生效 | 海美迪不同固件版本键码可能有差异，可在盒子端 `/system/usr/keylayout/HIMEDIA.kl` 查看实际映射 |
| 连接不稳定 | 确保手机与盒子距离在 7 米内，无遮挡 |

## 开发说明

### 核心 API
- `BluetoothHidDevice`：Android 9.0+ 提供的 HID 设备模拟 API
- `BluetoothHidDeviceAppSdpSettings`：SDP 服务描述配置
- `BluetoothHidDevice.Callback`：连接状态 & 报告回调

### 关键实现要点
1. **HID 描述符**必须正确定义 Report ID 和 Usage Page
2. **按键发送**需要先发"按下"报告，再发"释放"报告（全 0）
3. **Consumer Control** 的 Home/Back 使用 0x0223/0x0224（AC 用法）
4. **配对**需要先建立蓝牙绑定（BOND_BONDED）再连接 HID

## 参考资源

- [Android BluetoothHidDevice 官方文档](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice)
- [USB HID Usage Tables](https://www.usb.org/sites/default/files/hut1_5.pdf)
- [Android TV 遥控器键值映射规范](https://source.android.com/docs/compatibility/5.0/android-5.0-cdd)

## License

MIT License
