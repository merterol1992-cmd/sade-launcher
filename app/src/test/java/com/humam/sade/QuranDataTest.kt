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
}
