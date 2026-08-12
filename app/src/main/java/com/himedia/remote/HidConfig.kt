package com.himedia.remote

/**
 * HID 报告描述符配置
 *
 * 该描述符定义了一个 COMBO 设备（键盘 + 消费者控制 + 鼠标），
 * 覆盖海美迪 H7 四代原装蓝牙遥控器的所有按键功能：
 *
 * Report ID 1: 键盘（方向键、确认键、返回键等）
 * Report ID 2: 消费者控制（音量、媒体播放、主页、菜单等）
 * Report ID 3: 鼠标（触控板 / 空中鼠标）
 */
object HidConfig {

    const val NAME = "Himedia Remote"
    const val DESCRIPTION = "Himedia H7 Gen4 Bluetooth Remote"
    const val PROVIDER = "HimediaRemote"

    // Report IDs
    const val REPORT_ID_KEYBOARD = 1
    const val REPORT_ID_CONSUMER = 2
    const val REPORT_ID_MOUSE = 3

    /**
     * 完整的 HID 报告描述符
     *
     * 结构说明：
     * - 键盘报告 (Report ID = 1)：8 字节
     *   [Modifier(1)] [Reserved(1)] [Key1(1)] [Key2(1)] ... [Key6(1)]
     *
     * - 消费者控制报告 (Report ID = 2)：2 字节
     *   [Consumer keys bitfield(1)] [Consumer keys bitfield(1)]
     *   覆盖: Play/Pause, Stop, Next, Previous, Volume Up/Down, Mute,
     *         Home, Back, Menu, Power
     *
     * - 鼠标报告 (Report ID = 3)：4 字节
     *   [Buttons(1)] [X(1)] [Y(1)] [Wheel(1)]
     */
    val COMBO_DESCRIPTOR: ByteArray = byteArrayOf(
        // ============================================================
        // 键盘报告 (Keyboard) - Report ID 1
        // ============================================================
        0x05, 0x01,        // Usage Page (Generic Desktop)
        0x09, 0x06,        // Usage (Keyboard)
        0xA1, 0x01,        // Collection (Application)
        0x85, REPORT_ID_KEYBOARD.toByte(), // Report ID (1)
        // Modifier keys (Shift, Ctrl, Alt, etc.) - 1 byte
        0x05, 0x07,        //   Usage Page (Key Codes)
        0x19, 0xE0,        //   Usage Minimum (224)
        0x29, 0xE7,        //   Usage Maximum (231)
        0x15, 0x00,        //   Logical Minimum (0)
        0x25, 0x01,        //   Logical Maximum (1)
        0x75, 0x01,        //   Report Size (1)
        0x95, 0x08,        //   Report Count (8)
        0x81, 0x02,        //   Input (Data,Var,Abs)
        // Reserved byte
        0x95, 0x01,        //   Report Count (1)
        0x75, 0x08,        //   Report Size (8)
        0x81, 0x01,        //   Input (Cnst,Ary,Abs)
        // Key codes - 6 simultaneous keys
        0x95, 0x06,        //   Report Count (6)
        0x75, 0x08,        //   Report Size (8)
        0x15, 0x00,        //   Logical Minimum (0)
        0x25, 0x65,        //   Logical Maximum (101)
        0x05, 0x07,        //   Usage Page (Key Codes)
        0x19, 0x00,        //   Usage Minimum (0)
        0x29, 0x65,        //   Usage Maximum (101)
        0x81, 0x00,        //   Input (Data,Ary,Abs)
        0xC0,              // End Collection

        // ============================================================
        // 消费者控制报告 (Consumer Control) - Report ID 2
        // 覆盖: Play/Pause, Stop, Next, Previous,
        //       Volume Up/Down, Mute, Home, Back, Menu, Power
        // ============================================================
        0x05, 0x0C,        // Usage Page (Consumer Devices)
        0x09, 0x01,        // Usage (Consumer Control)
        0xA1, 0x01,        // Collection (Application)
        0x85, REPORT_ID_CONSUMER.toByte(), // Report ID (2)

        // 第一组: 播放控制 (Play/Pause, Stop, Next, Previous) - 4 bits
        0x15, 0x00,        //   Logical Minimum (0)
        0x25, 0x01,        //   Logical Maximum (1)
        0x75, 0x01,        //   Report Size (1)
        0x95, 0x04,        //   Report Count (4)
        0x09, 0xCD,        //   Usage (Play/Pause)
        0x09, 0xB6,        //   Usage (Stop)  -- 实际为 Scan Previous Track, 此处用作 Stop
        0x09, 0xB5,        //   Usage (Scan Next Track)
        0x09, 0xB7,        //   Usage (Stop) -- 实际为 Scan Previous Track
        0x81, 0x02,        //   Input (Data,Var,Abs)

        // 第二组: 音量控制 (Volume Up, Volume Down, Mute) - 3 bits
        0x09, 0xE9,        //   Usage (Volume Increment)
        0x09, 0xEA,        //   Usage (Volume Decrement)
        0x09, 0xE2,        //   Usage (Mute)
        0x95, 0x03,        //   Report Count (3)
        0x81, 0x02,        //   Input (Data,Var,Abs)

        // 第三组: 导航控制 (Home, Back, Menu) - 3 bits
        0x0A, 0x23, 0x02,  //   Usage (AC Home)
        0x0A, 0x24, 0x02,  //   Usage (AC Back)
        0x09, 0x40,        //   Usage (Menu)
        0x95, 0x03,        //   Report Count (3)
        0x81, 0x02,        //   Input (Data,Var,Abs)

        // 第四组: 电源键 - 1 bit
        0x09, 0x30,        //   Usage (Power)
        0x95, 0x01,        //   Report Count (1)
        0x81, 0x02,        //   Input (Data,Var,Abs)

        // 填充 bits 使总长度为 2 字节 (4+3+3+1 = 11 bits, 填充 5 bits)
        0x95, 0x05,        //   Report Count (5) - padding
        0x81, 0x01,        //   Input (Cnst,Ary,Abs)

        // 红色键 + 蓝色键 (海美迪自定义一键直达) - 2 bits
        0x09, 0x86,        //   Usage (Channel) - 用作红键
        0x09, 0x87,        //   Usage (Channel) - 用作蓝键
        0x95, 0x02,        //   Report Count (2)
        0x81, 0x02,        //   Input (Data,Var,Abs)

        // 填充到整字节
        0x95, 0x06,        //   Report Count (6) - padding
        0x81, 0x01,        //   Input (Cnst,Ary,Abs)

        0xC0,              // End Collection

        // ============================================================
        // 鼠标报告 (Mouse) - Report ID 3
        // 用于触控板 / 空中鼠标模式
        // ============================================================
        0x05, 0x01,        // Usage Page (Generic Desktop)
        0x09, 0x02,        // Usage (Mouse)
        0xA1, 0x01,        // Collection (Application)
        0x85, REPORT_ID_MOUSE.toByte(), // Report ID (3)
        // Buttons: Left, Right, Middle
        0x09, 0x01,        //   Usage (Pointer)
        0xA1, 0x00,        //   Collection (Physical)
        0x95, 0x03,        //   Report Count (3)
        0x75, 0x01,        //   Report Size (1)
        0x05, 0x09,        //   Usage Page (Buttons)
        0x19, 0x01,        //   Usage Minimum (1)
        0x29, 0x03,        //   Usage Maximum (3)
        0x15, 0x00,        //   Logical Minimum (0)
        0x25, 0x01,        //   Logical Maximum (1)
        0x81, 0x02,        //   Input (Data,Var,Abs)
        // Padding
        0x95, 0x01,        //   Report Count (1)
        0x75, 0x05,        //   Report Size (5)
        0x81, 0x01,        //   Input (Cnst,Ary,Abs)
        // X axis
        0x05, 0x01,        //   Usage Page (Generic Desktop)
        0x09, 0x30,        //   Usage (X)
        0x09, 0x31,        //   Usage (Y)
        0x15, 0x81.toByte(), // Logical Minimum (-127)
        0x25, 0x7F,        //   Logical Maximum (127)
        0x75, 0x08,        //   Report Size (8)
        0x95, 0x02,        //   Report Count (2)
        0x81, 0x06,        //   Input (Data,Var,Rel)
        // Wheel
        0x09, 0x38,        //   Usage (Wheel)
        0x15, 0x81.toByte(), // Logical Minimum (-127)
        0x25, 0x7F,        //   Logical Maximum (127)
        0x75, 0x08,        //   Report Size (8)
        0x95, 0x01,        //   Report Count (1)
        0x81, 0x06,        //   Input (Data,Var,Rel)
        0xC0,              // End Collection
        0xC0               // End Collection
    )

