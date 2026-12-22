package com.azzam.azos.tv.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.azzam.azos.shared.model.RemoteActionType
import com.azzam.azos.shared.model.XiaomiRemoteButton
import com.azzam.azos.tv.TvMainActivity
import com.azzam.azos.tv.data.AzosBusEvent
import com.azzam.azos.tv.data.AzosRuntime

class AzosRemoteAccessibilityService : AccessibilityService() {

    private var lastHomeRedirectMs: Long = 0L

    private val stockLaunchers = setOf(
        "com.google.android.apps.tv.launcherx",
        "com.google.android.tvlauncher",
        "com.google.android.leanbacklauncher"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        AzosRuntime.init(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!AzosRuntime.config.value.overrideSystemHome) return

        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return

        val pkg = event.packageName?.toString().orEmpty()
            .ifBlank { rootInActiveWindow?.packageName?.toString().orEmpty() }

        if (pkg in stockLaunchers) {
            val now = System.currentTimeMillis()
            if (now - lastHomeRedirectMs > 450L) {
                lastHomeRedirectMs = now
                bringAzosToFront("")
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null || event.action != KeyEvent.ACTION_DOWN) return false

        // ADB-free Permanent Home Launcher: intercept remote Home button directly!
        if (event.keyCode == KeyEvent.KEYCODE_HOME && AzosRuntime.config.value.overrideSystemHome) {
            bringAzosToFront("")
            return true
        }

        val matchedButton = mapKeyCodeToXiaomiButton(event.keyCode) ?: return false
        val mapping = AzosRuntime.config.value.remoteMappings[matchedButton.name] ?: return false
        if (mapping.actionType == RemoteActionType.DEFAULT_SYSTEM) return false

        executeMappedAction(mapping.actionType, mapping.targetPackage)
        return true
    }

    private fun mapKeyCodeToXiaomiButton(keyCode: Int): XiaomiRemoteButton? {
        return when (keyCode) {
            KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_SEARCH ->
                XiaomiRemoteButton.MIC
            KeyEvent.KEYCODE_TV, KeyEvent.KEYCODE_GUIDE, 170 ->
                XiaomiRemoteButton.XIAOMI_TV_PLUS
            191, KeyEvent.KEYCODE_BUTTON_1 ->
                XiaomiRemoteButton.NETFLIX
            192, KeyEvent.KEYCODE_BUTTON_2 ->
                XiaomiRemoteButton.PRIME_VIDEO
            193, KeyEvent.KEYCODE_BUTTON_3 ->
                XiaomiRemoteButton.YOUTUBE
            KeyEvent.KEYCODE_ALL_APPS, 284 ->
                XiaomiRemoteButton.APPS
            else -> null
        }
    }

    private fun executeMappedAction(actionType: RemoteActionType, targetPackage: String) {
        when (actionType) {
            RemoteActionType.OPEN_APP -> {
                if (targetPackage.isNotBlank()) {
                    val launch = packageManager.getLeanbackLaunchIntentForPackage(targetPackage)
                        ?: packageManager.getLaunchIntentForPackage(targetPackage)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launch)
                        return
                    }
                }
            }
            RemoteActionType.OPEN_AI_ASSISTANT -> {
                bringAzosToFront("OPEN_ASSISTANT")
                AzosRuntime.emitEvent(AzosBusEvent.OpenAssistant)
            }
            RemoteActionType.TOGGLE_TURBO_MODE -> {
                AzosRuntime.emitEvent(AzosBusEvent.ToggleTurbo)
            }
            RemoteActionType.NEXT_QUOTE -> {
                AzosRuntime.emitEvent(AzosBusEvent.NextQuote)
            }
            RemoteActionType.OPEN_SETTINGS -> {
                bringAzosToFront("OPEN_SETTINGS")
                AzosRuntime.emitEvent(AzosBusEvent.OpenSettings)
            }
            RemoteActionType.ROTATE_WALLPAPER -> {
                AzosRuntime.emitEvent(AzosBusEvent.RotateWallpaper)
            }
            RemoteActionType.OPEN_REMOTE_MAPPER -> {
                bringAzosToFront("OPEN_REMOTE_MAPPER")
                AzosRuntime.emitEvent(AzosBusEvent.OpenRemoteMapper)
            }
            RemoteActionType.DEFAULT_SYSTEM -> Unit
        }
    }

    private fun bringAzosToFront(command: String) {
        val intent = Intent(this, TvMainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (command.isNotBlank()) putExtra("azos_command", command)
        }
        startActivity(intent)
    }
}
