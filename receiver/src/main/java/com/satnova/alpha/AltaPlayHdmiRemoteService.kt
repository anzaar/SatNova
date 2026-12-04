package com.satnova.alpha

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.altaplay.receiver.HdmiInputController

/**
 * AltaPlay adaptation of the proven SatNova TV Home v0.5.12 HDMI bridge.
 * Key forwarding is active only while the configured HDMI viewer is on screen; there is no timer.
 * HOME, TV input/source, volume, mute, power and Settings remain TV-controlled.
 */
open class AltaPlayHdmiRemoteService : AccessibilityService() {
    private val prefs by lazy { getSharedPreferences("zen4_hdmi_bridge", Context.MODE_PRIVATE) }
    private val setup by lazy { getSharedPreferences("altaplay_receiver_setup", Context.MODE_PRIVATE) }
    private var currentPackage = ""
    private val swallowed = mutableSetOf<Int>()
    private var textKeyConsumed = false
    private var redKeyConsumed = false
    private var greenKeyConsumed = false

    private fun approvedViewer(pkg: String): Boolean {
        if (pkg.isBlank() || pkg == packageName) return false
        val known = listOf(
            "com.android.tv",
            "com.google.android.tv",
            "com.droidlogic.tv",
            "com.mediatek.wwtv.tvcenter",
            "com.mediatek.tv",
            "com.tcl.tv"
        )
        return pkg in known || pkg == prefs.getString("confirmed_hdmi_package", "")
    }

