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
    val type: String,          // "img" | "note"
    var x: Float, var y: Float, var w: Float, var h: Float,
    var text: String = "",
    var color: Int = 0,        // not rengi sırası
    var file: String = "",
    var tc: Int = 0,           // yazı rengi sırası (0 = otomatik)
    var fs: Int = 1            // yazı boyu: 0 küçük, 1 normal, 2 büyük, 3 çok büyük
) {
    fun copy() = BItem(id, type, x, y, w, h, text, color, file, tc, fs)
}

class Stroke(val color: Int, val width: Float, val alpha: Int, val pts: FloatArray)

class Board(val id: Long, var name: String) {
    /** Zemin: 0 tema, 1 siyah, 2 beyaz kâğıt, 3 krem */
    var bg = 0
    /** Zemin açık renk mi (otomatik kalem/yazı rengi için) */
    val paper: Boolean get() = when (bg) { 1 -> false; 2, 3 -> true; else -> Look.light }
    val items = mutableListOf<BItem>()
    val strokes = mutableListOf<Stroke>()

    fun toJson(): JSONObject {
        val ia = JSONArray()
        items.forEach {
            ia.put(JSONObject().put("id", it.id).put("t", it.type).put("x", it.x.toDouble()).put("y", it.y.toDouble())
                .put("w", it.w.toDouble()).put("h", it.h.toDouble()).put("tx", it.text).put("c", it.color).put("f", it.file)
                .put("tc", it.tc).put("fs", it.fs))
        }
        val sa = JSONArray()
        strokes.forEach { s ->
            val p = JSONArray()
            s.pts.forEach { v -> p.put(Math.round(v * 10000.0) / 10000.0) }
            sa.put(JSONObject().put("c", s.color).put("w", s.width.toDouble()).put("a", s.alpha).put("p", p))
        }
        return JSONObject().put("id", id).put("n", name).put("i", ia).put("s", sa).put("bg", bg)
    }

    companion object {
        fun from(o: JSONObject): Board {
            val b = Board(o.getLong("id"), o.optString("n", "Pano"))
            b.bg = if (o.has("bg")) o.optInt("bg") else if (o.optBoolean("pp")) 2 else 0
            val ia = o.optJSONArray("i") ?: JSONArray()
            for (k in 0 until ia.length()) {
                val i = ia.getJSONObject(k)
                b.items += BItem(i.getLong("id"), i.getString("t"), i.getDouble("x").toFloat(), i.getDouble("y").toFloat(),
                    i.getDouble("w").toFloat(), i.getDouble("h").toFloat(), i.optString("tx"), i.optInt("c"), i.optString("f"),
                    i.optInt("tc"), i.optInt("fs", 1))
            }
            val sa = o.optJSONArray("s") ?: JSONArray()
            for (k in 0 until sa.length()) {
                val s = sa.getJSONObject(k)
                val p = s.getJSONArray("p")
                b.strokes += Stroke(s.getInt("c"), s.getDouble("w").toFloat(), s.optInt("a", 255),
                    FloatArray(p.length()) { p.getDouble(it).toFloat() })
            }
            return b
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
        Color.rgb(130, 90, 60), Color.rgb(140, 140, 140), Color.rgb(80, 200, 230))
    val PEN_NAMES = arrayOf("Zemine göre", "Kırmızı", "Mavi", "Yeşil", "Sarı", "Siyah", "Beyaz", "Turuncu", "Mor", "Pembe", "Kahve", "Gri", "Turkuaz")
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

    // ---------------------------------------------------------------- çizim

    fun penColor(i: Int, paper: Boolean = false): Int =
        if (i == 0) (if (paper) Color.rgb(20, 20, 20) else Color.WHITE) else PEN_COLORS[i.coerceIn(0, PEN_COLORS.size - 1)]

    fun bgColor(b: Board): Int = when (b.bg) { 1 -> Color.BLACK; 2 -> PAPER; 3 -> Color.rgb(245, 238, 220); else -> Look.card }
    fun dotColor(b: Board): Int = when (b.bg) { 1 -> Color.rgb(38, 38, 38); 2 -> Color.rgb(222, 222, 216); 3 -> Color.rgb(226, 216, 194); else -> Look.cardStroke }

    /** Panoyu verilen genişlikte çizer (düzenleyici ve önizleme ortak). */
    fun draw(ctx: Context, c: Canvas, b: Board, widthPx: Int, selected: BItem? = null) {
        val u = widthPx.toFloat()
        val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(26, 26, 26) }
        val d = ctx.resources.displayMetrics.density
        for (it in b.items) {
            val r = RectF(it.x * u, it.y * u, (it.x + it.w) * u, (it.y + it.h) * u)
            if (it.type == "img") {
                val bmp = bitmap(ctx, it.file, r.width().toInt())
                if (bmp != null) {
                    c.save()
                    val clip = Path().apply { addRoundRect(r, 10 * d, 10 * d, Path.Direction.CW) }
                    c.clipPath(clip)
                    c.drawBitmap(bmp, null, r, img)
                    c.restore()
                }
            } else {
                val clear = it.color == NOTE_CLEAR
                if (!clear) {
                    fill.color = NOTE_COLORS[it.color.coerceIn(0, NOTE_COLORS.size - 1)]
                    fill.setShadowLayer(4 * d, 0f, 1.5f * d, Color.argb(60, 0, 0, 0))
                    c.drawRoundRect(r, 8 * d, 8 * d, fill)
                    fill.clearShadowLayer()
                }
                tp.color = if (it.tc in 1 until TEXT_COLORS.size) TEXT_COLORS[it.tc]
                    else if (clear) (if (b.paper) Color.rgb(26, 26, 26) else Color.WHITE) else Color.rgb(26, 26, 26)
                tp.textSize = (0.045f * u).coerceIn(11 * d, 22 * d) * SIZE_F[it.fs.coerceIn(0, SIZE_F.size - 1)]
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
            if (it === selected) {
                val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = 2 * d; color = Look.accent
                }
                c.drawRoundRect(RectF(r.left - 3 * d, r.top - 3 * d, r.right + 3 * d, r.bottom + 3 * d), 10 * d, 10 * d, sel)
                sel.style = Paint.Style.FILL
                c.drawCircle(r.right, r.bottom, 7 * d, sel)
            }
        }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (s in b.strokes) drawStroke(c, s, u, sp, b.paper)
    }

