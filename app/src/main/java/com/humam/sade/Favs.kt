package com.humam.sade

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Favoriler: ayet, hadis, söz ve notlar. Yazı olarak (söz kartından) ya da PDF'ten kesilmiş resim olarak.
 * Resimler uygulama klasöründe (fav/), liste tek bir kayıtta durur.
 */
object Favs {
    /**
     * Kategori. Adı değişir, sırası değişir, silinir, yenisi eklenir. book: kitabın adresi;
     * kitaptan ilk favori alınınca o kitabın bölümü kendiliğinden açılır.
     */
    class Kind(val key: String, var name: String, val book: String = "")
    private val DEFAULT = listOf("ayet" to "Ayetler", "hadis" to "Hadisler", "soz" to "Sözler", "not" to "Notlar")

    fun kinds(): MutableList<Kind> {
        val a = runCatching { JSONArray(Db.flagStr("favKinds")) }.getOrNull() ?: return DEFAULT.map { Kind(it.first, it.second) }.toMutableList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { Kind(it.getString("k"), it.optString("n"), it.optString("b")) }.toMutableList()
    }
    fun saveKinds(l: List<Kind>) = Db.setFlagStr("favKinds", JSONArray().apply { l.forEach { put(JSONObject().put("k", it.key).put("n", it.name).put("b", it.book)) } }.toString())
    fun kindName(k: String): String = kinds().firstOrNull { it.key == k }?.name ?: "Notlar"

    fun addKind(name: String, book: String = ""): Kind {
        val l = kinds(); val k = Kind("k${Goals.newId()}", name.trim(), book)
        saveKinds(l + k); return k
    }
    /** Kitabın bölümü; yoksa açılır */
    fun bookKind(doc: String, title: String): Kind = kinds().firstOrNull { it.book.isNotEmpty() && it.book == doc } ?: addKind(title.ifBlank { "Kitap" }, doc)

    /** Kategoriyi siler; içindekiler verilen kategoriye geçer */
    fun removeKind(key: String, to: String) {
        val l = all(); l.filter { it.kind == key }.forEach { it.kind = to }; save(l)
        saveKinds(kinds().filter { it.key != key })
    }

    /** Silinmiş hazır kategoriye yeni favori gelirse kategori geri açılır */
    private fun ensure(k: String) { val l = kinds(); if (l.none { it.key == k }) DEFAULT.firstOrNull { it.first == k }?.let { saveKinds(l + Kind(it.first, it.second)) } }

    class Fav(val id: Long, var kind: String, var text: String, val src: String, val img: String, var note: String,
              val doc: String, val page: Int, val at: Long)

    fun dir(ctx: Context) = File(ctx.filesDir, "fav").apply { mkdirs() }

