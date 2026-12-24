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
        for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, 4); Db.setFlag("elTakvim", true) }

    private fun plan() { Db.setFlagStr("smartPlan", "{\"stage\":1}"); assertTrue(Smart.current != null) }

    private val DAY = 24 * HOUR
    /** Bütün gün süren plan modu */
    private fun planModu(uyku: Boolean): Int { val id = (0..5000).first { Smart.isPlanMode(it) }; Db.modes += Mode(id, "Plan").apply { block.add(IG); dnd = uyku }
        Db.schedule.clear(); for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, id); return id }

    @Test fun plansizHerSeyBekletmeli() {
        Db.schedule.clear(); Db.schedule += Slot(127, 0, 1439, 1); Db.mode(1)!!.block.add(IG)
        assertTrue(Plansiz.aktif); assertEquals("eski takvim sayılmaz", 0, Policy.current().mode.id)
        assertTrue(d() is Policy.Decision.Friction); Db.setCatRule(Auto.SOCIAL, 0); assertTrue("elle serbest bırakılamaz", d() is Policy.Decision.Friction)
        assertTrue("tarayıcı niyet sorar", d("com.android.chrome") is Policy.Decision.Friction && Oturum.niyetNow("com.android.chrome"))
        Oturum.start("com.android.chrome", 15, work = false, link = true); assertTrue(d("com.android.chrome") is Policy.Decision.Allow)
        assertTrue("sıradan uygulama açık", d("com.android.settings") is Policy.Decision.Allow)
        plan(); assertFalse(Plansiz.aktif); assertTrue(d("com.android.chrome").let { it is Policy.Decision.Friction } == false || Db.sessionActive("com.android.chrome", now()))
    }

    @Test fun veliTakvimiSurer() {
        Db.schedule.clear(); for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, 1); Db.mode(1)!!.block.add(IG)
        Db.setPin("1234"); assertFalse(Plansiz.aktif); assertEquals(1, Policy.scheduled().mode.id)
        Vicdan.basla(Vicdan.TAM); assertFalse("PIN varken ara yok", Vicdan.acik)
    }

    @Test fun molaHaklariIkiyeKatlar() {
        plan(); planModu(false); Db.setCatLimit(Auto.SOCIAL, 30); Db.edit(IG) { it.limit = 20 }
        assertTrue((d() as Policy.Decision.Friction).over != null)
        Vicdan.basla(Vicdan.BIR); assertTrue(Vicdan.mola); assertEquals(60, Policy.catLimit(Auto.SOCIAL)); assertEquals(40, Policy.limitOf(IG)); assertEquals("ayar değişmez", 30, Db.catLimit(Auto.SOCIAL))
        assertTrue("kapalı saat bekletmeli", (d() as Policy.Decision.Friction).over == null)
        assertEquals(2, Vicdan.katAt(now() - HOUR, now() + HOUR)); assertEquals(1, Vicdan.katAt(now() - 3 * DAY, now() - 2 * DAY))
        Vicdan.bitir(); assertEquals(30, Policy.catLimit(Auto.SOCIAL)); assertTrue((d() as Policy.Decision.Friction).over != null)
        Smart.stop(); Vicdan.basla(Vicdan.YEDI); assertFalse("plansız mola yok", Vicdan.mola)
    }

    @Test fun molaUykuyuDegistirmez() { plan(); planModu(true); val once = d(); Vicdan.basla(Vicdan.YEDI); assertEquals(once::class, d()::class); assertTrue(d() is Policy.Decision.Block) }

    @Test fun silesimTamamenKapatir() {
        plan(); planModu(true); Db.edit("a.b") { it.block = true }; Vicdan.basla(Vicdan.TAM)
        assertTrue(Vicdan.tam && !Vicdan.mola); assertTrue(d() is Policy.Decision.Allow); assertTrue(d("a.b") is Policy.Decision.Allow); assertEquals(0, Policy.current().mode.id)
        Policy.startSilence(30, false); assertTrue("elle başlatılan sürer", d() is Policy.Decision.Block); Policy.endSilence()
        Vicdan.bitir(); assertTrue(d() is Policy.Decision.Block); assertTrue("plan silinmedi", Smart.current != null)
        Vicdan.basla(Vicdan.TAM, now() - 8 * DAY); assertFalse("kendiliğinden biter", Vicdan.acik); assertTrue(Vicdan.bitisMesaji(ctx) != null); assertEquals(null, Vicdan.bitisMesaji(ctx))
    }

    @Test fun araHaklari() {
        val t = now(); assertEquals(0, Vicdan.kalanGun(Vicdan.BIR, t)); Vicdan.basla(Vicdan.BIR, t); assertEquals("ayda iki", 0, Vicdan.kalanGun(Vicdan.BIR, t))
        Vicdan.basla(Vicdan.BIR, t + 5 * DAY); assertEquals(25, Vicdan.kalanGun(Vicdan.BIR, t + 5 * DAY)); assertEquals(0, Vicdan.kalanGun(Vicdan.BIR, t + 30 * DAY))
        assertEquals(0, Vicdan.kalanGun(Vicdan.YEDI, t)); Vicdan.basla(Vicdan.TAM, t); assertEquals("ortak hak", 30, Vicdan.kalanGun(Vicdan.YEDI, t))
    }

    @Test fun medyaGecedeTekTur() {
        uyku(); Medya.ac(180); assertEquals("üst sınır", 60, Medya.adet)
        val f = d(); assertTrue(f is Policy.Decision.Friction && f.workOnly)
        Medya.addNight(5); assertEquals(5, Medya.nightLeft()); Medya.addNight(5); assertTrue(d() is Policy.Decision.Block)
        Db.setSession(IG, now(), now() + 5 * MIN); Db.setWork(IG, true); assertTrue("başlamış iş oturumu sürer", d() is Policy.Decision.Allow)
        assertFalse(Medya.night("com.whatsapp", Policy.current().mode))
    }

    @Test fun medyaTurlari() {
        Medya.ac(40); var t = now()
        fun kaydir(n: Int): List<Medya.Tur> = (1..n).map { t += 1000; Medya.watch(t) }        // hızlı kaydırma da sayılır
        val a = kaydir(20)
        assertEquals(1, a.count { it == Medya.Tur.AZ_KALDI }); assertEquals(Medya.Tur.SIMDI_BITTI, a.last()); assertEquals(20, Medya.used())
        assertEquals("ara dolmadan yeni tur yok", Medya.Tur.KAPALI, kaydir(1)[0]); assertEquals("kapalıyken hak düşmez", 20, Medya.used())
        t += Medya.ARA * MIN; assertEquals(Medya.Tur.SIMDI_BITTI, kaydir(20).last()); assertEquals("günlük hak doldu", 0, Medya.left())
        t += Medya.ARA * MIN; assertEquals(Medya.Tur.KAPALI, kaydir(1)[0])
        plan(); Vicdan.basla(Vicdan.BIR); assertEquals("molada iki katı", 40, Medya.left())
    }

    @Test fun uyariKapaliykenDeSayar() { Db.featReels = false; assertFalse(Db.featReels); Medya.ac(20); assertTrue(Db.featReels) }

    @Test fun medyaEskiDakikadanGecer() { Db.setFlagInt("medyaDk", 10); assertEquals(20, Medya.adet); Db.setFlagInt("medyaDk", 30); assertEquals(60, Medya.adet) }
}
