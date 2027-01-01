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
    val THEMES = arrayOf("Siyah", "Beyaz", "Renkli koyu", "Renkli açık", "Bahar", "Bahar açık", "Çerçeve", "Canlı", "Bahçe")
    /** Bahçe: Ahiret Yolum'un manzarası bütün sayfaların arkasında (Canlı'nın cam kartlarıyla) */
    const val BAHCE = 8
    val bahce: Boolean get() = Db.theme == BAHCE

    /** Renkli temalarda uygulama ikonları gösterilir. */
    val icons: Boolean get() = when (Db.flagInt("iconMode")) { 1 -> true; 2 -> false; else -> Db.theme >= 2 }
    val light: Boolean get() = Db.theme == 1 || Db.theme == 3 || Db.theme == 5
    /** Bahar teması: her alanın kartı kendi açık tonunda (çerçeve ve hafif dolgu) */
    val pastel: Boolean get() = Db.theme >= 4
    /** Çerçeve teması: kartın içi koyu kalır, yalnızca çerçevesi alanın renginde (tanıtım ekranındaki gibi) */
    val frame: Boolean get() = Db.theme == 6
    /** Canlı tema: renk geçişli ya da fotoğraflı arka plan, cam gibi yarı saydam kartlar */
    val wall: Boolean get() = Db.theme == 7 || Db.theme == BAHCE
    /** Özel tasarım: Ayarlar › Tema'dan açılır; açıkken kartlara dokununca renk değişir, basılı tutunca seçilir */
    val paintMode: Boolean get() = colored && Db.flag("designMode")

    /** Alanlar ve varsayılan tonları (SWATCH sırası) */
    val AREAS = listOf("ibadet" to "Namaz, ibadet", "kuran" to "Kur'an, meal", "dua" to "Dua, zikir", "ilim" to "İlim, hadis, kitap",
        "kardes" to "Kardeşlik, infak", "gorev" to "Görevler", "uyari" to "Hatırlatma, uyarı", "genel" to "Diğer kartlar")
    private val AREA_DEFAULT = mapOf("ibadet" to 0, "kuran" to 1, "dua" to 2, "ilim" to 3, "kardes" to 4, "gorev" to 5, "uyari" to 6, "genel" to 7)
    val SWATCH: List<Pair<String, Int>> get() = BASE_SWATCH + runCatching { Basari.unlocked() }.getOrDefault(emptyList())
    private val BASE_SWATCH = listOf("Yeşil" to Color.rgb(110, 200, 150), "Mavi" to Color.rgb(110, 170, 240), "Mor" to Color.rgb(175, 145, 235),
        "Sarı" to Color.rgb(235, 200, 95), "Pembe" to Color.rgb(240, 130, 150), "Turkuaz" to Color.rgb(80, 195, 200),
        "Turuncu" to Color.rgb(245, 160, 90), "Gri mavi" to Color.rgb(140, 160, 200), "Kırmızı" to Color.rgb(235, 105, 105), "Nane" to Color.rgb(120, 220, 190))
    fun areaIndex(area: String): Int = Db.flagInt("pc_$area").let { if (it > 0) it - 1 else AREA_DEFAULT[area] ?: 7 }.coerceIn(0, SWATCH.size - 1)
    private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
    /** Alanın yazı/vurgu rengi: Bahar'da alanın tonu, diğer temalarda vurgu */
    fun areaColor(area: String): Int {
        if (!pastel) return accent
        val c = SWATCH[areaIndex(area)].second
        return if (light) mix(c, Color.BLACK, 0.35f) else c
    }
    fun areaFill(area: String): Int = fillFor(SWATCH[areaIndex(area)].second)
    fun areaStroke(area: String): Int = strokeFor(SWATCH[areaIndex(area)].second)
    fun fillFor(c: Int): Int = if (frame) Color.TRANSPARENT else if (wall) Color.argb(105, (Color.red(c) * 0.3f).toInt(), (Color.green(c) * 0.3f).toInt(), (Color.blue(c) * 0.3f).toInt()) else if (light) mix(Color.WHITE, c, 0.13f) else Color.argb(32, Color.red(c), Color.green(c), Color.blue(c))
    fun strokeFor(c: Int): Int = if (frame) Color.argb(170, Color.red(c), Color.green(c), Color.blue(c))
        else if (wall) Color.argb(130, Color.red(c), Color.green(c), Color.blue(c))
        else if (light) mix(Color.WHITE, c, 0.55f) else Color.argb(120, Color.red(c), Color.green(c), Color.blue(c))
    /** Kart çerçevesinin kalınlığı (px): Çerçeve temasında belirgin */
    fun strokePx(ctx: android.content.Context): Int = (ctx.resources.displayMetrics.density * (if (frame) 1.6f else 1f)).toInt().coerceAtLeast(1)
    /** Tondan okunur yazı rengi (açık temada koyulaştırılır) */
    fun textFor(c: Int): Int = if (light) mix(c, Color.BLACK, 0.35f) else c
    val colored: Boolean get() = Db.theme >= 2

    /** Favori görünümü: 0 kartlar, 1 simge ızgarası, 2 liste. Seçilmediyse temaya göre. */
    val favStyle: Int get() = Db.favStyleRaw.let { if (it >= 0) it else if (icons) 1 else 0 }
    /** Simge yerine çıkan baş harfin kutusu: 0 temaya göre, 1 siyah kutu beyaz harf, 2 beyaz kutu siyah harf */
    val HARF = arrayOf("Temaya göre", "Siyah", "Beyaz")
    val harf: Int get() = Db.flagInt("harfKutu").coerceIn(0, 2)
    val FAV_STYLES = arrayOf("Kartlar", "Simge ızgarası", "Liste")

    /** İşlev renkleri: uyarı ve engel (bütün temalarda aynı anlam) */
    val amber: Int get() = if (light) Color.rgb(196, 118, 24) else Color.rgb(230, 160, 50)
    val red: Int get() = if (light) Color.rgb(200, 50, 56) else Color.rgb(229, 72, 77)

    /** Kategori renkleri (yalnızca renkli temada; diğerlerinde gri). */
    fun catColor(k: Int): Int {
        if (!colored) return gray
        val dark = !light
        return when (k) {
            1 -> if (dark) Color.rgb(232, 112, 132) else Color.rgb(204, 70, 96)    // sosyal medya
            2 -> if (dark) Color.rgb(240, 165, 80) else Color.rgb(196, 118, 24)    // video
            3 -> if (dark) Color.rgb(160, 130, 236) else Color.rgb(112, 82, 204)   // oyun
            4 -> if (dark) Color.rgb(72, 196, 143) else Color.rgb(30, 150, 100)    // iletişim
            else -> gray
        }
    }

    private val PALETTE_DARK = intArrayOf(
        Color.rgb(91, 155, 255), Color.rgb(72, 196, 143), Color.rgb(240, 165, 80),
        Color.rgb(232, 112, 132), Color.rgb(160, 130, 236), Color.rgb(64, 186, 206)
    )
    private val PALETTE_LIGHT = intArrayOf(
        Color.rgb(26, 102, 232), Color.rgb(30, 150, 100), Color.rgb(196, 118, 24),
        Color.rgb(204, 70, 96), Color.rgb(112, 82, 204), Color.rgb(20, 140, 160)
    )

    /** Görev grupları vb. için sıralı renk. */
    fun paletteColor(i: Int): Int {
        if (!colored) return gray
        val p = if (light) PALETTE_LIGHT else PALETTE_DARK
        return p[Math.floorMod(i, p.size)]
    }

    /** Siyah/Beyaz temada simgeleri gri tona çevirir. */
    fun styleIcon(d: android.graphics.drawable.Drawable): android.graphics.drawable.Drawable {
        val m = d.constantState?.newDrawable()?.mutate() ?: d.mutate()
        if (!colored) m.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
        return m
    }

    var bg = Color.BLACK
    var fg = Color.WHITE
    var gray = Color.rgb(138, 138, 138)
    var dim = Color.rgb(70, 70, 70)
    /** [dim] çizgi ve süs rengidir; yazıda okunmaz. Yazı için griye yaklaştırılmış hâli */
    val dimYazi: Int get() = blendRgb(dim, gray, .72f)
    private fun blendRgb(a: Int, b: Int, k: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
    var font: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    var thin: Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    var scale = 1f
    var dialogTheme = R.style.PencereKoyu
    /** Pencere ve alttan açılan menülerin zemini */
    val pane get() = if (light) Color.WHITE else if (bahce) Color.rgb(16, 32, 28) else Color.rgb(22, 22, 24)
    var card = Color.rgb(20, 20, 20)
    /** Yalnızca ayarlarda "açık" durumunu göstermek için. */
    var accent = Color.rgb(77, 141, 255)
    var cardStroke = Color.rgb(34, 34, 34)

    fun load() {
        when (Db.theme) {
            1 -> { // Beyaz
                bg = Color.WHITE; fg = Color.BLACK
                gray = Color.rgb(105, 105, 105); dim = Color.rgb(180, 180, 180)
                card = Color.rgb(243, 243, 243); cardStroke = Color.rgb(228, 228, 228)
                accent = Color.rgb(26, 102, 232)
            }
            2 -> { // Renkli koyu
                bg = Color.rgb(16, 17, 20); fg = Color.rgb(242, 243, 245)
                gray = Color.rgb(154, 160, 168); dim = Color.rgb(78, 83, 91)
                card = Color.rgb(29, 31, 36); cardStroke = Color.rgb(40, 43, 50)
                accent = Color.rgb(91, 155, 255)
            }
            3 -> { // Renkli açık
                bg = Color.rgb(243, 244, 246); fg = Color.rgb(21, 23, 26)
                gray = Color.rgb(95, 102, 112); dim = Color.rgb(181, 186, 194)
                card = Color.WHITE; cardStroke = Color.rgb(227, 230, 234)
                accent = Color.rgb(26, 102, 232)
            }
            4 -> { // Bahar (koyu zemin, alanlar açık tonlarda)
                bg = Color.rgb(17, 18, 23); fg = Color.rgb(240, 241, 245)
                gray = Color.rgb(158, 162, 175); dim = Color.rgb(78, 82, 95)
                card = Color.rgb(26, 28, 34); cardStroke = Color.rgb(44, 47, 56)
                accent = Color.rgb(120, 175, 245)
            }
            5 -> { // Bahar açık
                bg = Color.rgb(250, 248, 245); fg = Color.rgb(30, 30, 36)
                gray = Color.rgb(102, 102, 114); dim = Color.rgb(192, 190, 198)
                card = Color.WHITE; cardStroke = Color.rgb(230, 228, 224)
                accent = Color.rgb(64, 118, 214)
            }
            7 -> { // Canlı: arka plan pencereden (Wall); kartlar yarı saydam cam
                bg = Color.rgb(12, 14, 22); fg = Color.WHITE
                gray = Color.rgb(205, 210, 222); dim = Color.rgb(128, 134, 150)
                card = Color.argb(80, 10, 12, 24); cardStroke = Color.argb(60, 255, 255, 255)
                accent = Color.rgb(130, 190, 255)
            }
            BAHCE -> { // Bahçe: manzaranın renkleri; kartlar yarı saydam
                bg = Hz.KOYU; fg = Hz.INK
                gray = Color.rgb(211, 207, 192); dim = Color.rgb(138, 148, 136)
                card = Color.argb(118, 8, 21, 18); cardStroke = Color.argb(58, 246, 239, 226)
                accent = Hz.ALTIN
            }
            6 -> { // Çerçeve: koyu zemin, gri-siyah kart, renkli çerçeve
                bg = Color.rgb(10, 10, 12); fg = Color.rgb(238, 239, 242)
                gray = Color.rgb(150, 153, 162); dim = Color.rgb(70, 72, 80)
                card = Color.rgb(22, 23, 26); cardStroke = Color.rgb(40, 42, 48)
                accent = Color.rgb(120, 175, 245)
            }
            else -> { // Siyah
                bg = Color.BLACK; fg = Color.WHITE
                gray = Color.rgb(138, 138, 138); dim = Color.rgb(70, 70, 70)
                card = Color.rgb(20, 20, 20); cardStroke = Color.rgb(34, 34, 34)
                accent = Color.rgb(77, 141, 255)
            }
        }
        dialogTheme = if (light) R.style.PencereAcik else R.style.PencereKoyu
        font = Typeface.create(FONTS[Db.font.coerceIn(0, FONTS.size - 1)].second, Typeface.NORMAL)
        scale = floatArrayOf(0.88f, 1f, 1.15f)[Db.textSize.coerceIn(0, 2)]
    }

    @Suppress("DEPRECATION")
    fun applyWindow(a: Activity) {
        val w = a.window
        // Android 12+ açılış ekranı temanın zemininde (bir sonraki açılışta geçerli)
        if (android.os.Build.VERSION.SDK_INT >= 31) runCatching { a.splashScreen.setSplashScreenTheme(intArrayOf(R.style.Acilis0, R.style.Acilis1, R.style.Acilis2, R.style.Acilis3, R.style.Acilis4, R.style.Acilis5, R.style.Acilis6, R.style.Acilis7, R.style.Acilis8)[Db.theme.coerceIn(0, 8)]) }
        if (wall) w.decorView.background = Wall.zemin(a) else w.decorView.setBackgroundColor(bg)
        if (android.os.Build.VERSION.SDK_INT < 35) {
            w.statusBarColor = if (wall) Color.TRANSPARENT else bg
            w.navigationBarColor = if (wall) Color.TRANSPARENT else bg
        }
        val light = this.light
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
        Yol.init(this)
        Look.load()
        if (android.os.Build.VERSION.SDK_INT >= 29) window.decorView.isForceDarkAllowed = false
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
    MetinView(this).apply {
        text = s
        textSize = size * Look.scale
        setTextColor(if (color == Look.dim && s.length != 1 && s.length != 2) Look.dimYazi else color)
        typeface = Look.font
        // satırı doldur: Android varsayılanı satırları dengelemek için erken alta indiriyordu
        if (android.os.Build.VERSION.SDK_INT >= 23) breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
    }

/** Kart zemini; Bahar temasında "diğer kartlar" tonunda. */
fun Context.cardBg(radiusDp: Int = 14): GradientDrawable = if (Look.pastel) areaBg("genel", radiusDp) else GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dp(radiusDp).toFloat()
    setColor(Look.card)
    setStroke(dp(1), Look.cardStroke)
}

/** Alanın kartı: Bahar'da kendi açık tonunda çerçeve ve hafif dolgu; diğer temalarda normal kart */
fun Context.areaBg(area: String, radiusDp: Int = 14): GradientDrawable {
    if (!Look.pastel) return cardBg(radiusDp)
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(if (Look.wall) Look.areaFill(area) else if (Look.light) Look.areaFill(area) else blend(Look.card, Look.areaFill(area)))
        setStroke(Look.strokePx(this@areaBg), Look.areaStroke(area))
    }
}

