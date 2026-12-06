package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Okuma sayfaları: Kur'an (kendi mushaf PDF'in, hatim takibiyle) ve Okuma (PDF kitaplığı).
 * Telefonla oyalanma isteği geldiğinde Reels yerine buraya geçilsin diye ana ekranın bir kaydırma ötesinde.
 * Sayfa çevirme dokunarak: yatay kaydırma ana ekranın sayfa geçişine ayrılmıştır.
 * Okunan her yeni sayfa Dava Yolum'a (Kur'an / Kitap) sayılır.
 */
class ReaderPage(private val a: Activity, private val quran: Boolean) {

    companion object {
        const val PICK_QURAN = 7101
        const val PICK_BOOK = 7102
        private const val KEY_Q = "readerQuran"
        private const val KEY_B = "readerBooks"
    }

    val view = FrameLayout(a)
    private val ui = Handler(Looper.getMainLooper())
    private var doc: JSONObject? = null           // açık belge {u, n, p, c, max}
    private var renderer: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var image: ImageView? = null
    private var pageTv: TextView? = null
    private var scroll: ScrollView? = null
    private var night: Boolean
        get() = Db.flag("readerNight", !Look.light)
        set(v) = Db.setFlag("readerNight", v)

    init { show() }

    // ================================================================ veri

    private fun books(): JSONArray = runCatching { JSONArray(Db.flagStr(KEY_B).ifEmpty { "[]" }) }.getOrDefault(JSONArray())
    private fun saveBooks(a2: JSONArray) = Db.setFlagStr(KEY_B, a2.toString())
    private fun quranDoc(): JSONObject? = runCatching { JSONObject(Db.flagStr(KEY_Q)) }.getOrNull()

