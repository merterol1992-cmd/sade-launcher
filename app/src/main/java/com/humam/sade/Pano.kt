package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** Panoda sabitlenen öğe: resim (ders programı vb.) ya da not. */
class PanoItem(val id: Long, val type: String, var text: String, val file: String = "")

object Pano {
    val items = mutableListOf<PanoItem>()
    private var loaded = false

    /** Resim seçilirken hangi panoya eklenecek */
    var pendingBoard = -1L

    fun dir(ctx: Context): File = File(ctx.filesDir, "pano").apply { mkdirs() }

    fun load(ctx: Context) {
        if (loaded) return
        Db.init(ctx); loaded = true
        items.clear()
        runCatching {
            val a = JSONArray(Db.panoJson.ifEmpty { "[]" })
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                items += PanoItem(o.getLong("id"), o.getString("t"), o.optString("x"), o.optString("f"))
            }
        }
    }

    fun save() {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("id", it.id).put("t", it.type).put("x", it.text).put("f", it.file)) }
        Db.panoJson = a.toString()
    }

    /** Seçilen resmi uygulama klasörüne küçülterek kopyalar (en uzun kenar 2400 px). */
    fun addImage(ctx: Context, uri: Uri): Boolean {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / sample > 2400) sample *= 2
            val bmp = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return false
            val id = Goals.newId()
            val f = File(dir(ctx), "$id.jpg")
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
            items.add(0, PanoItem(id, "img", "", f.name))
            save()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Resmi döndürür ve/veya kırpar; yeni dosya adını döndürür (önbellek için yeni ad).
     * crop: 0..1 oranlarında (sol, üst, sağ, alt), döndürmeden SONRA uygulanır.
     */
    fun transform(ctx: Context, file: String, degrees: Int, crop: android.graphics.RectF?): String? = try {
        val src = File(dir(ctx), file)
        var bmp = BitmapFactory.decodeFile(src.path) ?: throw IllegalStateException()
        if (degrees % 360 != 0) {
            val m = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
            val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (r !== bmp) bmp.recycle()
            bmp = r
        }
        if (crop != null) {
            val l = (crop.left * bmp.width).toInt().coerceIn(0, bmp.width - 1)
            val t = (crop.top * bmp.height).toInt().coerceIn(0, bmp.height - 1)
            val w = ((crop.right - crop.left) * bmp.width).toInt().coerceIn(1, bmp.width - l)
            val h = ((crop.bottom - crop.top) * bmp.height).toInt().coerceIn(1, bmp.height - t)
            val c = Bitmap.createBitmap(bmp, l, t, w, h)
            if (c !== bmp) bmp.recycle()
            bmp = c
        }
        // saydam resim (resme çevrilmiş yazı) saydam kalsın
        val png = bmp.hasAlpha()
        val nf = File(dir(ctx), "${Goals.newId()}.${if (png) "png" else "jpg"}")
        FileOutputStream(nf).use { if (png) bmp.compress(Bitmap.CompressFormat.PNG, 100, it) else bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        nf.name
    } catch (_: Throwable) { null }

    fun remove(ctx: Context, it: PanoItem) {
        if (it.type == "img") File(dir(ctx), it.file).delete()
        items.remove(it); save()
    }

    /** Ekran genişliğine uygun küçültülmüş önizleme. */
    fun preview(ctx: Context, it: PanoItem, targetW: Int): Bitmap? {
        val f = File(dir(ctx), it.file)
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= targetW) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    fun pickIntent(): Intent =
        if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
        else Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)

    const val PICK = 31
}

