package com.humam.sade

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Bir karenin hareketli çizimi: 3,6 saniyede oynar, kısa durur, baştan başlar. Animasyon kapalıysa son hâli durur. */
class SahneView(ctx: Context, private val k: Anlatim.Kare) : View(ctx) {
    internal var t = 1f; set(v) { field = v; invalidate() }
    private var an: ValueAnimator? = null
    init { contentDescription = Dil.c(k.metin) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (ValueAnimator.areAnimatorsEnabled()) oynat() }
    override fun onDetachedFromWindow() { an?.cancel(); an = null; super.onDetachedFromWindow() }
    private fun oynat() {
        an = ValueAnimator.ofFloat(0f, 1.3f).apply {
            duration = 4700; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { t = (it.animatedValue as Float).coerceAtMost(1f) }; start()
        }
    }
    fun dur() { an?.cancel(); an = null }

    override fun onDraw(c: Canvas) {
        val u = minOf(width, height) / 100f
        c.save(); c.translate((width - 100 * u) / 2, (height - 100 * u) / 2); c.scale(u, u); c.clipRect(0f, 0f, 100f, 100f)
        k.ciz(Sahne(context, c, t)); c.restore()
    }
}

/** "?" ile açılan kısa anlatım: her adım bir kare. Konu verilmezse bütün konuların listesi. */
class AnlatimActivity : BaseActivity() {
    companion object {
        const val KONU = "konu"
        fun open(c: Context, id: String?) = c.startActivity(Intent(c, AnlatimActivity::class.java).apply { if (id != null) putExtra(KONU, id) })
    }

    private var konu: Anlatim.Konu? = null
    private var i = 0
    private val direct by lazy { intent.getStringExtra(KONU) != null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        konu = Anlatim.konu(savedInstanceState?.getString("k") ?: intent.getStringExtra(KONU) ?: "")
        i = savedInstanceState?.getInt("i") ?: 0
        render()
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putString("k", konu?.id); o.putInt("i", i) }

    override fun onBack() {
        when { konu != null && i > 0 -> { i--; render() }; konu != null && !direct -> { konu = null; render() }; else -> finish() }
    }

    internal fun render() { val k = konu; if (k == null) liste() else adim(k) }

    private fun liste() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(20), dp(24), dp(40)) }
        col.addView(pageTitle("Nasıl kullanılır?"))
        col.addView(label("Her biri yarım dakika. Aynı anlatım, sayfaların başlığındaki ? ile de açılır.", 14f, Look.gray).apply { setPadding(0, dp(4), 0, dp(12)); setLineSpacing(0f, 1.2f) })
        fun dene(t: String, alt: String, f: () -> Unit) = col.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(14))
            background = KartPage.round(this@AnlatimActivity, 18, KartPage.soft(Look.accent, 28), Look.accent); addView(label(t, 18f)); addView(label(alt, 13.5f, Look.gray).apply { setPadding(0, dp(2), 0, 0) }); setOnClickListener { buzz(); f() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        dene("Bekleme ekranını dene  ›", "Bas, bak ne oluyor. Yarım dakika.") { DeneActivity.open(this) }
        dene("Ana ekran dersi  ›", "Beş kısa adım: yukarı çek, aşağı çek, yana kaydır. Ekranda ne yapacağın yazar.") { IlkDers.bastan(); startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish() }
        for (k in Anlatim.KONULAR) col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = cardBg(18); setPadding(dp(12), dp(10), dp(18), dp(10))
            addView(SahneView(this@AnlatimActivity, k.kareler[when (k.id) { "bekleme" -> 4; "plan" -> 2; else -> 1 }]).apply { post { dur(); t = 1f } }, LinearLayout.LayoutParams(dp(72), dp(72)).apply { rightMargin = dp(14) })
            addView(LinearLayout(this@AnlatimActivity).apply {
                orientation = LinearLayout.VERTICAL; addView(label(k.ad, 18f)); addView(label(k.alt, 13f, Look.gray).apply { setPadding(0, dp(2), 0, 0) })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label("${k.kareler.size} adım", 12f, Look.gray))
            setOnClickListener { buzz(); konu = k; i = 0; render() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        setContentView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) })
    }

    private fun adim(k: Anlatim.Konu) {
        i = i.coerceIn(0, k.kareler.size - 1); val kare = k.kareler[i]; val son = i == k.kareler.size - 1
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(12), dp(24), dp(18)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label(k.ad, 15f, Look.gray), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("✕", 20f, Look.gray).apply { contentDescription = Dil.t("Kapat"); setPadding(dp(16), dp(8), 0, dp(8)); setOnClickListener { buzz(); if (direct) finish() else { konu = null; render() } } })
        root.addView(top)
        // kaçıncı adım: üstte ince çubuklar
        root.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL
            for (n in k.kareler.indices) addView(View(this@AnlatimActivity).apply { background = KartPage.round(this@AnlatimActivity, 2, if (n <= i) Look.accent else Look.cardStroke) },
                LinearLayout.LayoutParams(0, dp(3), 1f).apply { if (n > 0) leftMargin = dp(5) }) })
        root.addView(SahneView(this, kare), LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14); bottomMargin = dp(14) })
        root.addView(label(kare.baslik, 23f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
        // uzun metin küçük ekranda kayar, düğmeler hep görünür
        root.addView(label(kare.metin, 16f, Look.gray).apply { setLineSpacing(0f, 1.28f); setPadding(0, dp(8), 0, 0); minLines = 3 })
        // listeden bakılıyorsa son adımda sayfanın kendisi açılır: gördüğünü hemen dener
        val yer = when (k.id) { "bekleme" -> -2; "bahce", "yol" -> MainActivity.P_YOL; "pano" -> MainActivity.P_PANO; "kart" -> MainActivity.P_KART; "gorev" -> MainActivity.P_TASKS; "bugun" -> MainActivity.P_TODAY; "kuran" -> MainActivity.P_KURAN; else -> -1 }
        if (son && yer != -1 && (!direct || yer == -2)) root.addView(label("Şimdi kendin dene  ›", 17f, Look.accent).apply { gravity = Gravity.CENTER; minHeight = dp(52); setOnClickListener { buzz(); Yardim.izlendi(k.id)
            if (yer == -2) DeneActivity.open(this@AnlatimActivity) else { Tips.enablePage(yer); startActivity(Intent(this@AnlatimActivity, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, yer).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)); finish() } } }, LinearLayout.LayoutParams(-1, -2))
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(label(if (i > 0) "‹ Geri" else "", 16f, Look.gray).apply { setPadding(0, dp(12), dp(20), dp(12)); setOnClickListener { if (i > 0) { buzz(); i--; render() } } }, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(label(if (son) "Anladım" else "İleri", 17f, Look.bg).apply {
            gravity = Gravity.CENTER; background = KartPage.round(this@AnlatimActivity, 18, Look.accent); setPadding(dp(30), 0, dp(30), 0)
            setOnClickListener { buzz(); if (son) Yardim.izlendi(k.id); if (!son) { i++; render() } else if (direct) finish() else { konu = null; render() } }
        }, LinearLayout.LayoutParams(-2, dp(52)))
        root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        setContentView(root)
    }
}

