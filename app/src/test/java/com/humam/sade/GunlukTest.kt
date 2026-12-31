package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric

class GunlukTest : DbTestBase() {
    @Test fun muhasebeAcilir() {
        // izin yokken de açılır, kutucuklar çizilir; gizle / sırala kalıcı
        val a = Robolectric.buildActivity(MuhasebeActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        Thread.sleep(300); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(!a.isFinishing)
        Gosterge.setHidden("muhOrd2", setOf("ozet"))
        assertEquals(setOf("ozet"), Gosterge.hidden("muhOrd2", MuhasebeActivity.defHidden()))
        val d = Gunluk.get(ctx, 3)
        assertTrue(d.empty)
        assertEquals(Gunluk.keyOf(Gunluk.start(3)), d.key)
    }

    @Test fun gostergeEklenirVeBekleyenUygulanir() {
        val i = Gosterge.addInst("bugun", "ozet", 7, true)
        assertEquals(listOf("w1"), Gosterge.insts("bugun").map { it.id })
        assertTrue(Gosterge.visible("todayOrd", "bugun", listOf("notif", "usage")).contains("w1"))
        Gosterge.setHidden("todayOrd", setOf("w1"))
        assertTrue(!Gosterge.visible("todayOrd", "bugun", listOf("notif", "usage")).contains("w1"))
        Gosterge.removeInst("bugun", i.id); assertTrue(Gosterge.insts("bugun").isEmpty())
        // gevşetme bugün eklenir, yarın uygulanır
        Db.setCatLimit(Auto.SOCIAL, 60)
        Bekleyen.add(Bekleyen.Item("catLim", "${Auto.SOCIAL}", 75, Db.today(), "x"))
        Bekleyen.apply(); assertEquals(60, Db.catLimit(Auto.SOCIAL))
        Bekleyen.add(Bekleyen.Item("catLim", "${Auto.SOCIAL}", 75, "20000101", "x"))
        Bekleyen.apply(); assertEquals(75, Db.catLimit(Auto.SOCIAL)); assertTrue(Bekleyen.list().isEmpty())
        // rahat hafta
        Vicdan.basla(Vicdan.TAM); assertTrue(Vicdan.tam); Vicdan.bitir(); assertTrue(!Vicdan.tam)
    }

    @Test fun konusmaSartla() {
        Db.setFlagStr("konusAt", "")
        repeat(3) { Db.logInc("acil") }
        assertTrue(Konusma.dueReason(ctx)!!.contains("3"))
        Db.setFlagStr("konusAt", System.currentTimeMillis().toString())
        assertEquals(null, Konusma.dueReason(ctx))       // cevaptan sonra 3 gün sorulmaz
        assertTrue(Konusma.alts(Robolectric.buildActivity(EkranTest.Bos::class.java).setup().get()).isNotEmpty())
    }

    /** Yeni kurulumun varsayılan düzeni; kullananın düzeni değişmez */
    @org.junit.Test fun yeniDuzen() {
        val once = Db.flagStr("duzen"); val sira = Db.flagStr("pageOrder"); val gl = Db.flagStr("gl_bugun"); val gc = Db.flagStr("gc_bugun_w1")
        Db.setFlagStr("pageOrder", ""); Db.setFlagStr("gl_bugun", ""); Db.setFlagStr("gc_bugun_w1", ""); Db.setFlagStr("duzen", "eski")
        org.junit.Assert.assertEquals(listOf(7, 6, 5, 0, 1, 2, 3, 4), Pages.order()); org.junit.Assert.assertTrue(Gosterge.insts("bugun").isEmpty()); org.junit.Assert.assertTrue("hepsi açık", MuhasebeActivity.defHidden().isEmpty())
        Db.setFlagStr("duzen", "yeni"); org.junit.Assert.assertEquals("ana ekran Ahiret Yolum ile Görevler arasında", listOf(7, 6, 5, 0, 2, 1, 3, 4), Pages.order())
        org.junit.Assert.assertEquals("uygulama", Gosterge.insts("bugun").single().tip); org.junit.Assert.assertEquals("her kutucuk tek sekmede", MuhasebeActivity.NATIVES.map { it.first }.toSet(), MuhasebeActivity.SEKMELER.flatMap { it.second }.let { l -> org.junit.Assert.assertEquals(l.size, l.toSet().size); l.toSet() })
        // eskiden kendiliğinden kapalı duranlar bir kez açılır, kişinin kapattığı kapalı kalır
        val hs = Db.flag("muhOrd2Hs"); val hh = Db.flagStr("muhOrd2H"); Db.setFlag("muhSekme", false); Gosterge.setHidden("muhOrd2", setOf("reels", "saat", "yol")); MuhasebeActivity.hepsiniAc(); org.junit.Assert.assertEquals(setOf("reels"), Gosterge.hidden("muhOrd2"))
        Gosterge.setHidden("muhOrd2", setOf("saat")); MuhasebeActivity.hepsiniAc(); org.junit.Assert.assertEquals("ikinci kez açmaz", setOf("saat"), Gosterge.hidden("muhOrd2")); Db.setFlagStr("muhOrd2H", hh); Db.setFlag("muhOrd2Hs", hs)
        val e = Gosterge.addInst("bugun", "reels", 7, true); org.junit.Assert.assertEquals(listOf("uygulama", "reels"), Gosterge.insts("bugun").map { it.tip })
        Gosterge.removeInst("bugun", "w1"); Gosterge.removeInst("bugun", e.id); org.junit.Assert.assertTrue("hepsi kaldırılınca hazır olan geri gelmez", Gosterge.insts("bugun").isEmpty())
        Db.setFlagStr("duzen", once); Db.setFlagStr("pageOrder", sira); Db.setFlagStr("gl_bugun", gl); Db.setFlagStr("gc_bugun_w1", gc)
    }
}
