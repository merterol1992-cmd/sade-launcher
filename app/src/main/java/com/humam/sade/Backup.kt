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
 * (uygulama silinse de kalır), son birkaç yedek tutulur (kac).
 */
object Backup {
    private val PREFS = arrayOf("sade", "yol", "kartlar", "okuma_ink", "gunluk")
    /** Geri yüklenmeyecek anlık durumlar */
    private val SKIP = setOf("appliedMode", "dndByUs", "ovMode", "ovUntil", "silUntil", "silStart", "silSohbet",
        // izin durumu telefona aittir, yedekle taşınmaz
        "kisiRed", "kisiSorildi", "devam", "duaTaslak")
    const val FOLDER = "SadeceTelefon"
    /** Saklanacak yedek sayısı (kurulumda ve Ayarlar'da sorulur) */
    var kac: Int
        get() = Db.flagInt("yedekKac").let { if (it <= 0) 3 else it }
        set(v) = Db.setFlagInt("yedekKac", v)

    /** Okunan PDF'ler (Kur'an, meal, kitaplar): ayarlarda yalnızca bağlantıları durur */
    // Db.setFlagStr anahtarları "fs_" önekiyle saklar. Önceki sürümlerde önek unutulmuştu: PDF'ler hiç yedeklenmiyordu.
    private val DOC_KEYS = listOf("fs_readerQuran", "fs_readerMeal", "fs_readerBooks")

    /** Yedeklenecek PDF sayısı (ekranda göstermek için) */
    fun docCount(ctx: Context): Int = docUris(ctx).size

    internal fun docUris(ctx: Context): List<String> {
        val sp = ctx.getSharedPreferences("sade", Context.MODE_PRIVATE)
        val out = LinkedHashSet<String>()
        for (k in DOC_KEYS) {
            val raw = sp.getString(k, null) ?: continue
            runCatching {
                if (raw.trim().startsWith("[")) { val a = JSONArray(raw); for (i in 0 until a.length()) a.optJSONObject(i)?.optString("u")?.let { if (it.isNotEmpty()) out += it } }
                else JSONObject(raw).optString("u").let { if (it.isNotEmpty()) out += it }
            }
        }
        return out.toList()
    }

    /** withDocs: PDF'leri de içine alır (elle yedekte; otomatik günlük yedek küçük kalsın diye almaz) */
    fun write(ctx: Context, out: OutputStream, withDocs: Boolean = false) {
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
            base.walkTopDown().filter { it.isFile && !it.relativeTo(base).path.startsWith("docs") && (withDocs || !it.relativeTo(base).path.startsWith("ses/")) }.forEach { f ->
                zip.putNextEntry(ZipEntry("files/" + f.relativeTo(base).path))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            if (withDocs) writeDocs(ctx, zip)
        }
    }

    private fun writeDocs(ctx: Context, zip: ZipOutputStream) {
        val map = JSONObject()
        docUris(ctx).forEachIndexed { i, u ->
            val ok = runCatching {
                ctx.contentResolver.openInputStream(android.net.Uri.parse(u))?.use { inp ->
                    zip.putNextEntry(ZipEntry("docs/$i.pdf")); inp.copyTo(zip); zip.closeEntry(); true
                } ?: false
            }.getOrDefault(false)
            if (ok) map.put(u, "$i.pdf")
        }
        zip.putNextEntry(ZipEntry("docs.json")); zip.write(map.toString().toByteArray()); zip.closeEntry()
    }

    /** Geri yükler. Başarılıysa uygulama yeniden başlatılmalıdır. */
    /** Son başarısız geri yüklemenin sebebi */
    var lastError: String? = null

