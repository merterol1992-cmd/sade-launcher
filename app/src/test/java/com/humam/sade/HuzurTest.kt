package com.humam.sade

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class HuzurTest : DbTestBase() {
    /** Ayetlerin Arapçası uygulamanın mushafıyla harfi harfine aynı olmalı */
    @Test fun ayetlerMushaftan() {
        Quran.load(ctx)
        val l = Huzur.KAPI + Huzur.HAL.flatMap { it.ayet }
        for (a in l) { val b = Quran.sures[a.sure - 1].start; val tam = (a.no..maxOf(a.no, a.son)).joinToString(" ") { Quran.ar[b + it - 1] }; assertTrue("${a.kaynak}: ${a.ar}", tam.contains(a.ar)); assertTrue(a.meal.isNotBlank()) }
        assertTrue(l.size >= 35); for (h in Huzur.HAL) { assertTrue(h.hadis.all { it.second.isNotBlank() }); assertTrue("${h.ad}: en az üç çözüm", h.yap.size >= 3) }
        for (v in 0..4) assertEquals(Huzur.HAL.size, Huzur.haller(v).distinct().size)
    }
    @Test fun vakitler() {
        val t = intArrayOf(409, 501, 791, 938, 1061, 1149)
        assertEquals(0, Vakit.hesap(60, t)); assertEquals(1, Vakit.hesap(420, t)); assertEquals(2, Vakit.hesap(800, t)); assertEquals(3, Vakit.hesap(950, t)); assertEquals(4, Vakit.hesap(1070, t)); assertEquals(0, Vakit.hesap(1200, t)); assertEquals(1, Vakit.hesap(480, null))
    }
    private fun gun(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { set(y, m - 1, d, 12, 0, 0) }
    @Test fun hedefler() {
        assertEquals("Aralıkta gelecek yıl", 2027, Hedef.yil(gun(2026, 12, 26))); assertEquals(2027, Hedef.yil(gun(2027, 3, 1)))
        assertEquals("2026-12-21", Hedef.haftaKey(gun(2026, 12, 27))); assertEquals("2026-12-21", Hedef.haftaKey(gun(2026, 12, 21)))
        assertEquals(365, Hedef.gunler(gun(2026, 12, 26)).let { it.first + it.second })
        assertEquals(3 to 5, Hedef.bol(1250, 261, 104).let { it.first to it.second.coerceAtMost(5) }); val (n, _) = Hedef.bol(604, 261, 104); assertTrue(n * (261 + 208) >= 604)
        Yol.init(ctx); Hedef.cumle = "Huzurlu bir kul"; Hedef.koy("aile", "yil", "Sofrada telefonsuz"); Hedef.koy("nefs", "yil", "gizli-konu"); Hedef.koy("aile", "ay", "Cuma akşamı")
        assertEquals(listOf("aile", "nefs").toSet(), Hedef.dolu().map { it.k }.toSet()); assertEquals("nefs", Hedef.ayBekleyen().single().k)
        val k = Hedef.komut(); assertFalse("nefis dalı gönderilmez", k.contains("gizli-konu") || k.contains("Nefsim")); assertFalse("komutun kendisi cevap sanılmaz", Hedef.cevapMi(k))
        val c = "HEDEF PLANI\nAilem | Cuma akşamı birlikte | Pazar kahvaltı\n**Rabbimle** | Bir sayfa | Üç gece\nNefsim | x | y"
        assertTrue(Hedef.cevapMi(c)); assertEquals(setOf("aile", "rab"), Hedef.coz(c).keys); assertEquals("Pazar kahvaltı", Hedef.coz(c)["aile"]!!.second)
    }
    @Test fun bahceBuyurSolmaz() {
        Yol.init(ctx); ctx.getSharedPreferences("yol", 0).edit().clear().commit(); Yol.init(ctx); Db.setFlagStr("fidan", "")
        fun bosalt() { for (i in 0..59) Yol.edit(Yol.dayKey(i)) { o -> o.keys().asSequence().toList().forEach { o.remove(it) } } }
        bosalt(); for (i in 1..10) Yol.edit(Yol.dayKey(i)) { it.put("dua", true) }
        assertEquals(10, Avlu.bahceGun()); assertEquals("aynı gün değişmez", 10, Avlu.bahceGun())
        bosalt(); Db.setFlagStr("fidan", Yol.dayKey(3).let { "${it.take(4)}-${it.substring(4, 6)}-${it.drop(6)}" } + "|10")
        assertEquals("kaçan gün eksiltmez", 10, Avlu.bahceGun())
        assertEquals(0, Avlu.cicek()); Yol.edit { it.put("dua", true); it.put("z0", 5); it.put("f0", true) }; assertEquals(3, Avlu.cicek())
        assertFalse(Avlu.agirGecti()); for (i in 0..3) Yol.edit(Yol.dayKey(i)) { it.put("hal", "uzgun") }; assertTrue(Avlu.agirGecti())
    }
    @Test fun eskiYedekler() {
        fun e(a: String, t: Long) = Backup.Eski(android.net.Uri.EMPTY, a, 1, t)
        val l = listOf(e("SadeceTelefon-yedek-2026-12-20-0900.zip", 1), e("SadeceTelefon-yedek-2026-12-24-0900.zip", 4), e("SadeceTelefon-yedek-2026-12-25-0900 (1).zip", 5), e("SadeceTelefon-yedek-2026-12-22-0900.zip", 2),
            e("SadeceTelefon-kitaplar.zip", 9), e("SadeceTelefon-kitaplar (1).zip", 3), e("tatil.zip", 0), e("SadeceTelefon-1.3.4.apk", 0))
        assertEquals(setOf("SadeceTelefon-yedek-2026-12-20-0900.zip", "SadeceTelefon-kitaplar (1).zip"), Backup.fazla(l, 3).map { it.ad }.toSet())
        assertEquals("hiç yedeksiz bırakmaz", 3, Backup.fazla(l, 0).count { it.ad.contains("yedek") })
    }
    @Test fun sesYedegi() {
        val f = java.io.File(Sesler.dir(ctx), "Zikrim.m4a").apply { writeText("ses") }
        fun adlar(d: Boolean) = java.io.ByteArrayOutputStream().also { Backup.write(ctx, it, d) }.toByteArray().let { b -> val z = java.util.zip.ZipInputStream(b.inputStream()); generateSequence { z.nextEntry }.map { it.name }.toList() }
        assertFalse("günlük yedek küçük kalır", adlar(false).any { it.contains("Zikrim") }); assertTrue(adlar(true).contains("files/ses/Zikrim.m4a"))
        val b = java.io.ByteArrayOutputStream().also { Backup.write(ctx, it, true) }.toByteArray(); f.delete(); assertTrue(Backup.restore(ctx, b.inputStream())); assertEquals("ses", java.io.File(Sesler.dir(ctx), "Zikrim.m4a").readText()); f.delete()
    }
    @Test fun baskaPanoyaKopya() {
        val a = Board(1, "a"); val b = Board(2, "b"); a.items += BItem(5, "note", 0.3f, 0.5f, 0.4f, 0.2f, "n", 2); a.items += BItem(6, "text", 0.3f, 0.8f, 0.2f, 0.05f, "t"); b.items += BItem(7, "note", 0f, 0f, 0.5f, 0.3f, "eski")
        Boards.kopyala(ctx, a.items.toList(), b); assertEquals(3, b.items.size); assertEquals(0.34f, b.items[1].y, 0.001f); assertEquals("aralık korunur", 0.3f, b.items[2].y - b.items[1].y, 0.001f); assertEquals(2, a.items.size); assertNotEquals(5L, b.items[1].id)
    }
}
