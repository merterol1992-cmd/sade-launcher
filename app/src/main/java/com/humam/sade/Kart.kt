package com.humam.sade

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tekrar kartları (aralıklı tekrar). Desteler ve kartlar telefonda kalır (İnternet yok).
 * Zamanlama SM-2'nin sadeleştirilmiş hâli: iyi bilinen kart giderek seyrek gelir, unutulan yarın tekrar gelir.
 * Günler Yol.dayNo() ile sayılır (yerel takvim günü).
 */
object Kart {
    class Card(val id: Long, var f: String, var b: String, var due: Int = 0, var iv: Int = 0, var ef: Float = 2.5f, var reps: Int = 0, var lapses: Int = 0) {
        val isNew get() = reps == 0
        fun json() = JSONObject().put("id", id).put("f", f).put("b", b).put("d", due).put("i", iv).put("e", ef.toDouble()).put("r", reps).put("l", lapses)
    }
    class Deck(val id: Long, var name: String, val cards: MutableList<Card> = mutableListOf(), var src: String = "") {
        fun json() = JSONObject().put("id", id).put("n", name).put("s", src).put("c", JSONArray().apply { cards.forEach { put(it.json()) } })
    }

    /** Puan: 0 tekrar (bilemedim), 1 zor, 2 iyi, 3 kolay */
    val GRADES = arrayOf("Bilemedim", "Zor", "İyi", "Kolay")

    private var sp: SharedPreferences? = null
    val decks = mutableListOf<Deck>()
    private var loaded = false

