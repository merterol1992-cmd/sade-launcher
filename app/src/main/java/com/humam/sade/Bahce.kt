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
}
fun Context.hz(s: CharSequence, size: Float, color: Int = Hz.INK, serif: Boolean = false): TextView = label("", size, color).apply { text = s; if (serif) typeface = Typeface.SERIF; setLineSpacing(0f, if (serif) 1.12f else 1.2f) }
fun Context.hzAr(s: String, size: Float): TextView = label(s, size, Hz.INK).apply { textDirection = View.TEXT_DIRECTION_RTL; if (android.os.Build.VERSION.SDK_INT >= 23) breakStrategy = android.text.Layout.BREAK_STRATEGY_BALANCED; Hz.mushaf(this@hzAr)?.let { typeface = it }; setLineSpacing(0f, 1.15f) }

/** Uzun ayet küçülür: tek kelime alta taşmasın */
fun boyAr(s: String, en: Float): Float { val n = s.count { it.isLetter() }; return when { n > 70 -> 21f; n > 40 -> 23f; n > 26 -> minOf(en, 25f); else -> en } }

/** Pencerenin arkası (durum ve gezinme çubuğu) sahnenin renklerini alır, perdeyle birlikte koyulaşır */
class SahneZemin(private var an: An) : android.graphics.drawable.Drawable() {
    private var ust = an.r.gok[0]; private var dip = Hz.KOYU
    private val p = Paint(); private var perde = 0f; private var derin = 0f; private var derinDip = 0f
    fun ayarla(an: An, perde: Float, derin: Float, ust: Int, dip: Int, derinDip: Float = derin) { if (an === this.an && perde == this.perde && derin == this.derin && derinDip == this.derinDip && ust == this.ust && dip == this.dip) return; this.an = an; this.ust = ust; this.dip = dip; this.perde = perde; this.derin = derin; this.derinDip = derinDip; invalidateSelf() }
    override fun draw(c: Canvas) { val h = bounds.height() / 2f; val koyu = Color.rgb(7, 17, 15); val w = bounds.width().toFloat()
        p.color = Manzara.kr(Manzara.kr(ust, an.perdeRenk, an.perde * perde), koyu, derin); c.drawRect(0f, 0f, w, h, p)
        p.color = Manzara.kr(dip, koyu, derinDip); c.drawRect(0f, h, w, bounds.height().toFloat(), p) }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
}
/** Sahneye girince; null: tema geri gelir */
fun Activity.sahneZemin(v: Int?) {
    if (v == null) { Look.applyWindow(this); return }
    window.decorView.background = SahneZemin(if (Avlu.gunesli) An.simdi() else An.sabit(v))
    if (android.os.Build.VERSION.SDK_INT < 35) { @Suppress("DEPRECATION") window.statusBarColor = Color.TRANSPARENT; @Suppress("DEPRECATION") window.navigationBarColor = Color.TRANSPARENT }
    if (android.os.Build.VERSION.SDK_INT >= 30) { val m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; window.insetsController?.setSystemBarsAppearance(0, m) }
    else @Suppress("DEPRECATION") { window.decorView.systemUiVisibility = 0 }
}

/**
 * Yol ve bahçe manzarası. Duran parçalar (gök, köşk, köprü, dere yatağı, ağaç) bir kez çizilip saklanır; her karede yalnız su, bulut,
 * kuş, yıldız ve çiçekler çizilir, ağaç hafifçe salınır. Görünmüyorken ve iki dakika dokunulmayınca durur (pil).
 */
class BahceView(ctx: Context) : View(ctx) {
    var vakit = 0; private set
    /** Karartma 0..1: oturma, dua, yazma ekranlarında */
    var derin = 0f; set(v) { field = v; invalidate() }
    /** Yazı varken gök kendi renginde koyulaşır, bulutlar silikleşir: 0..1 */
    var perde = 0f; private set
    private var perdeAnim: android.animation.ValueAnimator? = null
    fun yazi(gorunur: Boolean, sure: Long = 900) { val h = if (gorunur) 1f else 0f; perdeAnim?.cancel(); if (perde == h) return
        if (!canli || sure <= 0L) { perde = h; invalidate(); return }
        perdeAnim = android.animation.ValueAnimator.ofFloat(perde, h).apply { duration = sure; addUpdateListener { perde = it.animatedValue as Float; invalidate() }; start() } }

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
    /** Köşk, dere, ağaç, köprü, fenerler: değişince eskisi yavaşça yenisine döner */
    var hal = BahceHal.SAKIN; set(v) { if (v == field) return; field = v; devret(); invalidate() }
    /** Işık yolda ufka doğru yürür (oturma, dua, Kur'an bitince) */
    private var yuruAt = 0L
    fun yuru() { if (hal.yalnizGok) return; yuruAt = System.currentTimeMillis(); uyan() }

