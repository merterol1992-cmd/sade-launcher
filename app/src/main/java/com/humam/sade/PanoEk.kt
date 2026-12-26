package com.humam.sade

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF

/** Pano zemininin deseni. Çizgili, kareli ve kılavuz çizgili desen resme ve yazıcıya da çıkar; noktalar yalnız ekrandadır */
object Desen {
    const val NOKTA = 0; const val CIZGI = 1; const val KARE = 2; const val KILAVUZ = 3; const val DUZ = 4
    val AD = arrayOf("Noktalı", "Çizgili", "Kareli", "Kılavuz çizgili (güzel yazı)", "Düz")
    val KISA = arrayOf("Noktalı", "Çizgili", "Kareli", "Güzel yazı", "Düz")
    val ARA = arrayOf("Dar", "Normal", "Geniş")
    fun adim(b: Board): Float { val i = b.aralik.coerceIn(0, 2)
        return when (b.desen) { CIZGI -> floatArrayOf(.04f, .06f, .09f)[i]; KARE -> floatArrayOf(.035f, .05f, .075f)[i]; KILAVUZ -> floatArrayOf(.12f, .17f, .24f)[i]; else -> .05f } }
    fun cizilir(b: Board) = b.desen in CIZGI..KILAVUZ
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** u: birim başına piksel; vis: görünen alan (birim); bw, bh: panonun boyu (birim); lw: çizgi kalınlığı (px); sc: ekrandaki ek büyütme */
    fun ciz(c: Canvas, b: Board, u: Float, vis: RectF, bw: Float, bh: Float, lw: Float, sc: Float = 1f) {
        if (!cizilir(b)) return
        val s = adim(b); if (s * u * sc < (if (b.desen == KILAVUZ) 12f else 5f)) return      // çok uzaktan bakınca gri lekeye dönmesin
        val x0 = maxOf(0f, vis.left) * u; val x1 = minOf(bw, vis.right) * u; val y0 = maxOf(0f, vis.top); val y1 = minOf(bh, vis.bottom); if (x1 <= x0 || y1 <= y0) return
        p.style = Paint.Style.STROKE; p.strokeWidth = lw
        val ince = if (b.paper) Color.argb(110, 96, 140, 190) else Color.argb(78, 150, 175, 205); val taban = if (b.paper) Color.argb(150, 214, 92, 92) else Color.argb(120, 232, 130, 130)
        fun yatay(y: Float, r: Int) { if (y in y0..y1) { p.color = r; c.drawLine(x0, y * u, x1, y * u, p) } }
        var i = Math.floor((y0 / s).toDouble()).toInt().coerceAtLeast(if (b.desen == KILAVUZ) 0 else 1)
        while (i * s <= y1) {
            // kılavuz: dört çizgi, harfin oturduğu üçüncü çizgi belirgin; satırlar arasında boşluk
            if (b.desen == KILAVUZ) { val t = i * s + s * .2f; for (k in 0..3) yatay(t + k * s * .2f, if (k == 2) taban else ince) } else yatay(i * s, ince)
            i++ }
        if (b.desen == KARE) { p.color = ince; var k = Math.floor((x0 / u / s).toDouble()).toInt().coerceAtLeast(1); while (k * s * u <= x1) { c.drawLine(k * s * u, y0 * u, k * s * u, y1 * u, p); k++ } }
    }
}

/** Ezber bandı: yazının üstünü kapatır; dokununca açılır, bir daha dokununca kapanır. BItem.fs: 1 açık · tc: kalem rengi */
object Bant {
    const val TUR = "bant"
    fun acik(it: BItem) = it.fs == 1
    fun yeni(r: RectF, renk: Int = 4): BItem {
        // satırın üstünden düz çekilse de yazıyı örtecek kadar kalın olur
        val h = maxOf(r.height(), .05f); val y = (r.centerY() - h / 2).coerceAtLeast(0f)
        return BItem(Goals.newId(), TUR, r.left.coerceAtLeast(0f), y, r.width(), h, tc = renk, fs = 0) }
    fun bul(b: Board, x: Float, y: Float): BItem? = b.items.lastOrNull { it.type == TUR && x in it.x..(it.x + it.w) && y in it.y..(it.y + it.h) }
    fun varMi(b: Board) = b.items.any { it.type == TUR }
    fun hepsi(b: Board, ac: Boolean) = b.items.forEach { if (it.type == TUR) it.fs = if (ac) 1 else 0 }
    fun ciz(c: Canvas, it: BItem, r: RectF, d: Float, paper: Boolean) {
        val renk = Boards.penColor(it.tc, paper); val k = minOf(6 * d, r.height() / 3); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = renk }
        if (acik(it)) { p.alpha = 34; c.drawRoundRect(r, k, k, p); p.alpha = 190; p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d; p.pathEffect = DashPathEffect(floatArrayOf(5 * d, 4 * d), 0f); c.drawRoundRect(r, k, k, p); return }
        c.drawRoundRect(r, k, k, p)
        // bant dokusu: hafif eğik çizgiler
        c.save(); c.clipRect(r); p.color = if (Color.luminance(renk) > .4f) Color.argb(26, 0, 0, 0) else Color.argb(34, 255, 255, 255); p.strokeWidth = 3 * d; var x = r.left - r.height(); while (x < r.right) { c.drawLine(x, r.bottom, x + r.height(), r.top, p); x += 11 * d }; c.restore()
    }
}

/** Seçim yolu: çevresi çizilirse serbest seçim, köşeden köşeye çekilirse kutu */
object Kement {
    fun kutuMu(p: List<Float>): Boolean { if (p.size < 6) return true; var u = 0f; var i = 2
        while (i + 1 < p.size) { u += Math.hypot((p[i] - p[i - 2]).toDouble(), (p[i + 1] - p[i - 1]).toDouble()).toFloat(); i += 2 }
        return u <= 0f || Math.hypot((p[p.size - 2] - p[0]).toDouble(), (p[p.size - 1] - p[1]).toDouble()) / u > .8 }
    /** Çizilen yolun içinde mi: kutuda dikdörtgen, serbestte çokgen */
    fun icinde(p: List<Float>): (Float, Float) -> Boolean { val b = sinir(p); if (kutuMu(p)) return { x, y -> b.contains(x, y) }
        val a = p.toFloatArray(); return { x, y -> b.contains(x, y) && Boards.inPoly(a, x, y) } }
    fun sinir(p: List<Float>): RectF { val r = RectF(p[0], p[1], p[0], p[1]); var i = 2; while (i + 1 < p.size) { r.left = minOf(r.left, p[i]); r.right = maxOf(r.right, p[i]); r.top = minOf(r.top, p[i + 1]); r.bottom = maxOf(r.bottom, p[i + 1]); i += 2 }; return r }
}
