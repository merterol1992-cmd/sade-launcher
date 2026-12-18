package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EzberTest : DbTestBase() {

    private fun q() { Quran.load(ctx); Yol.init(ctx); Yol.setText("ezber", "[]"); EzberUi.undo = null }

    @Test fun sureAdiVeAralik() {
        q()
        val mulk = EzberUi.parse("Mülk suresi")!!
        assertEquals(Quran.g(67, 1), mulk.first); assertEquals(Quran.g(67, 30), mulk.last)
        assertEquals(Quran.g(67, 1)..Quran.g(67, 10), EzberUi.parse("mülk 1-10"))
        assertEquals(Quran.g(67, 5)..Quran.g(67, 5), EzberUi.parse("Mülk 5"))
        assertEquals(Quran.g(2, 255)..Quran.g(2, 257), EzberUi.parse("2:255-257"))
        assertEquals(Quran.g(112, 1)..Quran.g(112, 4), EzberUi.parse("112"))
        assertNull(EzberUi.parse("Ameller niyetlere göredir"))
        assertEquals("Mülk 1–10", EzberUi.rangeName(Quran.g(67, 1)..Quran.g(67, 10)))
        assertEquals("Mülk suresi", EzberUi.rangeName(mulk))
    }

    @Test fun eskiKayitBozulmaz() {
        q()
        // eski sürümün kaydı: tür, metin, aralık alanları yok
        Yol.setText("ezber", """[{"id":1,"n":"Mülk 1–3 · Kur'an 67:1","l":true,"v":2,"d":"2026-01-01"},{"id":2,"n":"Kaside","l":false,"v":0,"d":""}]""")
        val l = Yol.ezberler()
        assertEquals(2, l.size)
        assertEquals(Quran.g(67, 1)..Quran.g(67, 3), EzberUi.range(l[0]))
        assertEquals("kuran", EzberUi.effKind(l[0]))
        assertNull(EzberUi.range(l[1]))
        assertEquals(2, l[0].level)
        // yeni alanlar kaydedilip geri okunur
        l[1].kind = "dua"; l[1].text = "Rabbena âtina"
        Yol.saveEzber(l)
        val r = Yol.ezberler()
        assertEquals("dua", r[1].kind); assertEquals("Rabbena âtina", r[1].text)
        assertTrue(EzberUi.ayetSet().contains(Quran.g(67, 2)))
    }

    @Test fun geriAl() {
        q()
        EzberUi.save(Yol.Ezber(5, "Fil suresi", false, 0, "", "kuran", "", Quran.g(105, 1), Quran.g(105, 5)))
        val e = Yol.ezberler().first()
        EzberUi.learned(e)
        assertTrue(Yol.ezberler().first().learned)
        assertTrue(EzberUi.restore())
        assertTrue(!Yol.ezberler().first().learned)
    }

    @Test fun topluTeslimSaati() {
        val c = java.util.Calendar.getInstance().apply { set(2026, 0, 5, 9, 12, 40) }
        val n30 = java.util.Calendar.getInstance().apply { timeInMillis = NotifService.nextBatch(c.timeInMillis, 30) }
        assertEquals(9, n30.get(java.util.Calendar.HOUR_OF_DAY)); assertEquals(30, n30.get(java.util.Calendar.MINUTE))
        val n60 = java.util.Calendar.getInstance().apply { timeInMillis = NotifService.nextBatch(c.timeInMillis, 60) }
        assertEquals(10, n60.get(java.util.Calendar.HOUR_OF_DAY)); assertEquals(0, n60.get(java.util.Calendar.MINUTE))
    }

    /** 1.1.53 çökmesi: soğuk açılışta Kur'an metni yüklenmeden ezber satırı çizilir */
    @Test fun sogukAcilistaCokmez() {
        q()
        val r = EzberUi.parse("Mülk 1-10")!!
        Yol.setText("ezber", """[{"id":1,"n":"Mülk 1–10","l":false,"v":0,"d":"","k":"kuran","g0":${r.first},"g1":${r.last}}]""")
        Quran.resetForTest()
        val e = Yol.ezberler()[0]
        assertTrue(EzberUi.subLine(e).startsWith("Mülk 1–10"))
        Quran.load(ctx)
    }
}
