package com.humam.sade

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Pano modeli. Koordinatlar "birim" cinsindendir: 1.0 = pano genişliği.
 * Böylece farklı ekran boyutlarında yerleşim korunur.
 */
class BItem(
    val id: Long,
    val type: String,          // "img" | "note" | "ink" (el yazısı bloğu) | "text" (zeminsiz yazı)
    var x: Float, var y: Float, var w: Float, var h: Float,
    var text: String = "",
    var color: Int = 0,        // not rengi sırası
    var file: String = "",
    var tc: Int = 0,           // yazı rengi sırası (0 = otomatik)
    var fs: Int = 1,           // yazı boyu: 0 küçük, 1 normal, 2 büyük, 3 çok büyük
    /** El yazısı bloğunun çizgileri: bloğa göre, genişliğe bölünmüş koordinatlar (0..1 yatay) */
    var ink: List<Stroke> = emptyList()
) {
    fun copy() = BItem(id, type, x, y, w, h, text, color, file, tc, fs, ink)
}

/** fill: boya kovasıyla doldurulmuş alan (kapalı şeklin içi) */
/** holes: boyalı alanın içindeki boşluklar (halkanın ortası gibi); çizimde çift-tek kuralıyla boş kalır */
class Stroke(val color: Int, val width: Float, val alpha: Int, val pts: FloatArray, val fill: Boolean = false, val holes: List<FloatArray> = emptyList()) {
    /** Noktaları (ve boşlukları) dönüştürülmüş kopya: k çift ise x, tek ise y */
    fun mapPts(w: Float = width, c: Int = color, t: (Int, Float) -> Float) =
        Stroke(c, w, alpha, FloatArray(pts.size) { t(it, pts[it]) }, fill, holes.map { h -> FloatArray(h.size) { t(it, h[it]) } })

    /** Kapladığı alan (birim); ekranda görünmeyenler hiç çizilmesin diye */
    val box: RectF by lazy {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE); val h = width / 2; var i = 0
        while (i + 1 < pts.size) { r.left = minOf(r.left, pts[i] - h); r.right = maxOf(r.right, pts[i] + h); r.top = minOf(r.top, pts[i + 1] - h); r.bottom = maxOf(r.bottom, pts[i + 1] + h); i += 2 }
        r
    }
}

class Board(val id: Long, var name: String) {
    /** Zemin: 0 tema, 1 siyah, 2 beyaz kâğıt, 3 krem */
    var bg = 0
    /** Boyut: 0 ekran, 1 A4 dikey, 2 A4 yatay, 3 A3 dikey, 4 A3 yatay, 5 sonsuz */
    var size = 0
    /** Zemin deseni (Desen) ve sıklığı: 0 dar, 1 normal, 2 geniş */
    var desen = 0; var aralik = 1
    /** Zemin açık renk mi (otomatik kalem/yazı rengi için) */
    val paper: Boolean get() = when (bg) { 1 -> false; 2, 3 -> true; else -> Look.light }
    val items = mutableListOf<BItem>()
    val strokes = mutableListOf<Stroke>()

    fun toJson(): JSONObject {
        val ia = JSONArray()
        items.forEach {
            ia.put(JSONObject().put("id", it.id).put("t", it.type).put("x", it.x.toDouble()).put("y", it.y.toDouble())
                .put("w", it.w.toDouble()).put("h", it.h.toDouble()).put("tx", it.text).put("c", it.color).put("f", it.file)
                .put("tc", it.tc).put("fs", it.fs).apply { if (it.ink.isNotEmpty()) put("k", strokesJson(it.ink, 100000.0)) })
        }
        val sa = strokesJson(strokes, 10000.0)
        return JSONObject().put("id", id).put("n", name).put("i", ia).put("s", sa).put("bg", bg).put("sz", size).apply { if (desen != 0) put("ds", desen).put("da", aralik) }
    }

