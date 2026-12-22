package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Test

class YaziTest {
    @Test fun satirlarGoreveBolunur() {
        assertEquals(listOf("Ekmek al", "Hocayı ara", "Ödev kontrol"),
            Yazi.lines("- Ekmek al\n\n• Hocayı ara\n3) Ödev kontrol\n   "))
        assertEquals(listOf("2026 planı"), Yazi.lines("2026 planı"))
    }

    @Test fun hadisTuruTekrarsizVeKarisik() {
        val n = 77
        for (cycle in 0..2) {
            val idx = (cycle * n until (cycle + 1) * n).map { Yol.mixedIndex(it, n) }
            assertEquals((0 until n).toSet(), idx.toSet())          // turda her hadis bir kez
            org.junit.Assert.assertNotEquals((0 until n).toList(), idx)  // sıralı değil
        }
        assertEquals(77, Icerik.AHIRET_HADIS.size)
        assertEquals(50, Yol.ARABIC_KURAN.size)
    }
}
