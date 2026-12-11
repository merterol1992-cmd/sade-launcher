package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gün seçimli kategori hakkı ve veli PIN'i */
class VeliTest : DbTestBase() {
    private val IG = "com.instagram.android"

    @Test fun everyDayByDefault() {
        assertEquals(127, Db.catDays(Auto.GAME))
        assertTrue(Veli.open(Auto.GAME))
    }

    @Test fun closedTodayBlocks() {
        val t = Veli.todayIdx()
        Db.setCatDays(Auto.SOCIAL, 127 and (1 shl t).inv())
        assertFalse(Veli.open(Auto.SOCIAL))
        val d = Policy.decide(ctx, IG, now())
        assertTrue("$d", d is Policy.Decision.Block && d.reason.contains("bugün kapalı"))
        assertTrue(Veli.closedReason(Auto.SOCIAL).contains("Yarın açılıyor"))
    }

    @Test fun parentGrantOpensClosedDay() {
        Db.setCatDays(Auto.SOCIAL, 0)
        Db.setGrant(IG, now() + 30 * MIN)
        assertTrue(Policy.decide(ctx, IG, now()) !is Policy.Decision.Block)
    }

    @Test fun neverOpenHasNoNextDay() {
        Db.setCatDays(Auto.GAME, 0)
        assertNull(Veli.nextOpen(Auto.GAME))
        assertEquals("Oyun bugün kapalı.", Veli.closedReason(Auto.GAME))
    }

    @Test fun addingDaysWaitsUntilTomorrow() {
        Db.setCatDays(Auto.GAME, 96)
        Db.setCatDaysTomorrow(Auto.GAME, 127)
        assertEquals(96, Db.catDays(Auto.GAME))
        assertEquals(127, Db.catDaysPending(Auto.GAME))
    }

    @Test fun daysText() {
        assertEquals("hafta sonu", Veli.daysText(96))
        assertEquals("hafta içi", Veli.daysText(31))
        assertEquals("Pzt, Çar", Veli.daysText(5))
    }

    @Test fun firstCategoryAsksParentOnlyWithPin() {
        assertFalse(Policy.decide(ctx, IG, now()) is Policy.Decision.Block)
        Db.setPin("1234")
        val d = Policy.decide(ctx, IG, now())
        assertTrue("$d", d is Policy.Decision.Block && d.reason.startsWith("İlk "))
        Veli.setAsked(Auto.SOCIAL)
        assertFalse(Policy.decide(ctx, IG, now()) is Policy.Decision.Block)
    }

    @Test fun recoveryCodeResetsPin() {
        Db.setPin("1234")
        val code = Db.newRecovery()
        assertFalse(Db.checkRecovery("AAAA-AAAA"))
        assertTrue(Db.checkRecovery(code.lowercase()))
        Db.setPin(null)
        assertFalse(Db.pinOn)
        assertFalse(Db.checkRecovery(code))
    }

    @Test fun correctPinOpensParentWindow() {
        Veli.unlockedUntil = 0L
        Db.setPin("1234")
        assertFalse(Veli.parentNow())
        assertFalse(Db.checkPin("0000"))
        assertFalse(Veli.parentNow())
        assertTrue(Db.checkPin("1234"))
        assertTrue(Veli.parentNow())
        assertTrue(Db.pinAt > 0)
    }

    @Test fun veliLogNewestFirst() {
        Db.logVeli("bir"); Db.logVeli("iki")
        assertTrue(Db.veliLog.first().endsWith("iki"))
        assertNotNull(Db.veliLog.getOrNull(1))
    }
}
