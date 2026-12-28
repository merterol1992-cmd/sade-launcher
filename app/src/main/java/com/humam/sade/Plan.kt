package com.humam.sade

import android.content.Context
import org.json.JSONObject
import java.util.Calendar

/**
 * Plan durumu (hafta sayacı, tempo) ve gevşetme kayıtları. Planın kendisi Akıllı planlamadadır (Smart).
 * Plan yalnızca sosyal medya, video, oyun ve yapay zekâ için çalışır; Ahiret Yolum plana girmez.
 */
object Plan {
    val LEVELS = arrayOf("Yumuşak", "Dengeli", "Kararlı")
    /** Planlanan kategoriler */
    val KINDS = intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI)
    const val MIN_FLOOR = 10          // hiçbir hak bunun altına inmez (dk)

    // ---------------------------------------------------------------- durum

    /** 0 kapalı, 1 gözlem, 2 çalışıyor */
    var phase: Int
        get() = Db.flagInt("planPhase")
        set(v) = Db.setFlagInt("planPhase", v)
    var level: Int
        get() = Db.flagInt("planLevel").coerceIn(0, 2)
        set(v) = Db.setFlagInt("planLevel", v)
    var week: Int
        get() = Db.flagInt("planWeek")
        set(v) = Db.setFlagInt("planWeek", v)
    /** Bu dönemin başladığı an */
    var since: Long
        get() = Db.flagStr("planSince").toLongOrNull() ?: 0L
        set(v) = Db.setFlagStr("planSince", v.toString())

    fun target(k: Int): Int = Db.flagInt("planT$k").let { if (it <= 0) defaultTarget(k) else it }
    fun setTarget(k: Int, v: Int) = Db.setFlagInt("planT$k", v.coerceIn(MIN_FLOOR, 600))
    fun defaultTarget(k: Int) = when (k) { Auto.GAME -> 20; Auto.AI -> 45; else -> 30 }
    val active: Boolean get() = phase > 0

    // ---------------------------------------------------------------- ölçüm

    private fun dayRange(offset: Int): Pair<Long, Long> {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, -offset)
        }
        val s = c.timeInMillis
        c.add(Calendar.DAY_OF_MONTH, 1)
        return s to c.timeInMillis
    }

    class Day(val byKind: Map<Int, Int>, val night: Int, val any: Boolean)

    /** Geçmiş bir günün kategori dakikaları ve gece (23:00–04:00) dakikası. offset 1 = dün */
    fun day(ctx: Context, offset: Int): Day {
        val (s, e) = dayRange(offset)
        val t = Usage.range(ctx, s, e)
        val m = HashMap<Int, Int>()
        for ((p, ms) in t.perApp) {
            val k = Auto.kindOf(p)
            if (k != Auto.NONE) m[k] = (m[k] ?: 0) + (ms / 60_000).toInt()
        }
        val night = ((t.hours[23] + t.hours[0] + t.hours[1] + t.hours[2] + t.hours[3]) / 60_000).toInt()
        return Day(m, night, t.total > 5 * 60_000L)
    }

    /** Son n günden verisi olanlar (dün geriye) */
    fun history(ctx: Context, n: Int): List<Day> = (1..n).map { day(ctx, it) }.filter { it.any }


    /** Ana ekran açılınca: kullanım özetini günceller, hafta dolduysa haftalık kontrolü hazırlar. */
    fun tick(ctx: Context) {
        val app = ctx.applicationContext
        // eski kademeli plandan kalan durum: akıllı plan yoksa kapat
        if (phase > 0 && Smart.current == null) phase = 0
        Thread {
            runCatching { Rhythm.collect(app) }
            // bu sürümle plan kullanılmayan uygulamaları da kapsıyor: mevcut planı bir kez yeniden kur
            if (Smart.current != null && Db.flagStr("planKnown").isEmpty()) runCatching { Apps.load(app); Smart.rebuild(app) }
            // gerekli ama dikkat dağıtıcı uygulamalar artık serbest değil: mevcut planı bir kez yeniden kur
            if (Smart.current != null && !Db.flag("neededFix1")) { Db.setFlag("neededFix1", true); runCatching { Apps.load(app); Smart.rebuild(app) } }
            runCatching { Smart.periodTick(app) }
            runCatching { Smart.shiftTick(app) }
            runCatching { Uyku.tik(app) }
            runCatching { Smart.weeklyIfDue(app) }
        }.start()
    }

    fun pending(): JSONObject? = Smart.pendingPlan

    // ---------------------------------------------------------------- gevşetme kayıtları

    val REASONS = arrayOf("İş / dernek", "Ders", "İletişim", "Dinlenme", "Dayanamadım")
    /** Plana gevşetme sayılan sebepler (iş, ders, iletişim cezasız) */
    fun counts(reason: Int) = reason >= 3

    /** Daha serbest bir moda geçişi sebebiyle kaydeder. */
    fun logLoosen(from: String, to: String, reason: Int, until: Long) {
        if (counts(reason)) Db.logInc("loosen")
        val a = runCatching { org.json.JSONArray(Db.flagStr("loosenLog").ifEmpty { "[]" }) }.getOrDefault(org.json.JSONArray())
        a.put(JSONObject().put("s", System.currentTimeMillis()).put("e", until).put("f", from).put("t", to).put("r", reason))
        val keep = org.json.JSONArray()
        for (i in maxOf(0, a.length() - 60) until a.length()) keep.put(a.get(i))
        Db.setFlagStr("loosenLog", keep.toString())
    }

    /** Elle seçilen mod erken bitince son kaydın bitişini düzeltir. */
    fun closeLoosen() {
        val a = runCatching { org.json.JSONArray(Db.flagStr("loosenLog")) }.getOrNull() ?: return
        if (a.length() == 0) return
        val last = a.getJSONObject(a.length() - 1)
        if (last.optLong("e") > System.currentTimeMillis()) { last.put("e", System.currentTimeMillis()); Db.setFlagStr("loosenLog", a.toString()) }
    }

    class Loosen(val start: Long, val end: Long, val from: String, val to: String, val reason: Int)

    fun loosens(days: Int): List<Loosen> {
        val a = runCatching { org.json.JSONArray(Db.flagStr("loosenLog").ifEmpty { "[]" }) }.getOrNull() ?: return emptyList()
        val since = System.currentTimeMillis() - days * 86_400_000L
        return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optLong("s") >= since }
            .map { Loosen(it.optLong("s"), it.optLong("e"), it.optString("f"), it.optString("t"), it.optInt("r")) }
    }

    // ---------------------------------------------------------------- özet (Bugün kartı)

    fun summary(ctx: Context): String {
        val cur = Smart.current ?: return ""
        val a = cur.optJSONArray("apps") ?: org.json.JSONArray()
        val today = Usage.today(ctx).perApp
        val parts = (0 until minOf(3, a.length())).map { a.getJSONObject(it) }.map {
            "${Apps.labelOf(ctx, it.getString("p"))} ${((today[it.getString("p")] ?: 0L) / 60_000)}/${it.optInt("to")} dk"
        }
        val mode = Policy.current().mode.name
        return "${week}. hafta · kademe ${Smart.stage} · şu an: $mode" + if (parts.isNotEmpty()) "\n" + parts.joinToString(" · ") else ""
    }

    fun hhmm(m: Int) = PrayerTimes.hhmmEnd(m)
}