    fun restore(ctx: Context, input: InputStream): Boolean {
        lastError = null
        val prefs = mutableMapOf<String, JSONObject>()
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        val tmpDocs = File(ctx.cacheDir, "restoreDocs").apply { deleteRecursively(); mkdirs() }
        var docMap = JSONObject()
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
                    name == "docs.json" -> docMap = runCatching { JSONObject(zip.readBytes().decodeToString()) }.getOrDefault(JSONObject())
                    name.startsWith("docs/") && !e.isDirectory -> File(tmpDocs, name.removePrefix("docs/")).outputStream().use { zip.copyTo(it) }
                    name.startsWith("files/") && !e.isDirectory -> {
                        val f = File(tmp, name.removePrefix("files/"))
                        f.parentFile?.mkdirs()
                        f.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
        val sesler = File(tmp, "ses").listFiles()?.isNotEmpty() == true
        if (!ok || (prefs.isEmpty() && docMap.length() == 0 && !sesler)) {
            lastError = if (!ok) "Dosyada Sadece Telefon imzası yok (başka bir .zip ya da yarım kalmış yedek olabilir)." else "Dosyada ne ayar ne kitap var."
            tmp.deleteRecursively(); tmpDocs.deleteRecursively(); return false
        }
        // yalnız kitaplar dosyası: ayarlara dokunmadan PDF'leri yerleştir, bağlantıları çevir
        if (prefs.isEmpty()) { if (sesler) File(tmp, "ses").copyRecursively(File(ctx.filesDir, "ses"), overwrite = true); tmp.deleteRecursively(); placeDocs(ctx, docMap, tmpDocs); tmpDocs.deleteRecursively(); return true }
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
        placeDocs(ctx, docMap, tmpDocs)
        tmpDocs.deleteRecursively()
        return true
    }

    /** PDF'ler: uygulamanın kendi klasörüne konur, bağlantılar yeni dosyalara çevrilir (eski telefonun izinleri burada geçmez) */
    private fun placeDocs(ctx: Context, docMap: JSONObject, tmpDocs: File) {
        val base = ctx.filesDir
        if (docMap.length() > 0) {
            val dir = File(base, "docs").apply { mkdirs() }
            val sp = ctx.getSharedPreferences("sade", Context.MODE_PRIVATE)
            val ed = sp.edit()
            for (old in docMap.keys()) {
                val src = File(tmpDocs, docMap.getString(old))
                if (!src.exists()) continue
                val dst = File(dir, src.name); src.copyTo(dst, overwrite = true)
                val neu = android.net.Uri.fromFile(dst).toString()
                for (k in DOC_KEYS + sp.all.keys.filter { it.startsWith("fav") || it.startsWith("fs_fav") }) {
                    // "fav…" ile başlayan sayı ayarları da var (favStyle): yalnız yazı olanlar
                    val v = sp.all[k] as? String ?: continue
                    val r = v.replace(old, neu).replace(old.replace("/", "\\/"), neu.replace("/", "\\/"))
                    if (r != v) ed.putString(k, r)
                }
                // PDF'e kalemle yazılan notlar dosya adresine bağlıdır: yeni adrese taşınır
                val ink = ctx.getSharedPreferences("okuma_ink", Context.MODE_PRIVATE); val ie = ink.edit()
                for ((k, v) in ink.all) if (v is String && k.startsWith("${old.hashCode()}_")) { ie.remove(k); ie.putString("${neu.hashCode()}_" + k.substringAfterLast('_'), v) }
                ie.commit()
            }
            ed.commit()
        }
    }

    fun fileName(): String = "SadeceTelefon-yedek-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date()) + ".zip"

    /** İndirilenler/SadeceTelefon klasörüne yazar (Android 10+). Döndürür: dosya adı ya da null. */
    fun toDownloads(ctx: Context, withDocs: Boolean = false): String? {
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
            cr.openOutputStream(uri)?.use { write(ctx, it, withDocs) } ?: throw IllegalStateException()
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            temizle(ctx)
            Db.lastBackup = System.currentTimeMillis()
            name
        } catch (e: Exception) {
            runCatching { cr.delete(uri, null, null) }
            null
        }
    }

    /** Göndermek için geçici kopya (önbellekte; bir öncekini siler). */
    fun toShare(ctx: Context, withDocs: Boolean): java.io.File? {
        val d = ShareProvider.dir(ctx)
        d.listFiles()?.forEach { it.delete() }
        val f = java.io.File(d, fileName())
        return try {
            f.outputStream().use { write(ctx, it, withDocs) }
            Db.lastBackup = System.currentTimeMillis()
            f
        } catch (e: Exception) { f.delete(); null }
    }