/** Verilen tondan kart: Bahar'da açık dolgu + çerçeve; diğer temalarda normal kart */
fun Context.tintBg(c: Int, radiusDp: Int = 14, force: Boolean = false): GradientDrawable {
    if (!Look.pastel && !force) return cardBg(radiusDp)
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(if (Look.light) Look.fillFor(c) else blend(Look.card, Look.fillFor(c)))
        setStroke(Look.strokePx(this@tintBg), Look.strokeFor(c))
    }
}

/** Saydam rengi kart zemininin üstüne yerleştirir */
private fun blend(base: Int, over: Int): Int {
    val a = Color.alpha(over) / 255f
    return Color.rgb((Color.red(base) * (1 - a) + Color.red(over) * a).toInt(), (Color.green(base) * (1 - a) + Color.green(over) * a).toInt(), (Color.blue(base) * (1 - a) + Color.blue(over) * a).toInt())
}

/** Kısa dokunuş titreşimi (Ayarlar › Görünüm › Titreşim açıksa). */
/**
 * Kısa dokunuş titreşimi. Telefonlar farklı davrandığı için üç yol var
 * (Ayarlar › Görünüm › Titreşimi dene ile hangisinin çalıştığı seçilir):
 * 0 sistem dokunma geri bildirimi, 1 titreşim motoru, 2 titreşim motoru (alarm kanalı: sessiz modda da titrer)
 */
