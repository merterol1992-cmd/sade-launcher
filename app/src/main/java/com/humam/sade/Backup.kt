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
        "kisiRed", "kisiSorildi", "devam", "duaTaslak",
        // bu kuruluma ait: başka telefona taşınınca yanlış olur
        "yedekKlasor", "kurId", "ozelAnahtar", "lastBackup", "planTaslak", "booksSig", "booksAt", "docEski", "kitapBekle")
    /** Kayıtlardaki ad önekli durur ("fs_devam"): önek unutulunca atlanması gerekenler de yedeğe giriyordu */
    internal fun atla(k: String): Boolean = k in SKIP || k.removePrefix("fs_") in SKIP || k.removePrefix("flag_") in SKIP || k.removePrefix("fi_") in SKIP
    /** Bu kurulumun kimliği: her kurulumun yedekleri ayrı sayılır, yeni kurulum eskisinin yedeğini silemez */
    private fun kurId(): String = Db.flagStr("kurId").ifEmpty { (1..8).map { "abcdefghjkmnpqrstuvwxyz23456789".random() }.joinToString("").also { Db.setFlagStr("kurId", it) } }
    /** Kaç günlük kayıt var: yedeğin ne kadar dolu olduğunu gösterir */
    internal fun gunSay(ctx: Context): Int = ctx.getSharedPreferences("yol", Context.MODE_PRIVATE).all.count { (k, v) -> k.startsWith("d_") && v is String && v.length > 4 }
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
    fun write(ctx: Context, out: OutputStream, withDocs: Boolean = false, hazir: Map<String, File> = emptyMap()) {
        ZipOutputStream(out).use { zip ->
            val meta = JSONObject().put("app", "SadeceTelefon").put("v", 1).put("at", System.currentTimeMillis()).put("kur", kurId()).put("gun", gunSay(ctx)).put("pkg", ctx.packageName).put("ses", Sesler.list(ctx).size).put("tam", withDocs && kitapVar(ctx))
            zip.putNextEntry(ZipEntry("meta.json")); zip.write(meta.toString().toByteArray()); zip.closeEntry()
            val ozel = JSONObject(); val kilitle = Ozel.parolali
            for (name in PREFS) {
                val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
                val o = JSONObject()
                for ((k, v) in sp.all) {
                    if (atla(k)) continue
                    if (kilitle && v is String && Ozel.ozelMi(name, k)) { (ozel.optJSONObject(name) ?: JSONObject().also { ozel.put(name, it) }).put(k, v); continue }
                    val t = when (v) {
                        is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"
                        is Set<*> -> "S"; else -> continue
                    }
                    o.put(k, JSONObject().put("t", t).put("v", if (v is Set<*>) JSONArray(v.toList()) else v))
                }
                zip.putNextEntry(ZipEntry("prefs/$name.json")); zip.write(o.toString().toByteArray()); zip.closeEntry()
            }
            if (ozel.length() > 0) { zip.putNextEntry(ZipEntry("ozel.enc")); zip.write(Ozel.kilitle(ozel).toByteArray()); zip.closeEntry() }
            Ozel.bekleyenYazi(ctx)?.let { zip.putNextEntry(ZipEntry("ozel2.enc")); zip.write(it.toByteArray()); zip.closeEntry() }
            val base = ctx.filesDir
            base.walkTopDown().filter { it.isFile && !it.relativeTo(base).path.startsWith("docs") && (withDocs || !it.relativeTo(base).path.startsWith("ses/")) }.forEach { f ->
                zip.putNextEntry(ZipEntry("files/" + f.relativeTo(base).path))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            if (withDocs) writeDocs(ctx, zip, hazir)
        }
    }

    /** [hazir]: bu telefonda artık açılmayan ama önceki kitap yedeğinde duran dosyalar */
    private fun writeDocs(ctx: Context, zip: ZipOutputStream, hazir: Map<String, File> = emptyMap()) {
        val map = JSONObject(); val kim = JSONArray()
        docUris(ctx).forEachIndexed { i, u ->
            val ok = runCatching {
                (hazir[u]?.inputStream() ?: ac(ctx, u))?.use { inp ->
                    zip.putNextEntry(ZipEntry("docs/$i.pdf")); inp.copyTo(zip); zip.closeEntry(); true
                } ?: false
            }.getOrDefault(false)
            if (ok) { map.put(u, "$i.pdf"); kayit(ctx, u)?.let { (k, o) -> kim.put(JSONObject().put("u", u).put("k", k).put("j", o)) } }
        }
        zip.putNextEntry(ZipEntry("docs.json")); zip.write(map.toString().toByteArray()); zip.closeEntry()
        // adı ve kaldığı sayfa da yanında: listeden düşmüş kitap yedekten adıyla döner
        zip.putNextEntry(ZipEntry("docs2.json")); zip.write(JSONObject().put("l", kim).toString().toByteArray()); zip.closeEntry()
    }
    private fun ac(ctx: Context, u: String): InputStream? = if (u.startsWith("/")) null else ctx.contentResolver.openInputStream(Uri.parse(u))
    private fun kayit(ctx: Context, u: String): Pair<String, JSONObject>? { val sp = ctx.getSharedPreferences("sade", Context.MODE_PRIVATE)
        for (k in DOC_KEYS) { val r = sp.getString(k, null)?.trim() ?: continue; runCatching { if (r.startsWith("[")) { val a = JSONArray(r); for (i in 0 until a.length()) if (a.getJSONObject(i).optString("u") == u) return k to a.getJSONObject(i) } else if (r.isNotEmpty() && JSONObject(r).optString("u") == u) return k to JSONObject(r) } }; return null }
    /** Listede duran ama bu telefonda açılamayan PDF'ler: günlük yedekte kitap dosyası yoktur, yalnız adı ve sayfası vardır */
    fun eksik(ctx: Context): List<String> = docUris(ctx).filter { !it.startsWith("/") && runCatching { ctx.contentResolver.openFileDescriptor(Uri.parse(it), "r")!!.close(); true }.getOrDefault(false).not() }
    /** Yedeğe girecek PDF ya da ses var mı */
    fun kitapVar(ctx: Context) = docUris(ctx).any { !it.startsWith("/") } || Sesler.list(ctx).isNotEmpty()
    /** İçinde kitap ve ses olan yedekler, yeniden eskiye: tam yedekler ve eski sürümün ayrı kitap dosyası */
    private fun kitapDosyalari(ctx: Context): List<Eski> { val l = ArrayList<Eski>()
        if (Build.VERSION.SDK_INT >= 29) runCatching { ctx.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED), "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("%$FOLDER%", "SadeceTelefon-%"), null)
            ?.use { c -> while (c.moveToNext()) l += Eski(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), c.getString(1), c.getLong(2), c.getLong(3) * 1000) } }
        if (Db.flagStr("yedekKlasor").isNotEmpty()) runCatching { l += klasordekiler(ctx) }
        return l.filter { TAM.matches(it.ad) || KITAP.matches(it.ad) }.distinctBy { it.ad }.sortedByDescending { it.at } }
    /** Günlük yedekten sonra kitaplar ve sesler: tam yedek bulunursa ondan kendiliğinden gelir, ayarlara dokunmaz. true: eksik kalmadı */
    fun kitaplariTamamla(ctx: Context): Boolean { val s = Db.flagInt("yedekSes")
        fun tam() = eksik(ctx).isEmpty() && Sesler.list(ctx).size >= s
        if (!tam()) for (e in kitapDosyalari(ctx).take(4)) { runCatching { ctx.contentResolver.openInputStream(e.uri)?.use { restore(ctx, it, kitap = true, ekle = false) } }; if (tam()) break }
        return tam() }
    /** Bu telefonda artık açılamayan kitaplar önceki yedeklerden alınır: yeni tam yedek eksik kalmasın */
    private fun eskiden(ctx: Context, gec: File): Map<String, File> { val yok = eksik(ctx).toHashSet(); val h = HashMap<String, File>(); gec.deleteRecursively(); gec.mkdirs()
        for ((n, e) in (if (yok.isEmpty()) emptyList() else kitapDosyalari(ctx).take(4)).withIndex()) { if (yok.isEmpty()) break; val d = File(gec, "$n").apply { mkdirs() }
            runCatching { ctx.contentResolver.openInputStream(e.uri)!!.use { inp -> var m = JSONObject(); ZipInputStream(inp).use { z -> while (true) { val x = z.nextEntry ?: break
                if (x.name == "docs.json") m = JSONObject(z.readBytes().decodeToString()) else if (x.name.startsWith("docs/") && !x.isDirectory && ".." !in x.name) File(d, x.name.removePrefix("docs/")).outputStream().use { z.copyTo(it) } } }
                for (o in m.keys()) if (o in yok) File(d, m.getString(o)).takeIf { it.exists() }?.let { h[o] = it; yok -= o } } } }
        return h }

    /** Geri yükler. Başarılıysa uygulama yeniden başlatılmalıdır. */
    /** Son başarısız geri yüklemenin sebebi */
    var lastError: String? = null

    /** [kitap]: dosya tam yedek de olsa yalnız kitaplar ve sesler alınır. [ekle]: listede olmayan kitaplar listeye konur */
    fun restore(ctx: Context, input: InputStream, kitap: Boolean = false, ekle: Boolean = true): Boolean {
        lastError = null
        val prefs = mutableMapOf<String, JSONObject>()
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        val tmpDocs = File(ctx.cacheDir, "restoreDocs").apply { deleteRecursively(); mkdirs() }
        var docMap = JSONObject(); var kim = JSONArray(); var metaSes = 0
        var ok = false; var kilitli: String? = null; var kilitli2: String? = null
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                if (name.contains("..")) continue
                when {
                    name == "meta.json" -> ok = runCatching { val o = JSONObject(zip.readBytes().decodeToString()); metaSes = o.optInt("ses"); o.optString("app") == "SadeceTelefon" }.getOrDefault(false)
                    name.startsWith("prefs/") && name.endsWith(".json") ->
                        prefs[name.removePrefix("prefs/").removeSuffix(".json")] = JSONObject(zip.readBytes().decodeToString())
                    name == "ozel.enc" -> kilitli = zip.readBytes().decodeToString()
                    name == "ozel2.enc" -> kilitli2 = zip.readBytes().decodeToString()
                    name == "docs.json" -> docMap = runCatching { JSONObject(zip.readBytes().decodeToString()) }.getOrDefault(JSONObject())
                    name == "docs2.json" -> kim = runCatching { JSONObject(zip.readBytes().decodeToString()).getJSONArray("l") }.getOrDefault(JSONArray())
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
        if (prefs.isEmpty() || kitap) { if (sesler) File(tmp, "ses").copyRecursively(File(ctx.filesDir, "ses"), overwrite = true); tmp.deleteRecursively(); placeDocs(ctx, docMap, tmpDocs, kim, ekle); tmpDocs.deleteRecursively(); return true }
        // bu telefona ait olanlar geri yüklemede de yerinde kalır
        val kalan = listOf("yedekKlasor", "kurId", "ozelAnahtar", "docEski").associateWith { Db.flagStr(it) }.filter { it.value.isNotEmpty() }
        for ((name, o) in prefs) {
            if (name !in PREFS) continue
            val sp0 = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
            // yedekteki yazılar kilitliyse telefondakiler silinmez; kilit açılınca birleşir
            val yazi = if (kilitli != null || kilitli2 != null) sp0.all.filter { (k, v) -> v is String && Ozel.ozelMi(name, k) } else emptyMap()
            val ed = sp0.edit().clear(); for ((k, v) in yazi) ed.putString(k, v as String)
            for (k in o.keys()) {
                if (atla(k)) continue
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
            if (name == "sade") for ((k, v) in kalan) ed.putString("fs_$k", v)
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
        ctx.getSharedPreferences("sade", Context.MODE_PRIVATE).edit().putInt("fi_yedekSes", metaSes).commit()
        yolOnar(ctx)
        placeDocs(ctx, docMap, tmpDocs, kim, false)
        tmpDocs.deleteRecursively()
        // kilitli yazılar: aynı telefonda kendiliğinden, yeni telefonda parolayla açılır
        for (b in listOfNotNull(kilitli, kilitli2)) if (!Ozel.bekleyen(ctx)) { Ozel.beklet(ctx, b); Ozel.bekleyeniAc(ctx, null) }
        return true
    }

    /** PDF'ler: uygulamanın kendi klasörüne konur, bütün bağlantılar tek seferde yeni dosyalara çevrilir (eski telefonun izinleri burada geçmez) */
    private fun placeDocs(ctx: Context, docMap: JSONObject, tmpDocs: File, kim: JSONArray, ekle: Boolean) {
        if (docMap.length() == 0) return
        val dir = File(ctx.filesDir, "docs").apply { mkdirs() }; val sp = ctx.getSharedPreferences("sade", Context.MODE_PRIVATE)
        val once = runCatching { JSONObject(sp.getString("fs_docEski", null) ?: "{}") }.getOrDefault(JSONObject()); val var_ = docUris(ctx).toSet()
        val yeni = LinkedHashMap<String, String>(); val an = System.currentTimeMillis().toString(36); var no = 0
        for (old in docMap.keys()) {
            val src = File(tmpDocs, docMap.getString(old)); if (!src.exists()) continue
            // daha önce yerleşmiş ve hâlâ listede: ikinci kez eklenmez
            if (old !in var_) { val y = once.optString(old); if (y.isNotEmpty() && y in var_ && File(Uri.parse(y).path ?: "").exists()) continue }
            val dst = File(dir, "${an}_${no++}.pdf"); src.copyTo(dst, overwrite = true); yeni[old] = Uri.fromFile(dst).toString()
        }
        // listeden düşmüş kitaplar geri eklenir (açılmayan kitap eskiden listeden siliniyordu)
        if (ekle) { val a = runCatching { JSONArray(sp.getString("fs_readerBooks", null)?.ifEmpty { "[]" } ?: "[]") }.getOrDefault(JSONArray()); val ed = sp.edit(); val dolu = HashSet<String>(); var ad = 0
            val bil = HashMap<String, JSONObject>(); for (i in 0 until kim.length()) kim.getJSONObject(i).let { bil[it.optString("u")] = it }
            for (k in listOf("readerQuran", "readerMeal")) sp.getString("fs_kayip_$k", null)?.let { r -> runCatching { JSONObject(r) }.getOrNull()?.let { bil.putIfAbsent(it.optString("u"), JSONObject().put("u", it.optString("u")).put("k", "fs_$k").put("j", it)) } }
            for (old in yeni.keys) { if (old in var_) continue; val b = bil[old]; val k = b?.optString("k") ?: ""; val j = b?.optJSONObject("j")
                if (j != null && k in listOf("fs_readerQuran", "fs_readerMeal") && sp.getString(k, null).isNullOrEmpty() && dolu.add(k)) { ed.putString(k, j.toString()); ed.remove("fs_kayip_" + k.removePrefix("fs_")) }
                else a.put(j ?: JSONObject().put("u", old).put("n", "Kitap ${++ad}").put("p", 0).put("max", 0)) }
            ed.putString("fs_readerBooks", a.toString()); ed.commit() }
        cevir(ctx, yeni)
        for ((o, y) in yeni) once.put(o, y); sp.edit().putString("fs_docEski", once.toString()).commit()
        // artık hiçbir kaydın göstermediği eski kopyalar
        val hepsi = sp.all.values.filterIsInstance<String>().filter { "docs" in it }; dir.listFiles()?.forEach { f -> if (hepsi.none { f.name in it }) f.delete() }
    }
    /** Bağlantıları çevirir. Hepsi aynı anda: biri çevrilirken öteki eski hâline dönmesin, kısa adres uzunun içinde bulunmasın */
    private fun cevir(ctx: Context, yeni: Map<String, String>) {
        if (yeni.isEmpty()) return; val sp = ctx.getSharedPreferences("sade", Context.MODE_PRIVATE); val ed = sp.edit(); val tum = sp.all
        fun kac(s: String) = s.replace("/", "\\/")
        val es = HashMap<String, String>(); for ((o, y) in yeni) { es[o] = y; es[kac(o)] = kac(y) }
        val rx = Regex("(?:" + es.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")(?![\\w%.])")
        for (k in DOC_KEYS + tum.keys.filter { it.startsWith("fav") || it.startsWith("fs_fav") }) {
            // "fav…" ile başlayan sayı ayarları da var (favStyle): yalnız yazı olanlar
            val v = tum[k] as? String ?: continue; val r = rx.replace(v) { es[it.value]!!.toString() }; if (r != v) ed.putString(k, r) }
        ed.commit()
        // PDF'e kalemle yazılan notlar dosya adresine bağlıdır: yeni adrese taşınır
        val ink = ctx.getSharedPreferences("okuma_ink", Context.MODE_PRIVATE); val ie = ink.edit(); val iz = yeni.entries.associate { "${it.key.hashCode()}" to "${it.value.hashCode()}" }; val koy = HashMap<String, String>()
        for ((k, v) in ink.all) if (v is String && '_' in k) { val h = iz[k.substringBeforeLast('_')] ?: continue; ie.remove(k); koy[h + "_" + k.substringAfterLast('_')] = v }
        for ((k, v) in koy) ie.putString(k, v); ie.commit()
    }
    /** Yedek uygulamanın öteki sürümünden (deneme ya da Play) geldiyse içerideki kitapların klasör adı farklıdır */
    private fun yolOnar(ctx: Context) { val rx = Regex("^(file://)?/data/(?:user/\\d+|data)/[\\w.]+/files/(.+)$"); val m = LinkedHashMap<String, String>()
        for (u in docUris(ctx)) { val g = rx.find(u) ?: continue; val f = File(ctx.filesDir, g.groupValues[2]); val y = if (g.groupValues[1].isEmpty()) f.absolutePath else Uri.fromFile(f).toString(); if (y != u && f.exists()) m[u] = y }
        // daha önce bu telefona yerleşmiş kitap: yeni yedekteki eski adresi ona çevrilir
        val once = runCatching { JSONObject(Db.flagStr("docEski").ifEmpty { "{}" }) }.getOrDefault(JSONObject()); for (u in eksik(ctx)) once.optString(u).takeIf { it.isNotEmpty() && File(Uri.parse(it).path ?: "").exists() }?.let { m[u] = it }
        cevir(ctx, m) }

    /** Yedeğin kodu tarih ve saniyesiyle saatidir; kitaplar ve sesler de içindeyse sonunda "-tam" yazar */
    fun fileName(tam: Boolean = false): String = "SadeceTelefon-yedek-" + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date()) + (if (tam) "-tam" else "") + ".zip"

    /** İndirilenler/SadeceTelefon klasörüne yazar (Android 10+). Döndürür: dosya adı ya da null. */
    fun toDownloads(ctx: Context, withDocs: Boolean = false, temizlik: Boolean = true): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val tam = withDocs && kitapVar(ctx); val name = fileName(tam); val gec = File(ctx.cacheDir, "eskiKitap")
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val hazir = if (tam) eskiden(ctx, gec) else emptyMap(); cr.openOutputStream(uri)?.use { write(ctx, it, withDocs, hazir) } ?: throw IllegalStateException()
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            // önce yeni yedek baştan sona okunur; sağlam değilse eskilere dokunulmaz
            if (!saglam(ctx, uri)) throw IllegalStateException("yedek okunamadı")
            if (temizlik) temizle(ctx)
            Db.lastBackup = System.currentTimeMillis()
            if (tam) { Db.setFlagStr("booksSig", booksSig(ctx)); Db.setFlagStr("booksAt", "${System.currentTimeMillis()}"); runCatching { ayriKitapSil(ctx) } }
            name
        } catch (e: Exception) {
            runCatching { cr.delete(uri, null, null) }
            null
        } finally { gec.deleteRecursively() }
    }

    /** Göndermek için geçici kopya (önbellekte; bir öncekini siler). */
    fun toShare(ctx: Context, withDocs: Boolean): java.io.File? {
        val d = ShareProvider.dir(ctx)
        d.listFiles()?.forEach { it.delete() }
        val f = java.io.File(d, fileName(withDocs && kitapVar(ctx)))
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

    /** Yedeğin künyesi (meta.json): ne zaman, hangi kurulumdan, kaç günlük kayıtla. gun -1: eski sürümün yedeği, bilinmiyor */
    class Kunye(val at: Long, val kur: String, val gun: Int, val kitap: Boolean = false, val tam: Boolean = false)
    fun kunye(ctx: Context, uri: Uri): Kunye? = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { inp ->
            ZipInputStream(inp).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.name == "meta.json") {
                        val o = JSONObject(z.readBytes().decodeToString())
                        return@use if (o.optString("app") == "SadeceTelefon") Kunye(o.optLong("at"), o.optString("kur"), o.optInt("gun", -1), o.optString("kind") == "books", o.optBoolean("tam")) else null
                    }
                }
                null
            }
        }
    }.getOrNull()
    /** Yedeğin alındığı an; Sadece Telefon yedeği değilse null */
    fun metaAt(ctx: Context, uri: Uri): Long? = kunye(ctx, uri)?.at
    /** Dosya baştan sona okunabiliyor, ayarlar ve Ahiret Yolum kayıtları içinde ve bozuk değil */
    internal fun saglam(inp: InputStream): Boolean = runCatching {
        val var_ = HashSet<String>(); ZipInputStream(inp).use { z -> while (true) { val e = z.nextEntry ?: break
            if (e.name == "meta.json" || e.name.startsWith("prefs/")) { JSONObject(z.readBytes().decodeToString()); var_ += e.name } else { val b = ByteArray(16_384); while (z.read(b) >= 0) Unit } } }
        "meta.json" in var_ && "prefs/sade.json" in var_ && "prefs/yol.json" in var_
    }.getOrDefault(false)
    private fun saglam(ctx: Context, uri: Uri) = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { saglam(it) } }.getOrDefault(false)

    /** Dosya seçici İndirilenler/SadeceTelefon klasöründe açılsın */
    fun pickIntent(): android.content.Intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*").apply {
            if (Build.VERSION.SDK_INT >= 26) putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2F$FOLDER"))
        }

    // ---- telefondaki yedekler: bu kurulumunkiler MediaStore'dan, öncekiler kişinin gösterdiği klasörden
    class Eski(val uri: Uri, val ad: String, val boy: Long, val at: Long, val kur: String = "", val gun: Int = -1)
    private val AD = Regex("^SadeceTelefon-yedek-.*\\.zip$"); private val TAM = Regex("^SadeceTelefon-yedek-.*-tam.*\\.zip$"); private val KITAP = Regex("^SadeceTelefon-kitaplar.*\\.zip$")
    /**
     * Silinecekler. Kalanlar: en yeni [kalsin] GÜNÜN sonuncusu (aynı gün üç kez yedek almak önceki günleri silmez),
     * önceki kurulumların her birinden (en çok üç) sonuncusu ve kaydı belirgin biçimde daha dolu olan bir yedek.
     * Kitaplı (tam) yedeklerden bu kurulumun ve öncekinin sonuncusu; ondan iki kat büyük bir eskisi varsa o da.
     * Kitap dosyalarından en yenisi; ondan iki kat büyük bir eskisi varsa o da.
     */
    internal fun fazla(l: List<Eski>, kalsin: Int): List<Eski> {
        val y = l.filter { AD.matches(it.ad) }.sortedWith(compareByDescending<Eski> { it.ad.take(35) }.thenByDescending { it.at }); val tut = HashSet<Eski>()
        y.groupBy { it.kur }.values.forEachIndexed { i, g -> if (i <= 3) g.distinctBy { it.ad.drop(20).take(10) }.take(if (i == 0) kalsin.coerceAtLeast(1) else 1).let { tut += it }
            val dolu = g.maxByOrNull { it.gun }; if (dolu != null && dolu.gun >= 0 && dolu.gun > g[0].gun * 1.2 + 3) tut += dolu
            // eski sürümün yedeğinde gün sayısı yazmaz: belirgin büyük olanı sakla
            g.filter { it.gun < 0 }.maxByOrNull { it.boy }?.takeIf { it.boy > g[0].boy * 1.3 }?.let { tut += it } }
        y.filter { TAM.matches(it.ad) }.let { tm -> tm.groupBy { it.kur }.values.take(2).forEach { g -> tut += g[0]; g.maxByOrNull { it.boy }?.takeIf { it.boy > g[0].boy * 2 }?.let { tut += it } } }
        val k = l.filter { KITAP.matches(it.ad) }.sortedByDescending { it.at }; k.firstOrNull()?.let { ilk -> tut += ilk; k.maxByOrNull { it.boy }?.takeIf { it.boy > ilk.boy * 2 }?.let { tut += it } }
        return (y + k).filter { it !in tut }
    }
    fun klasorIntent(): android.content.Intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
        if (Build.VERSION.SDK_INT >= 26) putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2F$FOLDER")) }
    private fun tani(ctx: Context, u: Uri, ad: String, boy: Long, at: Long): Eski = if (AD.matches(ad)) kunye(ctx, u).let { Eski(u, ad, boy, it?.at ?: at, it?.kur ?: "", it?.gun ?: -1) } else Eski(u, ad, boy, at)
    /** Seçilen klasördekiler; seçilmemişse ya da ulaşılamıyorsa hata verir */
    fun klasordekiler(ctx: Context, klasor: String = Db.flagStr("yedekKlasor")): List<Eski> {
        val dc = android.provider.DocumentsContract::class.java; val agac = Uri.parse(klasor.ifEmpty { throw IllegalStateException(dc.name) }); val l = ArrayList<Eski>()
        val cocuk = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(agac, android.provider.DocumentsContract.getTreeDocumentId(agac))
        ctx.contentResolver.query(cocuk, arrayOf("document_id", "_display_name", "_size", "last_modified"), null, null, null)!!.use { q -> while (q.moveToNext()) { val ad = q.getString(1) ?: continue; if (AD.matches(ad) || KITAP.matches(ad)) l += tani(ctx, android.provider.DocumentsContract.buildDocumentUriUsingTree(agac, q.getString(0)), ad, q.getLong(2), q.getLong(3)) } }
        return l
    }
    /** Bu kurulumun yazdıkları (izin gerekmez) */
    fun benimkiler(ctx: Context): List<Eski> { if (Build.VERSION.SDK_INT < 29) return emptyList(); val l = ArrayList<Eski>()
        runCatching { ctx.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("%$FOLDER%", "SadeceTelefon-yedek-%"), null)?.use { c -> while (c.moveToNext()) l += tani(ctx, android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), c.getString(1) ?: continue, c.getLong(2), c.getLong(3) * 1000) } }
        return l }
    /** Telefondaki bütün yedekler, yeniden eskiye; aynı dosya iki yoldan görünüyorsa bir kez */
    fun hepsi(ctx: Context): List<Eski> = (benimkiler(ctx) + (if (Db.flagStr("yedekKlasor").isEmpty()) emptyList() else runCatching { klasordekiler(ctx) }.getOrDefault(emptyList()))).filter { AD.matches(it.ad) }.distinctBy { it.ad }.sortedByDescending { it.at }
    fun satir(e: Eski): String = SimpleDateFormat("d MMMM · HH:mm", Dil.yerel).format(Date(e.at)) + (if (TAM.matches(e.ad)) " · kitaplar ve sesler dahil" else "") + (if (e.gun >= 0) " · ${e.gun} gün kayıt" else "") + (if (e.kur.isEmpty()) "" else if (e.kur == Db.flagStr("kurId")) " · bu kurulum" else " · önceki kurulum")
    // kitaplar eksikken kitap yedeği silinmez
    fun fazlalar(ctx: Context): List<Eski> = fazla(klasordekiler(ctx), kac).let { l -> if (eksik(ctx).isEmpty()) l else l.filter { AD.matches(it.ad) } }
    fun sil(ctx: Context, l: List<Eski>): Int = l.count { runCatching { if (android.provider.DocumentsContract.isDocumentUri(ctx, it.uri)) android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, it.uri) else ctx.contentResolver.delete(it.uri, null, null) > 0 }.getOrDefault(false) }
    fun temizle(ctx: Context) { runCatching { sil(ctx, fazla(benimkiler(ctx), kac)) }; if (Db.flagStr("yedekKlasor").isNotEmpty()) runCatching { sil(ctx, fazlalar(ctx)) } }

    /** Günde bir kez, arka planda. */
    fun autoIfDue(ctx: Context) {
        if (!Db.autoBackup || Build.VERSION.SDK_INT < 29) return
        if (System.currentTimeMillis() - Db.lastBackup < 20 * 3_600_000L) return
        // yeni kurulmuş, içi boş uygulama yedek almaz: "en yeni yedek" diye boş dosya öne geçmesin
        if (!Db.flag("setupDone") && gunSay(ctx) == 0) return
        val app = ctx.applicationContext
        Thread {
            // kitap ve ses haftada bir ya da listesi değişince aynı yedeğin içine girer; yer yetmezse günlük yedek yine alınır
            val ad = if (tamGerek(app)) runCatching { toDownloads(app, withDocs = true) }.getOrNull() else null
            if (ad == null) runCatching { toDownloads(app) }
        }.start()
    }

    // ---------------------------------------------------------------- kitaplar ve sesler: haftalık tam yedek

    /** Eski sürümün ayrı kitap dosyası */
    const val BOOKS_NAME = "SadeceTelefon-kitaplar.zip"
    /** Kitap listesinin imzası: kitap eklenip çıkarılınca değişir */
    private fun booksSig(ctx: Context): String = (docUris(ctx).sorted() + Sesler.list(ctx).map { "${it.name}:${it.length()}" }).joinToString("|").hashCode().toString()
    internal fun tamGerek(ctx: Context, now: Long = System.currentTimeMillis()): Boolean = kitapVar(ctx) && (booksSig(ctx) != Db.flagStr("booksSig") || now - (Db.flagStr("booksAt").toLongOrNull() ?: 0L) > 7 * 86_400_000L)
    /** Ayrı kitap dosyası, içindeki her şey bu telefonda ve tam yedekte varsa silinir; biri bile eksikse durur */
    private fun ayriKitapSil(ctx: Context) { if (Build.VERSION.SDK_INT < 29 || eksik(ctx).isNotEmpty()) return; val cr = ctx.contentResolver
        val bilinen = docUris(ctx).toSet() + runCatching { JSONObject(Db.flagStr("docEski").ifEmpty { "{}" }).keys().asSequence().toSet() }.getOrDefault(emptySet()); val ses = Sesler.list(ctx).map { it.name }.toSet()
        for (e in kitapDosyalari(ctx)) if (KITAP.matches(e.ad)) { var hepsi = true
            cr.openInputStream(e.uri)!!.use { inp -> ZipInputStream(inp).use { z -> while (true) { val x = z.nextEntry ?: break; if (x.name == "docs.json") { if (JSONObject(z.readBytes().decodeToString()).keys().asSequence().any { it !in bilinen }) hepsi = false } else if (x.name.startsWith("files/ses/") && x.name.removePrefix("files/ses/") !in ses) hepsi = false } } }
            if (hepsi) sil(ctx, listOf(e)) } }

    fun booksText(): String? = Db.flagStr("booksAt").toLongOrNull()?.let { "Kitaplar en son: " + SimpleDateFormat("d MMM HH:mm", Dil.yerel).format(Date(it)) }

    fun lastText(): String {
        val t = Db.lastBackup
        if (t == 0L) return "Henüz yedek yok"
        return "Son yedek: " + SimpleDateFormat("d MMM HH:mm", Dil.yerel).format(Date(t))
    }
}

