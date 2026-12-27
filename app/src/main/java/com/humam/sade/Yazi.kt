package com.humam.sade

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import java.io.File

/**
 * Panodaki el yazısını metne çevirme. Uygulamanın İnternet izni yok: karalama temiz bir resme
 * çevrilip Google Lens'e (ya da paylaşım menüsüne) verilir; tanımayı o uygulama yapar.
 * Kullanıcı Lens'te metni kopyalayıp dönünce, kopyalanan metin not ya da görev olarak eklenir.
 */
object Yazi {
    private const val LENS_HOST = "com.google.android.googlequicksearchbox"
    private const val LENS_APP = "com.google.ar.lens"

    /** Lens'e gidildi, dönüş bekleniyor */
    @Volatile var pendingAt = 0L; private set
    private var clipBefore = 0
    private var hinted = false

    /** Kalem izlerini (fosforlu hariç) beyaz zemine kalın koyu mürekkeple, kırpılmış olarak çizer. */
    fun render(strokes: List<Stroke>): Bitmap? {
        val ink = strokes.filter { it.alpha >= 200 && it.pts.size >= 2 && !it.fill }
        if (ink.isEmpty()) return null
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (s in ink) { var i = 0; while (i + 1 < s.pts.size) {
            val x = s.pts[i]; val y = s.pts[i + 1]
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; i += 2 } }
        val bw = (x1 - x0).coerceAtLeast(0.05f); val bh = (y1 - y0).coerceAtLeast(0.05f)
        val scale = minOf(1600f / bw, 2400f / bh)
        val pad = 60
        val w = (bw * scale).toInt() + pad * 2; val h = (bh * scale).toInt() + pad * 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.rgb(20, 20, 20)
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (s in ink) {
            p.strokeWidth = (s.width * scale).coerceIn(7f, 28f)
            val path = Path(); var i = 0
            while (i + 1 < s.pts.size) {
                val x = (s.pts[i] - x0) * scale + pad; val y = (s.pts[i + 1] - y0) * scale + pad
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y); i += 2
            }
            if (s.pts.size == 2) c.drawPoint((s.pts[0] - x0) * scale + pad, (s.pts[1] - y0) * scale + pad, p) else c.drawPath(path, p)
        }
        return bmp
    }

    fun start(a: Activity, strokes: List<Stroke>, sil: (() -> Unit)? = null) {
        val bmp = render(strokes)
        if (bmp == null) { a.toast("Panoda kalemle yazılmış bir şey yok"); return }
        kaynak = Kaynak(strokes.filter { kalemMi(it) }, sil)
        val go = {
            Thread {
                val f = File(ShareProvider.dir(a), "yazi.png")
                runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                a.runOnUiThread { send(a, f) }
            }.start()
        }
        val n = Db.flagInt("yaziUsed")
        if (n >= 2) { go(); return }
        Db.setFlagInt("yaziUsed", n + 1)
        Pencere(a)
            .setTitle("Yazıya çevir")
            .setMessage("Kalemle yazdıkların resim olarak Google Lens'e gönderilir (uygulamamız internete bağlanmaz; tanımayı Lens yapar).\n\nLens'te: Metin › Tümünü seç › Kopyala. Sonra buraya dön; metni çizimin yerine yazı, not ya da görev olarak eklerim.\n\nİpucu: harfleri ayrık ve büyük yazarsan daha iyi okur.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Gönder") { _, _ -> go() }
            .show()
    }

    // ---- kesilmiş sayfa ya da favori resmi: Lens'te aç, kopyalanan metni geri al
    private var lensAt = 0L
    private var lensDone: ((String) -> Unit)? = null

    /** Resmi Google Lens'te açar (yazıyı seçme, kopyalama, tercüme orada). Metin kopyalanıp dönülünce onText çağrılır. */
    fun lens(a: Activity, bmp: Bitmap?, onText: (String) -> Unit) {
        if (bmp == null) { a.toast("Resim bulunamadı"); return }
        Thread {
            val f = File(ShareProvider.dir(a), "lens.png")
            runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            a.runOnUiThread { send(a, f); lensAt = pendingAt; pendingAt = 0L; lensDone = onText; if (lensAt > 0) a.toast("Lens'te metni kopyalarsan dönünce favoriye ekleyebilirim") }
        }.start()
    }

    /** Ekran odağı geri gelince: Lens'te yeni bir metin kopyalandıysa verir (bir kez) */
    fun lensBack(a: Activity) {
        val go = lensDone ?: return
        if (System.currentTimeMillis() - lensAt > 15 * 60_000L) { lensDone = null; return }
        val t = clipText(a).trim()
        if (t.isEmpty() || t.hashCode() == clipBefore) return
        lensDone = null; go(t)
    }

    private fun send(a: Activity, f: File) {
        val uri = ShareProvider.uriFor(f)
        val base = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri("yazi", uri) }
        clipBefore = clipText(a).hashCode()
        // önce Lens (Google uygulamasındaki "Lens ile ara" hedefi), yoksa Lens uygulaması, yoksa paylaşım menüsü
        val pm = a.packageManager
        val lens = listOf(LENS_HOST, LENS_APP).firstNotNullOfOrNull { pkg ->
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(Intent(base).setPackage(pkg), 0)
                .sortedByDescending { it.activityInfo.name.contains("lens", true) }.firstOrNull()
        }
        pendingAt = System.currentTimeMillis(); hinted = false
        try {
            if (lens != null) a.startActivity(Intent(base).setClassName(lens.activityInfo.packageName, lens.activityInfo.name))
            else { a.toast("Google Lens bulunamadı; metin okuyan bir uygulama seç"); a.startActivity(Intent.createChooser(base, Dil.t("Yazıyı okut"))) }
        } catch (_: Exception) {
            pendingAt = 0L; a.toast("Açılamadı")
        }
    }

    private fun clipText(ctx: Context): String = runCatching {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
    }.getOrDefault("")

    // ---- çevrilen yazının panodaki yeri

    /** Metne çevrilen kalem izleri (fosforlu ve boya hariç) */
    fun kalemMi(s: Stroke) = s.alpha >= 200 && s.pts.size >= 2 && !s.fill

    /** Çevrilen el yazısı: nerede, ne boyda; sil: çizimi panodan kaldırır (bütün pano çevrildiyse yok, çizimler de gitmesin) */
    class Kaynak(val strokes: List<Stroke>, val sil: (() -> Unit)?)
    private var kaynak: Kaynak? = null

    private fun kutu(l: List<Stroke>) = android.graphics.RectF(l.minOf { it.box.left }, l.minOf { it.box.top }, l.maxOf { it.box.right }, l.maxOf { it.box.bottom })

    /** El yazısı kaç satır: dikeyde birbirine değen izler aynı satırdır; nokta ve çengeller satır sayılmaz */
    fun satirSay(l: List<Stroke>): Int {
        if (l.isEmpty()) return 1
        val g = ArrayList<FloatArray>()
        for (s in l.sortedBy { it.box.top }) { val e = g.lastOrNull(); if (e != null && s.box.top <= e[1]) e[1] = maxOf(e[1], s.box.bottom) else g += floatArrayOf(s.box.top, s.box.bottom) }
        val enb = g.maxOf { it[1] - it[0] }
        return g.count { it[1] - it[0] >= enb * 0.4f }.coerceAtLeast(1)
    }

    /** Okunan metni çizimin yerinde (ya da altında), benzer boyda ve aynı renkte yazıya dönüştürür */
    fun yerlestir(id: Long, strokes: List<Stroke>, metin: String, panoW: Float, altina: Boolean): BItem {
        val l = strokes.filter { kalemMi(it) }.ifEmpty { strokes }
        val r = kutu(l); val ham = metin.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val n = maxOf(satirSay(l), ham.size)
        // satır aralığı harf boyunun 1,25 katı: n satırın yüksekliği = boy × (1 + 1,25 × (n − 1))
        var line = (r.height() / (1f + 1.25f * (n - 1)) * 1.25f).coerceIn(0.025f, 0.8f)
        val renk = l.groupBy { it.color }.maxByOrNull { (_, v) -> v.sumOf { it.pts.size } }?.key ?: 0
        val t = BItem(id, "text", r.left, r.top, 0.1f, line, ham.joinToString("\n"), 0, "", renk, 0)
        fun olc() { t.h = line * Boards.textLines(t).size; Boards.fitText(t) }
        olc()
        val enFazla = minOf(maxOf(r.width() * 1.1f, 0.12f), panoW - 0.04f)
        if (t.w > enFazla) {
            // satırlar tutuyorsa harf küçülür (en çok yarıya); tutmuyorsa kelimeden bölünür
            if (ham.size >= n) { line = (line * maxOf(enFazla / t.w, 0.5f)).coerceAtLeast(0.025f); olc() }
            if (t.w > enFazla * 1.02f) { t.text = Boards.wrapText(t.text, enFazla, line, false); olc() }
        }
        t.x = minOf(r.left, panoW - 0.02f - t.w).coerceAtLeast(0f)
        t.y = if (altina) r.bottom + line * 0.3f else r.top
        return t
    }

    /** Pano ekranı odağı geri alınca çağrılır (pano okunabilsin diye odak şart). */
    fun onBack(a: Activity, board: Board, panoW: Float, snap: () -> Unit, onDone: () -> Unit) {
        if (pendingAt == 0L) return
        if (System.currentTimeMillis() - pendingAt > 15 * 60_000L) { pendingAt = 0L; kaynak = null; return }
        val t = clipText(a).trim()
        if (t.isEmpty() || t.hashCode() == clipBefore) {
            if (!hinted) { hinted = true; a.toast("Lens'te metni kopyalayınca buraya dön") }
            return
        }
        pendingAt = 0L
        result(a, board, t, panoW, snap, onDone)
    }

    internal fun result(a: Activity, board: Board, text: String, panoW: Float, snap: () -> Unit, onDone: () -> Unit, k: Kaynak? = kaynak) {
        kaynak = null
        val et = a.styleField(EditText(a)).apply {
            setText(text); minLines = 2; maxLines = 6; gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val box = android.widget.LinearLayout(a).apply { orientation = android.widget.LinearLayout.VERTICAL; addView(a.fieldBox(et)) }
        var d: android.app.AlertDialog? = null
        fun sec(ad: String, f: (String) -> Unit) = box.addView(a.label(ad, 17f, Look.accent).apply {
            setPadding(a.dp(24), a.dp(11), a.dp(24), a.dp(11))
            setOnClickListener { a.buzz(); val t = et.text.toString().trim(); if (t.isNotEmpty()) { d?.dismiss(); f(t) } }
        })
        fun ekle(it: BItem, sil: Boolean) { snap(); if (sil) k?.sil?.invoke(); board.items += it; Boards.save(); onDone() }
        val iz = k?.strokes?.takeIf { it.isNotEmpty() }
        if (iz != null) {
            if (k?.sil != null) sec("Çizimin yerine yaz") { ekle(yerlestir(Goals.newId(), iz, it, panoW, false), true); a.toast("Yazıya çevrildi · geri almak için ↶") }
            sec("Çizim kalsın, altına yaz") { ekle(yerlestir(Goals.newId(), iz, it, panoW, true), false) }
        }
        sec("Not kâğıdı olarak ekle") { t ->
            val r = iz?.let { kutu(it) }
            val n = BItem(Goals.newId(), "note", (r?.left ?: 0.25f).coerceIn(0.02f, maxOf(0.02f, panoW - 0.52f)), r?.let { it.bottom + 0.03f } ?: 0.05f, 0.5f, 0.3f, t, 0, "", 0, Boards.notBoyu)
            Boards.fitNote(a, n); ekle(n, false)
        }
        sec("Görevlere ekle") { toTasks(a, it) }
        d = Pencere(a).setTitle("Okunan yazı · düzeltebilirsin").setView(box).setNegativeButton("Vazgeç", null).show()
    }

    /** Her dolu satır ayrı bir görev; madde işaretleri temizlenir. */
    fun lines(text: String): List<String> = text.lines()
        .map { it.trim().trimStart('-', '•', '*', '·', '–', '☐', '□').trim().replace(Regex("^\\d+[.)]\\s*"), "") }
        .filter { it.isNotEmpty() }

    fun toTasks(a: Activity, text: String) {
        val ls = lines(text)
        if (ls.isEmpty()) return
        val groups = Goals.groups.toList()
        fun add(g: Goal) {
            ls.reversed().forEach { g.tasks.add(0, GoalTask(Goals.newId(), it)) }
            Goals.save(); a.toast("${ls.size} görev eklendi · ${g.name}")
        }
        if (groups.size <= 1) {
            add(groups.firstOrNull() ?: Goal(Goals.newId(), "Kişisel").also { Goals.groups += it }); return
        }
        a.choose("${ls.size} görev · hangi gruba?", groups.map { it.name }) { add(groups[it]) }
    }

    /** Not yazarken el yazısı: Gboard'un el yazısı düzeni internetsiz çalışır. */
    fun handwritingTip(a: Activity) {
        Pencere(a)
            .setTitle("El yazısıyla yaz")
            .setMessage("Gboard klavyesi parmakla yazdığını internetsiz yazıya çevirir.\n\n1. Klavyede ⚙ (Ayarlar) › Diller › Türkçe\n2. Düzenlerden \u201cEl yazısı\u201du işaretle, Bitti\n3. Yazarken klavyedeki 🌐 tuşuyla el yazısına geç\n\nKlavyen Gboard değilse önce Gboard'u seç.")
            .setNegativeButton("Tamam", null)
            .setPositiveButton("Klavye seç") { _, _ ->
                runCatching { (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
            }
            .show()
    }
}