fun Context.buzz(force: Boolean = false, method: Int = Db.flagInt("hapticMode")) {
    if (!Db.haptic && !force) return
    runCatching {
        if (method == 0 && this is Activity) {
            val ok = window.decorView.performHapticFeedback(
                android.view.HapticFeedbackConstants.VIRTUAL_KEY,
                @Suppress("DEPRECATION") android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
            if (ok) return
        }
        val v = if (android.os.Build.VERSION.SDK_INT >= 31)
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator)
        if (!v.hasVibrator()) return
        val (ms, amp) = when (Db.flagInt("hapticLevel")) {
            1 -> 18L to 110   // hafif
            2 -> 45L to 255   // güçlü
            else -> 28L to 180 // orta
        }
        val effect = android.os.VibrationEffect.createOneShot(ms, if (v.hasAmplitudeControl()) amp else android.os.VibrationEffect.DEFAULT_AMPLITUDE)
        if (method == 2) {
            if (android.os.Build.VERSION.SDK_INT >= 33)
                v.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") v.vibrate(effect,
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
        } else if (android.os.Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH))
        } else v.vibrate(effect)
    }
}

fun Context.toast(s: String) = Toast.makeText(this, Dil.t(s), Toast.LENGTH_SHORT).show()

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

/** Alttan açılan, temaya uygun seçim paneli. Başlığın ilk satırı başlık, kalanı açıklama. */
fun Activity.choose(title: String, items: List<String>, onPick: (Int) -> Unit) { altSayfa(title) { list, d ->
    items.forEachIndexed { i, t ->
        list.addView(label(t, 17f).apply {
            setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { buzz(); d.dismiss(); onPick(i) }
        })
    }
} }

