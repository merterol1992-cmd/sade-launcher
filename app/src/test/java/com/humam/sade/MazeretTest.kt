package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MazeretTest : DbTestBase() {
    private fun hazirla() { Yol.init(ctx); Db.lat = 41.0; Db.lon = 29.0; Db.featYol = true; Yol.setFlag("namaz", true); Yol.setNum("namazSet", 31)
        // "yol" deposu testler arasında ortak: önceki testin günleri silinir
        for (d in 0..40) Yol.edit(Yol.dayKey(d)) { o -> o.keys().asSequence().toList().forEach { o.remove(it) } } }

    @Test fun kazayaYazilmazVeGeriAlinir() {
        hazirla()
        val dun = Yol.dayKey(1)
        Yol.edit(dun) { o -> for (i in 0..4) { o.put("q$i", true); o.put("qa$i", true) } }; Db.setFlagInt("kaza", 12)
        Mazeret.choose(true); Mazeret.start(Gun.startMs() - 24 * HOUR, false)
        assertTrue(Mazeret.active); assertEquals(5, Mazeret.count(Yol.day(dun))); assertEquals(7, Db.flagInt("kaza"))
        assertEquals(5, Mazeret.count(Yol.day())); assertEquals(null, Yol.met("namaz", Yol.day()))
        Db.setFlagStr("kazaAutoFrom", Yol.dayKey(5)); Db.setFlag("kazaFix1", true); Yol.autoKaza()
        assertEquals("kazaya yazılmaz", 7, Db.flagInt("kaza"))
    }

    /** Vakit çıkmadan bittiyse o vakit kılınır; bitmeden çıkan vakitler düşer */
    @Test fun bitinceIcindekiVakitKilinir() {
        hazirla(); val key = Yol.dayKey()
        Mazeret.start(Gun.startMs(), false); assertEquals(5, Mazeret.count(Yol.day()))
        Mazeret.end(Mazeret.endMs(key, 1) - MIN)                       // öğle vakti çıkmadan bir dakika önce bitti
        val o = Yol.day()
        assertTrue(o.optBoolean("m0")); for (i in 1..4) assertFalse("vakit $i", o.optBoolean("m$i"))
        assertFalse(Mazeret.active)
    }

    @Test fun kilinanNamazaDokunmaz() {
        hazirla(); Yol.edit { it.put("f0", true) }
        Mazeret.start(Gun.startMs(), false)
        assertTrue(Yol.day().optBoolean("f0")); assertFalse(Yol.day().optBoolean("m0")); assertEquals(true, Yol.met("namaz", Yol.day()))
    }

    @Test fun seriDurur() {
        hazirla()
        for (d in 1..9) Yol.edit(Yol.dayKey(d)) { o -> for (i in 0..4) if (d in 3..6) o.put("m$i", true) else o.put("f$i", true) }
        assertEquals(5, Yol.streak("namaz"))
        assertEquals(5, Rehber.namazStats(9)[0].total)
    }

    @Test fun beklemeEtkisi() {
        assertEquals(5, Etki.step(Etki.Oran(2, 3))); assertEquals(0, Etki.step(Etki.Oran(8, 6))); assertEquals(5, Etki.step(Etki.Oran(4, 12)))
        assertEquals(0, Etki.step(Etki.Oran(1, 24))); assertTrue(Etki.useless(Etki.Oran(1, 24))); assertFalse(Etki.useless(Etki.Oran(0, 9)))
        repeat(3) { Etki.cancel("a.b") }; Etki.enter("a.b"); assertEquals(75, Etki.of("a.b").pct)
    }

    @Test fun yalnizIsSaatindeGerekli() {
        val p = Smart.Profile(role = 1); p.needed += setOf("yt", "wa"); p.needWork += "yt"
        val q = Smart.Profile.from(p.toJson())
        assertTrue(q.neededIn("yt", Smart.T_WORK)); assertFalse(q.neededIn("yt", Smart.T_BED)); assertTrue(q.neededIn("wa", Smart.T_BED)); assertFalse(q.neededIn("x", Smart.T_WORK))
        q.role = 3; assertTrue("işi yoksa her zaman", q.neededIn("yt", Smart.T_OTHER))
        // eski kayıtta alan yok: hepsi her zaman gerekli
        val eski = p.toJson().apply { remove("nw") }; assertTrue(Smart.Profile.from(eski).neededIn("yt", Smart.T_BED))
    }

    /** İşaretlemeyi unutmak "yapmadı" değildir */
    @Test fun unutulanGunHafifletmez() {
        hazirla(); Yol.setFlag("zikir", true); Yol.setText("zikir", "Salavat = 10")
        for (d in 1..7) Yol.edit(Yol.dayKey(d)) { o -> if (d <= 4) o.put("z0", 10) else { o.put("q0", true); o.put("qa0", true) } }
        assertEquals(1f, Ahiret.metRate("zikir", 7), 0.001f)
        for (d in 5..7) Yol.edit(Yol.dayKey(d)) { it.put("dua", true) }   // o gün işaretleme yapılmış, zikir yok
        assertEquals(4f / 7, Ahiret.metRate("zikir", 7), 0.001f)
        assertFalse(Yol.touched(org.json.JSONObject("{\"qa1\":true,\"m2\":true}")))
    }
}