    fun init(ctx: Context) {
        if (loaded) return
        sp = ctx.applicationContext.getSharedPreferences("kartlar", Context.MODE_PRIVATE)
        decks.clear()
        runCatching {
            val a = JSONArray(sp!!.getString("decks", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val cs = o.optJSONArray("c") ?: JSONArray()
                decks += Deck(o.getLong("id"), o.optString("n"), (0 until cs.length()).map { k ->
                    val c = cs.getJSONObject(k)
                    Card(c.getLong("id"), c.optString("f"), c.optString("b"), c.optInt("d"), c.optInt("i"), c.optDouble("e", 2.5).toFloat(), c.optInt("r"), c.optInt("l"))
                }.toMutableList(), o.optString("s"))
            }
        }
        loaded = true
    }

    fun save() { sp?.edit()?.putString("decks", JSONArray().apply { decks.forEach { put(it.json()) } }.toString())?.apply() }

    /** Testler için: belleği sıfırla */
    internal fun resetForTest() { decks.clear(); loaded = true }

    fun on(): Boolean = Db.flag("featKart", true)
    fun today(): Int = Yol.dayNo()

    /** Günde en çok kaç yeni kart (Ayarlar › Okuma ve öğrenme › Gelişmiş) */
    val newPerDay get() = Db.flagInt("kartNew").takeIf { it in 1..100 } ?: 10

    /** Bugün başlanan yeni kart sayısı */
    private fun newToday(): Int = Db.logDay(Db.today()).optInt("kartYeni")

    /** Bugünün tekrar listesi: vakti gelenler + günlük yeni kart payı */
    fun dueCards(deck: Deck? = null): List<Pair<Deck, Card>> {
        val t = today()
        val src = if (deck != null) listOf(deck) else decks
        val due = src.flatMap { d -> d.cards.filter { !it.isNew && it.due <= t }.map { d to it } }.sortedBy { it.second.due }
        val room = (newPerDay - newToday()).coerceAtLeast(0)
        val fresh = src.flatMap { d -> d.cards.filter { it.isNew }.map { d to it } }.take(room)
        return due + fresh
    }

    fun dueCount(): Int = if (!on()) 0 else dueCards().size

    /**
     * Cevap: kartın bir sonraki tekrar günü. Bilemedim: aynı oturumda tekrar gelir, ertesi gün yine.
     * Dönüş: kart bu oturumda tekrar gösterilmeli mi
     */
    fun answer(c: Card, g: Int): Boolean {
        val t = today()
        if (c.isNew) Db.logInc("kartYeni")
        Db.logInc("kart")
        when (g) {
            0 -> { c.lapses++; c.iv = 0; c.ef = (c.ef - 0.2f).coerceAtLeast(1.3f); c.reps = maxOf(1, c.reps); c.due = t; save(); return true }
            1 -> { c.ef = (c.ef - 0.15f).coerceAtLeast(1.3f); c.iv = maxOf(1, Math.round(c.iv * 1.2f)) }
            2 -> c.iv = when (c.reps) { 0 -> 1; 1 -> 3; else -> maxOf(c.iv + 1, Math.round(c.iv * c.ef)) }
            else -> { c.ef = (c.ef + 0.15f).coerceAtMost(3f); c.iv = when (c.reps) { 0 -> 3; 1 -> 6; else -> maxOf(c.iv + 2, Math.round(c.iv * c.ef * 1.3f)) } }
        }
        c.iv = c.iv.coerceAtMost(365)
        c.reps++
        c.due = t + c.iv
        save()
        return false
    }

    /** Bir sonraki aralığın kısa yazısı (düğmelerin altında): "1 gün", "6 gün" */
    fun preview(c: Card, g: Int): String {
        val copy = Card(c.id, c.f, c.b, c.due, c.iv, c.ef, c.reps, c.lapses)
        if (g == 0) return "şimdi"
        val t = today()
        val ef0 = copy.ef
        when (g) {
            1 -> copy.iv = maxOf(1, Math.round(copy.iv * 1.2f))
            2 -> copy.iv = when (copy.reps) { 0 -> 1; 1 -> 3; else -> maxOf(copy.iv + 1, Math.round(copy.iv * ef0)) }
            else -> copy.iv = when (copy.reps) { 0 -> 3; 1 -> 6; else -> maxOf(copy.iv + 2, Math.round(copy.iv * (ef0 + 0.15f).coerceAtMost(3f) * 1.3f)) }
        }
        val d = copy.iv.coerceAtMost(365)
        if (t < 0) return ""
        return when { d < 30 -> "$d gün"; d < 365 -> "${d / 30} ay"; else -> "1 yıl" }
    }

    fun newDeck(name: String, src: String = ""): Deck = Deck(Goals.newId(), name, src = src).also { decks += it; save() }

    fun addCard(d: Deck, f: String, b: String) { d.cards += Card(Goals.newId() + d.cards.size, f.trim(), b.trim()); save() }

    // ---------------------------------------------------------------- hazır desteler

    /** Uygulamadaki içerikten deste: Kur'an'dan Arapça ifadeler, hadisler */
    val READY = listOf("arapca" to "Kur'an'dan Arapça (50 ifade)", "hadis" to "Hadisler (77)", "bennaa" to "On Tavsiye (10)")

    fun hasReady(key: String) = decks.any { it.src == key }

    fun addReady(key: String): Deck? {
        if (hasReady(key)) return null
        val d = Deck(Goals.newId(), READY.first { it.first == key }.second.substringBefore(" ("), src = key)
        var n = 0L
        fun add(f: String, b: String) { d.cards += Card(d.id + (n++), f, b) }
        when (key) {
            "arapca" -> Yol.ARABIC.forEach { add(it.ar, "${it.okunus}\n\n${it.anlam}\n— ${it.yer}") }
            "hadis" -> Icerik.AHIRET_HADIS.forEach { (t, s) -> add(t.substringBefore(":").takeIf { it.length in 12..70 && t.contains(":") }?.let { "$it: …" } ?: t.take(70).substringBeforeLast(' ') + " …", "$t\n— $s") }
            else -> Yol.BENNA.forEachIndexed { i, t -> add("On Tavsiye ${i + 1}", "$t\n— ${Yol.BENNA_SRC}") }
        }
        decks += d; save()
        return d
    }

    /** Arapça ifade kartında ön yüz sağdan sola yazılır */
    fun isArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }
}