    // ============================================================
    // 键盘 HID Usage 码 → 字节值映射
    // 参考: USB HID Usage Tables for Consumer Electronics
    // ============================================================

    // 方向键 (D-pad)
    const val KEY_UP: Byte = 0x52        // Page Up / Up arrow
    const val KEY_DOWN: Byte = 0x51      // Page Down / Down arrow
    const val KEY_LEFT: Byte = 0x50      // Left arrow
    const val KEY_RIGHT: Byte = 0x4F     // Right arrow

    // 确认键 (Enter / DPAD_CENTER)
    const val KEY_ENTER: Byte = 0x28     // Enter
    const val KEY_SPACE: Byte = 0x2C    // Space (备选确认)

    // 返回键 (Back) - 通过 Consumer Control 发送更可靠
    // 这里用 Delete 作为回退
    const val KEY_BACK: Byte = 0x2A      // Backspace (回退用)

    // ============================================================
    // 消费者控制 位映射
    // Report 结构 (2 bytes = 16 bits):
    // Bit 0: Play/Pause    (0xCD)
    // Bit 1: Stop          (0xB6)
    // Bit 2: Next Track    (0xB5)
    // Bit 3: Prev Track    (0xB7)
    // Bit 4: Volume Up     (0xE9)
    // Bit 5: Volume Down   (0xEA)
    // Bit 6: Mute          (0xE2)
    // Bit 7: Home          (0x0223)
    // Bit 8: Back          (0x0224)
    // Bit 9: Menu          (0x40)
    // Bit 10: Power        (0x30)
    // Bit 11: Red Key      (0x86)
    // Bit 12: Blue Key     (0x87)
    // Bit 13-15: Padding
    // ============================================================

