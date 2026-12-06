package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class QuranDataTest {
    private fun lines(f: String) = File("src/main/assets/quran/$f").readLines(Charsets.UTF_8).filter { it.isNotEmpty() }

    @Test fun ayetSayilariTutuyor() {
        val sure = lines("sure.txt").map { it.split("\t") }
        assertEquals(114, sure.size)
        assertEquals(6236, sure.sumOf { it[3].toInt() })
        assertEquals(6236, lines("ar.txt").size)
        assertEquals(6236, lines("tr.txt").size)
        assertEquals("Bakara", sure[1][1]); assertEquals("286", sure[1][3])
    }

    @Test fun ayetlerBosDegil() {
        assertTrue(lines("ar.txt").all { it.isNotBlank() })
        assertTrue(lines("tr.txt").all { it.length > 2 })
    }

    @Test fun sayfaDuzeni() {
        val p = lines("page.txt").map { it.trim().toInt() }
        assertEquals(605, p.size)
        assertEquals(0, p[0]); assertEquals(7, p[1])          // 1: Fâtiha, 2: Bakara 1-5
        assertTrue((1 until p.size).all { p[it] > p[it - 1] })
        assertTrue(p.last() < 6236)
    }

    @Test fun esreMedDikEsreOlarak() {
        assertTrue(lines("ar.txt").none { it.contains('\u06EA') })
    }
}