/** Alttan açılan sayfa: başlık, kaydırılabilir içerik */
fun Activity.altSayfa(title: String, build: (android.widget.LinearLayout, android.app.Dialog) -> Unit): android.app.Dialog {
    val d = android.app.Dialog(this)
    d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
    val col = android.widget.LinearLayout(this).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setPadding(dp(22), dp(18), dp(22), dp(14))
        background = GradientDrawable().apply {
            val r = dp(22).toFloat()
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(Look.pane)
        }
    }
    col.addView(android.view.View(this).apply {
        background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(Look.dim) }
    }, android.widget.LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) })
    val lines = title.split("\n")
    col.addView(label(lines[0], 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    if (lines.size > 1) col.addView(label(lines.drop(1).joinToString("\n"), 13f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
    val list = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0) }
    build(list, d)
    col.addView(android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(list) },
        android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
    d.setContentView(col)
    d.window?.let { w ->
        w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        w.setGravity(android.view.Gravity.BOTTOM)
        w.attributes = w.attributes.apply { dimAmount = 0.5f }
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        // çok uzun listede ekranın %75'ini geçmesin
        val maxH = (resources.displayMetrics.heightPixels * 0.75).toInt()
        col.post { if (col.height > maxH) w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, maxH) }
    }
    d.show()
    return d
}