    fun drawStroke(c: Canvas, s: Stroke, u: Float, sp: Paint, paper: Boolean = false) {
        if (s.pts.size < 2) return
        sp.color = penColor(s.color, paper)
        sp.alpha = s.alpha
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

    /** Kutunun içinde kalan çizgiler (noktalarının en az %60'ı içeride) */
    fun strokesIn(all: List<Stroke>, box: RectF): List<Stroke> = all.filter { s ->
        val n = s.pts.size / 2; if (n == 0) return@filter false
        var inside = 0; var i = 0
        while (i + 1 < s.pts.size) { if (box.contains(s.pts[i], s.pts[i + 1])) inside++; i += 2 }
        inside * 10 >= n * 6
    }

    class ImgResult(val file: String, val x: Float, val y: Float, val w: Float, val h: Float)

    /**
     * Çizgileri saydam zeminli bir PNG'ye çizer; pano üzerindeki yeri ve boyutu aynen korunur.
     * Böylece yazı yerinden oynamadan resme dönüşür, sonra resim gibi taşınıp büyütülür.
     */
    fun strokesToImage(ctx: Context, strokes: List<Stroke>, paper: Boolean): ImgResult? = runCatching {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (s in strokes) {
            val h = s.width / 2; var i = 0
            while (i + 1 < s.pts.size) {
                x0 = minOf(x0, s.pts[i] - h); x1 = maxOf(x1, s.pts[i] + h)
                y0 = minOf(y0, s.pts[i + 1] - h); y1 = maxOf(y1, s.pts[i + 1] + h); i += 2
            }
        }
        val pad = 0.01f
        x0 -= pad; y0 -= pad; x1 += pad; y1 += pad
        // birim başına piksel: büyütünce de net kalsın, ama dosya şişmesin
        val scale = minOf(2000f, 2400f / maxOf(x1 - x0, y1 - y0))
        val w = ((x1 - x0) * scale).toInt().coerceAtLeast(8); val h = ((y1 - y0) * scale).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(-x0 * scale, -y0 * scale)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        for (s in strokes) drawStroke(c, s, scale, p, paper)
        val name = "${Goals.newId()}.png"
        File(Pano.dir(ctx), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        ImgResult(name, x0, y0, x1 - x0, y1 - y0)
    }.getOrNull()

    /** Pano sayfası önizlemesi. */
    fun thumbnail(ctx: Context, b: Board, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bgColor(b))
        draw(ctx, c, b, w)
        return bmp
    }
}
