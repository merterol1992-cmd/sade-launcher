package com.humam.sade

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Bahçe manzarasının çizimi. Ölçüler 400 x 860'lık tuvale göredir. Renkler, eğriler ve ölçüler "Düzenlenmiş" bahçe
 * tasarımından birebir alındı. Ağır parçalar [BahceView]'de bir kez çizilip saklanır; burada kayıt okunmaz, yalnız çizilir.
 */
class Manzara(val an: An) {
    constructor(v: Int) : this(An.sabit(v))
    class R(val gok: IntArray, val dag: IntArray, val yol: IntArray, val isik: Int, val ax: Float, val ay: Float, val ar: Float)

    companion object {
        private fun h(s: String) = Color.parseColor("#$s")
        private fun r(g: String, d: String, y: String, i: String, ax: Float, ay: Float, ar: Float): R {
            fun l(s: String) = s.split(' ').map { h(it) }.toIntArray()
            return R(l(g), l(d), l(y), h(i), ax, ay, ar) }
        /** Gece, sabah, öğle, ikindi, akşam */
        val RENK = listOf(
            r("050d20 12233f 3a5072", "263c56 192e42 10262d", "93a7b6 455c6a", "f6e8c4", 300f, 304f, 15f),
            r("3d5a86 9a86a6 f6c6a2", "94799a 5d6582 2f5152", "ffe6c0 a9917a", "ffe9c4", 196f, 410f, 24f),
            r("3a86ae 7db9cb e6ecd6", "8db59f 5a937d 2f6852", "f8eccb c4b083", "fff4d6", 304f, 322f, 16f),
            r("3f6683 9aa79a f2d29a", "8c9281 56705f 284b42", "ffe9b8 ab9569", "ffeabb", 288f, 356f, 20f),
            r("33305e a04f63 f5a468", "87465e 4f3a55 253a40", "ffd5a2 8f6d5c", "ffdca0", 204f, 406f, 28f))
        /** Yazı gelince göğün kendi renginde koyulaşma oranı */
        val PERDE = floatArrayOf(.12f, .54f, .74f, .63f, .42f)
        fun perdeRenk(v: Int) = An.sabit(v).perdeRenk

        fun st(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        /** Tasarımdakiyle aynı sözde rastgele sayı: taş, yıldız ve yaprak yerleri aynı çıksın */
        fun rs(a: Int, b: Int = 0): Float { val x = sin(a * 127.1 + b * 311.7) * 43758.5453; return (x - kotlin.math.floor(x)).toFloat() }
        fun kr(a: Int, b: Int, t: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
        fun al(c: Int, a: Float) = Color.argb((a * 255).toInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
        fun dalga(t: Float, s: Float, f: Float = 0f) = sin((t / s + f) * 2 * PI).toFloat()

        /** SVG yolu (M L H V C Q Z ve küçükleri): çizim kodu tasarım dosyasıyla yan yana okunabilsin diye */
        fun yol(d: String): Path {
            val p = Path(); var i = 0; var k = 'M'; var x = 0f; var y = 0f; var sx = 0f; var sy = 0f
            fun gec() { while (i < d.length && (d[i] == ' ' || d[i] == ',')) i++ }
            fun sayi(): Float { gec(); val b = i; if (i < d.length && d[i] == '-') i++
                while (i < d.length && (d[i].isDigit() || d[i] == '.' || d[i] == 'E' || (d[i] == '-' && d[i - 1] == 'E'))) i++; return d.substring(b, i).toFloat() }
            while (true) { gec(); if (i >= d.length) break
                if (d[i].isLetter()) k = d[i++]; val ox = if (k.isLowerCase()) x else 0f; val oy = if (k.isLowerCase()) y else 0f
                when (k.uppercaseChar()) {
                    'M' -> { x = ox + sayi(); y = oy + sayi(); sx = x; sy = y; p.moveTo(x, y); k = if (k == 'M') 'L' else 'l' }
                    'L' -> { x = ox + sayi(); y = oy + sayi(); p.lineTo(x, y) }
                    'H' -> { x = ox + sayi(); p.lineTo(x, y) }
                    'V' -> { y = oy + sayi(); p.lineTo(x, y) }
                    'Q' -> { val a = ox + sayi(); val b = oy + sayi(); x = ox + sayi(); y = oy + sayi(); p.quadTo(a, b, x, y) }
                    'C' -> { val a = ox + sayi(); val b = oy + sayi(); val e = ox + sayi(); val f = oy + sayi(); x = ox + sayi(); y = oy + sayi(); p.cubicTo(a, b, e, f, x, y) }
                    'Z' -> { p.close(); x = sx; y = sy }
                    else -> throw IllegalArgumentException(d) } }
            return p
        }
        /** Tepelerin üstü: bulut ve kuşlar bunun dışına taşmaz */
        val GOK: Path by lazy { yol("M-400 -900H800V420L420 400C370 364 320 366 280 394C240 430 200 428 150 402C95 372 60 366 -20 392L-400 420Z") }

        // ---- dere: orta çizgi, dik yön ve genişlik; önde geniş, ufukta ince. Yolla aynı ufuk noktasından çıkar, uzakta onun gibi yatık kıvrılır
        private const val SYD = "M184 465C176 473 194 480 176 490C150 504 98 514 94 544C91 572 96 594 108 614C126 642 158 666 150 706C143 738 112 762 92 796"
        private const val SYS = "C76 824 52 850 32 884"
        private val SU: FloatArray by lazy { val o = PathMeasure(yol(SYD + SYS), false); val l = FloatArray(81 * 5); val p = FloatArray(2); val t = FloatArray(2)
            for (i in 0..80) { o.getPosTan(o.length * (i / 80f).pow(1.35f), p, t); val a = atan2(t[1], t[0]); l[i * 5] = p[0]; l[i * 5 + 1] = p[1]; l[i * 5 + 2] = -sin(a); l[i * 5 + 3] = cos(a)
                l[i * 5 + 4] = .8f + ((p[1] - 470) / 270).coerceIn(0f, 1f).pow(1.25f) * 21 + maxOf(0f, p[1] - 740) * .05f }; l }
        val SQ: Float by lazy { (PathMeasure(yol(SYD), false).length / PathMeasure(yol(SYD + SYS), false).length).pow(1 / 1.35f) }
    }

    val r = an.r
    /** Öğle ve gece renklerinin payı: aradaki saatlerde ikisi de kısmen */
    private val wo = an.w[2]; val wg = an.w[0]
    private fun uc(ogle: Int, orta: Int, gece: Int): Int { val b = (1 - wo - wg).coerceAtLeast(0f); fun f(k: (Int) -> Int) = (k(ogle) * wo + k(orta) * b + k(gece) * wg).toInt().coerceIn(0, 255)
        return Color.rgb(f(Color::red), f(Color::green), f(Color::blue)) }
    private fun ara(baska: Float, ogle: Float) = baska + (ogle - baska) * wo
    private fun bes(vararg x: Float): Float { var s = 0f; for (i in 0..4) s += x[i] * an.w[i]; return s }
    val K = kr(kr(Color.rgb(10, 26, 22), Color.rgb(20, 62, 46), wo), r.dag[2], .32f)
    /** Göğün [y] yüksekliğindeki rengi: durum çubuğunun arkası sahneyle aynı renkte sürsün */
    fun gok(y: Float): Int { val f = ((y + 300) / 770).coerceIn(0f, 1f); return if (f < .36f) r.gok[0] else if (f < .72f) kr(r.gok[0], r.gok[1], (f - .36f) / .36f) else kr(r.gok[1], r.gok[2], (f - .72f) / .28f) }
    val dip: Int get() = kr(Hz.ZEMIN, Hz.KOYU, wo)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    /** Derenin bir noktası: [nx], [ny] ve o yerdeki genişlik [nw] */
    var nx = 0f; private set
    var ny = 0f; private set
    var nw = 0f; private set
    fun sn(f: Float, o: Float, k: Float) { val i = (f * 80).coerceIn(0f, 79.99f); val n = i.toInt(); val u = i - n; val a = n * 5; val b = a + 5
        fun m(j: Int) = SU[a + j] + (SU[b + j] - SU[a + j]) * u
        val w = m(4) * k; nx = m(0) + m(2) * o * w; ny = m(1) + m(3) * o * w * (.45f + .35f * ((m(1) - 470) / 150).coerceIn(0f, 1f)); nw = w }

    private fun dolu(c: Canvas, d: Path, renk: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = renk; c.drawPath(d, p) }
    private fun dolu(c: Canvas, d: String, renk: Int) = dolu(c, yol(d), renk)
    /** Kenarı yumuşak dolgu: [q] sahne biriminde bulanıklık. Android en az yarım birim bulandırır; büyütülmüş tuvalde (ağaç) yol önce sahne ölçüsüne getirilir: [olcek] */
    private fun yumusak(c: Canvas, d: Path, renk: Int, q: Float, olcek: Float = 1f) { p.maskFilter = BlurMaskFilter(q, BlurMaskFilter.Blur.NORMAL)
        if (olcek == 1f) dolu(c, d, renk) else { c.save(); c.scale(1 / olcek, 1 / olcek); dolu(c, Path(d).apply { transform(android.graphics.Matrix().apply { setScale(olcek, olcek) }) }, renk); c.restore() }; p.maskFilter = null }
    private fun daire(c: Canvas, x: Float, y: Float, q: Float, renk: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = renk; c.drawCircle(x, y, q, p) }
    private fun oval(c: Canvas, x: Float, y: Float, a: Float, b: Float, renk: Int, don: Float = 0f) { p.shader = null; p.style = Paint.Style.FILL; p.color = renk
        if (don == 0f) c.drawOval(x - a, y - b, x + a, y + b, p) else { c.save(); c.rotate((don * 180 / PI).toFloat(), x, y); c.drawOval(x - a, y - b, x + a, y + b, p); c.restore() } }
    private fun cizgi(c: Canvas, d: Path, renk: Int, en: Float, uc: Paint.Cap = Paint.Cap.ROUND) { p.shader = null; p.style = Paint.Style.STROKE; p.strokeCap = uc; p.strokeWidth = en; p.color = renk; c.drawPath(d, p); p.style = Paint.Style.FILL }
    private fun halo(c: Canvas, x: Float, y: Float, q: Float, renk: Int, a: Float) { p.style = Paint.Style.FILL; p.color = Color.BLACK
        p.shader = RadialGradient(x, y, q, intArrayOf(al(renk, a), al(renk, a / 3), al(renk, 0f)), floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, q, p); p.shader = null }
    private inline fun kat(c: Canvas, k: Float, f: (Float) -> Unit) { if (k <= 0f) return; val n = if (k * 1.6f < 1f) c.saveLayerAlpha(-80f, -140f, 80f, 20f, (k * 1.6f * 255).toInt()) else c.save(); f(k); c.restoreToCount(n) }

    fun selvi(c: Canvas, x: Float, y: Float, b: Float, renk: Int) = dolu(c, Path().apply { moveTo(x, y - b); rCubicTo(b * .13f, b * .3f, b * .17f, b * .62f, b * .05f, b * .93f); rLineTo(0f, b * .07f); rLineTo(-b * .1f, 0f); rLineTo(0f, -b * .07f); rCubicTo(-b * .12f, -b * .31f, -b * .08f, -b * .63f, b * .05f, -b * .93f); close() }, renk)
    private val yaprak = floatArrayOf(-.42f, .12f, -.36f, -.12f, -.14f, -.27f, .12f, -.27f, .34f, -.12f, .42f, .13f)
    fun hurma(c: Canvas, x: Float, y: Float, b: Float, renk: Int) {
        cizgi(c, Path().apply { moveTo(x, y); rQuadTo(b * .1f, -b * .5f, -b * .02f, -b * .92f) }, renk, b * .06f)
        for (i in 0 until 6) { val u = yaprak[i * 2]; val w = yaprak[i * 2 + 1]; dolu(c, Path().apply { moveTo(x - b * .02f, y - b * .92f); rQuadTo(b * u * .55f, b * (w - .26f), b * u, b * w); rQuadTo(-b * u * .4f, b * (-w * .4f - .06f), -b * u, -b * w); close() }, renk) }
    }

    /** En arkadaki kat: gök, tepeler, yol, uzaktaki ağaçlar ve derenin yatağı ile suyu */
    fun arka(c: Canvas, b: BahceHal) {
        p.style = Paint.Style.FILL; p.color = Color.BLACK
        p.shader = LinearGradient(0f, -300f, 0f, 470f, intArrayOf(r.gok[0], r.gok[0], r.gok[1], r.gok[2]), floatArrayOf(0f, .36f, .72f, 1f), Shader.TileMode.CLAMP); c.drawRect(-400f, -900f, 800f, 520f, p); p.shader = null
        if (wg > .02f) { val n = if (wg < .99f) c.saveLayerAlpha(-400f, -900f, 800f, 520f, (wg * 255).toInt()) else c.save(); yildizlar(c); c.restoreToCount(n) }
        // doğarken ve batarken ufuk güneşin olduğu yerden kızarır
        if (an.kizil > .01f) { halo(c, r.ax, 405f, 190f, h("ff8a3c"), .62f * an.kizil); halo(c, r.ax, 408f, 95f, h("ffc06a"), .5f * an.kizil) }
        if (an.gunes) { halo(c, r.ax, r.ay, r.ar * 7, r.isik, .34f); daire(c, r.ax, r.ay, r.ar * 2.5f, al(r.isik, .07f)); daire(c, r.ax, r.ay, r.ar * 1.65f, al(r.isik, .11f)); gunes(c, 1f) }
        if (an.ay > .01f && an.dolun > 0f) { val g = an.ay * (.45f + .55f * an.dolun); halo(c, an.mx, an.my, an.mr * 7, r.isik, .3f * g); halo(c, an.mx, an.my, an.mr * 2.9f, r.isik, .3f * g); hilal(c) }
        dolu(c, "M-400 420C-250 370 -120 420 -20 392C60 366 95 372 150 402C200 428 240 430 280 394C320 366 370 364 420 400L800 420V510H-400Z", r.dag[0])
        dolu(c, "M-400 460C-200 420 -60 440 30 428C90 422 140 452 200 454C260 456 310 414 390 424L800 454V520H-400Z", r.dag[1])
        halo(c, 200f, 456f, 70f, r.isik, .59f)
        val yer = kr(Hz.ZEMIN, h("1a4537"), wo); p.color = Color.BLACK; p.shader = LinearGradient(0f, 460f, 0f, 860f, intArrayOf(r.dag[2], yer, yer, kr(Hz.ZEMIN, Hz.KOYU, wo)), floatArrayOf(0f, .6f, .8f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(yol("M-400 482C-160 452 60 462 200 464C340 466 560 450 800 484L800 900L-400 900Z"), p); p.shader = null
        if (b.yalnizGok) return
        p.shader = LinearGradient(0f, 464f, 0f, 790f, intArrayOf(r.yol[0], al(r.yol[1], .75f), al(r.yol[1], 0f)), floatArrayOf(0f, .36f, 1f), Shader.TileMode.CLAMP)
        p.maskFilter = BlurMaskFilter(.3f, BlurMaskFilter.Blur.NORMAL); c.drawPath(yol(YSOL + "L340 880C330 800 372 760 356 690C340 620 214 610 208 574C202 538 262 530 246 498C238 482 210 474 203 464Z"), p); p.shader = null
        // köprüden yola inen patika: dere, köşk ve yol birbirine bağlansın
        val pt = if (b.gor and 1 != 0) st(30f, 60f, b.a.toFloat()) else 0f
        if (pt > 0f) dolu(c, yol("M150 653C176 651 202 648 226 634L246 646C214 660 180 665 150 661Z"), al(kr(r.yol[1], r.dag[2], .25f), .5f * pt)); p.maskFilter = null
        selvi(c, 168f, 466f, 26f, r.dag[2]); selvi(c, 180f, 465f, 32f, r.dag[2]); selvi(c, 222f, 465f, 30f, r.dag[2]); selvi(c, 234f, 466f, 24f, r.dag[2]); hurma(c, 150f, 470f, 34f, r.dag[2]); hurma(c, 252f, 469f, 38f, r.dag[2])
        val g = b.buyume * 365
        SV.forEachIndexed { i, s -> val t = st(i * 12f, i * 12f + 110, g); if (t > 0f) selvi(c, s[0], s[1], s[2] * (.3f + .7f * t), kr(r.dag[2], Color.rgb(10, 38, 30), .25f + i * .1f)) }
        dere(c, b)
    }
    /** Yolun sol kenarı */
    private val YSOL = "M197 464C214 484 236 494 214 514C192 534 120 552 142 592C164 632 312 640 262 710C212 780 90 790 60 880"
    private val SV = listOf(floatArrayOf(176f, 474f, 20f), floatArrayOf(226f, 473f, 20f), floatArrayOf(166f, 483f, 27f), floatArrayOf(250f, 484f, 30f), floatArrayOf(149f, 500f, 40f), floatArrayOf(282f, 500f, 44f))
    private fun h(s: String) = Color.parseColor("#$s")

    /** Güneş: ufka yakınken büyür ve kızarır */
    fun gunes(c: Canvas, a: Float) {
        p.style = Paint.Style.FILL; p.shader = null
        if (!an.gunes) return
        p.color = Color.argb((a * 255).toInt(), 0, 0, 0); p.shader = LinearGradient(0f, r.ay - r.ar, 0f, r.ay + r.ar, kr(h("fffaf0"), h("ffd08a"), an.alcak), kr(r.isik, h("ff9a4d"), an.alcak), Shader.TileMode.CLAMP); c.drawCircle(r.ax, r.ay, r.ar, p); p.shader = null
    }
    /** Ayın o geceki hâli: aydınlık yarım çember ve ortadaki gölge sınırı. Büyürken sağdan, küçülürken soldan aydınlık */
    private fun hilal(c: Canvas) { val q = an.mr; val yon = if (an.gun < 15) 1f else -1f; val s = cos(2 * PI * an.yas).toFloat().coerceAtMost(.8f); val isik = RENK[0].isik
        // karanlık yanı gökten biraz açık; ayın önünde yıldız görünmez
        daire(c, an.mx, an.my, q, al(kr(gok(an.my), isik, .13f), .95f * an.ay))
        // aydınlık yan kenardan taşırılır, sınırı yumuşatılır, sonra ayın yuvarlağıyla kesilir: dış kenar net, iç sınır yumuşak kalır
        val ay = Path().apply { for (i in 0..36) { val a = (-PI / 2 + PI * i / 36).toFloat(); val x = cos(a) * q * 1.3f * yon; val y = sin(a) * q * 1.3f; if (i == 0) moveTo(x, y) else lineTo(x, y) }; for (i in 36 downTo 0) { val a = (-PI / 2 + PI * i / 36).toFloat(); lineTo(cos(a) * q * yon * s, sin(a) * q * 1.02f) }; close() }
        val lay = c.saveLayerAlpha(an.mx - q * 2, an.my - q * 2, an.mx + q * 2, an.my + q * 2, (an.ay * 255).toInt())
        c.save(); c.translate(an.mx, an.my); c.rotate(28f * yon); yumusak(c, ay, isik, if (an.gun in 13..16) .4f else 1.5f)
        val leke = kr(isik, Color.rgb(150, 140, 120), .5f); p.maskFilter = BlurMaskFilter(q * .14f, BlurMaskFilter.Blur.NORMAL); p.shader = null; p.style = Paint.Style.FILL; p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
        for ((x, y, b) in listOf(Triple(-.34f, -.3f, .26f), Triple(.2f, -.42f, .2f), Triple(-.12f, .22f, .3f), Triple(.42f, .1f, .18f))) { p.color = al(leke, .22f); c.drawCircle(x * q, y * q, b * q, p) }
        p.maskFilter = null; c.restore(); p.color = Color.BLACK
        val m = Path().apply { addCircle(an.mx, an.my, q, Path.Direction.CW); addRect(an.mx - q * 2, an.my - q * 2, an.mx + q * 2, an.my + q * 2, Path.Direction.CW); fillType = Path.FillType.EVEN_ODD }
        p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR); c.drawPath(m, p); p.xfermode = null; c.restoreToCount(lay) }
    /** Yazı görünürken ay göğün rengine karışır, harflerin arkasında parlamaz */
    fun ayOrt(c: Canvas, k: Float, q: Paint) { if (an.ay < .01f || an.dolun <= 0f || k < .01f) return; val g = gok(an.my); val rr = an.mr * 4.5f; q.style = Paint.Style.FILL; q.color = Color.argb((.86f * k * 255).toInt(), 0, 0, 0)
        q.shader = RadialGradient(an.mx, an.my, rr, intArrayOf(al(g, 1f), al(g, 1f), al(g, 0f)), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP); c.drawCircle(an.mx, an.my, rr, q); q.shader = null }
    private fun yildizlar(c: Canvas) {
        c.save(); c.translate(185f, 205f); c.rotate(-.62f * 180 / PI.toFloat())
        for (i in 0 until 9) { val x = -230f + i * 58; p.style = Paint.Style.FILL; p.color = Color.BLACK; p.shader = RadialGradient(x, 0f, 64f, Color.argb(33, 150, 178, 224), Color.argb(0, 150, 178, 224), Shader.TileMode.CLAMP); c.drawCircle(x, 0f, 64f, p) }; p.shader = null
        for (i in 0 until 330) daire(c, -240 + rs(i, 1) * 480, (rs(i, 2) + rs(i, 3) + rs(i, 4) - 1.5f) * 62, .22f + rs(i, 5).pow(3) * .6f, al(Color.rgb(232, 240, 255), .25f + .5f * rs(i, 6)))
        c.restore()
        for (i in 0 until 430) daire(c, rs(i, 7) * 400, 15 + rs(i, 8).pow(1.1f) * 380, .28f + rs(i, 9).pow(4) * .95f, al(if (i % 6 != 0) Color.rgb(240, 245, 255) else Color.rgb(255, 226, 190), .35f + .55f * rs(i, 10)))
    }

    private fun serit(k: Float, pay: Float): Path { val q = Path()
        for (y in intArrayOf(-1, 1)) for (i in 0..80) { val f = (if (y < 0) i else 80 - i) / 80f; sn(f, y * (1 + pay + sin(f * 38 + y * 2) * .05f), k); if (y < 0 && i == 0) q.moveTo(nx, ny) else q.lineTo(nx, ny) }
        q.close(); return q }
    /** Dere ufukta yavaşça belirir, köprüden sonra yol gibi toprağa karışır */
    private fun sonum(y: Float) = st(462f, 484f, y) * (1f - .97f * st(672f, 850f, y))
    /** Derenin yatağı hiç kaybolmaz; su [BahceHal.su] kadar. Yol gibi yalın bir şerit: ıslak toprak ve su */
    private fun dere(c: Canvas, b: BahceHal) {
        val pot = b.pot; if (pot < .02f) return; val gor = st(0f, .25f, pot); val lay = c.saveLayerAlpha(-60f, 440f, 260f, 900f, (gor * 255).toInt())
        val top = uc(Color.rgb(104, 104, 78), Color.rgb(48, 56, 50), Color.rgb(32, 46, 54)); val cim = kr(r.dag[2], if (wo > .5f) h("1a4537") else Hz.ZEMIN, .35f)
        yumusak(c, serit(pot, .16f), al(kr(top, cim, .45f), .7f), 1.6f); yumusak(c, serit(pot * .92f, 0f), al(top, .85f), .6f)
        // çakıllar yalnız su çekilince görünür
        if (b.su < .5f) for (i in 0 until 46) { sn(.12f + rs(i, 1) * .86f, (rs(i, 2) * 2 - 1) * .8f, pot); val a = .4f + nw * (.05f + rs(i, 3) * .08f); oval(c, nx, ny, a * 1.3f, a * .8f, kr(top, if (i % 3 != 0) Color.rgb(150, 146, 130) else Color.rgb(20, 26, 26), .22f)) }
        if (b.su > .01f) { val g2 = r.gok[2]; val a = st(0f, .14f, b.su); val derin = kr(kr(r.gok[1], Color.rgb(38, 96, 110), .86f), h("3d97a8"), wo)
            // gök suya vurur: ufukta açık, önde derin
            p.maskFilter = BlurMaskFilter(.3f, BlurMaskFilter.Blur.NORMAL); p.style = Paint.Style.FILL; p.color = Color.argb((a * 255).toInt(), 0, 0, 0)
            p.shader = LinearGradient(0f, 474f, 0f, 760f, intArrayOf(kr(g2, Color.rgb(70, 140, 154), .5f), kr(g2, Color.rgb(58, 128, 142), .84f), derin, kr(derin, cim, .3f)), floatArrayOf(0f, .3f, .68f, 1f), Shader.TileMode.CLAMP); c.drawPath(serit(b.en * .94f, 0f), p); p.shader = null; p.maskFilter = null }
        val n = 32; p.color = Color.BLACK; p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        p.shader = LinearGradient(0f, 460f, 0f, 860f, IntArray(n + 1) { al(Color.BLACK, sonum(460f + 400f * it / n)) }, null, Shader.TileMode.CLAMP); c.drawRect(-60f, 440f, 260f, 900f, p); p.shader = null; p.xfermode = null
        c.restoreToCount(lay)
    }
    private val iz = Path()
    /** Akan suyun ışıltıları: her karede. Tek yol olarak çizilir; parça parça çizilince uçlar üst üste binip boncuk gibi görünüyordu */
    fun akis(c: Canvas, b: BahceHal, t: Float, q: Paint) {
        if (b.pot < .02f || b.su <= .01f) return; val koyu = (1f - .45f * wg) * st(0f, .25f, b.pot) * st(0f, .14f, b.su); val k = b.en; val renk = kr(Color.rgb(226, 244, 244), r.isik, .2f)
        q.shader = null; q.style = Paint.Style.STROKE; q.strokeCap = Paint.Cap.ROUND; q.strokeJoin = Paint.Join.ROUND
        for (i in 0 until 26) { val f = (t * (.022f + rs(i, 1) * .016f) + rs(i, 2)) % 1f; val o = (rs(i, 3) * 2 - 1) * .7f; val u = .014f + rs(i, 4) * .024f; val a = minOf(1f, f * 9, (1 - f) * 7) * (.14f + .26f * rs(i, 5)) * koyu; iz.rewind()
            for (j in 0..5) { val g = minOf(1f, f + u * j / 5); sn(g, o + sin(g * 46 - t * 1.6f + i) * .07f, k); if (j == 0) iz.moveTo(nx, ny) else iz.lineTo(nx, ny) }
            q.color = al(renk, a * sonum(ny)); q.strokeWidth = .4f + nw * .06f; c.drawPath(iz, q) }
        q.style = Paint.Style.FILL
    }

    /** Öndeki kat: derenin taşları, köşk, süsenler, köprü ve yol fenerleri */
    fun on(c: Canvas, b: BahceHal) {
        if (b.yalnizGok) return
        val pot = b.pot; val su = b.su
        if (pot >= .02f) { val lay = c.saveLayerAlpha(-60f, 460f, 260f, 900f, (st(0f, .25f, pot) * 255).toInt()); val z = kr(Color.rgb(38, 64, 60), Color.rgb(125, 139, 124), wo)
            for (x in TASLAR) { sn(x[0] * SQ, x[1], maxOf(pot, .5f)); val a = nw * x[2] + 1; val px = nx; val py = ny
                if (abs(x[1]) < 1 && su > .4f) { p.shader = null; p.style = Paint.Style.STROKE; p.color = al(Color.rgb(232, 246, 246), .5f * (1f - .45f * wg) * su); p.strokeWidth = .8f + a * .08f; p.strokeCap = Paint.Cap.BUTT; val w = a * 1.35f; c.drawArc(px - w, py + a * .1f - a * .75f, px + w, py + a * .85f, 5.7f, 168.6f, false, p); p.style = Paint.Style.FILL }
                val z = kr(r.dag[2], z, .35f + .65f * sonum(py)); oval(c, px, py, a, a * .62f, z); oval(c, px - a * .15f, py - a * .2f, a * .65f, a * .28f, kr(z, r.isik, .3f), -.15f) }
            c.restoreToCount(lay) }
        val kg = if (b.gor and 2 != 0) b.k * 365f / 30 else 0f; kosk(c, 50f, 662f, 88f, kg)
        // köşkün ışığı suya dağılarak vurur
        if (kg > 335 && wo < .95f && su > .5f) { p.maskFilter = BlurMaskFilter(1.2f, BlurMaskFilter.Blur.NORMAL); for (i in 0 until 5) { sn((.7f + i * .022f) * SQ, .25f + sin(i * 2.1f) * .12f, pot * su); oval(c, nx, ny, nw * (.3f - i * .03f), .9f, al(r.isik, (.26f - i * .04f) * (1 - wo))) }; p.maskFilter = null }
        susen(c, pot, su); if (b.gor and 1 != 0) kopru(c, (b.a - 30) / 30f)
        fener(c, 251f, 566f, 20f, (b.a - 60) / 10f, 0, b.fn); fener(c, 207f, 632f, 35f, (b.a - 70) / 10f, 1, b.fn); fener(c, 332f, 650f, 36f, (b.a - 80) / 10f, 2, b.fn)
    }
    private val TASLAR = listOf(floatArrayOf(.42f, .45f, .3f), floatArrayOf(.6f, -.4f, .34f), floatArrayOf(.78f, .35f, .3f), floatArrayOf(.5f, -1.25f, .4f), floatArrayOf(.55f, 1.3f, .42f), floatArrayOf(.7f, 1.3f, .45f), floatArrayOf(.84f, -1.25f, .5f), floatArrayOf(.9f, 1.25f, .42f))
    /** Süsenlerin boyu suya bağlı; su çekilince kaybolur. Yerleri çiçeklerle çakışmaz */
    private fun susen(c: Canvas, pot: Float, su: Float) {
        val b = st(.3f, 1f, pot) * st(0f, .85f, su); if (b < .02f) return
        listOf(.47f to -1.9f, .935f to -1.7f, .74f to 1.75f, .85f to -1.75f).forEachIndexed { i, (f, o) -> sn(f * SQ, o, maxOf(pot, .7f)); val u = (9 + nw * 1.2f) * (.25f + .75f * b)
            val lay = c.saveLayerAlpha(nx - u * 1.2f, ny - u * 1.6f, nx + u * 1.2f, ny + u * .3f, (st(0f, .25f, b) * 255).toInt()); c.translate(nx, ny)
            for ((a, q) in listOf(-.5f to .72f, .46f to .78f, -.2f to 1f, .2f to .92f, 0f to .66f)) { val e = a + dalga(0f, 7f, i * .2f + a) * .03f; val x1 = sin(e) * u * q; val y1 = -cos(e) * u * q; val n = u * .055f
                dolu(c, Path().apply { moveTo(-n, 0f); quadTo(-n + x1 * .2f, y1 * .6f, x1, y1); quadTo(n + x1 * .35f, y1 * .5f, n, 0f); close() }, kr(kr(Color.rgb(42, 92, 72), Color.rgb(62, 134, 88), wo), Color.rgb(14, 40, 34), if (a > 0) .28f else 0f)) }
            for ((a, hh, m) in listOf(Triple(-.16f, 1.12f, 1f), Triple(.2f, .96f, .82f))) { val x1 = sin(a) * u * hh; val y1 = -cos(a) * u * hh; val q = u * .15f * m
                cizgi(c, Path().apply { moveTo(0f, 0f); quadTo(x1 * .2f, y1 * .6f, x1, y1) }, kr(h("2d6450"), h("3f8058"), wo), u * .03f); c.save(); c.translate(x1, y1); c.scale(q, q)
                val mor = kr(Color.rgb(146, 122, 196), Color.rgb(132, 124, 204), wg); val ac = Color.rgb(226, 216, 242)
                dolu(c, "M0 0C-.5 -.5 -1.5 -.2 -1.35 .95C-.75 1.05 -.3 .5 0 0Z", mor); dolu(c, "M0 0C.5 -.5 1.5 -.2 1.35 .95C.75 1.05 .3 .5 0 0Z", mor); dolu(c, "M0 0C-.6 .4 -.5 1.3 0 1.45C.5 1.3 .6 .4 0 0Z", kr(mor, ac, .25f))
                dolu(c, "M0 .1C-1.1 -.4 -.8 -1.6 0 -1.7C.8 -1.6 1.1 -.4 0 .1Z", ac); dolu(c, "M0 .15L-.13 .75H.13Z", Color.rgb(240, 196, 96)); c.restore() }
            c.restoreToCount(lay) }
    }
    /** Taş köprü iki yandan ortaya doğru örülür */
    private fun kopru(c: Canvas, b: Float) { if (b <= 0f) return
        val g = uc(Color.rgb(128, 112, 88), Color.rgb(84, 76, 66), Color.rgb(56, 70, 82)); val u = 62 * st(0f, 1f, b); c.save(); c.clipPath(Path().apply { addRect(94f, 600f, 94 + u / 2 + 1, 670f, Path.Direction.CW); addRect(156 - u / 2 - 1, 600f, 156f, 670f, Path.Direction.CW) })
        oval(c, 125f, 659f, 33f, 4f, Color.argb(102, 6, 18, 16)); val y = yol("M94 657V646Q125 620 156 646V657H146C145 643 136 638 125 638C114 638 105 643 104 657Z"); dolu(c, y, g)
        c.save(); c.clipPath(y); cizgi(c, Path().apply { for (i in 0..10) { val a = (PI * (1 + i / 10.0)).toFloat(); moveTo(125 + cos(a) * 21, 657 + sin(a) * 19); lineTo(125 + cos(a) * 30, 655 + sin(a) * 28) } }, kr(g, Color.rgb(10, 20, 20), .35f), .7f); c.restore()
        cizgi(c, yol("M92 646.5Q125 619 158 646.5"), kr(g, r.isik, .4f), 2.2f, Paint.Cap.BUTT); c.restore() }
    private fun fener(c: Canvas, x: Float, y: Float, b0: Float, b: Float, i: Int, fn: Float) { if (b <= 0f) return
        val isik = Color.rgb(255, 214, 140); val g = uc(Color.rgb(52, 62, 54), Color.rgb(18, 34, 31), Color.rgb(20, 34, 48)); val yan = bes(1f, .8f, 0f, .4f, .95f) * st(.7f, 1f, b) * (fn * 3 - i).coerceIn(0f, 1f)
        val lay = c.saveLayerAlpha(x - 40, y - 80, x + 40, y + 12, (st(0f, .2f, b) * 255).toInt()); c.translate(x, y); c.scale(b0 / 40, b0 / 40 * (.2f + .8f * st(0f, .7f, b)))
        if (yan > 0) { halo(c, 0f, -37f, 30f, h("ffd68c"), .5f * yan); oval(c, 0f, 1f, 20f, 4f, al(isik, .1f * yan)) }
        dolu(c, "M-.9 0V-31H.9V0Z", g); dolu(c, "M-3.5 1C-2.5 -2 -1.5 -3 -.9 -6H.9C1.5 -3 2.5 -2 3.5 1Z", g); dolu(c, "M-3 -32L-4 -41H4L3 -32Z", if (yan > 0) kr(Color.rgb(90, 84, 64), isik, yan) else Color.rgb(172, 184, 168))
        dolu(c, "M-4 -31H4V-32.6H-4ZM-5 -41H5L0 -47ZM-.4 -32V-41H.4V-32Z", g); c.restoreToCount(lay) }
    private fun sedir(c: Canvas, x: Float, y: Float, b: Float) { if (b <= 0f) return
        val g = uc(Color.rgb(122, 88, 58), Color.rgb(78, 62, 50), Color.rgb(52, 60, 70)); val lay = c.saveLayerAlpha(x - 30, y - 30, x + 30, y + 8, (st(0f, 1f, b) * 255).toInt()); c.translate(x, y); oval(c, 0f, 1f, 24f, 3.4f, Color.argb(102, 6, 18, 16))
        dolu(c, "M-18.4 0V-8H-15.6V0ZM15.6 0V-8H18.4V0Z", g); dolu(c, "M-21 -7H21V-10H-21Z", kr(g, r.isik, .18f)); if (b > .4f) dolu(c, "M-20 -10V-13Q-20 -14 -19 -14H19Q20 -14 20 -13V-10Z", kr(Color.rgb(44, 92, 100), Color.rgb(62, 128, 132), wo))
        if (b > .65f) { val s = Color.rgb(206, 140, 82); val k = Color.rgb(30, 40, 44); dolu(c, "M-19 -14C-20 -20 -18 -23 -12 -22C-6 -23 -5 -20 -6 -14Z", kr(s, k, ara(.25f, 0f))); dolu(c, "M19 -14C20 -20 18 -23 12 -22C6 -23 5 -20 6 -14Z", kr(s, k, ara(.35f, .1f))) }
        c.restoreToCount(lay) }

    /** Köşk: dört ayak, kemerler, geniş saçaklı kurşun kubbe. [gn] 0..365: yapımın neresinde */
    private fun kosk(c: Canvas, x: Float, y: Float, b: Float, gn: Float) {
        if (gn <= 0f) return
        val g = uc(Color.rgb(112, 88, 64), Color.rgb(82, 70, 60), Color.rgb(52, 66, 78)); val yan = kr(g, r.isik, ara(.22f, .38f)); val cat = uc(Color.rgb(74, 112, 106), Color.rgb(44, 78, 76), Color.rgb(34, 62, 78))
        fun a(q: Float, s: Float) = st(q, s, gn)
            val kan = a(330f, 345f); val fen = bes(1f, .7f, 0f, .35f, .85f) * kan; c.save(); c.translate(x, y); c.scale(b / 100, b / 100)
        kat(c, a(0f, 10f)) { oval(c, 4f, 3f, 56f, 8f, al(kr(Color.rgb(5, 15, 13), Color.rgb(16, 52, 38), wo), ara(.5f, .45f))) }
        for (i in 0 until 10) kat(c, a(8 + i * 2.1f, 14 + i * 2.1f)) { val px = -46 + i * 9.2f; dolu(c, "M${px + .5f} 0V-5.5H${px + 8.7f}V0Z", if (i % 2 != 0) g else kr(g, r.isik, .1f)) }
        kat(c, a(30f, 58f)) { k -> dolu(c, "M-46 0V-9H${-46 + 92 * k}V0Z", g); dolu(c, "M-46 -9H${-46 + 92 * k}V-11.5H-46Z", yan) }
        if (fen > 0) halo(c, 0f, -36f, 46f, r.isik, .56f * fen)
        for ((j, i) in listOf(-24f, 24f).withIndex()) { val k = a(62f + j * 8, 88f + j * 8); if (k > 0) dolu(c, "M${i - 1.6f} -11V${-11 - 49 * k}H${i + 1.6f}V-11Z", kr(g, Color.rgb(34, 64, 54), .45f)) }
        for ((j, i) in listOf(-39f, 39f, -13f, 13f).withIndex()) { val k = a(66f + j * 11, 86f + j * 11); val u = -11 - 51 * k; if (k > 0) { dolu(c, "M${i - 2.4f} -11V${u}H${i + 2.4f}V-11Z", g); dolu(c, "M${i - 2.4f} -11V${u}H${i - 1}V-11Z", yan) } }
        for ((j, i) in listOf(-26f, 26f, 0f).withIndex()) kat(c, a(120f + j * 14, 137f + j * 14)) { k -> c.translate(i, -8 * (1 - k)); dolu(c, "M-13 -44V-64H13V-44C11 -53 6 -57 0 -60C-6 -57 -11 -53 -13 -44Z", g) }
        kat(c, a(165f, 215f)) { k -> c.scale(.3f + .7f * k, 1f); dolu(c, "M-56 -62C-44 -65 -38 -70 -34 -75H34C38 -70 44 -65 56 -62Z", cat); dolu(c, "M-56 -62H56V-59.5H-56Z", yan) }
        kat(c, a(215f, 275f)) { k -> c.clipRect(-60f, -75 - 36 * k, 60f, -74f); dolu(c, "M-31 -75C-31 -92 -14 -99 0 -109C14 -99 31 -92 31 -75Z", cat); dolu(c, "M-27 -76C-26 -90 -12 -97 -2 -104C-10 -95 -18 -90 -19 -76Z", kr(cat, r.isik, .34f)); dolu(c, "M-31 -75H31V-72.5H-31Z", yan) }
        kat(c, a(278f, 298f)) { val z = kr(Color.rgb(200, 150, 80), r.isik, .2f); cizgi(c, yol("M0 -108V-119"), z, 1.6f); daire(c, 0f, -113f, 2f, z) }
        kat(c, a(300f, 318f)) { for ((s, d) in listOf(-39 to -13, 13 to 39)) cizgi(c, Path().apply { moveTo(s.toFloat(), -24f); lineTo(d.toFloat(), -24f); var i = s + 5; while (i < d) { moveTo(i.toFloat(), -24f); lineTo(i.toFloat(), -11f); i += 5 } }, g, 1.5f, Paint.Cap.BUTT) }
        kat(c, a(316f, 330f)) { dolu(c, "M-12 4V-4H12V4Z", yan); dolu(c, "M-9 0V-9H9V0Z", g) }
        if (kan > 0) { cizgi(c, yol("M0 -60V-48"), g, .8f); dolu(c, "M-3 -48H3L4 -41H-4Z", kr(g, Color.rgb(255, 223, 154), ara(kan, .45f))) }
        // iş sürerken kenarda bekleyen taşlar
        if (gn < 330 && gn > 3) listOf(54f to 0f, 61f to 0f, 57.5f to -5f, -55f to 0f).forEachIndexed { i, (s, q) -> if (gn < 300 - i * 60) dolu(c, "M${s - 3.2f} ${q + 2}V${q - 2.6f}H${s + 3.2f}V${q + 2}Z", if (i % 2 != 0) yan else g) }
        c.restore()
    }

    /** Dallar: başlangıç, büküm, uç, kalınlık; dallar hiç eksilmez, yalnız yapraklar */
    private object Dal { val l = ArrayList<FloatArray>(); val u = ArrayList<FloatArray>()
        init { listOf(floatArrayOf(-.47f, -.56f, .031f), floatArrayOf(-.27f, -.82f, .034f), floatArrayOf(.03f, -.93f, .036f), floatArrayOf(.31f, -.8f, .034f), floatArrayOf(.49f, -.53f, .031f)).forEachIndexed { i, (x, y, w) ->
            val ax = .004f; val ay = -.27f - (2 - abs(i - 2)) * .045f; val qx = x * .42f; val qy = y * .5f - .13f; l += floatArrayOf(ax, ay, qx, qy, x, y, w, .007f); u += floatArrayOf(x, y, .165f)
            for ((s, y1, b) in listOf(Triple(.5f, if (i % 2 != 0) 1 else -1, .17f), Triple(.74f, if (i % 2 != 0) -1 else 1, .13f))) { val bx = (1 - s) * (1 - s) * ax + 2 * s * (1 - s) * qx + s * s * x; val by = (1 - s) * (1 - s) * ay + 2 * s * (1 - s) * qy + s * s * y
                val ac = atan2(y - qy, x - qx) + y1 * .75f; val ex = bx + cos(ac) * b; val ey = by + sin(ac) * b; l += floatArrayOf(bx, by, bx + cos(ac - y1 * .5f) * b * .55f, by + sin(ac - y1 * .5f) * b * .55f, ex, ey, w * .42f, .005f); if (ey < -.4f) u += floatArrayOf(ex, ey, .125f) } }
            u += floatArrayOf(-.12f, -.66f, .17f); u += floatArrayOf(.16f, -.66f, .17f); u += floatArrayOf(0f, -.8f, .16f) } }
    private val ana = kr(uc(Color.rgb(52, 112, 74), Color.rgb(34, 74, 58), Color.rgb(28, 62, 62)), r.dag[2], .3f)
    /** Ağaç ve altındaki sedir: kökü (314, 600) */
    fun agac(c: Canvas, h: BahceHal) {
        if (h.yalnizGok) return
        sedir(c, 357f, 603f, st(90f, 120f, h.a.toFloat()))
        val b = h.boy; val B = 130 * (.13f + .87f * b); val yp = h.yp; val gv = uc(Color.rgb(92, 68, 50), Color.rgb(78, 66, 58), Color.rgb(62, 78, 92)); val sag = ((r.ax - 294) / 60f).coerceIn(-1f, 1f); c.save(); c.translate(314f, 600f)
        val gw = B * (.12f + .34f * b * (.4f + .6f * yp)); oval(c, 0f, 2f, gw, B * .032f, Color.argb(97, 6, 16, 14))
        val yer = if (b > .3f) st(0f, .5f, 1 - yp) * st(0f, .12f, yp + if (h.bos in 1..12) .12f else 0f) else 0f
        if (yer > .01f) for (i in 0 until 26) if (rs(i, 3) < 1.1f - yp) oval(c, (rs(i, 1) - .5f) * B * 1.05f, 2 + (rs(i, 2) - .3f) * B * .09f, B * .017f, B * .008f, al(kr(ana, if (i % 3 != 0) Color.rgb(150, 104, 54) else Color.rgb(110, 120, 60), .65f), yer), rs(i, 4) * 3)
        c.save(); c.scale(B, B); dolu(c, "M-.062 .01C-.03 -.03 -.026 -.16 -.022 -.36L.03 -.36C.03 -.16 .036 -.03 .07 .012Z", gv)
        for (d in Dal.l) { val q = Path(); val n = FloatArray(36)
            for (i in 0..8) { val s = i / 8f; fun m(j: Int) = (1 - s) * (1 - s) * d[j] + 2 * s * (1 - s) * d[2 + j] + s * s * d[4 + j]
                fun e(j: Int) = 2 * (1 - s) * (d[2 + j] - d[j]) + 2 * s * (d[4 + j] - d[2 + j])
                val L = hypot(e(0), e(1)).let { if (it == 0f) 1f else it }; val w = (d[6] + (d[7] - d[6]) * s) * .5f
                n[i * 4] = m(0) - e(1) / L * w; n[i * 4 + 1] = m(1) + e(0) / L * w; n[i * 4 + 2] = m(0) + e(1) / L * w; n[i * 4 + 3] = m(1) - e(0) / L * w }
            for (i in 0..8) if (i == 0) q.moveTo(n[0], n[1]) else q.lineTo(n[i * 4], n[i * 4 + 1]); for (i in 8 downTo 0) q.lineTo(n[i * 4 + 2], n[i * 4 + 3]); q.close(); dolu(c, q, gv) }
        // taç üç ton; öbek öbek seyrelir
        val bk = if (b < .35f) 1.25f else 1f
        fun obek(f: (Int, Float, Float, Float) -> Unit) = Dal.u.forEachIndexed { i, (px, py, rr) -> val s = rr * st(rs(i, 31) * .62f, rs(i, 31) * .62f + .38f, yp) * bk; if (s * B >= .3f) f(i, px, py, s) }
        val koyu = kr(ana, Color.rgb(8, 22, 20), .2f); val acik = kr(ana, r.isik, ara(.07f, .1f))
        // üç geniş ton, tek tek yaprak yok: bahçenin geri kalanı gibi yalın
        for (d in 0..2) { val q = Path(); obek { i, px, py, s0 -> if (d == 2 && (py > -.6f || i % 2 != 0)) return@obek; val s = s0 * floatArrayOf(1f, .8f, .52f)[d]; val X = px + sag * d * .025f; val Y = py - d * .028f; q.addOval(X - s, Y - s * .86f, X + s, Y + s * .86f, Path.Direction.CW) }
            yumusak(c, q, listOf(koyu, ana, acik)[d], floatArrayOf(.3f, 1.2f, 2f)[d], B) }
        c.restore()
        if (b > .5f && h.bos <= 9) MEY.forEachIndexed { j, m -> val e = (h.my * 6 - j).coerceIn(0f, 1f); val dus = if (h.bos >= 3) (1 - e) * (1 - e) else 0f; if (h.bos < 3 && e <= 0f) return@forEachIndexed
            val X = (m[0] + dus * .02f * (if (j % 2 != 0) 1 else -1)) * B; val Y = m[1] * B * (1 - dus) + dus * B * .012f * (j % 3); val q = B * .024f * (if (h.bos >= 3) 1f else e); val s = if (h.bos == 9) .5f else 1f; daire(c, X, Y, q, al(kr(Color.rgb(206, 92, 68), ana, .18f), s)); daire(c, X - q * .3f, Y - q * .3f, q * .32f, al(Color.rgb(255, 226, 196), .35f * s)) }
        c.restore()
    }
    private val MEY = listOf(floatArrayOf(-.38f, -.5f), floatArrayOf(-.16f, -.68f), floatArrayOf(.07f, -.86f), floatArrayOf(.22f, -.62f), floatArrayOf(.42f, -.55f), floatArrayOf(.02f, -.6f))
    /** Dökülen yapraklar: her karede */
    fun yapraklar(c: Canvas, h: BahceHal, t: Float, q: Paint) {
        if (h.yalnizGok) return
        val b = h.boy; val d = if (h.bos in 4..10 && b > .3f) st(0f, .12f, h.yp) * st(1.02f, .9f, h.yp) else 0f; if (d <= 0f) return; val B = 130 * (.13f + .87f * b); q.shader = null; q.style = Paint.Style.FILL
        for (i in 0 until 14) { val f = (t * (.09f + rs(i, 1) * .05f) + rs(i, 2)) % 1f; c.save(); c.translate(314 + (rs(i, 3) - .5f) * .95f * B + dalga(t, 4f, i * .3f) * 6, 600 + (-.7f + rs(i, 4) * .3f) * B * (1 - f)); c.rotate(((t * 1.1f + i * 2) * 180 / PI).toFloat())
            q.color = al(kr(ana, if (i % 2 != 0) Color.rgb(186, 122, 58) else Color.rgb(128, 140, 70), .7f), d * minOf(1f, f * 6, (1 - f) * 8)); c.drawOval(-B * .02f, -B * .009f, B * .02f, B * .009f, q); c.restore() }
    }

    // ---- gökte hareket edenler
    fun yildizTitre(c: Canvas, t: Float, q: Paint) {
        q.shader = null; q.style = Paint.Style.FILL
        for (i in 0 until 80) { val a = .5f + .5f * dalga(t, 3 + rs(i, 1) * 5, rs(i, 2)); val px = rs(i, 3) * 400; val py = 30 + rs(i, 4) * 330; val s = .55f + rs(i, 5) * .75f; q.color = Color.argb(((.25f + .75f * a) * 255 * wg).toInt(), 255, 255, 255); c.drawCircle(px, py, s, q)
            if (i % 9 == 0) { q.color = Color.argb(((.25f + .75f * a) * 127 * wg).toInt(), 255, 255, 255); q.strokeWidth = .4f; c.drawLine(px - s * 4 * a, py, px + s * 4 * a, py, q); c.drawLine(px, py - s * 4 * a, px, py + s * 4 * a, q) } }
        // on yedi saniyede bir kayan yıldız
        val n = (t / 17).toInt(); val f = (t % 17) / 1.1f; if (f < 1f && wg > .9f) { val a = 40 + rs(n, 1) * 200; val b = 246 + rs(n, 2) * 40; val u = f * 110; val l = minOf(u, 34f); val x0 = a + u - l; val y0 = b + (u - l) * .42f; val x1 = a + u; val y1 = b + u * .42f
            q.color = Color.BLACK; q.shader = LinearGradient(x0, y0, x1, y1 + .01f, Color.argb(0, 255, 255, 255), Color.argb((217 * sin(f * PI)).toInt().coerceIn(0, 217), 255, 255, 255), Shader.TileMode.CLAMP); q.strokeWidth = 1.1f; q.strokeCap = Paint.Cap.ROUND; c.drawLine(x0, y0, x1, y1, q); q.shader = null }
    }
    private class Parca(val dx: Float, val dy: Float, val yol: Path, val renk: Shader)
    private val BU = listOf(floatArrayOf(70f, 112f, 64f, 7f, .3f), floatArrayOf(290f, 170f, 56f, 6f, .45f), floatArrayOf(40f, 274f, 62f, 7f, .5f), floatArrayOf(250f, 262f, 46f, 5f, .36f), floatArrayOf(330f, 330f, 70f, 7f, .42f), floatArrayOf(120f, 338f, 54f, 5f, .62f), floatArrayOf(210f, 370f, 80f, 5f, .3f))
    private val bulutlar: List<List<Parca>> by lazy { val k = kr(r.gok[2], r.isik, .65f); BU.map { (_, _, w, hh) -> listOf(floatArrayOf(0f, 0f, 1f, 1f), floatArrayOf(w * .34f, -hh * .55f, .62f, .8f), floatArrayOf(-w * .42f, hh * .5f, .7f, .6f)).map { (dx, dy, o, a) -> val u = w * o; val n = hh * (.5f + .5f * o)
        Parca(dx, dy, Path().apply { moveTo(-u, 0f); cubicTo(-u * .55f, -n * .3f, -u * .35f, -n, -u * .05f, -n * .85f); cubicTo(u * .15f, -n * 1.25f, u * .45f, -n * .5f, u, 0f); quadTo(0f, n * .28f, -u, 0f) },
            LinearGradient(-u, 0f, u, 0f, intArrayOf(al(k, 0f), al(k, a), al(k, a), al(k, 0f)), floatArrayOf(0f, .35f, .6f, 1f), Shader.TileMode.CLAMP)) } } }
    fun bulut(c: Canvas, t: Float, perde: Float, q: Paint) { val a = bes(.13f, .62f, .7f, .6f, .62f) * (1 - .75f * perde); q.style = Paint.Style.FILL
        bulutlar.forEachIndexed { i, l -> val a = if (i > 3) a * (1 - wg) else a; if (a < .01f) return@forEachIndexed; val x = (BU[i][0] + t * BU[i][4] * 1.6f + 140) % 680 - 140; for (e in l) { c.save(); c.translate(x + e.dx, BU[i][1] + e.dy); q.color = Color.argb((a * 255).toInt(), 0, 0, 0); q.shader = e.renk; c.drawPath(e.yol, q); c.restore() } }; q.shader = null }
    private val kus = Path(); private val KUS = floatArrayOf(0f, 0f, -13f, 6f, 12f, 7f, -27f, 11f, 25f, 14f, -41f, 18f)
    /** Kuşlar çoğu zaman süzülür, ara sıra kanat çırpar */
    fun kuslar(c: Canvas, t: Float, q: Paint) { q.shader = null; q.style = Paint.Style.FILL; q.color = al(kr(r.dag[1], Color.rgb(10, 26, 30), .55f), .85f)
        for (i in 0 until 6) { val s = st(.35f, .8f, dalga(t, 7f, i * .07f)); val k = 1.6f + s * 2.6f * dalga(t, .62f, i * .19f) + (1 - s) * .9f; val b = 1 - i * .045f; c.save(); c.translate((KUS[i * 2] + t * 5.5f + 230) % 560 - 80, 318 + KUS[i * 2 + 1] + dalga(t, 16f) * 7 + dalga(t, 5f, i * .17f) * 1.2f)
            c.rotate((-.06f + dalga(t, 16f, .25f) * .08f) * 57.3f); c.scale(b, b); kus.rewind(); kus.moveTo(-7.5f, -k); kus.quadTo(-3.4f, -k * 1.25f - 1.1f, 0f, -.5f); kus.quadTo(3.4f, -k * 1.25f - 1.1f, 7.5f, -k); kus.quadTo(3.2f, -k * .75f + .2f, .5f, 1f); kus.quadTo(0f, 1.7f, -.5f, 1f); kus.quadTo(-3.2f, -k * .75f + .2f, -7.5f, -k); c.drawPath(kus, q); c.restore() } }
}

/** Bahçenin o günkü hâli. [a] toplam dolu gün (azalmaz) · [k] köşkün adımı 0..30 · [bos] üst üste boş gün · su, yaprak, meyve, fener 0..1 */
data class BahceHal(val a: Int = 0, val k: Int = 0, val bos: Int = 0, val su: Float = 1f, val yp: Float = 1f, val my: Float = 1f, val fn: Float = 1f, val gor: Int = 7) {
    /** [gor]: kişinin görmek istediği parçalar · 1 dere ve köprü · 2 köşk · 4 bahçe (yoksa yalnız gök ve tepeler). Yalnız görünüş; kayıt değişmez */
    val yalnizGok: Boolean get() = gor and 4 == 0
    val buyume: Float get() = minOf(30, a) / 30f
    val boy: Float get() = buyume.pow(.6f)
    /** Derenin bu yaşta erişebildiği genişlik: üçüncü dolu günde belirir, ay sonunda tamamlanır */
    val pot: Float get() = if (gor and 5 != 5) 0f else Manzara.st(2f, 3.5f, a.toFloat()) * (.3f + .7f * Manzara.st(3f, 30f, a.toFloat()))
    val en: Float get() = pot * (.12f + .88f * su)
    /** Bir gün geçti: dolu ya da boş */
    fun gec(dolu: Boolean): BahceHal {
        if (dolu) { val y = minOf(1f, yp + .34f); return BahceHal(minOf(120, a + 1), minOf(30, k + 1), 0, minOf(1f, maxOf(su + .14f, .25f)), y, if (y >= 1f) minOf(1f, my + .26f) else my, minOf(1f, fn + 1 / 3f)) }
        val b = minOf(bos + 1, 999); if (b < 3) return copy(bos = b)
        return copy(bos = b, k = if (k > 2) k - 1 else k, su = minOf(su, SUT[b] ?: 0f), fn = minOf(fn, maxOf(0f, (5 - b) / 3f)), yp = if (b >= 5) minOf(yp, YPT[b] ?: 0f) else yp, my = minOf(my, if (b == 3) .5f else 0f))
    }
    fun yaz() = "$a,$k,$bos,$su,$yp,$my,$fn"
    companion object {
        private val SUT = mapOf(3 to .8f, 4 to .62f, 5 to .48f, 6 to .36f, 7 to .25f, 8 to .15f, 9 to .07f); private val YPT = mapOf(5 to .8f, 6 to .58f, 7 to .36f, 8 to .16f)
        /** Kişinin ilerlemesini göstermeyen sakin manzara: tema zemini, anlatım ve çiçekleri kapatanlar için */
        val SAKIN = BahceHal(a = 30)
        fun oku(s: String): BahceHal? = runCatching { val l = s.split(','); fun f(i: Int) = l[i].toFloat().coerceIn(0f, 1f)
            BahceHal(l[0].toInt().coerceIn(0, 120), l[1].toInt().coerceIn(0, 30), l[2].toInt().coerceIn(0, 999), f(3), f(4), f(5), f(6)) }.getOrNull()
    }
}

/** Bahçenin kaydı: hangi günler dolu geçti. Ana kayıtlardan hesaplanır; onlara hiç dokunmaz */
object Bahce {
    private const val KEY = "bahce"; private const val ESKI = "bahceEski"; private const val GUN = 86_400_000L
    /** Ahiret Yolum'da herhangi bir amel. Kendiliğinden yazılanlar (kaza, mazeret, yarının niyeti) sayılmaz */
    fun dolu(o: org.json.JSONObject): Boolean = Avlu.cicek(o) > 0 || o.optString("hal").isNotEmpty() || BAYRAK.any { o.optBoolean(it) } ||
        o.optString("sunY").isNotEmpty() || o.has("niyetOk") || o.has("tq") || o.optString("not").isNotBlank() || (0..4).any { o.optBoolean("s$it") || o.optBoolean("t$it") }
    private val BAYRAK = listOf("ayet", "oruc", "teravih", "infak", "spor", "ezber", "icten", "teheccud", "kusluk", "evvabin", "kehf", "kazaK")

    /** Eskiden biriken dolu günler yeni bahçeye geçer: kimse boş bahçeye düşmez */
    private fun ilk(): Pair<String, BahceHal> {
        val v = Db.flagStr("fidan").split('|'); val eski = if (v.size == 2) v[1].toIntOrNull() else null; val son = v[0].replace("-", "")
        val n = if (eski == null) (1..59).count { dolu(Yol.day(Yol.dayKey(it))) } else { var n: Int = eski; for (i in 1..59) { if (Yol.dayKey(i) < son) break; if (dolu(Yol.day(Yol.dayKey(i)))) n++ }; n }
        return Yol.dayKey() to BahceHal(minOf(120, n), minOf(30, n))
    }
    /** Kesinleşmiş son hâl iki gün geriden tutulur: dünün unutulan kaydı sonradan işaretlenince bahçe de onu görür */
    fun hal(): BahceHal {
        val p = Db.flagStr(KEY).split('|'); val kayit = if (p.size == 2) BahceHal.oku(p[1])?.let { p[0] to it } else null
        var (gun, h) = kayit ?: ilk().also { yaz(it.first, it.second) }
        val bugun = Yol.dayKey(); if (gun > bugun) return h      // saat geri alınmış: bekler
        val gunler = (0..90).asSequence().map { Yol.dayKey(it) }.takeWhile { it >= gun }.toList().reversed()
        if (gunler.size > 3) { for (g in gunler.dropLast(3)) h = h.gec(dolu(Yol.day(g))); gun = gunler[gunler.size - 3]; yaz(gun, h) }
        for (g in gunler.takeLast(3)) if (g != bugun) h = h.gec(dolu(Yol.day(g)))
        return if (dolu(Yol.day(bugun))) h.gec(true) else h      // bugün bitmeden boş sayılmaz
    }
    private fun yaz(gun: String, h: BahceHal) = Db.setFlagStr(KEY, "$gun|${h.yaz()}")

    /** Yalnız bahçe sıfırlanır; namaz, kaza, Kur'an ve yazı kayıtları olduğu gibi kalır */
    fun bastan() { hal(); Db.setFlagStr(ESKI, "${System.currentTimeMillis()}#${Db.flagStr(KEY)}#${Db.flagStr("bitki")}"); yaz(Yol.dayKey(), BahceHal()); Bitki.sifirla() }
    /** Onay penceresi: bahçe menüsü ve Ayarlar aynısını açar */
    fun sor(a: android.app.Activity, bitti: () -> Unit) = Pencere(a).setTitle("Bahçe baştan başlasın mı?").setMessage("Bahçen boş çayıra döner, çiçeklerin de ilk günden büyür.\n\nNamaz, kaza, Kur'an ve yazı kayıtlarına dokunulmaz.\n\nBir gün içinde aynı yerden geri alabilirsin.")
        .setNegativeButton("Vazgeç", null).setPositiveButton("Baştan başla") { _, _ -> bastan(); a.toast("Bahçe baştan başladı"); bitti() }.show()
    private fun eski(): List<String>? = Db.flagStr(ESKI).split('#').takeIf { it.size == 3 && System.currentTimeMillis() - (it[0].toLongOrNull() ?: 0L) in 0..GUN }
    val geriAlinir: Boolean get() = eski() != null
    /** Aradaki günler ana kayıttan yeniden hesaplanır, hiçbir şey kaybolmaz */
    fun geriAl(): Boolean { val e = eski() ?: return false; Db.setFlagStr(KEY, e[1]); Db.setFlagStr("bitki", e[2]); Db.setFlagStr(ESKI, ""); return true }
}

/**
 * Göğün bir andaki hâli: renkler, güneşin ve ayın yeri. [w] beş vaktin renklerinin payı (toplamı 1).
 * Güneş "güneş" vaktinde soldan doğar, öğlede en yüksektedir, akşam sağdan batar; gece ay aynı yolu izler.
 */
class An(val r: Manzara.R, val w: FloatArray, val gunes: Boolean, val alcak: Float, val kizil: Float, val ay: Float, val mx: Float, val my: Float, val mr: Float, val no: Int, val gun: Int = 4) {
    /** Kameri ayın neresinde: 0 ve 1 yeni ay, .5 dolunay */
    val yas: Float get() = gun / 29.53f
    /** Ayın aydınlık payı; ayın son iki gecesi (29, 30) ay görünmez */
    val dolun: Float get() = if (gun >= 29) 0f else ((1 - cos(2 * PI * yas)) / 2).toFloat()
    val perde: Float get() { var s = 0f; for (i in 0..4) s += Manzara.PERDE[i] * w[i]; return s }
    val perdeRenk: Int = Manzara.kr(r.gok[0], Color.rgb(6, 16, 26), .7f - .08f * w[2])
    companion object {
        /** Saatten bağımsız beş sabit sahne: tema zemini, anlatım, güneşi durduranlar */
        /** Bu gecenin hicrî günü: gece akşamla başlar, akşamdan sonra ertesi gün sayılır */
        fun hicriGun(m: Int, aksam: Int): Int = runCatching { Yol.hijri(if (m >= aksam) 1 else 0).first }.getOrDefault(4)
        private fun dk() = java.util.Calendar.getInstance().let { it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE) }
        fun sabit(v: Int): An { val r = Manzara.RENK[v]; return An(r, FloatArray(5).also { it[v] = 1f }, v != 0, 0f, 0f, if (v == 0) 1f else 0f, r.ax, r.ay, r.ar, -1 - v, if (v == 0) hicriGun(dk(), Vakit.saatler()?.get(4) ?: VARSAYILAN[4]) else 4) }
        private val VARSAYILAN = intArrayOf(330, 420, 780, 960, 1110, 1200)
        /** Göğün ne sıklıkla yenileneceği: doğuş ve batışta iki, öteki saatlerde beş dakikada bir */
        fun adim(m: Int, s: IntArray?): Int { val t = s ?: VARSAYILAN; return if (m in t[0]..t[1] + 60 || m in t[4] - 60..t[5]) m / 2 * 2 else m / 5 * 5 }
        fun saat(m: Int, s: IntArray?, gun: Int? = null): An {
            val t = (s ?: VARSAYILAN).let { x -> if ((1..5).all { x[it] > x[it - 1] }) x else VARSAYILAN }
            // (dakika, vakit): aradaki saatler iki komşunun karışımı
            val sabahBit = t[1] + minOf(110, (t[2] - t[1]) * 2 / 5); val ik = t[3] + (t[4] - t[3]) * 2 / 5
            val d = arrayOf(t[0] to 0, t[1] - 8 to 1, t[1] + 25 to 1, sabahBit to 2, (t[2] + t[3]) / 2 to 2, ik to 3, t[4] - 12 to 4, t[4] + 12 to 4, t[5] to 0)
            val w = FloatArray(5); val i = d.indexOfLast { it.first <= m }
            if (i < 0 || i == d.size - 1) w[0] = 1f else { val (a, va) = d[i]; val (b, vb) = d[i + 1]; val u = (m - a) / (b - a).coerceAtLeast(1).toFloat(); w[va] += 1 - u; w[vb] += u }
            fun renk(f: (Manzara.R) -> Int): Int { var x = 0f; var y = 0f; var z = 0f; for (k in 0..4) if (w[k] > 0f) { val q = f(Manzara.RENK[k]); x += Color.red(q) * w[k]; y += Color.green(q) * w[k]; z += Color.blue(q) * w[k] }; return Color.rgb(x.toInt(), y.toInt(), z.toInt()) }
            // güneş: öğle tam ortada, iki yanı kendi süresine göre
            val g = if (m < t[2]) (m - t[1]) / (t[2] - t[1]).toFloat() * .5f else .5f + (m - t[2]) / (t[4] - t[2]).toFloat() * .5f
            val yuk = sin(g.coerceIn(0f, 1f) * PI).toFloat(); val alcak = (1 - yuk * 2.2f).coerceIn(0f, 1f); val gx = 48f + 302f * g.coerceIn(-.03f, 1.03f); val gy = (402f - 116f * yuk) + if (g < 0f) -g * 900f else if (g > 1f) (g - 1f) * 900f else 0f
            val kz = { x: Int -> (1 - abs(m - x) / 55f).coerceIn(0f, 1f) }; val kizil = maxOf(kz(t[1] + 5), kz(t[4] - 5))
            // ay: akşamdan güneşe
            val uz = Math.floorMod(t[1] - t[4], 1440); val gc = Math.floorMod(m - t[4], 1440) / uz.toFloat(); val gecen = Math.floorMod(m - t[4], 1440)
            // akşam girince soluk belirir, gece oldukça parlar
            val ay = if (gc >= 1f) 0f else if (gc < .5f) maxOf(w[0], .6f * (gecen / 15f).coerceIn(0f, 1f)) else w[0]; val ayuk = sin(gc.coerceIn(0f, 1f) * PI).toFloat()
            val r = Manzara.R(IntArray(3) { k -> renk { it.gok[k] } }, IntArray(3) { k -> renk { it.dag[k] } }, IntArray(2) { k -> renk { it.yol[k] } }, renk { it.isik }, gx, gy, 16f + 10f * alcak)
            return An(r, w, g > -.03f && g < 1.03f, alcak, kizil, ay, 72f + 262f * gc.coerceIn(0f, 1f), 322f - 48f * ayuk, 15f, adim(m, t), gun ?: hicriGun(m, t[4]))
        }
        fun simdi(): An { val c = java.util.Calendar.getInstance(); val s = Vakit.saatler(); return saat(adim(c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE), s), s) }
    }
}