    /** Kendi yazdığımız yedeklerden en yeni birkaçı kalır. */
    /** İndirilenler/SadeceTelefon'daki en yeni yedek (yalnız bu kurulumun yazdıkları görünür; Android 10+) */
    fun latest(ctx: Context): Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            ctx.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf("%$FOLDER%", "SadeceTelefon-yedek-%"), "${MediaStore.MediaColumns.DISPLAY_NAME} DESC"
            )?.use { c -> if (c.moveToFirst()) android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)) else null }
        }.getOrNull()
    }

    /** Yedeğin alındığı an (meta.json); Sadece Telefon yedeği değilse null */
    fun metaAt(ctx: Context, uri: Uri): Long? = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { inp ->
            ZipInputStream(inp).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.name == "meta.json") {
                        val o = JSONObject(z.readBytes().decodeToString())
                        return@use if (o.optString("app") == "SadeceTelefon") o.optLong("at") else null
                    }
                }
                null
            }
        }
    }.getOrNull()

    /** Dosya seçici İndirilenler/SadeceTelefon klasöründe açılsın */
    fun pickIntent(): android.content.Intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*").apply {
            if (Build.VERSION.SDK_INT >= 26) putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2F$FOLDER"))
        }

    // ---- seçilmiş klasör: önceki kurulumlardan kalan yedekler (Android onları MediaStore'da göstermez)
    class Eski(val uri: Uri, val ad: String, val boy: Long, val at: Long)
    private val AD = Regex("^SadeceTelefon-yedek-.*\\.zip$"); private val KITAP = Regex("^SadeceTelefon-kitaplar.*\\.zip$")
    /** Silinecekler: en yeni [kalsin] yedek ve en yeni kitap dosyası dışındakiler */
    internal fun fazla(l: List<Eski>, kalsin: Int): List<Eski> = l.filter { AD.matches(it.ad) }.sortedWith(compareByDescending<Eski> { it.ad.take(35) }.thenByDescending { it.at }).drop(kalsin.coerceAtLeast(1)) + l.filter { KITAP.matches(it.ad) }.sortedByDescending { it.at }.drop(1)
    fun klasorIntent(): android.content.Intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
        if (Build.VERSION.SDK_INT >= 26) putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2F$FOLDER")) }
    /** Klasör seçilmemişse ya da ulaşılamıyorsa hata verir */
    fun fazlalar(ctx: Context): List<Eski> {
        val dc = android.provider.DocumentsContract::class.java; val agac = Uri.parse(Db.flagStr("yedekKlasor").ifEmpty { throw IllegalStateException(dc.name) })
        val cocuk = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(agac, android.provider.DocumentsContract.getTreeDocumentId(agac)); val l = ArrayList<Eski>()
        ctx.contentResolver.query(cocuk, arrayOf("document_id", "_display_name", "_size", "last_modified"), null, null, null)!!.use { q -> while (q.moveToNext()) l += Eski(android.provider.DocumentsContract.buildDocumentUriUsingTree(agac, q.getString(0)), q.getString(1) ?: "", q.getLong(2), q.getLong(3)) }
        return fazla(l, kac)
    }
    fun sil(ctx: Context, l: List<Eski>): Int = l.count { runCatching { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, it.uri) }.getOrDefault(false) }
    fun temizle(ctx: Context) { runCatching { prune(ctx) }; if (Db.flagStr("yedekKlasor").isNotEmpty()) runCatching { sil(ctx, fazlalar(ctx)) } }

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
        list.sortedByDescending { it.second }.drop(kac).forEach { runCatching { cr.delete(it.first, null, null) } }
    }

    /** Günde bir kez, arka planda. */
    fun autoIfDue(ctx: Context) {
        if (!Db.autoBackup || Build.VERSION.SDK_INT < 29) return
        if (System.currentTimeMillis() - Db.lastBackup < 20 * 3_600_000L) return
        val app = ctx.applicationContext
        Thread {
            runCatching { toDownloads(app) }
            runCatching { booksIfChanged(app) }
        }.start()
    }

    // ---------------------------------------------------------------- kitaplar ayrı dosyada

    const val BOOKS_NAME = "SadeceTelefon-kitaplar.zip"

    /** Kitap listesinin imzası: kitap eklenip çıkarılınca değişir */
    private fun booksSig(ctx: Context): String = (docUris(ctx).sorted() + Sesler.list(ctx).map { "${it.name}:${it.length()}" }).joinToString("|").hashCode().toString()

    /**
     * Kitap PDF'leri günlük yedeği büyütmesin diye ayrı tek bir dosyada (İndirilenler/SadeceTelefon/SadeceTelefon-kitaplar.zip).
     * Yalnızca kitap eklenip çıkarılınca yeniden yazılır, eskisinin üzerine. Okuma yerleri ve ayarlar günlük yedekte.
     */
    fun booksIfChanged(ctx: Context, force: Boolean = false): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        if (docUris(ctx).isEmpty() && Sesler.list(ctx).isEmpty()) return false
        val sig = booksSig(ctx)
        if (!force && sig == Db.flagStr("booksSig")) return false
        val cr = ctx.contentResolver
        // eskisini sil (tek dosya)
        runCatching {
            cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf("%$FOLDER%", BOOKS_NAME), null
            )?.use { c -> while (c.moveToNext()) runCatching { cr.delete(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), null, null) } }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, BOOKS_NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            cr.openOutputStream(uri)?.use { out ->
                ZipOutputStream(out).use { zip ->
                    val meta = JSONObject().put("app", "SadeceTelefon").put("v", 1).put("kind", "books").put("at", System.currentTimeMillis())
                    zip.putNextEntry(ZipEntry("meta.json")); zip.write(meta.toString().toByteArray()); zip.closeEntry()
                    for (f in Sesler.list(ctx)) { zip.putNextEntry(ZipEntry("files/ses/${f.name}")); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                    writeDocs(ctx, zip)
                }
            } ?: throw IllegalStateException()
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            Db.setFlagStr("booksSig", sig); Db.setFlagStr("booksAt", System.currentTimeMillis().toString())
            true
        } catch (e: Exception) { runCatching { cr.delete(uri, null, null) }; false }
    }

    fun booksText(): String? = Db.flagStr("booksAt").toLongOrNull()?.let { "Kitaplar en son: " + SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(it)) }

    fun lastText(): String {
        val t = Db.lastBackup
        if (t == 0L) return "Henüz yedek yok"
        return "Son yedek: " + SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(t))
    }
}