/** Uygulamanın yazı alanı: yumuşak köşeli, ince çerçeveli, sade (bütün sorularda aynı) */
fun Context.styleField(et: EditText): EditText = et.apply {
    textSize = 16f; setTextColor(Look.fg); setHintTextColor(Look.dimYazi); typeface = Look.font
    background = android.graphics.drawable.GradientDrawable().apply {
        cornerRadius = dp(12).toFloat(); setColor(Look.card); setStroke(dp(1), Look.dim)
    }
    setPadding(dp(14), dp(12), dp(14), dp(12))
}

/** Yazı alanını iletişim kutusunda kenarlardan boşluklu tutar */
fun Context.fieldBox(et: EditText): android.view.View = android.widget.FrameLayout(this).apply {
    setPadding(dp(22), dp(10), dp(22), dp(4)); addView(et)
}

fun Activity.ask(title: String, initial: String, onOk: (String) -> Unit) {
    val et = styleField(EditText(this)).apply {
        setText(initial)
        setSelection(initial.length)
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
    Pencere(this)
        .setTitle(title)
        .setView(fieldBox(et))
        .setNegativeButton("Vazgeç", null)
        .setPositiveButton("Tamam") { _, _ -> onOk(et.text.toString().trim()) }
        .show()
}

/**
 * Kısıtı gevşeten her işlem bu onaydan geçer: düğme belirli bir süre sonra açılır.
 * Amaç yasaklamak değil, anlık isteği kararla değiştirmek.
 */
fun Activity.slowConfirm(title: String, msg: String, seconds: Int = 20, quick: Boolean = false, force: Boolean = false, onOk: () -> Unit) {
    // Kilit yetkisi açıksa bekleme yerine PIN sorulur.
    if (Db.pinOn) {
        if (Veli.parentNow()) { onOk(); return }
        askPin("$title\n\nBu işlem PIN gerektiriyor.") { pin ->
            if (pinOk(pin)) onOk() else toast("PIN yanlış")
        }
        return
    }
    // Ayarlarda bekleme kapalıysa (varsayılan): ayar düzenlemede doğrudan, diğerlerinde tek dokunuş onay
    // force: ana ekrandaki kaçış kapıları (mod değiştirme) ayardan bağımsız her zaman bekletir
    if (!Db.slowSettings && !force) {
        if (quick) { onOk(); return }
        Pencere(this)
            .setTitle(title)
            .apply { if (msg.isNotEmpty()) setMessage(msg) }
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Onayla") { _, _ -> onOk() }
            .show()
        return
    }
    val d = Pencere(this)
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

/**
 * Kısıtı o an gevşeten her kapı: ayardaki bekleme seçeneğinden bağımsız 30 sn bekler (PIN açıksa PIN),
 * gevşetme olarak kaydedilir.
 */
fun Activity.looseConfirm(title: String, msg: String, seconds: Int = 30, onOk: () -> Unit) =
    slowConfirm(title, msg, seconds, force = true) { Db.logInc("loosen"); onOk() }

fun Activity.askPin(title: String, forgot: Boolean = true, onCancel: (() -> Unit)? = null, onOk: (String) -> Unit) {
    val et = styleField(EditText(this)).apply {
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        hint = Dil.t("PIN")
    }
    var done = false
    Pencere(this)
        .setTitle(title)
        .setView(fieldBox(et))
        .setNegativeButton("Vazgeç", null)
        .apply { if (forgot && Db.pinOn) setNeutralButton("Unuttum") { _, _ -> done = true; forgotPin { onCancel?.invoke() } } }
        .setPositiveButton("Tamam") { _, _ -> done = true; onOk(et.text.toString()) }
        .setOnDismissListener { if (!done) onCancel?.invoke() }
        .show()
}

/** Veli ayarlardaysa (Veli.ac) doğrudan, değilse PIN sorar */
fun Activity.withParent(title: String, onCancel: (() -> Unit)? = null, onOk: () -> Unit) {
    if (!Db.pinOn || Veli.parentNow()) { onOk(); return }
    askPin("$title\n\nVeli PIN'i gerekiyor.", onCancel = onCancel) { pin ->
        if (pinOk(pin)) onOk() else { toast("PIN yanlış"); Db.logInc("pinWrong"); Db.logVeli("Yanlış PIN · $title"); onCancel?.invoke() }
    }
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


/** "Bu uygulama neden kapalı/bekletmeli?" açıklaması */
fun android.app.Activity.showWhy(pkg: String) {
    val lines = Policy.explain(this, pkg)
    val mark = arrayOf("✓", "◐", "✕")
    val txt = lines.joinToString("\n\n") { (t, s) -> "${mark[s.coerceIn(0, 2)]}  $t" } +
        "\n\nÇıkış yolları: iş/ders oturumu (haktan düşmez) · hak dolunca bekleyip kısa ek süre · Akıllı plan › Soruları yeniden yanıtla."
    Pencere(this)
        .setTitle(Apps.labelOf(this, pkg))
        .setMessage(txt)
        .setPositiveButton("Tamam", null)
        .show()
}

/**
 * Sayaç penceresi: yazmadan sayı seçtirir. −10 −1 [sayı] +1 +10 ve isteğe bağlı kısayollar.
 * extras: alttaki ek seçenekler (ör. "Kur'an ayracına git"); seçilince pencere kapanır.
 */
fun Activity.stepper(title: String, sub: String, value: Int, min: Int, max: Int, okText: String = "Tamam",
                     extras: List<Pair<String, () -> Unit>> = emptyList(), onOk: (Int) -> Unit) {
    val d = android.app.Dialog(this)
    d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
    var v = value.coerceIn(min, max)
    val col = android.widget.LinearLayout(this).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setPadding(dp(22), dp(18), dp(22), dp(16))
        background = GradientDrawable().apply {
            val r = dp(22).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(Look.pane)
        }
    }
    col.addView(label(title, 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    if (sub.isNotEmpty()) col.addView(label(sub, 13f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
    val num = label("", 40f, Look.accent).apply { gravity = android.view.Gravity.CENTER; minWidth = dp(90) }
    fun show() { num.text = v.toString() }
    show()
    val row = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER; setPadding(0, dp(14), 0, dp(10)) }
    fun btn(t: String, dv: Int) = label(t, 17f).apply {
        gravity = android.view.Gravity.CENTER; setPadding(dp(4), dp(12), dp(4), dp(12))
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(0); setStroke(dp(1), Look.dim) }
        setOnClickListener { buzz(); v = (v + dv).coerceIn(min, max); show() }
        setOnLongClickListener { buzz(); v = (v + dv * 5).coerceIn(min, max); show(); true }
    }
    val lp = { android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(4); rightMargin = dp(4) } }
    if (max - min > 20) row.addView(btn("−10", -10), lp())
    row.addView(btn("−1", -1), lp())
    row.addView(num, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
    row.addView(btn("+1", 1), lp())
    if (max - min > 20) row.addView(btn("+10", 10), lp())
    col.addView(row)
    for ((t, f) in extras) col.addView(label("$t  ›", 15f, Look.gray).apply {
        setPadding(0, dp(10), 0, dp(10)); setOnClickListener { buzz(); d.dismiss(); f() }
    })
    col.addView(label(okText, 17f, Look.bg).apply {
        gravity = android.view.Gravity.CENTER; setPadding(0, dp(14), 0, dp(14))
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(Look.accent) }
        setOnClickListener { buzz(); d.dismiss(); onOk(v) }
    }, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
    d.setContentView(col)
    d.window?.let { w ->
        w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        w.setGravity(android.view.Gravity.BOTTOM)
        w.attributes = w.attributes.apply { dimAmount = 0.5f }
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }
    d.show()
}

/**
 * Rengi kişiye göre değiştirilebilen kart. Renk düzenleme açıkken (Look.paintMode) karta dokunmak renk seçtirir;
 * renk, kartın başlığına göre saklanır (yeniden çizimde aynı karta gelir). Renkli temalarda görünür.
 */
class PCard(private val act: android.app.Activity, private val scope: String, private val radius: Int,
            /** Kendi rengini başka yerde tutan kart (ör. görev grubu): dokununca bu çağrılır */
            private val cycle: (() -> Unit)? = null, private val defBg: () -> android.graphics.drawable.Drawable) :
    android.widget.LinearLayout(act) {
    init { orientation = VERTICAL; background = defBg(); post { tone() } }

    private fun firstText(v: android.view.View): String? {
        if (v is android.widget.TextView) return v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) firstText(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun key() = "cc_${scope}_" + (firstText(this) ?: "")

    fun tone() {
        val i = Db.flagInt(key())
        if (i > 0 && Look.colored) background = act.tintBg(Look.SWATCH[(i - 1).coerceIn(0, Look.SWATCH.size - 1)].second, radius, force = true)
    }

    override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean = Look.paintMode || super.onInterceptTouchEvent(e)

    private fun set(c: Int) {
        Db.setFlagInt(key(), c)
        if (c == 0) background = defBg() else tone()
    }

    /**
     * Özel tasarımda: dokunmak yalnızca rengi değiştirir (sıradaki renk → … → varsayılan).
     * Kartın düğmeleri, uzun basma menüleri çalışmaz; tasarım bitince her şey eskisi gibi.
     */
    /** Özel tasarımda dokunulunca (Design süzgeci çağırır) */
    fun paintTap() {
        val cy = cycle
        if (cy != null) cy() else set((Db.flagInt(key()) + 1) % (Look.SWATCH.size + 1))
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (!Look.paintMode) return super.onTouchEvent(e)
        if (e.actionMasked == android.view.MotionEvent.ACTION_UP) { act.buzz(); paintTap() }
        return true
    }
}

/** Temaların küçük önizlemesi (Ayarlar ve ilk kurulum); dokununca onPick(tema no) */
fun Context.themeGrid(onPick: (Int) -> Unit): android.widget.LinearLayout {
        data class T(val bg: Int, val card: Int, val fg: Int, val gray: Int, val accent: Int)
        val ts = listOf(
            T(0xFF000000.toInt(), 0xFF141414.toInt(), 0xFFFFFFFF.toInt(), 0xFF8A8A8A.toInt(), 0xFF4D8DFF.toInt()),
            T(0xFFFFFFFF.toInt(), 0xFFF3F3F3.toInt(), 0xFF000000.toInt(), 0xFF696969.toInt(), 0xFF1A66E8.toInt()),
            T(0xFF101114.toInt(), 0xFF1D1F24.toInt(), 0xFFF2F3F5.toInt(), 0xFF9AA0A8.toInt(), 0xFF5B9BFF.toInt()),
            T(0xFFF3F4F6.toInt(), 0xFFFFFFFF.toInt(), 0xFF15171A.toInt(), 0xFF5F6670.toInt(), 0xFF1A66E8.toInt()),
            T(0xFF111217.toInt(), 0xFF1F2530.toInt(), 0xFFF0F1F5.toInt(), 0xFF9EA2AF.toInt(), 0xFF78AFF5.toInt()),
            T(0xFFFAF8F5.toInt(), 0xFFEEF7F1.toInt(), 0xFF1E1E24.toInt(), 0xFF666672.toInt(), 0xFF4076D6.toInt()),
            T(0xFF0A0A0C.toInt(), 0xFF16171A.toInt(), 0xFFEEEFF2.toInt(), 0xFF9699A2.toInt(), 0xFF78AFF5.toInt()),
            T(0xFF2B4FB8.toInt(), 0x500A0C18, 0xFFFFFFFF.toInt(), 0xFFCDD2DE.toInt(), 0xFF82BEFF.toInt()),
            T(Hz.KOYU, 0x76081512, Hz.INK, 0xFFD3CFC0.toInt(), Hz.ALTIN)
        )
        val dots = intArrayOf(0xFFE87084.toInt(), 0xFFF0A550.toInt(), 0xFFA082EC.toInt())
        val grid = android.widget.LinearLayout(this@themeGrid).apply { orientation = android.widget.LinearLayout.VERTICAL }
        var row: android.widget.LinearLayout? = null
        // Bahçe ilk sırada, tek başına ve geniş; sonra ikişer ikişer eskiler
        for (i in listOf(Look.BAHCE) + (0 until Look.BAHCE)) { val t = ts[i]; val genis = i == Look.BAHCE
            if (i % 2 == 0) {
                row = android.widget.LinearLayout(this@themeGrid).apply { orientation = android.widget.LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(6)) }
                grid.addView(row)
            }
            val sel = Db.theme == i
            val cell = android.widget.LinearLayout(this@themeGrid).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(12))
                val frameD = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat(); setColor(if (i >= 7) 0 else t.bg)
                    setStroke(dp(if (sel) 3 else 1), if (sel) Look.accent else Look.cardStroke)
                }
                background = if (genis) android.graphics.drawable.LayerDrawable(arrayOf(roundWall(BahceZemin.ornek(this@themeGrid), dp(16).toFloat()), frameD)) else if (i == 7) android.graphics.drawable.LayerDrawable(arrayOf(roundWall(Wall.preview(this@themeGrid, Wall.preset), dp(16).toFloat()), frameD)) else frameD
                setOnClickListener { buzz(); onPick(i) }
            }
            cell.addView(MetinView(this@themeGrid).apply { text = "09:24"; textSize = 26f; typeface = Look.thin; setTextColor(t.fg) })
            val bar = android.widget.LinearLayout(this@themeGrid).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat(); setColor(t.card)
                    if (i == 6) setStroke(dp(2), Look.SWATCH[1].second)
                    if (i >= 7) setStroke(dp(1), 0x40FFFFFF)
                }
            }
            val dd = if (i >= 4) Look.SWATCH.take(5).map { it.second }.toIntArray() else dots
            if (i >= 2) for (c in dd) bar.addView(android.view.View(this@themeGrid).apply {
                background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(c) }
            }, android.widget.LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(5) })
            bar.addView(MetinView(this@themeGrid).apply { text = if (genis) "manzara" else if (i == 7) "renkli" else if (i == 6) "çerçeve" else if (i >= 4) "pastel" else if (i >= 2) "renkli" else "sade"; textSize = 11f; setTextColor(t.gray) })
            cell.addView(bar, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            cell.addView(MetinView(this@themeGrid).apply {
                text = (if (sel) "● " else "") + Look.THEMES[i]
                textSize = 14f; setTextColor(if (sel) t.accent else t.fg); setPadding(0, dp(10), 0, 0)
            })
            row!!.addView(cell, android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (genis) Unit else if (i % 2 == 0) rightMargin = dp(6) else leftMargin = dp(6)
            })
        }
    return grid
}

