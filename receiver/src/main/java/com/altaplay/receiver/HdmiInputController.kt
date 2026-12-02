package com.altaplay.receiver

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** Reuses the Android TV HDMI passthrough route already proven in SatNova TV Home. */
object HdmiInputController {
    private const val PREFS = "altaplay_receiver_setup"
    private const constInputKey = "selected_hdmi_input_id"

    fun inputs(context: Context): List<TvInputInfo> {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            ?: return emptyList()
        return manager.tvInputList.filter { it.type == TvInputInfo.TYPE_HDMI }
    }

    fun openSavedInput(context: Context): Boolean {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(constInputKey, null) ?: return false
        val input = inputs(context).firstOrNull { it.id == id } ?: return false
        return try {
            val uri = TvContract.buildChannelUriForPassthroughInput(input.id)
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) { false }
    }

    fun label(context: Context, input: TvInputInfo): String =
        input.loadLabel(context)?.toString()?.takeIf { it.isNotBlank() } ?: input.id
}