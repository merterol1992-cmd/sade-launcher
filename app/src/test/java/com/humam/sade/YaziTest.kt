package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Test

class YaziTest {
    @Test fun satirlarGoreveBolunur() {
        assertEquals(listOf("Ekmek al", "Hocayı ara", "Ödev kontrol"),
            Yazi.lines("- Ekmek al\n\n• Hocayı ara\n3) Ödev kontrol\n   "))
        assertEquals(listOf("2026 planı"), Yazi.lines("2026 planı"))
    }
}
