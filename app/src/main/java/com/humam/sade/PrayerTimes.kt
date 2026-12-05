package com.humam.sade

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Çevrimdışı namaz vakti hesabı (PrayTimes.org algoritması).
 * Parametreler Diyanet'e göre: İmsak 18°, Yatsı 17°, İkindi asr-ı evvel (gölge = 1 boy).
 * Temkin dakikaları Prefs.offsets'ten eklenir.
 * Beklenen sapma: Diyanet takvimine göre çoğu gün 0-2 dk.
 */
object PrayerTimes {
    val NAMES = arrayOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı")

    class Next(val name: String, val minuteOfDay: Int, val minutesLeft: Int)

    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1.0 / x))
    private fun fix(a: Double, b: Double) = a - b * floor(a / b)

    private fun julian(year0: Int, month0: Int, day: Int): Double {
        var y = year0
        var m = month0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private class Sun(val decl: Double, val eqt: Double)

    private fun sun(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fix(ra, 24.0)
        val decl = darcsin(dsin(e) * dsin(l))
        return Sun(decl, eqt)
    }

    /** Gece yarısından itibaren dakika cinsinden 6 vakit. */
    fun compute(day: Calendar, lat: Double, lng: Double, offsets: IntArray): IntArray {
        val jDate = julian(
            day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH)
        ) - lng / (15.0 * 24.0)

        val noon = (day.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
        }
        val tz = TimeZone.getDefault().getOffset(noon.timeInMillis) / 3600000.0

        fun midDay(t: Double): Double = fix(12 - sun(jDate + t / 24.0).eqt, 24.0)

        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jDate + t / 24.0).decl
            val x = ((-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat)))
                .coerceIn(-1.0, 1.0)
            val h = darccos(x) / 15.0
            return midDay(t) + if (ccw) -h else h
        }

        fun asr(t: Double): Double {
            val decl = sun(jDate + t / 24.0).decl
            val angle = -darccot(1.0 + dtan(abs(lat - decl)))
            return angleTime(angle, t, false)
        }

        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            t = doubleArrayOf(
                angleTime(18.0, t[0], true),
                angleTime(0.833, t[1], true),
                midDay(t[2]),
                asr(t[3]),
                angleTime(0.833, t[4], false),
                angleTime(17.0, t[5], false)
            )
        }
        return IntArray(6) { i ->
            val hours = t[i] + tz - lng / 15.0
            floor(hours * 60.0 + 0.5).toInt() + offsets[i]
        }
    }

    fun next(lat: Double, lng: Double, offsets: IntArray): Next {
        val now = Calendar.getInstance()
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val today = compute(now, lat, lng, offsets)
        for (i in 0 until 6) {
            if (today[i] > nowMin) return Next(NAMES[i], today[i], today[i] - nowMin)
        }
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val imsak = compute(tomorrow, lat, lng, offsets)[0]
        return Next(NAMES[0], imsak, 1440 - nowMin + imsak)
    }

    fun hhmm(m: Int): String = String.format(Locale.US, "%02d:%02d", (m / 60) % 24, m % 60)

    /** Bitiş saati için: 1440 → "24:00" */
    fun hhmmEnd(m: Int): String = if (m == 1440) "24:00" else hhmm(m)

    fun remaining(m: Int): String = if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
}