    private fun armValid(): Boolean =
        setup.getBoolean("setup_complete", false) && prefs.getBoolean("armed", false)

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
        prefs.edit().putBoolean("service_active", true).apply()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event?.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isBlank() || !setup.getBoolean("setup_complete", false)) return

        currentPackage = pkg

        // Arm automatically whenever Android reports the configured HDMI viewer,
        // regardless of whether the user entered it through AltaPlay, another
        // launcher, or the TV's native SOURCE menu. No timeout is used:
        // forwarding follows the foreground HDMI viewer and stops when it leaves.
        if (approvedViewer(pkg)) {
            prefs.edit().putBoolean("armed", true).putBoolean("hdmi_seen", true)
                .putString("observed_viewer_package", pkg).apply()
            return
        }

        if (!armValid()) return

        if (pkg == packageName) {
            // Returning from a verified HDMI viewer ends the forwarding session.
            if (prefs.getBoolean("hdmi_seen", false)) {
                prefs.edit().putBoolean("armed", false).putBoolean("hdmi_seen", false).apply()
                swallowed.clear()
            }
        } else if (pkg !in listOf(
                "com.android.systemui",
                "com.android.settings",
                "com.google.android.tvlauncher",
                "com.google.android.apps.tv.launcherx"
            )) {
            if (approvedViewer(pkg)) {
                prefs.edit().putBoolean("hdmi_seen", true).apply()
            } else if (prefs.getBoolean("hdmi_seen", false)) {
                // Never keep forwarding after leaving the approved HDMI viewer.
                prefs.edit().putBoolean("armed", false).putBoolean("hdmi_seen", false).apply()
                swallowed.clear()
            }
            prefs.edit().putString("observed_viewer_package", pkg).apply()
        }
    }

    private fun startConnectionService() {
        val intent = Intent(this, AltaPlayConnectionService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        } catch (_: Exception) { }
    }

    /** Launch the installed Android TV edition of Shahid on the television itself. */
    private fun launchShahid(): Boolean {
        for (pkg in listOf("net.mbc.shahidTV", "net.mbc.shahid")) {
            val launch = packageManager.getLaunchIntentForPackage(pkg) ?: continue
            try {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
                return true
            } catch (_: Exception) { }
        }
        return false
    }

    private fun handleRed(event: KeyEvent): Boolean {
        if (!setup.getBoolean("setup_complete", false)) return false
        if (event.action == KeyEvent.ACTION_UP) {
            val consumed = redKeyConsumed
            redKeyConsumed = false
            return consumed
        }
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.repeatCount > 0) return redKeyConsumed
        val opened = HdmiInputController.openSavedInput(this)
        if (opened) {
            prefs.edit().putBoolean("armed", true).putBoolean("hdmi_seen", false).apply()
            startConnectionService()
            redKeyConsumed = true
        }
        return opened
    }

    private fun handleGreen(event: KeyEvent): Boolean {
        if (!setup.getBoolean("setup_complete", false)) return false
        if (event.action == KeyEvent.ACTION_UP) {
            val consumed = greenKeyConsumed
            greenKeyConsumed = false
            return consumed
        }
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.repeatCount > 0) return greenKeyConsumed
        val launched = launchShahid()
        if (launched) greenKeyConsumed = true
        return launched
    }

    private fun mapKey(code: Int): Int? = when (code) {
        // G-MScreen 1040 remote values: yellow/menu=6, blue/audio shortcut=54.
        KeyEvent.KEYCODE_PROG_BLUE -> 54
        KeyEvent.KEYCODE_PROG_YELLOW -> 6
        KeyEvent.KEYCODE_PAGE_UP -> 35
        KeyEvent.KEYCODE_PAGE_DOWN -> 36
        KeyEvent.KEYCODE_DPAD_UP -> 1
        KeyEvent.KEYCODE_DPAD_DOWN -> 2
        KeyEvent.KEYCODE_DPAD_LEFT -> 3
        KeyEvent.KEYCODE_DPAD_RIGHT -> 4
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> 5
        KeyEvent.KEYCODE_MENU -> 6
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> 7
        KeyEvent.KEYCODE_CHANNEL_UP -> 69
        KeyEvent.KEYCODE_CHANNEL_DOWN -> 70
        KeyEvent.KEYCODE_GUIDE -> 32
        in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_1 + 13
        KeyEvent.KEYCODE_0 -> 12
        in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_1 + 13
        KeyEvent.KEYCODE_NUMPAD_0 -> 12
        else -> null
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false

        // Red and green are television-level shortcuts, not receiver commands.
        if (event.keyCode == KeyEvent.KEYCODE_PROG_RED) return handleRed(event)
        if (event.keyCode == KeyEvent.KEYCODE_PROG_GREEN) return handleGreen(event)

        if (!armValid()) return false

        if (event.keyCode in listOf(
                KeyEvent.KEYCODE_HOME,
                KeyEvent.KEYCODE_TV_INPUT,
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_MUTE,
                KeyEvent.KEYCODE_POWER,
                KeyEvent.KEYCODE_SLEEP,
                KeyEvent.KEYCODE_SETTINGS,
                KeyEvent.KEYCODE_APP_SWITCH
            )) return false

        // TEXT is a dedicated HDMI shortcut. It works from AltaPlay Receiver's
        // own screen and from the confirmed HDMI viewer, but not inside unrelated apps.
        if (event.keyCode == KeyEvent.KEYCODE_TV_TELETEXT &&
            (currentPackage == packageName || approvedViewer(currentPackage))) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount > 0) return textKeyConsumed
                val opened = HdmiInputController.openSavedInput(this)
                textKeyConsumed = opened
                if (opened) startConnectionService()
                return opened
            }
            if (event.action == KeyEvent.ACTION_UP) {
                val consumed = textKeyConsumed
                textKeyConsumed = false
                return consumed
            }
            return false
        }

        val mapped = mapKey(event.keyCode) ?: return false
        val permitted = approvedViewer(currentPackage)
        if (event.action == KeyEvent.ACTION_UP) return swallowed.remove(event.keyCode)
        if (event.action != KeyEvent.ACTION_DOWN) return false

        prefs.edit()
            .putString("last_viewer", currentPackage)
            .putInt("last_tv_key", event.keyCode)
            .putInt("last_zen_key", mapped)
            .putBoolean("last_key_approved", permitted)
            .apply()

        if (!permitted) return false
        if (event.repeatCount > 0 && event.repeatCount % 3 != 0) {
            return swallowed.contains(event.keyCode)
        }
        val sent = Zen4SessionHub.sendRemoteKey(mapped)
        prefs.edit().putString(
            "last_forward_result",
            if (sent) "Envoyée" else "Zen 4 non connecté"
        ).apply()
        if (sent) swallowed.add(event.keyCode)
        return sent
    }

    override fun onInterrupt() { }

    override fun onDestroy() {
        swallowed.clear()
        redKeyConsumed = false
        greenKeyConsumed = false
        prefs.edit().putBoolean("service_active", false).putBoolean("armed", false).apply()
        super.onDestroy()
    }
}

/** Compatibility component name retained from the proven v0.5.12 HDMI bridge. */
class Zen4HdmiRemoteService : AltaPlayHdmiRemoteService()