    companion object {
        fun from(o: JSONObject): Board {
            val b = Board(o.getLong("id"), o.optString("n", "Pano"))
            b.bg = if (o.has("bg")) o.optInt("bg") else if (o.optBoolean("pp")) 2 else 0
            b.size = o.optInt("sz"); b.desen = o.optInt("ds").coerceIn(0, 4); b.aralik = o.optInt("da", 1).coerceIn(0, 2)
            val ia = o.optJSONArray("i") ?: JSONArray()
            for (k in 0 until ia.length()) {
                val i = ia.getJSONObject(k)
                b.items += BItem(i.getLong("id"), i.getString("t"), i.getDouble("x").toFloat(), i.getDouble("y").toFloat(),
                    i.getDouble("w").toFloat(), i.getDouble("h").toFloat(), i.optString("tx"), i.optInt("c"), i.optString("f"),
                    i.optInt("tc"), i.optInt("fs", 1), strokesFrom(i.optJSONArray("k")))
            }
            b.strokes += strokesFrom(o.optJSONArray("s"))
            return b
        }

        fun strokesJson(l: List<Stroke>, q: Double): JSONArray {
            val sa = JSONArray()
            l.forEach { s ->
                val p = JSONArray()
                s.pts.forEach { v -> p.put(Math.round(v * q) / q) }
                sa.put(JSONObject().put("c", s.color).put("w", Math.round(s.width * q) / q).put("a", s.alpha).put("p", p).apply {
                    if (s.fill) put("f", 1)
                    if (s.holes.isNotEmpty()) put("h", JSONArray().apply { s.holes.forEach { h -> put(JSONArray().apply { h.forEach { v -> put(Math.round(v * q) / q) } }) } })
                })
            }
            return sa
        }

        fun strokesFrom(sa: JSONArray?): List<Stroke> {
            if (sa == null) return emptyList()
            return (0 until sa.length()).map { k ->
                val s = sa.getJSONObject(k); val p = s.getJSONArray("p")
                val ha = s.optJSONArray("h")
                Stroke(s.getInt("c"), s.getDouble("w").toFloat(), s.optInt("a", 255), FloatArray(p.length()) { p.getDouble(it).toFloat() }, s.optInt("f") == 1,
                    if (ha == null) emptyList() else (0 until ha.length()).map { j -> ha.getJSONArray(j).let { h -> FloatArray(h.length()) { h.getDouble(it).toFloat() } } })
            }
        }
    }
}

object Boards {
    val list = mutableListOf<Board>()
    private var loaded = false

    /** Not renkleri (yapışkan not kâğıtları) ve kalem renkleri. */
    val NOTE_COLORS = intArrayOf(
        Color.rgb(246, 224, 138), Color.rgb(184, 228, 178), Color.rgb(170, 204, 245),
        Color.rgb(244, 180, 198), Color.rgb(226, 228, 232)
    )
    val NOTE_NAMES = arrayOf("Sarı", "Yeşil", "Mavi", "Pembe", "Gri", "Şeffaf (yalnız yazı)")
    const val NOTE_CLEAR = 5
    val TEXT_COLORS = intArrayOf(0, Color.rgb(26, 26, 26), Color.WHITE, Color.rgb(214, 48, 49), Color.rgb(30, 100, 220), Color.rgb(30, 140, 80))
    val TEXT_NAMES = arrayOf("Otomatik", "Siyah", "Beyaz", "Kırmızı", "Mavi", "Yeşil")
    val SIZE_NAMES = arrayOf("Küçük", "Normal", "Büyük", "Çok büyük")
    private val SIZE_F = floatArrayOf(0.75f, 1f, 1.4f, 1.9f)
    val BG_NAMES = arrayOf("Tema rengi", "Siyah", "Beyaz kâğıt", "Krem")
    // yeni renkler sona eklenir (kayıtlı çizgiler renk sırasıyla saklanır)
    val PEN_COLORS = intArrayOf(0, Color.rgb(229, 72, 77), Color.rgb(62, 123, 250), Color.rgb(47, 163, 107), Color.rgb(255, 196, 0),
        Color.rgb(20, 20, 20), Color.WHITE, Color.rgb(255, 140, 40), Color.rgb(150, 90, 220), Color.rgb(240, 110, 170),
        Color.rgb(130, 90, 60), Color.rgb(140, 140, 140), Color.rgb(80, 200, 230),
        // 13-29: açık ve koyu tonlar
        Color.rgb(200, 200, 200), Color.rgb(70, 70, 70),
        Color.rgb(255, 138, 128), Color.rgb(183, 28, 28), Color.rgb(122, 20, 45), Color.rgb(250, 160, 122),
        Color.rgb(255, 204, 153), Color.rgb(255, 236, 140), Color.rgb(200, 150, 20),
        Color.rgb(150, 220, 140), Color.rgb(27, 94, 32), Color.rgb(128, 128, 0), Color.rgb(0, 105, 120),
        Color.rgb(144, 190, 255), Color.rgb(20, 40, 110), Color.rgb(200, 170, 240), Color.rgb(74, 20, 140))
    val PEN_NAMES = arrayOf("Zemine göre", "Kırmızı", "Mavi", "Yeşil", "Sarı", "Siyah", "Beyaz", "Turuncu", "Mor", "Pembe", "Kahve", "Gri", "Turkuaz",
        "Açık gri", "Koyu gri", "Açık kırmızı", "Koyu kırmızı", "Bordo", "Somon", "Şeftali", "Açık sarı", "Hardal",
        "Açık yeşil", "Koyu yeşil", "Zeytin", "Petrol", "Açık mavi", "Lacivert", "Lila", "Koyu mor")
    /** Paletteki sıra: renk aileleri satır satır (6'şar): nötr, kırmızılar, turuncu-sarı-kahve, yeşiller, mavi-mor */
    val PEN_ORDER = intArrayOf(0, 5, 6, 11, 13, 14, 1, 15, 16, 17, 18, 9, 7, 19, 4, 20, 21, 10, 3, 22, 23, 24, 12, 25, 2, 26, 27, 8, 28, 29)
    const val PAPER = 0xFFFAFAF7.toInt()

