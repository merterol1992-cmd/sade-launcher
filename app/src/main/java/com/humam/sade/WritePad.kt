package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Yazma alanı: panodaki mavi kutunun büyüteci. Kutunun altındaki her şey (önceki yazılar,
 * notlar) alanda büyük görünür; oraya yazılan, panoda kutunun içine küçülerek yerleşir.
 * Kutu kendiliğinden kaymaz: ‹ › yarım kutu yana (yazının devamı alanda görünür kalsın), ˄ ˅ yarım kutu yukarı-aşağı, ↵ alt satırın başı.
 * Panoya dokunup sürüklemek kutuyu oraya taşır (örneğin bir kelimenin altına).
 */
@SuppressLint("ViewConstructor")
class WritePad(
    private val a: Activity,
    private val board: Board,
    private val canvas: BoardView,
    private val onClose: () -> Unit,
    private val onPalette: (View) -> Unit
) : LinearLayout(a) {

    companion object {
        /** Kutu yüksekliği (pano genişliğinin oranı): İnce = çok büyütür, Büyük = az büyütür */
        val LINE_H = floatArrayOf(0.045f, 0.065f, 0.095f)
        val SIZE_NAMES = arrayOf("İnce", "Orta", "Büyük")
        private const val MARGIN = 0.03f
    }

    private var size = Db.flagInt("padSize").let { if (it in 1..3) it - 1 else 1 }
    private val boxH get() = LINE_H[size]
    /** Kutunun sol üstü (birim) */
    private var bx = MARGIN
    private var by = 0.05f

    private val surface = Surface(a)
    private val sizeTv = MetinView(a)
    private val colorBtn = View(a)

    private fun dp(v: Int) = a.dp(v)

    /** Alan pikseli başına pano birimi */
    private fun k(): Float = boxH / surface.height.coerceAtLeast(1)
    private val boxW get() = surface.width.coerceAtLeast(1) * k()

    init {
        orientation = VERTICAL
        setBackgroundColor(Look.card)
        addView(Grip(a), LayoutParams(LayoutParams.MATCH_PARENT, dp(22)))
        val bar = LinearLayout(a).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), dp(8)) }
        fun pill() = GradientDrawable().apply { cornerRadius = dp(19).toFloat(); setColor(if (Look.light) 0x0F000000 else 0x1AFFFFFF) }
        fun btn(t: String, name: String, w: Int = 40, sz: Float = 19f, click: () -> Unit) = a.label(t, sz).apply {
            gravity = Gravity.CENTER; contentDescription = Dil.c(name); layoutParams = LayoutParams(dp(w), dp(38)); setOnClickListener { a.buzz(); click() }
        }
        // kutuyu gezdir: dört yön tek grupta
        bar.addView(LinearLayout(a).apply {
            orientation = HORIZONTAL; background = pill()
            addView(btn("‹", "Sola") { move(-boxW / 2, 0f) }); addView(btn("›", "Sağa") { move(boxW / 2, 0f) })
            addView(btn("˄", "Yukarı", sz = 17f) { move(0f, -boxH / 2) }); addView(btn("˅", "Aşağı", sz = 17f) { move(0f, boxH / 2) })
        })
        bar.addView(btn("↵", "Alt satır", 44) { newLine() }.apply { background = pill() }, LayoutParams(dp(44), dp(38)).apply { marginStart = dp(8) })
        bar.addView(View(a), LayoutParams(0, 1, 1f))
        colorBtn.contentDescription = Dil.t("Renk"); colorBtn.setOnClickListener { a.buzz(); onPalette(colorBtn) }
        bar.addView(colorBtn, LayoutParams(dp(28), dp(28)))
        sizeTv.apply {
            textSize = 14f; setTextColor(Look.fg); gravity = Gravity.CENTER; setPadding(dp(12), 0, dp(12), 0); background = pill(); contentDescription = Dil.t("Yazı boyu")
            setOnClickListener { a.buzz(); size = (size + 1) % 3; Db.setFlagInt("padSize", size + 1); sizeTv.text = SIZE_NAMES[size]; place() }
            text = SIZE_NAMES[size]
        }
        bar.addView(sizeTv, LayoutParams(LayoutParams.WRAP_CONTENT, dp(38)).apply { marginStart = dp(10) })
        bar.addView(btn("✕", "Kapat", 36, 17f) { close() }, LayoutParams(dp(36), dp(38)).apply { marginStart = dp(4) })
        addView(bar)
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, Db.flagInt("padH").takeIf { it in 100..600 }?.let { dp(it) } ?: dp(190)))
        addView(a.label("Mavi kutunun büyüteci · panoya dokun: kutu oraya gider", 11f, Look.dim).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(6))
        })
        refreshColors()
    }

    /** Kalemin o anki rengi; dokununca renk menüsü. Yalnızca bundan sonra yazılanın rengi. */
    fun refreshColors() {
        colorBtn.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Boards.penColor(canvas.penColor, board.paper)); setStroke(dp(2), Look.dim) }
        surface.invalidate()
    }

    fun open() {
        canvas.onPadPlace = { x, y -> bx = x - boxW / 2; by = y - boxH / 2; place() }
        canvas.onDrawn = { surface.invalidate() }
        // ilk konum: panodaki son yazının altı
        val bottom = board.items.filter { it.type != "img" }.maxOfOrNull { it.y + it.h } ?: 0f
        by = if (bottom > 0f) bottom + boxH * 0.3f else 0.05f
        bx = MARGIN
        post { place() }
    }

    fun close() {
        canvas.padBox = null; canvas.onPadPlace = null; canvas.onDrawn = null
        canvas.flushGroup(); canvas.invalidate()
        (parent as? android.view.ViewGroup)?.removeView(this)
        onClose()
    }

    private fun place() {
        bx = bx.coerceIn(0f, maxOf(0f, canvas.dims().first - boxW)); by = by.coerceAtLeast(0f)
        canvas.padBox = RectF(bx, by, bx + boxW, by + boxH)
        canvas.invalidate(); surface.invalidate()
    }

    private fun move(dx: Float, dy: Float) {
        canvas.flushGroup()
        bx += dx; by += dy; place()
    }

    private fun newLine() { canvas.flushGroup(); bx = MARGIN; by += boxH * 1.05f; place() }

    /** Alanda bitirilen çizgi: kutunun içine, panoya */
    private fun commit(p: FloatArray) {
        val s = k()
        val out = FloatArray(p.size) { i -> if (i % 2 == 0) bx + p[i] * s else by + p[i] * s }
        canvas.addStroke(Stroke(canvas.penColor, surface.penW * s, 255, out), true)
    }

    /** Yüksekliği tutamaçla değişen alan */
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
                    val max = ((parent?.parent as? View)?.height ?: a.window.decorView.height) * 0.6f
                    lp.height = (h0 - (e.rawY - y0)).toInt().coerceIn(dp(110), max.toInt().coerceAtLeast(dp(140)))
                    surface.layoutParams = lp
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    Db.setFlagInt("padH", (lp.height / resources.displayMetrics.density).toInt())
                    surface.post { place() }
                }
            }
            return true
        }
    }

    /** Büyüteç: kutunun altındaki pano büyük çizilir; üstüne yazılır */
    @SuppressLint("ClickableViewAccessibility")
    private inner class Surface(ctx: Context) : View(ctx) {
        private var cur: ArrayList<Float>? = null
        val penW get() = height * 0.035f
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f }

        override fun onDraw(c: Canvas) {
            c.drawColor(Boards.bgColor(board))
            guide.color = Look.cardStroke
            if (!Desen.cizilir(board)) c.drawLine(0f, height * 0.78f, width.toFloat(), height * 0.78f, guide)
            // pano, kutu bu alana denk gelecek şekilde: alan pikseli = birim / k
            val ppu = 1f / k()
            c.save()
            c.translate(-bx * ppu, -by * ppu)
            Desen.ciz(c, board, ppu, RectF(bx, by, bx + boxW, by + boxH), canvas.dims().first, by + boxH, 1.2f * resources.displayMetrics.density)
            Boards.draw(context, c, board, ppu.toInt().coerceAtLeast(1),
                vis = RectF(bx - 0.05f, by - 0.05f, bx + boxW + 0.05f, by + boxH + 0.05f), textU = canvas.width.toFloat())
            // silgi, şekil, seçim gibi araçların o anki izi
            canvas.drawLive(c, ppu, ppu / canvas.width.coerceAtLeast(1))
            c.restore()
            cur?.let { l ->
                if (l.size < 2) return@let
                ink.color = Boards.penColor(canvas.penColor, board.paper); ink.strokeWidth = penW
                if (l.size == 2) { c.drawPoint(l[0], l[1], ink); return@let }
                val pa = android.graphics.Path(); pa.moveTo(l[0], l[1]); var i = 2
                while (i + 1 < l.size) { pa.lineTo(l[i], l[i + 1]); i += 2 }
                c.drawPath(pa, ink)
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            parent?.requestDisallowInterceptTouchEvent(true)
            if (canvas.parmakYasak(e)) return true
            // kalem dışındaki araçlar (silgi, fosforlu, şekil, seç, kova, taşı) alanın içinde de çalışır
            if (canvas.mode != BoardView.PEN) {
                val u = canvas.width.toFloat()
                val m = android.graphics.Matrix().apply { setScale(k() * u, k() * u); postTranslate(bx * u, by * u) }
                canvas.padTouch(e, m, 1f / (k() * u))
                invalidate()
                return true
            }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { cur = arrayListOf(e.x, e.y); invalidate() }
                MotionEvent.ACTION_MOVE -> {
                    val l = cur ?: return true
                    for (h in 0 until e.historySize) { l += e.getHistoricalX(h); l += e.getHistoricalY(h) }
                    l += e.x; l += e.y; invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    val l = cur ?: return true; cur = null
                    commit(l.toFloatArray())
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> { cur = null; invalidate() }
            }
            return true
        }
    }
}
