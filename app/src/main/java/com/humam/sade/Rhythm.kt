package com.humam.sade

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Kullanım ritmi: her günün kategori × saat dakikalarını biriktirir (en fazla 60 gün) ve
 * kullanımın belli saatlere yığılıp yığılmadığını bulur.
 *
 * Android ayrıntılı kullanım kayıtlarını bir süre sonra siler; bu yüzden her gün kendi özetimizi saklarız.
 * Veri arttıkça (2 hafta → 2 ay) pencereler daha güvenilir olur.
 *
 * Karar mantığı (gün grubu başına: hafta içi / hafta sonu):
 *  - En az 14 gün veri ve grupta en az 4 gün yoksa: karar yok.
 *  - Günlük ortalama 15 dk altındaysa: pencereye gerek yok.
 *  - 2–4 saatlik bir aralık kullanımın en az %50'sini topluyor VE grubun günlerinin en az %60'ında
 *    o aralıkta kullanım varsa: "riskli pencere". İkinci bir aralık %25 ve aynı tutarlılıkla eklenebilir.
 *  - Aksi halde kullanım dağınık: yalnızca günlük hak.
 */
object Rhythm {
    const val KEEP_DAYS = 60
    const val MIN_DAYS = 14
    private val GROUPS = intArrayOf(0x1F, 0x60)   // hafta içi, hafta sonu

