package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Ahiret Yolu'ndan Bugün listesine alınan işler.
 * Her iş: kilitsiz / gün boyu / bir saate kadar. Kilitliyken iş bitmeden dikkat dağıtıcılar açılmaz.
 * Tamamlanma Ahiret Yolu kaydından kendiliğinden okunur; ölçülemeyen ya da başka yerde yapılan iş
 * 30 sn bekleyerek elle tamamlanır. "Her gün" işaretli işler ertesi gün kendiliğinden gelir.
 */
object YolBugun {
    const val NONE = 0; const val ALL_DAY = 1; const val UNTIL = 2

    class Pick(val k: String, var lock: Int, var until: Int, var rep: Boolean)

    /** Seçilebilecek işler: anahtar → ad */
    fun choices(): List<Pair<String, String>> = buildList {
        if (Yol.on("namaz")) add("sabah" to "Sabah namazı")
        if (Yol.on("kuran")) add("kuran" to "Kur'an · ${Yol.kuranGoal} sayfa")
        if (Yol.on("meal")) add("meal" to "Meal · ${Yol.mealGoal} sayfa")
        add("dua" to "Dua")
        if (Yol.on("zikir")) add("zikir" to "Zikirler")
        if (Yol.on("hadis")) add("hadis" to "Günün hadisi")
        if (Yol.on("kitap")) add("kitap" to "Kitap · ${Yol.kitapGoal} sayfa")
        if (Yol.on("arapca")) add("arapca" to "Günün Arapçası")
        if (Yol.on("ezber")) add("ezber" to "Ezber tekrarı")
        if (Yol.on("namaz")) add("namaz" to "Beş vakit namaz")
    }

    fun name(k: String): String = choices().firstOrNull { it.first == k }?.second ?: when (k) {
        "kuran" -> "Kur'an"; "meal" -> "Meal"; "sabah" -> "Sabah namazı"; "namaz" -> "Beş vakit namaz"; else -> k
    }

    fun pickable(k: String) = choices().any { it.first == k }

    // ---------------------------------------------------------------- kayıt

    fun picks(): List<Pick> {
        val raw = Yol.text("ybPicks")
        if (raw.isEmpty()) return emptyList()
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val list = mutableListOf<Pick>()
        val a = o.optJSONArray("i") ?: JSONArray()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { list += Pick(it.optString("k"), it.optInt("l", ALL_DAY), it.optInt("u", 600), it.optBoolean("r")) }
        if (o.optString("d") != Yol.dayKey()) {
            // dünün kilitli işleri: tutturulan / kaçırılan (haftalık değerlendirme için)
            val prev = o.optString("d")
            val locked = list.filter { it.lock != NONE }
            if (prev.isNotEmpty() && locked.isNotEmpty()) {
                val miss = locked.count { !doneOn(it.k, prev) }
                if (miss > 0) Db.logAdd("ybMiss", miss)
                if (locked.size - miss > 0) Db.logAdd("ybOk", locked.size - miss)
            }
            // yeni gün: yalnızca her gün tekrarlananlar kalır
            val keep = list.filter { it.rep }
            save(keep)
            return keep
        }
        return list
    }

