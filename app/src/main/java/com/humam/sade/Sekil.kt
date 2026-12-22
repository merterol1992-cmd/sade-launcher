package com.humam.sade

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot

/** Panodaki çizgi ve şekillerin geometrisi: dokunma, çizgilerle çevrili alanı bulma, birlikte taşınacaklar. */
object Sekil {

    /** Noktanın çizgiye uzaklığı r'den az mı. Yalnız noktalara değil aradaki parçalara da bakar (düz çizgide yalnız iki uç nokta vardır). */
    fun near(s: Stroke, x: Float, y: Float, r: Float): Boolean {
        val p = s.pts; val lim = r + s.width / 2
        if (p.size < 2) return false
        if (p.size < 4) return hypot(p[0] - x, p[1] - y) < lim
        var i = 2
        while (i + 1 < p.size) { if (segDist(x, y, p[i - 2], p[i - 1], p[i], p[i + 1]) < lim) return true; i += 2 }
        return false
    }

    /**
     * Normal silgi: çizginin silgi dairesine giren kısmı kesilir, kalan parçalar ayrı çizgi olur.
     * Değmediyse null; tamamen silindiyse boş liste.
     */
    fun cut(s: Stroke, x: Float, y: Float, r: Float): List<Stroke>? {
        if (s.fill || s.pts.size < 2) return null
        val lim = r + s.width * 0.35f
        if (x < s.box.left - lim || x > s.box.right + lim || y < s.box.top - lim || y > s.box.bottom + lim) return null
        if (!near(s, x, y, r)) return null
        val p = s.pts
        // kesim yeri düzgün olsun: daireye yakın kısımlar sık noktalarla bölünür
        val step = (lim / 3f).coerceAtLeast(1e-4f)
        val d = ArrayList<Float>(p.size + 64)
        d += p[0]; d += p[1]
        var i = 2
        while (i + 1 < p.size) {
            val ax = p[i - 2]; val ay = p[i - 1]; val bx = p[i]; val by = p[i + 1]
            val n = if (segDist(x, y, ax, ay, bx, by) < lim * 2) ceil(hypot(bx - ax, by - ay) / step).toInt().coerceIn(1, 400) else 1
            for (k in 1..n) { d += ax + (bx - ax) * k / n; d += ay + (by - ay) * k / n }
            i += 2
        }
        val out = ArrayList<Stroke>(); var run = ArrayList<Float>(); var cutAny = false
        fun flush() { if (run.size >= 2) out += Stroke(s.color, s.width, s.alpha, run.toFloatArray()); run = ArrayList() }
        var j = 0
        while (j + 1 < d.size) {
            if (hypot(d[j] - x, d[j + 1] - y) < lim) { cutAny = true; flush() } else { run += d[j]; run += d[j + 1] }
            j += 2
        }
        flush()
        return if (cutAny) out else null
    }

    private fun segDist(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay; val l = dx * dx + dy * dy
        val t = if (l == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / l).coerceIn(0f, 1f)
        return hypot(ax + t * dx - x, ay + t * dy - y)
    }

    fun area(p: FloatArray): Float {
        var a = 0f; val n = p.size / 2; var j = n - 1
        for (i in 0 until n) { a += p[2 * j] * p[2 * i + 1] - p[2 * i] * p[2 * j + 1]; j = i }
        return abs(a) / 2
    }

    /** Uçları tam birleşmeyen çizgilerde kapatılacak boşluklar (pano genişliğinin oranı): önce en küçüğü denenir */
    private val GAPS = floatArrayOf(0f, 0.012f, 0.025f, 0.045f, 0.065f)

    /** Hesap resminin en çok piksel sayısı (büyük panolarda çözünürlük buna göre düşer) */
    private const val MAX_PX = 3_000_000

    /**
     * Dokunulan noktayı çevreleyen alanın sınırı: hangi çizgilerden oluştuğu fark etmez.
     * Çizgiler küçük bir resme çizilir, nokta çevresi suyla doldurur gibi doldurulur; su dışarı kaçarsa alan açıktır (null).
     */
    fun region(lines: List<Stroke>, x: Float, y: Float): FloatArray? = regionFull(lines, x, y)?.first

