package com.humam.sade

import android.content.Context
import android.graphics.Point
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.pdf.PdfRendererPreV
import android.graphics.pdf.models.selection.SelectionBoundary
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions

/**
 * PDF'teki yazıyı seçme. Android'in kendi PDF altyapısını kullanır (ek kütüphane yok):
 * Android 15'te ve sistem bileşenleri güncel Android 12–14 telefonlarda vardır. Yoksa ya da sayfa
 * taranmış resimse seçim olmaz; o zaman kesme ve Google Lens yolu kalır.
 * Koordinatlar PDF noktasıdır (sayfanın sol üstü 0,0).
 */
class PdfYazi private constructor(private val pfd: ParcelFileDescriptor, private val r: PdfRendererPreV) {

    /** Seçili metin, satır kutuları ve uçların yeri */
    class Sel(val text: String, val rects: List<RectF>) {
        val start get() = rects.first().let { PointF(it.left + 1f, it.centerY()) }
        val end get() = rects.last().let { PointF(it.right - 1f, it.centerY()) }
    }

    /** İki nokta arasındaki yazı; noktalar aynıysa oradaki kelime */
    @Synchronized fun select(page: Int, a: PointF, b: PointF): Sel? = runCatching {
        r.openPage(page).use { p ->
            val s = p.selectContent(SelectionBoundary(Point(a.x.toInt(), a.y.toInt())), SelectionBoundary(Point(b.x.toInt(), b.y.toInt()))) ?: return null
            val c = s.selectedTextContents
            val t = clean(c.joinToString("") { it.text })
            val rects = c.flatMap { it.bounds }
            if (t.isBlank() || rects.isEmpty()) null else Sel(t, rects)
        }
    }.getOrNull()

    /** Sayfanın düz yazısı; taranmış sayfada boş */
    @Synchronized fun metin(page: Int): String = runCatching { r.openPage(page).use { p -> clean(p.textContents.joinToString("\n") { it.text }) } }.getOrDefault("")
    /** Aranan sözün sayfadaki kutuları */
    @Synchronized fun kutular(page: Int, soz: String): List<RectF> = runCatching { r.openPage(page).use { p -> p.searchText(soz).flatMap { it.bounds } } }.getOrDefault(emptyList())

    @Synchronized fun close() { runCatching { r.close() }; runCatching { pfd.close() } }

    companion object {
        fun supported(): Boolean = Build.VERSION.SDK_INT >= 31 && runCatching { SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13 }.getOrDefault(false)

        fun open(ctx: Context, uri: Uri): PdfYazi? {
            if (!supported()) return null
            return runCatching { ctx.contentResolver.openFileDescriptor(uri, "r")?.let { PdfYazi(it, PdfRendererPreV(it)) } }.getOrNull()
        }

        /** Satır sonu tireleri birleşir, satırlar tek paragraf olur; boş satır paragraf ayırır */
        fun clean(t: String): String = t.replace("\r\n", "\n").replace('\r', '\n').replace("\u00AD", "")
            .replace(Regex("(\\p{L})-\\n(?=\\p{Ll})"), "$1").split(Regex("\\n\\s*\\n"))
            .joinToString("\n\n") { it.replace(Regex("\\s+"), " ").trim() }.trim()
    }
}
