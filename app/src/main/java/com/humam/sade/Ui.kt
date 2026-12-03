package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

/** Tema, yazı tipi ve boyut. */
object Look {
    val FONTS = arrayOf(
        "Hafif" to "sans-serif-light",
        "İnce" to "sans-serif-thin",
        "Normal" to "sans-serif",
        "Dar" to "sans-serif-condensed",
        "Serif" to "serif",
        "Daktilo" to "monospace"
    )
    val SIZES = arrayOf("Küçük", "Normal", "Büyük")
    val THEMES = arrayOf("Siyah", "Beyaz")

    var bg = Color.BLACK
    var fg = Color.WHITE
    var gray = Color.rgb(138, 138, 138)
    var dim = Color.rgb(70, 70, 70)
    var font: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    var thin: Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    var scale = 1f
    var dialogTheme = android.R.style.Theme_DeviceDefault_Dialog_Alert
    var card = Color.rgb(20, 20, 20)
    /** Yalnızca ayarlarda "açık" durumunu göstermek için. */
    var accent = Color.rgb(77, 141, 255)
    var cardStroke = Color.rgb(34, 34, 34)

    fun load() {
        if (Db.theme == 1) {
            bg = Color.WHITE; fg = Color.BLACK
            gray = Color.rgb(105, 105, 105); dim = Color.rgb(180, 180, 180)
            dialogTheme = android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
            card = Color.rgb(243, 243, 243); cardStroke = Color.rgb(228, 228, 228)
            accent = Color.rgb(26, 102, 232)
        } else {
            bg = Color.BLACK; fg = Color.WHITE
            gray = Color.rgb(138, 138, 138); dim = Color.rgb(70, 70, 70)
            dialogTheme = android.R.style.Theme_DeviceDefault_Dialog_Alert
            card = Color.rgb(20, 20, 20); cardStroke = Color.rgb(34, 34, 34)
            accent = Color.rgb(77, 141, 255)
        }
        font = Typeface.create(FONTS[Db.font.coerceIn(0, FONTS.size - 1)].second, Typeface.NORMAL)
        scale = floatArrayOf(0.88f, 1f, 1.15f)[Db.textSize.coerceIn(0, 2)]
    }

    @Suppress("DEPRECATION")
    fun applyWindow(a: Activity) {
        val w = a.window
        w.decorView.setBackgroundColor(bg)
        if (android.os.Build.VERSION.SDK_INT < 35) {
            w.statusBarColor = bg
            w.navigationBarColor = bg
        }
        val light = Db.theme == 1
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            w.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            w.decorView.systemUiVisibility = if (light)
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else 0
        }
    }
}

/** Tüm ekranların tabanı: veriyi ve temayı yükler. */
abstract class BaseActivity : Activity() {
    protected val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Db.init(this)
        Look.load()
        Look.applyWindow(this)
        setupInsets()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { onBack() }
        }
    }

    /** Geri hareketi/tuşu. Varsayılan: ekranı kapat. */
    open fun onBack() { finish() }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() { onBack() }

    /**
     * Android 15+ (hedef API 35+) ekranı kenardan kenara çizer. İçeriği durum çubuğu,
     * gezinme çubuğu ve klavye kadar içeri alırız; arka plan çubukların altına uzanır.
     */
    private fun setupInsets() {
        if (android.os.Build.VERSION.SDK_INT < 30) return
        window.setDecorFitsSystemWindows(false)
        val content = findViewById<android.view.ViewGroup>(android.R.id.content)
        content.setOnApplyWindowInsetsListener { v, ins ->
            val bars = ins.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            val ime = ins.getInsets(android.view.WindowInsets.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            ins
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.label(s: String, size: Float, color: Int = Look.fg): TextView =
    TextView(this).apply {
        text = s
        textSize = size * Look.scale
        setTextColor(color)
        typeface = Look.font
    }

/** Koyu, ikonsuz kart zemini. */
fun Context.cardBg(radiusDp: Int = 18): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dp(radiusDp).toFloat()
    setColor(Look.card)
    setStroke(dp(1), Look.cardStroke)
}

fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

fun Context.goHome() {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { startActivity(i) } catch (_: Exception) { }
}

fun Context.safeStart(i: Intent) {
    try {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        toast("Açılamadı")
    }
}

fun Activity.choose(title: String, items: List<String>, onPick: (Int) -> Unit) {
    AlertDialog.Builder(this, Look.dialogTheme)
        .setTitle(title)
        .setItems(items.toTypedArray()) { _, which -> onPick(which) }
        .show()
}

fun Activity.ask(title: String, initial: String, onOk: (String) -> Unit) {
    val et = EditText(this).apply {
        setText(initial)
        setSelection(initial.length)
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
    AlertDialog.Builder(this, Look.dialogTheme)
        .setTitle(title)
        .setView(et)
        .setNegativeButton("Vazgeç", null)
        .setPositiveButton("Tamam") { _, _ -> onOk(et.text.toString().trim()) }
        .show()
}

/**
 * Kısıtı gevşeten her işlem bu onaydan geçer: düğme belirli bir süre sonra açılır.
 * Amaç yasaklamak değil, anlık isteği kararla değiştirmek.
 */
fun Activity.slowConfirm(title: String, msg: String, seconds: Int = 20, quick: Boolean = false, onOk: () -> Unit) {
    // Kilit yetkisi açıksa bekleme yerine PIN sorulur.
    if (Db.pinOn) {
        askPin("$title\n\nBu işlem PIN gerektiriyor.") { pin ->
            if (Db.checkPin(pin)) onOk() else toast("PIN yanlış")
        }
        return
    }
    // Ayarlarda bekleme kapalıysa (varsayılan): ayar düzenlemede doğrudan, diğerlerinde tek dokunuş onay
    if (!Db.slowSettings) {
        if (quick) { onOk(); return }
        AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle(title)
            .apply { if (msg.isNotEmpty()) setMessage(msg) }
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Onayla") { _, _ -> onOk() }
            .show()
        return
    }
    val d = AlertDialog.Builder(this, Look.dialogTheme)
        .setTitle(title)
        .setMessage(msg)
        .setNegativeButton("Vazgeç", null)
        .setPositiveButton("Onayla") { _, _ -> onOk() }
        .create()
    d.show()
    val btn = d.getButton(AlertDialog.BUTTON_POSITIVE) ?: return
    btn.isEnabled = false
    val h = Handler(Looper.getMainLooper())
    var left = seconds
    val r = object : Runnable {
        override fun run() {
            if (!d.isShowing) return
            if (left <= 0) { btn.text = "Onayla"; btn.isEnabled = true; return }
            btn.text = "Onayla ($left)"
            left--
            h.postDelayed(this, 1000)
        }
    }
    h.post(r)
}

fun Activity.askPin(title: String, onOk: (String) -> Unit) {
    val et = EditText(this).apply {
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        hint = "PIN"
    }
    AlertDialog.Builder(this, Look.dialogTheme)
        .setTitle(title)
        .setView(et)
        .setNegativeButton("Vazgeç", null)
        .setPositiveButton("Tamam") { _, _ -> onOk(et.text.toString()) }
        .show()
}

/** Açıkken mavi, kapalıyken gri anahtar. */
fun android.widget.Switch.tintOnOff() {
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    thumbTintList = android.content.res.ColorStateList(states, intArrayOf(Look.accent, Look.gray))
    trackTintList = android.content.res.ColorStateList(states, intArrayOf(
        Color.argb(110, Color.red(Look.accent), Color.green(Look.accent), Color.blue(Look.accent)),
        Look.dim
    ))
}
