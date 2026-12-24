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

    private fun plan() { Db.setFlagStr("smartPlan", "{\"stage\":1}"); assertTrue(Smart.current != null) }

    @Test fun plansizdaKurallarKalkar() {
        uyku(); assertTrue(d() is Policy.Decision.Block); Db.edit("a.b") { it.block = true }
        Vicdan.basla(-1)
        val f = d(); assertTrue(f is Policy.Decision.Friction && !f.workOnly && f.over == null); assertTrue(d("a.b") is Policy.Decision.Friction)
        assertTrue("sıradan uygulama sorulmaz", d("com.android.settings") is Policy.Decision.Allow)
        Vicdan.enter(IG); assertTrue(d() is Policy.Decision.Allow)
        Vicdan.left(IG, now() - Vicdan.GRACE - 1000); assertTrue("çıkıp dönünce yeniden sorar", d() is Policy.Decision.Friction)
        plan(); assertFalse("plan kurulunca süresiz mola biter", Vicdan.acik); assertTrue(d() is Policy.Decision.Block)
    }

    @Test fun planliMolaSureliVeUykudaKapali() {
        plan(); Vicdan.basla(30); assertTrue("en çok 7 gün", Vicdan.acik); assertTrue(Vicdan.durum().startsWith("7 gün"))
        assertTrue(d() is Policy.Decision.Friction); uyku(); assertFalse("uykuda kural sürer", Vicdan.on); assertTrue(d() is Policy.Decision.Block)
        assertEquals(30, Vicdan.kalanGun()); assertEquals(0, Vicdan.kalanGun(now() + 30 * 24 * HOUR))
        Vicdan.bitir(); assertFalse(Vicdan.acik); assertTrue(Vicdan.bittiAt() > 0)
        Vicdan.basla(7, now() - 8 * 24 * HOUR); assertFalse("kendiliğinden biter", Vicdan.acik); assertTrue(Vicdan.bitisMesaji(ctx) != null); assertEquals("bir kez söylenir", null, Vicdan.bitisMesaji(ctx))
        assertEquals(listOf(5, 10, 30), listOf(0, 1, 20).map { Vicdan.bekle(it) })
    }

    @Test fun planiDurdurmakKisaYolDegil() {
        Vicdan.basla(-1); plan(); Smart.stop(); assertTrue(Smart.current == null)
        assertFalse("eski süresiz hâl canlanmaz", Vicdan.acik); Vicdan.basla(-1); assertFalse("30 gün süresiz kapatma yok", Vicdan.acik)
        Vicdan.basla(7); assertTrue("mola verilebilir", Vicdan.on); assertEquals(30, Vicdan.kalanGun())
        Vicdan.planDurdu(now() - 31 * 24 * HOUR); assertFalse(Vicdan.korumali()); Vicdan.basla(-1); assertTrue(Vicdan.on)
    }

    @Test fun elleBaslatilanModVePin() {
        Vicdan.basla(-1); Policy.startSilence(30, false); assertTrue(d() is Policy.Decision.Block); Policy.endSilence()
        assertTrue(Vicdan.on); Db.setPin("1234"); assertFalse("veli PIN'i varken geçersiz", Vicdan.on)
    }

    @Test fun medyaGecedeTekTur() {
        uyku(); Medya.ac(180); assertEquals("üst sınır", 30, Medya.dk)
        val f = d(); assertTrue(f is Policy.Decision.Friction && f.workOnly)
        Medya.addNight(5); assertEquals(5, Medya.nightLeft()); Medya.addNight(5); assertTrue(d() is Policy.Decision.Block)
        Db.setSession(IG, now(), now() + 5 * MIN); Db.setWork(IG, true); assertTrue("başlamış iş oturumu sürer", d() is Policy.Decision.Allow)
        assertFalse(Medya.night("com.whatsapp", Policy.current().mode))
    }

    @Test fun medyaTurlari() {
        Medya.ac(20); var t = now()
        fun izle(n: Int): List<Medya.Tur> = (1..n).map { t += 30_000; Medya.watch(30_000, t) }
        val a = izle(20)                                                         // 20 × 30 sn = 10 dk
        assertEquals(1, a.count { it == Medya.Tur.AZ_KALDI }); assertEquals(Medya.Tur.SIMDI_BITTI, a.last()); assertEquals(600, Medya.usedSec())
        assertEquals("ara dolmadan yeni tur yok", Medya.Tur.KAPALI, izle(1)[0])
        t += Medya.ARA * MIN; assertEquals(Medya.Tur.ACIK, izle(1)[0]); izle(19); assertEquals("günlük süre doldu", 0, Medya.leftMin())
        t += Medya.ARA * MIN; assertEquals(Medya.Tur.KAPALI, izle(1)[0])
        Medya.watch(500_000, t); assertEquals("uzun ara izleme sayılmaz", 1200, Medya.usedSec())
    }
}
