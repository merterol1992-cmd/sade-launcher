package com.humam.sade

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Halka grafik: dilimler arasında küçük boşluk, ortada toplam. Dilim sayısı az tutulmalı (5-6). */
class DonutView(ctx: Context, private val parts: List<Pair<Long, Int>>, private val center: String, private val sub: String) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.fg; textAlign = Paint.Align.CENTER; textSize = 20f * ctx.resources.displayMetrics.scaledDensity; typeface = Look.thin }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.gray; textAlign = Paint.Align.CENTER; textSize = 11f * ctx.resources.displayMetrics.scaledDensity }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat(); val sw = s * 0.13f
        val r = RectF((width - s) / 2 + sw / 2, (height - s) / 2 + sw / 2, (width + s) / 2 - sw / 2, (height + s) / 2 - sw / 2)
        arc.strokeWidth = sw
        val sum = parts.sumOf { it.first }.toFloat()
        if (sum <= 0f) { arc.color = Look.cardStroke; c.drawArc(r, 0f, 360f, false, arc) }
        else {
            val gap = if (parts.count { it.first > 0 } > 1) 2.2f else 0f
            var a = -90f
            for ((v, col) in parts) {
                val sweep = v / sum * 360f
                if (sweep - gap > 0.4f) { arc.color = col; c.drawArc(r, a + gap / 2, sweep - gap, false, arc) }
                a += sweep
            }
        }
        val cy = height / 2f
        c.drawText(Dil.t(center), width / 2f, cy + big.textSize * 0.2f, big)
        if (sub.isNotEmpty()) c.drawText(Dil.t(sub), width / 2f, cy + big.textSize * 0.2f + small.textSize * 1.4f, small)
    }

    companion object {
        /** Tema renksizse de ayırt edilen sıra: ön plan renginin farklı yoğunlukları */
        fun shades(n: Int): List<Int> = List(n) { i -> Color.argb(255 - i * (170 / maxOf(1, n)), Color.red(Look.fg), Color.green(Look.fg), Color.blue(Look.fg)) }
        val PALETTE = intArrayOf(Color.rgb(232, 112, 132), Color.rgb(98, 150, 250), Color.rgb(240, 165, 80), Color.rgb(90, 190, 140), Color.rgb(160, 130, 236), Color.rgb(140, 140, 140))
    }
}

/** Gün çubukları: soldan sağa eskiden yeniye; seçili gün dolu, dokunulan gün seçilir */
class DaysView(ctx: Context, private val values: List<Long>, private val labels: List<String>, private val avg: Long, private val onPick: ((Int) -> Unit)?,
               /** Süre değil de sayı çiziliyorsa çubuğun üstündeki yazı */ private val yaz: ((Long) -> String)? = null) : View(ctx) {
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.gray }
    private val last = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (Look.colored) Look.accent else Look.fg }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.dim; strokeWidth = ctx.resources.displayMetrics.density; pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 6f), 0f) }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.gray; textAlign = Paint.Align.CENTER; textSize = 10.5f * ctx.resources.displayMetrics.scaledDensity }

    override fun onDraw(c: Canvas) {
        val n = values.size; if (n == 0) return
        val lh = txt.textSize + 6f; val t0 = txt.textSize + 6f; val h = height - lh - t0; val w = width / n.toFloat()
        val max = (values.maxOrNull() ?: 0L).coerceAtLeast(if (yaz != null) 1L else 60_000L).toFloat()
        val rr = minOf(w * 0.3f, 8f)
        for (i in 0 until n) {
            val v = values[i] / max; if (v <= 0f) continue
            val bh = (h * v).coerceAtLeast(3f)
            val pad = w * (if (n > 14) 0.12f else 0.22f)
            c.drawRoundRect(i * w + pad, t0 + h - bh, (i + 1) * w - pad, t0 + h, rr, rr, if (i == n - 1) last else bar)
            // az çubukta her birinin süresi üstünde; çok çubukta yalnız en uzunun
            if (n <= 8 || values[i] == values.max()) c.drawText(Dil.t(short(values[i])), (i * w + w / 2).coerceIn(txt.textSize * 1.4f, width - txt.textSize * 1.4f), t0 + h - bh - 4f, txt)
        }
        if (avg > 0) { val y = t0 + h - h * (avg / max); c.drawLine(0f, y, width.toFloat(), y, line) }
        val step = if (n > 14) n / 6 else 1
        for (i in 0 until n) if (i % step == 0 || i == n - 1) c.drawText(Dil.t(labels.getOrElse(i) { "" }), i * w + w / 2, height - 3f, txt)
    }

    private fun short(ms: Long): String { yaz?.let { return it(ms) }; val m = (ms / 60_000).toInt(); return if (m < 60) "$m dk" else "${m / 60}:${"%02d".format(m % 60)}" }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (onPick == null) return false
        if (e.actionMasked == MotionEvent.ACTION_UP) { performClick(); onPick.invoke((e.x / (width / values.size.toFloat())).toInt().coerceIn(0, values.size - 1)) }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
