package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Engeller kapalı kipi ve "işim sosyal medya" */
class VicdanTest : DbTestBase() {
    private val IG = "com.instagram.android"
    private fun d(p: String = IG) = Policy.decide(ctx, p, now())
    private fun uyku() { Db.modes.removeAll { it.id == 4 }; Db.modes += Mode(4, "Uyku").apply { block.add(IG); dnd = true }; Db.schedule.clear()
        for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, 4) }

    @Test fun engellerKalkarHatirlatmaKalir() {
        uyku(); assertTrue(d() is Policy.Decision.Block)
        Db.edit("a.b") { it.block = true }
        Vicdan.set(true)
        val f = d(); assertTrue(f is Policy.Decision.Friction && !f.workOnly && f.over == null)
        assertTrue("kendi engellediği de yalnız sorar", d("a.b") is Policy.Decision.Friction)
        assertTrue("sıradan uygulama sorulmaz", d("com.android.settings") is Policy.Decision.Allow)
        Vicdan.enter(IG); assertTrue(d() is Policy.Decision.Allow)
        Vicdan.left(IG, now() - Vicdan.GRACE - 1000); assertTrue("çıkıp dönünce yeniden sorar", d() is Policy.Decision.Friction)
        Vicdan.set(false); assertTrue("açınca kurallar aynen döner", d() is Policy.Decision.Block)
    }

    @Test fun elleBaslatilanModVePin() {
        Vicdan.set(true); Policy.startSilence(30, false); assertTrue(d() is Policy.Decision.Block); Policy.endSilence()
        assertTrue(Vicdan.on); Db.setPin("1234"); assertFalse("veli PIN'i varken geçersiz", Vicdan.on)
    }

    @Test fun medyaGecedeYirmiDakika() {
        uyku(); Medya.on = true; Medya.dk = 180; assertTrue("iş hakkı videoya yeter", Db.workCap >= 180)
        val f = d(); assertTrue(f is Policy.Decision.Friction && f.workOnly)
        Medya.addNight(5); assertEquals(15, Medya.nightLeft()); Medya.addNight(15); assertEquals(0, Medya.nightLeft())
        assertTrue(d() is Policy.Decision.Block)
        Db.setSession(IG, now(), now() + 5 * MIN); Db.setWork(IG, true); assertTrue("başlamış iş oturumu sürer", d() is Policy.Decision.Allow)
        assertTrue("video dışı uygulama etkilenmez", !Medya.night("com.whatsapp", Policy.current().mode))
    }

    @Test fun medyaSuresiSayilir() {
        Medya.on = true; Medya.dk = 30; Medya.watch(20_000); Medya.watch(500_000); assertEquals(25, Medya.usedSec()); assertEquals(30, Medya.leftMin())
        Db.logAdd("medyaSn", 1800); assertEquals(0, Medya.leftMin())
    }
}
