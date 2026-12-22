package com.humam.sade

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/** Yedeği WhatsApp, e-posta gibi uygulamalara göndermek için salt okunur sağlayıcı (yalnızca cache/paylas). */
class ShareProvider : ContentProvider() {
    companion object {
        val AUTH = BuildConfig.APPLICATION_ID + ".share"
        fun dir(ctx: Context) = File(ctx.cacheDir, "paylas").apply { mkdirs() }
        fun uriFor(f: File): Uri = Uri.parse("content://$AUTH/${Uri.encode(f.name)}")
    }

    private fun fileOf(uri: Uri): File? {
        val name = uri.lastPathSegment ?: return null
        if (name.contains("/") || name.contains("..")) return null
        return File(dir(context!!), name).takeIf { it.exists() }
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "application/zip"
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? =
        fileOf(uri)?.let { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val f = fileOf(uri)
        val c = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        if (f != null) c.addRow(arrayOf<Any>(f.name, f.length()))
        return c
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}