    private val fmt get() = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)

    private fun store(): JSONObject = runCatching { JSONObject(Db.flagStr("rhythm").ifEmpty { "{}" }) }.getOrDefault(JSONObject())

    /** Dünden geriye eksik günleri doldurur. Ağır olabilir: arka planda çağır. */
    @Synchronized
    fun collect(ctx: Context) {
        if (!Usage.granted(ctx)) return
        val today = Db.today()
        if (Db.flagStr("rhythmDay") == today) return
        val o = store()
        val cal = Calendar.getInstance()
        for (off in 1..KEEP_DAYS) {
            cal.timeInMillis = System.currentTimeMillis()
            cal.add(Calendar.DAY_OF_MONTH, -off)
            val key = fmt.format(cal.time)
            if (o.has(key)) continue
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            val s = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            val t = Usage.range(ctx, s, cal.timeInMillis)
            if (t.total < 5 * 60_000L) { o.put(key, 0); continue }   // veri yok (kayıt silinmiş ya da telefon kullanılmamış)
            val kinds = JSONArray()
            for (k in Plan.KINDS) {
                val h = IntArray(24)
                for ((p, arr) in t.appHours) if (Auto.kindOf(p) == k) for (i in 0..23) h[i] += (arr[i] / 60_000).toInt()
                kinds.put(JSONArray(h.toList()))
            }
            o.put(key, kinds)
        }
        // eski günleri at
        cal.timeInMillis = System.currentTimeMillis(); cal.add(Calendar.DAY_OF_MONTH, -(KEEP_DAYS + 2))
        val oldest = fmt.format(cal.time)
        o.keys().asSequence().toList().filter { it < oldest }.forEach { o.remove(it) }
        Db.setFlagStr("rhythm", o.toString())
        Db.setFlagStr("rhythmDay", today)
    }

    class DayData(val dayIndex: Int, val hours: Map<Int, IntArray>)

    /** Verisi olan günler. dayIndex: Pazartesi 0 … Pazar 6 */
    fun days(): List<DayData> {
        val o = store()
        val out = ArrayList<DayData>()
        val cal = Calendar.getInstance()
        for (key in o.keys()) {
            val a = o.optJSONArray(key) ?: continue
            val d = runCatching { fmt.parse(key) }.getOrNull() ?: continue
            cal.time = d
            val m = HashMap<Int, IntArray>()
            Plan.KINDS.forEachIndexed { i, k ->
                val h = a.optJSONArray(i) ?: return@forEachIndexed
                m[k] = IntArray(24) { h.optInt(it) }
            }
            out += DayData(Policy.dayIndex(cal), m)
        }
        return out
    }

    class Win(val kind: Int, var days: Int, val start: Int, val end: Int, val share: Int, val hit: Int) {
        fun text(): String = "${Slot(days, 0, 0, 0).daysText()} ${Plan.hhmm(start)}–${if (end >= 24 * 60) "24:00" else Plan.hhmm(end)}"
        fun toJson() = JSONObject().put("k", kind).put("d", days).put("s", start).put("e", end).put("sh", share).put("hit", hit)
        companion object {
            fun from(o: JSONObject) = Win(o.getInt("k"), o.getInt("d"), o.getInt("s"), o.getInt("e"), o.optInt("sh"), o.optInt("hit"))
        }
    }

    class Result(val wins: List<Win>, val note: String)

    fun analyze(kind: Int, all: List<DayData> = days()): Result {
        if (all.size < MIN_DAYS) return Result(emptyList(), "Saat örüntüsü için en az $MIN_DAYS gün veri gerekli (şu an ${all.size}).")
        val wins = ArrayList<Win>()
        val notes = ArrayList<String>()
        for (g in GROUPS) {
            val gd = all.filter { ((g shr it.dayIndex) and 1) == 1 }
            val gname = if (g == 0x1F) "Hafta içi" else "Hafta sonu"
            if (gd.size < 4) continue
            val avg = DoubleArray(24)
            for (d in gd) d.hours[kind]?.let { h -> for (i in 0..23) avg[i] += h[i].toDouble() / gd.size }
            val total = avg.sum()
            if (total < 15) continue
            val used = BooleanArray(24)
            val w1 = best(kind, g, gd, avg, total, used, 0.5, 4) ?: run { notes += "$gname dağınık"; null }
            if (w1 != null) {
                wins += w1
                for (h in w1.start / 60 until w1.end / 60) used[h] = true
                best(kind, g, gd, avg, total, used, 0.25, 3)?.let { wins += it }
            }
        }
        // hafta içi ve hafta sonu aynı aralıksa tek "her gün" penceresi
        val merged = ArrayList<Win>()
        for (w in wins) {
            val same = merged.firstOrNull { it.start == w.start && it.end == w.end }
            if (same != null) same.days = same.days or w.days else merged += w
        }
        val note = when {
            merged.isNotEmpty() -> "${all.size} günlük veri: kullanımın çoğu belli saatlerde."
            notes.isNotEmpty() -> "${all.size} günlük veri: kullanım gün içine dağınık; saat penceresi yok, yalnızca günlük hak."
            else -> "${all.size} günlük veri: belirgin bir yoğunlaşma yok."
        }
        return Result(merged, note)
    }

    /** minShare oranını sağlayan en kısa (2..maxLen saat) ve tutarlı aralık. */
    private fun best(kind: Int, g: Int, gd: List<DayData>, avg: DoubleArray, total: Double, used: BooleanArray,
                     minShare: Double, maxLen: Int): Win? {
        for (len in 2..maxLen) {
            var bestS = -1; var bestSum = 0.0
            for (s in 5..(24 - len)) {
                if ((s until s + len).any { used[it] }) continue
                val sum = (s until s + len).sumOf { avg[it] }
                if (sum > bestSum) { bestSum = sum; bestS = s }
            }
            if (bestS < 0 || bestSum / total < minShare) continue
            // tutarlılık: grubun günlerinin kaçında bu aralıkta anlamlı kullanım var
            val need = maxOf(5.0, bestSum * 0.3)
            val hit = gd.count { d -> val h = d.hours[kind] ?: return@count false; (bestS until bestS + len).sumOf { h[it] } >= need }
            val ratio = hit.toDouble() / gd.size
            if (ratio < 0.6) continue
            return Win(kind, g, bestS * 60, (bestS + len) * 60, (bestSum / total * 100).toInt(), (ratio * 100).toInt())
        }
        return null
    }
}
