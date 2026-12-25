package com.humam.sade

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import java.io.File

/**
 * "Canlı" temanın arka planı: hazır renk geçişleri (üstüne yumuşak ışık lekeleri) ya da kişinin kendi fotoğrafı.
 * Yazının okunması için üstüne ayarlanabilir bir karartma çekilir; kartlar yarı saydam cam gibi durur.
 */
object Wall {
    /** ad, geçiş renkleri (üstten alta), iki ışık lekesi rengi */
    class Preset(val name: String, val stops: IntArray, val glow1: Int, val glow2: Int)

    val PRESETS = listOf(
        Preset("Gece mavisi", intArrayOf(0xFF1B2A6B.toInt(), 0xFF2B4FB8.toInt(), 0xFF16205A.toInt()), 0xFF4D9BFF.toInt(), 0xFFA66CFF.toInt()),
        Preset("Aurora", intArrayOf(0xFF0B3D4A.toInt(), 0xFF11806F.toInt(), 0xFF0C2F48.toInt()), 0xFF3DF2B4.toInt(), 0xFF4FA8FF.toInt()),
        Preset("Gün batımı", intArrayOf(0xFF5B1E6E.toInt(), 0xFFC2456B.toInt(), 0xFFF08A4B.toInt()), 0xFFFF8A5C.toInt(), 0xFFFFD166.toInt()),
        Preset("Lavanta", intArrayOf(0xFF3B2A7A.toInt(), 0xFF7A4FC9.toInt(), 0xFFC76BB0.toInt()), 0xFFC9A2FF.toInt(), 0xFFFF9AD5.toInt()),
        Preset("Orman", intArrayOf(0xFF0F4A33.toInt(), 0xFF2E8B57.toInt(), 0xFF6B8E23.toInt()), 0xFF9BE38F.toInt(), 0xFFF2D45C.toInt()),
        Preset("Okyanus", intArrayOf(0xFF06305A.toInt(), 0xFF0E6BA8.toInt(), 0xFF12A3B8.toInt()), 0xFF3FE0F5.toInt(), 0xFF2F6BFF.toInt()),
        Preset("Mercan", intArrayOf(0xFF7A1F3D.toInt(), 0xFFE0605E.toInt(), 0xFFF4A261.toInt()), 0xFFFF7B7B.toInt(), 0xFFFFD08A.toInt()),
        Preset("Gece yarısı", intArrayOf(0xFF14142E.toInt(), 0xFF2E2A6B.toInt(), 0xFF5B2A6B.toInt()), 0xFF6E7BFF.toInt(), 0xFFFF5AA8.toInt())
    )

    /** Seçili hazır arka plan; -1: kendi fotoğrafı */
    var preset: Int
        get() = Db.flagStr("wallPreset").toIntOrNull()?.coerceIn(-1, PRESETS.size - 1) ?: 0
        set(v) { Db.setFlagStr("wallPreset", v.toString()); cache = null }
    /** Karartma 0..80 (%) */
    var dim: Int
        get() = Db.flagInt("wallDim").let { if (it == 0) 18 else it - 1 }.coerceIn(0, 80)
        set(v) { Db.setFlagInt("wallDim", v.coerceIn(0, 80) + 1) }
    var blur: Boolean
        get() = Db.flag("wallBlur", true)
        set(v) { Db.setFlag("wallBlur", v); cache = null }

    private fun file(ctx: Context) = File(ctx.filesDir, "wall.jpg")
    fun hasPhoto(ctx: Context) = file(ctx).exists()

    private var cache: Bitmap? = null
    private var cacheKey = ""

