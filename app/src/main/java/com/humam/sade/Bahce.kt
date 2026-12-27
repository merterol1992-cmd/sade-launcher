package com.humam.sade

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

/** Günün beş vakti: 0 gece · 1 sabah · 2 öğle · 3 ikindi · 4 akşam. Konum varsa namaz vakitlerinden, yoksa saatten */
object Vakit {
    val AD = listOf("Gece", "Sabah", "Öğle", "İkindi", "Akşam")
    fun hesap(min: Int, t: IntArray?): Int {
        val s = t ?: intArrayOf(330, 420, 780, 960, 1110, 1200)      // imsak, güneş, öğle, ikindi, akşam, yatsı
        return when {
            min < s[0] || min >= s[5] -> 0
            min < minOf(s[1] + 180, s[2]) -> 1
            min < s[3] -> 2
            min < s[4] - 25 -> 3
            else -> 4
        }
    }
    fun saatler(): IntArray? = if (!Db.hasLocation) null else runCatching { PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets) }.getOrNull()
    fun simdi(): Int { val c = Calendar.getInstance(); return hesap(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), saatler()) }
    /** Sıradaki vakit: "İkindiye 40 dk"; konum yoksa null */
    fun siradaki(): String? {
        val t = saatler() ?: return null; val c = Calendar.getInstance(); val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val l = listOf(0 to "İmsaka", 2 to "Öğleye", 3 to "İkindiye", 4 to "Akşama", 5 to "Yatsıya")
        val (k, ad) = l.firstOrNull { t[it.first] > m } ?: l[0]
        val d = Math.floorMod(t[k] - m, 1440)
        return "$ad " + if (d >= 60) "${d / 60} sa" + (if (d % 60 > 0) " ${d % 60} dk" else "") else "$d dk"
    }
}

/** Yazı ve renkler: sahne hep koyu olduğu için temadan bağımsız */
object Hz {
    val INK = Color.rgb(246, 239, 226); val SOFT = Color.rgb(211, 205, 191); val ALTIN = Color.rgb(240, 201, 135); val ZEMIN = Color.rgb(15, 33, 28); val KOYU = Color.rgb(11, 25, 22)
    val CIZGI = Color.argb(56, 246, 239, 226); val KENAR = Color.argb(112, 246, 239, 226)
    private var yazi: Typeface? = null
    /** Yalnız yazı tipi: Kur'an metinlerini yüklemeden */
    fun mushaf(c: Context): Typeface? = Quran.font ?: yazi ?: runCatching { Typeface.createFromAsset(c.applicationContext.assets, "quran/AmiriQuran.ttf") }.getOrNull()?.also { yazi = it }
    /** Üst rengi sahneyle birleşsin diye durum çubuğunun arkası */
    val UST = intArrayOf(Color.rgb(10, 21, 48), Color.rgb(36, 65, 107), Color.rgb(27, 78, 105), Color.rgb(40, 66, 98), Color.rgb(42, 38, 80))
}
fun Context.hz(s: CharSequence, size: Float, color: Int = Hz.INK, serif: Boolean = false): TextView = label("", size, color).apply { text = s; if (serif) typeface = Typeface.SERIF; setLineSpacing(0f, if (serif) 1.12f else 1.2f) }
fun Context.hzAr(s: String, size: Float): TextView = label(s, size, Hz.INK).apply { textDirection = View.TEXT_DIRECTION_RTL; if (android.os.Build.VERSION.SDK_INT >= 23) breakStrategy = android.text.Layout.BREAK_STRATEGY_BALANCED; Hz.mushaf(this@hzAr)?.let { typeface = it }; setLineSpacing(0f, 1.15f) }

/** Uzun ayet küçülür: tek kelime alta taşmasın */
fun boyAr(s: String, en: Float): Float { val n = s.count { it.isLetter() }; return when { n > 70 -> 21f; n > 40 -> 23f; n > 26 -> minOf(en, 25f); else -> en } }

/** Pencerenin arkası (durum ve gezinme çubuğu) sahnenin renklerini alır; kapatınca tema geri gelir */
fun Activity.sahneZemin(v: Int?) {
    if (v == null) { Look.applyWindow(this); return }
    window.decorView.background = object : android.graphics.drawable.Drawable() {
        val p = Paint()
        override fun draw(c: Canvas) { val h = bounds.height() / 2f; p.color = Hz.UST[v]; c.drawRect(0f, 0f, bounds.width().toFloat(), h, p); p.color = Hz.KOYU; c.drawRect(0f, h, bounds.width().toFloat(), bounds.height().toFloat(), p) }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }
    if (android.os.Build.VERSION.SDK_INT < 35) { @Suppress("DEPRECATION") window.statusBarColor = Color.TRANSPARENT; @Suppress("DEPRECATION") window.navigationBarColor = Color.TRANSPARENT }
    if (android.os.Build.VERSION.SDK_INT >= 30) { val m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; window.insetsController?.setSystemBarsAppearance(0, m) }
    else @Suppress("DEPRECATION") { window.decorView.systemUiVisibility = 0 }
}

