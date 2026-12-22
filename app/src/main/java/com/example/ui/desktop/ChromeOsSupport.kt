package com.example.ui.desktop

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.view.InputDevice
import android.view.KeyCharacterMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

enum class DesktopShortcutAction {
    NEW_CHAT,
    OPEN_MODEL_PICKER,
    OPEN_PARAMETERS,
    OPEN_SERVERS,
    OPEN_SYSTEM_PROMPTS,
    ESCAPE
}

object ChromeOsSupport {
    private const val FEATURE_CHROMIUM_ARC = "org.chromium.arc"
    private const val FEATURE_CHROMIUM_ARC_DEVICE_MANAGEMENT = "org.chromium.arc.device_management"
    private const val FEATURE_PC = "android.hardware.type.pc"

    fun isChromeOsOrDesktop(context: Context): Boolean {
        val pm = context.packageManager ?: return false
        return pm.hasSystemFeature(FEATURE_CHROMIUM_ARC) ||
            pm.hasSystemFeature(FEATURE_CHROMIUM_ARC_DEVICE_MANAGEMENT) ||
            pm.hasSystemFeature(FEATURE_PC)
    }

    fun hasPhysicalKeyboard(configuration: Configuration): Boolean {
        return configuration.keyboard == Configuration.KEYBOARD_QWERTY &&
            configuration.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
    }

    fun isFromPhysicalKeyboard(event: KeyEvent): Boolean {
        val deviceId = event.nativeKeyEvent.deviceId
        if (deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        val device = InputDevice.getDevice(deviceId) ?: return false
        return !device.isVirtual
    }

    /**
     * Returns true if the given key event in the chat composer should trigger "Send".
     * - Ctrl+Enter / Meta+Enter always sends.
     * - Plain Enter (without Shift/Alt/Ctrl/Meta) sends on ChromeOS or physical keyboards;
     *   Shift+Enter inserts a newline.
     */
    fun shouldSendOnEnterKey(
        event: KeyEvent,
        isDesktopEnvironment: Boolean
    ): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
        if (!isEnter) return false

        if ((event.isCtrlPressed || event.isMetaPressed) && !event.isAltPressed) {
            return true
        }
        val plainEnter = !event.isShiftPressed && !event.isAltPressed &&
            !event.isCtrlPressed && !event.isMetaPressed
        if (!plainEnter) return false

        return isDesktopEnvironment || isFromPhysicalKeyboard(event)
    }

    /**
     * Maps global ChromeOS/desktop keyboard shortcuts to high-level app actions.
     */
    fun resolveGlobalShortcut(event: KeyEvent): DesktopShortcutAction? {
        if (event.type != KeyEventType.KeyDown) return null

        if (event.key == Key.Escape &&
            !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed
        ) {
            return DesktopShortcutAction.ESCAPE
        }

        val hasPrimaryModifier = (event.isCtrlPressed || event.isMetaPressed) && !event.isAltPressed
        if (!hasPrimaryModifier) return null

        return when {
            event.key == Key.N && !event.isShiftPressed -> DesktopShortcutAction.NEW_CHAT
            event.key == Key.K && !event.isShiftPressed -> DesktopShortcutAction.OPEN_MODEL_PICKER
            event.key == Key.Comma && !event.isShiftPressed -> DesktopShortcutAction.OPEN_PARAMETERS
            event.key == Key.S && event.isShiftPressed -> DesktopShortcutAction.OPEN_SERVERS
            event.key == Key.P && event.isShiftPressed -> DesktopShortcutAction.OPEN_SYSTEM_PROMPTS
            else -> null
        }
    }

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
