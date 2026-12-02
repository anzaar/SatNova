package com.altaplay.receiver

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
        startConnectionService()
        getSharedPreferences("zen4_hdmi_bridge", MODE_PRIVATE).edit().putBoolean("armed", true).apply()
        if (!HdmiInputController.openSavedInput(this)) {
            prefs.edit().putBoolean("setup_complete", false).apply()
            Toast.makeText(this, "يرجى إعادة اختيار مدخل HDMI", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SetupActivity::class.java))
        }
        finish()
    }

    private fun startConnectionService() {
        val intent = Intent(this, AltaPlayConnectionService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        } catch (_: Exception) { }
    }
}