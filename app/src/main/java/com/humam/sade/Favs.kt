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
    val KINDS = linkedMapOf("ayet" to "Ayetler", "hadis" to "Hadisler", "soz" to "Sözler", "not" to "Notlar")

    class Fav(val id: Long, var kind: String, val text: String, val src: String, val img: String, var note: String,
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
        l.add(0, Fav(System.currentTimeMillis(), kind, text, src, "", "", "", -1, System.currentTimeMillis()))
        save(l)
    }

    fun addImage(ctx: Context, kind: String, bmp: Bitmap, src: String, note: String, doc: String, page: Int): Long {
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

/** İlk favori eklenince bir kez: ana ekrandaki söz kartında favoriler de çıksın mı? */
fun android.app.Activity.offerFavOnHome() {
    if (Db.flag("favHomeAsked") || Db.flagInt("quoteSrc") != 0) return
    Db.setFlag("favHomeAsked", true)
    choose("Favorilerin ana ekrandaki kartta da çıksın mı?\nAna ekrandaki karta uzun basarak sonra değiştirebilirsin.", listOf("Evet, favorilerim + seçki karışık", "Sadece favorilerim", "Hayır, şimdilik kalsın")) { k ->
        if (k < 2) Db.setFlagInt("quoteSrc", if (k == 0) 2 else 1)
    }
}