/** Tema değiştirir; öncekini saklar ki tek dokunuşla dönülebilsin */
/** Tema yalnız renkleri ve zemini değiştirir: uygulamaların dizilişi ve simgeleri seçim anındaki hâliyle kalır. [ilk]: ilk kurulumda ikisi de temaya uyar */
fun temaSec(i: Int, ilk: Boolean = false) {
    val f = Look.favStyle; val s = Look.icons
    Db.setFlagStr("oncekiTema", "${Db.theme}|${Db.favStyleRaw}"); Db.theme = i
    if (ilk) Db.favStyleRaw = -1 else { Db.favStyleRaw = f; Db.setFlagInt("iconMode", if (s) 1 else 2) }
}
/** (tema, favori görünümü); hiç değiştirilmediyse null */
fun oncekiTema(): Pair<Int, Int>? = Db.flagStr("oncekiTema").split('|').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 && it[0] in Look.THEMES.indices && it[0] != Db.theme }?.let { it[0] to it[1] }

/** Önizleme için yuvarlatılmış köşeli arka plan */
fun roundWall(d: android.graphics.drawable.Drawable, r: Float): android.graphics.drawable.Drawable = object : android.graphics.drawable.Drawable() {
    private val path = android.graphics.Path()
    override fun draw(c: android.graphics.Canvas) {
        path.reset(); path.addRoundRect(android.graphics.RectF(bounds), r, r, android.graphics.Path.Direction.CW)
        c.save(); c.clipPath(path); d.bounds = bounds; d.draw(c); c.restore()
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}


/**
 * Uzun açıklama: ilk cümle görünür, gerisi "Devamı ›" ile açılır (hiçbir bilgi atılmaz).
 * Kısa metinler olduğu gibi kalır.
 */
fun TextView.collapsible(tam: String, limit: Int = 110) {
    val full = Dil.t(tam)
    val cut = run {
        val nl = full.indexOf('\n').let { if (it < 0) Int.MAX_VALUE else it }
        val dot = Regex("[.!?:](\\s|$)").find(full)?.let { it.range.first + 1 } ?: Int.MAX_VALUE
        minOf(nl, dot)
    }
    if (full.length <= limit || cut >= full.length - 3) { text = full; return }
    val head = full.substring(0, cut).trim()
    val more = android.text.SpannableString("$head  " + Dil.t("Devamı ›")).apply {
        setSpan(android.text.style.ForegroundColorSpan(Look.accent), head.length + 2, length, 0)
    }
    text = more
    var open = false
    setOnClickListener { open = !open; text = if (open) full else more }
}