    fun load(ctx: Context) {
        if (loaded) return
        Db.init(ctx); loaded = true
        list.clear()
        runCatching {
            val a = JSONArray(Db.boardsJson.ifEmpty { "[]" })
            for (i in 0 until a.length()) list += Board.from(a.getJSONObject(i))
        }
        // eski panodaki resim ve notları ilk panoya taşı
        if (list.isEmpty()) {
            Pano.load(ctx)
            val b = Board(Goals.newId(), "Panom")
            var y = 0.05f
            for (p in Pano.items.reversed()) {
                if (p.type == "img") {
                    val r = imageRatio(ctx, p.file)
                    b.items += BItem(Goals.newId(), "img", 0.05f, y, 0.9f, 0.9f * r, p.text, 0, p.file)
                    y += 0.9f * r + 0.05f
                } else {
                    b.items += BItem(Goals.newId(), "note", 0.1f, y, 0.8f, 0.35f, p.text, 0)
                    y += 0.4f
                }
            }
            list += b
            save()
        }
    }

    fun save() {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        Db.boardsJson = a.toString()
    }

    /** Panoların sayfa sırası; listede olmayan pano sonda kalır, hiçbiri kaybolmaz */
    fun sirala(ids: List<Long>) { val y = list.sortedBy { b -> ids.indexOf(b.id).let { if (it < 0) Int.MAX_VALUE else it } }; list.clear(); list += y; save() }

    fun byId(id: Long): Board? = list.firstOrNull { it.id == id }

    fun imageRatio(ctx: Context, file: String): Float {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(File(Pano.dir(ctx), file).path, o)
        return if (o.outWidth > 0) o.outHeight.toFloat() / o.outWidth else 0.75f
    }

