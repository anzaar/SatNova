package com.satnova.alpha

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

/** Restores the user's already-configured receiver connection after TV boot or app update. */
class AltaPlayBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val setup = context.getSharedPreferences("altaplay_receiver_setup", Context.MODE_PRIVATE)
        val bridge = context.getSharedPreferences("zen4_hdmi_bridge", Context.MODE_PRIVATE)
        if (!setup.getBoolean("setup_complete", false) ||
            !bridge.getBoolean("armed", false)) return

        val expected = ComponentName(context, AltaPlayHdmiRemoteService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').any {
            it.equals(expected.flattenToString(), true) ||
                it.equals(expected.flattenToShortString(), true)
        }
        if (!enabled) return

        val service = Intent(context, AltaPlayConnectionService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(service)
            } else {
                context.startService(service)
            }
        } catch (_: Exception) { }
    }
}
