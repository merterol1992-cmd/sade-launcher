package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class KartTest : DbTestBase() {

    @Test fun aralikliTekrar() {
        Kart.resetForTest()
        val d = Kart.Deck(1, "t")
        Kart.decks += d
        Kart.addCard(d, "kitâb", "kitap")
        val c = d.cards[0]
        val t = Kart.today()
        assertEquals(1, Kart.dueCards().size)              // yeni kart bugün gelir
        assertFalse(Kart.answer(c, 2))                     // iyi: yarın
        assertEquals(t + 1, c.due)
        assertEquals(0, Kart.dueCards().size)
        c.due = t; assertFalse(Kart.answer(c, 2))          // ikinci kez iyi: 3 gün
        assertEquals(t + 3, c.due)
        c.due = t; assertTrue(Kart.answer(c, 0))           // bilemedim: aynı gün tekrar
        assertEquals(t, c.due); assertEquals(0, c.iv)
        c.due = t; Kart.answer(c, 3)
        assertTrue(c.due > t)
    }

    @Test fun hazirDeste() {
        Kart.resetForTest()
        val d = Kart.addReady("arapca")!!
        assertEquals(50, d.cards.size)
        assertTrue(Kart.isArabic(d.cards[0].f))
        assertEquals(null, Kart.addReady("arapca"))       // ikinci kez eklenmez
        assertEquals(77, Kart.addReady("hadis")!!.cards.size)
    }

    @Test fun epubAcilir() {
        val f = File.createTempFile("kitap", ".epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            put("OEBPS/content.opf", """<?xml version="1.0"?><package><metadata><dc:title>Deneme Kitap</dc:title></metadata><manifest><item id="c1" href="text/b1.xhtml" media-type="application/xhtml+xml"/><item id="c2" href="text/b2.xhtml" media-type="application/xhtml+xml"/><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/></manifest><spine toc="ncx"><itemref idref="c1"/><itemref idref="c2"/></spine></package>""")
            put("OEBPS/toc.ncx", """<?xml version="1.0"?><ncx><navMap><navPoint><navLabel><text>Giriş</text></navLabel><content src="text/b1.xhtml"/></navPoint><navPoint><navLabel><text>İkinci</text></navLabel><content src="text/b2.xhtml#a"/></navPoint></navMap></ncx>""")
            put("OEBPS/text/b1.xhtml", "<html><body><p>Bir</p></body></html>")
            put("OEBPS/text/b2.xhtml", "<html><body><p>İki</p></body></html>")
        }
        val e = Epub.open(f)
        assertNotNull(e)
        assertEquals("Deneme Kitap", e!!.title)
        assertEquals(listOf("OEBPS/text/b1.xhtml", "OEBPS/text/b2.xhtml"), e.chapters)
        assertEquals(2, e.toc.size)
        assertEquals(1, e.chapterOf(e.toc[1].second))
        assertTrue(String(e.bytes("OEBPS/text/b2.xhtml")!!).contains("İki"))
        assertEquals("a/c.xhtml", Epub.norm("a/b/../c.xhtml"))
        e.close(); f.delete()
    }

    @Test fun hatimPlani() {
        Yol.setNum("hatimPage", 5)
        Yol.setHatimPlan(60)
        assertEquals(60, Yol.hatimDaysLeft())
        assertEquals(10, Yol.hatimPlanGoal())              // 600 sayfa / 60 gün
        assertEquals(10, Yol.kuranGoal)
    }
}
