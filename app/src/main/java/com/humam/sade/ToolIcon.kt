package com.humam.sade

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** Pano araçlarının çizgi simgeleri (24 birimlik ızgarada, tek kalınlık). pen: kalem ve fosforluda seçili rengi gösteren alt çizgi. */
class ToolIcon(ctx: Context, kind: String) : Drawable() {
    var kind = kind; set(v) { field = v; invalidateSelf() }
    private val px = ctx.dp(24)
    var color = Look.fg; set(v) { field = v; invalidateSelf() }
    var pen = 0; set(v) { field = v; invalidateSelf() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.7f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fp = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun getIntrinsicWidth() = px
    override fun getIntrinsicHeight() = px
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    private fun path(vararg pts: Float, close: Boolean = false) = Path().apply {
        moveTo(pts[0], pts[1]); var i = 2; while (i + 1 < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }; if (close) close()
    }

    override fun draw(c: Canvas) {
        p.color = color; fp.color = color; p.pathEffect = null
        c.save(); c.translate(bounds.left.toFloat(), bounds.top.toFloat()); c.scale(bounds.width() / 24f, bounds.height() / 24f)
        when (kind) {
            "pen" -> { c.drawPath(path(4.5f, 16.5f, 5.6f, 12.4f, 15.4f, 2.6f, 18.9f, 6.1f, 9.1f, 15.9f, close = true), p); c.drawLine(12.9f, 5.1f, 16.4f, 8.6f, p); bar(c, 4f) }
            "marker" -> { c.drawPath(path(7f, 11f, 14f, 3f, 19f, 7.4f, 12f, 15.4f, close = true), p); c.drawPath(path(7f, 11f, 5.6f, 16.4f, 8.6f, 17f, 12f, 15.4f), p); bar(c, 4f) }
            "eraseCut" -> { c.drawPath(path(3.5f, 14f, 12.5f, 5f, 19.5f, 12f, 12.5f, 19f, 8.5f, 19f, close = true), p); c.drawLine(8f, 9.5f, 15f, 16.5f, p); p.pathEffect = DashPathEffect(floatArrayOf(1.6f, 2.2f), 0f); c.drawLine(12.5f, 21f, 21.5f, 21f, p); p.pathEffect = null }
            "erase" -> { c.drawPath(path(3.5f, 14f, 12.5f, 5f, 19.5f, 12f, 12.5f, 19f, 8.5f, 19f, close = true), p); c.drawLine(8f, 9.5f, 15f, 16.5f, p); c.drawLine(12.5f, 19f, 20.5f, 19f, p) }
            "shape" -> { c.drawRoundRect(3.5f, 3.5f, 14f, 14f, 1.5f, 1.5f, p); c.drawCircle(15.3f, 15.3f, 5.2f, p) }
            "select" -> { p.pathEffect = DashPathEffect(floatArrayOf(3.1f, 3f), 0f); c.drawRoundRect(3.5f, 3.5f, 20.5f, 20.5f, 2f, 2f, p) }
            "move" -> {
                c.drawLine(12f, 3f, 12f, 21f, p); c.drawLine(3f, 12f, 21f, 12f, p)
                c.drawPath(path(9.5f, 5.5f, 12f, 3f, 14.5f, 5.5f), p); c.drawPath(path(9.5f, 18.5f, 12f, 21f, 14.5f, 18.5f), p)
                c.drawPath(path(5.5f, 9.5f, 3f, 12f, 5.5f, 14.5f), p); c.drawPath(path(18.5f, 9.5f, 21f, 12f, 18.5f, 14.5f), p)
            }
            "fill" -> { c.drawPath(path(4f, 12.5f, 11.5f, 5f, 18f, 11.5f, 10.5f, 19f, close = true), p); c.drawLine(9f, 2.5f, 11.5f, 5f, p); c.drawLine(4.8f, 12f, 17.4f, 12f, p)
                c.drawPath(Path().apply { moveTo(20.3f, 14.5f); quadTo(23f, 18.6f, 20.3f, 19.4f); quadTo(17.6f, 18.6f, 20.3f, 14.5f) }, fp) }
            "undo", "redo" -> {
                if (kind == "redo") c.scale(-1f, 1f, 12f, 12f)
                c.drawPath(path(8f, 4.5f, 4f, 8.5f, 8f, 12.5f), p)
                c.drawPath(Path().apply { moveTo(4f, 8.5f); lineTo(14.5f, 8.5f); arcTo(RectF(9.5f, 8.5f, 19.5f, 18.5f), -90f, 180f); lineTo(9f, 18.5f) }, p)
            }
            "note" -> { c.drawPath(path(4f, 4f, 20f, 4f, 20f, 14.5f, 14.5f, 20f, 4f, 20f, close = true), p); c.drawPath(path(20f, 14.5f, 14.5f, 14.5f, 14.5f, 20f), p); c.drawLine(8f, 9f, 16f, 9f, p); c.drawLine(8f, 13f, 11.5f, 13f, p) }
            "image" -> { c.drawRoundRect(3.5f, 4.5f, 20.5f, 19.5f, 2f, 2f, p); c.drawCircle(8.6f, 9.4f, 1.6f, p); c.drawPath(path(4f, 17.5f, 9.5f, 13f, 12.5f, 15.5f, 16f, 11.5f, 20f, 15.5f), p) }
            "pad" -> { c.drawRoundRect(3f, 10f, 21f, 20.5f, 2f, 2f, p)
                c.drawPath(Path().apply { moveTo(6.5f, 16.5f); cubicTo(8f, 12f, 9.5f, 12.5f, 9.3f, 15.5f); cubicTo(9.2f, 18f, 12f, 16.5f, 12.8f, 14.5f); cubicTo(13.5f, 17f, 15f, 17f, 17.5f, 15.2f) }, p)
                c.drawPath(path(9f, 6.5f, 12f, 3.5f, 15f, 6.5f), p) }
            "bant" -> { c.drawLine(4f, 4.5f, 20f, 4.5f, p); c.drawLine(4f, 19.5f, 14f, 19.5f, p); c.drawRoundRect(3f, 8.5f, 21f, 15.5f, 1.8f, 1.8f, p); c.drawRoundRect(3f, 8.5f, 14f, 15.5f, 1.8f, 1.8f, fp) }
            "yazdir" -> { c.drawPath(path(7f, 8.5f, 7f, 3.5f, 17f, 3.5f, 17f, 8.5f), p); c.drawPath(path(7f, 17f, 3.5f, 17f, 3.5f, 8.5f, 20.5f, 8.5f, 20.5f, 17f, 17f, 17f), p); c.drawRect(7f, 13.5f, 17f, 20.5f, p) }
            "tamekran" -> for (q in 0..3) { c.save(); c.rotate(90f * q, 12f, 12f); c.drawPath(path(4f, 9f, 4f, 4f, 9f, 4f), p); c.restore() }
            "kagit" -> { c.drawRoundRect(4.5f, 3.5f, 19.5f, 20.5f, 1.8f, 1.8f, p); for (y in listOf(8.5f, 12.5f, 16.5f)) c.drawLine(8f, y, 16f, y, p) }
            "boyut" -> { c.drawRoundRect(3.5f, 3.5f, 20.5f, 20.5f, 1.8f, 1.8f, p); c.drawPath(path(12.5f, 7f, 17f, 7f, 17f, 11.5f), p); c.drawPath(path(7f, 12.5f, 7f, 17f, 11.5f, 17f), p); c.drawLine(7.4f, 16.6f, 16.6f, 7.4f, p) }
            "sirala" -> { c.drawPath(path(5f, 7.5f, 8f, 4.5f, 11f, 7.5f), p); c.drawLine(8f, 4.5f, 8f, 19f, p); c.drawPath(path(13f, 16.5f, 16f, 19.5f, 19f, 16.5f), p); c.drawLine(16f, 5f, 16f, 19.5f, p) }
            "sil" -> { c.drawLine(4.5f, 6.5f, 19.5f, 6.5f, p); c.drawPath(path(9f, 6.5f, 9f, 3.8f, 15f, 3.8f, 15f, 6.5f), p); c.drawPath(path(6.3f, 6.5f, 7.2f, 20.2f, 16.8f, 20.2f, 17.7f, 6.5f), p); c.drawLine(10.3f, 10.5f, 10.3f, 16.5f, p); c.drawLine(13.7f, 10.5f, 13.7f, 16.5f, p) }
            "ara" -> { c.drawCircle(10.5f, 10.5f, 6f, p); c.drawLine(15f, 15f, 20f, 20f, p) }
            "lens" -> { for (q in 0..3) { c.save(); c.rotate(90f * q, 12f, 12f); c.drawPath(path(3.5f, 8f, 3.5f, 3.5f, 8f, 3.5f), p); c.restore() }
                c.drawLine(8f, 8.5f, 16f, 8.5f, p); c.drawLine(12f, 8.5f, 12f, 16.5f, p) }
            "text" -> { c.drawPath(path(5f, 7.5f, 5f, 4.5f, 19f, 4.5f, 19f, 7.5f), p); c.drawLine(12f, 4.5f, 12f, 19.5f, p); c.drawLine(9f, 19.5f, 15f, 19.5f, p) }
            "plus" -> { c.drawCircle(12f, 12f, 8.5f, p); c.drawLine(12f, 8f, 12f, 16f, p); c.drawLine(8f, 12f, 16f, 12f, p) }
            "otur" -> { for (i in 0 until 11) { val a = Math.PI * 2 * i / 11 + Math.PI / 2; if (i > 0) c.drawCircle(12f + (7.2f * Math.cos(a)).toFloat(), 10f + (7.2f * Math.sin(a)).toFloat(), 1.25f, fp) }; c.drawCircle(12f, 17.4f, 1.7f, p); c.drawLine(12f, 19.2f, 12f, 22.2f, p) }
            "dua" -> for (s in intArrayOf(-1, 1)) c.drawPath(Path().apply { moveTo(12f + s * .9f, 20f); cubicTo(12f + s * 5f, 19.4f, 12f + s * 8.4f, 15.5f, 12f + s * 8.8f, 6.6f); cubicTo(12f + s * 8.4f, 4.4f, 12f + s * 6f, 4.4f, 12f + s * 5.6f, 6.6f); lineTo(12f + s * 5.2f, 10.4f); cubicTo(12f + s * 3.8f, 10.2f, 12f + s * 1.4f, 11f, 12f + s * .9f, 13f); close() }, p)
            "dinle" -> { c.drawPath(Path().apply { arcTo(RectF(4f, 4f, 20f, 20f), 180f, 180f) }, p); c.drawRoundRect(3.2f, 12.5f, 7.2f, 19.5f, 1.8f, 1.8f, p); c.drawRoundRect(16.8f, 12.5f, 20.8f, 19.5f, 1.8f, 1.8f, p) }
            "gece" -> c.drawPath(Path().apply { moveTo(19.5f, 14.4f); cubicTo(12.5f, 16.6f, 7.4f, 11.2f, 9.8f, 4.4f); cubicTo(1.8f, 7f, 2.2f, 19.4f, 11.6f, 20.2f); cubicTo(15.4f, 20.4f, 18.4f, 18f, 19.5f, 14.4f); close() }, p)
            "diger" -> for (x in floatArrayOf(7f, 17f)) for (y in floatArrayOf(7f, 17f)) c.drawCircle(x, y, 2.4f, p)
            "kitap" -> { c.drawPath(Path().apply { moveTo(12f, 6.2f); cubicTo(9.8f, 4.6f, 6.6f, 4.2f, 3.4f, 4.6f); lineTo(3.4f, 18f); cubicTo(6.6f, 17.6f, 9.8f, 18f, 12f, 19.6f); cubicTo(14.2f, 18f, 17.4f, 17.6f, 20.6f, 18f); lineTo(20.6f, 4.6f); cubicTo(17.4f, 4.2f, 14.2f, 4.6f, 12f, 6.2f); close() }, p); c.drawLine(12f, 6.2f, 12f, 19.6f, p) }
            "kuran" -> { c.drawRoundRect(4.8f, 3f, 19.2f, 21f, 2.2f, 2.2f, p); c.drawLine(8.5f, 17.6f, 15.5f, 17.6f, p)
                c.drawPath(Path().apply { arcTo(RectF(8.4f, 6.4f, 15.6f, 13.6f), 40f, 280f, true); arcTo(RectF(11.02f, 7.42f, 16.18f, 12.58f), -63.3f, -233.4f, false); close() }, fp) }
            "kart" -> { c.drawRoundRect(3.4f, 7.4f, 16.4f, 20.6f, 2.2f, 2.2f, p); c.drawPath(Path().apply { moveTo(7.6f, 3.6f); lineTo(18.4f, 3.6f); quadTo(20.6f, 3.6f, 20.6f, 5.8f); lineTo(20.6f, 16.6f) }, p); c.drawLine(7.2f, 12.4f, 12.6f, 12.4f, p); c.drawLine(7.2f, 15.8f, 10.6f, 15.8f, p) }
            "gorev" -> { c.drawRoundRect(3.6f, 3.6f, 20.4f, 20.4f, 4f, 4f, p); c.drawPath(path(7.6f, 12.3f, 10.8f, 15.5f, 16.6f, 8.9f), p) }
            "fikir" -> { c.drawPath(Path().apply { arcTo(RectF(6f, 3f, 18f, 15f), 122f, 296f, true); lineTo(14.8f, 17.4f); lineTo(9.2f, 17.4f); close() }, p); c.drawLine(10f, 20.6f, 14f, 20.6f, p) }
            "favori" -> c.drawPath(Path().apply { moveTo(12f, 20f); cubicTo(5f, 15.4f, 3.2f, 12f, 3.2f, 8.9f); cubicTo(3.2f, 3.6f, 9.8f, 2.6f, 12f, 7.4f); cubicTo(14.2f, 2.6f, 20.8f, 3.6f, 20.8f, 8.9f); cubicTo(20.8f, 12f, 19f, 15.4f, 12f, 20f); close() }, p)
            "yol" -> { c.drawLine(9.4f, 4f, 4f, 20f, p); c.drawLine(14.6f, 4f, 20f, 20f, p); c.drawLine(12f, 5f, 12f, 7.4f, p); c.drawLine(12f, 11f, 12f, 13.6f, p); c.drawLine(12f, 17.2f, 12f, 20f, p) }
            "muhasebe" -> { c.drawRoundRect(3.6f, 12f, 7.6f, 20.4f, 1.2f, 1.2f, p); c.drawRoundRect(10f, 4f, 14f, 20.4f, 1.2f, 1.2f, p); c.drawRoundRect(16.4f, 8.6f, 20.4f, 20.4f, 1.2f, 1.2f, p) }
            "pano" -> { c.drawRoundRect(3.4f, 4f, 20.6f, 20f, 2.4f, 2.4f, p); c.drawLine(10.4f, 4f, 10.4f, 20f, p); c.drawLine(10.4f, 11.4f, 20.6f, 11.4f, p) }
            "grip" -> for (x in intArrayOf(9, 15)) for (y in intArrayOf(6, 12, 18)) c.drawCircle(x.toFloat(), y.toFloat(), 1.5f, fp)
        }
        c.restore()
    }

    /** Seçili renk: simgenin altında kalın çizgi; zeminde kaybolan renk (koyuda siyah) için ince çerçeve */
    private fun bar(c: Canvas, x: Float) {
        if (pen == 0) return
        val r = RectF(x, 19.6f, 20f, 23f)
        fp.color = pen; c.drawRoundRect(r, 1.7f, 1.7f, fp)
        val w = p.strokeWidth; val dark = Color.luminance(pen) < 0.08f && !Look.light; p.strokeWidth = if (dark) 1.2f else 0.8f; p.color = if (dark) Color.rgb(200, 200, 205) else Color.argb(150, 140, 140, 140); c.drawRoundRect(r, 1.7f, 1.7f, p); p.strokeWidth = w
        p.color = color; fp.color = color
    }
}
