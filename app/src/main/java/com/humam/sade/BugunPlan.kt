package com.humam.sade

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Bugünlük plan değişikliği: günlük işler değişince planın saatleri yalnızca bugün için oynatılır.
 * Kurallar (GoalKeeper 2019: rutin dışı olaylar; Kovacs 2021: zamanla gevşeme eğilimi):
 *  - serbest süre artmaz, yalnızca kayar (kaydırma toplamı korur; bitiş değiştirmede serbest süre büyüyemez)
 *  - yatış (uyku başlangıcı) bugünkü plana göre en çok 60 dk ileri alınır
 *  - geçmiş saat değişmez; namaz pencereleri ayrıca işler, burada yoktur
 *  - gevşeten değişiklik 30 sn bekletir (ekranda), sıkılaştıran anında
 *  - gün bitince kendiliğinden normale döner (takvim gününe bağlı)
 * Tekrar eden değişiklikler kaydedilir; haftalık kontrolde kalıcı yapılması önerilir.
 */
object BugunPlan {
    const val CELL = 5
    const val N = 24 * 60 / CELL

    private fun key(cal: Calendar): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(cal.time)

    /** Takvimden o günün plan modları (5 dk'lık hücreler; -1 = plan dilimi yok) */
    fun base(cal: Calendar = Calendar.getInstance()): IntArray {
        val d = Policy.dayIndex(cal)
        val slots = Db.schedule.filter { Smart.isPlanMode(it.mode) }
        return IntArray(N) { i ->
            val m = i * CELL
            slots.firstOrNull { s ->
                if (s.start < s.end) s.has(d) && m >= s.start && m < s.end
                else if (s.start > s.end) (s.has(d) && m >= s.start) || (s.has((d + 6) % 7) && m < s.end)
                else false
            }?.mode ?: -1
        }
    }

    private var cacheRaw = ""; private var cacheArr: IntArray? = null; private var cacheKey = ""

    /** O takvim günü için elle düzenlenmiş plan (yoksa null) */
    fun override(cal: Calendar): IntArray? {
        val raw = Db.flagStr("bugunPlan")
        if (raw.isEmpty()) return null
        if (raw != cacheRaw) {
            cacheRaw = raw
            cacheKey = raw.substringBefore('|')
            cacheArr = runCatching { raw.substringAfter('|').split(',').map { it.toInt() }.toIntArray().takeIf { it.size == N } }.getOrNull()
        }
        return if (cacheKey == key(cal)) cacheArr else null
    }

    fun current(cal: Calendar = Calendar.getInstance()): IntArray = override(cal) ?: base(cal)
    fun edited(): Boolean = override(Calendar.getInstance()) != null

    fun save(arr: IntArray, cal: Calendar = Calendar.getInstance()) {
        Db.setFlagStr("bugunPlan", key(cal) + "|" + arr.joinToString(","))
        FocusService.poke()
    }

    /** Takvim değişirken (poke'suz) kaydet */
    fun saveRaw(arr: IntArray, cal: Calendar = Calendar.getInstance()) = Db.setFlagStr("bugunPlan", key(cal) + "|" + arr.joinToString(","))

    /** Eski mod numaralarını yenilerine çevirir (bilinmeyen numara: -1) */
    fun translate(a: IntArray, map: Map<Int, Int>): IntArray = IntArray(a.size) { i -> if (a[i] < 0) -1 else map[a[i]] ?: -1 }

    /** Geçmiş eskiden, gelecek yeniden */
    fun mergeFuture(old: IntArray, new: IntArray, nowMin: Int): IntArray {
        val c = (nowMin / CELL).coerceIn(0, N)
        return IntArray(N) { if (it < c) old[it] else new[it] }
    }

    /** Yeni saatler bugün hemen geçerli olabilir mi: kalan serbest süre artmıyor ve yatış 1 saatten fazla kaymıyor */
    fun canAdopt(old: IntArray, new: IntArray, nowMin: Int): Boolean {
        val c = (nowMin / CELL).coerceIn(0, N)
        if ((c until N).count { free(new[it]) } > (c until N).count { free(old[it]) }) return false
        val b = sleepStart(old); val n = sleepStart(new)
        return b == null || (n != null && n - b <= 60)
    }

    fun clear() { Db.setFlagStr("bugunPlan", ""); FocusService.poke() }

    class Seg(val from: Int, val to: Int, val mode: Int) {
        val name: String get() = if (mode < 0) "Plan dışı" else Db.mode(mode)?.name ?: "?"
    }

    fun segs(a: IntArray): List<Seg> {
        val out = ArrayList<Seg>(); var s = 0
        for (i in 1..N) if (i == N || a[i] != a[s]) { out += Seg(s * CELL, i * CELL, a[s]); s = i }
        return out
    }

    private fun mode(id: Int): Mode? = if (id < 0) null else Db.mode(id)
    /** Serbest: hiçbir şey kapalı ya da bekletmeli değil */
    fun free(id: Int): Boolean = mode(id)?.let { it.block.isEmpty() && it.friction.isEmpty() } ?: true
    private fun strict(id: Int): Int = mode(id)?.let { Policy.strictness(it) } ?: 0
    private fun sleep(id: Int): Boolean = mode(id)?.let { Policy.isSleep(it) } ?: false

