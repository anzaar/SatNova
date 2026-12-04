package com.altaplay.receiver

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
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
            setStatus("ما زلنا نبحث عن Zen 4. يمكنك إعادة المحاولة أو إدخال عنوان IP يدوياً.")
            addAction("إدخال IP يدوياً", "manual") { manualIp() }
            addAction("إعادة البحث تلقائياً", "secondary") { Zen4SessionHub.restart(this) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildShell()
        setStatus("يجري البحث عن Zen 4 في الشبكات المحلية…")
        startConnectionService()
        Zen4SessionHub.attach(this, this, this)
        attached = true
        main.postDelayed(timeout, 20000L)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun panel(color: Int, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(18).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(30), dp(28), dp(30))
            setBackgroundColor(0xFF081426.toInt())
        }

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val mark = TextView(this).apply {
            text = "A"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF327BFF.toInt(), 0xFF7048D8.toInt())
            ).apply { cornerRadius = dp(14).toFloat() }
        }
        brandRow.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brand = TextView(this).apply {
            text = "AltaPlay Receiver"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(14), 0, 0, 0)
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(brand)

        val subtitle = TextView(this).apply {
            text = "إعداد الاتصال والتحكم بالريسيفر"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(0xFF9FB2CC.toInt())
            setPadding(0, dp(12), 0, dp(24))
        }

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = panel(0xFF12233B.toInt(), 0xFF263D5D.toInt())
        }
        val statusTitle = TextView(this).apply {
            text = "حالة الإعداد"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF72A7FF.toInt())
        }
        status = TextView(this).apply {
            textSize = 17f
            setTextColor(0xFFF1F5FB.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        statusCard.addView(statusTitle)
        statusCard.addView(status)

        actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(22), 0, 0)
        }

        val footer = TextView(this).apply {
            text = "استخدم أسهم الريموت للتنقل، ثم OK للتأكيد."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFF7186A3.toInt())
            setPadding(0, dp(24), 0, 0)
        }

        root.addView(brandRow, LinearLayout.LayoutParams(-1, -2))
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2))
        root.addView(statusCard, LinearLayout.LayoutParams(-1, -2))
        root.addView(actions, LinearLayout.LayoutParams(-1, -2))
        root.addView(footer, LinearLayout.LayoutParams(-1, -2))

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(0xFF081426.toInt())
            addView(root)
        })
    }

    private fun setStatus(message: String) {
        status.text = message
    }

    private fun addAction(label: String, style: String = "primary", action: () -> Unit) {
        val button = TextView(this).apply {
            text = label
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            minHeight = dp(58)
            setPadding(dp(22), dp(14), dp(22), dp(14))
            val normalColor = if (style == "primary") 0xFF173D70.toInt() else 0xFF14243A.toInt()
            background = panel(normalColor, 0xFF304967.toInt())
            stateListAnimator = null
            setOnFocusChangeListener { view, focused ->
                view.background = if (focused) {
                    GradientDrawable().apply {
                        setColor(0xFF1C4F8F.toInt())
                        cornerRadius = dp(18).toFloat()
                        setStroke(dp(3), 0xFF75B5FF.toInt())
                    }
                } else panel(normalColor, 0xFF304967.toInt())
                view.translationZ = if (focused) dp(5).toFloat() else 0f
            }
            setOnClickListener { action() }
        }
        actions.addView(button, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(10)
        })
        if (actions.childCount == 1) button.requestFocus()
    }

    private fun clearActions() = actions.removeAllViews()

    override fun state(connected: Boolean, message: String) {
        if (stage != Stage.SEARCH) return
        setStatus(if (connected) "تم العثور على Zen 4 والاتصال به." else message)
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
        setStatus(if (inputs.isEmpty())
            "لم يتمكن Android من عرض مداخل HDMI. تحقق من التوصيل ثم أعد الفحص."
        else "اختر مدخل HDMI الموصول بجهاز Zen 4:")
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
        if (inputs.isEmpty()) addAction("إعادة فحص مداخل HDMI", "secondary") { showHdmiChoices() }
    }

    private fun showAccessibilityStep() {
        stage = Stage.ACCESSIBILITY
        clearActions()
        setStatus("فعّل خدمة AltaPlay Receiver HDMI مرة واحدة لتمرير أزرار الريموت إلى Zen 4 عند مشاهدة HDMI.")
        addAction("فتح إعدادات إمكانية الوصول") {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        addAction("تحقق من تفعيل الخدمة", "secondary") { finishSetupIfReady() }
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
        bridgePrefs.edit().putBoolean("armed", true).putBoolean("hdmi_seen", false).apply()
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
                    setStatus("تم حفظ العنوان. يجري التحقق من هوية Zen 4…")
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