    // ---------------------------------------------------------------- resim önbelleği

    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Hedef genişliğe uygun örneklenmiş bitmap. */
    fun bitmap(ctx: Context, file: String, targetW: Int): Bitmap? {
        val bucket = when { targetW > 1400 -> 2048; targetW > 700 -> 1024; else -> 512 }
        val key = "$file@$bucket"
        cache.get(key)?.let { return it }
        val f = File(Pano.dir(ctx), file)
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= bucket) s *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        cache.put(key, b)
        return b
    }

    // ---------------------------------------------------------------- zeminsiz yazı ("text")
    // Yazı boyu kutunun yüksekliğinden gelir: köşeden büyütünce harfler de büyür. color: 0 zeminsiz, 1 gölgeli, 2 zeminli · tc: kalem rengi · fs: 1 kalın

    fun textLines(t: BItem) = t.text.split("\n")
    fun textBg(t: BItem) = t.color.coerceIn(0, 2)
    private fun textPaint(t: BItem, size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = if (t.fs == 1) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT }
    /** Genişliğe sığmayan satırı kelimeden böler; tek başına sığmayan kelime bölünmez */
    fun wrapText(raw: String, maxW: Float, line: Float, bold: Boolean): String {
        val size = line / 1.25f; val p = textPaint(BItem(0, "text", 0f, 0f, 0f, 0f, fs = if (bold) 1 else 0), 100f)
        fun w(x: String) = (p.measureText(x) / 100f + 0.5f) * size
        return raw.split("\n").joinToString("\n") { l ->
            if (w(l) <= maxW) return@joinToString l
            val out = StringBuilder(); var cur = ""
            for (k in l.split(" ")) { val t = if (cur.isEmpty()) k else "$cur $k"; if (cur.isEmpty() || w(t) <= maxW) cur = t else { out.append(cur).append('\n'); cur = k } }
            out.append(cur).toString()
        }
    }
    /** Genişliği yazıya uydurur */
    fun fitText(t: BItem) {
        val ls = textLines(t); val size = t.h / ls.size / 1.25f; val p = textPaint(t, 100f)
        t.w = ((ls.maxOf { p.measureText(it) } / 100f + 0.5f) * size).coerceAtLeast(size)
    }
    fun kopyala(ctx: Context, l: List<BItem>, hedef: Board) {
        val x0 = l.minOf { it.x }; val y0 = l.minOf { it.y }; val alt = contentEnd(hedef).second; val y1 = if (alt > 0f) alt + 0.04f else 0.04f
        for (i in l) { val f = if (i.type == "img" && i.file.isNotEmpty()) "k${Goals.newId()}_${i.file}".also { n -> runCatching { File(Pano.dir(ctx), i.file).copyTo(File(Pano.dir(ctx), n)) } } else i.file
            hedef.items += BItem(Goals.newId(), i.type, i.x - x0 + 0.04f, i.y - y0 + y1, i.w, i.h, i.text, i.color, f, i.tc, i.fs, i.ink) }
        save()
    }
    /** Not kâğıdında son seçilen yazı boyu */
    var notBoyu: Int
        get() = Db.flagInt("notBoyu").let { if (it in 1..4) it - 1 else 1 }
        set(v) = Db.setFlagInt("notBoyu", v.coerceIn(0, 3) + 1)
    /** Not metni kâğıda sığmıyorsa kâğıdı aşağı uzatır (kısaltmaz) */
    fun fitNote(ctx: Context, t: BItem) {
        val u = ctx.resources.displayMetrics.widthPixels.toFloat(); val d = ctx.resources.displayMetrics.density
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = (0.045f * u).coerceIn(11 * d, 22 * d) * SIZE_F[t.fs.coerceIn(0, 3)] }
        val pad = if (t.color == NOTE_CLEAR) 0.01f * u else 0.03f * u
        val l = StaticLayout.Builder.obtain(t.text, 0, t.text.length, p, (t.w * u - 2 * pad).toInt().coerceAtLeast(10)).setLineSpacing(0f, 1.15f).build()
        t.h = maxOf(t.h, ((l.lineCount * p.fontSpacing * 1.15f + 2 * pad) / u + 0.01f).coerceAtMost(3f))
    }
    private fun drawText(c: Canvas, t: BItem, r: RectF, paper: Boolean) {
        val ls = textLines(t); val lh = r.height() / ls.size; val size = lh / 1.25f; val p = textPaint(t, size); val col = penColor(t.tc, paper)
        val ters = if (Color.luminance(col) > 0.4f) Color.rgb(15, 15, 18) else Color.WHITE
        if (textBg(t) == 2) { p.color = Color.argb(185, Color.red(ters), Color.green(ters), Color.blue(ters)); c.drawRoundRect(r, size * 0.25f, size * 0.25f, p) }
        ls.forEachIndexed { i, s ->
            val y = r.top + lh * i + lh * 0.5f - (p.ascent() + p.descent()) / 2; val x = r.left + size * 0.25f
            if (textBg(t) == 1) { p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.13f; p.strokeJoin = Paint.Join.ROUND; p.color = ters; c.drawText(s, x, y, p); p.style = Paint.Style.FILL }
            p.color = col; c.drawText(s, x, y, p)
        }
    }

    // ---------------------------------------------------------------- çizim

    fun penColor(i: Int, paper: Boolean = false): Int =
        if (i == 0) (if (paper) Color.rgb(20, 20, 20) else Color.WHITE) else PEN_COLORS[i.coerceIn(0, PEN_COLORS.size - 1)]

    fun bgColor(b: Board): Int = when (b.bg) { 1 -> Color.BLACK; 2 -> PAPER; 3 -> Color.rgb(245, 238, 220); else -> Look.card }
    fun dotColor(b: Board): Int = when (b.bg) { 1 -> Color.rgb(38, 38, 38); 2 -> Color.rgb(222, 222, 216); 3 -> Color.rgb(226, 216, 194); else -> Look.cardStroke }

    /** Panoyu verilen genişlikte çizer (düzenleyici ve önizleme ortak). */
    fun draw(ctx: Context, c: Canvas, b: Board, widthPx: Int, selected: BItem? = null, vis: RectF? = null, textU: Float? = null) {
        val u = widthPx.toFloat()
        // büyütülmüş çizimde (dışa aktarma, büyüteç) yazı ve köşeler ekrandaki oranda kalsın
        val tk = if (textU != null && textU > 0f) u / textU else 1f
        val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(26, 26, 26) }
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val d0 = ctx.resources.displayMetrics.density
        val d = d0 * tk
        // boya, üstüne elle yazılanı örtmez: kesiştiği ilk el yazısı bloğundan önce çizilir
        val under = b.strokes.filter { it.fill }.toMutableList()
        val early = HashSet<Stroke>()
        fun secili(r: RectF) {
            val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2 * d; color = Look.accent
            }
            c.drawRoundRect(RectF(r.left - 3 * d, r.top - 3 * d, r.right + 3 * d, r.bottom + 3 * d), 10 * d, 10 * d, sel)
            sel.style = Paint.Style.FILL
            c.drawCircle(r.right, r.bottom, 7 * d, sel)
        }
        Satir.bul(b)?.let { Satir.ciz(c, b, it, u) }                             // satır yazısı en altta, kâğıdın üstünde
        for (it in b.items) {
            if (it.type == Satir.TUR) continue
            if (it.type == Bant.TUR) continue                                    // en üstte, çizgilerden sonra
            if (it.type == "ink" && under.isNotEmpty()) {
                val ir = RectF(it.x, it.y, it.x + it.w, it.y + it.h)
                // boyaların kendi sırası korunur: kesişenden öncekiler de birlikte çizilir
                val last = under.indexOfLast { f -> RectF.intersects(f.box, ir) }
                repeat(last + 1) { val f = under.removeAt(0); early += f; drawStroke(c, f, u, inkPaint, b.paper) }
            }
            if (vis != null && (it.x > vis.right || it.x + it.w < vis.left || it.y > vis.bottom || it.y + it.h < vis.top)) continue
            val r = RectF(it.x * u, it.y * u, (it.x + it.w) * u, (it.y + it.h) * u)
            if (it.type == "ink") {
                for (s in Ink.toBoard(it)) drawStroke(c, s, u, inkPaint, b.paper)
            } else if (it.type == "img") {
                val bmp = bitmap(ctx, it.file, r.width().toInt())
                if (bmp != null) {
                    c.save()
                    val clip = Path().apply { addRoundRect(r, 10 * d, 10 * d, Path.Direction.CW) }
                    c.clipPath(clip)
                    c.drawBitmap(bmp, null, r, img)
                    c.restore()
                }
            } else if (it.type == "text") drawText(c, it, r, b.paper)
            else {
                val clear = it.color == NOTE_CLEAR
                if (!clear) {
                    fill.color = NOTE_COLORS[it.color.coerceIn(0, NOTE_COLORS.size - 1)]
                    fill.setShadowLayer(4 * d, 0f, 1.5f * d, Color.argb(60, 0, 0, 0))
                    c.drawRoundRect(r, 8 * d, 8 * d, fill)
                    fill.clearShadowLayer()
                }
                tp.color = if (it.tc in 1 until TEXT_COLORS.size) TEXT_COLORS[it.tc]
                    else if (clear) (if (b.paper) Color.rgb(26, 26, 26) else Color.WHITE) else Color.rgb(26, 26, 26)
                tp.textSize = (0.045f * u / tk).coerceIn(11 * d0, 22 * d0) * tk * SIZE_F[it.fs.coerceIn(0, SIZE_F.size - 1)]
                val pad = if (clear) 0.01f * u else (0.03f * u).coerceAtMost(r.height() * 0.2f)
                val lw = (r.width() - 2 * pad).toInt().coerceAtLeast(10)
                val lineH = tp.fontSpacing * 1.15f
                val maxLines = ((r.height() - 2 * pad) / lineH).toInt().coerceAtLeast(1)
                val layout = StaticLayout.Builder.obtain(it.text, 0, it.text.length, tp, lw)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f)
                    .setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
                c.save()
                c.clipRect(r)
                c.translate(r.left + pad, r.top + pad)
                layout.draw(c)
                c.restore()
                if (clear && it === selected) {
                    val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = Look.gray }
                    c.drawRect(r, dash)
                }
            }
            if (it === selected) secili(r)
        }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (s in b.strokes) {
            if (s in early || vis != null && !RectF.intersects(s.box, vis)) continue
            drawStroke(c, s, u, sp, b.paper)
        }
        for (it in b.items) if (it.type == Bant.TUR && (vis == null || RectF.intersects(vis, RectF(it.x, it.y, it.x + it.w, it.y + it.h)))) {
            val r = RectF(it.x * u, it.y * u, (it.x + it.w) * u, (it.y + it.h) * u); Bant.ciz(c, it, r, d, b.paper); if (it === selected) secili(r) }
    }

    // ---------------------------------------------------------------- boyut

    val SIZE_LABELS = arrayOf("Ekran", "A4 dikey", "A4 yatay", "A3 dikey", "A3 yatay", "Sonsuz")
    /** Sabit boyutlu panolar (birim; 1 = ekran genişliği) */
    fun fixedDims(b: Board): Pair<Float, Float>? = when (b.size) {
        1 -> 1f to 1.4142f; 2 -> 1.4142f to 1f; 3 -> 1.4142f to 2f; 4 -> 2f to 1.4142f; else -> null
    }

    /** İçeriğin sağ ve alt sınırı (birim) */
    fun contentEnd(b: Board): Pair<Float, Float> {
        var r = 0f; var bt = 0f
        for (it in b.items) { r = maxOf(r, it.x + it.w); bt = maxOf(bt, it.y + it.h) }
        for (s in b.strokes) { r = maxOf(r, s.box.right); bt = maxOf(bt, s.box.bottom) }
        return r to bt
    }

    /** Dışa aktarılacak alan: sabit boyutta sayfanın tamamı, değilse içerik */
    fun exportArea(b: Board): RectF {
        fixedDims(b)?.let { return RectF(0f, 0f, it.first, it.second) }
        val (r, bt) = contentEnd(b)
        return RectF(0f, 0f, maxOf(1f, r + 0.03f), maxOf(0.3f, bt + 0.03f))
    }

    /** Panonun (ya da alanın) yüksek çözünürlüklü resmi */
    fun render(ctx: Context, b: Board, area: RectF, longSide: Int = 3000): Bitmap {
        val ppu = longSide / maxOf(area.width(), area.height())
        val bmp = Bitmap.createBitmap((area.width() * ppu).toInt().coerceAtLeast(1), (area.height() * ppu).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(if (b.bg == 0) (if (Look.light) PAPER else Color.rgb(24, 24, 24)) else bgColor(b))
        c.translate(-area.left * ppu, -area.top * ppu)
        Desen.ciz(c, b, ppu, area, area.right, area.bottom, ppu * .0016f)
        draw(ctx, c, b, ppu.toInt(), textU = ctx.resources.displayMetrics.widthPixels.toFloat())
        return bmp
    }

    fun drawStroke(c: Canvas, s: Stroke, u: Float, sp: Paint, paper: Boolean = false) {
        if (s.pts.size < 2) return
        sp.color = penColor(s.color, paper)
        sp.alpha = s.alpha
        if (s.fill) {
            // boyanmış alan: şeklin içi dolu
            val p = Path()
            fun poly(q: FloatArray) { if (q.size < 6) return; p.moveTo(q[0] * u, q[1] * u); var i = 2
                while (i + 1 < q.size) { p.lineTo(q[i] * u, q[i + 1] * u); i += 2 }; p.close() }
            poly(s.pts); s.holes.forEach { poly(it) }
            if (s.holes.isNotEmpty()) p.fillType = Path.FillType.EVEN_ODD
            val st = sp.style; sp.style = Paint.Style.FILL; c.drawPath(p, sp); sp.style = st
            return
        }
        sp.strokeWidth = s.width * u
        val p = Path()
        p.moveTo(s.pts[0] * u, s.pts[1] * u)
        var i = 2
        while (i + 1 < s.pts.size) {
            // yumuşak çizgi: ara noktalara ikinci derece eğri
            val x0 = s.pts[i - 2] * u; val y0 = s.pts[i - 1] * u
            val x1 = s.pts[i] * u; val y1 = s.pts[i + 1] * u
            p.quadTo(x0, y0, (x0 + x1) / 2, (y0 + y1) / 2)
            i += 2
        }
        p.lineTo(s.pts[s.pts.size - 2] * u, s.pts[s.pts.size - 1] * u)
        if (s.pts.size == 2) c.drawPoint(s.pts[0] * u, s.pts[1] * u, sp) else c.drawPath(p, sp)
    }

    /** Nokta, çizginin oluşturduğu çokgenin içinde mi (ışın yöntemi) */
    fun inside(s: Stroke, x: Float, y: Float): Boolean = inPoly(s.pts, x, y) && s.holes.none { inPoly(it, x, y) }

    internal fun inPoly(p: FloatArray, x: Float, y: Float): Boolean {
        val n = p.size / 2; if (n < 3) return false
        var c = false; var j = n - 1
        for (i in 0 until n) {
            val xi = p[2 * i]; val yi = p[2 * i + 1]; val xj = p[2 * j]; val yj = p[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
            j = i
        }
        return c
    }

    /** Kapalı şekil mi: başı ve sonu birbirine yakın (elle çizilmiş halka da sayılır) */
    fun closed(s: Stroke): Boolean {
        if (s.fill || s.pts.size < 8) return false
        val b = s.box; val diag = Math.hypot(b.width().toDouble(), b.height().toDouble()).toFloat()
        val gap = Math.hypot((s.pts[0] - s.pts[s.pts.size - 2]).toDouble(), (s.pts[1] - s.pts[s.pts.size - 1]).toDouble()).toFloat()
        return diag > 0.01f && gap <= maxOf(0.02f, diag * 0.2f)
    }

    /** Kutunun içinde kalan çizgiler (noktalarının en az %60'ı içeride) */
    fun strokesIn(all: List<Stroke>, box: RectF): List<Stroke> = strokesIn(all) { x, y -> box.contains(x, y) }
    fun strokesIn(all: List<Stroke>, ic: (Float, Float) -> Boolean): List<Stroke> = all.filter { s ->
        val n = s.pts.size / 2; if (n == 0) return@filter false
        var inside = 0; var i = 0
        while (i + 1 < s.pts.size) { if (ic(s.pts[i], s.pts[i + 1])) inside++; i += 2 }
        inside * 10 >= n * 6
    }

    /** Pano sayfası önizlemesi. */
    fun thumbnail(ctx: Context, b: Board, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bgColor(b))
        draw(ctx, c, b, w)
        return bmp
    }
}