/**
 * Yedeği sor ve yükle: tarihi gösterir ("14 Aralık 2026 · 21:30 yedeği yüklensin mi?"), onaylanırsa yükler ve uygulamayı yeniden başlatır.
 * Ayarlar › Yedekleme ve ilk kurulum aynı akışı kullanır.
 */
fun android.app.Activity.restoreBackup(uri: Uri, kitap: Boolean = false) {
    Thread {
        val kn = Backup.kunye(applicationContext, uri); val at = kn?.at; val yalniz = kitap || kn?.kitap == true
        runOnUiThread {
            if (at == null) {
                Pencere(this).setTitle("Bu dosya yüklenemez")
                    .setMessage("Bu bir Sadece Telefon yedeği değil. Yedek dosyalarının adı \"SadeceTelefon-yedek-tarih.zip\" diye başlar; İndirilenler › SadeceTelefon klasöründe durur.")
                    .setPositiveButton("Tamam", null).show()
                return@runOnUiThread
            }
            val date = if (at > 0) SimpleDateFormat("d MMMM yyyy · HH:mm", Dil.yerel).format(Date(at)) else "tarihi bilinmeyen"
            Pencere(this)
                .setTitle(if (yalniz) "Kitap ve ses yedeği bulundu" else "Yedek bulundu")
                .setMessage(if (yalniz) "Kitapların, notların ve seslerin yerine konsun mu? Ayarlarına dokunulmaz. Uygulama yeniden başlar." else "$date yedeği yüklensin mi?" + (if (kn.gun >= 0) "\nİçinde ${kn.gun} günlük Ahiret Yolum kaydı var." else "") + (if (kn.tam) "\nKitapların ve seslerin de içinde." else "") + "\n\nAyarlar, tema, görevler, Ahiret Yolum kayıtları ve ezberler geri gelir; şimdikilerin yerine geçer. Önce şu anki hâlinin de yedeği alınır. Uygulama yeniden başlar.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Yükle") { _, _ ->
                    toast("Yükleniyor…")
                    Thread {
                        var err: Throwable? = null
                        // vazgeçmek mümkün olsun: şimdiki hâl de yedeklenir (seçilen dosya silinmesin diye temizlik yapılmaz)
                        if (!yalniz && Backup.gunSay(applicationContext) > 0) runCatching { Backup.toDownloads(applicationContext, temizlik = false) }
                        val ok = runCatching { contentResolver.openInputStream(uri)?.use { Backup.restore(applicationContext, it, yalniz) } ?: false }
                            .onFailure { err = it }.getOrDefault(false)
                        // kitaplar ve sesler ayrı dosyada: bulunursa kendiliğinden gelir, bulunmazsa açılışta sorulur
                        if (ok) { val tam = runCatching { Backup.kitaplariTamamla(applicationContext) }.getOrDefault(true); Db.setFlagStr("kitapBekle", if (tam) "" else "1") }
                        runOnUiThread {
                            if (!ok) {
                                Pencere(this).setTitle("Geri yüklenemedi")
                                    .setMessage(err?.let { "Yedek okunurken hata oldu:\n${it.javaClass.simpleName}: ${it.message ?: ""}" } ?: (Backup.lastError ?: "Dosya açılamadı."))
                                    .setPositiveButton("Tamam", null).show()
                                return@runOnUiThread
                            }
                            val bitir = {
                            toast("Geri yüklendi, yeniden başlıyor…")
                            startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
                            android.os.Handler(mainLooper).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 600); Unit }
                            if (Ozel.bekleyen(this)) ozelParolaSor { bitir() } else bitir()
                        }
                    }.start()
                }.show()
        }
    }.start()
}

