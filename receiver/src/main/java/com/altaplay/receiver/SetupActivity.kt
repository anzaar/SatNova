package com.altaplay.receiver

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.satnova.alpha.AltaPlayConnectionService
import com.satnova.alpha.Zen4HdmiRemoteService
import com.satnova.alpha.Zen4Client
import com.satnova.alpha.Zen4SessionHub

/** One-time setup UI. Normal launches stay silent and route directly to the saved HDMI input. */
internal class SetupActivity : Activity(), Zen4Client.Listener {
    private enum class Stage { SEARCH, HDMI, ACCESSIBILITY }
    private var stage = Stage.SEARCH
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var stepLabel: TextView
    private lateinit var actions: LinearLayout
    private var attached = false
    private val main = Handler(Looper.getMainLooper())
    private val setupPrefs by lazy { getSharedPreferences("altaplay_receiver_setup", MODE_PRIVATE) }
    private val bridgePrefs by lazy { getSharedPreferences("zen4_hdmi_bridge", MODE_PRIVATE) }

    private val timeout = Runnable {
        if (stage == Stage.SEARCH) {
            status.text = "لم نعثر على Zen 4 بعد. تحقق من اتصاله بالشبكة نفسها ثم أعد المحاولة."
            addAction("إدخال عنوان IP يدوياً", secondary = true) { manualIp() }
            addAction("إعادة البحث", primary = true) { Zen4SessionHub.restart(this) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildShell()
        showStage(Stage.SEARCH, "يجري البحث عن جهاز Zen 4 في الشبكة المحلية…")
        startConnectionService()
        Zen4SessionHub.attach(this, this, this)
        attached = true
        main.postDelayed(timeout, 20000L)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, stroke: Int = Color.TRANSPARENT, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun buildShell() {
        window.statusBarColor = Color.rgb(7, 18, 43)
        window.navigationBarColor = Color.rgb(7, 18, 43)
        val navy = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.rgb(7, 18, 43), Color.rgb(12, 35, 76))
        )
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(42), dp(28), dp(42), dp(24))
            background = navy
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.altaplay_receiver_mark)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "AltaPlay"
            },
            LinearLayout.LayoutParams(dp(68), dp(68))
        )
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, 0, 0)
        }
        brand.addView(text("AltaPlay Receiver", 25f, Color.WHITE, true))
        brand.addView(text("إعداد الاتصال لأول مرة", 14f, 0xFFB8C8E2.toInt()).apply {
            setPadding(0, dp(4), 0, 0)
        })
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(26)
        })

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(25), dp(28), dp(25))
            background = rounded(0xFFF8FAFD.toInt(), 0xFFDCE6F2.toInt(), 22)
        }
        stepLabel = text("الخطوة 1 من 3  ·  الاتصال", 13f, 0xFF2456A6.toInt(), true)
        panel.addView(stepLabel)
        status = text("", 19f, 0xFF17263B.toInt(), true).apply {
            gravity = Gravity.CENTER_VERTICAL
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(15), 0, dp(20))
        }
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        val divider = View(this).apply { setBackgroundColor(0xFFE2E9F1.toInt()) }
        panel.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))
        actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, 0)
        }
        panel.addView(actions, LinearLayout.LayoutParams(-1, -2))
        root.addView(panel, LinearLayout.LayoutParams(-1, -2))

        root.addView(
            text(
                "بعد اكتمال الإعداد، يعمل AltaPlay Receiver في الخلفية دون واجهة ظاهرة.",
                13f,
                0xFFB8C8E2.toInt()
            ).apply {
                gravity = Gravity.CENTER
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(dp(12), dp(22), dp(12), 0)
            },
            LinearLayout.LayoutParams(-1, -2)
        )

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(root)
        }
        setContentView(scroll)
    }

    private fun showStage(next: Stage, message: String) {
        stage = next
        stepLabel.text = when (next) {
            Stage.SEARCH -> "الخطوة 1 من 3  ·  الاتصال"
            Stage.HDMI -> "الخطوة 2 من 3  ·  مدخل التلفاز"
            Stage.ACCESSIBILITY -> "الخطوة 3 من 3  ·  التحكم بالريموت"
        }
        status.text = message
        clearActions()
    }

    private fun addAction(label: String, primary: Boolean = false, secondary: Boolean = false, action: () -> Unit) {
        val button = TextView(this).apply {
            text = label
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (primary) Color.WHITE else 0xFF1D3557.toInt())
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            minHeight = dp(52)
            setPadding(dp(18), dp(13), dp(18), dp(13))
            background = rounded(
                if (primary) 0xFF1858B8.toInt() else if (secondary) 0xFFEAF1FA.toInt() else Color.WHITE,
                if (primary) Color.TRANSPARENT else 0xFFD8E2EF.toInt(),
                13
            )
            setOnFocusChangeListener { view, focused ->
                view.background = rounded(
                    if (primary) {
                        if (focused) 0xFF3477D8.toInt() else 0xFF1858B8.toInt()
                    } else {
                        if (focused) 0xFFDCEAFF.toInt() else if (secondary) 0xFFEAF1FA.toInt() else Color.WHITE
                    },
                    if (focused) 0xFF77A9EA.toInt() else if (primary) Color.TRANSPARENT else 0xFFD8E2EF.toInt(),
                    13
                )
            }
            setOnClickListener { action() }
        }
        actions.addView(button, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = if (actions.childCount == 0) 0 else dp(10)
        })
        if (actions.childCount == 1) button.requestFocus()
    }

    private fun clearActions() = actions.removeAllViews()

    override fun state(connected: Boolean, message: String) {
        if (stage != Stage.SEARCH) return
        status.text = if (connected) "تم العثور على Zen 4 والاتصال به بنجاح." else message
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
        showStage(Stage.HDMI, "")
        val inputs = HdmiInputController.inputs(this)
        status.text = if (inputs.isEmpty())
            "لم يتمكن التلفاز من عرض مداخل HDMI. تحقق من توصيل Zen 4 ثم أعد الفحص."
        else "اختر مدخل HDMI الموصول بجهاز Zen 4:"
        inputs.forEach { input ->
            addAction(HdmiInputController.label(this, input)) {
                setupPrefs.edit()
                    .putString("selected_hdmi_input_id", input.id)
                    .putString("confirmed_hdmi_package", input.serviceInfo?.packageName.orEmpty())
                    .apply()
                bridgePrefs.edit()
                    .putString("confirmed_hdmi_package", input.serviceInfo?.packageName.orEmpty())
                    .apply()
                showAccessibilityStep()
            }
        }
        if (inputs.isEmpty()) {
            addAction("إعادة فحص مداخل HDMI", primary = true) { showHdmiChoices() }
        }
    }

    private fun showAccessibilityStep() {
        showStage(
            Stage.ACCESSIBILITY,
            "فعّل خدمة AltaPlay Receiver HDMI مرة واحدة حتى تنتقل أزرار الريموت المخصصة إلى Zen 4 أثناء استخدام مدخل HDMI."
        )
        addAction("فتح إعدادات إمكانية الوصول", secondary = true) {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        addAction("تحقق من تفعيل الخدمة", primary = true) { finishSetupIfReady() }
        if (accessibilityEnabled()) finishSetupIfReady()
    }

    override fun onResume() {
        super.onResume()
        if (stage == Stage.ACCESSIBILITY) finishSetupIfReady()
    }

    private fun accessibilityEnabled(): Boolean {
        val expected = ComponentName(this, Zen4HdmiRemoteService::class.java)
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any {
            it.equals(expected.flattenToString(), true) ||
                it.equals(expected.flattenToShortString(), true)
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
        val input = EditText(this).apply {
            hint = "مثال: 192.168.1.2"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("عنوان IP لجهاز Zen 4")
            .setView(input)
            .setPositiveButton("اتصال") { _, _ ->
                val host = input.text.toString().trim()
                if (Zen4SessionHub.setHost(host)) {
                    status.text = "تم حفظ العنوان. يجري التحقق من هوية Zen 4…"
                    Zen4SessionHub.restart(this)
                } else {
                    Toast.makeText(this, "عنوان IP محلي غير صالح", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun startConnectionService() {
        val intent = Intent(this, AltaPlayConnectionService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        main.removeCallbacks(timeout)
        if (attached) Zen4SessionHub.detach(this)
        attached = false
        super.onDestroy()
    }
}
