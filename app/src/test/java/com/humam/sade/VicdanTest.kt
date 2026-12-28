package com.humam.sade

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Engeller kapalı kipi ve "işim sosyal medya" */
class VicdanTest : DbTestBase() {
    private val IG = "com.instagram.android"
    private fun d(p: String = IG) = Policy.decide(ctx, p, now())
    private fun uyku() { Db.modes.removeAll { it.id == 4 }; Db.modes += Mode(4, "Uyku").apply { block.add(IG); dnd = true }; Db.schedule.clear()
        for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, 4); Db.setFlag("elTakvim", true) }

    private fun plan() { Db.setFlagStr("smartPlan", "{\"stage\":1}"); assertTrue(Smart.current != null) }

    private val DAY = 24 * HOUR
    /** Bütün gün süren plan modu */
    private fun planModu(uyku: Boolean): Int { val id = (0..5000).first { Smart.isPlanMode(it) }; Db.modes.removeAll { it.id == id }; Db.modes += Mode(id, "Plan").apply { block.add(IG); dnd = uyku }
        Db.schedule.clear(); for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, id); return id }

    @Test fun plansizHerSeyBekletmeli() {
        Db.schedule.clear(); Db.schedule += Slot(127, 0, 1439, 1); Db.mode(1)!!.block.add(IG)
        assertTrue(Plansiz.aktif); assertEquals("eski takvim sayılmaz", 0, Policy.current().mode.id)
        assertTrue(d() is Policy.Decision.Friction); Db.setCatRule(Auto.SOCIAL, 0); assertTrue("elle serbest bırakılamaz", d() is Policy.Decision.Friction)
        assertTrue("tarayıcı niyet sorar", d("com.android.chrome") is Policy.Decision.Friction && Oturum.niyetNow("com.android.chrome"))
        Oturum.start("com.android.chrome", 15, work = false, link = true); assertTrue(d("com.android.chrome") is Policy.Decision.Allow)
        assertTrue("sıradan uygulama açık", d("com.android.settings") is Policy.Decision.Allow)
        plan(); assertFalse(Plansiz.aktif); assertTrue(d("com.android.chrome").let { it is Policy.Decision.Friction } == false || Db.sessionActive("com.android.chrome", now()))
    }

    @Test fun veliTakvimiSurer() {
        Db.schedule.clear(); for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, 1); Db.mode(1)!!.block.add(IG)
        Db.setPin("1234"); assertFalse(Plansiz.aktif); assertEquals(1, Policy.scheduled().mode.id)
        Vicdan.basla(Vicdan.TAM); assertFalse("PIN varken ara yok", Vicdan.acik)
    }

    @Test fun molaHaklariIkiyeKatlar() {
        plan(); planModu(false); Db.setCatLimit(Auto.SOCIAL, 30); Db.edit(IG) { it.limit = 20 }
        assertTrue((d() as Policy.Decision.Friction).over != null)
        Vicdan.basla(Vicdan.BIR); assertTrue(Vicdan.mola); assertEquals(60, Policy.catLimit(Auto.SOCIAL)); assertEquals(40, Policy.limitOf(IG)); assertEquals("ayar değişmez", 30, Db.catLimit(Auto.SOCIAL))
        assertTrue("kapalı saat bekletmeli", (d() as Policy.Decision.Friction).over == null)
        assertEquals(2, Vicdan.katAt(now() - HOUR, now() + HOUR)); assertEquals(1, Vicdan.katAt(now() - 3 * DAY, now() - 2 * DAY))
        Vicdan.bitir(); assertEquals(30, Policy.catLimit(Auto.SOCIAL)); assertTrue((d() as Policy.Decision.Friction).over != null)
        Smart.stop(); Vicdan.basla(Vicdan.YEDI); assertFalse("plansız mola yok", Vicdan.mola)
    }

    @Test fun molaUykuyuDegistirmez() { plan(); planModu(true); val once = d(); Vicdan.basla(Vicdan.YEDI); assertEquals(once::class, d()::class); assertTrue(d() is Policy.Decision.Block) }

    @Test fun silesimTamamenKapatir() {
        plan(); planModu(true); Db.edit("a.b") { it.block = true }; Vicdan.basla(Vicdan.TAM)
        assertTrue(Vicdan.tam && !Vicdan.mola); assertTrue(d() is Policy.Decision.Allow); assertTrue(d("a.b") is Policy.Decision.Allow); assertEquals(0, Policy.current().mode.id)
        Policy.startSilence(30, false); assertTrue("elle başlatılan sürer", d() is Policy.Decision.Block); Policy.endSilence()
        Vicdan.bitir(); assertTrue(d() is Policy.Decision.Block); assertTrue("plan silinmedi", Smart.current != null)
        Vicdan.basla(Vicdan.TAM, now() - 8 * DAY); assertFalse("kendiliğinden biter", Vicdan.acik); assertTrue(Vicdan.bitisMesaji(ctx) != null); assertEquals(null, Vicdan.bitisMesaji(ctx))
    }

    @Test fun araHaklari() {
        val t = now(); assertEquals(0, Vicdan.kalanGun(Vicdan.BIR, t)); Vicdan.basla(Vicdan.BIR, t); assertEquals("ayda iki", 0, Vicdan.kalanGun(Vicdan.BIR, t))
        Vicdan.basla(Vicdan.BIR, t + 5 * DAY); assertEquals(25, Vicdan.kalanGun(Vicdan.BIR, t + 5 * DAY)); assertEquals(0, Vicdan.kalanGun(Vicdan.BIR, t + 30 * DAY))
        assertEquals(0, Vicdan.kalanGun(Vicdan.YEDI, t)); Vicdan.basla(Vicdan.TAM, t); assertEquals("ortak hak", 30, Vicdan.kalanGun(Vicdan.YEDI, t))
    }

    @Test fun medyaGecedeTekTur() {
        uyku(); Medya.ac(180); assertEquals("üst sınır", 30, Medya.dk)
        val f = d(); assertTrue(f is Policy.Decision.Friction && f.workOnly)
assertEquals("dengeli", 15, Gece.medyaKalan()); val t = now()
        Db.addWorkSession(IG, t, t + 10 * MIN); assertEquals(5, Gece.medyaKalan()); Db.closeWorkSession(IG, t + 2 * MIN); assertEquals("erken çıkanın hakkı yanmaz", 13, Gece.medyaKalan())
        assertEquals("Reels gecede en çok 10 dk", 10, Medya.leftMin()); repeat(8) { Medya.watch(75_000) }; assertEquals(0, Medya.leftMin()); assertEquals(20, Medya.hak() - Medya.usedMin())
        Db.addWorkSession(IG, t + 3 * MIN, t + 16 * MIN); assertTrue(d() is Policy.Decision.Block)
        Db.setSession(IG, now(), now() + 5 * MIN); Db.setWork(IG, true); assertTrue("başlamış iş oturumu sürer", d() is Policy.Decision.Allow)
        assertFalse(Medya.night("com.whatsapp", Policy.current().mode))
    }

    @Test fun medyaSuresi() {
        Medya.ac(10)
        assertEquals(Medya.Tur.ACIK, Medya.watch(0)); val a = (1..60).map { Medya.watch(10_000) }          // 60 × 10 sn = 10 dk
        assertEquals(1, a.count { it == Medya.Tur.AZ_KALDI }); assertEquals(Medya.Tur.SIMDI_BITTI, a.last()); assertEquals(10, Medya.usedMin()); assertEquals(Medya.Tur.KAPALI, Medya.watch(1000))
        plan(); Vicdan.basla(Vicdan.BIR); assertEquals("molada iki katı", 10, Medya.leftMin()); Medya.watch(600_000); assertEquals("tek videoya en çok 90 sn", 690_000, Medya.usedMs())
    }

    @Test fun medyaciyaGerekli() {
        assertFalse(Oturum.risky(IG)); Medya.ac(20, setOf(IG)); assertTrue(Oturum.risky(IG) && Oturum.niyetNow(IG)); assertFalse(Medya.gerekli("com.twitter.android"))
        plan(); planModu(false); val f = d() as Policy.Decision.Friction; assertTrue("odakta da niyet ekranı", f.over == null && !f.workOnly)
        Oturum.start(IG, 30, work = true, link = false); assertTrue(d() is Policy.Decision.Allow)
        planModu(true); assertFalse("uykuda niyet ekranı yok", Oturum.niyetNow(IG))
        Medya.acArg("d30|a.b,c.d"); assertEquals(setOf("a.b", "c.d"), Medya.apps); assertEquals(30, Medya.dk); Medya.acArg("40"); assertEquals("eski istek video sayısıydı", 20, Medya.dk)
    }

    @Test fun kisaVideoSiniri() {
        KisaHak.hak = 0; Db.setFlagStr("bekleyen", ""); assertFalse(KisaHak.on);
        assertFalse(Bekleyen.kisaHak(20)); assertEquals(20, KisaHak.hak); assertTrue("sınır varken sayım kapanmaz", Db.featReels); assertFalse("az önce konduysa hemen düzelir", Bekleyen.kisaHak(30)); assertEquals(30, KisaHak.hak)
        Db.setFlagStr("yk_kvHak", "1"); assertFalse("azaltmak hemen", Bekleyen.kisaHak(15)); assertEquals(15, KisaHak.hak); assertTrue("artırmak yarın", Bekleyen.kisaHak(50)); assertEquals(15, KisaHak.hak); assertEquals(50, Bekleyen.deger("kvHak", "")); assertTrue(KisaHak.durum().contains("yarından itibaren 50"))
        assertTrue(Bekleyen.kisaHak(0)); assertEquals(15, KisaHak.hak); KisaHak.hak = 0; Db.setFlagStr("bekleyen", "")
    }
    /** Süreyle sınır: sosyal medya süresinin yarısı; süre azalınca o da azalır, gevşetmek yarına kalır */
    /** Uykuya alışma: adımlar haftalık, zor haftada sorar, kayıt yoksa eski kurallar aynen */
    @Test fun uykuyaAlisma() {
        val g = 86_400_000L; val bugun = System.currentTimeMillis(); val eskiP = Db.flagStr("smartProfile")
        try {
            Db.setFlagStr("uykuAl", ""); Db.setFlagStr("uykuSor", ""); assertEquals("eski kullanıcı", 3, Uyku.adim); Smart.profile = Smart.Profile(tempo = 2); assertEquals(2, Uyku.tempo)
            Uyku.ayarla(true, 0); assertEquals(1, Uyku.adim); assertEquals(0, Uyku.tempo); assertEquals(7, Uyku.kalanGun()); Uyku.kal(); Uyku.ileri(); assertEquals(2, Uyku.adim); Uyku.ileri(); assertEquals(3, Uyku.adim); Uyku.ileri(); assertEquals(3, Uyku.adim)
            Uyku.ayarla(true, 1); assertEquals("dengeli hatırlatmayı atlar", 2, Uyku.adim); Uyku.ayarla(false, 1); assertEquals(3, Uyku.adim); assertEquals(listOf(2, 1), listOf(0, 1).map { Uyku.hafta(it) })
            assertEquals(23 * 60 + 45, Uyku.sonrakiYatis(5, 23 * 60, 1)); assertEquals("hedefi geçmez", 23 * 60, Uyku.sonrakiYatis(23 * 60 + 10, 23 * 60, 2)); assertEquals("hedeften erkense dokunmaz", 22 * 60, Uyku.sonrakiYatis(22 * 60, 23 * 60, 2)); assertEquals(60, Uyku.sonrakiYatis(60, -1, 1))
            val p = Smart.Profile().apply { sleep = 23 * 60; wake = 7 * 60 }; val ig = "com.instagram.android"; fun gun(ago: Int, dk: Int) = Rhythm.DayData(1, ago, mapOf(ig to IntArray(24).also { it[1] = dk; it[14] = 90 }))
            assertEquals("yalnız uyku saati sayılır", 3, Uyku.zorGece(listOf(gun(1, 40), gun(2, 30), gun(3, 20), gun(4, 5), gun(5, 0), gun(9, 60)), 2, p))
            // hedefe iniş: tutturulan haftalar
            assertEquals(listOf(135, 115, 100, 85, 70, 60), Smart.yolu(160, 60, 1)); assertTrue(Smart.yolu(50, 60, 1).isEmpty()); assertTrue(Smart.yolu(160, 60, 2).size < Smart.yolu(160, 60, 1).size && Smart.yolu(160, 60, 0).size > Smart.yolu(160, 60, 1).size); assertEquals(60, Smart.yolu(300, 60, 0).last())
            val q = Smart.Profile.from(Smart.Profile().apply { yatisHedef = 1380; uykuSec = 1; gunBas = 900 }.toJson()); assertEquals(listOf(1380, 1, 900), listOf(q.yatisHedef, q.uykuSec, q.gunBas)); assertEquals(null, Smart.Profile.from(Smart.Profile().toJson()).gunBas)
        } finally { Db.setFlagStr("smartProfile", eskiP); Db.setFlagStr("uykuAl", ""); Db.setFlagStr("uykuSor", ""); Db.setFlagStr("uykuHaber", "") }
    }
    /** İlk adımda uyku saatinde hiçbir uygulama kapanmaz, yalnız bekletilir; ikinci adımda kapanır */
    @Test fun uykuAdimiKurali() {
        try { plan(); val id = planModu(true); Smart.profile = Smart.Profile(tempo = 0); Db.mode(id)!!.let { it.block += IG; Db.saveModes() }
            Db.setFlagStr("uykuAl", ""); assertTrue(Policy.decide(ctx, IG).let { it is Policy.Decision.Block }); Uyku.ayarla(true, 0)
            val d = Policy.decide(ctx, IG); assertTrue("$d", d is Policy.Decision.Friction && d.reason!!.contains("kapatmıyorum")); Uyku.ileri(); assertTrue(Policy.decide(ctx, IG) is Policy.Decision.Block)
        } finally { Db.setFlagStr("uykuAl", ""); Db.setFlagStr("uykuHaber", "") }
    }
    /** Sabah yatanın günü kalkışıyla başlar, namaz kaydı imsakla döner; günün kapanışı gündüz uyuyanda da doğru */
    @Test fun gunKalkisla() {
        val eski = Db.dayStart
        try { Db.dayStart = 300; assertEquals(300, Gun.startMin()); assertFalse(Gun.kalkisla()); assertEquals(300, Yol.dayStartMin()); Db.dayStart = 15 * 60; assertEquals(900, Gun.startMin()); assertTrue(Gun.kalkisla()); assertEquals("namaz kaydı imsakla", Gun.imsakMin(), Yol.dayStartMin()); assertTrue(Gun.label().contains("15:00"))
            assertEquals(listOf(true, true, false, false), listOf(22 * 60, 60, 600, 1200).map { Koc.kapanis(it, 22 * 60 + 30, 300) }); assertEquals("08.00'de yatan", listOf(true, true, false, false), listOf(7 * 60, 12 * 60, 16 * 60, 23 * 60).map { Koc.kapanis(it, 7 * 60 + 30, 900) })
        } finally { Db.dayStart = eski }
    }
    @Test fun kisaVideoSuresi() {
        KisaHak.hak = 0; Db.setFlagStr("bekleyen", ""); Db.setFlagStr("smartPlan", ""); Db.setCatLimit(Auto.SOCIAL, 90)
        assertEquals(45, KisaHak.dkOf(KisaHak.YARISI)); assertEquals(30, KisaHak.dkOf(KisaHak.UCTEBIR)); assertEquals("13 sn", 210, KisaHak.video(45))
        Bekleyen.kisaHak(KisaHak.YARISI); assertTrue(KisaHak.on && KisaHak.sure); assertEquals(45, KisaHak.tavan()); assertTrue(KisaHak.yazi(KisaHak.hak).contains("45 dk"))
        Db.setCatLimit(Auto.SOCIAL, 60); assertEquals("sosyal medya azalınca", 30, KisaHak.tavan())
        Db.logAdd("kvMs", 29 * 60_000); assertTrue(KisaHak.kalanMs() > 0); assertEquals("29 / 30 dk", KisaHak.balon()); Db.logAdd("kvMs", 60_000); assertEquals(0L, KisaHak.kalanMs())
        Db.setFlagStr("yk_kvHak", "1"); assertTrue("yarın", Bekleyen.kisaHak(KisaHak.DK + 40)); assertEquals(KisaHak.YARISI, KisaHak.hak); assertFalse("hemen", Bekleyen.kisaHak(KisaHak.DK + 20)); assertEquals(20, KisaHak.tavan())
        assertTrue("video sayısından süreye geçiş de karşılaştırılır", KisaHak.gevsek(KisaHak.DK + 30, 20) && !KisaHak.gevsek(KisaHak.DK + 5, 100))
        KisaHak.hak = 0; Db.setFlagStr("bekleyen", ""); Db.setFlagStr("yk_kvHak", "")
    }
    /** Uyku dilimi kişinin düzeninden: gündüz uyuyan gece çalışanın gecesi "uyku" sayılmaz */
    @Test fun sonUykuVardiyali() {
        fun an(g: Int, s: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, g, s, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val eski = Db.flagStr("smartProfile")
        try {
            Db.setFlagStr("smartProfile", ""); assertEquals(null, GunSonu.sonUyku(an(16, 21)))
            Smart.profile = Smart.Profile().apply { sleep = 23 * 60; wake = 7 * 60 }; assertEquals(an(15, 23) to an(16, 7), GunSonu.sonUyku(an(16, 21)))
            Smart.profile = Smart.Profile().apply { role = 1; shift = 1; sleep = 8 * 60; wake = 15 * 60 }; assertEquals(an(16, 8) to an(16, 15), GunSonu.sonUyku(an(16, 21))); assertEquals("uykusu bitmeden önceki", an(15, 8) to an(15, 15), GunSonu.sonUyku(an(16, 7)))
        } finally { Db.setFlagStr("smartProfile", eski) }
    }
    @Test fun rafTurleri() {
        fun t(ad: String, pkg: String) = Raf.tur(AppEntry(ad, pkg, android.content.ComponentName(pkg, "a"), android.os.Process.myUserHandle(), false, 0L))
        for ((ad, pkg, k) in listOf(Triple("Ziraat Mobil", "com.ziraat.ziraatmobil", "banka"), Triple("İşCep", "com.pozitron.iscep", "banka"), Triple("e-Devlet Kapısı", "tr.gov.turkiye.edevlet.kapisi", "resmi"), Triple("Yemeksepeti", "com.inovel.app.yemeksepeti", "alisveris"), Triple("Instagram", "com.instagram.android", "sosyal"),
            Triple("WhatsApp", "com.whatsapp", "iletisim"), Triple("Gmail", "com.google.android.gm", "is"), Triple("Kur'an-ı Kerim", "com.x.kuran", "din"), Triple("Duolingo", "com.duolingo", "egitim"), Triple("Ayarlar", "com.android.settings", "araclar"), Triple("Spotify", "com.spotify.music", "video"), Triple("Bilinmez", "q.w.e", "diger"))) assertEquals(ad, k, t(ad, pkg))
        val e = AppEntry("Papara", "com.papara.app", android.content.ComponentName("com.papara.app", "a"), android.os.Process.myUserHandle(), false, 0L); val f = AppEntry("Bilinmez", "q.w.e", android.content.ComponentName("q.w.e", "a"), android.os.Process.myUserHandle(), false, 0L)
        Db.setFlagStr("raf", ""); Db.setFlagStr("rafSira", ""); Db.folders.clear(); assertEquals(listOf("banka", "diger"), Raf.sekmeler(listOf(e, f)).map { it.id }); Raf.kaydir("banka", 1, listOf("banka", "diger")); assertEquals(listOf("diger", "banka"), Raf.sekmeler(listOf(e, f)).map { it.id })
        Raf.tasi(f, "f:Dernek"); assertEquals(setOf("f:Dernek", "banka"), Raf.sekmeler(listOf(e, f)).map { it.id }.toSet()); Raf.tasi(f, "banka"); assertEquals(listOf("banka"), Raf.sekmeler(listOf(e, f)).map { it.id }); Raf.gizle("banka"); assertTrue(Raf.sekmeler(listOf(e, f)).isEmpty())
        Db.setFlagStr("raf", ""); Db.setFlagStr("rafSira", ""); Db.folders.clear(); Db.saveFolders()
    }
    @Test fun reelsAraUyari() {
        assertTrue(Reels.hizli(List(10) { 1500L })); assertFalse(Reels.hizli(List(10) { 9000L })); assertFalse(Reels.hizli(List(9) { 500L }))
        assertEquals(null, Reels.soru(19, true)); assertTrue(Reels.soru(20, true)!!.contains("Aradığını buldun mu")); assertTrue(Reels.soru(40, false) != null)
        Db.logInc("reels"); Db.logInc("reelsIs"); assertEquals("iş ve boş vakit birlikte sayılır", 2, Reels.toplam())
    }

    @Test fun tarayiciSosyalSayilmaz() {
        val ch = "com.android.chrome"; val e = AppEntry("Chrome", ch, android.content.ComponentName(ch, "x"), android.os.Process.myUserHandle(), false, 0L, android.content.pm.ApplicationInfo.CATEGORY_SOCIAL)
        assertEquals(Auto.NONE, Auto.kind(e)); plan(); Smart.profile = Smart.profile.also { it.needed.add(ch) }
        assertTrue("gerekli Chrome bekletilmez", d(ch) is Policy.Decision.Allow); assertTrue(Policy.explain(ctx, ch).any { it.first == "Gerekli işaretli." })
        Db.edit(ch) { it.cat = Auto.SOCIAL }; assertTrue(Policy.explain(ctx, ch).any { it.first.contains("Türünü elle") })
    }

    @Test fun taninmayanTarayici() {
        val x = "com.mi.globalbrowser"; Oturum.browserSet = setOf(x, "com.android.chrome"); Oturum.browserFor = Apps.cache
        try {
            assertEquals(Auto.BROWSER, Auto.reportKind(x)); assertEquals(Auto.BROWSER, Auto.reportKind("com.android.chrome")); assertEquals("kuralı yok", Auto.NONE, Auto.kindOf(x))
            assertTrue("plansızda da sorar", d(x) is Policy.Decision.Friction); plan(); Db.schedule.clear()
            assertTrue("serbest saatte de sorar", d(x) is Policy.Decision.Friction); assertTrue("izlenen beklemez", d("com.android.chrome") is Policy.Decision.Allow)
            Db.setSession(x, now(), now() + 5 * MIN); assertTrue(d(x) is Policy.Decision.Allow); Db.setSession(x, 0, 0)
            planModu(true); assertTrue("uykuda kapalı", d(x) is Policy.Decision.Block)
            planModu(false); Db.modes.last().block.add("com.android.chrome"); assertTrue("eski planın listesinde kalsa da açılır", d("com.android.chrome") is Policy.Decision.Allow)
            Vicdan.basla(Vicdan.TAM); assertTrue(d(x) is Policy.Decision.Allow)
        } finally { Oturum.browserSet = null; Oturum.browserFor = null }
    }

    @Test fun reelsGeriSayimi() {
        val z = Reels.Iz(); val s = 1000L; val t = 1_000_000L
        assertEquals(0L, z.video(t)); assertTrue(z.acik); assertEquals(10 * s, z.video(t + 10 * s))
        assertEquals("görülmeden 'yok'a güvenilmez", 0L, z.bak(t + 14 * s, false)); z.bak(t + 18 * s, false); assertTrue(z.acik)
        assertEquals("sık yazmaz", 0L, z.bak(t + 20 * s, true)); assertEquals(15 * s, z.bak(t + 25 * s, true)); assertEquals("dolmak üzereyse hemen", 4 * s, z.bak(t + 29 * s, true, hemen = true))
        z.bak(t + 33 * s, true); z.bak(t + 37 * s, false); assertTrue("tek bakışta kapanmaz", z.acik); assertEquals("yalnız görüldüğü ana kadar", 4 * s, z.bak(t + 41 * s, false)); assertFalse(z.acik); assertEquals(0L, z.gecen(t + 60 * s))
        assertEquals("kaydırmadan girince de başlar", 0L, z.bak(t + 100 * s, true)); assertTrue(z.acik)
        z.bak(t + 120 * s, null); assertTrue(z.acik); assertEquals("bilinmiyorsa 90 sn sonra kapanır", 90 * s, z.bak(t + 200 * s, null)); assertFalse(z.acik)
        z.video(t); assertEquals(5 * s, z.kapat(t + 5 * s)); assertFalse(z.acik)
    }

    @Test fun gunlukKayitHizli() {
        // 400 günlük kayıt: okumak ucuz, bir kaydırmanın bütün sayaçları tek yazım
        val g = org.json.JSONObject(); val c = java.util.Calendar.getInstance(); val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        repeat(399) { c.add(java.util.Calendar.DAY_OF_MONTH, -1); g.put(f.format(c.time), org.json.JSONObject().apply { repeat(40) { n -> put("alan$n", n * 7) } }) }
        ctx.getSharedPreferences(prefAdi(), 0).edit().putString("log", g.toString()).commit()
        Db.logInc("x"); assertEquals(273, Db.logDay(f.format(c.time)).optInt("alan39"))
        val once = Db.logDay(Db.today()); val a = System.nanoTime(); repeat(20_000) { Db.logDay(Db.today()).optInt("x") }; val oku = (System.nanoTime() - a) / 1_000_000
        val b = System.nanoTime(); repeat(20) { Db.logToplu { repeat(6) { n -> Db.logInc("t$n") } } }; val yaz = (System.nanoTime() - b) / 1_000_000 / 20
        // eski yöntem: her okumada ve her artışta baştan çözüp bütününü yazmak
        val sp = ctx.getSharedPreferences(prefAdi(), 0); val e0 = System.nanoTime(); repeat(50) { org.json.JSONObject(sp.getString("log", "{}")!!).optJSONObject(Db.today()) }; val eOku = (System.nanoTime() - e0) / 50_000
        val e1 = System.nanoTime(); repeat(10) { repeat(6) { org.json.JSONObject(sp.getString("log", "{}")!!).toString() } }; val eYaz = (System.nanoTime() - e1) / 1_000_000 / 10
        java.io.File("build/ekran").apply { mkdirs() }.resolve("perf.txt").writeText("PERF kayit ${g.toString().length / 1024} KB | okuma eski ${eOku} us, yeni ${oku * 1000 / 20_000} us | kaydirma yazimi eski ${eYaz} ms, yeni ${yaz} ms\n")
        assertTrue("okuma $oku ms", oku < 2000); assertEquals(20, Db.logDay(Db.today()).optInt("t5")); assertEquals("eski görüntü değişmez", 0, once.optInt("t5"))
        assertTrue(ctx.getSharedPreferences(prefAdi(), 0).getString("log", "")!!.contains("\"t5\":20"))
    }
    private fun prefAdi() = "sade"

    @Test fun kilitBosVakitleAsilmaz() {
        Medya.ac(20, setOf(IG)); plan(); Db.schedule.clear(); Db.setCatDays(Auto.SOCIAL, 0)
        val f = d(); assertTrue(f is Policy.Decision.Friction && f.workOnly)
        Db.setSession(IG, now(), now() + 5 * MIN); Db.setWork(IG, false); assertTrue("boş vakit oturumu açmaz", d() is Policy.Decision.Friction)
        Db.setWork(IG, true); assertTrue("iş oturumu açar", d() is Policy.Decision.Allow)
        Medya.on = false; Db.setWork(IG, false); assertTrue("medyacı değilse kapalı", d() is Policy.Decision.Block)
    }

    @Test fun eskiSurumdenGecis() {
        Db.setFlagStr("rahatUntil", "${now() + 3 * DAY}"); Gecis.calis(); assertTrue("rahat hafta sürer", Vicdan.tam); Vicdan.bitir(); Gecis.calis(); assertFalse("bir kez", Vicdan.tam)
        Db.setFlag("gecis1", false); Db.setFlagStr("rahatUntil", ""); Db.schedule.clear(); Db.schedule += Slot(127, 1320, 420, 4); Db.schedule += Slot(31, 510, 930, 1); Gecis.calis(); assertTrue("genç kurulumu kalır", Policy.elTakvim)
    }

    /** Kaçan serbest saat: aynı gün, bir kez, işe ve yatmadan önceye taşmadan */
    @Test fun kacanSerbestSaat() {
        plan(); val id = planModu(false); val tt = Smart.T_OTHER; fun h(s: Int): Int { return s * 60 / BugunPlan.CELL }
        val base = IntArray(BugunPlan.N) { if (it in h(17) until h(18)) -1 else id }
        val tur = { i: Int -> when (i) { in h(9) until h(16) -> Smart.T_WORK; in h(17) until h(18) -> Smart.T_SOCIAL; in h(22) until h(23) -> Smart.T_BED; in h(23) until BugunPlan.N -> Smart.T_SLEEP; else -> tt } }
        fun k(c: IntArray, dk: Int, ac: Int = 0) = Kacan.hesap(c, base, tur, dk) { _, _ -> ac }
        assertEquals("saat gelmeden yok", 0, k(base, 16 * 60 + 30).dk); assertEquals("sürerken yok", 0, k(base, 17 * 60 + 30).dk)
        assertEquals("kullandıysa yok", 0, k(base, 19 * 60, 10).dk); k(base, 19 * 60).let { assertEquals(60, it.dk); assertEquals(60, it.simdi) }
        k(base, 21 * 60 + 30).let { assertEquals(60, it.dk); assertEquals("yatmadan önceye taşmaz", 30, it.simdi) }; k(base, 22 * 60 + 10).let { assertEquals(0, it.simdi); assertTrue(it.neden.contains("Yatmadan")) }
        val y = Kacan.tasi(base, k(base, 19 * 60 + 2), 19 * 60 + 2, 30); assertTrue((h(19) until h(19) + 6).all { y[it] == -1 }); assertEquals(id, y[h(19) + 6])
        assertEquals("serbest süre artmaz", base.count { it < 0 }, y.count { it < 0 }); assertEquals(null, BugunPlan.check(y, y, base, 20 * 60))
        assertEquals("kullandıktan sonra yalnız kalan", 30, Kacan.hesap(y, base, tur, 20 * 60) { f, _ -> if (f >= 19 * 60) 25 else 0 }.dk)
    }

    /** Gerçek plan kurulumu: serbest saatte sosyal medya, video, oyun beklemesiz; plan kalkınca yine bekletmeli */
    @Test fun planinSerbestSaatiBeklemesiz() {
        val x = "com.twitter.android"; Db.schedule.clear(); assertTrue("plansız bekletmeli", d(x) is Policy.Decision.Friction)
        Smart.apply(ctx, org.json.JSONObject("{\"stage\":1,\"modes\":[],\"slots\":[],\"apps\":[]}"), Smart.Profile()); assertTrue(Policy.serbestSaat())
        for (p in listOf(x, IG, "com.google.android.youtube")) assertTrue("$p ${d(p)}", d(p) is Policy.Decision.Allow)
        val id = planModu(false); Db.mode(id)!!.block.add(x); assertTrue("kapalı saat aynı", d(x) is Policy.Decision.Friction)
        Db.schedule.clear(); Db.edit(x) { it.friction = true }; assertTrue("kendi koyduğu bekleme kalır", d(x) is Policy.Decision.Friction); Db.edit(x) { it.friction = false }
        Smart.stop(); assertTrue("plan kalkınca bekletmeli", d(x) is Policy.Decision.Friction)
    }

    @Test fun medyaciSerbestSaatte() {
        plan(); Db.schedule.clear(); Medya.ac(20, setOf(IG)); assertTrue(Policy.serbestSaat())
        assertTrue("serbest saatte sorulmaz ${d()}", d() is Policy.Decision.Allow); assertTrue("başka uygulama değişmez", d("com.twitter.android") is Policy.Decision.Friction)
        planModu(false); assertTrue("odakta sorulur", d() is Policy.Decision.Friction)
        Db.setSession(IG, now(), now() + 15 * MIN); Db.setWork(IG, false); assertTrue("boş vakit odağı aşmaz", d() is Policy.Decision.Friction)
        assertTrue((Policy.asil(ctx, IG) as Policy.Decision.Friction).over!!.startsWith("mode:"))
        Oturum.bak(IG, 5); assertTrue("bakış geçer", d() is Policy.Decision.Allow); Db.setFlagStr("bak_$IG", ""); Db.setWork(IG, true); assertTrue(d() is Policy.Decision.Allow)
        Db.schedule.clear(); Db.setSession(IG, 0, 0); Db.edit(IG) { it.friction = true }; assertTrue("kendi koyduğu bekleme kalır", d() is Policy.Decision.Friction)
    }

    @Test fun erkenBitirmeHakkiGeriVerir() {
        val t = now(); Vicdan.basla(Vicdan.TAM, t); assertEquals(30, Vicdan.kalanGun(Vicdan.TAM, t)); assertTrue(Vicdan.erkenBitir(t + 10 * MIN)); assertEquals("ilk saatte hak yanmaz", 0, Vicdan.kalanGun(Vicdan.TAM, t + HOUR))
        Vicdan.basla(Vicdan.TAM, t + HOUR); assertFalse("ayda bir kez", Vicdan.erkenBitir(t + HOUR + MIN)); assertTrue(Vicdan.kalanGun(Vicdan.TAM, t + 2 * HOUR) > 0)
        Vicdan.basla(Vicdan.BIR, t); assertFalse(Vicdan.erkenBitir(t + 2 * HOUR))
        Db.setFlag("gecis2", false); Gecis.calis(now() + 8 * DAY); assertEquals("denemede harcanan hak sayılmaz", 0, Vicdan.kalanGun(Vicdan.TAM))
    }

    @Test fun geceTarayici() {
        val ch = "com.android.chrome"; plan(); val id = planModu(true); Db.mode(id)!!.block.add(ch)
        assertTrue("uykuda tamamen kapanmaz", d(ch) is Policy.Decision.Friction); Db.setSession(ch, now(), now() + 5 * MIN); assertTrue(d(ch) is Policy.Decision.Allow)
        assertEquals(10, Gece.tarAdim); assertEquals(30, Gece.tarToplam); Gece.gir(ch); assertEquals(1, Gece.haftaGece()); assertEquals(0, Gece.haftaGece(1))
    }

    private val YT = "com.google.android.youtube"; private val AI = "com.anthropic.claude"; private val BANKA = "com.ornek.banka"
    private fun gerekliUyku(): Int { plan(); val id = planModu(true); Smart.profile = Smart.Profile().apply { needed.addAll(listOf(YT, AI, BANKA)) }
        Db.mode(id)!!.friction.addAll(listOf(YT, AI, BANKA)); return id }

    /** Oyalayan gerekli: gecede 15 dk iş, dolunca kapalı; medyacının uygulamasıyla aynı süreden */
    @Test fun geceOyalayanGerekli() {
        gerekliUyku(); assertTrue(Gece.oyalayan(YT)); assertEquals(0, Gece.sureli(YT))
        val f = d(YT); assertTrue("yalnız iş $f", f is Policy.Decision.Friction && f.workOnly); val t = now()
        Db.addWorkSession(YT, t, t + 10 * MIN); assertEquals(5, Gece.medyaKalan())
        Medya.ac(20, setOf(IG)); assertFalse(Gece.oyalayan(IG)); assertTrue("medyacı aynı kapıda", d(IG).let { it is Policy.Decision.Friction && it.workOnly })
        Db.addWorkSession(IG, t + 10 * MIN, t + 16 * MIN); assertTrue(d(YT) is Policy.Decision.Block); assertTrue("ikisi aynı süreden", d(IG) is Policy.Decision.Block)
        assertTrue("gerekli olmayan video kapalı", !Gece.oyalayan("com.zhiliaoapp.musically"))
        Db.schedule.clear(); assertFalse("gündüz etkilenmez", Gece.oyalayan(YT)); assertEquals(0, Gece.sureli(AI))
    }

    /** Yapay zekâ ve diğer gerekliler hiç kapanmaz: önce rahat süre, sonra bekleme */
    @Test fun geceYapayZekaVeGerekli() {
        val id = gerekliUyku(); assertEquals(Gece.YZ, Gece.sureli(AI)); assertEquals(Gece.DIGER, Gece.sureli(BANKA)); assertEquals("WhatsApp kendi kuralında", 0, Gece.sureli("com.whatsapp")); assertEquals(0, Gece.sureli("com.android.chrome"))
        for (p in listOf(AI, BANKA)) { assertTrue(d(p).let { it is Policy.Decision.Friction && !it.workOnly }); Db.setSession(p, now(), now() + 5 * MIN); assertTrue(d(p) is Policy.Decision.Allow); Db.setSession(p, 0, 0) }
        Db.mode(id)!!.friction.clear(); assertTrue("listede olmasa da sorar", d(AI) is Policy.Decision.Friction); Db.mode(id)!!.block.add(AI); assertTrue("eski planda kapalı kalmasın", d(AI) is Policy.Decision.Friction)
        assertEquals(30, Gece.rahat); Gece.kapi(Gece.YZ, 0).let { assertEquals(listOf(5, 15), it.sureler); assertEquals(10, it.bekle); assertFalse(it.doldu) }
        assertEquals(listOf(5), Gece.kapi(Gece.YZ, 22).sureler); assertEquals(listOf(5, 15, 30), Gece.kapi(Gece.DIGER, 0).sureler); assertEquals(0, Gece.kapi(Gece.DIGER, 0).bekle)
        val b = (1..6).map { Gece.kapi(Gece.YZ, 30).bekle.also { Gece.ustGir(Gece.YZ) } }; assertEquals("bekleme büyür", listOf(30, 60, 90, 120, 120, 120), b)
        assertEquals("diğerinde sabit", 10, Gece.kapi(Gece.DIGER, 99).bekle); assertTrue(Gece.kapi(Gece.DIGER, 99).doldu)
        assertEquals(15, Gece.adim(0)); assertEquals(8, Gece.adim(22)); assertEquals(5, Gece.adim(45))
        val s = now(); Oturum.start(AI, 5, work = true, link = false, resume = false); assertEquals(5, Oturum.onContinue(AI, 5)); assertTrue(Db.sessionEnd(AI) <= s + 5 * MIN + 5000); assertEquals("iş süresi medyacıdan yemez", 15, Gece.medyaKalan())
        Db.setPin("1234"); Smart.profile = Smart.Profile(); assertEquals("velinin kuralı", 0, Gece.sureli(AI))
    }

    @Test fun sureArtirmakYarin() {
        assertFalse("ilk sınır hemen", Bekleyen.appSure(IG, "IG", 45)); assertFalse("yeni konan ilk 10 dk değişir", Bekleyen.appSure(IG, "IG", 0)); Bekleyen.appSure(IG, "IG", 30); Db.setFlagStr("yk_appLim$IG", ""); assertEquals(30, Db.cfg(IG).limit)
        assertTrue(Bekleyen.appSure(IG, "IG", 60)); assertTrue(Bekleyen.appSure(IG, "IG", 0)); assertEquals("bugün değişmez", 30, Db.cfg(IG).limit); assertEquals(0, Bekleyen.deger("appLim", IG))
        assertFalse(Bekleyen.appSure(IG, "IG", 15)); assertEquals(15, Db.cfg(IG).limit); assertEquals("sıkılaştırmak bekleyeni siler", null, Bekleyen.deger("appLim", IG))
        assertTrue(Bekleyen.isSure(240)); assertEquals(180, Db.workCap); assertFalse(Bekleyen.isSure(180)); assertEquals("sayfayı açıp kapatmak silmez", 240, Bekleyen.deger("workCap", ""))
        Bekleyen.apply(); assertEquals(180, Db.workCap); Bekleyen.add(Bekleyen.Item("workCap", "", 240, Gun.key(1), "x")); Bekleyen.apply(); assertEquals(240, Db.workCap)
        assertFalse(Bekleyen.isSure(60)); assertEquals(60, Db.workCap)
    }

    @Test fun kuralKaldirmakYarin() {
        for (t in listOf("appFr", "appBl")) { fun v() = Db.cfg(IG).let { if (t == "appBl") it.block else it.friction }
            Bekleyen.kural(t, IG, "IG", true); assertTrue(v()); assertFalse("yanlışlıkla konan geri alınır", Bekleyen.kural(t, IG, "IG", false)); assertFalse(v())
            Bekleyen.kural(t, IG, "IG", true); Db.setFlagStr("yk_$t$IG", ""); assertTrue(Bekleyen.kural(t, IG, "IG", false)); Bekleyen.apply(); assertTrue("bugün sürer", v()); assertTrue(Bekleyen.kuralAdi(t, IG, "a", "b").contains("vazgeç"))
            Bekleyen.kural(t, IG, "IG", true); assertEquals("yeniden istemek bekleyeni siler", null, Bekleyen.deger(t, IG))
            Bekleyen.add(Bekleyen.Item(t, IG, 0, Gun.key(1), "x")); Bekleyen.apply(); assertFalse(v()) }
    }

    @Test fun sosyalEtiketiKanitDegil() {
        val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }; val H = "com.hasenat.uzman"
        fun e(p: String) = AppEntry(p, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L, category = android.content.pm.ApplicationInfo.CATEGORY_SOCIAL)
        try { alan.set(Apps, listOf(e(H), e(IG))); plan(); val id = planModu(true); Db.mode(id)!!.block.add(H); Db.modes.forEach { it.block.add(H) }
            assertEquals(Auto.NONE, Auto.kindOf(H)); assertEquals(Auto.SOCIAL, Auto.kindOf(IG)); assertTrue(Auto.belirsiz(H)); assertFalse(Auto.belirsiz(IG))
            Auto.apply(Apps.cache); assertTrue("eski listelerden çıkar", Db.modes.none { H in it.block }); assertTrue("cevaba kadar bekletmeli, uykuda da kapanmaz", d(H) is Policy.Decision.Friction)
            Auto.sosyalCevap(listOf(H), emptySet()); assertTrue(d(H) is Policy.Decision.Allow); assertFalse(Auto.belirsiz(H))
            Auto.sosyalCevap(listOf(H), setOf(H)); assertEquals(Auto.SOCIAL, Auto.kindOf(H)); assertTrue(H in Db.mode(1)!!.block); Auto.placeManual(H, Auto.NONE); assertFalse(H in Db.mode(1)!!.block)
        } finally { alan.set(Apps, old) }
    }

    @Test fun yardimSayaci() {
        assertTrue(Yardim.gor("pano")); repeat(7) { Yardim.gun("pano"); assertTrue(Yardim.gor("pano")); Db.setFlagStr("yS_pano", "") }; Yardim.gun("pano"); Yardim.gun("pano"); assertFalse("8. gün", Yardim.gor("pano"))
        assertTrue("hiç açılmayan durur", Yardim.gor("kart")); Yardim.izlendi("kart"); assertFalse(Yardim.gor("kart")); Yardim.sec(1); assertTrue(Yardim.gor("kart")); Yardim.sec(2); assertFalse(Yardim.gor("yol")); Yardim.sec(0); assertTrue(Yardim.gor("pano"))
    }

    @Test fun anketAksamlari() {
        plan(); Db.schedule.clear(); Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true)
        assertFalse("gündüz sormaz", YeniActivity.aksam(12)); assertTrue(YeniActivity.aksam(20)); Db.setFlagStr("anketSonra", Db.today()); assertFalse("bu akşam değil", YeniActivity.aksam(20))
        Db.setFlagStr("anketSonra", Gun.key(1)); assertTrue("ertesi akşam yine", YeniActivity.aksam(20)); Db.setFlag("anketGitti", true); assertFalse(YeniActivity.aksam(20)); Db.setFlag("anketGitti", false); Db.setFlag("anketKapat", true); assertFalse(YeniActivity.aksam(20))
    }

    @Test fun anketMetni() {
        assertEquals(null, YeniActivity.metin(" ", "b")); Db.setFlagInt("anket_kural", 2)
        val m = YeniActivity.metin("", "Sürüm 1")!!; assertTrue(m, m.contains("Bazen atlıyor") && !m.contains("ısınma") && m.endsWith("Sürüm 1"))
    }

    @Test fun anaEkranDuzeni() {
        assertEquals(listOf("vakit", "durum", "gorev", "devam", "uygulama", "arac", "soz"), Ev.sira()); assertTrue(Ev.acik("soz")); val iz = Ev.iz()
        Ev.siraYaz(listOf("soz", "vakit", "durum", "gorev", "devam", "uygulama", "arac")); assertEquals("soz", Ev.sira()[0]); Ev.setAcik("soz", false); assertFalse(Ev.acik("soz")); assertTrue(iz != Ev.iz())
        Goals.load(ctx); Goals.groups.clear(); val g = Goal(1, "x"); Goals.groups += g; assertEquals(null, Ev.siradaki(ctx))
        val a = GoalTask(1, "saatsiz", day = Db.today()); val b = GoalTask(2, "akşam", day = Db.today(), at = now() + HOUR); val c = GoalTask(3, "öğle", day = Db.today(), at = now() + MIN); val e = GoalTask(4, "başka gün")
        g.tasks += listOf(a, b, c, e); assertEquals("öğle", Ev.siradaki(ctx)!!.text); Ev.bitir(ctx, c); assertEquals("akşam", Ev.siradaki(ctx)!!.text); Ev.bitir(ctx, b); assertEquals("saatsiz", Ev.siradaki(ctx)!!.text)
        assertTrue(Ev.araclar(ctx).any { it.first == "tool:kitap" }); assertEquals("Kitap", Ev.ad(ctx, "tool:kitap")); val h = java.time.chrono.HijrahDate.now(); assertEquals("${h.get(java.time.temporal.ChronoField.DAY_OF_MONTH)} ${Yol.HIJRI_MONTHS[h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR) - 1]}", Ev.hicri())
        Goals.groups.clear(); Goals.save()
    }

    @Test fun reelsSuresi() {
        repeat(70) { Db.logInc(if (it < 30) "reelsIs" else "reels") }
        val l = { Db.logDay(Db.today()) }; assertEquals(70, Reels.adet(l())); assertEquals("ölçüm yokken 20 sn", 1_400_000L, Reels.sureMs(l()))
        repeat(70) { Reels.sureYaz(10_000) }; assertEquals("70 video × 10 sn", 700_000L, Reels.sureMs(l()))
        Reels.sureYaz(600_000); assertEquals("tek video en çok 90 sn", 790_000L, Reels.sureMs(l()))
    }

    @Test fun uyariKapaliykenDeSayar() { Db.featReels = false; assertFalse(Db.featReels); Medya.ac(20); assertTrue(Db.featReels) }

    @Test fun medyaEskiSayidanGecer() { Db.setFlagInt("medyaAdet", 60); Db.setFlagInt("medyaDk", 10); assertEquals(30, Medya.dk); Medya.dk = 10; assertEquals(10, Medya.dk) }
}
