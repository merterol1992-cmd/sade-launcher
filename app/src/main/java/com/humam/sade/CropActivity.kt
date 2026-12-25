package com.humam.sade

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import kotlin.math.abs

/** Pano resmini kırp / döndür. Sonuç doğrudan panodaki öğeye yazılır. */
class CropActivity : BaseActivity() {
    private lateinit var view: CropView
    private var item: BItem? = null
    private var rotation = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Boards.load(this)
        val b = Boards.byId(intent.getLongExtra("board", -1))
        val it = b?.items?.firstOrNull { x -> x.id == intent.getLongExtra("item", -1) }
        if (it == null || it.type != "img") { finish(); return }
        item = it
        val bmp = loadPreview(it.file) ?: run { toast("Resim açılamadı"); finish(); return }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        view = CropView(this, bmp)
        root.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(14))
        }
        fun btn(t: String, c: Int, click: () -> Unit) = MetinView(this).apply {
            text = t; textSize = 17f; setTextColor(c); gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { buzz(); click() }
        }
        bar.addView(btn("Vazgeç", Color.LTGRAY) { finish() })
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(btn("⟳ Döndür", Color.WHITE) { rotation = (rotation + 90) % 360; view.rotate() })
        bar.addView(btn("Tamam", Color.rgb(91, 155, 255)) { save() })
        root.addView(bar)
        setContentView(root)
    }

    private fun loadPreview(file: String): Bitmap? {
        val f = File(Pano.dir(this), file)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1600) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun save() {
        val it = item ?: return
        val crop = view.cropFraction()
        val full = crop.left <= 0.001f && crop.top <= 0.001f && crop.right >= 0.999f && crop.bottom >= 0.999f
        if (full && rotation == 0) { finish(); return }
        Thread {
            val nf = Pano.transform(applicationContext, it.file, rotation, if (full) null else crop)
            runOnUiThread {
                if (nf == null) { toast("Kaydedilemedi"); return@runOnUiThread }
                val r = Boards.imageRatio(this, nf)
                val cx = it.x + it.w / 2; val cy = it.y + it.h / 2
                it.file = nf
                it.h = it.w * r
                it.x = cx - it.w / 2; it.y = cy - it.h / 2
                Boards.save()
                finish()
            }
        }.start()
    }
}

/** Resim + sürüklenebilir kırpma çerçevesi (köşelerden boyutlandır, içinden taşı). */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class CropView(ctx: Context, private var bmp: Bitmap) : View(ctx) {
    /** Kırpma alanı resmin 0..1 oranlarında */
    private val crop = RectF(0.05f, 0.05f, 0.95f, 0.95f)
    private val img = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint().apply { color = Color.argb(150, 0, 0, 0) }
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 2.5f }
    private val grid = Paint().apply { color = Color.argb(90, 255, 255, 255); strokeWidth = 1f }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val d = ctx.resources.displayMetrics.density
    private var drag = -1   // 0..3 köşe, 4 taşı
    private var lx = 0f; private var ly = 0f

    fun cropFraction(): RectF = RectF(crop)

    fun rotate() {
        val m = android.graphics.Matrix().apply { postRotate(90f) }
        bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        // çerçeve de döner: (l,t,r,b) -> (1-b, l, 1-t, r)
        val c = RectF(1 - crop.bottom, crop.left, 1 - crop.top, crop.right)
        crop.set(c)
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val pad = 24 * d
        val aw = width - 2 * pad; val ah = height - 2 * pad
        val s = minOf(aw / bmp.width, ah / bmp.height)
        val w = bmp.width * s; val h = bmp.height * s
        img.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        c.drawBitmap(bmp, null, img, paint)
        val r = screenCrop()
        c.drawRect(img.left, img.top, img.right, r.top, shade)
        c.drawRect(img.left, r.bottom, img.right, img.bottom, shade)
        c.drawRect(img.left, r.top, r.left, r.bottom, shade)
        c.drawRect(r.right, r.top, img.right, r.bottom, shade)
        for (i in 1..2) {
            c.drawLine(r.left + r.width() * i / 3, r.top, r.left + r.width() * i / 3, r.bottom, grid)
            c.drawLine(r.left, r.top + r.height() * i / 3, r.right, r.top + r.height() * i / 3, grid)
        }
        c.drawRect(r, frame)
        for ((x, y) in corners(r)) c.drawCircle(x, y, 8 * d, knob)
    }

    private fun screenCrop() = RectF(
        img.left + crop.left * img.width(), img.top + crop.top * img.height(),
        img.left + crop.right * img.width(), img.top + crop.bottom * img.height()
    )

    private fun corners(r: RectF) = listOf(r.left to r.top, r.right to r.top, r.right to r.bottom, r.left to r.bottom)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val r = screenCrop()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drag = corners(r).indexOfFirst { (x, y) -> abs(e.x - x) < 32 * d && abs(e.y - y) < 32 * d }
                if (drag < 0 && r.contains(e.x, e.y)) drag = 4
                lx = e.x; ly = e.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (drag < 0 || img.width() <= 0) return true
                val dx = (e.x - lx) / img.width(); val dy = (e.y - ly) / img.height()
                val min = 0.06f
                when (drag) {
                    0 -> { crop.left = (crop.left + dx).coerceIn(0f, crop.right - min); crop.top = (crop.top + dy).coerceIn(0f, crop.bottom - min) }
                    1 -> { crop.right = (crop.right + dx).coerceIn(crop.left + min, 1f); crop.top = (crop.top + dy).coerceIn(0f, crop.bottom - min) }
                    2 -> { crop.right = (crop.right + dx).coerceIn(crop.left + min, 1f); crop.bottom = (crop.bottom + dy).coerceIn(crop.top + min, 1f) }
                    3 -> { crop.left = (crop.left + dx).coerceIn(0f, crop.right - min); crop.bottom = (crop.bottom + dy).coerceIn(crop.top + min, 1f) }
                    4 -> {
                        val mx = dx.coerceIn(-crop.left, 1f - crop.right)
                        val my = dy.coerceIn(-crop.top, 1f - crop.bottom)
                        crop.offset(mx, my)
                    }
                }
                lx = e.x; ly = e.y
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = -1
        }
        return true
    }
}
