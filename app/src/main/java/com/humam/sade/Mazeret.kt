package com.humam.sade

import android.app.Activity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Mazeretli günler (âdet, lohusalık): o günlerin namazı sorulmaz, kazaya yazılmaz, seriyi ve oranları bozmaz.
 * Kural: vaktin SONUNDA mazeret sürüyorsa o vakit düşer; mazeret vakit çıkmadan bittiyse o vakit kılınır (Hanefî).
 * Kayıt gün kaydında "m0..m4" (mazeretli vakit). Yalnız isteyen açar; telefonda kalır, paylaşılan karneye yazılmaz.
 */
object Mazeret {
    val enabled get() = Db.flag("mazeretOn")
    /** Bir kez sorulur: "Kullanacağım" / "Bana gerekmez" */
    val asked get() = Db.flag("mazeretAsk")
    fun choose(on: Boolean) { Db.setFlag("mazeretAsk", true); Db.setFlag("mazeretOn", on); if (!on && active) end() }

    private val from: Long get() = Db.flagStr("mazeretFrom").toLongOrNull() ?: 0L
    val active get() = from > 0L
    private val lohusa get() = Db.flag("mazeretLohusa")
    /** En uzun süre (Hanefî): âdet 10, lohusalık 40 gün */
    val limit get() = if (lohusa) 40 else 10

    private fun fmt() = SimpleDateFormat("yyyyMMdd", Locale.US)

    /** Vaktin çıktığı an */
    internal fun endMs(key: String, i: Int): Long {
        val c = Calendar.getInstance().apply { time = fmt().parse(key)!! }
        fun at(d: Calendar, min: Int) = (d.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60) }.timeInMillis
        val next = (c.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        if (!Db.hasLocation) return at(next, 4 * 60)
        return if (i == 4) at(next, PrayerTimes.compute(next, Db.lat, Db.lon, Db.offsets)[0])
        else at(c, PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)[intArrayOf(1, 3, 4, 5)[i]])
    }

    fun start(at: Long, lohusalik: Boolean) {
        Db.setFlag("mazeretLohusa", lohusalik); Db.setFlagStr("mazeretFrom", at.toString()); Db.setFlagStr("mazeretSync", "")
        sync()
    }

    /** Başlangıçtan bugüne mazeretli vakitleri işler; o vakitlere yazılmış kaza geri alınır. Günde bir kez yeter. */
    fun sync() {
        val f = from
        if (f <= 0L || Db.flagStr("mazeretSync") == Yol.dayKey()) return
        for (off in 0..60) {
            val key = Yol.dayKey(off)
            val hit = (0..4).filter { endMs(key, it) > f }
            if (hit.isEmpty()) break
            var undo = 0
            Yol.edit(key) { o -> for (i in hit) if (!o.optBoolean("f$i")) { o.put("m$i", true); if (o.optBoolean("q$i")) { o.remove("q$i"); o.remove("qa$i"); undo++ } } }
            if (undo > 0) Db.setFlagInt("kaza", (Db.flagInt("kaza") - undo).coerceAtLeast(0))
        }
        Db.setFlagStr("mazeretSync", Yol.dayKey())
    }

    /** Bitti: çıkmamış vakitler (içinde bulunulan dahil) yeniden kılınacak olur */
    fun end(now: Long = System.currentTimeMillis()) {
        sync()
        val key = Yol.dayKey()
        Yol.edit(key) { o -> for (i in 0..4) if (o.optBoolean("m$i") && endMs(key, i) > now) o.remove("m$i") }
        Db.setFlagStr("mazeretFrom", ""); Db.setFlagStr("mazeretSync", "")
    }

    fun dayNo(): Int = ((System.currentTimeMillis() - from) / 86_400_000L).toInt() + 1
    fun count(o: org.json.JSONObject) = (0..4).count { o.optBoolean("m$it") }

    fun askStart(a: Activity, done: () -> Unit) = a.choose("Ne zaman başladı?\nNamaz sorulmaz ve kazaya yazılmaz. Ramazan orucu ise sonra kaza edilir. (Buhârî, Hayz 20; Müslim, Hayz 67-69)",
        listOf("Şimdi", "Bugün, sabahtan beri", "Dün", "Lohusalık: bugün başladı")) { w ->
        val today = Gun.startMs()
        start(when (w) { 0 -> System.currentTimeMillis(); 2 -> today - 86_400_000L; else -> today }, w == 3)
        done()
    }
}