    fun all(): MutableList<Fav> {
        val a = runCatching { JSONArray(Db.flagStr("favs").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Fav(it.getLong("id"), it.optString("k", "not"), it.optString("t"), it.optString("s"), it.optString("i"), it.optString("n"),
                it.optString("d"), it.optInt("p", -1), it.optLong("at"))
        }.toMutableList()
    }

    fun save(l: List<Fav>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("k", it.kind).put("t", it.text).put("s", it.src).put("i", it.img)
            .put("n", it.note).put("d", it.doc).put("p", it.page).put("at", it.at)) }
        Db.setFlagStr("favs", a.toString())
    }

    /** Kaynağa bakıp tür tahmini: sure adı/numarası → ayet; hadis kitapları → hadis */
    fun guessKind(src: String): String {
        val s = src.lowercase(java.util.Locale("tr"))
        val hadis = listOf("buhârî", "buhari", "müslim", "tirmizî", "tirmizi", "ebû dâvûd", "nesâî", "ibn mâce", "ahmed", "riyâz", "muvatta")
        return when {
            hadis.any { it in s } -> "hadis"
            Regex("\\d+\\s*/\\s*\\d+").containsMatchIn(s) || Regex("\\d+:\\d+").containsMatchIn(s) -> "ayet"
            else -> "soz"
        }
    }

    fun addText(kind: String, text: String, src: String) {
        val l = all()
        if (l.any { it.text == text }) return
        ensure(kind)
        l.add(0, Fav(System.currentTimeMillis(), kind, text, src, "", "", "", -1, System.currentTimeMillis()))
        save(l)
    }

    /** Kitaptan seçilen yazı: o kitabın bölümüne. page: PDF'te sayfa, EPUB'da bölüm (0'dan). Aynı yazı varsa onun kimliği döner. */
    fun addBook(text: String, doc: String, title: String, where: String, page: Int): Long {
        val l = all(); val t = text.trim()
        l.firstOrNull { it.text == t && it.doc == doc }?.let { return it.id }
        val k = if (doc == "kuran") { ensure("ayet"); "ayet" } else bookKind(doc, title).key
        val id = maxOf(System.currentTimeMillis(), (l.maxOfOrNull { it.id } ?: 0L) + 1)
        l.add(0, Fav(id, k, t, "$title · $where", "", "", doc, page, id))
        save(l); return id
    }

    /** Eski "Alıntılarım" listesi favorilere taşınır (bir kez); her alıntı kendi kitabının bölümüne girer */
    fun migrateQuotes() {
        val q = runCatching { JSONArray(Db.flagStr("alintilar")) }.getOrNull() ?: return
        val books = runCatching { JSONArray(Db.flagStr("readerBooks")) }.getOrNull()
        for (i in 0 until q.length()) {
            val o = q.getJSONObject(i); val b = o.optString("b")
            val doc = books?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("n") == b }?.optString("u") } ?: "eski:$b"
            addBook(o.optString("t"), doc, b, o.optString("c"), (o.optString("c").filter { it.isDigit() }.toIntOrNull() ?: 0) - 1)
        }
        Db.setFlagStr("alintilar", "")
    }

    fun byId(id: Long) = all().firstOrNull { it.id == id }

    fun addImage(ctx: Context, kind: String, bmp: Bitmap, src: String, note: String, doc: String, page: Int): Long {
        ensure(kind)
        val id = System.currentTimeMillis()
        val name = "$id.png"
        runCatching { File(dir(ctx), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val l = all()
        l.add(0, Fav(id, kind, "", src, name, note, doc, page, id))
        save(l)
        return id
    }

    fun remove(ctx: Context, id: Long) {
        val l = all()
        l.firstOrNull { it.id == id }?.let { f -> if (f.img.isNotEmpty()) runCatching { File(dir(ctx), f.img).delete() } }
        save(l.filter { it.id != id })
    }

    fun update(f: Fav) { val l = all(); val i = l.indexOfFirst { it.id == f.id }; if (i >= 0) { l[i] = f; save(l) } }
}

/** Kategori seç (en altta yeni kategori) */
fun android.app.Activity.pickKind(title: String, done: (String) -> Unit) {
    val l = Favs.kinds()
    choose(title, l.map { (if (it.book.isNotEmpty()) "▤  " else "") + it.name } + "+ Yeni kategori") { w ->
        if (w < l.size) done(l[w].key) else ask("Kategori adı", "") { n -> if (n.isNotBlank()) done(Favs.addKind(n).key) }
    }
}

/** İlk favori eklenince bir kez: ana ekrandaki söz kartında favoriler de çıksın mı? */
fun android.app.Activity.offerFavOnHome() {
    if (Db.flag("favHomeAsked") || Db.flagInt("quoteSrc") != 0) return
    Db.setFlag("favHomeAsked", true)
    choose("Favorilerin ana ekrandaki kartta da çıksın mı?\nAna ekrandaki karta uzun basarak sonra değiştirebilirsin.", listOf("Evet, favorilerim + seçki karışık", "Sadece favorilerim", "Hayır, şimdilik kalsın")) { k ->
        if (k < 2) Db.setFlagInt("quoteSrc", if (k == 0) 2 else 1)
    }
}