    /** Alan ve içindeki boşluklar (halkanın ortası, içteki şekiller): boşluklar boyanmaz */
    fun regionFull(lines: List<Stroke>, x: Float, y: Float): Pair<FloatArray, List<FloatArray>>? {
        val l = lines.filter { !it.fill && it.pts.size >= 4 }
        if (l.isEmpty()) return null
        // pencere: noktayı çevreleyebilecek bütün çizgiler. Eskiden noktanın ±1.3 pano genişliğiyle sınırlıydı;
        // bundan büyük bir alan pencereye sığmayınca "açık" sanılıyordu.
        val all = Ink.bbox(l)
        if (!all.contains(x, y)) return null
        val win = RectF(all.left - 0.03f, all.top - 0.03f, all.right + 0.03f, all.bottom + 0.03f)
        // çözünürlük: küçük çizimde ince ızgara, büyükte piksel sınırına göre
        val big = maxOf(win.width(), win.height())
        val res = minOf(if (big < 0.5f) 1400f else 900f, Math.sqrt(MAX_PX / (win.width() * win.height()).toDouble()).toFloat()).coerceAtLeast(120f)
        val w = ceil(win.width() * res).toInt().coerceAtLeast(3); val h = ceil(win.height() * res).toInt().coerceAtLeast(3)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        fun walls(extra: Float): BooleanArray {
            bmp.eraseColor(0)
            val c = Canvas(bmp); c.translate(-win.left * res, -win.top * res)
            for (s in l) if (RectF.intersects(s.box, win)) Boards.drawStroke(c, Stroke(1, maxOf(s.width, 2.6f / res) + extra, 255, s.pts), res, paint)
            val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h)
            return BooleanArray(w * h) { px[it] != 0 }
        }
        try {
            val real = walls(0f)
            for (g in GAPS) {
                val wall = if (g == 0f) real else walls(g)
                val start = free(wall, w, h, ((x - win.left) * res).toInt(), ((y - win.top) * res).toInt(), ceil((0.012f + g) * res).toInt()) ?: continue
                val m = flood(wall, w, h, start) ?: continue
                // boşluk kapatmak için kalınlaştırılan pay geri alınır; kenar, çizginin altına bir piksel girer
                grow(m, w, h, ceil(g * res * 0.75f).toInt(), real)
                grow(m, w, h, 2, null)
                val p = trace(m, w, h) ?: continue
                fun toBoard(q: FloatArray, ox: Int = 0, oy: Int = 0) = FloatArray(q.size) { if (it % 2 == 0) win.left + (q[it] + ox) / res else win.top + (q[it] + oy) / res }
                val holes = runCatching { holes(m, w, h, (0.015f * res).toInt().coerceAtLeast(3)) }.getOrDefault(emptyList()).map { (q, ox, oy) -> toBoard(q, ox, oy) }
                return toBoard(p) to holes
            }
        } finally { bmp.recycle() }
        return null
    }

    /**
     * Boyanan alanın içinde kalan boşluklar: dışarıyla bağlantısı olmayan boyanmamış bölgeler.
     * Çok küçükler (harf, nokta) atlanır; en büyük 20 tanesi. Dönen: (sınır, x kayması, y kayması).
     */
    private fun holes(m: BooleanArray, w: Int, h: Int, minSide: Int): List<Triple<FloatArray, Int, Int>> {
        val out = BooleanArray(w * h); val q = IntArray(w * h); var a = 0; var b = 0
        fun seed(i: Int) { if (!m[i] && !out[i]) { out[i] = true; q[b++] = i } }
        for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
        for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
        while (a < b) { val i = q[a++]; val x = i % w
            if (x > 0) seed(i - 1); if (x < w - 1) seed(i + 1); if (i >= w) seed(i - w); if (i < (h - 1) * w) seed(i + w) }
        val seen = BooleanArray(w * h); val res = ArrayList<Triple<IntArray, Int, IntArray>>()
        for (s in 0 until w * h) {
            if (m[s] || out[s] || seen[s]) continue
            a = 0; b = 0; q[b++] = s; seen[s] = true
            var x0 = w; var y0 = h; var x1 = 0; var y1 = 0
            while (a < b) { val i = q[a++]; val x = i % w; val y = i / w
                x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
                for (n in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, i - w, i + w))
                    if (n in 0 until w * h && !m[n] && !out[n] && !seen[n]) { seen[n] = true; q[b++] = n } }
            if (x1 - x0 + 1 < minSide || y1 - y0 + 1 < minSide) continue
            res += Triple(q.copyOf(b), b, intArrayOf(x0, y0, x1, y1))
        }
        return res.sortedByDescending { it.second }.take(20).mapNotNull { (idx, _, bb) ->
            val bw = bb[2] - bb[0] + 1; val bh = bb[3] - bb[1] + 1
            val sm = BooleanArray(bw * bh); for (i in idx) sm[(i / w - bb[1]) * bw + (i % w - bb[0])] = true
            trace(sm, bw, bh)?.let { Triple(it, bb[0], bb[1]) }
        }
    }

    /** Tam çizginin üstüne dokunulduysa yakındaki ilk boş piksel */
    private fun free(wall: BooleanArray, w: Int, h: Int, x: Int, y: Int, max: Int): Int? {
        for (r in 0..max) for (dy in -r..r) for (dx in -r..r) {
            if (maxOf(abs(dx), abs(dy)) != r) continue
            val xx = x + dx; val yy = y + dy
            if (xx in 0 until w && yy in 0 until h && !wall[yy * w + xx]) return yy * w + xx
        }
        return null
    }

    private fun flood(wall: BooleanArray, w: Int, h: Int, start: Int): BooleanArray? {
        val m = BooleanArray(w * h); val q = IntArray(w * h); var a = 0; var b = 0
        q[b++] = start; m[start] = true
        while (a < b) {
            val i = q[a++]; val x = i % w; val y = i / w
            if (x == 0 || y == 0 || x == w - 1 || y == h - 1) return null       // dışarı çıktı: kapalı değil
            for (n in intArrayOf(i - 1, i + 1, i - w, i + w)) if (!m[n] && !wall[n]) { m[n] = true; q[b++] = n }
        }
        return if (b < 12) null else m
    }

    private fun grow(m: BooleanArray, w: Int, h: Int, steps: Int, wall: BooleanArray?) {
        var edge = IntArray(m.size); var n = 0
        for (i in m.indices) if (m[i]) edge[n++] = i
        repeat(steps) {
            val next = IntArray(m.size.coerceAtMost(n * 4 + 4)); var k = 0
            for (e in 0 until n) { val i = edge[e]; val x = i % w; val y = i / w
                if (x > 0 && !m[i - 1] && wall?.get(i - 1) != true) { m[i - 1] = true; next[k++] = i - 1 }
                if (x < w - 1 && !m[i + 1] && wall?.get(i + 1) != true) { m[i + 1] = true; next[k++] = i + 1 }
                if (y > 0 && !m[i - w] && wall?.get(i - w) != true) { m[i - w] = true; next[k++] = i - w }
                if (y < h - 1 && !m[i + w] && wall?.get(i + w) != true) { m[i + w] = true; next[k++] = i + w } }
            edge = next; n = k
        }
    }

    /** Dolu alanın dış sınırı (piksel köşelerinden, alan sağda kalacak şekilde), sadeleştirilmiş */
    private fun trace(m: BooleanArray, w: Int, h: Int): FloatArray? {
        val s = m.indexOfFirst { it }; if (s < 0) return null
        fun on(x: Int, y: Int) = x in 0 until w && y in 0 until h && m[y * w + x]
        val sx = s % w; val sy = s / w
        val dx = intArrayOf(1, 0, -1, 0); val dy = intArrayOf(0, 1, 0, -1)
        var x = sx; var y = sy; var d = 0
        val out = ArrayList<Float>(); out += x.toFloat(); out += y.toFloat()
        var guard = 0
        do {
            x += dx[d]; y += dy[d]
            val right = when (d) { 0 -> on(x, y); 1 -> on(x - 1, y); 2 -> on(x - 1, y - 1); else -> on(x, y - 1) }
            val left = when (d) { 0 -> on(x, y - 1); 1 -> on(x, y); 2 -> on(x - 1, y); else -> on(x - 1, y - 1) }
            val nd = if (!right) (d + 1) % 4 else if (left) (d + 3) % 4 else d
            if (nd != d) { out += x.toFloat(); out += y.toFloat() }
            d = nd
        } while (!(x == sx && y == sy) && guard++ < w * h * 4)
        return simplify(out.toFloatArray(), 1.1f).takeIf { it.size >= 6 }
    }

    /** Douglas-Peucker: basamaklı piksel kenarı düz çizgilere iner */
    private fun simplify(p: FloatArray, eps: Float): FloatArray {
        val n = p.size / 2; if (n < 4) return p
        val keep = BooleanArray(n); keep[0] = true; keep[n - 1] = true
        // kapalı çokgen: başlangıca en uzak nokta da sabit kalır
        var far = 0; var fd = -1f
        for (i in 1 until n) { val q = hypot(p[2 * i] - p[0], p[2 * i + 1] - p[1]); if (q > fd) { fd = q; far = i } }
        keep[far] = true
        val st = ArrayDeque<Pair<Int, Int>>(); st += 0 to far; st += far to n - 1
        while (st.isNotEmpty()) {
            val (a, b) = st.removeLast(); var k = -1; var best = eps
            for (i in a + 1 until b) { val q = segDist(p[2 * i], p[2 * i + 1], p[2 * a], p[2 * a + 1], p[2 * b], p[2 * b + 1]); if (q > best) { best = q; k = i } }
            if (k > 0) { keep[k] = true; st += a to k; st += k to b }
        }
        val out = ArrayList<Float>(); for (i in 0 until n) if (keep[i]) { out += p[2 * i]; out += p[2 * i + 1] }
        return out.toFloatArray()
    }

    /** Çizgi, boyalı alanın kenarı mı: boyanın sınırı boyunca gidiyor (ucu değip geçen çizgi sayılmaz) */
    fun borders(s: Stroke, f: Stroke): Boolean {
        if (s.fill || !f.fill) return false
        if (s.pts.contentEquals(f.pts)) return true
        val m = s.width / 2 + 0.012f
        val grown = RectF(f.box).apply { inset(-m, -m) }
        if (!RectF.intersects(grown, s.box)) return false
        val edge = Stroke(0, 0f, 255, if (f.pts.size >= 2) f.pts + floatArrayOf(f.pts[0], f.pts[1]) else f.pts)
        var run = 0f; var total = 0f; val p = s.pts; var i = 2
        while (i + 1 < p.size) {
            val len = hypot(p[i] - p[i - 2], p[i + 1] - p[i - 1]); val n = ceil(len / 0.01f).toInt().coerceAtLeast(1)
            for (k in 0 until n) { val t = (k + 0.5f) / n
                if (near(edge, p[i - 2] + (p[i] - p[i - 2]) * t, p[i - 1] + (p[i + 1] - p[i - 1]) * t, m)) run += len / n }
            total += len; i += 2
        }
        return run > minOf(0.06f, total * 0.4f)
    }

    /** Şekil taşınırken onunla gidecekler: boyası ve o boyanın kenarını oluşturan diğer çizgiler (el yazısı blokları dahil) */
    fun linked(b: Board, seed: Stroke): Pair<List<Stroke>, List<BItem>> {
        val ss = arrayListOf(seed); val its = ArrayList<BItem>()
        val fills = b.strokes.filter { it.fill }
        if (fills.isNotEmpty()) {
            val ink = b.items.filter { it.type == "ink" }.map { it to Ink.toBoard(it) }
            var more = true
            while (more) {
                more = false
                for (f in fills) {
                    val inSet = ss.any { it === f }
                    if (!inSet && (ss.any { borders(it, f) } || ink.any { (i, l) -> i in its && l.any { borders(it, f) } })) { ss += f; more = true }
                    else if (!inSet) continue
                    for (s in b.strokes) if (!s.fill && ss.none { it === s } && borders(s, f)) { ss += s; more = true }
                    for ((i, l) in ink) if (i !in its && l.any { borders(it, f) }) { its += i; more = true }
                }
            }
        }
        return ss to its
    }

    fun moved(s: Stroke, dx: Float, dy: Float) = s.mapPts { k, v -> v + if (k % 2 == 0) dx else dy }
}