    /** Bir kez çizilip saklanan katlar: [arka] bütün manzara, [agac] ağaç ve sedir, [on] derenin taşları ile köşk, köprü, fenerler */
    private class Kat(val arka: Bitmap, val agac: Bitmap, val on: Bitmap)
    private var m = Manzara(0)
    private var kat: Kat? = null; private var eski: Kat? = null; private var gecisAt = 0L
    private fun devret() { genise(); if (kat != null) { eski = kat; gecisAt = System.currentTimeMillis() }; kat = null }
    private var k = 1f; private var ox = 0f; private var oy = 0f

    // ---- bahçede yer: aynı manzaranın bir köşesine yaklaşılır (köşkün yanı, dere kenarı, ağacın altı, gök)
    /** Katlar [k], [ox], [oy] ile çizildi; ekranda görünen kadraj [kk], [kx], [ky]. Hareket bitince o köşe yeniden, net çizilir */
    private var kk = 1f; private var kx = 0f; private var ky = 0f
    private var genis: Kat? = null; private val g0 = FloatArray(3)
    private var yer = ""; private var kamera: android.animation.ValueAnimator? = null; private var netleniyor = 0
    /** Altta manzara daha açık kalır: 0..1 */
    private var altAcik = 0f
    private fun genise() { genis?.let { kat = it; eski = null; k = g0[0]; ox = g0[1]; oy = g0[2] }; genis = null; netleniyor++ }
    /** Köşk ya da dere henüz yoksa en yakın olan yere bakılır; boş çayıra yaklaşılmaz */
    private fun kadraj(ad: String): FloatArray? { val h = hal; if (h.yalnizGok) return if (ad == "gok") floatArrayOf(1.2f, 200f, 456f, .84f) else null
        return when (ad) { "gok" -> floatArrayOf(1.45f, 200f, 456f, .87f)
            "kosk" -> if (h.gor and 2 != 0 && h.k >= 23) floatArrayOf(1.75f, 60f, 664f, .85f) else kadraj("dere")
            "dere" -> if (h.pot > .3f && h.su > .3f) floatArrayOf(1.9f, 198f, 650f, .8f) else kadraj("agac")
            "agac" -> if (h.boy > .4f) floatArrayOf(1.65f, 318f, 602f, .84f) else floatArrayOf(1.3f, 215f, 610f, .84f)
            else -> null } }
    /** [ad]: kosk, dere, agac, gok; boş: bütün manzara. Görünüm yavaşça oraya süzülür */
    fun yer(ad: String) { if (ad == yer) return; yer = ad; suzul(true) }
    private fun suzul(yavas: Boolean) { val w = width; val h = hMax; kamera?.cancel(); if (w == 0 || h == 0) return
        genise(); val z = floatArrayOf(k, ox, oy); val f = kadraj(yer)
        val b = if (f == null) z else { val q = z[0] * f[0]; floatArrayOf(q, (w / 2f - f[1] * q).coerceIn(minOf(w - 400 * q, 0f), 0f), maxOf(h * f[3] - f[2] * q, h - 860 * q)) }
        val a = floatArrayOf(kk, kx, ky, altAcik); val son = if (f == null) 0f else 1f
        fun koy(u: Float) { kk = a[0] + (b[0] - a[0]) * u; kx = a[1] + (b[1] - a[1]) * u; ky = a[2] + (b[2] - a[2]) * u; altAcik = a[3] + (son - a[3]) * u; invalidate() }
        if (!yavas || !canli || azHareket) { kamera = null; koy(1f); postDelayed({ if (kamera == null) netle() }, 400); return }
        kamera = android.animation.ValueAnimator.ofFloat(0f, 1f).apply { duration = 1900; interpolator = android.view.animation.AccelerateDecelerateInterpolator(); addUpdateListener { koy(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() { private var iptal = false
                override fun onAnimationCancel(x: android.animation.Animator) { iptal = true }
                override fun onAnimationEnd(x: android.animation.Animator) { if (!iptal) { kamera = null; netle() } } }); start() } }
    /** Yaklaşılan köşe arka planda net çizilir, hazır olunca yerine geçer */
    private fun netle() { val w = width; val h = hMax; if (kk == k || w == 0 || kat == null) return; val no = ++netleniyor; val c = floatArrayOf(kk, kx, ky); val y = Manzara(m.an); val hl = hal
        Thread { val n = runCatching { yap(w, h, y, hl, c[0], c[1], c[2]) }.getOrNull() ?: return@Thread
            post { if (no != netleniyor || kamera != null || hl != hal || w != width || h != hMax || y.an !== m.an || kat == null || eski != null) return@post
                genis = kat; g0[0] = k; g0[1] = ox; g0[2] = oy; kat = n; k = c[0]; ox = c[1]; oy = c[2]; invalidate() } }.start() }

    private val bp = Paint(Paint.FILTER_BITMAP_FLAG); private val ip = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t0 = System.nanoTime(); private var sonDokunus = 0L
    private val canli = runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }.getOrDefault(true)
    private val kare = Runnable { bekliyor = false; invalidate() }
    private var bekliyor = false

