package com.humam.sade

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Uygulamanın "gün"ü: günlük haklar, görevler, Ahiret Yolum kayıtları, kilitler ve sayımlar ne zaman yenilenir.
 * Gece yarısı yerine imsakla ya da gece 03:00 gibi bir saatte başlayabilir; geç yatan biri için
 * gece yarısında her şey sıfırlanıp yeni günün kilitleri devreye girmez.
 */
object Gun {
    /** -1 = imsakla; diğerleri gece yarısından dakika */
    val OPTIONS = listOf(-1 to "İmsakla (sabah namazı vaktiyle)", 0 to "Gece yarısı (00:00)", 180 to "Gece 03:00", 240 to "Gece 04:00", 300 to "Sabah 05:00")

    fun label(v: Int = Db.dayStart): String = OPTIONS.firstOrNull { it.first == v }?.second ?: "Kalkışınla (${PrayerTimes.hhmm(v)})"

    private val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    private var imsakKey = ""; private var imsakDk = 4 * 60

    /** Bugünün başlangıcı: gece yarısından dakika */
    fun startMin(c: Calendar = Calendar.getInstance()): Int {
        val s = Db.dayStart
        if (s >= 0) return s.coerceIn(0, 18 * 60)
        return imsakMin(c)
    }
    /** Sabah yatıp gündüz uyuyan: günü kendi kalkışıyla başlar ([OPTIONS] dışındaki saatler) */
    fun kalkisla(): Boolean = Db.dayStart > 6 * 60
    fun imsakMin(c: Calendar = Calendar.getInstance()): Int {
        if (!Db.featPrayer || !Db.hasLocation) return 4 * 60
        val k = fmt.format(c.time) + Db.lat + Db.lon + Db.offsetsText
        if (k != imsakKey) {
            imsakDk = runCatching { PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)[0] }.getOrDefault(4 * 60).coerceIn(2 * 60, 7 * 60)
            imsakKey = k
        }
        return imsakDk
    }

    /** Mantıksal günün tarihi (gün başlamadan önceki gece saatleri önceki güne aittir) */
    fun key(offset: Int = 0): String {
        val c = Calendar.getInstance()
        if (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) < startMin(c)) c.add(Calendar.DAY_OF_MONTH, -1)
        c.add(Calendar.DAY_OF_MONTH, -offset)
        return synchronized(fmt) { fmt.format(c.time) }
    }

    /** Mantıksal günün başladığı an */
    fun startMs(): Long {
        val c = Calendar.getInstance()
        val nowMin = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val s = startMin(c)
        if (nowMin < s) c.add(Calendar.DAY_OF_MONTH, -1)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis + startMin(c) * 60_000L
    }
}