    fun save(list: List<Pick>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("k", it.k).put("l", it.lock).put("u", it.until).put("r", it.rep)) }
        Yol.setText("ybPicks", JSONObject().put("d", Yol.dayKey()).put("i", a).toString())
    }

    fun add(p: Pick) { save(picks().filter { it.k != p.k } + p) }
    fun remove(k: String) { save(picks().filter { it.k != k }) }
    fun update(k: String, f: (Pick) -> Unit) { save(picks().onEach { if (it.k == k) f(it) }) }

    private fun manualKey(day: String = Yol.dayKey()) = "ybMan_$day"
    fun setManual(k: String) {
        Db.logInc("ybMan")
        Yol.setText(manualKey(), (Yol.text(manualKey()).split(',').filter { it.isNotEmpty() } + k).distinct().joinToString(","))
    }

    fun done(k: String): Boolean = doneOn(k, Yol.dayKey())

    /** Ahiret Yolu kaydında yapılmış mı? */
    private fun doneOn(k: String, day: String): Boolean {
        if (k in Yol.text(manualKey(day)).split(',')) return true
        val o = Yol.day(day)
        return when (k) {
            "sabah" -> o.optBoolean("f0") || o.optBoolean("m0")
            "namaz", "sunnet", "kuran" -> Yol.met(k, o) != false      // mazeretli günde kilit tutmaz
            "dua" -> o.optBoolean("dua")
            else -> Yol.met(k, o) == true
        }
    }

    private fun nowMin(): Int { val c = Calendar.getInstance(); return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) }

    fun lockActive(p: Pick): Boolean = when (p.lock) { ALL_DAY -> true; UNTIL -> nowMin() < p.until; else -> false }

    /** Kilidi tutan, bitmemiş işler */
    fun openLocks(ctx: Context): List<Pick> {
        if (!Db.featYol) return emptyList()
        Yol.init(ctx)
        return picks().filter { lockActive(it) && !done(it.k) }
    }

    fun lockText(p: Pick): String = when (p.lock) {
        ALL_DAY -> "kilit: gün boyu"
        UNTIL -> "kilit: ${PrayerTimes.hhmm(p.until)}'e kadar"
        else -> "kilitsiz"
    } + if (p.rep) " · her gün" else ""

    // ---------------------------------------------------------------- seçim akışı

    /** Bugüne Ahiret Yolu'ndan iş seç. only: tek bir iş için (Ahiret Yolu'nda uzun basınca) */
    fun pickFlow(a: Activity, only: String? = null, done: () -> Unit) {
        Yol.init(a)
        if (only != null) { askLock(a, listOf(only), 0, done); return }
        val ch = choices()
        val cur = picks().map { it.k }.toSet()
        val checked = BooleanArray(ch.size) { ch[it].first in cur }
        AlertDialog.Builder(a, Look.dialogTheme)
            .setTitle("Ahiret Yolu'ndan bugüne")
            .setMultiChoiceItems(ch.map { it.second }.toTypedArray(), checked) { _, i, v -> checked[i] = v }
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Devam") { _, _ ->
                val sel = ch.indices.filter { checked[it] }.map { ch[it].first }
                // çıkarılanlar: kilitli ve bitmemişse beklemeli
                val removed = cur - sel.toSet()
                val lockedRemoved = picks().filter { it.k in removed && lockActive(it) && !done(it.k) }
                val go = {
                    removed.forEach { remove(it) }
                    val added = sel.filter { it !in cur }
                    if (added.isEmpty()) done() else askLock(a, added, 0, done)
                }
                if (lockedRemoved.isNotEmpty()) a.looseConfirm("Kilitli iş çıkarılsın mı?", lockedRemoved.joinToString { name(it.k) } + " bitmeden kilidi kaldırıyorsun.") { go() }
                else go()
            }.show()
    }

    private fun askLock(a: Activity, keys: List<String>, i: Int, done: () -> Unit) {
        if (i >= keys.size) { done(); return }
        val k = keys[i]
        val opts = listOf(
            "Gün boyu kilit: bitmeden sosyal medya, video, oyun yok",
            "Bir saate kadar kilit…",
            "Kilitsiz: sadece listede dursun")
        a.choose(name(k), opts) { w ->
            val next = { lock: Int, until: Int ->
                a.choose("${name(k)} · tekrar", listOf("Her gün tekrarla", "Sadece bugün")) { r ->
                    add(Pick(k, lock, until, r == 0)); askLock(a, keys, i + 1, done)
                }
            }
            when (w) {
                0 -> next(ALL_DAY, 0)
                1 -> TimePickerDialog(a, Look.dialogTheme, { _, h, m -> next(UNTIL, h * 60 + m) }, 10, 0, true).show()
                else -> next(NONE, 0)
            }
        }
    }

    /** Listedeki bir işin menüsü */
    fun menu(a: Activity, p: Pick, open: () -> Unit, done: () -> Unit) {
        val items = mutableListOf("Yapmaya git")
        if (!done(p.k)) items += "Başka yerde yaptım (elle tamamla)"
        items += "Kilidi değiştir"
        items += if (p.rep) "Her gün tekrarlama" else "Her gün tekrarla"
        items += "Bugünden çıkar"
        a.choose(name(p.k) + "\n" + lockText(p), items) { w ->
            when (items[w]) {
                "Yapmaya git" -> open()
                "Başka yerde yaptım (elle tamamla)" ->
                    // basılı mushaftan okumak gibi: dürüstlük beklemesi
                    if (lockActive(p)) a.slowConfirm("Elle tamamla", "${name(p.k)} işini uygulama dışında yaptıysan onayla. Kilit kalkacak.", 30, force = true) { setManual(p.k); done() }
                    else { setManual(p.k); done() }
                "Kilidi değiştir" -> {
                    val wasLocked = lockActive(p) && !done(p.k)
                    val apply = { askLock(a, listOf(p.k), 0, done) }
                    if (wasLocked) a.looseConfirm("Kilit değişsin mi?", "Kilit gevşeyebilir.") { apply() } else apply()
                }
                "Bugünden çıkar" -> if (lockActive(p) && !done(p.k)) a.looseConfirm("Bugünden çıkarılsın mı?", "Bu iş kilidi tutuyor.") { remove(p.k); done() } else { remove(p.k); done() }
                else -> { update(p.k) { it.rep = !it.rep }; done() }
            }
        }
    }
}
