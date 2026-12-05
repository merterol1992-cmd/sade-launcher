package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Karar motorunun saf (Android'e bağlı olmayan) parçaları. */
class RulesTest {

    // ---------------------------------------------------------------- etkin günlük hak

    @Test fun limitOwnOnly() = assertEquals(40, Policy.effectiveLimit(40, 0))
    @Test fun limitPlanOnly() = assertEquals(60, Policy.effectiveLimit(0, 60))
    @Test fun limitBothTakesSmaller() = assertEquals(30, Policy.effectiveLimit(30, 60))
    @Test fun limitBothTakesSmaller2() = assertEquals(45, Policy.effectiveLimit(90, 45))
    @Test fun limitNone() = assertEquals(0, Policy.effectiveLimit(0, 0))

    // ---------------------------------------------------------------- akıllı planın gün haritası

    private fun student() = Smart.Profile(role = 0, workDays = 0x1F, workStart = 8 * 60 + 30, workEnd = 15 * 60 + 30,
        wake = 7 * 60, sleep = 23 * 60, windows = 8 /* akşam */, socialMin = 60, tempo = 1)

    @Test fun sleepCoversNight() {
        val g = Smart.grid(student(), 0)
        assertEquals(Smart.T_SLEEP, g[23 * 60 + 30])
        assertEquals(Smart.T_SLEEP, g[3 * 60])
        assertEquals(Smart.T_SLEEP, g[6 * 60 + 59])
    }

    @Test fun morningAfterWake() = assertEquals(Smart.T_MORNING, Smart.grid(student(), 0)[7 * 60 + 30])

    @Test fun schoolOnWeekdayOnly() {
        assertEquals(Smart.T_WORK, Smart.grid(student(), 2)[10 * 60])
        assertEquals(Smart.T_OTHER, Smart.grid(student(), 5)[10 * 60])   // cumartesi
    }

    @Test fun bedtimeBeforeSleep() = assertEquals(Smart.T_BED, Smart.grid(student(), 0)[22 * 60 + 30])

    @Test fun eveningWindowIsSocial() = assertEquals(Smart.T_SOCIAL, Smart.grid(student(), 0)[20 * 60])

    @Test fun nonWorkerHasNoWork() {
        val p = student().apply { role = 3 }
        assertEquals(Smart.T_OTHER, Smart.grid(p, 2)[10 * 60])
    }

    @Test fun lateSleeperWrapsMidnight() {
        val p = student().apply { sleep = 1 * 60; wake = 9 * 60 }
        val g = Smart.grid(p, 0)
        assertEquals(Smart.T_BED, g[0 * 60 + 30])
        assertEquals(Smart.T_SLEEP, g[4 * 60])
        assertEquals(Smart.T_OTHER, g[23 * 60])
    }

    // ---------------------------------------------------------------- yoğun saat bulma

    private fun day(i: Int, vararg mins: Pair<Int, Int>): Rhythm.DayData {
        val h = IntArray(24); for ((hour, m) in mins) h[hour] = m
        return Rhythm.DayData(i % 7, i + 1, mapOf("x" to h))
    }

    @Test fun findsConcentratedWindow() {
        val days = (0 until 10).map { day(it, 8 to 50, 9 to 50, 10 to 40, 20 to 10) }
        val w = Rhythm.bestWindow(days, listOf("x"), 0x7F, BooleanArray(24), 0.5, 4)
        assertNotNull(w)
        assertEquals(8, w!!.start)
    }

    @Test fun scatteredHasNoWindow() {
        val days = (0 until 10).map { day(it, *(6..22).map { h -> h to 6 }.toTypedArray()) }
        assertNull(Rhythm.bestWindow(days, listOf("x"), 0x7F, BooleanArray(24), 0.5, 4))
    }

    @Test fun inconsistentWindowRejected() {
        // yoğunluk yalnızca 2 günde: tutarlılık %60'ın altında
        val days = (0 until 10).map { if (it < 2) day(it, 8 to 120, 9 to 120) else day(it, 15 to 5) }
        assertNull(Rhythm.bestWindow(days, listOf("x"), 0x7F, BooleanArray(24), 0.5, 4))
    }
}