    /** Fotoğrafı ekran boyutuna küçültüp sakla */
    fun savePhoto(ctx: Context, uri: Uri): Boolean = runCatching {
        val dm = ctx.resources.displayMetrics
        val maxW = dm.widthPixels; val maxH = dm.heightPixels
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opt) }
        var s = 1
        while (opt.outWidth / (s * 2) >= maxW && opt.outHeight / (s * 2) >= maxH) s *= 2
        val bm = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }!!
        // EXIF yönü
        val rot = runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrDefault(1).let { when (it) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f } }
        val out = if (rot != 0f) Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, Matrix().apply { postRotate(rot) }, true) else bm
        file(ctx).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        preset = -1
        true
    }.getOrDefault(false)

    fun clearPhoto(ctx: Context) { file(ctx).delete(); if (preset < 0) preset = 0; cache = null }

    /** Fotoğraf (bulanıklaştırılmış ya da değil); yoksa null */
    private fun photo(ctx: Context): Bitmap? {
        val f = file(ctx)
        if (!f.exists()) return null
        val key = "${f.lastModified()}|$blur"
        cache?.let { if (cacheKey == key) return it }
        val bm = BitmapFactory.decodeFile(f.path) ?: return null
        val out = if (blur) softBlur(bm) else bm
        cache = out; cacheKey = key
        return out
    }

    /** Ucuz bulanıklık: iki aşamada küçült, geri büyüt (filtreli) */
    private fun softBlur(bm: Bitmap): Bitmap {
        val w = maxOf(8, bm.width / 12); val h = maxOf(8, bm.height / 12)
        val a = Bitmap.createScaledBitmap(bm, maxOf(16, bm.width / 4), maxOf(16, bm.height / 4), true)
        val b = Bitmap.createScaledBitmap(a, w, h, true)
        val c = Bitmap.createScaledBitmap(b, w * 3, h * 3, true)
        return Bitmap.createScaledBitmap(c, bm.width / 2, bm.height / 2, true)
    }

    fun drawable(ctx: Context, p: Int = preset): Drawable = WallDrawable(if (p < 0) photo(ctx) else null, PRESETS[p.coerceAtLeast(0)], dim)

    private class WallDrawable(val bm: Bitmap?, val pr: Preset, val dimPct: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        override fun draw(c: Canvas) {
            val r = bounds
            if (r.isEmpty) return
            val w = r.width().toFloat(); val h = r.height().toFloat()
            if (bm != null) {
                // kırparak doldur
                val s = maxOf(w / bm.width, h / bm.height)
                val dw = bm.width * s; val dh = bm.height * s
                val m = Matrix().apply { postScale(s, s); postTranslate(r.left + (w - dw) / 2, r.top + (h - dh) / 2) }
                c.drawBitmap(bm, m, paint)
            } else {
                paint.shader = LinearGradient(0f, r.top.toFloat(), w * 0.35f, r.bottom.toFloat(), pr.stops, null, Shader.TileMode.CLAMP)
                c.drawRect(r, paint)
                // yumuşak ışık lekeleri: modern "mesh" görünümü
                fun glow(cx: Float, cy: Float, rad: Float, col: Int, a: Int) {
                    paint.shader = RadialGradient(cx, cy, rad, intArrayOf(Color.argb(a, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col))), null, Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, rad, paint)
                }
                glow(w * 0.85f, h * 0.12f, w * 0.95f, pr.glow1, 150)
                glow(w * 0.05f, h * 0.78f, w * 1.05f, pr.glow2, 120)
                glow(w * 0.55f, h * 0.5f, w * 0.6f, pr.glow1, 35)
                paint.shader = null
            }
            // okunurluk: üstte ve altta biraz daha koyu
            val d = (dimPct * 2.55f).toInt()
            paint.shader = LinearGradient(0f, r.top.toFloat(), 0f, r.bottom.toFloat(),
                intArrayOf(Color.argb(minOf(255, d + 30), 0, 0, 0), Color.argb(d, 0, 0, 0), Color.argb(minOf(255, d + 45), 0, 0, 0)), null, Shader.TileMode.CLAMP)
            c.drawRect(r, paint)
            paint.shader = null
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    /** Seçili temanın zemini: Canlı'da seçilen arka plan, Bahçe'de manzara */
    fun zemin(ctx: Context): Drawable = if (Look.bahce) BahceZemin.drawable(ctx) else drawable(ctx)

    /** Ayarlardaki küçük önizleme kartı için */
    fun preview(ctx: Context, p: Int): Drawable = drawable(ctx, p)
}

/** Ekranın kök görünümü: Canlı temada arka planı pencere çizer, kök saydam kalır */
fun android.view.View.rootBg(opaque: Boolean = false) {
    if (!Look.wall) setBackgroundColor(Look.bg)
    else if (opaque) background = Wall.zemin(context)
    else setBackgroundColor(Color.TRANSPARENT)
}

/** Ana ekran yeniden çizilsin mi: arka plan ayarları */
fun Wall.stamp(ctx: Context): String = (if (Look.bahce) "b${BahceZemin.los}/" else "") + "$preset/$dim/$blur/" + java.io.File(ctx.filesDir, "wall.jpg").lastModified()