/**
 * El yazısı blokları: kalemle yazılan ve birbirine yakın çizgiler kendiliğinden tek parça olur.
 * Çizgi olarak kalır (Lens'e gider, rengi değişir, silgi çalışır) ama not gibi taşınır ve büyütülür.
 */
object Ink {
    /** Ne kadar yakın çizgiler aynı bloğa girer (pano genişliğinin oranı) */
    const val GAP = 0.045f

    fun bbox(l: List<Stroke>): RectF {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (s in l) { val h = s.width / 2; var i = 0
            while (i + 1 < s.pts.size) {
                r.left = minOf(r.left, s.pts[i] - h); r.right = maxOf(r.right, s.pts[i] + h)
                r.top = minOf(r.top, s.pts[i + 1] - h); r.bottom = maxOf(r.bottom, s.pts[i + 1] + h); i += 2 } }
        return r
    }

    /** Pano koordinatlarındaki çizgilerden blok */
    fun make(id: Long, l: List<Stroke>): BItem {
        val r = bbox(l); val pad = 0.008f
        val x = r.left - pad; val y = r.top - pad
        val w = (r.width() + 2 * pad).coerceAtLeast(0.02f); val h = (r.height() + 2 * pad).coerceAtLeast(0.02f)
        val local = l.map { s -> s.mapPts(s.width / w) { k, v -> if (k % 2 == 0) (v - x) / w else (v - y) / w } }
        return BItem(id, "ink", x, y, w, h, ink = local)
    }