/** Ana ekranın en sağındaki Pano sayfası: panoların listesi ve önizlemeleri. */
class PanoPage(private val a: Activity) {
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(24), a.dp(16), a.dp(24), a.dp(48))
    }
    val view: View = ScrollView(a).apply { isVerticalScrollBarEnabled = false; addView(list) }

    fun refresh() {
        Boards.load(a)
        list.removeAllViews()
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(a.label("Pano", 30f).apply { typeface = Look.thin }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(a.label("+ yeni pano", 15f, Look.gray).apply {
            setPadding(a.dp(12), a.dp(12), 0, a.dp(12))
            setOnClickListener {
                a.ask("Pano adı (ör. Ders programı)", "") { n ->
                    if (n.isEmpty()) return@ask
                    val b = Board(Goals.newId(), n)
                    Boards.list.add(0, b); Boards.save()
                    a.startActivity(Intent(a, BoardActivity::class.java).putExtra("id", b.id))
                }
            }
        })
        list.addView(head)
        list.addView(a.label("Resim ve notları istediğin yere koy, büyüt, üstüne çiz.", 13f, Look.dim).apply {
            setPadding(0, 0, 0, a.dp(8))
        })

        val w = a.resources.displayMetrics.widthPixels - a.dp(48)
        val h = (w * 0.75f).toInt()
        Boards.list.forEachIndexed { i, b ->
            val card = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                background = a.cardBg(16)
                clipToOutline = true
                setOnClickListener { a.startActivity(Intent(a, BoardActivity::class.java).putExtra("id", b.id)) }
                setOnLongClickListener { menu(b, i); true }
            }
            card.addView(ImageView(a).apply {
                setImageBitmap(Boards.thumbnail(a, b, w, h))
                scaleType = ImageView.ScaleType.FIT_START
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))
            val info = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(12))
            }
            if (Look.colored) info.addView(View(a).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Look.paletteColor(i))
                }
            }, LinearLayout.LayoutParams(a.dp(8), a.dp(8)).apply { rightMargin = a.dp(10) })
            info.addView(a.label(b.name, 17f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            info.addView(a.label("${b.items.size} öğe", 12f, Look.gray))
            card.addView(info)
            list.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = a.dp(14)
            })
        }
        list.addView(a.label("Dokun: aç · uzun bas: yeniden adlandır, yukarı taşı, sil", 12f, Look.dim))
    }

    private fun menu(b: Board, i: Int) {
        a.choose(b.name, listOf("Yeniden adlandır", "Yukarı taşı", "Sil")) { w ->
            when (w) {
                0 -> a.ask("Pano adı", b.name) { n -> if (n.isNotEmpty()) { b.name = n; Boards.save(); refresh() } }
                1 -> if (i > 0) { Boards.list.removeAt(i); Boards.list.add(i - 1, b); Boards.save(); refresh() }
                2 -> android.app.AlertDialog.Builder(a, Look.dialogTheme)
                    .setTitle("${b.name} silinsin mi?")
                    .setMessage("İçindeki resimler ve notlar da silinir.")
                    .setNegativeButton("Vazgeç", null)
                    .setPositiveButton("Sil") { _, _ ->
                        b.items.filter { it.type == "img" }.forEach { java.io.File(Pano.dir(a), it.file).delete() }
                        Boards.list.remove(b); Boards.save(); refresh()
                    }.show()
            }
        }
    }
}

/** Tam ekran resim: iki parmakla yakınlaştır, sürükle, çift dokun. */
class ImageActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.setBackgroundColor(Color.BLACK)
        val f = File(Pano.dir(this), intent.getStringExtra("file") ?: "")
        val bmp = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        if (bmp == null) { finish(); return }
        setContentView(ZoomImageView(this, bmp))
    }
}

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class ZoomImageView(ctx: Context, private val bmp: Bitmap) : ImageView(ctx) {
    private val m = Matrix()
    private var base = 1f
    private var scale = 1f

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val f = d.scaleFactor
            val ns = (scale * f).coerceIn(1f, 6f)
            val rf = ns / scale
            scale = ns
            m.postScale(rf, rf, d.focusX, d.focusY)
            clamp(); imageMatrix = m
            return true
        }
    })

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            m.postTranslate(-dx, -dy); clamp(); imageMatrix = m; return true
        }
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (scale > 1.05f) fit() else {
                scale = 2.5f
                m.postScale(2.5f, 2.5f, e.x, e.y); clamp(); imageMatrix = m
            }
            return true
        }
    })

    init {
        setImageBitmap(bmp)
        scaleType = ScaleType.MATRIX
        setOnTouchListener { _, ev -> scaler.onTouchEvent(ev); gestures.onTouchEvent(ev); true }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        fit()
    }

    private fun fit() {
        if (width == 0) return
        base = minOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        scale = 1f
        m.reset()
        m.postScale(base, base)
        m.postTranslate((width - bmp.width * base) / 2f, (height - bmp.height * base) / 2f)
        imageMatrix = m
    }

    /** Resmin ekran dışına kaçmasını engeller. */
    private fun clamp() {
        val r = RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        m.mapRect(r)
        var dx = 0f; var dy = 0f
        dx = if (r.width() <= width) (width - r.width()) / 2f - r.left else when {
            r.left > 0 -> -r.left
            r.right < width -> width - r.right
            else -> 0f
        }
        dy = if (r.height() <= height) (height - r.height()) / 2f - r.top else when {
            r.top > 0 -> -r.top
            r.bottom < height -> height - r.bottom
            else -> 0f
        }
        m.postTranslate(dx, dy)
    }
}