/**
 * Yol ve bahçe manzarası. Durağan katman bir kez çizilip saklanır; üstünde yalnız ışık nefes alır, yıldızlar titrer, bulut ve
 * ışık zerreleri süzülür, öndeki ağaçlar hafifçe salınır. Görünmüyorken ve iki dakika dokunulmayınca durur (pil).
 */
class BahceView(ctx: Context) : View(ctx) {
    var vakit = 0; private set
    /** Karartma 0..1: oturma, dua, yazma ekranlarında */
    var derin = 0f; set(v) { field = v; invalidate() }
    /** Yolun kenarındaki fidanlar: devam edilen günler çoğaldıkça artar, hiç azalmaz gibi görünsün diye solmaz */
    var fidan = 0; set(v) { val n = v.coerceIn(0, 12); if (n != field) { field = n; bmp = null; invalidate() } }

    /** Bugün yapılanların sayısı: ufuktaki ışık onunla güçlenir */
    var cicek = 0; private set
    private var bitki: List<Bitki?> = emptyList(); private val acan = HashSet<Int>(); private var acanAt = 0L
    /** Her amelin kendi çiçeği, kendi yerinde. Bugün ilk kez yapılan yavaşça açılır */
    fun bitkiler(l: List<Bitki?>, canlandir: Boolean = false) {
        acan.clear(); if (canlandir) for (i in l.indices) if (l[i]?.bugun == true && bitki.getOrNull(i)?.bugun != true) acan += i
        if (acan.isNotEmpty()) acanAt = System.currentTimeMillis(); bitki = l; cicek = l.count { it?.bugun == true }.coerceAtMost(12); invalidate() }
    /** Ekrandaki noktaya yakın çiçek */
    fun bul(px: Float, py: Float): Int? { if (k <= 0f) return null; val x = (px - ox) / k; val y = (py - oy) / k
        return bitki.indices.filter { bitki[it] != null }.map { it to kotlin.math.hypot(CY[it * 2] - x, CY[it * 2 + 1] - y) }.minByOrNull { it.second }?.takeIf { it.second < 24f }?.first }
    /** Devam edilen gün sayısı: 15'te kuşlar gelir, 40'ta dere akar */
    var gun = 0; set(v) { if (v >= 40 != field >= 40) bmp = null; field = v; invalidate() }
    /** Işık yolda ufka doğru yürür (oturma, dua, Kur'an bitince) */
    private var yuruAt = 0L
    fun yuru() { yuruAt = System.currentTimeMillis(); uyan() }

    private class R(val gok: IntArray, val dag: IntArray, val yol: IntArray, val isik: Int, val ax: Float, val ay: Float, val ar: Float)
    private fun c(s: String) = Color.parseColor(s)
    private val renk = listOf(
        R(intArrayOf(c("#0a1530"), c("#1b3152"), c("#4a5a74")), intArrayOf(c("#2b4058"), c("#1d3245"), c("#142a34")), intArrayOf(c("#8fa3b0"), c("#4c6470")), c("#f3dfae"), 334f, 366f, 15f),
        R(intArrayOf(c("#24416b"), c("#8a6a86"), c("#f0b183")), intArrayOf(c("#8a6b80"), c("#52586e"), c("#2b4a4a")), intArrayOf(c("#ffe2b4"), c("#a98f6d")), c("#ffe0a3"), 200f, 428f, 30f),
        R(intArrayOf(c("#1b4e69"), c("#377786"), c("#8fb8a8")), intArrayOf(c("#558880"), c("#34665f"), c("#1f4a42")), intArrayOf(c("#f1e6c4"), c("#a69a74")), c("#fff3cf"), 326f, 362f, 18f),
        R(intArrayOf(c("#284262"), c("#6f7f86"), c("#e3c48d")), intArrayOf(c("#7d8474"), c("#4b6158"), c("#244640")), intArrayOf(c("#ffe7b0"), c("#a89367")), c("#ffe6a6"), 292f, 392f, 24f),
        R(intArrayOf(c("#2a2650"), c("#8b4358"), c("#ee9a5e")), intArrayOf(c("#84465c"), c("#4d3850"), c("#24383d")), intArrayOf(c("#ffd19a"), c("#8f6b58")), c("#ffce86"), 200f, 436f, 34f))