/** Yedekteki kilitli yazılar için parola; "Sonra" denirse parça silinmez, Yedekleme sayfasından açılır */
fun android.app.Activity.ozelParolaSor(sonra: () -> Unit) {
    val et = styleField(android.widget.EditText(this)).apply { inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD; hint = Dil.c("Parola") }
    Pencere(this).setTitle("Özel yazıların kilitli").setMessage("Bu yedekteki yazdıkların, dua defterin ve hedeflerin parolanla kilitlenmiş. Geri kalan her şey yüklendi.").setView(fieldBox(et)).setCancelable(false)
        .setNegativeButton("Sonra") { _, _ -> sonra() }.setPositiveButton("Aç") { _, _ -> val p = et.text.toString()
            Thread { val ok = Ozel.bekleyeniAc(applicationContext, p); runOnUiThread { if (isFinishing) return@runOnUiThread; if (ok) { toast("Yazıların açıldı"); sonra() } else { toast("Parola yanlış"); ozelParolaSor(sonra) } } }.start() }.show()
}

/** Kitap yedeğini seçtirir. Dosyayı açmak ya da çıkarmak gerekmez; uygulama kendisi açar */
fun android.app.Activity.kitapYedegiSec() = startActivity(android.content.Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "backup").putExtra(SettingsActivity.KITAP, true))
fun android.app.Activity.kitapBekleyen() { if (Db.flagStr("kitapBekle") != "1") return; Db.setFlagStr("kitapBekle", "")
    Pencere(this).setTitle("Kitapların ve seslerin bu yedekte yok").setMessage("Ayarların geldi. PDF'lerin ve eklediğin sesler, adı \"-tam\" ile biten haftalık yedektedir (eski sürümde ${Backup.BOOKS_NAME}). İndirilenler › SadeceTelefon klasöründen onu seç; ayarlarına dokunmaz, yalnız kitapları ve sesleri alır.")
        .setNegativeButton("Sonra", null).setPositiveButton("Dosyayı seç") { _, _ -> kitapYedegiSec() }.show() }