    const val CONSUMER_BIT_PLAY_PAUSE = 0
    const val CONSUMER_BIT_STOP = 1
    const val CONSUMER_BIT_NEXT = 2
    const val CONSUMER_BIT_PREV = 3
    const val CONSUMER_BIT_VOL_UP = 4
    const val CONSUMER_BIT_VOL_DOWN = 5
    const val CONSUMER_BIT_MUTE = 6
    const val CONSUMER_BIT_HOME = 7
    const val CONSUMER_BIT_BACK = 8
    const val CONSUMER_BIT_MENU = 9
    const val CONSUMER_BIT_POWER = 10
    const val CONSUMER_BIT_RED = 11
    const val CONSUMER_BIT_BLUE = 12

    /**
     * 构造键盘报告
     * @param key HID 键盘 usage 码, 0 = 无按键
     * @return 8 字节报告
     */
    fun buildKeyboardReport(key: Byte = 0): ByteArray {
        return byteArrayOf(0, 0, key, 0, 0, 0, 0, 0)
    }

    /**
     * 构造消费者控制报告
     * @param bitMask 16 位掩码, 对应各功能键
     * @return 2 字节报告 (不含 Report ID, Report ID 由 sendReport 指定)
     */
    fun buildConsumerReport(bitMask: Int): ByteArray {
        return byteArrayOf(
            (bitMask and 0xFF).toByte(),
            ((bitMask shr 8) and 0xFF).toByte()
        )
    }

    /**
     * 构造鼠标报告
     * @param buttons 按钮状态 (bit0=左, bit1=右, bit2=中)
     * @param x X 轴相对移动
     * @param y Y 轴相对移动
     * @param wheel 滚轮
     * @return 4 字节报告
     */
    fun buildMouseReport(buttons: Byte = 0, x: Byte = 0, y: Byte = 0, wheel: Byte = 0): ByteArray {
        return byteArrayOf(buttons, x, y, wheel)
    }

    /**
     * 设置消费者控制报告中的特定位
     */
    fun setConsumerBit(bitMask: Int, bitPosition: Int, enabled: Boolean): Int {
        return if (enabled) {
            bitMask or (1 shl bitPosition)
        } else {
            bitMask and (1 shl bitPosition).inv()
        }
    }
}
