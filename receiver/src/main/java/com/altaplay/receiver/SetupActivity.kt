package com.altaplay.receiver

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.satnova.alpha.AltaPlayConnectionService
import com.satnova.alpha.AltaPlayHdmiRemoteService
import com.satnova.alpha.Zen4Client
import com.satnova.alpha.Zen4SessionHub

/** One-time guided setup. The normal launcher stays invisible after setup. */
internal class SetupActivity : Activity(), Zen4Client.Listener {
    private enum class Stage { SEARCH, HDMI, ACCESSIBILITY }
    private var stage = Stage.SEARCH
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var actions: LinearLayout
    private var attached = false
    private val main = Handler(Looper.getMainLooper())
    private val setupPrefs by lazy { getSharedPreferences("altaplay_receiver_setup", MODE_PRIVATE) }
    private val bridgePrefs by lazy { getSharedPreferences("zen4_hdmi_bridge", MODE_PRIVATE) }
    private val timeout = Runnable {
        if (stage == Stage.SEARCH) {
            status.text = "ما زلنا نبحث عن Zen 4. يمكنك إعادة المحاولة أو إدخال عنوان IP يدوياً."
            addAction("إدخال IP يدوياً") { manualIp() }
            addAction("إعادة البحث تلقائياً") { Zen4SessionHub.restart(this) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildShell()
        status.text = "يجري البحث عن Zen 4 في الشبكات المحلية…"
        startConnectionService()
        Zen4SessionHub.attach(this, this, this)
        attached = true
        main.postDelayed(timeout, 20000L)
    }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(36, 28, 36, 28)
            setBackgroundColor(0xFF07152F.toInt())
        }
        val title = TextView(this).apply {
            text = "AltaPlay"
            textSize = 30f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 18f
            setTextColor(0xFFE6EDF8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(actions, LinearLayout.LayoutParams(-1, -2))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun addAction(label: String, action: () -> Unit) {
        val button = TextView(this).apply {
            text = label
            textSize = 17f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(22, 16, 22, 16)
            setBackgroundColor(0xFF124A9D.toInt())
            setOnClickListener { action() }
        }
        actions.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 10 })
        if (actions.childCount == 1) button.requestFocus()
    }

    private fun clearActions() = actions.removeAllViews()

    override fun state(connected: Boolean, message: String) {
        if (stage != Stage.SEARCH) return
        status.text = if (connected) "تم العثور على Zen 4 والاتصال به." else message
        if (connected) {
            main.removeCallbacks(timeout)
            showHdmiChoices()
        }
    }
    override fun catalogue(channels: List<com.satnova.alpha.ZenChannel>) {}
    override fun playing(channelId: String) {}
    override fun tuneConfirmed(channel: com.satnova.alpha.ZenChannel) {}
    override fun tuneFailed(channel: com.satnova.alpha.ZenChannel, reason: String) {}

    private fun showHdmiChoices() {
        stage = Stage.HDMI
        clearActions()
        val inputs = HdmiInputController.inputs(this)
        status.text = if (inputs.isEmpty())
            "لم يتمكن Android من عرض مداخل HDMI. تحقق من التوصيل ثم أعد الفحص."
        else "اختر مدخل HDMI الموصول بجهاز Zen 4:"
        inputs.forEach { input ->
            addAction(HdmiInputController.label(this, input)) {
                setupPrefs.edit()
                    .putString("selected_hdmi_input_id", input.id)
                    .putString("confirmed_hdmi_package", input.serviceInfo?.packageName.orEmpty())
                    .apply()
                bridgePrefs.edit().putString("confirmed_hdmi_package", input.serviceInfo?.packageName.orEmpty()).apply()
                showAccessibilityStep()
            }
        }
        if (inputs.isEmpty()) addAction("إعادة فحص مداخل HDMI") { showHdmiChoices() }
    }

    private fun showAccessibilityStep() {
        stage = Stage.ACCESSIBILITY
        clearActions()
        status.text = "فعّل خدمة AltaPlay Receiver HDMI مرة واحدة لتمرير أزرار الريموت إلى Zen 4 عند مشاهدة HDMI."
        addAction("فتح إعدادات إمكانية الوصول") {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        addAction("تحقق من تفعيل الخدمة") { finishSetupIfReady() }
        if (accessibilityEnabled()) finishSetupIfReady()
    }

    override fun onResume() {
        super.onResume()
        if (stage == Stage.ACCESSIBILITY) finishSetupIfReady()
    }

    private fun accessibilityEnabled(): Boolean {
        val expected = ComponentName(this, AltaPlayHdmiRemoteService::class.java)
        val enabled = Settings.Secure.getString(contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any {
            it.equals(expected.flattenToString(), true) || it.equals(expected.flattenToShortString(), true)
        }
    }

    private fun finishSetupIfReady() {
        if (stage != Stage.ACCESSIBILITY) return
        if (!accessibilityEnabled()) {
            Toast.makeText(this, "يجب تفعيل خدمة AltaPlay Receiver HDMI أولاً", Toast.LENGTH_LONG).show()
            return
        }
        setupPrefs.edit().putBoolean("setup_complete", true).apply()
        bridgePrefs.edit()
            .putBoolean("armed", true)
            .putBoolean("hdmi_seen", false)
            .putLong("armed_since", System.currentTimeMillis())
            .apply()
        startConnectionService()
        if (!HdmiInputController.openSavedInput(this)) {
            Toast.makeText(this, "تعذر فتح مدخل HDMI المحدد. أعد اختيار المدخل.", Toast.LENGTH_LONG).show()
            setupPrefs.edit().putBoolean("setup_complete", false).apply()
            showHdmiChoices()
            return
        }
        finish()
    }

    private fun manualIp() {
        val input = EditText(this).apply { hint = "مثال: 192.168.1.2"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("عنوان IP لجهاز Zen 4").setView(input)
            .setPositiveButton("اتصال") { _, _ ->
                val host = input.text.toString().trim()
                if (Zen4SessionHub.setHost(host)) {
                    status.text = "تم حفظ العنوان. يجري التحقق من هوية Zen 4…"
                    Zen4SessionHub.restart(this)
                } else Toast.makeText(this, "عنوان IP محلي غير صالح", Toast.LENGTH_LONG).show()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun startConnectionService() {
        val intent = Intent(this, AltaPlayConnectionService::class.java)
        try { if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent) }
        catch (_: Exception) { }
    }

    override fun onDestroy() {
        main.removeCallbacks(timeout)
        if (attached) Zen4SessionHub.detach(this)
        attached = false
        super.onDestroy()
    }
}