    /** Akşam uyku diliminin başladığı dakika (öğleden sonra) */
    private fun sleepStart(a: IntArray): Int? {
        for (i in N / 2 until N) if (sleep(a[i]) && (i == 0 || !sleep(a[i - 1]))) return i * CELL
        return null
    }

    /** Dilimi bütünüyle kaydırır; yerinden edilen saatler boşalan yere geçer (toplamlar korunur). */
    fun shift(a: IntArray, seg: Seg, deltaMin: Int): IntArray? {
        val s = seg.from / CELL; val e = seg.to / CELL; val d = deltaMin / CELL
        val ns = s + d; val ne = e + d
        if (d == 0 || ns < 0 || ne > N) return null
        val out = a.copyOf()
        val displaced = (ns until ne).filter { it !in s until e }.map { a[it] }
        val vacated = (s until e).filter { it !in ns until ne }
        for (i in ns until ne) out[i] = a[s]
        vacated.forEachIndexed { k, i -> out[i] = displaced.getOrElse(k) { -1 } }
        return out
    }

    /** Dilimin bitişini değiştirir: uzarsa sonraki dilimden alır, kısalırsa sonraki dilim (yoksa plan dışı) uzar. */
    fun moveEnd(a: IntArray, seg: Seg, newEnd: Int): IntArray? {
        val s = seg.from / CELL; val e = seg.to / CELL; val t = newEnd / CELL
        if (t <= s || t > N || t == e) return null
        val out = a.copyOf()
        if (t > e) for (i in e until t) out[i] = a[s]
        else { val next = if (e < N) a[e] else -1; for (i in t until e) out[i] = next }
        return out
    }

    /** Kurallara uymuyorsa sebebi; uyuyorsa null */
    fun check(old: IntArray, new: IntArray, base: IntArray, nowMin: Int): String? {
        val nowCell = (nowMin / CELL).coerceIn(0, N)
        for (i in 0 until nowCell) if (old[i] != new[i]) return "Geçmiş saatler değişmez."
        if (new.count { free(it) } > base.count { free(it) }) return "Serbest süre bugün artamaz; yalnızca başka saate kaydırılabilir."
        val b = sleepStart(base); val n = sleepStart(new)
        if (b != null && (n == null || n - b > 60)) return "Yatış en çok 1 saat ileri alınabilir."
        return null
    }

    /** Şu andan sonra herhangi bir saat daha gevşek oluyor mu? */
    fun loosens(old: IntArray, new: IntArray, nowMin: Int): Boolean {
        for (i in (nowMin / CELL).coerceIn(0, N) until N) if (strict(new[i]) < strict(old[i])) return true
        return false
    }

    // ---------------------------------------------------------------- öğrenme

    /** Değişikliği kaydeder: haftanın günü + dilim adı + ne yapıldı */
    fun log(seg: Seg, op: String, loose: Boolean) {
        Db.logInc("planEdit"); if (loose) Db.logInc("planLoose")
        val o = runCatching { JSONObject(Db.flagStr("planEdits").ifEmpty { "{}" }) }.getOrDefault(JSONObject())
        val dow = Policy.dayIndex(Calendar.getInstance())
        val k = "$dow|${seg.name}|$op"
        val today = Db.today()
        val arr = o.optJSONArray(k) ?: org.json.JSONArray()
        if ((0 until arr.length()).none { arr.optString(it) == today }) arr.put(today)
        // son 6 kayıt yeter
        while (arr.length() > 6) arr.remove(0)
        o.put(k, arr)
        Db.setFlagStr("planEdits", o.toString())
    }

    /** Son 5 haftada aynı gün, aynı değişiklik en az 2 kez: (gün adı, dilim, ne) */
    fun recurring(): List<Triple<String, String, String>> {
        val o = runCatching { JSONObject(Db.flagStr("planEdits").ifEmpty { "{}" }) }.getOrDefault(JSONObject())
        val cut = SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date(System.currentTimeMillis() - 35 * 86_400_000L))
        val out = ArrayList<Triple<String, String, String>>()
        for (k in o.keys()) {
            val a = o.optJSONArray(k) ?: continue
            val n = (0 until a.length()).count { a.optString(it) >= cut }
            if (n < 2) continue
            val p = k.split('|'); if (p.size < 3) continue
            val day = arrayOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")[p[0].toIntOrNull()?.coerceIn(0, 6) ?: 0]
            out += Triple(day, p[1], p[2])
        }
        return out
    }

    /** Bugünün gününde tekrar eden bir değişiklik var mı (sabah bildirimi için) */
    fun todayHint(): String? {
        val i = Policy.dayIndex(Calendar.getInstance())
        val day = arrayOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")[i]
        val pl = arrayOf("Pazartesileri", "Salıları", "Çarşambaları", "Perşembeleri", "Cumaları", "Cumartesileri", "Pazarları")[i]
        return recurring().firstOrNull { it.first == day }?.let { "$pl genelde \"${it.second}\" dilimini ${it.third}. Bugün de öyleyse Planım › Bugün planım farklı." }
    }
}
