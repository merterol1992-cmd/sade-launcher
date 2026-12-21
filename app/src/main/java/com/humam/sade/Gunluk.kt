package com.humam.sade

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Günlük özet kaydı: her geçmiş günün kullanımı telefonda saklanır (internete gitmez).
 * Android ayrıntılı kayıtları ~7-10 gün tutuyor; özet bu süreyi aşar ve muhasebe, aylar sonra da kıyaslayabilir.
 * Bir gün: toplam, kilit açma, uygulama başına süre ve açılış, saat dağılımı (hepsi ve türe göre). ~1-2 KB.
 * Bugün kaydedilmez, canlı hesaplanır; geçmiş gün değişmediği için bir kez hesaplanıp saklanır.
 */
object Gunluk {
    const val DAY = 24 * 3600_000L
    private const val KEEP = 400

    class Day(
        val back: Int, val start: Long, val total: Long, val unlocks: Int,
        val perApp: Map<String, Long>, val opens: Map<String, Int>,
        val hours: LongArray, val kindHours: Map<Int, LongArray>, val empty: Boolean
    ) {
        val key: String get() = keyOf(start)
        /** Bekleme ekranı, esnetme, kart vb. sayaçlar (Db günlük kaydı) */
        val log: JSONObject get() = Db.logDay(key)
        val yol: JSONObject get() = Yol.day(Yol.dayKey(back))
    }

    private var sp: SharedPreferences? = null
    private fun sp(ctx: Context) = sp ?: ctx.applicationContext.getSharedPreferences("gunluk", Context.MODE_PRIVATE).also { sp = it }

    fun keyOf(start: Long): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(start)
    fun start(back: Int): Long = Gun.startMs() - back * DAY

    /** back: 0 bugün (canlı), 1 dün ... */
    fun get(ctx: Context, back: Int): Day {
        val s = start(back)
        if (back == 0) return from(back, s, Usage.range(ctx, s, System.currentTimeMillis()))
        val p = sp(ctx)
        p.getString(keyOf(s), null)?.let { str -> runCatching { return parse(back, s, JSONObject(str)) } }
        if (!Usage.granted(ctx)) return Day(back, s, 0, 0, emptyMap(), emptyMap(), LongArray(24), emptyMap(), true)
        val d = from(back, s, Usage.range(ctx, s, s + DAY))
        p.edit().putString(keyOf(s), toJson(d).toString()).apply()
        prune(p)
        return d
    }

    /** Yalnız kayıtlıysa (hesap yapmaz; ana iş parçacığında güvenle çağrılır) */
    fun stored(ctx: Context, back: Int): Day? {
        val s = start(back)
        return sp(ctx).getString(keyOf(s), null)?.let { runCatching { parse(back, s, JSONObject(it)) }.getOrNull() }
    }

    fun range(ctx: Context, from: Int, count: Int): List<Day> = (from until from + count).map { get(ctx, it) }

    /** Geçmiş günleri (Android'in hâlâ tuttuğu kadarını) arka planda kaydeder; günde bir kez yeter */
    fun ensure(ctx: Context, days: Int = 14) {
        runCatching { Bekleyen.apply() }   // ertesi güne bırakılan gevşetmeler
        val today = keyOf(start(0))
        if (Db.flagStr("gunlukDay") == today || !Usage.granted(ctx)) return
        Db.setFlagStr("gunlukDay", today)
        val app = ctx.applicationContext
        // telefonun kullanım kaydı servisini yormamak için gün gün, aralarda dinlenerek
        Thread { runCatching { for (b in 1..days) { if (sp(app).contains(keyOf(start(b)))) continue; get(app, b); Thread.sleep(400) } } }
            .apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** Kayıtlı ve boş olmayan gün sayısı (bugün dahil) */
    fun dataDays(ctx: Context): Int = 1 + sp(ctx).all.values.count { v -> (v as? String)?.let { !it.contains("\"e\":1") } == true }

    private fun from(back: Int, s: Long, t: Usage.Today): Day {
        val kh = HashMap<Int, LongArray>()
        t.appHours.forEach { (pkg, h) -> val k = Auto.reportKind(pkg); val a = kh.getOrPut(k) { LongArray(24) }; for (i in 0 until 24) a[i] += h[i] }
        return Day(back, s, t.total, t.unlocks, t.perApp, t.opens, t.hours, kh, t.total < 60_000 && t.unlocks == 0)
    }

    private fun toJson(d: Day): JSONObject = JSONObject().apply {
        put("t", d.total / 1000); put("u", d.unlocks)
        if (d.empty) put("e", 1)
        put("a", JSONObject().apply { d.perApp.forEach { (k, v) -> if (v >= 30_000) put(k, v / 1000) } })
        put("o", JSONObject().apply { d.opens.forEach { (k, v) -> if (v > 0) put(k, v) } })
        put("h", JSONArray().apply { d.hours.forEach { put(it / 1000) } })
        put("k", JSONObject().apply { d.kindHours.forEach { (k, h) -> if (h.sum() >= 30_000) put(k.toString(), JSONArray().apply { h.forEach { put(it / 1000) } }) } })
    }

    private fun parse(back: Int, s: Long, o: JSONObject): Day {
        fun arr(a: JSONArray?) = LongArray(24) { (a?.optLong(it) ?: 0L) * 1000 }
        val a = o.optJSONObject("a") ?: JSONObject(); val op = o.optJSONObject("o") ?: JSONObject(); val k = o.optJSONObject("k") ?: JSONObject()
        return Day(back, s, o.optLong("t") * 1000, o.optInt("u"),
            a.keys().asSequence().associateWith { a.optLong(it) * 1000 }, op.keys().asSequence().associateWith { op.optInt(it) },
            arr(o.optJSONArray("h")), k.keys().asSequence().associate { it.toInt() to arr(k.optJSONArray(it)) }, o.optInt("e") == 1)
    }

    private fun prune(p: SharedPreferences) {
        val keys = p.all.keys.sorted()
        if (keys.size > KEEP) p.edit().apply { keys.take(keys.size - KEEP).forEach { remove(it) } }.apply()
    }

    /** Günün başladığı saat (gün "yeni gün" saatinde başlar, gece yarısında değil) */
    fun startHour(): Int = Calendar.getInstance().apply { timeInMillis = Gun.startMs() }.get(Calendar.HOUR_OF_DAY)

    /** Günün başından şu ana kadar geçen saatlere düşen kullanım (bugünü önceki günlerle aynı saate kadar kıyaslamak için) */
    fun untilNow(d: Day): Long {
        val sh = startHour(); val now = Calendar.getInstance()
        val elapsed = ((System.currentTimeMillis() - Gun.startMs()) / 3600_000L).toInt().coerceIn(0, 23)
        val frac = now.get(Calendar.MINUTE) / 60f
        var sum = 0L
        for (i in 0 until elapsed) sum += d.hours[(sh + i) % 24]
        return sum + (d.hours[(sh + elapsed) % 24] * frac).toLong()
    }
}
