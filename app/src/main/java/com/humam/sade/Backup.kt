package com.humam.sade

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Yedekleme: bütün ayarlar, görevler, Yol kayıtları ve pano resimleri tek bir .zip dosyasında.
 * Otomatik yedek her gün telefondaki İndirilenler/SadeceTelefon klasörüne yazılır
 * (uygulama silinse de kalır), son 7 yedek tutulur.
 */
object Backup {
    private val PREFS = arrayOf("sade", "yol")
    /** Geri yüklenmeyecek anlık durumlar */
    private val SKIP = setOf("appliedMode", "dndByUs", "ovMode", "ovUntil", "silUntil", "silStart", "silSohbet")
    const val FOLDER = "SadeceTelefon"
    private const val KEEP = 7

    fun write(ctx: Context, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            val meta = JSONObject().put("app", "SadeceTelefon").put("v", 1).put("at", System.currentTimeMillis())
            zip.putNextEntry(ZipEntry("meta.json")); zip.write(meta.toString().toByteArray()); zip.closeEntry()
            for (name in PREFS) {
                val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
                val o = JSONObject()
                for ((k, v) in sp.all) {
                    if (k in SKIP) continue
                    val t = when (v) {
                        is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"
                        is Set<*> -> "S"; else -> continue
                    }
                    o.put(k, JSONObject().put("t", t).put("v", if (v is Set<*>) JSONArray(v.toList()) else v))
                }
                zip.putNextEntry(ZipEntry("prefs/$name.json")); zip.write(o.toString().toByteArray()); zip.closeEntry()
            }
            val base = ctx.filesDir
            base.walkTopDown().filter { it.isFile }.forEach { f ->
                zip.putNextEntry(ZipEntry("files/" + f.relativeTo(base).path))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Geri yükler. Başarılıysa uygulama yeniden başlatılmalıdır. */
    fun restore(ctx: Context, input: InputStream): Boolean {
        val prefs = mutableMapOf<String, JSONObject>()
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var ok = false
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                if (name.contains("..")) continue
                when {
                    name == "meta.json" -> ok = runCatching { JSONObject(zip.readBytes().decodeToString()).optString("app") == "SadeceTelefon" }.getOrDefault(false)
                    name.startsWith("prefs/") && name.endsWith(".json") ->
                        prefs[name.removePrefix("prefs/").removeSuffix(".json")] = JSONObject(zip.readBytes().decodeToString())
                    name.startsWith("files/") && !e.isDirectory -> {
                        val f = File(tmp, name.removePrefix("files/"))
                        f.parentFile?.mkdirs()
                        f.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
        if (!ok || prefs.isEmpty()) { tmp.deleteRecursively(); return false }
        for ((name, o) in prefs) {
            if (name !in PREFS) continue
            val ed = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                when (e.getString("t")) {
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "s" -> ed.putString(k, e.getString("v"))
                    "S" -> { val a = e.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            ed.commit()
        }
        val base = ctx.filesDir
        File(base, "pano").deleteRecursively()
        tmp.walkTopDown().filter { it.isFile }.forEach { f ->
            val dst = File(base, f.relativeTo(tmp).path)
            dst.parentFile?.mkdirs()
            f.copyTo(dst, overwrite = true)
        }
        tmp.deleteRecursively()
        return true
    }

    fun fileName(): String = "SadeceTelefon-yedek-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date()) + ".zip"

    /** İndirilenler/SadeceTelefon klasörüne yazar (Android 10+). Döndürür: dosya adı ya da null. */
    fun toDownloads(ctx: Context): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val name = fileName()
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            cr.openOutputStream(uri)?.use { write(ctx, it) } ?: throw IllegalStateException()
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            prune(ctx)
            Db.lastBackup = System.currentTimeMillis()
            name
        } catch (e: Exception) {
            runCatching { cr.delete(uri, null, null) }
            null
        }
    }

    /** Kendi yazdığımız yedeklerden en yeni 7'si kalır. */
    private fun prune(ctx: Context) {
        if (Build.VERSION.SDK_INT < 29) return
        val cr = ctx.contentResolver
        val list = mutableListOf<Pair<Uri, String>>()
        cr.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            arrayOf("%$FOLDER%", "SadeceTelefon-yedek-%"), null
        )?.use { c ->
            while (c.moveToNext()) {
                list += android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)) to c.getString(1)
            }
        }
        list.sortedByDescending { it.second }.drop(KEEP).forEach { runCatching { cr.delete(it.first, null, null) } }
    }

    /** Günde bir kez, arka planda. */
    fun autoIfDue(ctx: Context) {
        if (!Db.autoBackup || Build.VERSION.SDK_INT < 29) return
        if (System.currentTimeMillis() - Db.lastBackup < 20 * 3_600_000L) return
        val app = ctx.applicationContext
        Thread { runCatching { toDownloads(app) } }.start()
    }

    fun lastText(): String {
        val t = Db.lastBackup
        if (t == 0L) return "Henüz yedek yok"
        return "Son yedek: " + SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(t))
    }
}
