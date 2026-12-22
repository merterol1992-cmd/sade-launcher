package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeTest : DbTestBase() {

    @Test fun arapcaEkleVeKelimeler() {
        Liste.clear(Liste.ARAPCA)
        val n0 = Yol.arabicAll().size
        val txt = "```\nحَسْبِيَ اللَّهُ | Allah bana yeter. | Hasbiyallâh | Tevbe 9/129 | bana yeter / Allah\n" +
            "رَبِّ زِدْنِي عِلْمًا | Rabbim, ilmimi artır. | Rabbi zidnî ilmâ | Tâhâ 20/114 | Rabbim / bana artır / ilim\n```"
        assertEquals(2, Liste.add(Liste.ARAPCA, txt))
        assertEquals(0, Liste.add(Liste.ARAPCA, txt))               // tekrar eklenmez
        val all = Yol.arabicAll()
        assertEquals(n0 + 2, all.size)
        assertEquals(0, Liste.add(Liste.ARAPCA, "شُكْرًا | Teşekkürler."))   // hazır listede var: atlanır
        val (a, w) = all[all.size - 2]
        assertEquals("Hasbiyallâh", a.okunus); assertEquals("Tevbe 9/129", a.yer)
        assertEquals(listOf("bana yeter", "Allah"), w.map { it.second })
        // dışa aktar → temizle → içe aktar aynı sonucu verir
        val out = Liste.export(Liste.ARAPCA, false)
        Liste.clear(Liste.ARAPCA)
        assertEquals(2, Liste.add(Liste.ARAPCA, out))
        assertEquals("bana yeter", Yol.arabicAll()[Yol.arabicAll().size - 2].second[0].second)
        assertTrue(Liste.export(Liste.ARAPCA, true).lines().size > 50)
    }

    @Test fun hadisVeSoz() {
        Liste.clear(Liste.HADIS); Liste.clear(Liste.SOZ)
        val n = Yol.hadisAll().size
        assertEquals(2, Liste.add(Liste.HADIS, "Kolaylaştırın, zorlaştırmayın. | Buhârî, İlim 11\nMüjdeleyin, nefret ettirmeyin. | Buhârî, İlim 11"))
        assertEquals(n + 2, Yol.hadisAll().size)
        Liste.remove(Liste.HADIS, 0)
        assertEquals("Müjdeleyin, nefret ettirmeyin.", Liste.items(Liste.HADIS).single()[1])
        Liste.add(Liste.SOZ, "Vakit nakittir değil, vakit hayattır. | Atasözü")
        assertTrue(Content.items().contains("Vakit nakittir değil, vakit hayattır.\n— Atasözü"))
        Liste.clear(Liste.HADIS); Liste.clear(Liste.SOZ)
    }
}
