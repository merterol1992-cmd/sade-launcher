package com.humam.sade

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Kullanım ritmi: her günün uygulama × saat dakikalarını biriktirir (en fazla 60 gün; yalnızca
 * plandaki kategorilerin uygulamaları). Android ayrıntılı kayıtları bir süre sonra sildiği için
 * kendi özetimizi tutarız; veri arttıkça analiz isabetlenir.
 */
object Rhythm {
    const val KEEP_DAYS = 60
    private const val KEY = "rhythm3"

    private val fmt get() = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)

    /** Ayrı dosyada tutulur: ana ayar dosyası her küçük kayıtta bu büyük veriyi yeniden yazmasın. */
    private fun file() = java.io.File(Db.appCtx.filesDir, "rhythm.json")

    private fun store(): JSONObject {
        // eski sürümden taşı
        val old = Db.flagStr(KEY)
        if (old.isNotEmpty()) {
            runCatching { file().writeText(old) }
            Db.setFlagStr(KEY, "")
        }
        return runCatching { JSONObject(file().readText()) }.getOrDefault(JSONObject())
    }

    private fun save(o: JSONObject) {
        val f = file(); val tmp = java.io.File(f.parentFile, "rhythm.tmp")
        runCatching { tmp.writeText(o.toString()); tmp.renameTo(f) }
    }

    /** Dünden geriye eksik günleri doldurur. Ağır olabilir: arka planda çağır. */
    @Synchronized
    fun collect(ctx: Context, force: Boolean = false) {
        if (!Usage.granted(ctx)) return
        val today = Db.today()
        if (!force && Db.flagStr("rhythmDay3") == today) return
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
            if (t.total < 5 * 60_000L) { o.put(key, 0); continue }   // kayıt yok ya da telefon kullanılmamış
            val day = JSONObject()
            for ((p, arr) in t.appHours) {
                if (Auto.kindOf(p) !in Plan.KINDS) continue
                val h = IntArray(24) { (arr[it] / 60_000).toInt() }
                if (h.sum() > 0) day.put(p, JSONArray(h.toList()))
            }
            val op = JSONObject()
            for ((p, c) in t.opens) if (Auto.kindOf(p) in Plan.KINDS) op.put(p, c)
            val wk = JSONObject()
            for ((p, ms) in Stats.workIn(ctx, s, cal.timeInMillis)) if (ms >= 60_000L) wk.put(p, (ms / 60_000).toInt())
            day.put("_o", op).put("_u", t.unlocks).put("_w", wk)
            o.put(key, day)
        }
        cal.timeInMillis = System.currentTimeMillis(); cal.add(Calendar.DAY_OF_MONTH, -(KEEP_DAYS + 2))
        val oldest = fmt.format(cal.time)
        o.keys().asSequence().toList().filter { it < oldest }.forEach { o.remove(it) }
        save(o)
        Db.setFlagStr("rhythmDay3", today)
    }

    /** dayIndex: Pazartesi 0 … Pazar 6; ago: kaç gün önce (1 = dün) */
    class DayData(val dayIndex: Int, val ago: Int, val apps: Map<String, IntArray>,
                  val opens: Map<String, Int> = emptyMap(), val unlocks: Int = 0,
                  /** İş/ders oturumunda geçen dakika */
                  val work: Map<String, Int> = emptyMap()) {
        /** Haktan sayılan dakika: iş/ders hariç */
        fun free(p: String) = (min(p) - (work[p] ?: 0)).coerceAtLeast(0)
        fun min(p: String) = apps[p]?.sum() ?: 0
        fun minIn(p: String, from: Int, to: Int): Int { val h = apps[p] ?: return 0; return (from until to).sumOf { h[it] } }
    }

    fun days(): List<DayData> {
        val o = store()
        val out = ArrayList<DayData>()
        val cal = Calendar.getInstance()
        val now = System.currentTimeMillis()
        for (key in o.keys()) {
            val day = o.optJSONObject(key) ?: continue
            val d = runCatching { fmt.parse(key) }.getOrNull() ?: continue
            cal.time = d
            val m = HashMap<String, IntArray>()
            for (p in day.keys()) { if (p.startsWith("_")) continue; val h = day.getJSONArray(p); m[p] = IntArray(24) { h.optInt(it) } }
            val op = HashMap<String, Int>()
            day.optJSONObject("_o")?.let { j -> for (p in j.keys()) op[p] = j.optInt(p) }
            out += DayData(Policy.dayIndex(cal), ((now - d.time) / 86_400_000L).toInt(), m, op, day.optInt("_u"),
                day.optJSONObject("_w")?.let { j -> j.keys().asSequence().associateWith { j.optInt(it) } } ?: emptyMap())
        }
        return out.sortedBy { it.ago }
    }

    /** Pencere: saat cinsinden [start, end) */
    class Win(val days: Int, val start: Int, val end: Int, val share: Int, val hit: Int)

    /**
     * Toplam saat profili verilen günlerde 2–4 saatlik yoğun aralık arar.
     * minShare: aralığın toplam kullanımdaki payı; tutarlılık: günlerin en az %60'ında tekrar.
     */
    fun bestWindow(gd: List<DayData>, pkgs: Collection<String>, mask: Int, used: BooleanArray,
                   minShare: Double, maxLen: Int): Win? {
        if (gd.isEmpty()) return null
        val avg = DoubleArray(24)
        for (d in gd) for (p in pkgs) d.apps[p]?.let { h -> for (i in 0..23) avg[i] += h[i].toDouble() / gd.size }
        val total = avg.sum()
        if (total < 1) return null
        for (len in 2..maxLen) {
            var bestS = -1; var bestSum = 0.0
            for (s in 5..(23 - len)) {
                if ((s until s + len).any { used[it] }) continue
                val sum = (s until s + len).sumOf { avg[it] }
                if (sum > bestSum) { bestSum = sum; bestS = s }
            }
            if (bestS < 0 || bestSum / total < minShare) continue
            val need = maxOf(5.0, bestSum * 0.3)
            val hit = gd.count { d -> pkgs.sumOf { d.minIn(it, bestS, bestS + len) } >= need }
            val ratio = hit.toDouble() / gd.size
            if (ratio < 0.6) continue
            return Win(mask, bestS, bestS + len, (bestSum / total * 100).toInt(), (ratio * 100).toInt())
        }
        return null
    }

    fun avgOf(gd: List<DayData>, pkgs: Collection<String>): Double =
        if (gd.isEmpty()) 0.0 else gd.sumOf { d -> pkgs.sumOf { d.min(it) } }.toDouble() / gd.size
}
