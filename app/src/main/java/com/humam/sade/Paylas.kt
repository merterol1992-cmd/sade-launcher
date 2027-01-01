package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream

/** Haftanın tek sayılık resmi: kişi isterse paylaşır. Uygulama adı, süre dökümü ve ibadet bilgisi yoktur. */
object Paylas {
    /** Büyük sayı ve altındaki cümle. Azalma varsa o, yoksa vazgeçişler; söylenecek iyi bir şey yoksa null */
    fun secim(cur: Gosterge.Agg, prev: Gosterge.Agg): Pair<String, String>? {
        val fark = ((prev.avg - cur.avg) / 60_000L).toInt()
        if (prev.full.size >= 3 && cur.full.size >= 3 && fark >= 10) return Usage.fmt(fark * 60_000L) to "Geçen haftaya göre her gün bu kadar daha az telefona baktım."
        val v = cur.log("cancel"); if (v >= 5) return "$v" to "Bu hafta bu kadar kez telefonu açıp vazgeçtim."
        return null
    }

    fun ciz(sayi: String, soz: String): Bitmap { val w = 1080; val h = 1350; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.rgb(16, 18, 20))
        fun p(boy: Float, renk: Int, tf: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = boy; color = renk; typeface = tf }
        fun yaz(s: String, y: Float, t: TextPaint) { val l = StaticLayout.Builder.obtain(s, 0, s.length, t, w - 192).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.2f).build(); c.save(); c.translate(96f, y); l.draw(c); c.restore() }
        val ince = Typeface.create("sans-serif-light", Typeface.NORMAL); val duz = Typeface.create("sans-serif", Typeface.NORMAL)
        yaz(Dil.t("BU HAFTA"), 150f, p(36f, Color.rgb(150, 158, 166), duz).apply { letterSpacing = .16f })
        val sp = p(230f, Color.WHITE, ince); while (sp.measureText(sayi) > w - 192) sp.textSize -= 6f
        c.drawText(sayi, 96f, 610f, sp); yaz(Dil.t(soz), 700f, p(54f, Color.rgb(214, 219, 224), duz))
        c.drawRect(96f, 1130f, 176f, 1135f, Paint().apply { color = Color.rgb(127, 200, 169) })
        c.drawText("Sadece Telefon", 96f, 1205f, p(46f, Color.WHITE, Typeface.create("sans-serif-medium", Typeface.NORMAL))); yaz(Dil.t("Ücretsiz, reklamsız, internetsiz"), 1225f, p(32f, Color.rgb(150, 158, 166), duz)); return b }

    private const val LINK = "https://play.google.com/store/apps/details?id=com.sadecetelefon"
    private fun gonder(a: Activity, b: Bitmap, dosya: String, baslik: String) { runCatching { val f = File(ShareProvider.dir(a), dosya); FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; val u = ShareProvider.uriFor(f)
        a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_TEXT, "Sadece Telefon" + "\n" + LINK).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(dosya, u) }, Dil.t(baslik)))
    }.onFailure { a.toast("Paylaşılamadı") } }
    fun yazi(a: Activity, tam: String) = a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(tam)), Dil.t("Paylaş")))
    /** Ayet, hadis, dua, söz: kişinin kendi bahçesinin üstünde resim ya da düz yazı. Kaynak son satırda "— " ile başlar */
    fun sor(a: Activity, tam: String) = a.choose("Nasıl paylaşalım?", listOf("Bahçemle birlikte", "Yalnız yazı")) { i -> if (i == 1) yazi(a, tam) else bahceyle(a, tam) }
    fun bahceyle(a: Activity, tam: String) { val b = runCatching { bahce(a, Dil.t(tam)) }.getOrNull(); if (b == null) { a.toast("Bu yazı resme sığmıyor, yazı olarak paylaşalım"); yazi(a, tam) } else gonder(a, b, "bahcem_soz.png", "Paylaş") }
    fun bahcem(a: Activity) { runCatching { bahce(a, "") }.getOrNull()?.let { gonder(a, it, "bahcem.png", "Bahçemi paylaş") } ?: a.toast("Paylaşılamadı") }

    private val ARAP = Regex("[\\u0600-\\u06FF]")
    /** Bahçenin şu anki hâli; sayı, yüzde ya da ibadet bilgisi yazmaz. Yazı okunur boyda sığmıyorsa null */
    fun bahce(a: Activity, tam: String): Bitmap? { val w = 1080; val h = 1920; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        BahceView(a).apply { Avlu.donat(this); goster(Vakit.simdi()); layout(0, 0, w, h); draw(c) }
        fun perde(y0: Float, y1: Float, a0: Int, a1: Int) = c.drawRect(0f, minOf(y0, y1), w.toFloat(), maxOf(y0, y1), Paint().apply { shader = LinearGradient(0f, y0, 0f, y1, Color.argb(a0, 7, 17, 15), Color.argb(a1, 7, 17, 15), Shader.TileMode.CLAMP) })
        if (tam.isNotBlank()) { val n = tam.lastIndexOf("\n— "); val soz = (if (n > 0) tam.substring(0, n) else tam).trim(); val kay = if (n > 0) tam.substring(n + 3).trim() else ""
            Quran.load(a); val serif = Typeface.create(Typeface.SERIF, Typeface.NORMAL); var boy = 60f; var l: StaticLayout; val kl: StaticLayout
            val s = android.text.SpannableString(soz); var i = 0
            for (x in soz.split("\n")) { if (ARAP.containsMatchIn(x)) { Quran.font?.let { f -> s.setSpan(object : android.text.style.MetricAffectingSpan() { override fun updateDrawState(p: TextPaint) { p.typeface = f }; override fun updateMeasureState(p: TextPaint) { p.typeface = f } }, i, i + x.length, 0) }; s.setSpan(android.text.style.RelativeSizeSpan(1.25f), i, i + x.length, 0) }; i += x.length + 1 }
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Hz.INK; typeface = serif }
            while (true) { p.textSize = boy; l = StaticLayout.Builder.obtain(s, 0, s.length, p, w - 200).setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.22f).build(); if (l.height <= 640 || boy <= 32f) break; boy -= 2f }
            if (l.height > 1180) return null
            kl = StaticLayout.Builder.obtain(kay, 0, kay.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Hz.ALTIN; textSize = 34f; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }, w - 200).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            val y = 170f; val son = y + l.height + 40 + kl.height; perde(0f, son, 190, 170); perde(son, minOf(son + 420f, h.toFloat()), 170, 0)
            c.save(); c.translate(100f, y); l.draw(c); c.translate(0f, l.height + 40f); kl.draw(c); c.restore() }
        perde(1560f, 1920f, 0, 225)
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 46f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }; c.drawText("Sadece Telefon", w / 2f, 1792f, t)
        c.drawText(Dil.t("Play Store'da · ücretsiz, reklamsız"), w / 2f, 1846f, Paint(t).apply { textSize = 30f; color = Color.argb(215, 255, 255, 255); typeface = Typeface.create("sans-serif", Typeface.NORMAL) }); return b }

    fun ac(a: Activity) { val ctx: Context = a.applicationContext
        Thread { val s = runCatching { val cur = Gosterge.Agg(Gunluk.range(ctx, 0, 7)); secim(cur, Gosterge.Agg(Gunluk.range(ctx, 7, 7))) }.getOrNull()
            a.runOnUiThread { if (a.isFinishing) return@runOnUiThread; if (s == null) { a.toast("Bu hafta için henüz yeterli kayıt yok"); return@runOnUiThread }
                runCatching { val f = File(ShareProvider.dir(a), "haftam.png"); val b = ciz(s.first, s.second); FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; val u = ShareProvider.uriFor(f)
                    a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("haftam", u) }, Dil.t("Haftamı paylaş")))
                }.onFailure { a.toast("Paylaşılamadı") } } }.start() }
}