    private var bmp: Bitmap? = null; private var eski: Bitmap? = null; private var gecisAt = 0L
    private var k = 1f; private var ox = 0f; private var oy = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val bp = Paint(Paint.FILTER_BITMAP_FLAG)
    private var isikP: Paint? = null
    private val t0 = System.nanoTime(); private var sonDokunus = 0L
    private val canli = runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }.getOrDefault(true)
    private val kare = Runnable { bekliyor = false; invalidate() }
    private var bekliyor = false

    fun goster(v: Int) { if (v == vakit && bmp != null) return; if (bmp != null) { eski = bmp; gecisAt = System.currentTimeMillis() }; vakit = v; bmp = null; invalidate() }
    /** Dokunulunca ya da sayfa açılınca hareket yeniden başlar */
    fun uyan() { sonDokunus = System.currentTimeMillis(); invalidate() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        // klavye açılınca manzara sıkışmasın: en büyük yüksekliğe göre
        if (w != ow || h > hMax) { hMax = maxOf(h, if (w != ow) 0 else hMax); k = maxOf(w / 400f, hMax / 860f); ox = (w - 400 * k) / 2; oy = hMax - 860 * k; bmp = null; eski = null }
    }
    private var hMax = 0

    /** Tema zemini için durağan manzara (hareket ve çiçek yok; öndeki ağaçlar dahil) */
    fun resim(w: Int, h: Int, v: Int, olcek: Float = 0.7f): Bitmap {
        vakit = v; hMax = h; k = maxOf(w / 400f, h / 860f); ox = (w - 400 * k) / 2; oy = h - 860 * k
        val b = Bitmap.createBitmap((w * olcek).toInt().coerceAtLeast(1), (h * olcek).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(olcek, olcek); c.translate(ox, oy); c.scale(k, k); sabit(c)
        hurma(c, 66f, 560f, 120f, KOYU2); selvi(c, 28f, 566f, 112f, KOYU2); selvi(c, 6f, 572f, 90f, KOYU2); nar(c, 330f, 590f, 96f, KOYU2, true); selvi(c, 378f, 582f, 130f, KOYU2)
        return b
    }

    private fun yap(w: Int, h: Int): Bitmap {
        val s = 0.7f; val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(s, s); c.translate(ox, oy); c.scale(k, k); sabit(c); return b
    }
    private fun dolu(c: Canvas, renk: Int, f: Path.() -> Unit) { p.shader = null; p.style = Paint.Style.FILL; p.color = renk; c.drawPath(Path().apply(f), p) }

    private fun sabit(c: Canvas) {
        val r = renk[vakit]
        p.style = Paint.Style.FILL; p.color = Color.BLACK; p.isDither = true
        p.shader = LinearGradient(0f, -300f, 0f, 470f, intArrayOf(r.gok[0], r.gok[0], r.gok[1], r.gok[2]), floatArrayOf(0f, .36f, .72f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(-400f, -900f, 800f, 520f, p); p.shader = null
        if (vakit == 0) for (i in 0 until 60) { p.color = Color.argb(90 + (i % 4) * 34, 255, 255, 255); c.drawCircle((i * 137.5f) % 400, (i * i * 13.7f) % 330, .5f + (i % 5) * .2f, p) }
        halo(c, r.ax, r.ay, r.ar * 4, r.isik, 190)
        if (vakit == 0) {
            val ay = Path().apply { addCircle(r.ax, r.ay, r.ar, Path.Direction.CW) }; val kes = Path().apply { addCircle(r.ax + r.ar * .55f, r.ay - r.ar * .35f, r.ar * .92f, Path.Direction.CW) }
            ay.op(kes, Path.Op.DIFFERENCE); p.color = r.isik; c.drawPath(ay, p)
        } else { p.color = r.isik; c.drawCircle(r.ax, r.ay, r.ar, p) }
        dolu(c, r.dag[0]) { moveTo(-400f, 420f); cubicTo(-250f, 370f, -120f, 420f, -20f, 392f); cubicTo(60f, 366f, 95f, 372f, 150f, 402f); cubicTo(200f, 428f, 240f, 430f, 280f, 394f); cubicTo(320f, 366f, 370f, 364f, 420f, 400f); cubicTo(520f, 430f, 640f, 390f, 800f, 420f); lineTo(800f, 510f); lineTo(-400f, 510f); close() }
        dolu(c, r.dag[1]) { moveTo(-400f, 460f); cubicTo(-200f, 420f, -60f, 440f, 30f, 428f); cubicTo(90f, 422f, 140f, 452f, 200f, 454f); cubicTo(260f, 456f, 310f, 414f, 390f, 424f); cubicTo(480f, 434f, 620f, 434f, 800f, 454f); lineTo(800f, 520f); lineTo(-400f, 520f); close() }
        halo(c, 200f, 456f, 70f, r.isik, 150)
        p.shader = LinearGradient(0f, 460f, 0f, 700f, intArrayOf(r.dag[2], Hz.ZEMIN), null, Shader.TileMode.CLAMP)
        c.drawPath(Path().apply { moveTo(-400f, 482f); cubicTo(-160f, 452f, 60f, 462f, 200f, 464f); cubicTo(340f, 466f, 560f, 450f, 800f, 484f); lineTo(800f, 900f); lineTo(-400f, 900f); close() }, p)
        val y1 = r.yol[1]
        p.shader = LinearGradient(0f, 464f, 0f, 790f, intArrayOf(r.yol[0], alfa(y1, 190), alfa(y1, 0)), floatArrayOf(0f, .36f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(Path().apply { moveTo(197f, 464f); cubicTo(214f, 484f, 236f, 494f, 214f, 514f); cubicTo(192f, 534f, 120f, 552f, 142f, 592f); cubicTo(164f, 632f, 312f, 640f, 262f, 710f); cubicTo(212f, 780f, 90f, 790f, 60f, 880f); lineTo(340f, 880f)
            cubicTo(330f, 800f, 372f, 760f, 356f, 690f); cubicTo(340f, 620f, 214f, 610f, 208f, 574f); cubicTo(202f, 538f, 262f, 530f, 246f, 498f); cubicTo(238f, 482f, 210f, 474f, 203f, 464f); close() }, p)
        p.shader = null
        if (gun >= 40) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.color = alfa(SU, if (vakit == 0) 80 else 135); p.strokeWidth = 7f; c.drawPath(dere, p); p.color = alfa(SU, if (vakit == 0) 28 else 45); p.strokeWidth = 13f; c.drawPath(dere, p); p.style = Paint.Style.FILL }
        for ((x, y, b) in listOf(Triple(168f, 466f, 26f), Triple(180f, 465f, 32f), Triple(222f, 465f, 30f), Triple(234f, 466f, 24f))) selvi(c, x, y, b, r.dag[2])
        hurma(c, 150f, 470f, 34f, r.dag[2]); hurma(c, 252f, 469f, 38f, r.dag[2])
        // fidanlar: yolun iki yanında, uzaktan yakına
        val yer = floatArrayOf(188f, 486f, 256f, 506f, 178f, 522f, 262f, 540f, 128f, 566f, 226f, 578f, 118f, 606f, 262f, 612f, 176f, 640f, 318f, 636f, 212f, 672f, 368f, 668f)
        for (i in 0 until fidan) { val b = 13f + i * 1.9f; if (i % 3 == 1) nar(c, yer[i * 2], yer[i * 2 + 1], b * 1.25f, KOYU2, true) else selvi(c, yer[i * 2], yer[i * 2 + 1], b * 1.3f, KOYU2) }
    }
    private val dere = Path().apply { moveTo(112f, 478f); cubicTo(92f, 500f, 122f, 520f, 96f, 544f); cubicTo(66f, 572f, 96f, 610f, 62f, 646f); cubicTo(36f, 676f, 48f, 720f, -20f, 760f) }
    private val dereOlc = android.graphics.PathMeasure(dere, false); private val yolOrta = android.graphics.PathMeasure(Path().apply { moveTo(200f, 860f); cubicTo(210f, 780f, 292f, 760f, 309f, 700f); cubicTo(326f, 630f, 190f, 621f, 175f, 583f); cubicTo(161f, 545f, 238f, 522f, 230f, 506f); cubicTo(226f, 488f, 212f, 479f, 200f, 464f) }, false)
    private val nokta = FloatArray(2)
    /** Çiçeklerin yeri ([Bitki.AD] sırasıyla): yolun iki yanı */
    private val CY = floatArrayOf(236f, 700f, 372f, 712f, 196f, 668f, 344f, 640f, 170f, 632f, 300f, 612f, 134f, 616f, 246f, 588f, 122f, 584f, 224f, 560f, 150f, 552f, 262f, 520f, 288f, 566f, 104f, 652f)
    private val CR = intArrayOf(Color.rgb(255, 244, 222), Color.rgb(244, 190, 160), Color.rgb(240, 201, 135), Color.rgb(222, 205, 240))
    private val KAPALI = Color.rgb(116, 134, 112); private val SAP = Color.rgb(46, 92, 70); private val yaprak = Path()
    private fun kar(a: Int, b: Int, t: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
    /** b: bugün yeni açılıyorsa 0..1 */
    private fun cicekCiz(c: Canvas, i: Int, bt: Bitki, b: Float, t: Float, q: Paint) {
        val x = CY[i * 2]; val y = CY[i * 2 + 1]; val s = (y - 440f) / 270f * 5.4f * bt.boy * (.8f + .2f * b); val ac = bt.acik * b; val e = dalga(t, 8f, i * .19f) * 1.2f
        val kok = y + s * 3.4f; q.shader = null; q.style = Paint.Style.FILL
        // yedi günden sonra yaprak
        if (bt.n >= 7) { q.color = SAP; for (yon in intArrayOf(-1, 1)) { yaprak.rewind(); yaprak.moveTo(x, kok - s * .5f); yaprak.quadTo(x + yon * s * 1.1f, kok - s * 2f, x + yon * s * 1.9f, kok - s * 1.5f); yaprak.quadTo(x + yon * s * 1.2f, kok - s * .7f, x, kok - s * .5f); c.drawPath(yaprak, q) } }
        if (bt.kac >= 3) bas(c, i + 2, x, kok, x + s * 1.9f, y + s * 1.5f, s * .66f, ac, e, bt.bugun, q)
        if (bt.kac >= 2) bas(c, i + 1, x, kok, x - s * 1.9f, y + s * .9f, s * .74f, ac, e, bt.bugun, q)
        bas(c, i, x, kok, x, y, s, ac, e, bt.bugun, q)
    }
    /** Bir çiçek başı: ac 1 tam açık, 0 kapalı tomurcuk; kapanan başını eğer */
    private fun bas(c: Canvas, renk: Int, x0: Float, y0: Float, x1: Float, y1: Float, s: Float, ac: Float, e: Float, bugun: Boolean, q: Paint) {
        val x = x1 + e + (1f - ac) * s * .7f; val y = y1 + (1f - ac) * s * .9f; q.color = SAP; q.strokeWidth = s * .28f; c.drawLine(x0, y0, x, y, q)
        val r = kar(KAPALI, CR[renk % 4], .25f + .75f * ac)
        if (ac < .2f) { q.color = r; c.drawOval(x - s * .52f, y - s * .95f, x + s * .52f, y + s * .55f, q); q.color = SAP; c.drawOval(x - s * .5f, y - s * .05f, x + s * .5f, y + s * .62f, q); return }
        q.color = alfa(r, ((if (bugun) 34 else 15) * ac).toInt()); c.drawCircle(x, y, s * 3.2f, q); c.drawCircle(x, y, s * 2f, q); q.color = r
        val uz = s * (.36f + .44f * ac); val yr = s * (.46f + .16f * ac)
        for (k in 0 until 5) { val a = k * 72.0 * PI / 180 - PI / 2; c.drawCircle(x + (kotlin.math.cos(a) * uz).toFloat(), y + (sin(a) * uz).toFloat(), yr, q) }
        q.color = Color.rgb(196, 120, 60); c.drawCircle(x, y, s * .42f * ac, q)
    }
    private val SU = Color.rgb(150, 200, 214)
    private val KOYU2 = Color.rgb(10, 26, 22)
    private fun alfa(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
    private fun halo(c: Canvas, x: Float, y: Float, r: Float, renk: Int, a: Int) { p.style = Paint.Style.FILL; p.color = Color.BLACK; p.shader = RadialGradient(x, y, r, intArrayOf(alfa(renk, a), alfa(renk, a / 3), alfa(renk, 0)), floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, r, p); p.shader = null }

    private fun selvi(c: Canvas, x: Float, y: Float, b: Float, r: Int) = dolu(c, r) { moveTo(x, y - b); rCubicTo(b * .13f, b * .3f, b * .17f, b * .62f, b * .05f, b * .93f); rLineTo(0f, b * .07f); rLineTo(-b * .1f, 0f); rLineTo(0f, -b * .07f); rCubicTo(-b * .12f, -b * .31f, -b * .08f, -b * .63f, b * .05f, -b * .93f); close() }
    private val DAL = floatArrayOf(-.42f, .12f, -.36f, -.12f, -.14f, -.27f, .12f, -.27f, .34f, -.12f, .42f, .13f)
    private fun hurma(c: Canvas, x: Float, y: Float, b: Float, r: Int) {
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = b * .06f; p.color = r
        c.drawPath(Path().apply { moveTo(x, y); rQuadTo(b * .1f, -b * .5f, -b * .02f, -b * .92f) }, p)
        for (i in 0 until 6) { val dx = DAL[i * 2]; val dy = DAL[i * 2 + 1]
            dolu(c, r) { moveTo(x - b * .02f, y - b * .92f); rQuadTo(b * dx * .55f, b * (dy - .26f), b * dx, b * dy); rQuadTo(-b * dx * .4f, b * (-dy * .4f - .06f), -b * dx, -b * dy); close() } }
    }
    private fun nar(c: Canvas, x: Float, y: Float, b: Float, r: Int, meyve: Boolean) {
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = b * .07f; p.color = r; c.drawLine(x, y, x, y - b * .5f, p)
        dolu(c, r) { moveTo(x - b * .38f, y - b * .5f); rCubicTo(-b * .1f, -b * .3f, b * .18f, -b * .5f, b * .38f, -b * .45f); rCubicTo(b * .24f, -b * .05f, b * .46f, b * .2f, b * .38f, b * .45f); rCubicTo(-b * .1f, b * .2f, -b * .66f, b * .2f, -b * .76f, 0f); close() }
        if (meyve) { p.color = Color.rgb(217, 105, 79); for (m in listOf(-.18f to -.6f, .12f to -.74f, .2f to -.5f, -.03f to -.48f)) c.drawCircle(x + b * m.first, y + b * m.second, b * .045f, p) }
    }

    /** Döküldükçe yavaşlayan dalga: -1..1, periyot saniye */
    private fun dalga(t: Float, sn: Float, faz: Float = 0f) = sin(((t / sn + faz) * 2 * PI)).toFloat()

    override fun onDraw(c: Canvas) {
        val w = width; val h = hMax; if (w == 0 || h == 0) return
        val b = bmp ?: yap(w, h).also { bmp = it }
        val alt = height - h.toFloat()      // klavye açıkken üst kısım görünür kalsın
        c.save(); if (alt < 0) c.clipRect(0, 0, w, height)
        val now = System.currentTimeMillis(); val gec = ((now - gecisAt) / 2600f).coerceIn(0f, 1f)
        if (eski != null && gec < 1f) { bp.alpha = 255; c.drawBitmap(eski!!, null, android.graphics.Rect(0, 0, w, h), bp); bp.alpha = (gec * 255).toInt() } else { eski = null; bp.alpha = 255 }
        c.drawBitmap(b, null, android.graphics.Rect(0, 0, w, h), bp)
        val t = ((System.nanoTime() - t0) / 1e9f); val r = renk[vakit]
        c.save(); c.translate(ox, oy); c.scale(k, k)
        // ufuktaki ışık nefes alır
        val ip = isikP ?: Paint(Paint.ANTI_ALIAS_FLAG).also { isikP = it }
        ip.shader = null; val n = .5f + .5f * dalga(t, 11f); val guc = 1f + cicek * .09f
        ip.color = Color.BLACK; ip.shader = RadialGradient(200f, 456f, 104f, intArrayOf(alfa(r.isik, ((36 + 60 * n) * guc).toInt().coerceAtMost(220)), alfa(r.isik, 0)), null, Shader.TileMode.CLAMP); c.drawCircle(200f, 456f, 104f, ip); ip.shader = null
        if (vakit == 0) for (i in 0 until 16) { ip.color = Color.argb((70 + 150 * (.5f + .5f * dalga(t, 5f + i % 5, i * .37f))).toInt(), 255, 255, 255); c.drawCircle((i * 91.7f + 30) % 400, (i * 53.3f + 24) % 340, 1.1f + (i % 3) * .3f, ip) }
        else for (i in 0..2) { val x = ((t * (1.6f + i * .5f) + i * 190f) % 640f) - 120f; val y = 292f + i * 34f; ip.color = Color.argb(26 + i * 5, 255, 250, 238); c.drawRoundRect(x - 62, y, x + 62, y + 9, 5f, 5f, ip); c.drawRoundRect(x - 34, y - 7, x + 38, y + 3, 5f, 5f, ip) }
        // öndeki ağaçlar hafifçe salınır
        agac(c, 66f, 560f, dalga(t, 9f) * .7f) { hurma(c, 66f, 560f, 120f, KOYU2) }
        agac(c, 28f, 566f, dalga(t, 10f, .2f) * .45f) { selvi(c, 28f, 566f, 112f, KOYU2) }; agac(c, 6f, 572f, dalga(t, 10f, .3f) * .45f) { selvi(c, 6f, 572f, 90f, KOYU2) }
        agac(c, 330f, 590f, dalga(t, 11f, .5f) * .4f) { nar(c, 330f, 590f, 96f, KOYU2, true) }; agac(c, 378f, 582f, dalga(t, 9.5f, .7f) * .45f) { selvi(c, 378f, 582f, 130f, KOYU2) }
        // dere ışıldar, kuşlar süzülür, amellerin çiçekleri
        if (gun >= 40) for (i in 0 until 9) { val s = (t / 26f + i / 9f) % 1f; dereOlc.getPosTan(s * dereOlc.length, nokta, null); ip.color = Color.argb((120 * sin(s * PI)).toInt().coerceIn(0, 120), 255, 255, 255); c.drawCircle(nokta[0], nokta[1], 1.2f, ip) }
        if (gun >= 15 && vakit != 0) { ip.style = Paint.Style.STROKE; ip.strokeWidth = 1.5f; ip.strokeCap = Paint.Cap.ROUND; ip.color = alfa(KOYU2, 190)
            for (i in 0..2) { val x = ((t * 7f + i * 17f) % 620f) - 100f; val y = 330f + (i % 2) * 11f + dalga(t, 9f, i * .3f) * 6; val kn = 3.4f + 2.2f * dalga(t, 1.5f, i * .3f); c.drawLine(x - 6.5f, y - kn, x, y, ip); c.drawLine(x, y, x + 6.5f, y - kn, ip) }; ip.style = Paint.Style.FILL }
        for (i in bitki.indices) bitki[i]?.let { b -> cicekCiz(c, i, b, if (i in acan) ((now - acanAt - 1600) / 2400f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } else 1f, t, ip) }
        val yr = (now - yuruAt) / 5200f
        if (yr in 0f..1f) for (i in 0 until 26) { val s = (yr * 1.25f - i * .009f); if (s !in 0f..1f) continue; yolOrta.getPosTan(s * yolOrta.length, nokta, null); val b = (1f - i / 26f); val br = 1f + (nokta[1] - 464f) / 400f * 7f
            ip.color = alfa(r.isik, (60 * b).toInt()); c.drawCircle(nokta[0], nokta[1], br * 3.2f, ip); ip.color = alfa(r.isik, (210 * b).toInt()); c.drawCircle(nokta[0], nokta[1], br * .8f, ip) }
        // yoldan yükselen ışık zerreleri
        for (i in 0 until 14) { val s = (t / (17f + i % 5 * 2) + i * .173f) % 1f; val x = 200f + (i * 47 % 260 - 130) * (1f - s * .35f) + dalga(t, 13f, i * .21f) * 9; val y = 700f - s * 260f
            ip.color = alfa(r.isik, (150 * sin(s * PI)).toInt().coerceIn(0, 150)); c.drawCircle(x, y, 1.1f + (i % 3) * .5f, ip) }
        c.restore()
        if (derin > 0f) { ip.color = Color.argb((derin * 255).toInt().coerceIn(0, 255), 7, 17, 15); c.drawRect(0f, 0f, w.toFloat(), height.toFloat(), ip) }
        c.restore()
        if (canli && !bekliyor && isShown && hasWindowFocus() && (now - sonDokunus < 120_000L || eski != null)) { bekliyor = true; postDelayed(kare, 42) }
    }
    private inline fun agac(c: Canvas, x: Float, y: Float, d: Float, f: () -> Unit) { c.save(); c.rotate(d, x, y); f(); c.restore() }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) uyan() }
    override fun onDetachedFromWindow() { removeCallbacks(kare); bekliyor = false; bmp = null; eski = null; super.onDetachedFromWindow() }
}

/**
 * "Bahçe" teması: Ahiret Yolum'un manzarası bütün uygulamanın arkasında, vakte göre değişir ama durur.
 * Ana ekranda loş, öteki sayfalarda ve bekleme ekranında daha koyu; asıl canlı hâli yalnız Ahiret Yolum'dadır.
 */
object BahceZemin {
    private var bmp: Bitmap? = null; private var iz = ""
    /** Pencereye en son çizilen vakit: ana ekrana dönünce değiştiyse yenilenir */
    var cizilen = -1; private set
    /** Ana ekranın karartması 0..80 (%); öteki sayfalar bunun üstüne koyulaşır */
    var los: Int
        get() = Db.flagInt("bahceLos").let { if (it == 0) 34 else it - 1 }.coerceIn(0, 80)
        set(v) = Db.setFlagInt("bahceLos", v.coerceIn(0, 80) + 1)
    private fun resim(c: Context, w: Int, h: Int, v: Int): Bitmap { val k = "$w/$h/$v"; bmp?.let { if (iz == k && !it.isRecycled) return it }; return BahceView(c.applicationContext).resim(w, h, v).also { bmp = it; iz = k } }
    /** 0..1 karartma: ana ekran kişinin seçtiği kadar, diğerleri okunacak kadar koyu */
    fun karart(c: Context): Float = if (c is MainActivity) los / 100f else maxOf(.70f, los / 100f)
    fun drawable(c: Context, koyu: Float = karart(c)): android.graphics.drawable.Drawable { val v = runCatching { Vakit.simdi() }.getOrDefault(2); if (c is MainActivity) cizilen = v; return Zemin(c, v, koyu, false) }
    /** Ayarlardaki küçük örnek */
    fun ornek(c: Context): android.graphics.drawable.Drawable = Zemin(c, 4, .10f, true)

    private class Zemin(val c: Context, val v: Int, val koyu: Float, val kucuk: Boolean) : android.graphics.drawable.Drawable() {
        private val p = Paint(Paint.FILTER_BITMAP_FLAG); private val r = android.graphics.Rect(); private var kendi: Bitmap? = null
        override fun draw(cv: Canvas) {
            val b = bounds; if (b.isEmpty) return
            if (kucuk) { val m = kendi ?: BahceView(c.applicationContext).resim(b.width(), b.width() * 860 / 400, v, .6f).also { kendi = it }; val y = m.height * b.height() / (b.width() * 860 / 400).coerceAtLeast(1); val o = (m.height * .53f).toInt()      // ufuk ortada
                cv.drawBitmap(m, android.graphics.Rect(0, (o - y / 2).coerceAtLeast(0), m.width, (o + y / 2).coerceAtMost(m.height)), b, p) }
            else {
                // pencere klavyeyle ya da çubuklarla küçülse de manzara ezilmesin: ekranın tamamına göre çizilir, alttan hizalanır
                val dm = c.resources.displayMetrics; val h = maxOf(b.height(), dm.heightPixels); val m = resim(c, b.width(), h, v)
                r.set(b.left, b.top, b.right, b.top + h); cv.save(); cv.clipRect(b); cv.drawBitmap(m, null, r, p); cv.restore()
            }
            val a = (koyu * 255).toInt().coerceIn(0, 255); p.color = Color.argb(a, 7, 17, 15); cv.drawRect(b, p); p.color = Color.BLACK
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }
}

/** Nefes alan ışık: oturma, dua ve dinleme ekranlarının ortasında; dokununca bir an parlar */
class NefesView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val t0 = System.nanoTime(); private var vur = 0L
    private val kare = Runnable { bekliyor = false; invalidate() }; private var bekliyor = false
    fun parla() { vur = System.currentTimeMillis(); invalidate() }
    override fun onDraw(c: Canvas) {
        val t = (System.nanoTime() - t0) / 1e9f; val n = .5f - .5f * kotlin.math.cos(t / 10f * 2 * PI).toFloat()      // 10 sn: al, ver
        val v = (1f - (System.currentTimeMillis() - vur) / 700f).coerceIn(0f, 1f)
        val r = minOf(width, height) * (.30f + .13f * n + .05f * v); val a = (70 + 50 * n + 70 * v).toInt()
        p.shader = RadialGradient(width / 2f, height / 2f, r.coerceAtLeast(1f), intArrayOf(Color.argb(a, 240, 201, 135), Color.argb(a / 3, 240, 201, 135), Color.argb(0, 240, 201, 135)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(width / 2f, height / 2f, r, p)
        if (!bekliyor && isShown && hasWindowFocus()) { bekliyor = true; postDelayed(kare, 42) }
    }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) invalidate() }
    override fun onDetachedFromWindow() { removeCallbacks(kare); bekliyor = false; super.onDetachedFromWindow() }
}

/** Sığmayan alt satıra geçer (hâl düğmeleri) */
class Sar(ctx: Context, private val ara: Int) : ViewGroup(ctx) {
    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws); var x = 0; var y = 0; var sat = 0
        for (i in 0 until childCount) { val v = getChildAt(i); v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED)
            if (x > 0 && x + v.measuredWidth > w) { x = 0; y += sat + ara; sat = 0 }; x += v.measuredWidth + ara; sat = maxOf(sat, v.measuredHeight) }
        setMeasuredDimension(w, y + sat)
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var x = 0; var y = 0; var sat = 0
        for (i in 0 until childCount) { val v = getChildAt(i); if (x > 0 && x + v.measuredWidth > r - l) { x = 0; y += sat + ara; sat = 0 }
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight); x += v.measuredWidth + ara; sat = maxOf(sat, v.measuredHeight) }
    }
}
