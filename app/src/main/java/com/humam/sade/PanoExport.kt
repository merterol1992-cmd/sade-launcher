package com.humam.sade

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

/** Panoyu resim olarak Galeri'ye kaydetmek ve yazdırmak / PDF yapmak (internetsiz, izinsiz). */
object PanoExport {

    fun saveImage(a: Activity, b: Board) {
        a.toast("Hazırlanıyor…")
        Thread {
            val ok = runCatching {
                val bmp = Boards.render(a, b, Boards.exportArea(b))
                val name = "${b.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "Pano" }} ${System.currentTimeMillis() / 1000}.png"
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Sadece Telefon")
                    }
                    val uri = a.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: error("kayıt yok")
                    a.contentResolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bmp.recycle()
                    a.runOnUiThread { a.toast("Galeri'ye kaydedildi · Resimler › Sadece Telefon") }
                } else {
                    // eski Android: izin istemeden paylaşım menüsüyle (Galeri'ye kaydet, Drive, WhatsApp…)
                    val f = File(ShareProvider.dir(a), "pano.png")
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bmp.recycle()
                    val uri = ShareProvider.uriFor(f)
                    a.runOnUiThread {
                        a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png")
                            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            .apply { clipData = android.content.ClipData.newRawUri("pano", uri) }, "Panoyu kaydet"))
                    }
                }
            }.isSuccess
            if (!ok) a.runOnUiThread { a.toast("Kaydedilemedi") }
        }.start()
    }

    /** Android'in yazdırma ekranı: yazıcı ya da "PDF olarak kaydet" */
    fun print(a: Activity, b: Board) {
        val area = Boards.exportArea(b)
        val landscape = area.width() > area.height()
        val pm = a.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attrs = PrintAttributes.Builder()
            .setMediaSize(if (b.size == 3 || b.size == 4) PrintAttributes.MediaSize.ISO_A3 else PrintAttributes.MediaSize.ISO_A4)
            .apply { if (landscape) setMediaSize((if (b.size == 3 || b.size == 4) PrintAttributes.MediaSize.ISO_A3 else PrintAttributes.MediaSize.ISO_A4).asLandscape()) }
            .build()
        pm.print(b.name.ifBlank { "Pano" }, Adapter(a, b, area), attrs)
    }

    private class Adapter(val ctx: Context, val b: Board, val area: RectF) : PrintDocumentAdapter() {
        private var attrs: PrintAttributes? = null

        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
            if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
            attrs = new
            cb.onLayoutFinished(PrintDocumentInfo.Builder("${b.name.ifBlank { "Pano" }}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), true)
        }

        override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
            val doc = PrintedPdfDocument(ctx, attrs ?: return cb.onWriteFailed("ayar yok"))
            try {
                val page = doc.startPage(0)
                val c = page.canvas
                val ci = page.info.contentRect
                // pano sayfaya oranı bozulmadan sığar, ortalanır
                val bmp = Boards.render(ctx, b, area, 3000)
                val s = minOf(ci.width().toFloat() / bmp.width, ci.height().toFloat() / bmp.height)
                val w = bmp.width * s; val h = bmp.height * s
                val l = ci.left + (ci.width() - w) / 2; val t = ci.top + (ci.height() - h) / 2
                c.drawBitmap(bmp, null, RectF(l, t, l + w, t + h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
                doc.finishPage(page)
                FileOutputStream(dest.fileDescriptor).use { doc.writeTo(it) }
                cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                cb.onWriteFailed(e.message)
            } finally { doc.close() }
        }
    }
}