/**
 * Sayfa başlığındaki "?" ne zaman görünür. Kendiliğinden kipte: anlatım sonuna kadar izlenince ya da o sayfa 7 ayrı gün kullanılınca kapanır.
 * Sayaç sayfa ilk açıldığı gün başlar; hiç açılmamış sayfanın yardımı durur.
 */
object Yardim {
    val KIP = listOf("Kendiliğinden kapanır", "Hep görünür", "Kapalı")
    const val GUN = 7
    val kip: Int get() = Db.flagInt("yardimKip").coerceIn(0, 2)
    /** Kendiliğinden kipini yeniden seçmek sayaçları baştan başlatır */
    fun sec(k: Int) { Db.setFlagInt("yardimKip", k); if (k == 0) Anlatim.KONULAR.forEach { Db.setFlagInt("yG_${it.id}", 0); Db.setFlag("yI_${it.id}", false); Db.setFlagStr("yS_${it.id}", "") } }
    fun izlendi(id: String) = Db.setFlag("yI_$id", true)
    fun gun(id: String) {
        val t = Db.today(); if (Db.flagStr("yS_$id") == t) return
        Db.setFlagStr("yS_$id", t); Db.setFlagInt("yG_$id", Db.flagInt("yG_$id") + 1)
    }
    fun gor(id: String): Boolean = when (kip) { 1 -> true; 2 -> false; else -> !Db.flag("yI_$id") && Db.flagInt("yG_$id") <= GUN }
}

/** Sayfa başlığındaki küçük "?" */
fun Activity.yardim(id: String): TextView = label("?", 14f, Look.gray).apply {
    gravity = Gravity.CENTER; contentDescription = Dil.t("Nasıl kullanılır?")
    background = android.graphics.drawable.InsetDrawable(android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(0); setStroke(dp(1), Look.dim) }, dp(8))
    layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
    setOnClickListener { buzz(); AnlatimActivity.open(this@yardim, id) }
    if (this@yardim !is MainActivity) Yardim.gun(id)      // ana ekranın sayfaları önceden kurulur; onlar açılınca sayılır
    fun yaz() { visibility = if (Yardim.gor(id)) View.VISIBLE else View.GONE }
    yaz()
    val odak = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) yaz() }
    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { yaz(); v.viewTreeObserver.addOnWindowFocusChangeListener(odak) }
        override fun onViewDetachedFromWindow(v: View) { runCatching { v.viewTreeObserver.removeOnWindowFocusChangeListener(odak) } }
    })
}