    /** Sabit sahne: beş vakitten biri */
    fun goster(v: Int) { gunesli = false; if (v == vakit && kat != null && m.an.no == -1 - v) return; if (v != vakit || m.an.no != -1 - v) devret(); vakit = v; if (m.an.no != -1 - v) m = Manzara(v); ufuk = null; perdeS = null; invalidate() }
    /** Şu anki gök: güneş saatle birlikte yürür. Ayarı kapalıysa vaktin sabit sahnesi */
    fun simdi(v: Int = Vakit.simdi()) { if (!Avlu.gunesli) { goster(v); return }; gunesli = true; vakit = v; sonGok = System.currentTimeMillis(); an(An.simdi()) }
    fun an(a: An) { val ayni = a.no == m.an.no && a.gun == m.an.gun; if (ayni && kat != null) return; if (!ayni) { devret(); m = Manzara(a); ufuk = null; perdeS = null }; invalidate() }
    private var gunesli = false; private var sonGok = 0L; private var hazirlaniyor = false
    /** Güneş ilerledikçe yeni gök arka planda hazırlanır, hazır olunca yumuşakça yerine geçer */
    private fun gokBak(now: Long, w: Int, h: Int) { if (!gunesli || hazirlaniyor || yer.isNotEmpty() || kamera != null || now - sonGok < 20_000L) return; sonGok = now
        val a = An.simdi(); if (a.no == m.an.no) return; hazirlaniyor = true; val hl = hal
        Thread { val y = Manzara(a); val kt = runCatching { yap(w, h, y, hl) }.getOrNull(); post { hazirlaniyor = false; if (kt == null || !gunesli || hl != hal || w != width || h != hMax || kat == null) return@post; vakit = Vakit.simdi(); eski = kat; gecisAt = System.currentTimeMillis(); kat = kt; m = y; ufuk = null; perdeS = null; invalidate() } }.start() }
    /** Kuşlar ve bulutlar */
    var canliGok = true; set(v) { field = v; invalidate() }
    /** Pil için: su, bulut, kuş ve ağaç durur; güneş ve çiçekler yine işler */
    var azHareket = false; set(v) { field = v; invalidate() }
    /** Dokunulunca ya da sayfa açılınca hareket yeniden başlar */
    fun uyan() { sonDokunus = System.currentTimeMillis(); if (azHareket) { removeCallbacks(kare); bekliyor = false }; invalidate() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        // klavye açılınca manzara sıkışmasın: en büyük yüksekliğe göre
        if (w != ow || h > hMax) { hMax = maxOf(h, if (w != ow) 0 else hMax); genis = null; olc(w, hMax); kat = null; eski = null; if (yer.isNotEmpty()) suzul(true) }
    }
    private var hMax = 0
    private fun olc(w: Int, h: Int) { k = maxOf(w / 400f, h / 860f); ox = (w - 400 * k) / 2; oy = h - 860 * k; kk = k; kx = ox; ky = oy; altAcik = 0f }

