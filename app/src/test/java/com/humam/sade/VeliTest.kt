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

    @Test fun pinTekIsIcinAyarAcikKalmaz() {
        Veli.unlockedUntil = 0L
        Db.setPin("1234")
        assertFalse(Veli.parentNow())
        assertFalse(Db.checkPin("0000"))
        assertFalse(Veli.parentNow())
        assertTrue(Db.checkPin("1234"))
        assertFalse("tek onay başka işleri açmaz", Veli.parentNow())
        Veli.ac(); assertTrue(Veli.parentNow()); Veli.kapat(); assertFalse(Veli.parentNow())
        assertTrue(Db.pinAt > 0)
    }

    @Test fun sistemCokmesiUygulamaninDegil() {
        assertTrue(Crash.sistem(RuntimeException(android.os.DeadSystemException())))
        assertFalse(Crash.sistem(IllegalStateException(NullPointerException())))
        assertTrue("Meet sorulmaz", Auto.bilinen("com.google.android.apps.tachyon"))
    }

    @Test fun uykuDegisikligiGevsetmeSayilir() {
        fun p(s: Int, w: Int) = Smart.Profile(sleep = s, wake = w)
        assertEquals(0, Smart.uykuAcilan(p(1380, 420), p(1380, 420)))
        assertEquals("geç yatma", 60, Smart.uykuAcilan(p(1380, 420), p(0, 420)))
        assertEquals("erken kalkma", 30, Smart.uykuAcilan(p(1380, 420), p(1380, 390)))
        assertEquals("kaydırma", 60, Smart.uykuAcilan(p(1380, 420), p(0, 480)))
        assertEquals("uzatmak serbest", 0, Smart.uykuAcilan(p(1380, 420), p(1320, 450)))
    }

    @Test fun veliTaslagiKaydedinceUygulanir() {
        Db.setPin("1234"); val x = "com.google.android.youtube"
        val t = VeliKural.Taslak(); t.uyg[x] = VeliKural.KAPALI; t.gun[Auto.GAME] = 96
        assertEquals("kaydetmeden kural yok", VeliKural.YOK, VeliKural.durum(x))
        assertEquals(2, t.degisenler { it }.size)
        Db.setGrant(x, System.currentTimeMillis() + 600_000)
        assertFalse(t.uygula()); assertEquals(VeliKural.KAPALI, VeliKural.durum(x)); assertEquals(96, Db.catDays(Auto.GAME))
        assertTrue("eski izin de biter", Policy.decide(ctx, x) is Policy.Decision.Block)
        Db.setGrant(x, System.currentTimeMillis() + 600_000)
        assertTrue("veli onayı kapalı uygulamayı da açar", Policy.decide(ctx, x) is Policy.Decision.Allow)
        assertTrue(t.degisenler { it }.isEmpty())
        VeliKural.yaz(x, 30); assertEquals(30, VeliKural.durum(x)); assertFalse(Db.cfg(x).block)
    }

    @Test fun veliLogNewestFirst() {
        Db.logVeli("bir"); Db.logVeli("iki")
        assertTrue(Db.veliLog.first().endsWith("iki"))
        assertNotNull(Db.veliLog.getOrNull(1))
    }
}