    /** Bloğun çizgileri pano koordinatlarında */
    fun toBoard(it: BItem): List<Stroke> = it.ink.map { s ->
        s.mapPts(s.width * it.w) { k, v -> if (k % 2 == 0) it.x + v * it.w else it.y + v * it.w }
    }

    private fun near(a: RectF, b: RectF, g: Float) =
        a.left - g <= b.right && b.left - g <= a.right && a.top - g <= b.bottom && b.top - g <= a.bottom

    /**
     * Yeni yazılan çizgileri (panoda serbest duranlar) birbirine ve yakındaki bloklara bağlar.
     * Çizgiler panodan alınıp bloklara girer. Bir şey değiştiyse true.
     */
    fun group(b: Board, fresh: Collection<Stroke>): Boolean {
        val f = fresh.filter { s -> b.strokes.any { it === s } }
        if (f.isEmpty()) return false
        // kümeler: yakın çizgiler birleşir
        val clusters = f.map { mutableListOf(it) to bbox(listOf(it)) }.toMutableList()
        var merged = true
        while (merged) {
            merged = false
            loop@ for (i in clusters.indices) for (j in i + 1 until clusters.size) {
                if (near(clusters[i].second, clusters[j].second, GAP)) {
                    clusters[i].first += clusters[j].first
                    clusters[i] = clusters[i].first to bbox(clusters[i].first)
                    clusters.removeAt(j); merged = true; break@loop
                }
            }
        }
        for ((l, box) in clusters) {
            val hits = b.items.filter { it.type == "ink" && near(RectF(it.x, it.y, it.x + it.w, it.y + it.h), box, GAP) }
            val all = hits.flatMap { toBoard(it) } + l
            val at = hits.minOfOrNull { b.items.indexOf(it) } ?: b.items.size
            b.items.removeAll { it in hits }
            b.items.add(at.coerceAtMost(b.items.size), make(hits.firstOrNull()?.id ?: Goals.newId(), all))
        }
        b.strokes.removeAll { s -> f.any { it === s } }
        return true
    }

