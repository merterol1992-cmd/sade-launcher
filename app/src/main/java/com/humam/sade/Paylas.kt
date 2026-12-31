package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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

    fun ac(a: Activity) { val ctx: Context = a.applicationContext
        Thread { val s = runCatching { val cur = Gosterge.Agg(Gunluk.range(ctx, 0, 7)); secim(cur, Gosterge.Agg(Gunluk.range(ctx, 7, 7))) }.getOrNull()
            a.runOnUiThread { if (a.isFinishing) return@runOnUiThread; if (s == null) { a.toast("Bu hafta için henüz yeterli kayıt yok"); return@runOnUiThread }
                runCatching { val f = File(ShareProvider.dir(a), "haftam.png"); val b = ciz(s.first, s.second); FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; val u = ShareProvider.uriFor(f)
                    a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("haftam", u) }, Dil.t("Haftamı paylaş")))
                }.onFailure { a.toast("Paylaşılamadı") } } }.start() }
}