/**
 * Yedeği sor ve yükle: tarihi gösterir ("14 Aralık 2026 · 21:30 yedeği yüklensin mi?"), onaylanırsa yükler ve uygulamayı yeniden başlatır.
 * Ayarlar › Yedekleme ve ilk kurulum aynı akışı kullanır.
 */
fun android.app.Activity.restoreBackup(uri: Uri, wait: Int = 5) {
    Thread {
        val at = Backup.metaAt(applicationContext, uri)
        runOnUiThread {
            if (at == null) {
                Pencere(this).setTitle("Bu dosya yüklenemez")
                    .setMessage("Bu bir Sadece Telefon yedeği değil. Yedek dosyalarının adı \"SadeceTelefon-yedek-tarih.zip\" diye başlar; İndirilenler › SadeceTelefon klasöründe durur.")
                    .setPositiveButton("Tamam", null).show()
                return@runOnUiThread
            }
            val date = if (at > 0) SimpleDateFormat("d MMMM yyyy · HH:mm", Locale("tr")).format(Date(at)) else "tarihi bilinmeyen"
            Pencere(this)
                .setTitle("Yedek bulundu")
                .setMessage("$date yedeği yüklensin mi?\n\nAyarlar, tema, görevler, Ahiret Yolum kayıtları ve ezberler geri gelir; şimdiki veriler silinir. Uygulama yeniden başlar.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Yükle") { _, _ ->
                    toast("Yükleniyor…")
                    Thread {
                        var err: Throwable? = null
                        val ok = runCatching { contentResolver.openInputStream(uri)?.use { Backup.restore(applicationContext, it) } ?: false }
                            .onFailure { err = it }.getOrDefault(false)
                        runOnUiThread {
                            if (!ok) {
                                Pencere(this).setTitle("Geri yüklenemedi")
                                    .setMessage(err?.let { "Yedek okunurken hata oldu:\n${it.javaClass.simpleName}: ${it.message ?: ""}" } ?: (Backup.lastError ?: "Dosya açılamadı."))
                                    .setPositiveButton("Tamam", null).show()
                                return@runOnUiThread
                            }
                            toast("Geri yüklendi, yeniden başlıyor…")
                            startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
                            android.os.Handler(mainLooper).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 600)
                        }
                    }.start()
                }.show()
        }
    }.start()
}