    /** Dokunulan yer bloğun mürekkebine yakın mı (boş köşesine dokunmak alttakini seçebilsin) */
    fun hitsInk(it: BItem, x: Float, y: Float, r: Float): Boolean {
        val lx = (x - it.x) / it.w; val ly = (y - it.y) / it.w; val lr = r / it.w
        return it.ink.any { s -> Sekil.near(s, lx, ly, lr) }
    }

    /** Silgi: bloğun dokunulan çizgilerini siler; blok boşalırsa kendisi de gider */
    fun erase(b: Board, x: Float, y: Float, r: Float): Boolean {
        var changed = false
        for (it in b.items.filter { it.type == "ink" }) {
            if (x < it.x - r || x > it.x + it.w + r || y < it.y - r || y > it.y + it.h + r) continue
            val lx = (x - it.x) / it.w; val ly = (y - it.y) / it.w; val lr = r / it.w
            val keep = it.ink.filterNot { s -> Sekil.near(s, lx, ly, lr) }
            if (keep.size != it.ink.size) {
                changed = true
                if (keep.isEmpty()) b.items.remove(it)
                else { val nb = make(it.id, toBoard(it.copy().also { c -> c.ink = keep })); val idx = b.items.indexOf(it); b.items[idx] = nb }
            }
        }
        return changed
    }

