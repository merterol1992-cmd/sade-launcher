package com.humam.sade

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class HuzurTest : DbTestBase() {
    /** Yol'un kaydı testler arasında yaşar (ilk testin dosyası): doğrudan onu boşalt */
    private fun temiz() { (Yol::class.java.getDeclaredField("sp").apply { isAccessible = true }.get(Yol) as android.content.SharedPreferences).edit().clear().commit() }
    /** Ayetlerin Arapçası uygulamanın mushafıyla harfi harfine aynı olmalı */
    @Test fun ayetlerMushaftan() {
        Quran.load(ctx)
        val l = Huzur.KAPI + Huzur.DUNYA + Huzur.GECEN + Huzur.GECE + Huzur.HAL.flatMap { it.ayet } + Huzur.TEFEKKUR.mapNotNull { it.ayet }
        for (a in l) { val b = Quran.sures[a.sure - 1].start; val tam = (a.no..maxOf(a.no, a.son)).joinToString(" ") { Quran.ar[b + it - 1] }; assertTrue("${a.kaynak}: ${a.ar}", tam.contains(a.ar)); assertTrue(a.meal.isNotBlank()) }
        assertTrue(l.size >= 35); for (h in Huzur.HAL) { assertTrue(h.hadis.all { it.second.isNotBlank() }); assertTrue("${h.ad}: en az üç çözüm", h.yap.size >= 3) }
        for (v in 0..4) { val l = Huzur.haller(v); assertEquals(Huzur.HAL.size, l.distinct().size); assertTrue("çark iyi hâlde açılır", l[Huzur.ORTA].iyi && !l[Huzur.ORTA + 1].iyi) }
        for (h in Huzur.HAL) for (y in h.yap) if (y.iste.isEmpty() || y.iste == "niyet") assertTrue("${h.ad}: ${y.ad}", y.soz.isNotBlank() && y.kaynak.isNotBlank())
    }
    /** Hiçbir hâl zayıf kalmaz; geçen ayetler ağır günde yalnız yatıştırır, öteki günlerde dönüşümlüdür */
    @Test fun hallerDoluVeGecis() {
        for (h in Huzur.HAL) { assertTrue("${h.ad} ayet ${h.ayet.size}", h.ayet.size >= 5); assertTrue("${h.ad} hadis ${h.hadis.size}", h.hadis.size >= 3); assertTrue("${h.ad} dua", Huzur.HAL_DUA[h.k]!!.size >= 3)
            assertEquals(h.ad, h.ayet.size, h.ayet.map { it.meal }.distinct().size); assertEquals(h.ad, h.hadis.size, h.hadis.map { it.first }.distinct().size); for (d in Huzur.HAL_DUA[h.k]!!) assertNotNull(d, DuaAr.of(d)) }
        assertEquals(20, Huzur.DUNYA.size); for (n in 0..60) { assertTrue(Huzur.gecen(n, true) in Huzur.GECEN); assertTrue(Huzur.gecen(n, false) in if (n % 2 == 0) Huzur.GECEN else Huzur.DUNYA) }
        assertEquals(Huzur.DUNYA.size, (0 until 40).map { Huzur.gecen(it, false) }.filter { it in Huzur.DUNYA }.distinct().size)
        Yol.init(ctx); temiz(); assertFalse(Avlu.agirGun()); Avlu.halYaz("daralmis"); assertTrue(Avlu.agirGun()); Avlu.halYaz("sukur"); assertFalse(Avlu.agirGun()); temiz()
    }
    /** Hâllere ve konulara bağlanan her dua ile zikir gerçekten var, kaynaklı */
    @Test fun dualarVeZikirler() {
        val b = Huzur.HAL_DUA.values.flatten() + Huzur.KONU_DUA.values.flatten()
        for (t in b) { val d = Huzur.dualar(listOf(t)).singleOrNull(); assertNotNull(t, d); assertTrue(t, d!!.kaynak.isNotBlank() && d.anlam.isNotBlank()) }
        assertEquals(Huzur.HAL.map { it.k }.toSet(), Huzur.HAL_DUA.keys); assertEquals(Huzur.HAL.map { it.k }.toSet(), Huzur.HAL_ZIKIR.keys); assertTrue(Huzur.KONU_DUA.keys.all { k -> Huzur.DUA.any { it.ad == k } })
        for (z in Huzur.HAL_ZIKIR.values) assertNotNull(z, Zikirler.bul(z)); for (z in Zikirler.LIST) { assertFalse(z.ad, z.ad.contains('=')); assertNotNull(z.ad, DuaAr.zikirOf(z.ad)); assertTrue(z.kaynak.isNotBlank()) }
    }
    @Test fun tefekkurKonulari() {
        assertTrue(Huzur.TEFEKKUR.size >= 12); assertEquals(Huzur.TEFEKKUR.size, Huzur.TEFEKKUR.map { it.k }.distinct().size)
        for (t in Huzur.TEFEKKUR) { assertTrue(t.ad, t.soru.size >= 6 && t.soru.distinct().size == t.soru.size && t.soru.all { it.contains('?') }); assertTrue("${t.ad}: başında ayet ya da hadis", t.ayet != null || t.hadis != null) }
    }
    @Test fun zikirEkleCikar() {
        Yol.init(ctx); temiz(); Yol.setText("zikir", "Estağfirullah = 2\nSalavat = 3")
        for (i in 1..3) Yol.edit(Yol.dayKey(i)) { it.put("z0", 2); it.put("z1", 3) }
        assertEquals(3, Yol.streak("zikir"))
        assertFalse("aynı zikir iki kez girmez", Zikirler.ekle("Estağfirullâh", 5)); assertTrue(Zikirler.ekle("Lâ ilâhe illallâh", 100)); assertEquals(3, Yol.zikirItems().size)
        assertEquals("eklemek seriyi bozmaz", 3, Yol.streak("zikir"))
        for (i in 4..9) assertTrue(Zikirler.ekle("Zikir $i".replace("4", "dört").replace("5", "beş").replace("6", "altı").replace("7", "yedi").replace("8", "sekiz").replace("9", "dokuz"), 1)); assertEquals("beş sınırı yok", 9, Yol.zikirItems().size)
        Yol.addZikir(1, 1); Yol.addZikir(2, 7); assertTrue(Zikirler.cikar(0)); assertEquals("sayılar kayar", 1, Yol.day().optInt("z0")); assertEquals(7, Yol.day().optInt("z1")); assertEquals(3, Yol.day(Yol.dayKey(1)).optInt("z0")); assertEquals(3, Yol.streak("zikir"))
        Yol.setText("zikir", "Salavat = 3"); assertFalse("son zikir çıkmaz", Zikirler.cikar(0))
    }
    @Test fun planKomutuVeCevabi() {
        Yol.init(ctx); temiz(); Hedef.koy("rab", "yil", "Her gün Kur'an okumak"); Hedef.koy("nefs", "yil", "gizli-konu")
        val t = Hedef.Taslak(sure = 1, zaman = setOf(2, 3), not = "vardiyalı çalışıyorum"); val k = Hedef.komut(t)
        for (s in listOf("20 dakika", "Akşam saatleri, Yatmadan önce", "vardiyalı çalışıyorum", "ADIM | Rabbimle |", "GÜNLÜK | Kur'an", "HATIRLAT")) assertTrue(s, k.contains(s))
        assertFalse(k.contains("gizli-konu") || k.contains("Nefsim")); assertFalse("ham kod kalmaz", k.contains("\${")); assertFalse("komut cevap sanılmaz", Hedef.cevapMi(k)); assertFalse(Hedef.cevapMi("Merhaba, nasılsın?"))
        val c = "Tabii!\n```\nHEDEF PLANI\n**ADIM** | Rabbimle | [Akşamdan sonra 2 sayfa] | Beş akşam 1 sayfa\nADIM | Nefsim | x | y\nGÜNLÜK | Kur’an | 2 sayfa\nGÜNLÜK | Kitap | 0\nGÜNLÜK | Meal | 500\nZİKİR | Estağfirullah | 100\nEKLE | Gece namazı, Günün hadisi, Ezber\nHATIRLAT | Akşam\nBUGÜN | Akşam 1 sayfa oku\n```"
        assertTrue(Hedef.cevapMi(c)); val p = Hedef.plan(c)
        assertEquals("Akşamdan sonra 2 sayfa" to "Beş akşam 1 sayfa", p.adim["rab"]); assertEquals(setOf("rab"), p.adim.keys)
        assertEquals(listOf("kuran=2", "meal=20", "zikir:Estağfirullah=100", "nafile", "hadis"), p.kur); assertEquals(3, p.vakit); assertEquals("Akşam 1 sayfa oku", p.bugun)
        assertFalse(Yol.on("nafile")); p.kur.forEach { Hedef.kur(it) }; assertTrue(Yol.on("nafile") && Yol.on("meal")); assertEquals(2, Yol.kuranGoal); assertEquals(20, Yol.mealGoal); assertEquals(3, Yol.zikirItems().size); assertTrue(p.kur.all { Hedef.takipte(it) })
        assertTrue(Hedef.azaltir("meal=5")); assertFalse(Hedef.azaltir("meal=30"))
        Hedef.taslakYaz(Hedef.Taslak(step = 1, zaman = setOf(0, 4), not = "x")); assertEquals(setOf(0, 4), Hedef.bekleyen()!!.zaman); Hedef.taslakYaz(null); assertNull(Hedef.bekleyen())
    }
    /** Hazır seçeneklerin her biri plana bağlanabiliyor */
    @Test fun hazirSecenekler() {
        Yol.init(ctx); for (d in Hedef.DALLAR) { assertTrue(d.sec.size >= 5); for (s in d.sec) { assertTrue(s.ad, s.ad.isNotBlank() && s.ay.isNotBlank() && s.hafta.isNotBlank()); for (k in s.kur) { Hedef.kur(k); assertTrue("${s.ad}: $k", Hedef.takipte(k)); assertTrue(Hedef.anlat(k).isNotBlank()) } } }
    }
    @Test fun halSorusuSikligi() {
        Yol.init(ctx); val temizle = { Db.setFlagStr("yvHalSor", "") }
        assertEquals("standart: her vakit bir kez", 1, Avlu.halKip)
        temizle(); assertTrue(Avlu.halSorulsun(1)); Avlu.halSoruldu(1); assertFalse(Avlu.halSorulsun(1)); assertTrue(Avlu.halSorulsun(2))
        Avlu.halKipYaz(0); assertTrue(Avlu.halSorulsun(1)); Avlu.halKipYaz(3); assertFalse(Avlu.halSorulsun(4)); temizle(); assertTrue(Avlu.halSorulsun(4))
        Avlu.halKipYaz(2); for (v in 1..3) { assertTrue(Avlu.halSorulsun(v)); Avlu.halSoruldu(v) }; assertFalse("günde üçten sonra sormaz", Avlu.halSorulsun(4))
        Avlu.halKipYaz(4); temizle(); assertFalse(Avlu.halSorulsun(0)); Db.setFlagStr("yvHalSor", "20200101|0,1,2,3,4"); Avlu.halKipYaz(1); assertTrue("ertesi gün yeniden sorar", Avlu.halSorulsun(0))
    }
    @Test fun anaEkranTusu() {
        val y = MainActivity.P_YOL; val h = MainActivity.P_HOME; val g = MainActivity.P_TASKS
        assertEquals(h, MainActivity.evTusu(-1, false, y)); assertEquals("başka uygulamadan", y, MainActivity.evTusu(y, false, y)); assertEquals(y, MainActivity.evTusu(y, false, h)); assertEquals("oradayken basınca uygulamalar", h, MainActivity.evTusu(y, true, y)); assertEquals(y, MainActivity.evTusu(y, true, h)); assertEquals(g, MainActivity.evTusu(g, false, h))
        assertEquals("standart: eskisi gibi", Gestures.NONE, Gestures.action(Gestures.HOME)); Db.setFlag("ilkYol", true); assertEquals("1.3.24'te seçen korunur", Gestures.PAGE + y, Gestures.action(Gestures.HOME)); Db.setFlag("ilkYol", false)
        val o = Gestures.homeOptions().map { it.first }; assertFalse("uygulama açan ya da kilitleyen iş yok", Gestures.APP in o || Gestures.LOCK in o || Gestures.CAMERA in o); assertEquals(o.size, o.distinct().size)
        for (k in o) { Gestures.set(Gestures.HOME, k); assertNotEquals("?", Gestures.label(ctx, Gestures.HOME)) }; Gestures.set(Gestures.HOME, Gestures.NONE)
    }
    @Test fun oncekiTemayaDonus() {
        Db.theme = 4; Db.favStyleRaw = 2; temaSec(Look.BAHCE); assertTrue(Look.bahce && Look.wall && !Look.light); assertEquals(4 to 2, oncekiTema()); temaSec(oncekiTema()!!.first); assertEquals(4, Db.theme); assertEquals(2, Db.favStyleRaw); assertEquals(Look.BAHCE, oncekiTema()!!.first)
        assertEquals("her temanın adı ve rengi var", Look.BAHCE + 1, Look.THEMES.size); Db.theme = 0; Db.favStyleRaw = -1
    }
    /** Bildirilen sorun: tema değişince simge düzeni karta dönüyordu */
    @Test fun temaYalnizRenkDegistirir() {
        Db.theme = 2; Db.favStyleRaw = -1; Db.setFlagInt("iconMode", 0); assertEquals(1, Look.favStyle); assertTrue(Look.icons)
        for (t in listOf(1, 0, 6, Look.BAHCE, 3)) { temaSec(t); assertEquals("tema $t", 1, Look.favStyle); assertTrue(Look.icons) }
        Db.setFlagInt("iconMode", 2); Db.favStyleRaw = 2; temaSec(4); assertEquals(2, Look.favStyle); assertFalse(Look.icons)
        temaSec(0, ilk = true); assertEquals(-1, Db.favStyleRaw); Db.setFlagInt("iconMode", 0); Db.theme = 0
    }
    @Test fun kitaptaArama() {
        val t = "Hz. Ömer (radıyallahu anh) İslâm'ı kabul etti.\nOnun İSLAM olması ile Müslümanlar güç buldu."
        assertEquals(listOf("İslâm", "İSLAM"), PdfAra.bul(t, "islam", 4).map { it.soz }); assertEquals("Ömer", PdfAra.bul(t, "omer", 0).single().soz); assertEquals(t.length, PdfAra.sade(t).length)
        assertTrue("satır sonu engel değil", PdfAra.bul(t, "etti. onun", 0).size == 1); assertTrue(PdfAra.bul(t, "a", 0).isEmpty()); assertTrue(PdfAra.bul(t, "yok böyle", 0).isEmpty()); assertEquals(4, PdfAra.bul("elma ".repeat(50), "elma", 0).size)
        val s = PdfAra.bul("kelime ".repeat(40) + "aranan söz " + "kelime ".repeat(40), "aranan", 7).single(); assertTrue(s.once.startsWith("…kelime") && s.sonra.endsWith("…")); assertEquals(7, s.sayfa)
    }
    @Test fun namazSorusununVakti() {
        val t = intArrayOf(409, 501, 791, 938, 1061, 1149); assertEquals(listOf(4, 0, null, 1, 2, 3, 4), listOf(100, 450, 600, 800, 1000, 1100, 1300).map { Avlu.vakitNo(it, t) })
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
        Yol.init(ctx); temiz(); Hedef.cumle = "Huzurlu bir kul"; Hedef.koy("aile", "yil", "Sofrada telefonsuz"); Hedef.koy("nefs", "yil", "gizli-konu"); Hedef.koy("aile", "ay", "Cuma akşamı")
        assertEquals(listOf("aile", "nefs").toSet(), Hedef.dolu().map { it.k }.toSet()); assertEquals("nefs", Hedef.ayBekleyen().single().k)
        val k = Hedef.komut(); assertFalse("nefis dalı gönderilmez", k.contains("gizli-konu") || k.contains("Nefsim")); assertFalse("komutun kendisi cevap sanılmaz", Hedef.cevapMi(k))
        val c = "HEDEF PLANI\nAilem | Cuma akşamı birlikte | Pazar kahvaltı\n**Rabbimle** | Bir sayfa | Üç gece\nNefsim | x | y"
        assertTrue(Hedef.cevapMi(c)); assertEquals(setOf("aile", "rab"), Hedef.coz(c).keys); assertEquals("Pazar kahvaltı", Hedef.coz(c)["aile"]!!.second)
    }
    @Test fun gununIsiSirasi() {
        for (k in Isler.AD.keys) Yol.setFlag(k, k in setOf("hadis", "arapca", "zikir")); Db.setFlagStr("yvIsSus", ""); Db.setFlag("yvIs", true)
        assertEquals(listOf("arapca", "zikir", "hadis", "arapca"), (0..3).map { Isler.hatirla(0, it)!!.first }); assertEquals("hadis", Isler.hatirla(4, 0)!!.first)
        assertEquals("aynı iş bir soru, bir kendisi", listOf(true, false), listOf(0, 3).map { Isler.hatirla(0, it)!!.second })
        Yol.edit { it.put("arapca", true) }; assertEquals("biten sorulmaz", setOf("zikir", "hadis"), (0..5).map { Isler.hatirla(0, it)!!.first }.toSet()); assertEquals(2, (0..3).filter { Isler.hatirla(0, it)!!.first == "zikir" }.map { Isler.hatirla(0, it)!!.second }.toSet().size)
        Isler.sustur("zikir"); Isler.sustur("hadis"); assertNull(Isler.hatirla(0, 0)); Db.setFlagStr("yvIsSus", "20200101|zikir,hadis"); assertNotNull("ertesi gün yeniden", Isler.hatirla(0, 0)); Db.setFlag("yvIs", false); assertNull(Isler.hatirla(0, 0)); Db.setFlag("yvIs", true)
        Db.setFlagStr("yvSimge", "otur,hedef,gece"); Db.setFlag("yvSimgeB", false); assertEquals(listOf("otur", "bugun", "gece"), Avlu.simgeler()); Db.setFlagStr("yvSimge", ""); assertTrue("bugun" in Avlu.simgeler())
        for (k in Isler.AD.keys) Yol.setFlag(k, true); Yol.edit { it.remove("arapca") }; Db.setFlagStr("yvIsSus", "")
    }
    /** Her amelin kendi çiçeği: devam ettikçe büyür, bırakınca yalnız o kapanır, dönünce eski boyuyla açar */
    @Test fun amelCicekleri() {
        Yol.init(ctx); temiz(); Yol.init(ctx); for (k in listOf("zikir", "hadis", "kuran", "namaz")) Yol.setFlag(k, true); fun bosalt() { for (i in 0..59) Yol.edit(Yol.dayKey(i)) { o -> o.keys().asSequence().toList().forEach { o.remove(it) } } }
        bosalt(); Db.setFlagStr("bitki", ""); for (i in 1..25) Yol.edit(Yol.dayKey(i)) { it.put("dua", true) }; for (i in 6..20) Yol.edit(Yol.dayKey(i)) { it.put("z0", 3) }
        val l = Bitki.liste(); val dua = l[7]!!; val zikir = l[6]!!; assertEquals(25, dua.n); assertEquals("dün yapıldı, sabah hâlâ açık", 1f, dua.acik); assertEquals(2, dua.kac); assertEquals(15, zikir.n); assertTrue("bırakılan kapanmaya başlar ${zikir.acik}", zikir.acik in .01f.. .4f); assertNull("hiç yapılmayan görünmez", l[9])
        Yol.edit { it.put("z0", 1) }; val z = Bitki.liste()[6]!!; assertEquals("dönünce eski boyuyla", 16, z.n); assertEquals(1f, z.acik); assertTrue(z.boy > zikir.boy)
        // iki gün girilmedi: aradaki günler eklenir, boy küçülmez
        bosalt(); Db.setFlagStr("bitki", Yol.dayKey(3).let { "${it.take(4)}-${it.substring(4, 6)}-${it.drop(6)}" }.let { if (Db.today().contains("-")) it else it.replace("-", "") } + "|" + List(14) { if (it == 7) "30,0" else "0,0" }.joinToString(";"))
        val y = Bitki.liste()[7]!!; assertEquals(30, y.n); assertEquals(3, y.ara); Yol.setFlag("zikir", false); assertNull(Bitki.liste()[6]); Yol.setFlag("zikir", true); Db.setFlagStr("bitki", "")
    }
    /** Bahçenin kuralları: tasarımın gunGec tablosuyla aynı */
    @Test fun bahceKurallari() {
        var h = BahceHal(); repeat(30) { h = h.gec(true) }; assertEquals(BahceHal(30, 30, 0), h); assertEquals("ay sonunda dere tam", 1f, h.pot, .001f); assertEquals("başta dere yok", 0f, BahceHal(2).pot, .001f); assertTrue("üçüncü gün belirir", BahceHal(3).pot > .15f)
        val iki = h.gec(false).gec(false); assertEquals("bir iki boş gün yalnız çiçekler", h.copy(bos = 2), iki)
        val uc = iki.gec(false); assertEquals(29, uc.k); assertEquals(.8f, uc.su); assertEquals(1f, uc.yp); assertEquals(.5f, uc.my); assertEquals(2 / 3f, uc.fn, .001f); val bes = uc.gec(false).gec(false); assertEquals("beşinci gün fenerler sönük", 0f, bes.fn); assertEquals(.8f, bes.yp)
        var on = bes; repeat(5) { on = on.gec(false) }; assertEquals(10, on.bos); assertEquals("onuncu gün dere kurur", 0f, on.su); assertEquals(0f, on.yp); assertEquals("dolu gün sayısı hiç azalmaz", 30, on.a); assertEquals("dalların boyu kalır", 1f, on.boy); var cok = on; repeat(80) { cok = cok.gec(false) }; assertEquals("temel kalır", 2, cok.k)
        val d1 = on.gec(true); assertEquals(on.k + 1, d1.k); assertTrue("su sızar", d1.su >= .25f); assertEquals("ilk fener", 1 / 3f, d1.fn, .001f); val d3 = d1.gec(true).gec(true); assertEquals("yapraklar üç günde", 1f, d3.yp); assertEquals(1f, d3.fn, .001f); var d7 = d3; repeat(4) { d7 = d7.gec(true) }; assertEquals("su bir haftada", 1f, d7.su, .02f); assertEquals(1f, d7.my, .001f)
        repeat(200) { d7 = d7.gec(true) }; assertEquals(120, d7.a); assertEquals(30, d7.k); assertEquals(on, BahceHal.oku(on.yaz())); assertNull(BahceHal.oku("bozuk"))
    }
    /** Güneş namaz vakitleriyle yürür: soldan doğar, öğlede en yüksek, akşam sağdan batar; renkler sıçramaz */
    @Test fun gunesinYolu() {
        val s = intArrayOf(390, 480, 790, 940, 1070, 1160); fun an(m: Int) = An.saat(m, s)
        for (m in 0 until 1440) { val x = an(m); assertEquals("$m", 1f, x.w.sum(), .001f) }
        for (m in 0 until 1439) { val x = an(m); val y = an(m + 1); for (i in 0..4) assertTrue("$m sıçradı", kotlin.math.abs(x.w[i] - y.w[i]) < .06f) }
        assertEquals("gece", 1f, an(120).w[0], .001f); assertFalse(an(120).gunes); assertEquals(1f, an(120).ay, .001f); assertEquals("öğle", 1f, an(800).w[2], .001f); assertEquals(0f, an(800).ay, .001f)
        assertTrue(an(485).gunes && !an(440).gunes && !an(1110).gunes); assertTrue("soldan sağa", an(500).r.ax < an(790).r.ax && an(790).r.ax < an(1050).r.ax); assertTrue("öğlede en yüksek", (490..1060 step 10).all { an(it).r.ay >= an(790).r.ay - .01f }); assertTrue("ayetin altında kalır", an(790).r.ay > 280f)
        assertTrue("doğuş ve batışta kızıllık", an(485).kizil > .9f && an(1065).kizil > .9f && an(790).kizil == 0f); assertEquals("bozuk vakitte çökmez", 1f, An.saat(600, intArrayOf(5, 4, 3, 2, 1, 0)).w.sum(), .001f)
        assertEquals(484, An.adim(485, s)); assertEquals(800, An.adim(803, s))
        // ay akşam girince ufkun üstünde soluk belirir, gece parlar; şekli hicrî güne göre
        assertTrue(an(1090).ay in .5f.. .8f && an(1090).my < 330f && an(1300).ay == 1f); for (m in 1071 until 1300) assertTrue("$m ay sıçradı", kotlin.math.abs(an(m).ay - an(m + 1).ay) < .08f)
        fun g(n: Int) = An.saat(1300, s, n)
        assertTrue(g(1).dolun < .05f && g(1).dolun > 0f && g(8).dolun in .4f.. .7f && g(15).dolun > .98f && g(28).dolun < .1f); assertEquals(0f, g(29).dolun, 0f); assertEquals(0f, g(30).dolun, 0f)
    }
    /** Kayıtlardan bahçeye: eski sayaç geçer, boş gün bitmeden sayılmaz, dün sonradan işaretlenirse görür, baştan başlama yalnız bahçeyi siler */
    @Test fun bahceKaydi() {
        Yol.init(ctx); temiz(); Yol.init(ctx); fun sil() { for (k in listOf("fidan", "bahce", "bahceEski", "bitki")) Db.setFlagStr(k, "") }
        fun bosalt() { for (i in -1..70) Yol.edit(Yol.dayKey(i)) { o -> o.keys().asSequence().toList().forEach { o.remove(it) } } }
        sil(); bosalt(); assertEquals(BahceHal(), Bahce.hal())
        sil(); Db.setFlagStr("fidan", "${Db.today()}|46"); assertEquals("eski dolu günler geçer", BahceHal(46, 30), Bahce.hal())
        sil(); for (i in 1..10) Yol.edit(Yol.dayKey(i)) { it.put("dua", true) }; assertEquals(BahceHal(10, 10), Bahce.hal()); assertEquals("aynı gün değişmez", Bahce.hal(), Bahce.hal())
        Yol.edit { it.put("hal", "yorgun") }; assertEquals("hâl seçmek de sayılır", 11, Bahce.hal().a); Yol.edit { it.remove("hal"); it.put("q0", true); it.put("m1", true); it.put("niyet", "x") }; assertEquals("kendiliğinden yazılan sayılmaz", 10, Bahce.hal().a)
        // dört gün önce kaydedildi, sonra hiç girilmedi: üç tam boş gün geçti
        bosalt(); Db.setFlagStr("bahce", "${Yol.dayKey(3)}|${BahceHal(30, 30).yaz()}"); assertEquals(3, Bahce.hal().bos); assertEquals(29, Bahce.hal().k)
        Yol.edit(Yol.dayKey(1)) { it.put("f0", true) }; assertEquals("dün sonradan işaretlendi", 0, Bahce.hal().bos); assertEquals(31, Bahce.hal().a)
        Db.setFlagStr("bahce", "${Yol.dayKey(-2)}|${BahceHal(12, 12).yaz()}"); assertEquals("saat geri alınınca bozulmaz", BahceHal(12, 12), Bahce.hal())
        // baştan başla ve geri al
        bosalt(); for (i in 1..5) Yol.edit(Yol.dayKey(i)) { it.put("f1", true); it.put("dua", true) }; sil(); val once = Bahce.hal(); val cicek = Bitki.liste().map { it?.n }; assertEquals(5, once.a); assertEquals(5, cicek[1])
        Bahce.bastan(); assertEquals(BahceHal(), Bahce.hal()); assertTrue(Bitki.liste().all { it == null }); assertTrue("ana kayıt durur", Yol.day(Yol.dayKey(2)).optBoolean("f1")); assertTrue(Bahce.geriAlinir)
        Yol.edit { it.put("dua", true) }; assertEquals(1, Bahce.hal().a); assertEquals(1, Bitki.liste()[7]!!.n); assertTrue(Bahce.geriAl()); assertEquals("aradaki gün de sayılır", 6, Bahce.hal().a); assertEquals(6, Bitki.liste()[7]!!.n); assertFalse(Bahce.geriAlinir); assertFalse(Bahce.geriAl())
        // yarım mazeretli gün: her vakit kendi işaretiyle korunur
        sil(); bosalt(); Yol.setFlag("namaz", true); Yol.setFlag("kuran", true); for (g in 2..6) Yol.edit(Yol.dayKey(g)) { for (i in 0..4) it.put("f$i", true); it.put("kuran", 1) }; Yol.edit(Yol.dayKey(1)) { it.put("f0", true); it.put("m2", true); it.put("m3", true); it.put("m4", true) }
        val l = Bitki.liste(); assertEquals("mazeretli vakit açık kalır", listOf(0, 1, 0, 0, 0), (0..4).map { l[it]!!.ara }); assertEquals("Kur'an yarım günde bugünkü gibi", 1, l[5]!!.ara); Yol.edit(Yol.dayKey(1)) { it.put("m0", true); it.put("m1", true); it.remove("f0") }; Db.setFlagStr("bitki", ""); assertTrue((0..5).all { Bitki.liste()[it]!!.ara == 0 })
        bosalt(); sil(); assertEquals(0, Avlu.cicek()); Yol.edit { it.put("dua", true); it.put("z0", 5); it.put("f0", true) }; assertEquals(3, Avlu.cicek())
        assertFalse(Avlu.agirGecti()); for (i in 0..3) Yol.edit(Yol.dayKey(i)) { it.put("hal", "uzgun") }; assertTrue(Avlu.agirGecti()); sil(); bosalt()
    }
    @Test fun eskiYedekler() {
        fun e(a: String, t: Long) = Backup.Eski(android.net.Uri.EMPTY, a, 1, t)
        val l = listOf(e("SadeceTelefon-yedek-2026-12-20-0900.zip", 1), e("SadeceTelefon-yedek-2026-12-24-0900.zip", 4), e("SadeceTelefon-yedek-2026-12-25-0900 (1).zip", 5), e("SadeceTelefon-yedek-2026-12-22-0900.zip", 2),
            e("SadeceTelefon-kitaplar.zip", 9), e("SadeceTelefon-kitaplar (1).zip", 3), e("tatil.zip", 0), e("SadeceTelefon-1.3.4.apk", 0))
        assertEquals(setOf("SadeceTelefon-yedek-2026-12-20-0900.zip", "SadeceTelefon-kitaplar (1).zip"), Backup.fazla(l, 3).map { it.ad }.toSet())
        assertEquals("hiç yedeksiz bırakmaz", 3, Backup.fazla(l, 0).count { it.ad.contains("yedek") })
    }
    /** Yaşanan kayıp: yeni kurulumun boş yedekleri eski dolu yedeği klasörden atıyordu */
    @Test fun oncekiKurulumunYedegiKalir() {
        fun e(g: String, kur: String, gun: Int, boy: Long = 100) = Backup.Eski(android.net.Uri.EMPTY, "SadeceTelefon-yedek-2026-12-$g.zip", boy, 0, kur, gun)
        val l = listOf(e("26-0900", "yeni", 2), e("25-2300", "yeni", 1), e("25-1200", "yeni", 1), e("24-0900", "yeni", 1), e("23-0900", "yeni", 0), e("22-0900", "eski", 40), e("21-0900", "eski", 39), e("10-0900", "", -1, 100), e("09-0900", "", -1, 900), e("08-0900", "", -1, 90))
        val sil = Backup.fazla(l, 3).map { it.ad.drop(28).take(7) }.toSet()
        assertEquals(setOf("25-1200", "23-0900", "21-0900", "08-0900"), sil)
        // kayıt silinip baştan başlanmış: dolu olan yine kalır
        assertFalse(Backup.fazla(listOf(e("26-0900", "a", 1), e("25-0900", "a", 1), e("20-0900", "a", 60)), 1).any { it.gun == 60 })
    }
    /** Kitaplı yedek de aynı seride: ayrıca saklanır, günlük yedekle geri yüklenen kitaplar ondan alınır */
    @Test fun tamYedek() {
        assertTrue(Regex("SadeceTelefon-yedek-\\d{4}-\\d\\d-\\d\\d-\\d{6}\\.zip").matches(Backup.fileName())); assertTrue(Backup.fileName(true).endsWith("-tam.zip"))
        fun e(g: String, boy: Long, kur: String = "a") = Backup.Eski(android.net.Uri.EMPTY, "SadeceTelefon-yedek-2026-12-$g.zip", boy, 0, kur, 5)
        val l = listOf(e("28-090000", 1), e("27-090000", 1), e("26-090000", 1), e("25-090000", 1), e("22-090000-tam", 900), e("15-090000-tam", 800), e("10-090000-tam", 700, "b"))
        val sil = Backup.fazla(l, 3).map { it.ad.drop(28) }; assertFalse("son tam yedek kalır", sil.any { it.startsWith("22-") }); assertFalse("önceki kurulumunki kalır", sil.any { it.startsWith("10-") }); assertTrue(sil.any { it.startsWith("15-") })
        // tam yedekten yalnız kitap ve ses: ayarlara dokunmaz
        val f = java.io.File(Sesler.dir(ctx), "Zikrim.m4a").apply { writeText("ses") }; assertTrue(Backup.kitapVar(ctx)); Db.setFlagStr("deneme_k", "eski"); val b = java.io.ByteArrayOutputStream().also { Backup.write(ctx, it, true) }.toByteArray()
        f.delete(); Db.setFlagStr("deneme_k", "yeni"); assertTrue(Backup.restore(ctx, b.inputStream(), kitap = true)); assertEquals("yeni", Db.flagStr("deneme_k")); assertEquals("ses", f.readText())
        Db.setFlagStr("booksSig", ""); assertTrue(Backup.tamGerek(ctx)); f.delete(); Db.setFlagStr("deneme_k", "")
    }
    /** Kilit ekranındaki satır: açılınca gelir, silinince o vakit için geri gelmez, kapatılınca gider */
    @Test fun siradakiVakit() {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java); val sh = org.robolectric.Shadows.shadowOf(nm); org.robolectric.Shadows.shadowOf(ctx as android.app.Application).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val la = Db.lat; val lo = Db.lon; Db.lat = 41.0; Db.lon = 29.0; try {
            VakitBildirim.acik = false; VakitBildirim.kur(ctx); assertNull(sh.getNotification(VakitBildirim.NO)); VakitBildirim.acik = true; VakitBildirim.kur(ctx)
            val n = sh.getNotification(VakitBildirim.NO); val s = VakitBildirim.sirada()!!; assertNotNull(n); assertEquals("${s.first} ${s.second}", n.extras.getString("android.title")); assertTrue(s.third > System.currentTimeMillis()); assertEquals(0L, s.third % 60_000L)
            assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0); assertEquals(android.app.Notification.VISIBILITY_PUBLIC, n.visibility)
            val v = n.contentView.apply(ctx, android.widget.FrameLayout(ctx)); assertTrue(v.findViewById<android.widget.Chronometer>(R.id.vakit_kalan).isCountDown)
            nm.cancel(VakitBildirim.NO); VakitBildirim.kur(ctx); assertNull("silinen aynı vakitte dönmez", sh.getNotification(VakitBildirim.NO)); VakitBildirim.kur(ctx, true); assertNotNull(sh.getNotification(VakitBildirim.NO))
            VakitBildirim.acik = false; VakitBildirim.kur(ctx); assertNull(sh.getNotification(VakitBildirim.NO)) } finally { Db.lat = la; Db.lon = lo; VakitBildirim.acik = false; Db.setFlagStr("vakitAt", "") }
    }
    /** Bildirimleri toplama: hangi raf bekler, hangi bildirim beklemez, ne zaman haber verilir */
    @Test fun bildirimToplama() {
        try { Toplu.kip = "namaz"; val k = Toplu::kova
            for (x in listOf("com.instagram.android", "com.google.android.youtube", "com.trendyol", "com.pozitron.hepsiburada", "com.google.android.gm", "com.microsoft.office.outlook")) assertEquals(x, Toplu.SONRA, k(x))
            for (x in listOf("com.whatsapp", "org.telegram.messenger", "com.akbank.android", "com.ziraat.ziraatmobil", "com.getir", "com.inovel.app.yemeksepeti", "com.bilinmeyen.uygulama", "com.google.android.calendar", "com.waze", "com.google.android.apps.photos")) assertEquals(x, Toplu.HEMEN, k(x))
            fun a(raf: String, y: String, kat: String? = null, m: Boolean = false) = Toplu.acil(raf, kat, m, false, y)
            assertTrue(a("alisveris", "Kargon yola çıktı") && a("alisveris", "Kurye kapıda") && a("posta", "Doğrulama kodun 482913") && a("sosyal", "482913 is your Instagram code") && a("sosyal", "Ahmet: selam", m = true) && a("video", "Canlı", "call"))
            assertFalse(a("alisveris", "Sepetinde %20 indirim, ücretsiz kargo!") || a("alisveris", "Kupon kodu 2026: hediye") || a("sosyal", "Ali fotoğrafını beğendi") || a("video", "Yeni video") || a("posta", "Haftalık bülten"))
            Toplu.appYaz("com.trendyol", 0); assertEquals(Toplu.HEMEN, k("com.trendyol")); Toplu.appYaz("com.trendyol", 2); assertEquals(Toplu.SUS, k("com.trendyol")); Toplu.appYaz("com.trendyol", 1); assertEquals(Toplu.SONRA, k("com.trendyol"))
            Toplu.rafYaz("oyun", Toplu.HEMEN); assertEquals(Toplu.HEMEN, Toplu.rafKova("oyun"))
            // haber saatleri: günde beş kez, hep ileride
            val la = Db.lat; val lo = Db.lon; Db.lat = 41.0; Db.lon = 29.0; var t = 1_798_400_000_000L; val g = (1..10).map { val n = Toplu.sonraki(t); assertTrue(n > t); t = n; n }; assertTrue("günde beş", g[5] - g[0] in 23 * 3_600_000L..25 * 3_600_000L); Db.lat = la; Db.lon = lo
            Toplu.kip = "60"; assertTrue(Toplu.sonraki(t) - t <= 3_600_000L)
            val h = listOf("sosyal", "alisveris", "sosyal").mapIndexed { i, r -> NotifService.Held("k$i", if (r == "sosyal") "com.instagram.android" else "com.trendyol", "b", "m", i.toLong(), null, r) }; assertEquals("Sosyal medya 2 · Alışveriş 1", Toplu.ozet(h))
        } finally { Db.edit("com.trendyol") { it.notif = 0 }; Db.setFlagInt("tk_com.trendyol", 0); Db.setFlagInt("tr_oyun", 0); Db.setFlagStr("topluKip", ""); Db.setFlagStr("topluBas", ""); Db.setFlagStr("topluAt", "") }
    }
    @Test fun halSirasi() { Db.setFlagStr("hg_a_x", ""); val g = ArrayList<Int>()
        repeat(6) { val s = Huzur.karisik("x", "a", 6); assertEquals((0..5).toList(), s.sorted()); g += s[0]; Huzur.goruldu("x", "a", s[0], 6) }; assertEquals("görülmeyen önce gelir", 6, g.distinct().size)
        assertNotEquals("tur bitince hemen aynısı gelmez", g.last(), Huzur.karisik("x", "a", 6)[0]); Db.setFlagStr("hg_a_x", "")
        for (h in Huzur.HAL) { val k = h.yap.map { it.kisa }; assertEquals(h.ad, k.size, k.distinct().size); for (x in k) assertTrue(x, x.length <= 18) } }
    @Test fun baskaHadisVeIfade() {
        val k = listOf("sec_hadis", "gor_hadis", "sec_arapca", "gor_arapca", "bilinen_arapca"); k.forEach { Db.setFlagStr(it, "") }
        val h = Yol.hadisToday(); assertEquals("gün içinde aynı", h, Yol.hadisToday()); Yol.degistir("hadis"); assertNotEquals(h, Yol.hadisToday()); assertEquals(Yol.hadisToday(), Yol.hadisToday())
        val gorulen = HashSet<String>(); repeat(20) { gorulen += Yol.hadisToday()!!.first; Yol.degistir("hadis") }; assertEquals("tekrarsız", 20, gorulen.size)
        val a = Yol.arabicToday().ar; Yol.degistir("arapca", true); assertNotEquals(a, Yol.arabicToday().ar); assertEquals(listOf(a), Yol.bildiklerim().map { it.ar })
        repeat(Yol.ARABIC.size * 2) { Yol.degistir("arapca"); assertNotEquals("bilinen gelmez", a, Yol.arabicToday().ar) }
        Yol.bilmiyorum(Yol.bildiklerim()[0]); assertTrue(Yol.bildiklerim().isEmpty())
        // hepsi bilinse de boş kalmaz
        repeat(Yol.ARABIC.size + 3) { Yol.degistir("arapca", true) }; assertTrue(Yol.arabicToday().ar.isNotEmpty()); k.forEach { Db.setFlagStr(it, "") }
        // okundu işareti: hatırlatma o gün bir daha gelmez
        Yol.setFlag("hadis", true); Yol.edit { it.put("hadis", true) }; for (v in 0..4) for (n in 0..6) assertNotEquals("hadis", Isler.hatirla(v, n)?.first); Yol.edit { it.remove("hadis") }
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
