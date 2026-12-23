package com.humam.sade

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Planlama, bildirim ve Ahiret Yolum incelemesinde bulunan hatalar */
class AnalizTest : DbTestBase() {
    @Test fun dersSuresiHaktanDusmez() {
        val p = "com.google.android.youtube"
        val saat = IntArray(24).also { it[10] = 60; it[20] = 20 }                 // 60 dk ders, 20 dk boş vakit; hak 30
        fun an(w: Map<String, Int>) = (1..7).map { Rhythm.DayData(it % 7, it, mapOf(p to saat), work = w) }.let {
            Smart.Analysis(7, 0, 80, 1, 1, 20, DoubleArray(24), 0, 0, 0, emptyList(), emptyList(), emptyList(), it) }
        val prev = JSONObject().put("apps", JSONArray().put(JSONObject().put("p", p).put("to", 30)))
        Smart.stage = 1
        assertEquals("ders oturumuysa hafta tutmuştur", 2, Smart.nextStage(an(mapOf(p to 60)), prev))
        assertEquals("boş vakitse tutmamıştır", 0, Smart.nextStage(an(emptyMap()), prev))
        assertEquals(mapOf(p to 20L), Stats.net(mapOf(p to 80L), mapOf(p to 60L)))
    }

    @Test fun oturumGecmisi() {
        val t = now()
        Db.addWorkSession("a.b", t - 70 * 24 * HOUR, t - 70 * 24 * HOUR + HOUR)
        Db.addWorkSession("a.b", t, t + HOUR)
        assertEquals("eski kayıt silinir", 1, Db.workBetween(0, Long.MAX_VALUE).size)
        Db.closeWorkSession("a.b", t + 10 * MIN)
        assertEquals("erken biten oturum kısalır", t + 10 * MIN, Db.workBetween(t, t + HOUR).single().third)
        assertTrue(Db.workBetween(t + 20 * MIN, t + HOUR).isEmpty())
    }

    @Test fun hedefBuyuyunceSeriBozulmaz() {
        Yol.init(ctx)
        Yol.setNum("kuranGoal", 2)
        for (i in 1..9) Yol.edit(Yol.dayKey(i)) { it.put("kuran", 2) }
        assertEquals(9, Yol.streak("kuran"))
        Yol.setNum("kuranGoal", 3)
        assertEquals("geçmiş günler eski hedefle sayılır", 9, Yol.streak("kuran"))
        assertEquals(false, Yol.met("kuran", JSONObject().put("kuran", 2)))        // bugün yeni hedef geçerli
    }

    @Test fun orucHatirlatmasi() {
        assertTrue(Yol.nafileOlur(5, 0))
        assertFalse("Ramazan", Yol.nafileOlur(12, 8)); assertFalse("Ramazan Bayramı", Yol.nafileOlur(1, 9))
        assertFalse("Kurban Bayramı", Yol.nafileOlur(13, 11)); assertTrue("Arefe", Yol.nafileOlur(9, 11))
    }
}
