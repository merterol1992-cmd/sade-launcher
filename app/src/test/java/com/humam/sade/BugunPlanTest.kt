package com.humam.sade

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bugünlük plan değişikliği: yeni cevapların bugüne geçişi ve mod numarası kayması. */
class BugunPlanTest : DbTestBase() {
    private val N = BugunPlan.N
    private val CELL = BugunPlan.CELL
    private fun cell(hh: Int, mm: Int = 0) = (hh * 60 + mm) / CELL
    private val DAY = 90; private val SLEEP = 91

    private fun modes() {
        Db.modes.removeAll { it.id == DAY || it.id == SLEEP }
        Db.modes += Mode(DAY, "Gün içi").apply { friction += "com.instagram.android" }
        Db.modes += Mode(SLEEP, "Uyku").apply { block += "com.instagram.android"; dnd = true }
    }

    /** 07:00–23:00 gün içi (bekletmeli), 23:00 sonrası uyku; from..to arası serbest (-1) */
    private fun day(freeFrom: Int = -1, freeTo: Int = -1, sleepAt: Int = cell(23)): IntArray =
        IntArray(N) { i -> when { i in freeFrom until freeTo -> -1; i >= sleepAt || i < cell(7) -> SLEEP; else -> DAY } }

    @Test fun translateMapsOldIdsToNew() {
        val a = intArrayOf(90, 91, -1, 92)
        assertArrayEquals(intArrayOf(95, 96, -1, -1), BugunPlan.translate(a, mapOf(90 to 95, 91 to 96)))
    }

    @Test fun mergeKeepsPastTakesFuture() {
        val old = IntArray(N) { 1 }; val new = IntArray(N) { 2 }
        val m = BugunPlan.mergeFuture(old, new, 12 * 60)
        assertTrue(m[cell(11)] == 1 && m[cell(13)] == 2)
    }

    /** Molayı 12:00'den 13:00'e almak (aynı süre) bugün hemen geçerli olabilir */
    @Test fun movedBreakAdoptsNow() {
        modes()
        assertTrue(BugunPlan.canAdopt(day(cell(12), cell(13)), day(cell(13), cell(14)), 9 * 60))
    }

    @Test fun moreFreeTimeWaitsForTomorrow() {
        modes()
        assertFalse(BugunPlan.canAdopt(day(cell(12), cell(13)), day(cell(12), cell(15)), 9 * 60))
    }

    @Test fun pastFreeTimeDoesNotCount() {
        modes()
        // sabah 8–9 serbestti, saat 10'da yeni plan öğleden sonra 1 saat veriyor: kalan serbest süre aynı değil, artıyor
        assertFalse(BugunPlan.canAdopt(day(cell(8), cell(9)), day(cell(14), cell(15)), 10 * 60))
        // kalan serbest süre aynıysa olur
        assertTrue(BugunPlan.canAdopt(day(cell(14), cell(15)), day(cell(16), cell(17)), 10 * 60))
    }

    @Test fun laterSleepOverOneHourWaits() {
        modes()
        assertFalse(BugunPlan.canAdopt(day(), day(sleepAt = cell(23) + 24), 10 * 60))   // 2 saat geç
        assertTrue(BugunPlan.canAdopt(day(), day(sleepAt = cell(23) + 6), 10 * 60))     // 30 dk geç
    }
}