    /** Normal silgi: bloğun dokunulan çizgilerinin yalnız o kısmı silinir */
    fun cut(b: Board, x: Float, y: Float, r: Float): Boolean {
        var changed = false
        for (it in b.items.filter { it.type == "ink" }) {
            if (x < it.x - r || x > it.x + it.w + r || y < it.y - r || y > it.y + it.h + r) continue
            val l = toBoard(it); var ch = false
            val nl = ArrayList<Stroke>()
            for (s in l) { val c = Sekil.cut(s, x, y, r); if (c == null) nl += s else { nl += c; ch = true } }
            if (!ch) continue
            changed = true
            if (nl.isEmpty()) b.items.remove(it) else { val idx = b.items.indexOf(it); b.items[idx] = make(it.id, nl) }
        }
        return changed
    }

    /**
     * Yeni boya, dokunulan yeri kaplayan eski boya bir el yazısı bloğunun içindeyse o bloğa, onun üstüne girer
     * (blok, panodaki boyaların üstünde çizildiği için yoksa yeni boya altta kalıp görünmüyordu). Girdiyse true.
     */
    fun putFill(b: Board, f: Stroke, x: Float, y: Float): Boolean {
        for (k in b.items.indices.reversed()) {
            val it = b.items[k]
            if (it.type != "ink") continue
            val l = toBoard(it).toMutableList()
            val at = l.indexOfLast { s -> s.fill && s.box.contains(x, y) && Boards.inside(s, x, y) }
            if (at < 0) continue
            l.add(at + 1, f); b.items[k] = make(it.id, l); return true
        }
        return false
    }

    /** Kalınlık 0..3; fosforlu kendi ölçüsünü, boyalı alan kendisini korur. Kutusu değiştiği için yeni blok döner */
    fun kalin(it: BItem, k: Int): BItem = make(it.id, toBoard(it).map { s -> if (s.fill) s else Stroke(s.color, (if (s.alpha < 255) BoardView.FOSFOR else BoardView.KALEM)[k.coerceIn(0, 3)], s.alpha, s.pts) })

    fun recolor(it: BItem, color: Int) { it.ink = it.ink.map { s -> Stroke(color, s.width, s.alpha, s.pts, s.fill, s.holes) } }
}
