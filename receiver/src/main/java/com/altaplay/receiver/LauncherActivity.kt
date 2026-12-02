package com.altaplay.receiver

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.satnova.alpha.AltaPlayConnectionService

/** Silent normal launch: start the persistent connection and route straight to saved HDMI. */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("altaplay_receiver_setup", MODE_PRIVATE)
        if (!prefs.getBoolean("setup_complete", false)) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }
        if (!accessibilityEnabled()) {
            Toast.makeText(this, "فعّل خدمة AltaPlay Receiver HDMI لاستعمال ريموت Zen 4", Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            finish()
            return
        }
        startConnectionService()
        getSharedPreferences("zen4_hdmi_bridge", MODE_PRIVATE).edit()
            .putBoolean("armed", true)
            .putBoolean("hdmi_seen", false)
            .putLong("armed_since", System.currentTimeMillis())
            .apply()
        if (!HdmiInputController.openSavedInput(this)) {
            prefs.edit().putBoolean("setup_complete", false).apply()
            Toast.makeText(this, "يرجى إعادة اختيار مدخل HDMI", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SetupActivity::class.java))
        }
        finish()
    }

    private fun accessibilityEnabled(): Boolean {
        val expected = ComponentName(this, com.satnova.alpha.AltaPlayHdmiRemoteService::class.java)
        val enabled = Settings.Secure.getString(contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any {
            it.equals(expected.flattenToString(), true) || it.equals(expected.flattenToShortString(), true)
        }
    }

    private fun startConnectionService() {
        val intent = Intent(this, AltaPlayConnectionService::class.java)
        try { if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent) }
        catch (_: Exception) { }
    }
}