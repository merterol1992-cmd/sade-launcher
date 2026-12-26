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
        Kart.answer(c, 2)                     // iyi: yarın
        assertEquals(t + 1, c.due)
        assertEquals(0, Kart.dueCards().size)
        c.due = t; Kart.answer(c, 2)          // ikinci kez iyi: 3 gün
        assertEquals(t + 3, c.due)
        c.due = t; Kart.answer(c, 0)                        // bilemedim: bugün bitti, yarın yine
        assertEquals(t + 1, c.due); assertEquals(0, c.iv)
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
        // günlük Arapça: her kelimenin karşılığı var, arka yüzde ne zaman söyleneceği
        assertEquals(61, Yol.ARABIC.size)
        for (g in Yol.ARABIC) { assertEquals(g.ar, Kelime.split(g.ar).size, g.words.size); assertTrue(g.ar, g.words.all { it.second.isNotBlank() } && g.ne.isNotEmpty()) }
        val gd = Kart.addReady("gunluk")!!
        assertTrue(gd.cards.size >= 61 && gd.cards[0].b.contains("Ne zaman:"))
    }

    @Test fun kelimeMealiHerKelimeyeDenk() {
        assertEquals(Yol.ARABIC_KURAN.size, Kelime.size)
        for (i in Yol.ARABIC_KURAN.indices) assertEquals("${i + 1}. ${Yol.ARABIC_KURAN[i].ar}", Kelime.split(Yol.ARABIC_KURAN[i].ar).size, Kelime.count(i))
        Kart.resetForTest()
        assertTrue(Kart.addReady("arapca")!!.cards.all { it.words.isNotEmpty() && it.words.all { w -> w.second.isNotBlank() } })
    }

    @Test fun kelimelerYenidenAyrilir() {
        val old = listOf("قُلْ" to "de ki", "هُوَ" to "O")
        assertEquals(listOf("قُلْ" to "de ki", "هُوَ" to "O", "اللَّهُ" to ""), Kelime.resplit("قُلْ هُوَ اللَّهُ", old))
    }

    /** Önceki sürümün destesi açılınca: alanlar ayrılır, kelimeler gelir, tekrar günü değişmez */
    @Test fun eskiDesteYukseltilir() {
        val it = Yol.ARABIC_KURAN[10]
        val d = Kart.Deck(5, "Kur'an'dan Arapça", mutableListOf(Kart.Card(1, it.ar, "${it.okunus}\n\n${it.anlam}\n— ${it.yer}", due = 123, iv = 9, reps = 4)), "arapca")
        Kart.upgrade(d)
        val c = d.cards[0]
        assertEquals(it.anlam, c.b); assertEquals(it.okunus, c.okunus); assertEquals(it.yer, c.src)
        assertEquals(2, c.words.size); assertEquals(123, c.due); assertEquals(9, c.iv)
        val h = Kart.Deck(6, "Hadisler", mutableListOf(Kart.Card(2, "Kişi …", "Kişi sevdiğiyle beraberdir.\n— Buhârî, Edeb 96")), "hadis")
        Kart.upgrade(h)
        assertEquals("Kişi sevdiğiyle beraberdir.", h.cards[0].b); assertEquals("Buhârî, Edeb 96", h.cards[0].src)
    }

    @Test fun epubSayfaYardimcilari() {
        val t = EpubSayfa.duzYazi("<html><head><title>x</title></head><body class='a'><style>p{}</style><h1>Giriş</h1><p>Hz. &Ouml;mer &amp; <i>Al</i>i, &#304;sl&acirc;m&#x27;a</p><!-- gizli --><p>girdi.</p></body></html>")
        assertEquals("Giriş Hz. Ömer & Ali, İslâm'a girdi.", t); assertEquals("İslâm", PdfAra.bul(t, "islam", 2).single().soz)
        val b = listOf(100L, 300L, 600L); assertEquals(.25, EpubSayfa.oran(b, 1, .5), 1e-9); for (o in listOf(0.0, .05, .1, .33, .4, .77, 1.0)) { val (c, f) = EpubSayfa.yer(b, o); assertEquals(o, EpubSayfa.oran(b, c, f), 1e-6) }
        assertTrue(EpubSayfa.css(392, 760, 110).contains("column-width:348px"))
        val h = EpubSayfa.hazirla("<html><head><title/><link href='a.css'/></head><body><a id='n1'/><p>Yazı<br/></p></body></html>", "p{}", 7); assertTrue(h, h.contains("<title></title>") && h.contains("<a id='n1'></a>") && h.contains("<br/>") && h.contains("__g=7") && h.indexOf("st-css") in h.indexOf("a.css")..h.indexOf("</head>"))
        assertTrue(EpubSayfa.hazirla("<body><p>x</p></body>", "p{}", 1).startsWith("<head><style")); assertTrue(EpubSayfa.hazirla("<p>x</p>", "p{}", 1).contains("<body><p>x</p></body>"))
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

    @Test fun iceDisaAktar() {
        Kart.resetForTest()
        val d = Kart.newDeck("Deneme")
        val n = Kart.import(d, "# başlık\nkalp | 4 odacıklı organ\n\n- akciğer\tnefes | kaynak\nbozuk satır\nçok satır | bir\\niki")
        assertEquals(3, n)
        assertEquals("bir\niki", d.cards[2].b)
        assertEquals(0, Kart.import(d, Kart.export(d)))              // aynısı tekrar eklenmez
        val e = Kart.newDeck("Kopya"); assertEquals(3, Kart.import(e, Kart.export(d)))
        assertEquals("bir\niki", e.cards[2].b)
        val ar = Kart.newDeck("Ar", kind = Kart.ARAPCA)
        assertEquals(1, Kart.import(ar, "كِتَابٌ | kitap | kitâbun | Bakara 2/2"))
        assertEquals("kitâbun", ar.cards[0].okunus); assertEquals("Bakara 2/2", ar.cards[0].src)
        assertTrue(Kart.prompt(Kart.GENEL, "anatomi").contains("Ön yüz"))
        assertTrue(Kart.buildReady(ctx, "sozler").cards.isNotEmpty())
    }

    @Test fun tekSatiraYapisanKartlar() {
        val t = "Kalbin temel görevi nedir? | Kanı pompalamaktır. Kalp nerede bulunur? | Göğüs boşluğunda, iki akciğer arasında bulunur. " +
            "Kalbin apeksi (ucu) hangi yöne bakar? | Aşağıya, öne ve sola doğru bakar. SA düğüm nedir? | Sinoatriyal düğümdür; kalbin doğal pacemaker'ıdır. AV düğümün görevi nedir? | Uyarıyı kısa süre geciktirir."
        val p = Kart.parse(t, Kart.GENEL)
        assertEquals(5, p.size)
        assertEquals("Kalp nerede bulunur?", p[1][0])
        assertEquals("Kalbin apeksi (ucu) hangi yöne bakar?", p[2][0])
        assertEquals("Sinoatriyal düğümdür; kalbin doğal pacemaker'ıdır.", p[3][1])
        assertEquals("Uyarıyı kısa süre geciktirir.", p[4][1])
        // normal üç alanlı satır bozulmaz
        assertEquals("kaynak", Kart.parse("ön | arka | kaynak", Kart.GENEL)[0][3])
    }

    @Test fun hazirKutuphane() {
        // her hazır destenin dosyası okunur ve adındaki sayı kadar kart çıkar
        for ((k, n, kind) in Kart.LIBRARY) {
            val d = Kart.buildReady(ctx, "a:$k")
            val want = Regex("\\((\\d+)\\)").find(n)!!.groupValues[1].toInt()
            assertEquals("$k kart sayısı", want, d.cards.size)
            assertEquals(kind, d.kind)
        }
        assertEquals("el-Vedûd", Kart.buildReady(ctx, "a:esma").cards.first { it.f.contains("الْوَدُودُ") }.okunus)
    }

    @Test fun karisikSira() {
        val a = Kart.Deck(1, "sıralı"); val b = Kart.Deck(2, "karışık", shuffle = true)
        // yeni kart payı destelere dağılır
        Kart.resetForTest(); Kart.decks += a; Kart.decks += b
        (0 until 20).forEach { Kart.addCard(a, "a$it", "x"); Kart.addCard(b, "b$it", "y") }
        val due = Kart.dueCards()
        assertTrue(due.count { it.first === a } in 4..6 && due.count { it.first === b } in 4..6)
        a.cards.clear(); b.cards.clear()
        val list = (0 until 5).map { a to Kart.Card(it.toLong(), "a$it", "") } + (0 until 30).map { b to Kart.Card(100L + it, "b$it", "") }
        a.shuffle = false
        val out = Kart.order(list, java.util.Random(3))
        assertEquals((0 until 5).map { "a$it" }, out.filter { it.first === a }.map { it.second.f })   // sıralı destenin kendi sırası korunur
        assertTrue(out.take(5).any { it.first === b })                                                 // desteler birbirine karışır
        assertEquals(list.map { it.second.f }.toSet(), out.map { it.second.f }.toSet())
        assertTrue(out.filter { it.first === b }.map { it.second.f } != (0 until 30).map { "b$it" })
        val t = Kart.buildReady(ctx, "a:tarih").cards.first()
        assertTrue(t.b.contains("\n\nİbret: "))
    }

    @Test fun bilemediklerimVeOran() {
        Kart.resetForTest()
        val a = Kart.Deck(10, "A"); val b = Kart.Deck(20, "B"); Kart.decks += a; Kart.decks += b
        (0 until 50).forEach { Kart.addCard(a, "a$it", "x") }; (0 until 20).forEach { Kart.addCard(b, "b$it", "y") }
        // oran: ilk 14 kartta 50'lik desteden ~10, 20'likten ~4; art arda 4'ten fazla aynı deste yok
        val o = Kart.order(Kart.allCards(), java.util.Random(1))
        assertTrue(o.take(14).count { it.first === b } in 3..5)
        assertTrue(o.windowed(5).none { w -> w.all { it.first === a } })
        // ilk seferde bilemedim → listede; sonra bilmek çıkarmaz; sonraki oturumda ilk seferde bilmek çıkarır
        val c = a.cards[0]
        Kart.practiced(c, 0); assertTrue(Kart.weak(c))
        Kart.practiced(c, 2); assertTrue("bugün bilinemeyen bugün listeden çıkmaz", Kart.weak(c))
        c.ld--; Kart.practiced(c, 2); assertFalse(Kart.weak(c))
        Kart.answer(c, 1); assertTrue(Kart.weak(c))
        assertEquals(1, Kart.weakCards().size)
        // ek yeni kart
        val before = Kart.dueCards().size
        Kart.addBonus(10)
        assertEquals(before + 10, Kart.dueCards().size)
    }

    @Test fun arsivVeSecim() {
        Kart.resetForTest()
        val a = Kart.Deck(10, "A"); val b = Kart.Deck(20, "B"); Kart.decks += a; Kart.decks += b
        (0 until 5).forEach { Kart.addCard(a, "a$it", "x"); Kart.addCard(b, "b$it", "y") }
        val c = b.cards[0]; Kart.answer(c, 2)              // yarın gelecek
        val due0 = c.due
        Kart.archive(b)
        assertTrue(Kart.dueCards().none { it.first === b })
        assertTrue(Kart.allCards().none { it.first === b })
        assertEquals(listOf(a), Kart.mixDecks())
        b.archivedAt -= 30                                 // 30 gün arşivde kalmış gibi
        Kart.unarchive(b)
        assertEquals(due0 + 30, c.due)                     // tekrar günü dondu, yığılma yok
        assertTrue(c.due > Kart.today())
        // seçim hatırlanır; seçilen arşivlenirse bütün aktif desteler
        Kart.setMixDecks(listOf(b)); assertEquals(listOf(b), Kart.mixDecks())
        Kart.archive(b); assertEquals(listOf(a), Kart.mixDecks())
        Kart.unarchive(b); Kart.setMixDecks(emptyList())
    }

    @Test fun bilinemeyenKartinDuzeni() {
        Kart.resetForTest()
        val d = Kart.Deck(1, "t"); Kart.decks += d; val c = Kart.addCard(d, "a", "b"); val t = Kart.today()
        // bilemedim: bugün okunmuş sayılır, bugün yeniden sorulmaz, yarın gelir
        Kart.answer(c, 0); assertEquals(t + 1, c.due); assertEquals(1, Kart.doneToday()); assertTrue(Kart.dueCards().isEmpty()); assertTrue(Kart.weak(c))
        // yarın bilinirse ertesi gün bir daha (3 gün sonra değil) ve listeden çıkar
        assertEquals("1 gün", Kart.preview(c, 2)); assertEquals("2 gün", Kart.preview(c, 3))
        Kart.answer(c, 2); assertEquals(t + 1, c.due); assertFalse(Kart.weak(c))
        // önce bilinemeyenler, sonra zor denenler
        val z = Kart.addCard(d, "z", "x"); val b = Kart.addCard(d, "y", "x"); Kart.answer(z, 1); Kart.answer(b, 0)
        assertEquals(listOf(b, z), Kart.orderWeak(Kart.weakCards()).map { it.second })
    }

    @Test fun yapayZekaCevabiTemizlenir() {
        fun p(s: String, k: Int = Kart.GENEL) = Kart.parse(s, k)
        val tablo = p("Elbette; işte kartların:\n| Ön yüz | Arka yüz |\n|---|:---:|\n| **Kalp** nedir? | Pompa |\n| SA düğüm | Doğal pil |")
        assertEquals(listOf("Kalp nedir?", "SA düğüm"), tablo.map { it[0] }); assertEquals("Doğal pil", tablo[1][1])
        assertEquals(listOf("a", "b", "c"), p("```\n1. a | x\n2. b | y\n3) c | z\n```").map { it[0] })
        assertEquals("1. Dünya Savaşı ne zaman başladı?", p("1. Dünya Savaşı ne zaman başladı? | 1914\nCumhuriyet? | 1923")[0][0])
        assertEquals(1, p("kalp; pompa").size)                                      // yalnız ; ile gelen eski biçim sürer
        for (k in 0..2) assertTrue(Kart.isPrompt(Kart.prompt(k, "x", 10, 3, listOf("var olan"))))
        for (l in Liste.ALL) assertTrue(Kart.isPrompt(Liste.prompt(l, "x")))
        assertTrue(Kart.prompt(0, "not ".repeat(80)).contains("NOT:"))
    }

    @Test fun yarimHazirlikSaklanir() {
        Kart.resetForTest(); val d = Kart.newDeck("Biyoloji")
        KartTaslak.save(KartTaslak.T(d.id, "", "kalp", 20, 3, step = 1))
        val t = KartTaslak.pending()!!
        assertEquals("kalp", t.topic); assertEquals(3, t.level); assertEquals(d.id, t.deck)
        KartTaslak.clear(); assertEquals(null, KartTaslak.pending())
    }

    /** Okunan sohbete sonradan gelen mesaj aynı anahtarla gelir: silinmemeli */
    @Test fun okunanBildirimdenSonrakiMesajSilinmez() {
        val raw = Dismissed.add("", listOf("wa|1"), 1000L)
        assertTrue(Dismissed.hits(raw, "wa|1", 900L)); assertFalse(Dismissed.hits(raw, "wa|1", 1500L)); assertFalse(Dismissed.hits(raw, "wa|2", 900L))
        assertEquals("", Dismissed.drop(raw, "wa|1")); assertFalse(Dismissed.hits("eski-bicim", "eski-bicim", 1L))
    }

    @Test fun kapaliykenKacanHatirlatma() {
        val n = 100 * HOUR
        fun g(id: Long, at: Long, done: Boolean = false) = GoalTask(id, "g$id", done, at)
        assertEquals(listOf(1L), Reminders.missed(listOf(g(1, n - HOUR), g(2, n + HOUR), g(3, n - HOUR, true), g(4, n - 3 * HOUR), g(5, 0)), n, n - 2 * HOUR).map { it.id })
    }

    /** Destelerin "bugün" sayıları toplamı, sayfadaki toplamla aynı; bitirilen destenin payı yeniden dolmaz */
    @Test fun desteSayilariToplamiTutar() {
        Kart.resetForTest()
        repeat(12) { k -> Kart.Deck(k + 1L, "d$k").also { d -> Kart.decks += d; repeat(30) { Kart.addCard(d, "$k-$it", "x") } } }
        fun toplam() = Kart.decks.sumOf { Kart.dueIn(it) }
        assertEquals(10, Kart.dueCount()); assertEquals(10, toplam())
        val d = Kart.decks.first { Kart.dueIn(it) > 0 }
        assertEquals(Kart.dueIn(d), Kart.dueCards(d).size)
        Kart.dueCards(d).forEach { Kart.answer(it.second, 2) }
        assertEquals(0, Kart.dueIn(d)); assertEquals(9, Kart.dueCount()); assertEquals(9, toplam())
        Kart.addBonus(10, d); assertEquals(10, Kart.dueIn(d)); assertEquals(19, Kart.dueCount())
        Kart.archive(d); assertEquals(0, Kart.dueIn(d)); assertEquals(Kart.dueCount(), toplam())
    }
}