    private fun persist(d: JSONObject) {
        if (quran) { Db.setFlagStr(KEY_Q, d.toString()); return }
        val arr = books()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).optString("u") == d.optString("u")) { arr.put(i, d); saveBooks(arr); return }
        arr.put(d); saveBooks(arr)
    }

    /** Seçilen PDF (MainActivity.onActivityResult'tan) */
    fun onPicked(uri: Uri) {
        runCatching { a.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = runCatching {
            a.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()?.removeSuffix(".pdf")?.removeSuffix(".PDF") ?: "Belge"
        val d = JSONObject().put("u", uri.toString()).put("n", if (quran) "Kur'an-ı Kerim" else name).put("p", 0).put("max", 0)
        persist(d)
        open(d)
    }

    private fun pick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf")
        @Suppress("DEPRECATION")
        try { a.startActivityForResult(i, if (quran) PICK_QURAN else PICK_BOOK) } catch (_: Exception) { a.toast("Dosya seçici açılamadı") }
    }

    // ================================================================ ekranlar

    fun refresh() { if (doc == null) show() }

    private fun show() {
        close()
        view.removeAllViews()
        if (quran) {
            val q = quranDoc()
            if (q != null) { open(q); return }
            empty("Kur'an-ı Kerim", "Elindeki mushaf PDF'ini bir kez seç: kaldığın sayfa, günlük okuman ve hatmin takip edilir; okuduğun her sayfa Dava Yolum'a sayılır.\n\nMushaf PDF'in yoksa Diyanet'in Kur'an-ı Kerim sitesinden indirebilirsin.", "Mushaf PDF'ini seç")
        } else library()
    }

    private fun empty(title: String, body: String, btn: String) {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(28), a.dp(40), a.dp(28), a.dp(40)) }
        col.addView(a.label(title, 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        col.addView(a.label(body, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, a.dp(12), 0, a.dp(24)) })
        col.addView(a.label("$btn  ›", 18f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { a.buzz(); pick() } })
        view.addView(col, FrameLayout.LayoutParams(-1, -1))
    }

    private fun library() {
        val list = books()
        if (list.length() == 0) {
            empty("Okuma", "Kitaplarını PDF olarak ekle. Telefonu elinde boş boş çevirmek istediğinde Reels yerine buraya geç: kaldığın sayfadan devam edersin, okuduğun sayfalar Dava Yolum'a sayılır.", "PDF ekle")
            return
        }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(24), a.dp(36), a.dp(24), a.dp(24)) }
        col.addView(a.label("Okuma", 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, 0, 0, a.dp(12)) })
        for (i in 0 until list.length()) {
            val d = list.getJSONObject(i)
            val c = d.optInt("c"); val p = d.optInt("p")
            col.addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14)); background = a.cardBg(14)
                addView(a.label(d.optString("n"), 18f).apply { maxLines = 2 })
                addView(a.label(if (c > 0) "Sayfa ${p + 1} / $c · %${(p + 1) * 100 / c}" else "Başlanmadı", 13f, Look.gray))
                setOnClickListener { a.buzz(); open(d) }
                setOnLongClickListener {
                    a.choose(d.optString("n"), listOf("Listeden kaldır")) {
                        val arr = books(); val out = JSONArray()
                        for (j in 0 until arr.length()) if (j != i) out.put(arr.get(j))
                        saveBooks(out); show()
                    }
                    true
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(10) })
        }
        col.addView(a.label("+ PDF ekle", 17f, Look.accent).apply { setPadding(0, a.dp(20), 0, a.dp(10)); setOnClickListener { a.buzz(); pick() } })
        view.addView(ScrollView(a).apply { isVerticalScrollBarEnabled = false; addView(col) }, FrameLayout.LayoutParams(-1, -1))
    }

    // ================================================================ okuyucu

    private fun open(d: JSONObject) {
        close()
        val uri = Uri.parse(d.optString("u"))
        val r = runCatching {
            pfd = a.contentResolver.openFileDescriptor(uri, "r")
            PdfRenderer(pfd!!)
        }.getOrNull()
        if (r == null) {
            a.toast("PDF açılamadı; dosya taşınmış ya da silinmiş olabilir")
            if (quran) Db.setFlagStr(KEY_Q, "") else {
                val arr = books(); val out = JSONArray()
                for (j in 0 until arr.length()) if (arr.getJSONObject(j).optString("u") != d.optString("u")) out.put(arr.get(j))
                saveBooks(out)
            }
            doc = null; show(); return
        }
        renderer = r
        d.put("c", r.pageCount)
        doc = d
        persist(d)
        view.removeAllViews()

        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        // üst şerit
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(30), a.dp(10), a.dp(4)) }
        if (!quran) bar.addView(a.label("‹ Kitaplar", 15f, Look.gray).apply { setPadding(0, a.dp(8), a.dp(12), a.dp(8)); setOnClickListener { doc = null; show() } })
        bar.addView(a.label(d.optString("n"), 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(a.label("☾", 18f, if (night) Look.accent else Look.gray).apply {
            setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(6)); setOnClickListener { night = !night; render() }
        })
        bar.addView(a.label("⋯", 20f, Look.gray).apply { setPadding(a.dp(10), a.dp(6), a.dp(8), a.dp(6)); setOnClickListener { menu() } })
        root.addView(bar)

        // sayfa: dikey kaydırılır, kenarlara dokununca sayfa döner
        val iv = ImageView(a).apply { adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER }
        image = iv
        val sc = ScrollView(a).apply { isVerticalScrollBarEnabled = false; addView(iv) }
        scroll = sc
        val frame = FrameLayout(a)
        frame.addView(sc, FrameLayout.LayoutParams(-1, -1))
        // kenarlara dokununca sayfa döner (sol/sağ üçte bir); dikey kaydırma serbest
        // mushafta sayfalar sağdan sola ilerler: sola dokun = sonraki
        val leftDir = if (quran) 1 else -1
        val gd = android.view.GestureDetector(a, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: android.view.MotionEvent): Boolean {
                val w = sc.width.toFloat()
                if (e.x < w / 3) turn(leftDir) else if (e.x > w * 2 / 3) turn(-leftDir)
                return true
            }
        })
        sc.setOnTouchListener { _, e -> gd.onTouchEvent(e); false }
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        // alt şerit
        val foot = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(10)) }
        val prev = a.label(if (quran) "sonraki ›" else "‹ önceki", 15f, Look.gray)
        val next = a.label(if (quran) "‹ sonraki" else "sonraki ›", 15f, Look.accent)
        // Kur'an'da "sonraki" solda (sağdan sola), kitapta sağda
        if (quran) { foot.addView(next.apply { setOnClickListener { turn(1) } }); foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)) }
        else { foot.addView(prev.apply { setOnClickListener { turn(-1) } }); foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)) }
        pageTv = a.label("", 14f, Look.gray).apply { gravity = Gravity.CENTER; setOnClickListener { goTo() } }
        foot.addView(pageTv)
        foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        if (quran) foot.addView(a.label("önceki ›", 15f, Look.gray).apply { setOnClickListener { turn(-1) } })
        else foot.addView(next.apply { setOnClickListener { turn(1) } })
        root.addView(foot)
        view.addView(root, FrameLayout.LayoutParams(-1, -1))
        render()
    }

    private fun turn(dir: Int) {
        val d = doc ?: return
        val c = d.optInt("c"); val p = d.optInt("p")
        val np = (p + dir).coerceIn(0, (c - 1).coerceAtLeast(0))
        if (np == p) return
        a.buzz()
        d.put("p", np)
        // ilk kez ulaşılan sayfa okunmuş sayılır
        if (dir > 0 && np > d.optInt("max", -1)) {
            d.put("max", np)
            runCatching { if (quran) Yol.addKuran(1) else Yol.addKitap(1) }
            val today = Db.today()
            if (d.optString("day") != today) d.put("day", today).put("today", 0)
            d.put("today", d.optInt("today") + 1)
        }
        persist(d)
        render()
        scroll?.scrollTo(0, 0)
    }

    private fun goTo() {
        val d = doc ?: return
        a.ask("Sayfa (1–${d.optInt("c")})", (d.optInt("p") + 1).toString()) { t ->
            val n = t.trim().toIntOrNull() ?: return@ask
            d.put("p", (n - 1).coerceIn(0, d.optInt("c") - 1))
            if (d.optInt("p") > d.optInt("max", -1)) d.put("max", d.optInt("p"))
            persist(d); render()
        }
    }

    private fun menu() {
        val d = doc ?: return
        val opts = mutableListOf("Sayfaya git", if (quran) "Başka mushaf PDF'i seç" else "Kitaplara dön")
        a.choose(d.optString("n"), opts) { w ->
            when (opts[w]) {
                "Sayfaya git" -> goTo()
                "Başka mushaf PDF'i seç" -> pick()
                "Kitaplara dön" -> { doc = null; show() }
            }
        }
    }

    private var renderGen = 0
    private fun render() {
        val d = doc ?: return
        val r = renderer ?: return
        val p = d.optInt("p").coerceIn(0, (r.pageCount - 1).coerceAtLeast(0))
        val c = r.pageCount
        val todayN = if (d.optString("day") == Db.today()) d.optInt("today") else 0
        pageTv?.text = if (quran) "${p + 1} / $c · cüz ${p / 20 + 1} · bugün $todayN" else "${p + 1} / $c" + if (todayN > 0) " · bugün $todayN" else ""
        val gen = ++renderGen
        val w = a.resources.displayMetrics.widthPixels
        val nightNow = night
        Thread {
            val bmp = runCatching {
                synchronized(r) {
                    r.openPage(p).use { pg ->
                        val h = (w.toFloat() * pg.height / pg.width).toInt()
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
                            b.eraseColor(Color.WHITE)
                            pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }.getOrNull()
            ui.post {
                if (gen != renderGen) return@post
                image?.setImageBitmap(bmp)
                // gece: renkleri ters çevir (siyah zemin, açık yazı)
                image?.colorFilter = if (nightNow) ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))) else null
            }
        }.start()
    }

    private fun close() {
        runCatching { renderer?.close() }; renderer = null
        runCatching { pfd?.close() }; pfd = null
        image = null
    }
}