    /** Tema zemini ve anlatım için duran manzara: hareket, çiçek ve kişinin ilerlemesi yok */
    fun resim(w: Int, h: Int, v: Int, olcek: Float = 0.7f, koyult: Boolean = false): Bitmap {
        vakit = v; hMax = h; m = Manzara(v); olc(w, h)
        val b = Bitmap.createBitmap((w * olcek).toInt().coerceAtLeast(1), (h * olcek).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(olcek, olcek); c.translate(ox, oy); c.scale(k, k); m.arka(c, hal)
        c.save(); c.clipPath(Manzara.GOK); m.bulut(c, 0f, 0f, ip); c.restore()
        solda(c, 0f, false); m.agac(c, hal); m.on(c, hal)
        if (koyult) { val pr = Manzara.perdeRenk(v); c.drawRect(-400f, -900f, 800f, 900f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 860f, intArrayOf(pr, pr, alfa(pr, 0)), floatArrayOf(0f, .42f, .66f), Shader.TileMode.CLAMP); alpha = (Manzara.PERDE[v] * 230).toInt() }) }
        return b
    }

    private fun yap(w: Int, h: Int, m: Manzara = this.m, hal: BahceHal = this.hal, k: Float = this.k, ox: Float = this.ox, oy: Float = this.oy): Kat {
        fun ciz(x: Float, y: Float, en: Float, boy: Float, s: Float, f: (Canvas) -> Unit): Bitmap { val b = Bitmap.createBitmap((en * s).toInt().coerceAtLeast(1), (boy * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888); val c = Canvas(b); c.scale(s, s); c.translate(ox - x, oy - y); c.scale(k, k); f(c); return b }
        val yy = ustY(k, oy, h); return Kat(ciz(0f, 0f, w.toFloat(), h.toFloat(), .7f) { m.arka(it, hal) }, ciz(ox + AX * k, oy + AY * k, AEN * k, ABOY * k, 1f) { m.agac(it, hal) }, ciz(0f, yy, w.toFloat(), h - yy, 1f) { m.on(it, hal) })
    }
    /** Öndeki kat 500'den aşağısı: boş göğe bellek harcanmaz */
    private fun ustY(k: Float, oy: Float, h: Int) = kotlin.math.floor(oy + 500 * k).coerceIn(0f, h - 1f)
    private fun solda(c: Canvas, t: Float, salla: Boolean) { if (hal.yalnizGok) return; val s = if (salla) 1f else 0f
        agac(c, 66f, 560f, Manzara.dalga(t, 9f) * .7f * s) { m.hurma(c, 66f, 560f, 120f, m.K) }; m.selvi(c, 28f, 566f, 112f, m.K); m.selvi(c, 6f, 572f, 90f, m.K) }

    private val yolOrta = android.graphics.PathMeasure(Path().apply { moveTo(200f, 860f); cubicTo(210f, 780f, 292f, 760f, 309f, 700f); cubicTo(326f, 630f, 190f, 621f, 175f, 583f); cubicTo(161f, 545f, 238f, 522f, 230f, 506f); cubicTo(226f, 488f, 212f, 479f, 200f, 464f) }, false)
    private val nokta = FloatArray(2)
    /** Çiçeklerin yeri ([Bitki.AD] sırasıyla): namazlar önde ve büyük */
    private val CY = floatArrayOf(236f, 716f, 226f, 678f, 380f, 706f, 352f, 666f, 312f, 638f, 176f, 664f, 157f, 628f, 264f, 611f, 138f, 602f, 236f, 590f, 128f, 574f, 284f, 597f, 186f, 706f, 386f, 634f)
    private val sira = (0 until CY.size / 2).sortedBy { CY[it * 2 + 1] }
    private val KAPALI = Color.rgb(116, 134, 112); private val SAP = Color.rgb(46, 92, 70); private val yaprak = Path()
    /** Namaz krem, ötekiler kehribar */
    private fun renk(i: Int) = if (i < 5) Color.rgb(255, 244, 222) else Color.rgb(240, 201, 135)
    private val parilti = Array(2) { val r = renk(it * 5); RadialGradient(0f, 0f, 1f, alfa(r, 255), alfa(r, 0), Shader.TileMode.CLAMP) }
    /** b: bugün yeni açılıyorsa 0..1 */
    private fun cicekCiz(c: Canvas, i: Int, bt: Bitki, b: Float, t: Float, q: Paint) {
        val x = CY[i * 2]; val y = CY[i * 2 + 1]; val s = (y - 440f) / 270f * 5.4f * bt.boy * (if (i < 5) 1.05f else if (i > 10) .75f else .85f) * (.8f + .2f * b); val ac = bt.acik * b; val e = Manzara.dalga(t, 8f, i * .19f) * 1.2f
        val kok = y + s * 3.4f; q.shader = null; q.style = Paint.Style.FILL; q.strokeCap = Paint.Cap.ROUND
        // hiçbiri ötekinin aynısı değil: boyu, eğimi ve yönü biraz farklı
        val hb = .84f + Manzara.rs(i, 41) * .36f; c.save(); c.translate(x, kok); c.rotate((Manzara.rs(i, 42) - .5f) * .44f * 57.3f); c.scale((if (Manzara.rs(i, 43) > .5f) 1 else -1) * hb * (.94f + Manzara.rs(i, 44) * .12f), hb); c.translate(-x, -kok)
        // yedi günden sonra yaprak
        if (bt.n >= 7) { q.color = SAP; for (yon in intArrayOf(-1, 1)) { yaprak.rewind(); yaprak.moveTo(x, kok - s * .5f); yaprak.quadTo(x + yon * s * 1.1f, kok - s * 2f, x + yon * s * 1.9f, kok - s * 1.5f); yaprak.quadTo(x + yon * s * 1.2f, kok - s * .7f, x, kok - s * .5f); c.drawPath(yaprak, q) } }
        if (bt.kac >= 3) bas(c, i, x, kok, x + s * 1.9f, y + s * 1.5f, s * .66f, ac, e, q)
        if (bt.kac >= 2) bas(c, i, x, kok, x - s * 1.9f, y + s * .9f, s * .74f, ac, e, q)
        bas(c, i, x, kok, x, y, s, ac, e, q); c.restore()
    }
    /** Bir çiçek başı: ac 1 tam açık, 0 kapalı tomurcuk; kapanan başını eğer */
    private fun bas(c: Canvas, i: Int, x0: Float, y0: Float, x1: Float, y1: Float, s: Float, ac: Float, e: Float, q: Paint) {
        val x = x1 + e + (1f - ac) * s * .7f; val y = y1 + (1f - ac) * s * .9f; q.color = SAP; q.strokeWidth = s * .28f; c.drawLine(x0, y0, x, y, q)
        val r = Manzara.kr(KAPALI, renk(i), .25f + .75f * ac)
        if (ac < .2f) { q.color = r; c.drawOval(x - s * .52f, y - s * .95f, x + s * .52f, y + s * .55f, q); q.color = SAP; c.drawOval(x - s * .5f, y - s * .05f, x + s * .5f, y + s * .62f, q); return }
        val ps = s * 3.4f; c.save(); c.translate(x, y); c.scale(ps, ps); q.color = Color.argb((77 * ac).toInt(), 0, 0, 0); q.shader = parilti[if (i < 5) 0 else 1]; c.drawCircle(0f, 0f, 1f, q); q.shader = null; c.restore(); q.color = r
        val uz = s * (.36f + .44f * ac); val yr = s * (.46f + .16f * ac); val n = if (i < 5) 5 else 6
        for (j in 0 until n) { val a = j * 2 * PI / n - PI / 2; c.drawCircle(x + (kotlin.math.cos(a) * uz).toFloat(), y + (sin(a) * uz).toFloat(), yr, q) }
        q.color = Color.rgb(196, 120, 60); c.drawCircle(x, y, s * .42f * ac, q)
    }
    private fun alfa(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
    private var ufuk: Shader? = null; private var perdeS: Shader? = null

    override fun onDraw(c: Canvas) {
        val w = width; val h = hMax; if (w == 0 || h == 0) return
        val b = kat ?: yap(w, h).also { kat = it }; val r = m.r
        val alt = height - h.toFloat()      // klavye açıkken üst kısım görünür kalsın
        c.save(); if (alt < 0) c.clipRect(0, 0, w, height)
        val now = System.currentTimeMillis(); val gec = if (eski == null) 1f else ((now - gecisAt) / 2600f).coerceIn(0f, 1f); if (gec >= 1f) eski = null
        // eskisi yenisinin altında kalır, sonra çekilir: arada soluklaşma olmaz
        val ea = ((2 - 2 * gec) * 255).toInt().coerceIn(0, 255); val ya = (gec * 2 * 255).toInt().coerceIn(0, 255); val e = eski
        val kf = kk / k; val kay = kk != k || kx != ox || ky != oy
        if (kay) { c.save(); ip.style = Paint.Style.FILL; ip.color = m.gok(-oy / k); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), ip); c.translate(kx - ox * kf, ky - oy * kf); c.scale(kf, kf) }
        fun koy(s: Bitmap, x: Float, y: Float, x1: Float, y1: Float, a: Int) { bp.alpha = a; dst.set(x, y, x1, y1); c.drawBitmap(s, null, dst, bp) }
        if (e != null) koy(e.arka, 0f, 0f, w.toFloat(), h.toFloat(), 255); koy(b.arka, 0f, 0f, w.toFloat(), h.toFloat(), (gec * 255).toInt())
        val t = if (azHareket) 3f else ((System.nanoTime() - t0) / 1e9f); gokBak(now, w, h)
        c.save(); c.translate(ox, oy); c.scale(k, k)
        c.save(); c.clipPath(Manzara.GOK); if (m.wg > .02f) m.yildizTitre(c, t, ip); if (canliGok) m.bulut(c, t, perde, ip); c.restore()
        if (canliGok && m.wg < .5f && hal.a >= 3) m.kuslar(c, t, ip)
        // ufuktaki ışık nefes alır
        val n = .5f + .5f * Manzara.dalga(t, 11f); val guc = 1f + cicek * .06f; ip.style = Paint.Style.FILL
        ip.shader = ufuk ?: RadialGradient(200f, 456f, 104f, intArrayOf(alfa(r.isik, 255), alfa(r.isik, 85), alfa(r.isik, 0)), floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP).also { ufuk = it }
        ip.color = Color.argb(((36 + 50 * n) * guc).toInt().coerceAtMost(200), 0, 0, 0); c.drawCircle(200f, 456f, 104f, ip); ip.shader = null
        solda(c, t, true)
        // ağaç kökünden hafifçe salınır
        c.save(); c.translate(0f, KOKY); c.skew(Manzara.dalga(t, 9f) * .007f, 0f); c.translate(0f, -KOKY)
        if (e != null) koy(e.agac, AX, AY, AX + AEN, AY + ABOY, ea); koy(b.agac, AX, AY, AX + AEN, AY + ABOY, if (e == null) 255 else ya); c.restore()
        m.yapraklar(c, hal, t, ip); m.akis(c, hal, t, ip); c.restore()
        val yy = ustY(k, oy, h); if (e != null) koy(e.on, 0f, yy, w.toFloat(), h.toFloat(), ea); koy(b.on, 0f, yy, w.toFloat(), h.toFloat(), if (e == null) 255 else ya)
        c.save(); c.translate(ox, oy); c.scale(k, k)
        for (i in sira) bitki.getOrNull(i)?.let { x -> cicekCiz(c, i, x, if (i in acan) ((now - acanAt - 1600) / 2400f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } else 1f, t, ip) }
        val yr = (now - yuruAt) / 5200f
        if (yr in 0f..1f) for (i in 0 until 26) { val s = (yr * 1.25f - i * .009f); if (s !in 0f..1f) continue; yolOrta.getPosTan(s * yolOrta.length, nokta, null); val u = (1f - i / 26f); val br = 1f + (nokta[1] - 464f) / 400f * 7f
            ip.color = alfa(r.isik, (60 * u).toInt()); c.drawCircle(nokta[0], nokta[1], br * 3.2f, ip); ip.color = alfa(r.isik, (210 * u).toInt()); c.drawCircle(nokta[0], nokta[1], br * .8f, ip) }
        // yazının arkası: üstte koyu, ufka doğru açılır; güneş de altında kalır ki yazının arkasında parlamasın
        // yazı varken ay da söner: avluda perdeyle, iç sayfalarda karartmayla
        maxOf(perde, (derin / .6f).coerceAtMost(1f)).let { if (it > .01f) { c.save(); c.clipPath(Manzara.GOK); m.ayOrt(c, it, ip); c.restore() } }
        if (perde > .01f) { val pr = m.an.perdeRenk; ip.shader = perdeS ?: LinearGradient(0f, 30f, 0f, 860f, intArrayOf(alfa(pr, 255), alfa(pr, 255), alfa(pr, 0)), floatArrayOf(0f, .4f, .62f), Shader.TileMode.CLAMP).also { perdeS = it }
            ip.color = Color.argb((m.an.perde * perde * 255).toInt(), 0, 0, 0); c.drawRect(-400f, -900f, 800f, 545f, ip); ip.shader = null }
        // yoldan yükselen ışık zerreleri
        for (i in 0 until 8) { val s = (t / (17f + i % 5 * 2) + i * .173f) % 1f; val x = 200f + (i * 47 % 260 - 130) * (1f - s * .35f) + Manzara.dalga(t, 13f, i * .21f) * 9; val y = 700f - s * 260f
            ip.color = alfa(r.isik, (128 * sin(s * PI)).toInt().coerceIn(0, 128)); c.drawCircle(x, y, 1.1f + (i % 3) * .4f, ip) }
        c.restore(); if (kay) c.restore()
        // yaklaşılan yerde alt yarı biraz açık kalır: köşk, dere, ağaç görünsün
        val dip = derin * (1f - .42f * altAcik)
        if (derin > 0f) { val ka = { a: Float -> Color.argb((a * 255).toInt().coerceIn(0, 255), 7, 17, 15) }; ip.color = if (altAcik > .01f) Color.BLACK else ka(derin)
            if (altAcik > .01f) ip.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(ka(derin), ka(derin), ka(dip), ka(dip), ka((derin * (1f + .16f * altAcik)).coerceAtMost(.95f))), floatArrayOf(0f, .5f, .7f, .82f, .95f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), height.toFloat(), ip); ip.shader = null }
        c.restore()
        ((context as? Activity)?.window?.decorView?.background as? SahneZemin)?.ayarla(m.an, perde, derin, m.gok(-ky / kk), m.dip, (derin * (1f + .16f * altAcik)).coerceAtMost(.95f))
        if (canli && !bekliyor && isShown && hasWindowFocus() && (now - sonDokunus < 120_000L || eski != null || kamera != null)) { bekliyor = true; postDelayed(kare, if (azHareket && eski == null && now - acanAt > 5_000L && now - yuruAt > 6_000L) 20_000L else 42L) }
    }
    private val dst = android.graphics.RectF()
    private val AX = 212f; private val AY = 450f; private val AEN = 204f; private val ABOY = 166f; private val KOKY = 600f
    private inline fun agac(c: Canvas, x: Float, y: Float, d: Float, f: () -> Unit) { c.save(); c.rotate(d, x, y); f(); c.restore() }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) uyan() }
    override fun onDetachedFromWindow() { removeCallbacks(kare); perdeAnim?.cancel(); kamera?.cancel(); netleniyor++; bekliyor = false; kat = null; eski = null; genis = null; super.onDetachedFromWindow() }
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
    private fun resim(c: Context, w: Int, h: Int, v: Int): Bitmap { val k = "$w/$h/$v"; bmp?.let { if (iz == k && !it.isRecycled) return it }; return BahceView(c.applicationContext).resim(w, h, v, koyult = true).also { bmp = it; iz = k } }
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
class Sar(ctx: Context, private val ara: Int, private val orta: Boolean = false) : ViewGroup(ctx) {
    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws); var x = 0; var y = 0; var sat = 0
        for (i in 0 until childCount) { val v = getChildAt(i); v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED)
            if (x > 0 && x + v.measuredWidth > w) { x = 0; y += sat + ara; sat = 0 }; x += v.measuredWidth + ara; sat = maxOf(sat, v.measuredHeight) }
        setMeasuredDimension(w, y + sat)
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var x = 0; var y = 0; var sat = 0; var ilk = 0
        // [orta]: her satır kendi içinde ortalanır
        fun ortala(son: Int) { if (orta) { val k = (r - l - (x - ara)) / 2; for (j in ilk until son) getChildAt(j).offsetLeftAndRight(k) }; ilk = son }
        for (i in 0 until childCount) { val v = getChildAt(i); if (x > 0 && x + v.measuredWidth > r - l) { ortala(i); x = 0; y += sat + ara; sat = 0 }
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight); x += v.measuredWidth + ara; sat = maxOf(sat, v.measuredHeight) }
        ortala(childCount)
    }
}
