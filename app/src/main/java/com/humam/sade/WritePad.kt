package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Yazma alanı (Samsung Notes'taki gibi): altta geniş bir şeride parmakla büyük yazılır,
 * yazı panodaki mavi kutuya küçülerek yerleşir. Şeridin sonuna gelince kutu kendiliğinden ilerler,
 * satır bitince alt satıra iner. Panoya dokunmak kutuyu oraya taşır.
 * Yazılanlar normal kalem çizgisidir: el yazısı bloğu olur, Lens'e gider, silinir, rengi değişir.
 */
@SuppressLint("ViewConstructor")
class WritePad(
    private val a: Activity,
    private val board: Board,
    private val canvas: BoardView,
    private val onClose: () -> Unit,
    private val onColor: (Int) -> Unit
) : LinearLayout(a) {

    companion object {
        /** Satır yüksekliği (pano genişliğinin oranı): İnce, Orta, Büyük */
        val LINE_H = floatArrayOf(0.045f, 0.065f, 0.095f)
        val SIZE_NAMES = arrayOf("İnce", "Orta", "Büyük")
        /** Pano kenar boşluğu */
        private const val MARGIN = 0.03f
    }

    private var size = Db.flagInt("padSize").let { if (it in 1..3) it - 1 else 1 }
    private val lineH get() = LINE_H[size]
    /** Satırın panodaki başlangıcı (birim) */
    private var cx = MARGIN
    private var cy = 0.05f
    /** Şeridin satır içinde ne kadar ilerlediği (şerit pikseli) */
    private var off = 0f

    private val surface = Surface(a)
    private val sizeTv = TextView(a)
    private val colorRow = LinearLayout(a)

    private fun dp(v: Int) = a.dp(v)

    init {
        orientation = VERTICAL
        setBackgroundColor(Look.card)
        // tutamaç: yukarı-aşağı sürükleyince yazma alanı büyür/küçülür
        addView(Grip(a), LayoutParams(LayoutParams.MATCH_PARENT, dp(22)))
        // üst sıra: ‹ › ↵ · boyut · renkler · kapat
        val bar = LinearLayout(a).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(2)) }
        fun btn(t: String, sz: Float = 20f, click: () -> Unit) = a.label(t, sz).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6)); setOnClickListener { a.buzz(); click() }
        }
        bar.addView(btn("‹") { step(-1) })
        bar.addView(btn("›") { step(1) })
        bar.addView(btn("↵") { newLine() })
        sizeTv.apply {
            textSize = 14f; setTextColor(Look.fg); setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setStroke(dp(1), Look.cardStroke) }
            setOnClickListener { a.buzz(); size = (size + 1) % 3; Db.setFlagInt("padSize", size + 1); off = 0f; surface.clear(); place(); sizeTv.text = SIZE_NAMES[size] }
            text = SIZE_NAMES[size]
        }
        bar.addView(sizeTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4); marginEnd = dp(8) })
        colorRow.orientation = HORIZONTAL; colorRow.gravity = Gravity.CENTER_VERTICAL
        bar.addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(colorRow) }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(btn("✕", 18f) { close() })
        addView(bar)
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, Db.flagInt("padH").takeIf { it in 100..600 }?.let { dp(it) } ?: dp(190)))
        addView(a.label("Büyük yaz · panoya dokun: kutu oraya gider · ↵ alt satır", 11f, Look.dim).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(6))
        })
        // sık kullanılan renkler: zemine göre, siyah, mavi, kırmızı, yeşil, mor
        refreshColors()
    }

    fun refreshColors() {
        colorRow.removeAllViews()
        for (i in intArrayOf(0, 5, 2, 1, 3, 8)) {
            colorRow.addView(View(a).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(Boards.penColor(i, board.paper))
                    if (i == canvas.penColor) setStroke(dp(3), Look.accent) else setStroke(dp(1), Look.cardStroke)
                }
                setOnClickListener { onColor(i) }
            }, LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(8) })
        }
    }

    fun open() {
        canvas.onPadPlace = { x, y -> cx = x.coerceIn(0f, 0.9f); cy = (y - lineH / 2).coerceAtLeast(0f); off = 0f; surface.clear(); place() }
        // ilk konum: panodaki son yazının altı, yoksa üst
        val bottom = (board.items.filter { it.type != "img" }.maxOfOrNull { it.y + it.h } ?: 0f)
        cy = if (bottom > 0f) bottom + lineH * 0.4f else 0.05f
        cx = MARGIN
        if (canvas.height > 0 && (cy + lineH) * canvas.width > canvas.height * 0.95f) cy = 0.05f
        post { place() }
    }

    fun close() {
        canvas.padBox = null; canvas.onPadPlace = null
        canvas.flushGroup(); canvas.invalidate()
        (parent as? android.view.ViewGroup)?.removeView(this)
        onClose()
    }

    /** Şerit pikselinden panoya ölçek */
    private fun k(): Float = lineH / surface.height.coerceAtLeast(1)

    private fun place() {
        val w = surface.width.coerceAtLeast(1) * k()
        val x0 = cx + off * k()
        canvas.padBox = RectF(x0, cy, x0 + w, cy + lineH)
        canvas.invalidate(); surface.invalidate()
    }

    private fun step(dir: Int) {
        off = (off + dir * surface.width * 0.45f).coerceAtLeast(0f)
        surface.shiftTo(off); place()
    }

    private fun newLine() {
        canvas.flushGroup()
        cy += lineH * 1.3f; cx = MARGIN; off = 0f
        surface.clear(); place()
        if ((cy + lineH) * canvas.width > canvas.height) a.toast("Pano alanının sonuna geldin; panoya dokunup kutuyu yukarı taşıyabilirsin")
    }

    /** Şeritte bitirilen çizgi: panoya küçültülüp eklenir */
    private fun commit(pts: FloatArray, maxX: Float) {
        val s = k()
        val out = FloatArray(pts.size) { i -> if (i % 2 == 0) cx + (pts[i] + off) * s else cy + pts[i] * s }
        canvas.addStroke(Stroke(canvas.penColor, surface.penW * s, 255, out), true)
        // şeridin sonuna yaklaşıldıysa ilerle; satır panonun sonuna geldiyse alt satır
        if (maxX > surface.width * 0.72f) {
            off += surface.width * 0.45f
            if (cx + (off + surface.width * 0.55f) * s > 1f - MARGIN) { surface.postDelayed({ newLine() }, 350); return }
            surface.shiftTo(off)
        }
        place()
    }

    /** Yazma alanının yüksekliği değişince: kutu yerinde kalır, şerit baştan */
    private fun resized() {
        cx += off * (lineH / surface.height.coerceAtLeast(1)); off = 0f
        if (cx > 0.9f) { cx = MARGIN; cy += lineH * 1.3f }
        surface.clear(); place()
    }

    @SuppressLint("ClickableViewAccessibility")
    private inner class Grip(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var y0 = 0f; private var h0 = 0
        override fun onDraw(c: Canvas) {
            p.color = Look.gray; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = dp(4).toFloat()
            c.drawLine(width / 2f - dp(22), height / 2f, width / 2f + dp(22), height / 2f, p)
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            parent?.requestDisallowInterceptTouchEvent(true)
            val lp = surface.layoutParams
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { y0 = e.rawY; h0 = surface.height }
                MotionEvent.ACTION_MOVE -> {
                    val max = ((parent as? View)?.height ?: a.window.decorView.height) * 0.6f
                    lp.height = (h0 - (e.rawY - y0)).toInt().coerceIn(dp(110), max.toInt().coerceAtLeast(dp(140)))
                    surface.layoutParams = lp
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    Db.setFlagInt("padH", (lp.height / resources.displayMetrics.density).toInt())
                    surface.post { resized() }
                }
            }
            return true
        }
    }

    /** Yazılan şerit: kılavuz çizgiler, bu satırdaki yazılar (kaydıkça sola kayar) */
    @SuppressLint("ClickableViewAccessibility")
    private inner class Surface(ctx: Context) : View(ctx) {
        /** Satır içi mutlak koordinatlarda (şerit pikseli + off) */
        private val strokes = ArrayList<FloatArray>()
        private var cur: ArrayList<Float>? = null
        private var shown = 0f
        val penW get() = height * 0.035f
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f }

        fun clear() { strokes.clear(); shown = 0f; invalidate() }
        fun shiftTo(o: Float) { shown = o; invalidate() }

        override fun onDraw(c: Canvas) {
            c.drawColor(Boards.bgColor(board))
            guide.color = Look.cardStroke
            c.drawLine(0f, height * 0.78f, width.toFloat(), height * 0.78f, guide)
            // ilerleme sınırı: buradan sonrası yazılınca kutu ilerler
            guide.color = Look.accent; guide.alpha = 60
            c.drawLine(width * 0.72f, height * 0.1f, width * 0.72f, height * 0.9f, guide)
            guide.alpha = 255
            ink.color = Boards.penColor(canvas.penColor, board.paper); ink.strokeWidth = penW
            for (p in strokes) path(c, p, -shown)
            cur?.let { path(c, it.toFloatArray(), 0f) }
        }

        private fun path(c: Canvas, p: FloatArray, dx: Float) {
            if (p.size < 2) return
            if (p.size == 2) { c.drawPoint(p[0] + dx, p[1], ink); return }
            val pa = Path(); pa.moveTo(p[0] + dx, p[1]); var i = 2
            while (i + 1 < p.size) { pa.lineTo(p[i] + dx, p[i + 1]); i += 2 }
            c.drawPath(pa, ink)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            parent?.requestDisallowInterceptTouchEvent(true)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { cur = arrayListOf(e.x, e.y); invalidate() }
                MotionEvent.ACTION_MOVE -> {
                    val l = cur ?: return true
                    for (h in 0 until e.historySize) { l += e.getHistoricalX(h); l += e.getHistoricalY(h) }
                    l += e.x; l += e.y; invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    val l = cur ?: return true; cur = null
                    val p = l.toFloatArray()
                    var maxX = 0f; var i = 0; while (i < p.size) { maxX = maxOf(maxX, p[i]); i += 2 }
                    strokes += FloatArray(p.size) { j -> if (j % 2 == 0) p[j] + shown else p[j] }
                    commit(p, maxX)
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> { cur = null; invalidate() }
            }
            return true
        }
    }
}
