package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Test

/** Akıllı planın gün haritası: molalar, serbest saatler ve sınırları, gece çalışma. Android gerektirmez. */
class GridTest {
    private fun h(hh: Int, mm: Int = 0) = hh * 60 + mm
    private val MON = 0; private val SAT = 5

    /** Hafta içi 08:30–15:30 çalışan, 07:00–23:00 uyanık */
    private fun worker(windows: Int = 0) = Smart.Profile(role = 1, workDays = 0x1F, workStart = h(8, 30), workEnd = h(15, 30),
        wake = h(7), sleep = h(23), windows = windows, socialMin = 60, tempo = 1)

    // ---------------------------------------------------------------- molalar (bildirilen: öğle arası herkeste 12–13 değil)

    @Test fun breakIsNotWork() {
        val p = worker().apply { breaks += intArrayOf(h(13), h(14)); brSet = true }
        val g = Smart.grid(p, MON)
        assertEquals(Smart.T_WORK, g[h(12, 30)]); assertEquals(Smart.T_OTHER, g[h(13, 30)]); assertEquals(Smart.T_WORK, g[h(14, 30)])
    }

    @Test fun breakWindowIsFree() {
        val p = worker(windows = 2).apply { breaks += intArrayOf(h(13), h(14)); brSet = true }
        val g = Smart.grid(p, MON)
        assertEquals(Smart.T_SOCIAL, g[h(13, 30)]); assertEquals(Smart.T_WORK, g[h(12, 30)])
    }

    @Test fun noBreakDoesNotPierceWork() {
        val p = worker(windows = 2).apply { brSet = true }
        assertEquals(Smart.T_WORK, Smart.grid(p, MON)[h(12, 30)])
        assertEquals(Smart.T_SOCIAL, Smart.grid(p, SAT)[h(12, 30)])           // izin günü öğle serbest
    }

    @Test fun legacyLunchStillWorks() {
        val p = worker(windows = 2)                                             // mola sorusu yokken kurulmuş eski profil
        assertEquals(Smart.T_SOCIAL, Smart.grid(p, MON)[h(12, 30)])
    }

    @Test fun multipleBreaks() {
        val p = worker().apply { breaks += intArrayOf(h(10), h(10, 15)); breaks += intArrayOf(h(13), h(14)); brSet = true }
        val g = Smart.grid(p, MON)
        assertEquals(Smart.T_OTHER, g[h(10, 5)]); assertEquals(Smart.T_WORK, g[h(10, 20)])
    }

    // ---------------------------------------------------------------- serbest saatlerin sınırları

    @Test fun eveningWindowStopsBeforeBed() {
        val p = worker(windows = 8).apply { winT[6] = h(21); winT[7] = h(23, 30) }
        val g = Smart.grid(p, MON)
        assertEquals(Smart.T_SOCIAL, g[h(21, 30)])
        assertEquals(Smart.T_BED, g[h(22, 30)])                                // yatmadan önceki saat serbest olamaz
        assertEquals(Smart.T_SLEEP, g[h(23, 15)])                              // uyku her şeyin üstünde
    }

    @Test fun breakfastSkipsFirst15Minutes() {
        val p = worker(windows = 1).apply { winT[0] = h(7); winT[1] = h(8) }
        val g = Smart.grid(p, SAT)
        assertEquals(Smart.T_MORNING, g[h(7, 5)]); assertEquals(Smart.T_SOCIAL, g[h(7, 20)])
    }

    @Test fun customWindowCannotPierceWork() {
        val p = worker(windows = 4).apply { winT[4] = h(14); winT[5] = h(17) }
        val g = Smart.grid(p, MON)
        assertEquals(Smart.T_WORK, g[h(14, 30)]); assertEquals(Smart.T_SOCIAL, g[h(16)])
    }

    @Test fun clippedMinutesCounted() {
        val p = worker(windows = 8).apply { winT[6] = h(21); winT[7] = h(23, 30) }
        assertEquals(90, Smart.clipped(p, 3))                                  // 22:00–23:30 kırpılır
    }

    @Test fun defaultWindowsNotClipped() = assertEquals(0, Smart.clipped(worker(windows = 8), 3))

    @Test fun returnWindowFollowsWorkEnd() {
        val g = Smart.grid(worker(windows = 4), MON)
        assertEquals(Smart.T_SOCIAL, g[h(16)]); assertEquals(Smart.T_OTHER, g[h(18)])
    }

    // ---------------------------------------------------------------- uyku

    @Test fun sleepLength() {
        assertEquals(480, Smart.sleepLen(worker()))
        assertEquals(240, Smart.sleepLen(worker().apply { wake = h(3) }))
        assertEquals(480, Smart.sleepLen(worker().apply { sleep = h(1); wake = h(9) }))
    }

    @Test fun lateSleeperBedHourBeforeMidnight() {
        val g = Smart.grid(worker().apply { sleep = h(0, 30); wake = h(8) }, SAT)
        assertEquals(Smart.T_BED, g[h(23, 45)]); assertEquals(Smart.T_SLEEP, g[h(1)]); assertEquals(Smart.T_MORNING, g[h(8, 30)])
    }

    // ---------------------------------------------------------------- gece çalışan

    private fun nightWorker() = Smart.Profile(role = 1, workDays = 0x7F, workStart = h(22), workEnd = h(6),
        wake = h(15), sleep = h(8), windows = 0, socialMin = 60, tempo = 1).apply { shift = 1 }

    @Test fun nightShiftWorkCrossesMidnight() {
        val g = Smart.grid(nightWorker(), MON)
        assertEquals(Smart.T_WORK, g[h(23)]); assertEquals(Smart.T_WORK, g[h(3)])
    }

    @Test fun nightShiftSleepsDuringDay() {
        val g = Smart.grid(nightWorker(), MON)
        assertEquals(Smart.T_SLEEP, g[h(10)]); assertEquals(Smart.T_MORNING, g[h(15, 30)]); assertEquals(Smart.T_BED, g[h(7, 30)])
    }

    @Test fun profileRoundTrip() {
        val p = nightWorker().apply { breaks += intArrayOf(h(2), h(2, 30)); brSet = true; winT[6] = h(19); shifts += intArrayOf(1, 2, 3, 4) }
        val q = Smart.Profile.from(p.toJson())
        assertEquals(p.toJson().toString(), q.toJson().toString())
    }
}
