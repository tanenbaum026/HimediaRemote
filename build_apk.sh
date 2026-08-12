#!/bin/bash
# ============================================================
# 海美迪遥控器 App - 一键构建脚本
# 使用前请确保已安装：
#   1. JDK 17+
#   2. Android SDK (cmdline-tools)
#   3. 已接受 SDK 许可证
# ============================================================

set -e

echo "============================================"
echo "  海美迪 H7 四代 蓝牙遥控器 - APK 构建"
echo "============================================"
echo ""

# 检查 JDK
if ! command -v java &> /dev/null; then
    echo "❌ 未找到 Java，请先安装 JDK 17+"
    exit 1
fi
echo "✅ Java: $(java -version 2>&1 | head -1)"

# 检查 Android SDK
if [ -z "$ANDROID_HOME" ] && [ -z "$ANDROID_SDK_ROOT" ]; then
    echo "⚠️  未设置 ANDROID_HOME 或 ANDROID_SDK_ROOT"
    echo "   请设置后重试，例如："
    echo "   export ANDROID_HOME=/path/to/android-sdk"
    exit 1
fi

SDK_ROOT="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
echo "✅ Android SDK: $SDK_ROOT"

# 安装所需 SDK 组件
echo ""
echo "📦 检查并安装 SDK 组件..."
echo "y" | "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" \
    "platforms;android-34" \
    "build-tools;34.0.0" \
    "platform-tools" 2>&1 | tail -3

# 接受许可证
echo "y" | "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --licenses 2>&1 | tail -3

# 构建
echo ""
echo "🔨 开始构建..."
cd "$(dirname "$0")"

# 给 gradlew 执行权限（如果存在）
chmod +x gradlew 2>/dev/null || true

# 使用 gradlew 或系统 gradle
if [ -f "gradlew" ]; then
    ./gradlew clean assembleDebug
else
    gradle clean assembleDebug
fi

# 检查输出
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK_PATH" ]; then
    echo ""
    echo "============================================"
    echo "  ✅ 构建成功！"
    echo "  APK 位置: $(pwd)/$APK_PATH"
    echo "  APK 大小: $(du -h "$APK_PATH" | cut -f1)"
    echo "============================================"
    echo ""
    echo "📱 安装到手机："
    echo "   adb install -r $APK_PATH"
    echo ""
    echo "📤 手动安装："
    echo "   将 APK 文件传到手机，点击安装即可"
else
    echo ""
    echo "❌ 构建失败，未找到 APK 文件"
    echo "   请检查错误信息并重试"
    exit 1
fi
