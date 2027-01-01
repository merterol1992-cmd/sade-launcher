package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Ekranlar gerçek ölçülerde kurulur: sığma ve taşma denetlenir, görüntüleri app/build/ekran'a yazılır. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h790dp-440dpi")
class EkranTest : DbTestBase() {

    private fun idle(ms: Long = 60) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun shot(a: Activity, name: String) {
        val v = a.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val k = Bitmap.createScaledBitmap(b, 540, 540 * b.height / b.width, true)
        File("build/ekran").apply { mkdirs() }.resolve("$name.jpg").outputStream().use { k.compress(Bitmap.CompressFormat.JPEG, 78, it) }
        // mağaza görselleri için büyük boy
        if (name in setOf("akil_ev", "gelisim", "hikaye_0", "gorev_ozet", "avlu_1", "avlu_2", "avlu_3", "avlu_sakin", "mag_ev", "mag_konuk", "paylas_ayet", "mag_bekleme", "mag_kart")) File("build/ekran").resolve("b_$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 86, it) }
    }

    /** Bahçe: beş vakit ve evreler, yazısız */
    @Test fun bahceManzara() {
        prepare(); Yol.init(ctx); val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val b = BahceView(a); a.setContentView(b); idle(300); val g = BahceView::class.java.getDeclaredField("gecisAt").apply { isAccessible = true }
        fun ciz(ad: String, v: Int, h: BahceHal, n: Int, ara: Int = 0) { b.hal = h; b.goster(v); b.bitkiler(if (n == 0) emptyList() else List(14) { Bitki(n + it % 3, if (ara == 0) it % 5 / 4 else ara, ara == 0) }); idle(60); g.setLong(b, 0L); shot(a, "manzara_$ad") }
        val tam = BahceHal(120, 30); for (v in 0..4) ciz("$v", v, tam, 46); assertTrue("çiçeğe dokunulur", b.bul(b.width * 236f / 400, b.height - (860 - 716f) * b.height / 860) != null)
        var h = BahceHal(); ciz("g0", 2, h, 0); repeat(3) { h = h.gec(true) }; ciz("g3", 1, h, 3); repeat(12) { h = h.gec(true) }; ciz("g15", 3, h, 15); h = tam; repeat(6) { h = h.gec(false) }; ciz("b6", 2, h, 46, 6); repeat(5) { h = h.gec(false) }; ciz("b11", 0, h, 46, 11)
    }
    /** Geçen ayetler: iki saniyede gelir, animasyon kesilse de sürer, sayfa görünmezken uzarsa yazılar döner */
    @Test fun gecenAyetZinciri() {
        Yol.init(ctx); Db.setFlagInt("yvKapi", 2); Db.setFlag("yvAyet", true); val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val s = AvluPage(a); a.setContentView(s.view)
        fun alan(n: String) = AvluPage::class.java.getDeclaredField(n).apply { isAccessible = true }.get(s)
        val gecen = alan("gecen") as android.widget.LinearLayout; fun ilk() = (gecen.getChildAt(1) as? android.widget.TextView)?.text?.toString()
        s.refresh(); idle(300); AvluPage::class.java.getDeclaredMethod("yaziGit").apply { isAccessible = true }.invoke(s); idle(2200); val x = ilk(); assertTrue("iki saniyede ayet gelir", x != null)
        gecen.animate().cancel(); idle(16000); val y = ilk(); assertTrue("sıradaki gelir", y != null && x != y); gecen.animate().cancel(); idle(16000); assertTrue(y != ilk()); Db.setFlagInt("yvKapi", 0)
    }
    /** Güneşin yolu: saat saat; parçalar gizlenince; ayar sayfası */
    @Test fun gunesYurur() {
        prepare(); Yol.init(ctx); val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val b = BahceView(a); a.setContentView(b); idle(300); val g = BahceView::class.java.getDeclaredField("gecisAt").apply { isAccessible = true }
        b.hal = BahceHal(120, 30); b.bitkiler(List(14) { Bitki(40, 0, true) }); for (m in listOf(300, 395, 420, 450, 540, 780, 960, 1060, 1100, 1112, 1150, 1380)) { b.an(An.saat(m, null)); idle(60); g.setLong(b, 0L); shot(a, "gunes_$m") }
        b.hal = BahceHal(120, 30, gor = 4); b.bitkiler(emptyList()); b.canliGok = false; idle(60); g.setLong(b, 0L); shot(a, "gunes_parcasiz"); b.hal = BahceHal(120, 30, gor = 0); idle(60); g.setLong(b, 0L); shot(a, "gunes_gok")
        for (n in listOf(1, 4, 8, 12, 15, 19, 23, 27)) { b.an(An.saat(1300, null, n)); idle(60); g.setLong(b, 0L); shot(a, "ay_$n") }; b.an(An.saat(1125, null, 4)); idle(60); g.setLong(b, 0L); shot(a, "ay_aksam")
        run { val f = android.widget.LinearLayout(a).apply { orientation = 1; setBackgroundColor(android.graphics.Color.WHITE); setPadding(40, 200, 40, 40) }; val v = android.widget.RemoteViews(ctx.packageName, R.layout.vakit_bildirim).apply { setTextViewText(R.id.vakit_ad, "İkindi 15:24"); setImageViewBitmap(R.id.vakit_resim, VakitBildirim.resim(ctx)); setChronometerCountDown(R.id.vakit_kalan, true); setChronometer(R.id.vakit_kalan, android.os.SystemClock.elapsedRealtime() + 4_360_000L, "%s kaldı", false) }
            f.addView(v.apply(a, f)); a.setContentView(f); idle(100); shot(a, "vakit_bildirim"); a.setContentView(b) }
        val h = Robolectric.buildActivity(HuzurActivity::class.java, Intent().putExtra(HuzurActivity.M, "bahceAyar")).setup().get(); idle(1500); shot(h, "bahce_ayarlari"); val d = h.window.decorView; tasma(d); assertTrue(texts(d).contains("Güneş saate göre yürüsün") && texts(d).contains("Baştan başla"))
        try { var v: View? = findText(d, "Köşk"); while (v != null && !v.hasOnClickListeners()) v = v.parent as? View; v!!.performClick(); idle(400); assertFalse(Db.flag("bhKosk", true)); assertEquals(5, BahceView(a).also { Avlu.donat(it) }.hal.gor); Avlu.bahceKip = 2; assertTrue(BahceView(a).also { Avlu.donat(it) }.hal.yalnizGok) } finally { Db.setFlag("bhKosk", true); Db.setFlagInt("bhKip", 0) }
    }
    /** Yol ve bahçe: beş vakit, kapı, avlu, yolum ve bütün kapılar çizilir */
    @Test fun yolVeBahce() {
        prepare(); Yol.init(ctx); Db.setFlagStr("fidan", "${Db.today()}|46"); Db.setFlagStr("bitki", "${Db.today()}|46,0;46,0;30,2;12,5;40,0;44,0;25,0;10,0;3,9;22,1;0,0;8,4;5,0;15,0"); Yol.edit { it.put("f0", true); it.put("f1", true); it.put("dua", true); it.put("z0", 9); it.put("kuran", 1) }
        Hedef.cumle = "Sözü az, Kur'an'ı çok, evinde huzurlu bir kul"; Hedef.koy("aile", "yil", "Sofrada telefonsuz bir ev"); Hedef.koy("aile", "ay", "Haftada bir akşam yalnız onlara"); Hedef.koy("aile", "hafta", "Cuma akşamı birlikte Kur'an")
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val y = AvluPage(a); a.setContentView(y.view); Db.setFlagStr("kapiGun", ""); y.refresh(); idle(2500); shot(a, "avlu_kapi")
        val k = findText(a.window.decorView, "Kapı")!!; repeat(3) { k.performClick(); idle(2500) }; assertTrue("kapı kapanır", findText(a.window.decorView, "Kapı") == null); assertEquals(Db.today(), Db.flagStr("kapiGun"))
        val b = AvluPage::class.java.getDeclaredField("bahce").apply { isAccessible = true }.get(y) as BahceView; val vf = AvluPage::class.java.getDeclaredField("vakit").apply { isAccessible = true }; val ciz = AvluPage::class.java.getDeclaredMethod("ciz").apply { isAccessible = true }
        for (v in 0..4) { vf.set(y, v); b.goster(v); BahceView::class.java.getDeclaredField("gecisAt").apply { isAccessible = true }.setLong(b, 0L); ciz.invoke(y); idle(400); shot(a, "avlu_$v") }
        assertTrue(texts(y.view).contains("Otur") && texts(y.view).contains("Diğer")); tasma(y.view); assertFalse("avluda sayaç yok", Regex("[0-9]+ ?/ ?[0-9]+").containsMatchIn(texts(y.view)))
        findView(a.window.decorView) { it.contentDescription == "Bahçeyi gör" }!!.performClick(); idle(1500); shot(a, "avlu_bahce"); findView(a.window.decorView) { it.contentDescription == "Yazıları geri getir" }!!.performClick(); idle(1500)
        avluDokunus(a, y)
        for ((m, kk) in listOf("hal" to "daralmis", "otur" to "", "dua" to "", "dinle" to "", "dusun" to "", "yaz" to "", "defter" to "", "niyet" to "", "diger" to "", "duzen" to "", "gece" to "", "zikirler" to "", "bugun" to "", "is" to "zikir")) {
            val h = Robolectric.buildActivity(HuzurActivity::class.java, Intent().putExtra(HuzurActivity.M, m).putExtra(HuzurActivity.K, kk)).setup(); idle(1600); shot(h.get(), "huzur_$m")
            if (m == "otur") { findText(h.get().window.decorView, "5 dakika")!!.performClick(); idle(1600); shot(h.get(), "huzur_zikir"); val once = Yol.day().optInt("z0")
                findView(h.get().window.decorView) { it.contentDescription?.endsWith("söyledikçe dokun") == true }!!.performClick(); assertEquals(once + 1, Yol.day().optInt("z0"))
                repeat(Yol.zikirItems().size) { (findText(h.get().window.decorView, "Sonrakine geç") ?: findText(h.get().window.decorView, "Duaya geç"))!!.performClick(); idle(1500) }
                assertTrue("sessizlik otururken açık", Db.silenceActive); findText(h.get().window.decorView, "Âmin")!!.performClick(); idle(3600); assertFalse("bitince sessizlik kalkar", Db.silenceActive); shot(h.get(), "huzur_son") }
            if (m == "dusun") { val de = { t: String -> findText(h.get().window.decorView, t) }
                assertTrue(findView(h.get().window.decorView) { it is Cark } != null); de("Hepsini bir arada göster")!!.performClick(); idle(1500); shot(h.get(), "huzur_dusun_hepsi"); tasma(h.get().window.decorView)
                de("Sahabe")!!.performClick(); idle(1300); shot(h.get(), "huzur_sahabe"); val s0 = texts(h.get().window.decorView)
                de("Başka soru")!!.performClick(); idle(900); assertTrue("soru değişir", texts(h.get().window.decorView) != s0); idle(30_000); assertTrue(Yol.day().optBoolean("tefekkur")); h.get().onBack(); idle(1300); assertTrue(texts(h.get().window.decorView).contains("Ne düşünelim?")) }
            if (m == "hal") { val de = { t: String -> findText(h.get().window.decorView, t) }; val yana = { findView(h.get().window.decorView) { it is Yana } as Yana }; val metin = { texts(h.get().window.decorView) }
                tasma(h.get().window.decorView)
                // dokununca sıradaki ayet; ayetler bitince hadis
                val dokun = { (yana().getChildAt(0) as android.view.ViewGroup).getChildAt(0).let { (it as android.view.ViewGroup).getChildAt(0) }.performClick(); idle(700) }; val ay = Huzur.HAL.first { it.k == "daralmis" }.ayet; val gor = HashSet<String>()
                repeat(ay.size) { assertEquals(0, yana().sira); gor += ay.first { x -> metin().contains(x.meal) }.kaynak; dokun() }; assertEquals("hepsi bir kez", ay.size, gor.size); assertEquals("sonra hadis", 1, yana().sira); yana().git(1); idle(900); shot(h.get(), "huzur_hal_hadis"); yana().git(2); idle(900); shot(h.get(), "huzur_hal_dua"); assertTrue(de("Ellerini aç") != null); yana().git(3); idle(900); shot(h.get(), "huzur_hal_is"); tasma(h.get().window.decorView)
                // çark: ortadaki seçilir
                (findView(h.get().window.decorView) { it is Cark } as Cark).performClick(); idle(1500); shot(h.get(), "huzur_birak"); assertTrue(metin().contains("secdede duayı çoğaltın") && Db.silenceActive); h.get().onBack(); idle(1500); assertFalse("geri dönünce sessizlik kalkar", Db.silenceActive); assertEquals("kaldığı sayfaya döner", 3, yana().sira) }
            if (m == "dusun") { Db.setFlag("hzHepsi", false) }
            if (m == "diger") { findText(h.get().window.decorView, "Planım ve raporlarım  ›")!!.let { (it.parent as View).performClick() }; idle(1300); shot(h.get(), "huzur_planim"); h.get().onBack(); idle(1300); assertTrue(texts(h.get().window.decorView).contains("Nereye?")) }
            if (m == "is") { assertFalse("sormadan susmaz", Db.silenceActive); findText(h.get().window.decorView, "Evet")!!.performClick(); idle(900); assertTrue(Db.silenceActive && Db.flag("susSor")) }
            if (m == "dua" || m == "dusun" || m == "yaz") { val b = HuzurActivity::class.java.getDeclaredField("bahce").apply { isAccessible = true }.get(h.get()) as BahceView; val e = b.hal; val yr = when (m) { "dua" -> "gok"; "dusun" -> "dere"; else -> "agac" }
                val bit = { idle(100); BahceView::class.java.getDeclaredField("gecisAt").apply { isAccessible = true }.setLong(b, 0L); idle(300) }; b.yer(""); idle(2500); b.goster(0); bit(); b.yer(yr); idle(4000); shot(h.get(), "huzur_${m}_gece"); b.yer(""); idle(2500); b.hal = BahceHal(a = 5, k = 3); b.goster(2); bit(); b.yer(yr); idle(4000); shot(h.get(), "huzur_${m}_yeni"); b.hal = e; idle(3000) }
            if (m == "zikirler") { findText(h.get().window.decorView, "Zikir ekle")!!.performClick(); idle(1300); shot(h.get(), "huzur_zikir_ekle"); h.get().onBack(); idle(1300) }
            h.pause().stop().destroy()
        }
        // her hâlin her önerisi bir yere götürür; iyi hâl iki kısa sayfadır
        for (x in Huzur.HAL) { val h = Robolectric.buildActivity(HuzurActivity::class.java, Intent().putExtra(HuzurActivity.M, "hal").putExtra(HuzurActivity.K, x.k)).setup(); idle(1300); val y = findView(h.get().window.decorView) { it is Yana } as Yana
            for (s in 0..3) { y.git(s); idle(600); tasma(h.get().window.decorView) }; assertEquals(x.ad, if (x.iyi) 1 else 3, y.sira); if (x.k == "sevincli") { shot(h.get(), "huzur_iyi2"); y.git(0); idle(900); shot(h.get(), "huzur_iyi1") }; h.pause().stop().destroy() }
        val ay = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "yol")).setup().get(); idle(300); shot(ay, "ayar_yol"); assertTrue(findText(ay.window.decorView, "Baştan başla") != null); Bahce.bastan()
        val ay2 = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "yol")).setup().get(); idle(300); assertTrue(findText(ay2.window.decorView, "Bahçemi geri getir") != null && findText(ay2.window.decorView, "Baştan başla") == null); assertTrue(Bahce.geriAl()); assertTrue(Bahce.hal().a >= 46)
        val hd = Robolectric.buildActivity(HedefActivity::class.java).setup().get(); idle(600); shot(hd, "hedef"); findText(hd.window.decorView, "Ailem")!!.let { (it.parent as View).performClick() }; idle(300); val sv = findView(hd.window.decorView) { it is android.widget.ScrollView } as android.widget.ScrollView; sv.scrollTo(0, 900); idle(100); shot(hd, "hedef2")
        val ky = Robolectric.buildActivity(KayitActivity::class.java).setup().get(); idle(300); assertTrue(findText(ky.window.decorView, "Ahiret Yolum") != null)
        // klasik sayfaya dönüş
        Db.setFlag("yolKlasik", true); assertFalse(Avlu.acik); Db.setFlag("yolKlasik", false)
    }
    @Test fun yedekSayfasi() {
        prepare(); Yol.init(ctx); Db.setFlagStr("ozelAnahtar", ""); val s = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "backup")).setup().get(); idle(500); shot(s, "yedek"); val t = texts(s.window.decorView)
        for (x in listOf("Telefondaki yedekler", "Yedekte parolayla kilitle: kapalı", "Defterleri açarken telefon kilidini sor")) assertTrue(x, t.contains(x)); (findView(s.window.decorView) { it is android.widget.ScrollView } as android.widget.ScrollView).scrollTo(0, 1100); idle(100); shot(s, "yedek2")
        // telefon kilidi: açıkken defter görünmez
        Yol.setText("avluDefter", "[{\"d\":\"20261226\",\"s\":\"\",\"t\":\"gizli-yazı\"}]"); Yol.setText("duaDefter", "[{\"t\":\"gizli-dua\"}]"); Yol.setFlag("duaDefter", true); fun bekle(a: Activity) { for (n in 0..200) { idle(20); if (!texts(a.window.decorView).contains("Yükleniyor")) return; Thread.sleep(50) } }
        shadowOf(ctx.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true); Ozel.kilitSor = true; Ozel.kapat()
        val i = Robolectric.buildActivity(IcerikActivity::class.java, Intent().putExtra(IcerikActivity.TOPIC, "defter")).setup().get(); bekle(i); assertTrue(texts(i.window.decorView).contains("Defterin kilitli")); assertFalse(texts(i.window.decorView).contains("gizli-dua")); Ozel.acildi()
        val j = Robolectric.buildActivity(IcerikActivity::class.java, Intent().putExtra(IcerikActivity.TOPIC, "defter")).setup().get(); bekle(j); assertTrue(texts(j.window.decorView).contains("gizli-dua")); Ozel.kilitSor = false; Ozel.kapat(); Yol.setText("avluDefter", "[]"); Yol.setText("duaDefter", "[]"); Yol.setFlag("duaDefter", false)
    }
    @Test fun gorunusAyari() {
        prepare(); Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true); Db.favStyleRaw = 1; Db.setFlagInt("iconMode", 2)
        val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        val l = listOf("WhatsApp" to "com.whatsapp", "Gmail" to "com.google.android.gm", "Takvim" to "com.x.takvim").map { (ad, p) -> AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L) }; alan.set(Apps, l); val fav = Db.favorites; Db.favorites = l.map { it.key }
        for (h in 0..2) { Db.setFlagInt("harfKutu", h); Db.theme = if (h == 2) 0 else 1; val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(600); m.goLogical(MainActivity.P_HOME); idle(900); alan.set(Apps, l); MainActivity::class.java.getDeclaredField("apps").apply { isAccessible = true }.set(m, l); MainActivity::class.java.getDeclaredMethod("refreshFavorites").apply { isAccessible = true }.invoke(m); idle(300)
            val hf = findText(m.window.decorView, "W") as android.widget.TextView; if (h > 0) assertEquals(if (h == 1) -1 else android.graphics.Color.BLACK, hf.currentTextColor); shot(m, "harf_$h") }
        alan.set(Apps, old); Db.favorites = fav; Db.setFlagInt("harfKutu", 0); Db.theme = 0; val s = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "look")).setup().get(); idle(400); val t = texts(s.window.decorView); for (x in listOf("Uygulamaların görünüşü", "Diziliş: Simge ızgarası", "Uygulama simgeleri: gizli", "Baş harf kutusu: Temaya göre")) assertTrue(x, t.contains(x, true)); shot(s, "gorunus"); (findView(s.window.decorView) { it is android.widget.ScrollView } as android.widget.ScrollView).scrollTo(0, 1500); idle(100); shot(s, "gorunus2"); Db.favStyleRaw = -1; Db.setFlagInt("iconMode", 0)
    }
    /** Seçim çubuğu: renk, kalınlık, köşeden büyütme, vazgeçme; hepsi gerçek düzenleyicide */
    @Test fun panoSecimDuzenle() {
        val e = board(0, "pano_sec0"); val cv = e.canvasView; val b = e.board; b.items.clear(); b.strokes.clear()
        fun blok(x: Float, y: Float) = Ink.make(Goals.newId(), (0..3).map { i -> Stroke(1, 0.008f, 255, floatArrayOf(x + i * .05f, y, x + i * .05f + .03f, y + .08f)) })
        b.items += blok(.2f, .3f); b.items += blok(.6f, .8f); b.items += BItem(Goals.newId(), "text", .2f, .5f, .3f, .06f, "Elif", tc = 0); cv.invalidate(); idle()
        fun el(t: Int, x: Float, y: Float) { val n = android.os.SystemClock.uptimeMillis(); val m = android.view.MotionEvent.obtain(n, n, t, x * cv.width, y * cv.width, 0); cv.onTouchEvent(m); m.recycle() }
        val sec = findView(e.view) { it.contentDescription?.startsWith("Seç:") == true }!!; sec.performClick(); idle(); assertEquals(BoardView.SELECT, cv.mode); val once = cv.durum()
        // çevresini çiz: ilk yazı ve "Elif" içeride, sağ alttaki dışarıda
        val yol = listOf(.12f to .25f, .5f to .22f, .56f to .4f, .54f to .6f, .3f to .64f, .13f to .58f, .11f to .4f, .13f to .27f)
        val cevir = { el(0, yol[0].first, yol[0].second); yol.drop(1).forEach { (x, y) -> el(2, x, y) }; el(1, yol.last().first, yol.last().second); idle() }
        cevir(); assertEquals(BoardView.GROUP, cv.mode); assertEquals(2, cv.grup!!.size); assertTrue(e.secimCubugu != null); tasma(e.secimCubugu!!); shot(e.view.context as Activity, "pano_sec")
        findText(e.secimCubugu!!, "Bitti")!!.performClick(); idle(); assertEquals("dokunulmadan bırakılırsa eskisi gibi", once, cv.durum()); assertEquals(BoardView.SELECT, cv.mode); assertTrue(e.secimCubugu == null)
        cevir(); findText(e.secimCubugu!!, "Renk")!!.performClick(); idle(); findView(e.popupView!!) { it.contentDescription == "Mavi" }!!.performClick(); idle()
        assertTrue(cv.grup!!.filter { it.type == "ink" }.all { i -> i.ink.all { it.color == 2 } } && cv.grup!!.first { it.type == "text" }.tc == 2)
        findText(e.secimCubugu!!, "Kalınlık")!!.performClick(); idle(); findText(e.popupView!!, "Çok kalın")!!.performClick(); idle(); val ink = cv.grup!!.first { it.type == "ink" }; assertEquals(.024f, Ink.toBoard(ink)[0].width, .0005f); assertTrue(b.items.any { it === ink })
        val r = cv.grup!!.let { g -> android.graphics.RectF(g.minOf { it.x }, g.minOf { it.y }, g.maxOf { it.x + it.w }, g.maxOf { it.y + it.h }) }; val w0 = ink.w
        el(0, r.right, r.bottom); el(2, r.right + r.width() * .25f, r.bottom + r.height() * .25f); el(2, r.right + r.width() * .5f, r.bottom + r.height() * .5f); el(1, r.right + r.width() * .5f, r.bottom + r.height() * .5f); idle(); assertEquals("köşeden büyür", 1.5f, ink.w / w0, .03f); shot(e.view.context as Activity, "pano_sec2")
        el(0, .9f, .1f); el(1, .9f, .1f); idle(); assertEquals(BoardView.SELECT, cv.mode); assertTrue(cv.durum() != once); repeat(4) { cv.undo() }; idle(); assertEquals("geri al başa döner", once, cv.durum())
        // ⋯ menüsü ve kâğıt sayfası; panoların sırası
        val eskiPano = Boards.list.toList(); Boards.list.clear(); Boards.list += listOf(b, Board(701, "Hadis"), Board(702, "Matematik")); e.boardMenu(); idle(300); val mv = e.menuDlg!!.window!!.decorView; val mt = texts(mv)
        for (x in listOf("Kâğıt", "Panoların sırası", "3 pano", "Resim olarak kaydet", "Bu panoyu sil")) assertTrue(x, mt.contains(x)); shot2(e.menuDlg!!, "pano_menu"); findView(mv) { it.contentDescription == "Kâğıt" }!!.performClick(); idle(300)
        findView(e.menuDlg!!.window!!.decorView) { it.contentDescription == "Krem" }!!.performClick(); findView(e.menuDlg!!.window!!.decorView) { it.contentDescription == "Güzel yazı" }!!.performClick(); idle(200); assertEquals(3 to 3, b.bg to b.desen); shot2(e.menuDlg!!, "pano_kagit"); e.menuDlg!!.dismiss()
        Boards.sirala(listOf(702, 701)); assertEquals(listOf("Matematik", "Hadis", b.name), Boards.list.map { it.name }); Boards.list.clear(); Boards.list += eskiPano; Boards.save()
        // desenler ve bant
        val a = e.view.context as Activity; b.bg = 2; cv.refreshBg(); for (d in 1..3) { b.desen = d; cv.invalidate(); idle(); shot(a, "pano_desen$d") }; b.items += Bant.yeni(android.graphics.RectF(.18f, .5f, .5f, .56f)); e.setEditing(false); idle(); shot(a, "pano_bant"); assertTrue(texts(e.view).contains("hepsini kapat"))
        assertTrue(b.toJson().let { Board.from(it) }.let { it.desen == 3 && it.aralik == 1 && it.items.last().type == "bant" })
        val res = Boards.render(ctx, b, android.graphics.RectF(0f, 0f, 1f, 1f), 800); assertTrue("desen resme çıkar", (0 until 800).map { res.getPixel(790, it) }.distinct().size > 1)
    }
    /** Satıra yazma: dokunulan satırdan başlar, çizgilere tam oturur; bakarken ve yazarken satırlar aynı yerden bölünür */
    @Test fun satiraYazma() {
        val e = board(0, "pano_satir0"); val cv = e.canvasView; val b = e.board; b.items.clear(); b.strokes.clear(); b.bg = 2; b.desen = Desen.CIZGI; cv.refreshBg(); idle(); val a = e.view.context as Activity; Db.setFlagInt("yaziKip", 0); val s = Satir.adim(b); val once = cv.durum()
        fun dok(x: Float, y: Float) { val n = android.os.SystemClock.uptimeMillis(); for (t in 0..1) { val m = android.view.MotionEvent.obtain(n, n + t * 40, t, x * cv.width, y * cv.width, 0); cv.onTouchEvent(m); m.recycle() }; idle(100) }
        dok(.4f, s * 2.5f); val k = e.satirKati!!; idle(400); assertEquals("üç satıra dokununca iki satır açılır", 2, k.et.selectionStart); assertEquals(3, k.et.layout.lineCount)
        fun yaz(t: String) = k.et.text.insert(k.et.selectionStart, t)
        k.bicim("b"); yaz("Günün hadisi"); assertEquals("başlık", 0, k.acik("b")); yaz("\n"); k.bicim("b"); yaz("Ameller niyetlere göredir; herkesin niyeti ne ise eline geçecek olan da odur. "); k.bicim("k"); yaz("Buhârî"); k.bicim("k"); yaz(" rivayet etmiştir.\n• Birinci"); yaz("\n"); assertTrue("madde sürer", k.et.text.endsWith("\n• ")); yaz("İkinci"); yaz("\nاِنَّمَا الْاَعْمَالُ بِالنِّيَّاتِ"); idle(200)
        for (i in 0 until k.et.layout.lineCount) assertEquals("satır $i", i * Satir.L, k.et.layout.getLineTop(i)); shot(a, "pano_satir"); val bol = (0 until k.et.layout.lineCount).map { k.et.layout.getLineEnd(it) }; val olcek = k.et.scaleY; assertEquals("ölçek panoya uyar", s * cv.width / Satir.L, olcek, .001f)
        val metin = k.et.text.toString(); val cb = findView(e.view) { it.contentDescription == "Yazı biçimi" }!!; assertTrue(cb.isShown); findView(cb) { it.contentDescription == "Yazmayı bitir" }!!.performClick(); idle(300)
        assertTrue(e.satirKati == null); val it = Satir.bul(b)!!; assertEquals(metin, it.text); assertEquals(1, Satir.metin(it, b).getSpans(0, metin.length, Satir.Kalin::class.java).size); shot(a, "pano_satir_bitti")
        val l = Satir::class.java.getDeclaredMethod("yerlesim", Board::class.java, BItem::class.java).apply { isAccessible = true }.invoke(Satir, b, it) as android.text.StaticLayout; assertEquals("aynı yerden bölünür", bol, (0 until l.lineCount).map { l.getLineEnd(it) }); for (i in 0 until l.lineCount) assertEquals(i * Satir.L, l.getLineTop(i))
        assertEquals(l.lineCount * s, it.h, .001f); val r = Board.from(b.toJson()); assertEquals(it.file, Satir.bul(r)!!.file)
        // yazının olduğu yere dokununca imleç oraya gelir; geri al tek adımda eskiye döner; sayfa dolunca taşmaz
        dok(.1f, s * 3.4f); assertEquals(3, e.satirKati!!.let { q -> q.et.layout.getLineForOffset(q.et.selectionStart) }); e.satirBitir(); idle(); cv.undo(); idle(); assertEquals(once, cv.durum())
        // klavye açılınca alan daralır: aşağıdaki satıra yazarken metin çizgisinden kaymaz
        e.satirYaz(.1f, s * 24.5f); idle(300); e.satirKati!!.let { q -> q.layoutParams = q.layoutParams.apply { height = 260 }; q.et.text.append("Selamun aleyküm"); idle(400); q.et.setSelection(q.et.text.length); idle(400)
            assertTrue("${q.height}", q.height <= 260); assertTrue(q.et.layout.lineCount > 20); assertEquals("yazı kendi içinde kaymaz", 0, q.et.scrollY); assertTrue("alan metnin boyunda", q.et.height >= q.et.layout.height)
            assertEquals("yazı alanı panoyla aynı yerde", cv.screenY(0f), q.et.translationY - Satir.kayma(b, q.et.paint) * q.et.scaleY, 1.5f) }; e.satirBitir(); idle(); cv.undo(); idle()
        b.desen = Desen.KILAVUZ; b.size = 1; cv.resetView(); cv.refreshBg(); idle(); e.satirYaz(.2f, .1f); idle(300); val g = e.satirKati!!; g.et.setText("Elif okula gitti.\nBu bir güzel yazı satırı."); idle(200); shot(a, "pano_satir_guzel"); val en = Satir.enCok(b); g.et.text.append("\nx".repeat(en - 2)); idle(); assertEquals(en, g.et.layout.lineCount); g.et.text.append("\ny"); idle(); assertEquals("sayfadan taşmaz", en, g.et.layout.lineCount); e.satirBitir(); Boards.save()
        assertEquals("", Satir.siradaki("3. ")); assertEquals("4. ", Satir.siradaki("3. kitap")); assertEquals(null, Satir.siradaki("kitap"))
    }
    /** Hiçbir parça kendi kutusundan taşmıyor */
    private fun tasma(v: View) { if (v !is ViewGroup) return; for (i in 0 until v.childCount) { val k = v.getChildAt(i); if (k.visibility != View.VISIBLE || v is android.widget.ScrollView || v is android.widget.HorizontalScrollView) continue
        assertTrue("${k.javaClass.simpleName} ${k.contentDescription ?: (k as? android.widget.TextView)?.text} taşıyor: ${k.right}>${v.width} ${k.bottom}>${v.height}", k.right <= v.width + 1 && k.bottom <= v.height + 1); tasma(k) } }
    private fun avluDokunus(a: Activity, y: AvluPage) {
        val ck = findView(y.view) { it is Cark } as Cark; assertTrue("çark dar kalmaz: ${ck.height}", ck.height > 0)
        fun el(t: Int, dy: Float) { val e = android.view.MotionEvent.obtain(0, 0, t, ck.width / 2f, ck.height / 2f + dy, 0); ck.onTouchEvent(e); e.recycle() }
        val s0 = ck.sira; el(0, 0f); el(2, -60f); el(2, -400f); el(1, -400f); idle(800); assertTrue("yukarı kaydırınca hâl değişir", ck.sira != s0); shot(a, "avlu_cark")
        // namaz sorusu: yerinde cevaplanır, geri alınır; kapalıysa hiç çıkmaz
        fun ciz() { AvluPage::class.java.getDeclaredMethod("ciz").apply { isAccessible = true }.invoke(y); idle(300) }
        val i = Avlu.vakitNo(); if (i != null) { Yol.edit { it.put("f$i", false) }; ciz(); findText(y.view, "Kıldım")!!.performClick(); idle(300); assertTrue(Yol.day().optBoolean("f$i")); findText(y.view, "Geri al")!!.performClick(); idle(300); assertFalse(Yol.day().optBoolean("f$i")) }
        Yol.setFlag("namaz", false); ciz(); assertFalse(texts(y.view).contains("kıldın mı")); Yol.setFlag("namaz", true)
        Db.setFlag("bahceTanit", false); ciz(); shot(a, "avlu_tanit"); tasma(y.view); findText(y.view, "Gerek yok")!!.performClick(); idle(700); assertTrue(Db.flag("bahceTanit")); ciz(); assertTrue(findView(y.view) { it.contentDescription == "Tanıtım kartı" } == null)
        Db.setFlagInt("yvIsNo", 1); Hedef.taslakYaz(Hedef.Taslak(step = 1)); ciz(); assertTrue(texts(y.view).contains("Planın yarım kaldı")); shot(a, "avlu_serit"); Hedef.taslakYaz(null)
        // hâl sorulmayan vakitte bahçe boş, solda tek soru
        Avlu.halKipYaz(4); ciz(); assertTrue(findView(y.view) { it is Cark } == null && findText(y.view, "Hâlini seç") == null); tasma(y.view); Avlu.halKipYaz(3); Db.setFlagInt("yvSoruNo", 3); Avlu.halSoruldu(0); ciz(); shot(a, "avlu_sakin"); assertTrue("karttaki soru", findText(y.view, Avlu.SORU[3]) != null); tasma(y.view); findView(y.view) { it.contentDescription == "Hâlini seç" }!!.let { assertTrue("solda", it.left == 0); it.performClick() }; idle(700); assertTrue(findView(y.view) { it is Cark } != null); Avlu.halKipYaz(0)
        // her girişte bir ayet; içeriden dönüşte çıkmaz; dokunulmadan kapanır
        val at = AvluPage::class.java.getDeclaredField("kapiAt").apply { isAccessible = true }; at.setLong(y, 0L); Avlu.iceriden = true; y.refresh(); idle(300); assertTrue(findText(a.window.decorView, "Kapı") == null)
        Avlu.iceriden = false; AvluPage::class.java.getDeclaredField("soruDegis").apply { isAccessible = true }.setLong(y, 0L); val n0 = Db.flagInt("yvSoruNo"); y.refresh(); assertEquals("soru her girişte değişir", n0 + 1, Db.flagInt("yvSoruNo")); idle(1500); assertTrue("her girişte karşılar", findText(a.window.decorView, "Kapı") != null); shot(a, "avlu_karsila"); idle(5000); assertTrue("kendiliğinden kapanır", findText(a.window.decorView, "Kapı") == null); idle(1500)
        findView(a.window.decorView) { it.contentDescription == "Bahçeyi gör" }!!.performClick(); idle(5000); shot(a, "avlu_ayet"); assertTrue("ayet geçer", texts(y.view).contains("meâlen")); findView(a.window.decorView) { it.contentDescription == "Yazıları geri getir" }!!.performClick(); idle(800); assertTrue(texts(y.view).contains("Otur"))
    }
    /** Odak açık, başka izinler eksik: ana ekran söyler; "Böyle kalsın" denince susar */
    /** Gün sonu: telefon özeti (bir sayı, en çok üç cümle, tek öneri) ve bahçe */
    @Test fun gunSonu() {
        prepare(); Yol.init(ctx); Db.featYol = true; Db.setFlagStr("smartPlan", ""); Db.setCatLimit(Auto.SOCIAL, 60); KisaHak.hak = 0; for (k in listOf("uyku", "reels", "sosyal")) Db.setFlagStr("gs_$k", "")
        val o = GunSonu.Ozet(130, -25, "Instagram", 48, 32, 150, 55, 4); assertEquals(3, GunSonu.cumleler(o, 0).size); assertTrue(GunSonu.cumleler(o, 0)[0].contains("25 dk az"))
        val on = GunSonu.oneri(ctx, o, 0)!!; assertEquals("reels", on.k); assertTrue(on.soru, on.soru.contains("25 dk"))
        val a = Robolectric.buildActivity(StoryActivity::class.java, Intent().putExtra(StoryActivity.OFF, 0)).setup().get()
        (StoryActivity::class.java.getDeclaredField("slides").apply { isAccessible = true }.get(a) as ArrayList<*>).clear()
        StoryActivity::class.java.getDeclaredField("ozetli").apply { isAccessible = true }.setBoolean(a, true)
        StoryActivity::class.java.getDeclaredMethod("ozetSayfasi", GunSonu.Ozet::class.java).apply { isAccessible = true }.invoke(a, o); StoryActivity::class.java.getDeclaredMethod("show", Int::class.javaPrimitiveType).apply { isAccessible = true }.invoke(a, 0); idle(500); shot(a, "gunsonu_telefon")
        assertFalse(texts(a.window.decorView).contains("Ayrıntılar")); findText(a.window.decorView, "Muhasebeye bak  ›")!!.performClick(); shadowOf(a).nextStartedActivity.let { assertEquals(MuhasebeActivity::class.java.name, it.component!!.className); assertEquals(0, it.getIntExtra(MuhasebeActivity.EXTRA_MODE, -1)) }
        findText(a.window.decorView, "Olsun")!!.performClick(); assertEquals(25, KisaHak.dkOf(KisaHak.hak)); assertEquals("susar", null, GunSonu.oneri(ctx, o, 0)?.takeIf { it.k == "reels" }); KisaHak.hak = 0
        // bahçe
        for (k in listOf("namaz", "kuran", "zikir", "hadis")) { Yol.setFlag(k, true); Db.setFlagStr("gs_yol_$k", "") }
        for (g in 0..6) Yol.edit(Yol.dayKey(g)) { d -> for (v in 0..4) d.put("f$v", g > 2 || v in 1..3); d.put("kuran", if (g > 2) 1 else 0); d.put("z0", 5); d.put("hadis", true) }; Yol.edit(Yol.dayKey(-1)) { it.remove("niyet") }
        assertEquals("Üç vakit namaz", GunSonu.acanlar()[0]); val y = GunSonu.yolOneri()!!; assertEquals("yol_namaz", y.k)
        val h = Robolectric.buildActivity(HuzurActivity::class.java, Intent().putExtra(HuzurActivity.M, "gunsonu")).setup().get(); idle(3500); shot(h, "gunsonu_bahce"); assertFalse(GunSonu.bekler())
        findText(h.window.decorView, "Niyet ettim")!!.performClick(); assertEquals("Sabah namazına kalkmak", Yol.niyet(Yol.day(Yol.dayKey(-1)))); assertEquals("niyeti olana sorulmaz", null, GunSonu.yolOneri())
        Yol.edit(Yol.dayKey(-1)) { it.remove("niyet") }; GunSonu.sustur("yol_namaz"); assertEquals("yol_kuran", GunSonu.yolOneri()!!.k)
        for (g in 0..6) Yol.edit(Yol.dayKey(g)) { d -> for (k in listOf("f0", "f1", "f2", "f3", "f4", "kuran", "z0", "hadis")) d.remove(k) }
    }
    /** Düzgün çalışmıyor mu?: markaya göre göremediğimiz ayarlar sorulur, "Yaptım" kalır, rapor kişisel şey taşımaz */
    @Test fun sorunSayfasi() {
        prepare(); val eski = android.os.Build.MANUFACTURER
        try {
            for ((m, id) in listOf("Xiaomi" to "mi_auto", "samsung" to "sam_uyku", "HUAWEI" to "hua_auto", "OPPO" to "opp_auto", "vivo" to "viv_auto", "Google" to "pil_sinirsiz")) {
                org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build::class.java, "MANUFACTURER", m)
                assertTrue(m, Sorun.elle().any { it.id == id }); assertTrue(Sorun.elle().any { it.id == "recents" })
                if (m == "Xiaomi" || m == "samsung") { val a = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "sorun")).setup().get(); idle(300); shot(a, "sorun_$m")
                    val once = Sorun.elle().count { Sorun.durum(ctx, it) != true }; findText(a.window.decorView, "Yaptım")!!.performClick(); idle(100); assertEquals(once - 1, Sorun.elle().count { Sorun.durum(ctx, it) != true })
                    val r = Sorun.rapor(a, Sorun.BELIRTI[0]); assertTrue(r, r.contains(m, true) && r.contains("İzinler:") && r.contains(id)); Sorun.bildir(a) }
            }
            val h = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); idle(300); assertTrue(texts(h.window.decorView).contains("Düzgün çalışmıyor mu?")); shot(h, "ayarlar_ust")
        } finally { org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build::class.java, "MANUFACTURER", eski) }
    }
    @Test fun izinUyarisi() {
        prepare(); Db.setFlag("setupDone", true); Db.setFlagStr("izinSus", "")
        val f = FocusService::class.java.getDeclaredField("instance").apply { isAccessible = true }; val eski = f.get(null)
        try {
            f.set(null, Robolectric.buildService(FocusService::class.java).get())
            val l = Perms.eksik(ctx); assertTrue(l.map { it.id }.toString(), l.map { it.id }.containsAll(listOf("notif", "battery")))
            val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(600); m.goLogical(MainActivity.P_HOME); idle(900); m.izinYenile(); shot(m, "izin_eksik")
            assertTrue(texts(m.window.decorView).contains("izin eksik")); Perms.eksikSor(m); idle(300)
            Db.setFlagStr("izinSus", l.joinToString(",") { it.id }); assertTrue(Perms.eksik(ctx).isEmpty()); m.izinYenile(); assertFalse(texts(m.window.decorView).contains("izin eksik"))
            Db.setFlagStr("izinSus", "home,usage,battery"); assertEquals(listOf("notif"), Perms.eksik(ctx).map { it.id }); assertTrue(Perms.eksikYazi(Perms.eksik(ctx)).startsWith("Bir izin eksik"))
        } finally { f.set(null, eski); Db.setFlagStr("izinSus", "") }
    }
    /** Arama ekranında yana çekilen klasörler ve kısa video sınırı satırı */
    @Test fun yanKlasorler() {
        prepare(); Db.setFlag("setupDone", true); Db.setFlagStr("raf", ""); Db.setFlagStr("rafSira", ""); val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(900)
        fun u(ad: String, pkg: String) = AppEntry(ad, pkg, android.content.ComponentName(pkg, "$pkg.Ana"), android.os.Process.myUserHandle(), false, 0L)
        val l = listOf(u("Instagram", "com.instagram.android"), u("TikTok", "com.zhiliaoapp.musically"), u("WhatsApp", "com.whatsapp"), u("Ziraat Mobil", "com.ziraat.ziraatmobil"), u("Papara", "com.papara.app"), u("Garanti BBVA", "com.garanti.cepsubesi"), u("Trendyol", "trendyol.com"), u("Haritalar", "com.google.android.apps.maps"), u("Saat", "com.sec.android.app.clockpackage"), u("Ezan Vakti", "com.diyanet.ezan"), u("Bambaşka", "x.y.zz"))
        MainActivity::class.java.getDeclaredField("apps").apply { isAccessible = true }.set(m, l); MainActivity::class.java.declaredMethods.first { it.name == "openDrawer" && it.parameterTypes.size == 2 }.apply { isAccessible = true }.invoke(m, null, false); idle(400); shot(m, "raf_tumu")
        val d = m.window.decorView; assertTrue(findText(d, "Banka ve ödeme") != null); findText(d, "Banka ve ödeme")!!.performClick(); idle(400); shot(m, "raf_banka"); val t = texts(d); assertTrue(t, t.contains("Papara") && t.contains("Ziraat Mobil") && !t.contains("WhatsApp"))
        val kutu = findView(d) { it is RafKutu }!!; fun el(tur: Int, x: Float, dt: Long) { val e = android.view.MotionEvent.obtain(5000L, 5000L + dt, tur, x, kutu.height * .7f, 0); kutu.dispatchTouchEvent(e); e.recycle() }
        val w = kutu.width.toFloat(); el(0, w * .8f, 0); for (i in 1..6) el(2, w * (.8f - i * .08f), i * 20L); el(1, w * .3f, 140); idle(500); val t2 = texts(d); assertTrue("yana çekince sıradaki klasör", t2.contains("Trendyol") && !t2.contains("Papara")); shot(m, "raf_sonraki")
        val s = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "gate")).setup().get(); idle(400); assertTrue(texts(s.window.decorView).contains("Günlük kısa video sınırı")); m.finish()
    }
    /** Bugün'e eklenen iş, geldiği grubun rengini ve adını taşır */
    @Test fun bugunGrupRengi() {
        for (tema in listOf(0, 1)) { prepare(); Db.theme = tema; val once = Goals.groups.toList(); Goals.groups.clear()
            for ((i, g) in listOf("Dernek" to "Yardım kolilerini say", "Okul" to "Yazılı kâğıtlarını oku", "Ev" to "Kombi bakımını ara").withIndex()) Goals.groups += Goal(9000L + i, g.first, if (i == 1) 3 else -1).also { x -> x.tasks += GoalTask(9100L + i, g.second, day = Db.today(), done = i == 2); x.tasks += GoalTask(9200L + i, "${g.first} için başka iş") }
            Db.setFlag("tgKart", true); val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val t = TasksPage(a); a.setContentView(t.view); Goals.save(); t.refresh(); idle(300); shot(a, "gorev_renk$tema"); val s = texts(t.view); assertTrue(s, s.contains("Yardım kolilerini say")); assertTrue("grup adı işin altında", findText(t.view, "Dernek") != null && findText(t.view, "Okul") != null)
            Goals.groups.clear(); Goals.groups += once; Goals.save(); Db.setFlag("tgKart", false) }
    }
    /** Günün işi: girişte tek hatırlatma, doğrudan açılır; "Bugün" sayfası */
    @Test fun gununIsi() {
        prepare(); Yol.init(ctx); for (k in Isler.AD.keys) Yol.setFlag(k, k in setOf("hadis", "arapca", "zikir", "kuran", "kitap")); Db.setFlag("bahceTanit", true); GunSonu.goruldu(); Yol.setFlag("namaz", false); Avlu.halKipYaz(1); for (v in 0..4) Avlu.halSoruldu(v)
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val y = AvluPage(a); a.setContentView(y.view); Db.setFlagInt("yvKapi", 2); y.refresh(); idle(600)
        fun ciz() { AvluPage::class.java.getDeclaredMethod("ciz").apply { isAccessible = true }.invoke(y); idle(300) }
        val vf = AvluPage::class.java.getDeclaredField("vakit").apply { isAccessible = true }; val ac = AvluPage::class.java.getDeclaredField("isAcildi").apply { isAccessible = true }
        vf.set(y, 0); Db.setFlagInt("yvIsNo", 0); ciz(); shot(a, "is_soru"); tasma(y.view); assertTrue(texts(y.view).contains(Isler.soru("arapca")))
        Db.setFlagInt("yvIsNo", 9); ciz(); shot(a, "is_kendi"); tasma(y.view); assertTrue(texts(y.view).contains(Yol.arabicToday().anlam))
        findText(y.view, "Bugün değil")!!.performClick(); idle(700); ac.setBoolean(y, false); ciz(); assertFalse("o gün bir daha sorulmaz", Isler.hatirla(0, 0)!!.first == "arapca" || Isler.hatirla(0, 1)!!.first == "arapca" || Isler.hatirla(0, 2)!!.first == "arapca")
        // vaktin namazı bekliyorsa yalnız o
        if (Avlu.vakitNo() != null) { Yol.setFlag("namaz", true); Yol.edit { it.put("f${Avlu.vakitNo()}", false) }; ciz(); assertTrue(texts(y.view).contains("kıldın mı")); assertTrue(findText(y.view, "Hazırım  ›") == null); Yol.setFlag("namaz", false) }
        // çark ekrandayken tek satır
        Avlu.halKipYaz(0); Db.setFlagInt("yvIsNo", 0); ciz(); shot(a, "is_cark"); tasma(y.view); assertTrue(findText(y.view, "Hazırım") != null)
        // sayfa: hadis okunur, listede biter
        val h = Robolectric.buildActivity(HuzurActivity::class.java, Intent().putExtra(HuzurActivity.M, "bugun")).setup().get(); idle(1600); shot(h, "is_bugun"); fun de(t: String) = findText(h.window.decorView, t)
        assertTrue(de("Bu yılki hedefim  ›") != null); (de("Günün hadisi  ›")!!.parent as View).performClick(); idle(1600); shot(h, "is_hadis"); de("Okudum")!!.performClick(); idle(1600); assertTrue(Yol.day().optBoolean("hadis")); assertTrue(de("Günün hadisi  ✓  ›") != null)
        (de("Günün Arapçası  ›")!!.parent as View).performClick(); idle(1600); shot(h, "is_arapca"); h.onBack(); idle(1600); (de("Zikir  ›")!!.parent as View).performClick(); idle(1600); val n = Yol.day().optInt("z0")
        findView(h.window.decorView) { it.contentDescription?.endsWith("söyledikçe dokun") == true }!!.performClick(); assertEquals(n + 1, Yol.day().optInt("z0")); idle(300); shot(h, "is_zikir"); h.onBack(); idle(1600)
        (de("Kitap  ›")!!.parent as View).performClick(); idle(1600); shot(h, "is_kitap"); de("+5")!!.performClick(); idle(1600); assertEquals(5, Yol.day().optInt("kitap")); h.onBack(); idle(1600); shot(h, "is_bugun2")
        for (k in Isler.AD.keys + "namaz") Yol.setFlag(k, true); Db.setFlagStr("yvIsSus", "");
    }
    /** Bahçe teması: ana ekran, öteki sayfalar, bekleme ekranı ve tema seçimi */
    @Test fun bahceTemasi() {
        prepare(); Yol.init(ctx); Db.theme = Look.BAHCE; Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true)
        try {
            val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(600); m.goLogical(MainActivity.P_TASKS); idle(900); m.goLogical(MainActivity.P_HOME); idle(1200); shot(m, "bahce_ana"); assertTrue(BahceZemin.cizilen in 0..4); m.goLogical(MainActivity.P_YOL); idle(9000); shot(m, "bahce_yol")
            m.goLogical(MainActivity.P_HOME); idle(900); for (v in listOf(1, 2, 4)) { m.window.decorView.background = BahceZemin::class.java.declaredClasses.first { it.simpleName == "Zemin" }.declaredConstructors.first { it.parameterCount == 4 }.apply { isAccessible = true }.newInstance(m, v, BahceZemin.los / 100f, false) as android.graphics.drawable.Drawable; shot(m, "bahce_ana$v") }
            for ((k, ad) in listOf(MainActivity.P_TASKS to "gorev", MainActivity.P_TODAY to "bugun", MainActivity.P_KURAN to "kuran")) { m.goLogical(k); idle(900); shot(m, "bahce_$ad") }
            val g = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.android.chrome", null, false).putExtra("full", true)).setup().get(); idle(1500); shot(g, "bahce_bekleme")
            val s = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "look")).setup().get(); idle(400); shot(s, "bahce_ayar"); assertTrue(findText(s.window.decorView, "● Bahçe") != null)
        } finally { Db.theme = 0 }
        val e = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "look")).setup().get(); idle(300); assertTrue("eski temalar duruyor", findText(e.window.decorView, "● Siyah") != null && findText(e.window.decorView, "Canlı") != null)
    }
    @Test fun planSayfasi() {
        prepare(); Yol.init(ctx); Db.setFlagStr("planTaslak", ""); Hedef.koy("rab", "yil", "Her gün Kur'an okumak"); Hedef.koy("aile", "yil", "Sofrada telefonsuz bir ev")
        val c = Robolectric.buildActivity(PlanYazActivity::class.java).setup(); val a = c.get(); idle(500); shot(a, "plan_1")
        val m = PlanYazActivity::class.java.getDeclaredMethod("ileri").apply { isAccessible = true }; m.invoke(a); idle(300); shot(a, "plan_2"); assertTrue(texts(a.window.decorView).contains("Cevabı getir"))
        // ana ekrana dönülüp sayfa kapansa da kaldığı yerden açılır; cevap kopyalandıysa kendiliğinden gelir
        c.pause().stop().destroy(); assertEquals(1, Hedef.bekleyen()!!.step)
        YapayZeka.copy(a, "HEDEF PLANI\nADIM | Rabbimle | Akşam namazından sonra 2 sayfa | Beş akşam 1 sayfa\nADIM | Ailem | Akşam yemeğinde telefonlar başka odada | Üç akşam telefonsuz sofra\nGÜNLÜK | Kur'an | 2\nZİKİR | Lâ ilâhe illallâh | 100\nEKLE | Günün hadisi\nHATIRLAT | Akşam\nBUGÜN | Bu akşam bir sayfa oku")
        val b = Robolectric.buildActivity(PlanYazActivity::class.java).setup().get(); b.onWindowFocusChanged(true); idle(500); shot(b, "plan_3"); assertTrue(texts(b.window.decorView).contains("Böyle olsun mu?"))
        findText(b.window.decorView, "Bu akşam bir sayfa oku")!!.let { (it.parent as View).performClick() }
        findText(b.window.decorView, "Planı kur")!!.performClick(); idle(300)
        assertEquals("Beş akşam 1 sayfa", Hedef.al("rab", "hafta")); assertEquals(3, Hedef.vakit); assertTrue(Zikirler.yeri("Lâ ilâhe illallâh") >= 0); assertEquals("çıkarılan satır işlenmez", "", Yol.niyet(Yol.day())); assertTrue(Hedef.bekleyen() == null); assertTrue(b.isFinishing); Hedef.vakit = -1
    }
    private fun findView(v: View, f: (View) -> Boolean): View? = if (f(v)) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { findView(v.getChildAt(it), f) } else null

    @Test fun veliSayfasi() {
        prepare(); val yt = "com.google.android.youtube"; val ig = "com.instagram.android"
        val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        fun e(n: String, p: String) = AppEntry(n, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
        try {
            alan.set(Apps, listOf(e("YouTube", yt), e("Instagram", ig), e("Hesap makinesi", "com.x.hesap")))
            Db.setPin("1234"); Veli.kapat()
            val a = Robolectric.buildActivity(VeliActivity::class.java).setup().get(); idle(300)
            fun gorunur(s: String) = findText(a.window.decorView, s)
            assertTrue("PIN girilmeden sayfa görünmez", gorunur("Veli sayfası")?.isShown != true)
            a.finish()
            Veli.ac(); Db.edit(ig) { it.limit = 30 }
            val b = Robolectric.buildActivity(VeliActivity::class.java).setup().get(); idle(300)
            assertTrue(findText(b.window.decorView, "Veli sayfası")!!.isShown)
            assertTrue(findText(b.window.decorView, "günde 30 dk") != null)
            assertTrue(findText(b.window.decorView, "Değişiklik yok · Çık") != null)
            val t = VeliActivity::class.java.getDeclaredField("t").apply { isAccessible = true }.get(b) as VeliKural.Taslak
            t.uyg[yt] = VeliKural.KAPALI
            VeliActivity::class.java.getDeclaredMethod("kur").apply { isAccessible = true }.invoke(b); idle(300)
            assertTrue(findText(b.window.decorView, "1 değişikliği kaydet") != null); shot(b, "veli")
        } finally { alan.set(Apps, old); Db.setPin(null) }
    }

    private fun prepare() {
        Db.setFlag("evDers", true)
        Db.theme = 6
        Kart.resetForTest(); Kart.addReady("arapca")
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", "/x/a.epub").put("t", "epub").put("n", "İhyâ").put("at", 1)).toString())
    }

    private fun gate(name: String) {
        prepare(); val sd = Db.flag("setupDone"); Db.setFlag("setupDone", true)      // ana ekranı başka olana öneri satırı da sığmalı
        try { gateBak(name) } finally { Db.setFlag("setupDone", sd) }
    }
    private fun gateBak(name: String) {
        val c = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.android.chrome", null, false).putExtra("full", true)).setup()
        idle(); idle(1500)
        val a = c.get()
        shot(a, name)
        val m = a.mainPage!!
        val room = (m.parent as View).height
        File("build/ekran/$name.txt").writeText("$room ${m.height}")
        assertTrue("sayfa yüksekliği $room, içerik ${m.height}", m.height in 1..room)
        // düğmelerin hiçbiri yandan taşmıyor
        fun walk(v: View) { if (v is ViewGroup) for (i in 0 until v.childCount) { val k = v.getChildAt(i)
            if (k.visibility == View.VISIBLE) { assertTrue("${k.javaClass.simpleName} taşıyor", k.right <= v.width + 1 && k.bottom <= v.height + 1); walk(k) } } }
        walk(m)
        // üç an: süre ve zikir bitmeden geçilmez; sonra niyet, sonra süre
        fun tv(t: String) = findText(a.window.decorView, t)
        fun daire(): View { var v: View = tv("dokun · zikir") ?: tv("dokun") ?: tv("Allah kabul etsin")!!; while (!v.hasOnClickListeners()) v = v.parent as View; return v }
        assertTrue(!tv("Ne için açıyorsun?")!!.isShown)
        idle(130_000); val d = daire(); repeat(Db.zikrCount) { d.performClick() }
        // son zikirden hemen sonraki dokunuş geçirmez
        d.performClick(); idle(400); assertTrue(!tv("Ne için açıyorsun?")!!.isShown); assertTrue(tv("Devam etmek\nistiyor musun?")!!.isShown); shot(a, name + "_hazir")
        idle(1200); d.performClick(); idle(400)
        assertTrue(findText(a.window.decorView, "Ne için açıyorsun?")!!.isShown); shot(a, name + "_niyet"); walk(m)
        assertTrue("niyet sığar", m.height <= room)
        findText(a.window.decorView, "Boş vakit")!!.performClick(); idle(400)
        assertTrue(findText(a.window.decorView, "Ne kadar?")!!.isShown && findText(a.window.decorView, "2 dk")!!.isEnabled); shot(a, name + "_sure"); assertTrue("süre sığar", m.height <= room); assertTrue("ana ekran önerisi", texts(a.window.decorView).contains("ana ekran", true))
    }

    @Test fun beklemeEkraniSigar() = gate("bekleme")
    @Test @Config(qualifiers = "w360dp-h600dp-320dpi") fun beklemeEkraniKucukTelefondaSigar() = gate("bekleme_kucuk")
    @Test fun beklemeEkraniBuyukYazidaSigar() { RuntimeEnvironment.setFontScale(1.15f); gate("bekleme_buyuk_yazi") }

    class Bos : BaseActivity()

    private fun board(pos: Int, name: String): BoardEditor {
        prepare(); Boards.load(ctx)
        Db.setFlagInt("toolPos", pos); Db.setFlagStr("toolXY", "0.05,0.13"); Db.setFlag("toolIconTip", true)
        val c = Robolectric.buildActivity(Bos::class.java).setup()
        val b = Board(9, "Dersler")
        b.strokes += Stroke(1, 0.008f, 255, BoardView.shapePoints(BoardView.CIRCLE, 0.2f, 0.6f, 0.6f, 0.9f))
        val e = BoardEditor(c.get(), b, embedded = true)         // sayfa kurulurken henüz ölçü yok
        c.get().setContentView(e.view); idle()
        e.setEditing(true); idle(); idle()
        e.setEditing(false); idle(); e.setEditing(true); idle(); idle()   // Bitti, sonra yeniden
        shot(c.get(), name)
        return e
    }

    /** Bildirilen hata: çubuk ortadayken çıkıp girince tutamaç ekran dışında kalıyor, araçlar kaymıyordu */
    @Test fun serbestCubukEkranda() { val e = board(4, "pano_serbest"); assertTrue(e.dockFits()); assertTrue(e.toolsCanScroll()) }
    @Test fun altCubukEkranda() { val e = board(0, "pano_alt"); assertTrue(e.dockFits()); assertTrue(e.toolsCanScroll()) }
    @Test fun solCubukEkranda() { assertTrue(board(2, "pano_sol").dockFits()) }
    @Test fun sagCubukEkranda() { assertTrue(board(3, "pano_sag").dockFits()) }

    /** Namaz ⚙: sayfada mazeret adı geçmez; kendiliğinden kaza kapanınca yalnız uygulamanın yazdığı silinir */
    @Test fun namazAyari() {
        prepare(); Yol.init(ctx); ctx.getSharedPreferences("yol", 0).edit().clear().commit(); Yol.init(ctx); Db.setFlagStr("mazeretFrom", "")
        for (i in 1..2) Yol.edit(Yol.dayKey(i)) { o -> for (k in 0..4) { o.put("q$k", true); o.put("qa$k", true) } }; Db.setFlagInt("kaza", 13)
        assertEquals(10, Yol.autoCount()); Mazeret.past(2, 1); assertEquals(8, Db.flagInt("kaza")); assertEquals(5, Yol.autoCount())
        Yol.clearAuto(); assertEquals("elle eklenen kalır", 3, Db.flagInt("kaza")); assertEquals(0, Yol.autoCount())
        Mazeret.start(Gun.startMs() - 86_400_000L, false)
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val y = YolPage(a); a.setContentView(y.view); y.refresh(); idle(); run { var t = 0; var v: View = findText(y.view, "Namaz ayarları")!!; while (v !== y.view) { t += v.top; v = v.parent as View }; (y.view as android.widget.ScrollView).scrollTo(0, t - 200) }; idle(); shot(a, "yol_namaz")
        assertTrue(!texts(y.view).lowercase().contains("mazeret")); assertTrue(findText(y.view, "Namaz ayarları") != null); Mazeret.end()
    }

    /** Resmin üstüne yazı: dokunulan yerde, köşeden büyür, tek adımda geri alınır */
    @Test fun panoyaYazi() {
        val e = board(0, "pano_x2"); val n = e.board.items.size
        findText(e.view, "Yazı ekle: panoya ya da resmin üstüne")!!.performClick(); idle(); e.canvasView.onText!!.invoke(0.2f, 0.3f); idle()
        e.textEt!!.setText("Uludağ\n2026"); idle(); assertEquals(n + 1, e.board.items.size); e.textDlg!!.dismiss(); idle()
        val t = e.board.items.last(); assertEquals("text", t.type); assertEquals(0.15f, t.h, 0.001f); assertTrue(t.w > 0.15f)
        t.color = 2; e.board.items += BItem(7, "text", 0.2f, 0.6f, 0.1f, 0.12f, "Gölgeli", 1, "", 4, 1).also { Boards.fitText(it) }; e.canvasView.invalidate(); shot(e.view.context as Activity, "pano_yazi")
        e.board.items.removeAt(e.board.items.size - 1); e.canvasView.undo(); assertEquals(n, e.board.items.size)
        // panonun en altına yazarken klavye açılır (görünüm yarıya iner): yazı görünür kalır, bitince bakış eski yerine döner
        val cv = e.canvasView; val full = cv.height; val y1 = (full - 60f) / cv.width; val once = cv.screenY(0f)
        cv.onText!!.invoke(0.7f, y1); idle(); e.textEt!!.setText("Panonun en altına yazılan uzun bir cümle kenardan taşmaz"); idle()
        cv.layout(cv.left, cv.top, cv.right, cv.top + full * 2 / 5); cv.draw(Canvas(Bitmap.createBitmap(cv.width, full, Bitmap.Config.ARGB_8888)))
        val g = e.board.items.last(); assertTrue("yazı görünür: ${cv.screenY(g.y)}", cv.screenY(g.y) in 0f..(cv.height * 0.6f)); assertTrue("kenardan taşmaz", g.x >= 0f && g.x + g.w <= 1f && Boards.textLines(g).size > 1)
        shot(e.view.context as Activity, "pano_alt_yazi"); cv.layout(cv.left, cv.top, cv.right, cv.top + full); e.textEt!!.setText(""); e.textDlg!!.dismiss(); idle(); assertEquals(once, cv.screenY(0f), 1f)
        e.canvasView.onText!!.invoke(0.2f, 0.3f); idle(); e.textDlg!!.dismiss(); idle(); assertEquals("boş yazı eklenmez", n, e.board.items.size)
        assertEquals("text", Board.from(Board(1, "x").apply { items += BItem(1, "text", 0f, 0f, 1f, 1f, "a") }.toJson()).items[0].type)
    }

    /** El yazısı metne çevrilince çizimin yerinde, benzer boyda yazı olur; tek geri almada çizim döner. Not eklerken yazı boyu seçilir */
    @Test fun elYazisiYerineMetin() {
        val e = board(0, "pano_x3"); val b = e.board; b.strokes.clear(); b.items.clear(); val act = e.view.context as Activity
        // iki satır el yazısı: her satırda beş dikey iz (harf boyu 0,08)
        fun satir(y: Float) = (0..4).map { Stroke(2, 0.006f, 255, floatArrayOf(0.2f + it * 0.1f, y, 0.22f + it * 0.1f, y + 0.08f)) }
        val iz = satir(0.3f) + satir(0.42f); val blk = Ink.make(5, iz); b.items += blk
        assertEquals(2, Yazi.satirSay(iz))
        val t = Yazi.yerlestir(1, iz, "Ders notu\nYarın 9", 1f, false)
        assertEquals(0.2f, t.x, 0.02f); assertEquals(0.3f, t.y, 0.02f); assertEquals("yükseklik çizime yakın", 0.2f, t.h, 0.06f); assertEquals(2, t.tc)
        val uzun = Yazi.yerlestir(1, iz, "Bu cümle okunurken tek satıra birleşmiş oldukça uzun bir metin", 1f, false); assertTrue(uzun.x + uzun.w <= 1f && Boards.textLines(uzun).size > 1)
        assertTrue("altına", Yazi.yerlestir(1, iz, "a", 1f, true).y > 0.49f)
        Yazi.result(act, b, "Ders notu\nYarın 9", 1f, { e.canvasView.snapshot() }, { e.canvasView.invalidate() }, Yazi.Kaynak(iz) { b.items.removeAll { it.id == 5L } }); idle(300)
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog(); shot2(d, "pano_cevir_pencere")
        findText(d.window!!.decorView, "Çizimin yerine yaz")!!.performClick(); idle(300)
        assertEquals(listOf("text"), b.items.map { it.type }); b.items += BItem(8, "note", 0.2f, 0.7f, 0.5f, 0.3f, "Büyük boy not", 0, "", 0, 2); e.canvasView.invalidate(); shot(act, "pano_cevir"); b.items.removeAt(1)
        e.canvasView.undo(); assertEquals("geri al: çizim döner", listOf("ink"), b.items.map { it.type })
        // not penceresi
        e.notAc(null); idle(300); val nd = e.noteDlg as android.app.AlertDialog
        fun et(v: View): android.widget.EditText? = if (v is android.widget.EditText) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { et(v.getChildAt(it)) } else null
        et(nd.window!!.decorView)!!.setText("Uzun bir not kâğıda sığmayınca kesilmez, kâğıt aşağı uzar. ".repeat(5)); findText(nd.window!!.decorView, "Yazı boyu: Büyük")!!.performClick(); idle(); shot2(nd, "pano_not_pencere")
        nd.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); idle(300)
        val n = b.items.last(); assertEquals("note", n.type); assertEquals(2, n.fs); assertTrue("kâğıt uzadı ${n.h}", n.h > 0.4f); assertEquals(2, Boards.notBoyu); shot(act, "pano_not_boy")
    }
    private fun shot2(d: android.app.Dialog, name: String) {
        val v = d.window!!.decorView; if (v.width == 0) return
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/ekran").apply { mkdirs() }.resolve("$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }

    /** Rehber izni yokken arama sessiz kalmaz: daveti gösterir; kalıcı rette dokununca telefonun ayarı açılır */
    @Test fun kisiIzni() {
        val app = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()); app.denyPermissions(android.Manifest.permission.READ_CONTACTS)
        Db.setFlag("kisiAra", true); Db.setFlag("kisiRed", false); assertTrue(Kisiler.offer(ctx, false))
        Db.setFlag("kisiRed", true); assertTrue(!Kisiler.offer(ctx, false)); assertTrue(Kisiler.offer(ctx, true))
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); Kisiler.ask(a); Kisiler.denied(a)
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, org.robolectric.Shadows.shadowOf(a).nextStartedActivity.let { if (it.action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) it else org.robolectric.Shadows.shadowOf(a).nextStartedActivity }.action)
        app.grantPermissions(android.Manifest.permission.READ_CONTACTS); assertTrue(!Kisiler.offer(ctx, true)); Db.setFlag("kisiRed", false)
    }

    /** Kitap tam ekran; yarıda bırakılınca ana ekranda "Devam et" çıkar, geri tuşuyla kapatınca çıkmaz */
    @Test fun devamVeTamEkran() {
        prepare(); Devam.clear()
        val f = File(ctx.filesDir, "k.epub"); java.util.zip.ZipOutputStream(f.outputStream()).use { z ->
            fun e(n: String, t: String) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
            e("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"b.opf\"/></rootfiles></container>")
            e("b.opf", "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><metadata><dc:title>Mesnevi</dc:title></metadata><manifest><item id=\"a\" href=\"a.xhtml\" media-type=\"application/xhtml+xml\"/></manifest><spine><itemref idref=\"a\"/></spine></package>")
            e("a.xhtml", "<html><body><p>Dinle neyden</p></body></html>") }
        Db.setFlagStr("readerBooks", JSONArray().put(org.json.JSONObject().put("u", f.absolutePath).put("t", "epub").put("n", "Mesnevi")).toString())
        val c = Robolectric.buildActivity(EpubActivity::class.java, Intent().putExtra(EpubActivity.EXTRA_FILE, f.absolutePath)).setup(); idle()
        val a = c.get(); val aa = findText(a.window.decorView, "Aa")!!
        findText(a.window.decorView, "Tam ekran")!!.performClick(); idle(); assertTrue(a.full && !aa.isShown)
        shot(a, "epub_tam"); EpubActivity::class.java.getDeclaredMethod("cubukAc").apply { isAccessible = true }.invoke(a); idle(300); assertTrue(findView(a.window.decorView) { it.contentDescription == "İçindekiler" } != null); shot(a, "epub_cubuk")
        a.onBack(); assertTrue("geri önce tam ekranı kapatır", !a.full && aa.isShown && !a.isFinishing)
        c.pause(); assertEquals("Mesnevi · Bölüm 1", Devam.get()!!.optString("n"))
        assertTrue(Devam.get(System.currentTimeMillis() + 25 * 3_600_000L) == null)
        Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true);
        val m = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(300)
        val row = findText(m.get().window.decorView, "Devam et: Mesnevi · Bölüm 1")!!; assertTrue(row.isShown)
        run { var h: View = row; while (h.parent.let { it is ViewGroup && it.parent !is Pager }) h = h.parent as View
            val bm = Bitmap.createBitmap(h.width.coerceAtLeast(1), h.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); val cv = Canvas(bm); cv.drawColor(Look.bg); h.draw(cv)
            File("build/ekran/ana_devam.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
        shadowOf(m.get()).let { s -> while (s.nextStartedActivity != null) {}; (row.parent as View).performClick(); assertEquals(EpubActivity::class.java.name, s.nextStartedActivity.component!!.className) }
        assertTrue(!row.isShown && Devam.get() == null)
        c.resume(); a.onBack(); c.pause(); assertTrue("bilerek kapatınca satır çıkmaz", Devam.get() == null)
        val d = Kart.newDeck("Biyoloji"); val k = Robolectric.buildActivity(KartActivity::class.java, Intent().putExtra(KartActivity.EXTRA_DECK, d.id)).setup(); idle(); k.pause()
        assertEquals("kart", Devam.get()!!.optString("t")); assertEquals(d.id, Devam.get()!!.optLong("id")); Devam.clear()
    }

    /** Gelişim haritası: verisi olan köşe görünür, kişi gizler ve geri açar; büyüyen köşe önceki aydan uzaktır */
    @Test fun gelisimHaritasi() { prepare(); Yol.init(ctx); Goals.load(ctx)
        val log = org.json.JSONObject(); fun g(b: Int) = Gunluk.keyOf(Gunluk.start(b))
        for (b in 0 until 56) { val yeni = b < 28; log.put(g(b), org.json.JSONObject().put("open", 6).put("cancel", if (yeni) 5 else 1).put("kart", if (yeni) 12 else 3).put("bag", if (b % 6 == 0) 1 else 0).put("reels", 14)) }
        Gunluk::class.java.getDeclaredField("sp").apply { isAccessible = true }.set(null, null)
        val gs = ctx.getSharedPreferences("gunluk", android.content.Context.MODE_PRIVATE)
        for (b in 1 until 56) { val dk = if (b < 28) 50L else 130L; val h = org.json.JSONArray(); for (i in 0 until 24) h.put(if (i == 20) dk * 60 else if (i == 1 && b % 4 == 0) 900 else 0)
            gs.edit().putString(g(b), org.json.JSONObject().put("t", dk * 60 + 3600).put("u", 60).put("h", h).put("k", org.json.JSONObject().put("${Auto.SOCIAL}", h)).toString()).commit()
            Yol.edit(Yol.dayKey(b)) { it.put("kitap", if (b < 28) 6 else 2) } }
        val eskiLog = Db.logJsonTest(log)
        val biten = (0 until 20).map { g(it) } + (30 until 38).map { g(it) }; val h = Gelisim.hesapla(ctx, biten, emptyList()); val m = h.koseler.associateBy { it.k }
        assertTrue(h.onceVar); for (k in listOf("odak", "irade", "okuma", "ogrenme", "is")) assertTrue("$k büyüdü: ${m[k]!!.olcu} ${m[k]!!.once}", (m[k]!!.olcu ?: 0f) > (m[k]!!.once ?: 9f))
        assertTrue("spor işaretlemeyenin haritasında spor yok", Gelisim.gorunen(h).none { it.k == "spor" }); assertEquals(7, Gelisim.gorunen(h).size)
        assertTrue(m["okuma"]!!.soz, m["okuma"]!!.soz.contains("sayfa okudun")); assertFalse("puan ve yüzde yok", h.koseler.any { it.soz.contains("%") || it.soz.contains("puan") })
        Gelisim.goster("bag", false); Gelisim.goster("spor", true); assertTrue(Gelisim.gorunen(h).let { l -> l.none { it.k == "bag" } && l.any { it.k == "spor" } })
        Gelisim.unut(); val a = Robolectric.buildActivity(MuhasebeActivity::class.java).setup().get(); repeat(8) { Thread.sleep(250); idle(400) }; val v = a.window.decorView; val hv = findView(v) { it is HaritaView }; assertTrue(texts(v).take(600), hv != null); shot(a, "gelisim")
        val w = hv!!.width.toFloat(); val t0 = android.os.SystemClock.uptimeMillis(); for (e in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) hv.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, e, w / 2, 40f, 0)); idle(1000)
        assertTrue(texts(v).contains("Sosyal medya, video ve oyun günde ortalama") && texts(v).contains("Bu köşeyi gösterme") && texts(v).contains("Önceki 4 haftaya göre büyüdü") && texts(v).contains("Nasıl okunur?")); shot(a, "gelisim2"); tasma(v)
        findText(v, "Bu köşeyi gösterme")!!.performClick(); idle(); assertTrue(Gelisim.gorunen(h).none { it.k == "odak" })
        // sekmeler: Özet'te harita, öneriler, toplam süre, çarpıcı sayılar; gerisi öteki sekmelerde
        fun sira(vararg ad: String) { val hep = texts(v).uppercase(java.util.Locale("tr")); val yer = ad.map { hep.indexOf(it) }; assertTrue("${ad.toList()} $yer", yer.none { it < 0 } && yer == yer.sorted()) }
        fun sekme(ad: String) { findView(v) { it.contentDescription == ad && it.hasOnClickListeners() }!!.performClick(); idle(600); tasma(v) }
        sira("GELİŞİM HARİTASI", "ÖNERİLER", "TOPLAM SÜRE", "BÖYLE GİDERSE"); assertFalse(texts(v).uppercase(java.util.Locale("tr")).contains("KİLİT AÇMA VE AÇILIŞLAR"))
        sekme("Telefon"); sira("KİLİT AÇMA VE AÇILIŞLAR", "GÜNLER GRAFİĞİ", "GÜNÜN SAATLERİ", "UYKU SAATİNDE", "REELS, SHORTS"); shot(a, "muh_telefon")
        sekme("Uygulamalar"); sira("DİKKAT İSTEYENLER", "EN ÇOK KULLANILANLAR", "NEREYE GİTTİ"); shot(a, "muh_uygulama")
        sekme("Kendim"); sira("BEKLEME EKRANI", "ESNETMELER", "TAKAS", "ÖĞRENME"); assertFalse(texts(v).contains("Bir sorun mu var?")); shot(a, "muh_kendim"); sekme("Özet"); assertTrue(findView(v) { it is HaritaView } != null)
        assertEquals("okuma ya da benzeri: en çok büyüyen", Gelisim.gorunen(h).filter { it.olcu != null && it.once != null }.maxByOrNull { it.olcu!! - it.once!! }!!.k, Gelisim.enCok(h)!!.k)
        run { val b = Robolectric.buildActivity(Bos::class.java).setup().get(); val k = android.widget.LinearLayout(b).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 60, 40, 40) }; b.setContentView(k); Gosterge.full(b, Gosterge.frame(b, k, "Böyle giderse", null), "carpici", Gosterge.Data(Gosterge.Agg(emptyList()), Gosterge.Agg(emptyList()), 0, 1, 0, emptyList()), null) {}; idle()
            val ct = texts(k); assertTrue(ct, ct.contains("tam gün") && ct.contains("Her 16 dakikada bir") && ct.contains("kısa video") && ct.contains("kitap")); shot(b, "carpici"); tasma(k); assertTrue(Gosterge.carpici(emptyList()).isEmpty()) }
        for (k in listOf("bag", "spor", "odak")) Db.setFlagStr("gelKose_$k", ""); gs.edit().clear().commit(); Db.logJsonTest(eskiLog); Gelisim.unut(); a.finish() }

    @Test fun oneriler() {
        assertTrue(BildirimOneri.oner(20, 0, 5)); assertTrue(!BildirimOneri.oner(20, 1, 5)); assertTrue(!BildirimOneri.oner(20, 0, 60)); assertTrue(!BildirimOneri.oner(9, 0, 0)); assertTrue(BildirimOneri.protectedPkg("com.ziraat.ziraatmobil"))
        assertEquals(0, Smart.stageFor(0, 1, 2)); assertEquals(3, Smart.stageFor(2, 2, 2)); assertEquals(2, Smart.stageFor(1, 1, 2)); assertEquals(0, Smart.stageFor(0, 0, 1))
        val p = Smart.Profile(role = 1); val pl = org.json.JSONObject().put("modes", JSONArray().put(JSONObject().put("id", 101).put("name", "İş").put("types", JSONArray().put(Smart.T_WORK)).put("rules", JSONArray())))
        val l = Smart.tomorrow(pl, p); assertEquals(p.wake, l.first().from); assertEquals(p.wake, l.last().to); assertEquals("Uyku", l.last().name)
        prepare(); Db.setFlagStr("smartPlan", ""); Db.setFlag("planTanitim", true)
        val a = Robolectric.buildActivity(SmartActivity::class.java).setup(); idle(300); assertTrue(findText(a.get().window.decorView, "Akıllı plan ne işe yarar?  ›") != null); shot(a.get(), "plan_giris")
    }

    /** Dört soruluk kurulum: her şey dolu gelir, başlatana kadar hiçbir şey kaydedilmez */
    @Test fun kisaPlan() {
        prepare(); Db.setFlagStr("smartPlan", ""); Db.setFlagStr("smartProfile", ""); Db.setFlagStr("planOto", ""); Db.setFlagStr("uykuAl", ""); Db.setFlag("planTanitim", true); Db.dayStart = -1; KisaHak.hak = 0
        val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        fun e(ad: String, p: String) = AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
        val c = Robolectric.buildActivity(SmartActivity::class.java).setup(); val a = c.get()
        alan.set(Apps, listOf(e("Instagram", "com.instagram.android"), e("YouTube", "com.google.android.youtube"), e("Chrome", "com.android.chrome"), e("WhatsApp", "com.whatsapp"), e("Claude", "com.anthropic.claude"), e("Gmail", "com.google.android.gm")))
        try {
            val d = a.window.decorView; idle(400); fun bas(t: String) { val v = findText(d, t) ?: error("yok: $t\n${texts(d)}"); var x: View? = v; while (x != null && !x.hasOnClickListeners()) x = x.parent as? View; x!!.performClick(); idle(350) }
            fun ileri() { bas("İleri"); idle(300) }
            fun bekle() { for (i in 0..80) { Thread.sleep(50); idle(60); if (!texts(d).contains("Hazırlanıyor")) break } }
            ileri(); assertTrue("rol seçilmeden geçilmez", texts(d).contains("Günlerin nasıl geçiyor?")); bas("Çalışıyorum"); assertTrue(texts(d).contains("12:00–13:00") && texts(d).contains("otomatik")); shot(a, "akil_1"); tasma(d)
            // gece çalışan: molası, uykusu ve günün başlangıcı kendiliğinden ona göre
            bas("Gece"); shot(a, "akil_1gece"); ileri(); assertTrue(texts(d), texts(d).contains("08:00") && texts(d).contains("Kalkışınla (15:00)")); shot(a, "akil_2gece"); bas("Geri"); bas("Gündüz"); assertTrue(texts(d).contains("12:00–13:00"))
            bas("Molan"); shot(a, "akil_1b"); assertTrue(texts(d).contains("+ Mola ekle")); bas("Molan")
            ileri(); assertTrue(texts(d).contains("Yeni gün")); shot(a, "akil_2"); tasma(d)
            ileri(); assertTrue(texts(d).contains("17:00–19:00") && texts(d).contains("Yarısı")); shot(a, "akil_3"); tasma(d)
            ileri(); assertTrue(texts(d).contains("Dengeli · önerilen") && texts(d).contains("Alışarak")); shot(a, "akil_4"); tasma(d)
            ileri(); assertTrue(texts(d).contains("Chrome") && !texts(d).contains("Hazırlanıyor")); shot(a, "akil_5")
            assertFalse("başlatana kadar kaydedilmez", Smart.hasProfile); ileri(); for (i in 0..60) { Thread.sleep(50); idle(40); if (texts(d).contains("Uykun")) break }; idle(500); shot(a, "akil_analiz"); assertTrue(texts(d), texts(d).contains("Kullanım kaydın")); bekle(); shot(a, "akil_6"); assertTrue(texts(d), texts(d).contains("Planı başlat") && texts(d).contains("gecede bir kez")); tasma(d); assertFalse(Smart.hasProfile)
            bas("Planı başlat"); assertTrue(Smart.current != null); val p = Smart.profile
            assertTrue("cevaplanmasa da tarayıcı, posta ve yapay zekâ açık", p.needed.containsAll(listOf("com.android.chrome", "com.google.android.gm", "com.anthropic.claude"))); assertFalse("com.instagram.android" in p.needed); assertEquals(1, p.breaks.size); assertEquals(12, p.windows); assertEquals(2, Uyku.adim); assertEquals(-1, p.uykuSec); assertEquals(KisaHak.YARISI, KisaHak.hak); assertEquals(-1, Db.dayStart)
            shot(a, "akil_ev"); assertTrue(texts(d).contains("Uyku alışması · Yarım")); bas("İnce ayar"); shot(a, "akil_ince"); assertTrue(texts(d).contains("otomatik")); tasma(d)
            bas("Serbest saatlerin"); assertTrue(texts(d).contains("Akşamleyin")); bas("Akşamleyin"); ileri(); bekle(); assertTrue(texts(d).contains("Kaydet")); assertEquals("kaydetmeden değişmez", 12, Smart.profile.windows); bas("Kaydet"); idle(500); assertEquals(4, Smart.profile.windows); assertFalse("serbest" in Db.flagStr("planOto").split(',')); assertTrue("mola" in Db.flagStr("planOto").split(','))
        } finally { alan.set(Apps, old); Db.setFlagStr("smartPlan", ""); Db.setFlagStr("smartProfile", ""); Db.setFlagStr("planOto", ""); Db.setFlagStr("planBas", ""); Db.setFlagStr("uykuAl", ""); KisaHak.hak = 0; Db.modes.removeAll { Smart.isPlanMode(it.id) }; Db.schedule.clear(); Db.saveModes(); Db.saveSchedule() }
    }

    /** Yeni kuranın ilk dersi: gerçek hareketlerle beş adım; "Yukarı çek" satırı beş açılıştan sonra kalkar */
    @Test fun ilkDers() {
        prepare(); val sd = Db.flag("setupDone"); val ts = Db.flag("tourSeen"); Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true); Db.setFlagInt("cekN", 0); IlkDers.bastan(); assertTrue(IlkDers.gerekli())
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(1200); val v = a.window.decorView
        assertTrue(texts(v), texts(v).contains("Uygulamaların burada") && !texts(v).contains("Uygulamalar için yukarı çek")); findView(v) { it.javaClass.simpleName == "Parmak" }!!.let { p -> p.javaClass.getDeclaredMethod("dur").apply { isAccessible = true }.invoke(p); p.javaClass.getDeclaredField("t").apply { isAccessible = true }.setFloat(p, .5f); p.invalidate() }; shot(a, "ders_1"); tasma(v)
        fun hareket(g: String) { MainActivity::class.java.getDeclaredMethod("runGesture", String::class.java).apply { isAccessible = true }.invoke(a, g); idle(1500) }
        hareket(Gestures.UP); assertEquals(1, Db.flagInt("cekN")); assertTrue(texts(v), texts(v).contains("Klasörler ve arama")); shot(a, "ders_2")
        a.dersListe(false); idle(300); assertTrue(texts(v).contains("Bildirimlerin burada")); shot(a, "ders_3")
        hareket(Gestures.DOWN); assertTrue(texts(v), texts(v).contains("Öteki sayfalar")); a.goLogical(MainActivity.P_TASKS); idle(900); assertTrue(texts(v), texts(v).contains("Boş yere basılı tut")); shot(a, "ders_5")
        findText(v, "Anladım")!!.performClick(); idle(300); assertFalse(IlkDers.gerekli()); assertFalse(texts(v).contains("Boş yere basılı tut")); a.goLogical(MainActivity.P_HOME); idle(600); assertTrue(texts(v).contains("Uygulamalar için yukarı çek")); shot(a, "ders_son"); a.finish()
        // yarıda "Geç"
        IlkDers.bastan(); val b = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(800); findText(b.window.decorView, "Geç")!!.performClick(); idle(200); assertFalse(IlkDers.gerekli()); b.finish()
        Db.setFlagInt("cekN", 5); assertFalse(IlkDers.ipucu()); Db.setFlagInt("cekN", 0); Db.setFlag("setupDone", sd); Db.setFlag("tourSeen", ts) }

    /** Hareketli anlatım: her kare her anında çizilir, metin ve düğme ekrana sığar */
    @Test fun anlatim() {
        prepare()
        for (k in Anlatim.KONULAR) {
            assertTrue(k.kareler.size in 3..9)
            val s = Bitmap.createBitmap(300 * k.kareler.size, 600, Bitmap.Config.ARGB_8888); val c = Canvas(s); c.drawColor(Look.bg)
            k.kareler.forEachIndexed { i, kr -> for (n in 0..20) { val b = Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)); b.scale(3f, 3f); kr.ciz(Sahne(ctx, b, n / 20f)) }
                for ((r, t) in listOf(0.45f, 1f).withIndex()) { c.save(); c.translate(i * 300f, r * 300f); c.scale(3f, 3f); c.clipRect(0f, 0f, 100f, 100f); kr.ciz(Sahne(ctx, c, t)); c.restore() } }
            File("build/ekran/anlat_${k.id}.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 78, it) }
        }
        val l = Robolectric.buildActivity(AnlatimActivity::class.java).setup(); idle(); shot(l.get(), "anlatim_liste")
        for (k in Anlatim.KONULAR) for (i in k.kareler.indices) {
            val a = Robolectric.buildActivity(AnlatimActivity::class.java, Intent().putExtra(AnlatimActivity.KONU, k.id)).setup().get(); idle(50)
            repeat(i) { findText(a.window.decorView, "İleri")!!.performClick(); idle(50) }
            val b = findText(a.window.decorView, if (i == k.kareler.size - 1) "Anladım" else "İleri")!!; val p = IntArray(2); b.getLocationInWindow(p)
            assertTrue("${k.id} $i düğme görünür", p[1] + b.height <= a.window.decorView.height)
            if (i == 1 && k.id in listOf("pano", "bekleme")) shot(a, "anlatim_${k.id}")
        }
    }
    @Test @Config(qualifiers = "w360dp-h600dp-320dpi") fun anlatimKucukTelefon() {
        prepare(); val a = Robolectric.buildActivity(AnlatimActivity::class.java, Intent().putExtra(AnlatimActivity.KONU, "kuran")).setup().get(); idle(50); findText(a.window.decorView, "İleri")!!.performClick(); idle(50); shot(a, "anlatim_kucuk")
        fun v(x: View): SahneView? = x as? SahneView ?: (x as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { v(g.getChildAt(it)) } }
        assertTrue("çizime yer kalır", v(a.window.decorView)!!.height > a.dp(180))
    }

    /** C paketi: tek başlık, tek menü, dört gruplu ayarlar, kendi penceremiz */
    @Test fun gorunum() {
        prepare(); Yol.init(ctx); Goals.load(ctx)
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup(); idle(); shot(s.get(), "ayarlar")
        val t = texts(s.get().window.decorView); for (g in listOf("Günlük", "Kurallar", "Görünüm", "Yardım")) assertTrue(g, t.contains(g)); assertTrue(!t.contains("GELİŞMİŞ"))
        findText(s.get().window.decorView, "Kurallar")!!.let { (it.parent.parent as View).performClick() }; idle(); assertTrue(findText(s.get().window.decorView, "Bekleme ekranı")!!.isShown); shot(s.get(), "ayarlar_kural")
        val a = Robolectric.buildActivity(Bos::class.java).setup().get()
        val y = YolPage(a); a.setContentView(y.view); y.refresh(); idle(); shot(a, "yol")
        assertEquals("Rapor yalnız menüde ve kartta", 0, texts(y.view).split("\n").count { it.trim() == "Rapor" })
        Goals.groups.clear(); Goals.groups += Goal(1, "Okul"); Goals.groups += Goal(2, "Dernek").apply { tasks += GoalTask(3, "Kermes afişi") }; Goals.groups += Goal(4, "Ev")
        Db.setFlag("tgKart", true)
        // görevin durumu: beklemeye alınan iş Bugün'den çıkar, notu yanındaki işaretle açılır, günü gelince geri gelir
        run { val grp = Goals.groups.first(); val w = GoalTask(Goals.newId(), "Vakıflar Genel Müdürlüğü'nü ara", day = Db.today()); grp.tasks.add(0, w); w.durum += Durum(System.currentTimeMillis() - 86_400_000L, "Aradım, dilekçe istediler"); w.durum += Durum(System.currentTimeMillis(), "Dilekçeyi verdim, haber bekliyorum")
            val n = GoalTask(Goals.newId(), "Koli listesi"); n.durum += Durum(System.currentTimeMillis(), "Yarısı tamam"); grp.tasks.add(1, n)
            val c = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, 3) }; val gun = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(c.time)
            Goals.beklet(a, w, gun); assertTrue(w.bekliyor && !w.isToday && w.remindAt > System.currentTimeMillis()); assertFalse(Goals.today().contains(w)); assertFalse("bekleyen, yaklaşanlarda iki kez görünmez", Goals.upcoming().contains(w))
            val g = TasksPage(a); a.setContentView(g.view); g.refresh(); idle(); assertFalse("durum kapalıyken görünmez", texts(g.view).contains("haber bekliyorum")); shot(a, "gorev_durum")
            findView(g.view) { it is DurumIsaret && it.contentDescription == "Durumu göster" }; val l = ArrayList<View>(); fun gez(v: View) { if (v is DurumIsaret) l += v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) gez(v.getChildAt(i)) }; gez(g.view); assertEquals(2, l.size); l.last().performClick(); idle()
            assertTrue(texts(g.view), texts(g.view).contains("haber bekliyorum") && texts(g.view).contains("Bekliyor · ")); shot(a, "gorev_durum2"); tasma(g.view)
            // kayıttan dönünce aynısı
            Goals.save(); val kayit = org.json.JSONArray(Db.goalsJson).toString(); assertTrue(kayit.contains("\"bk\":\"$gun\"") && kayit.contains("dilekçe istediler"))
            w.bekle = Db.today(); assertTrue("günü gelince Bugün'e döner", Goals.today().contains(w) && !w.bekliyor && w.durum.size == 2)
            grp.tasks.remove(w); grp.tasks.remove(n); Reminders.cancel(a, w.id); Goals.save() }
        // aranacak kişiye saat: vakti gelince bildirim, içinden ara / görüştüm / ertele
        run { Yol.init(a); val eskiKisi = Yol.people(); val eskiCall = Arama.calls(); val nm = org.robolectric.Shadows.shadowOf(a.getSystemService(android.app.NotificationManager::class.java)); val am = org.robolectric.Shadows.shadowOf(a.getSystemService(android.app.AlarmManager::class.java))
            val c = Arama.Call(77L, "Tesisatçı Ali", "05321234567", "kombi bakımı", Db.today()); val p = Yol.Person("Ahmet amca", "05320000000", 14, ""); Arama.saveCalls(listOf(c)); Yol.savePeople(listOf(p)); val ck = AraHatirla.anahtar(c); val pk = AraHatirla.anahtar(p)
            val once = am.scheduledAlarms.size; val at = System.currentTimeMillis() + 60_000L; AraHatirla.koy(a, ck, at); AraHatirla.koy(a, pk, at); assertEquals(once + 2, am.scheduledAlarms.size); assertTrue(AraHatirla.yazi(pk).contains(":"))
            Arama.callsGroup = true; Arama.halGroup = true; val g = TasksPage(a); a.setContentView(g.view); g.refresh(); idle(); assertTrue(texts(g.view), texts(g.view).contains(AraHatirla.yazi(pk))); shot(a, "arama_saat"); Arama.callsGroup = false; Arama.halGroup = false
            val n0 = nm.size(); AraHatirla.goster(a, ck); AraHatirla.goster(a, pk); assertEquals(n0 + 2, nm.size()); val b = nm.allNotifications.first { it.extras.getCharSequence("android.title").toString() == "Ahmet amca" }; assertEquals(listOf("Ara", "Görüştüm", "1 saat sonra"), b.actions.map { it.title.toString() })
            AraReceiver().onReceive(a, android.content.Intent("com.humam.sade.ARA_ERTELE").putExtra("k", pk)); assertTrue("bir saat ertelenir", AraHatirla.saat(pk) > at); assertEquals(n0 + 1, nm.size())
            AraHatirla.tasi(a, pk, "p:Ahmet dayı"); assertEquals(0L, AraHatirla.saat(pk)); assertTrue(AraHatirla.saat("p:Ahmet dayı") > 0); AraHatirla.kaldir(a, "p:Ahmet dayı")
            AraReceiver().onReceive(a, android.content.Intent("com.humam.sade.ARA_TAMAM").putExtra("k", pk)); assertEquals("süre yeniden başlar", 0, Yol.daysSince(Yol.people().single()))
            AraReceiver().onReceive(a, android.content.Intent("com.humam.sade.ARA_TAMAM").putExtra("k", ck)); assertTrue("aranınca listeden düşer", Arama.calls().isEmpty()); assertEquals(n0, nm.size()); assertEquals("kurulu alarm kalmaz", once, am.scheduledAlarms.size)
            Arama.editCall(a, null) {}; idle(500); (org.robolectric.shadows.ShadowDialog.getLatestDialog())?.let { d -> assertTrue(texts(d.window!!.decorView).contains("Saat koy, hatırlatsın")); d.dismiss() }
            Arama.saveCalls(eskiCall); Yol.savePeople(eskiKisi) }
        // Yapılanlar: biten iş gün sonunda geçer, silinse de durur, bitmemiş iş silinince gider
        run { val grp = Goals.groups.first(); val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US); val once = { n: Int -> f.format(java.util.Date(System.currentTimeMillis() - n * 86_400_000L)) }; val bas = Yapilan.hepsi().size
            val bugun = GoalTask(Goals.newId(), "Koli listesini bitir", done = true, doneDay = Db.today()); val dun = GoalTask(Goals.newId(), "Vakıflar Genel Müdürlüğü'nü ara", done = true, doneDay = once(1)); dun.durum += Durum(System.currentTimeMillis() - 86_400_000L, "Dilekçe kabul edildi"); val acikIs = GoalTask(Goals.newId(), "Bitmemiş iş")
            val eskiArsiv = GoalTask(Goals.newId(), "Eski arşivden", done = true, doneDay = once(400), archived = true); grp.tasks.addAll(listOf(bugun, dun, acikIs, eskiArsiv)); Goals.save(); Goals.uyandir()
            assertTrue("bugün biten yerinde durur", bugun in grp.tasks); assertFalse("dünkü geçti", dun in grp.tasks); assertTrue(acikIs in grp.tasks); assertEquals(bas + 3, Yapilan.hepsi().size); assertEquals("Dilekçe kabul edildi", Yapilan.hepsi().first { it.id == dun.id }.durum.single().soz)
            Yapilan.tasi { it === bugun }; assertFalse(bugun in grp.tasks); assertEquals("silinen bitmiş iş kayıtta kalır", bas + 3, Yapilan.hepsi().size)
            val yeniGrup = Goal(Goals.newId(), "Kermes"); yeniGrup.tasks += GoalTask(Goals.newId(), "Afişi bas", done = true, doneDay = once(3)); Goals.groups += yeniGrup; Yapilan.tasi { it in yeniGrup.tasks }; Goals.groups.remove(yeniGrup); Goals.save()
            val h = Robolectric.buildActivity(YapilanActivity::class.java).setup(); idle(); val v = h.get().window.decorView; val m = texts(v); for (k in listOf("Bugün", "Dün", "Afişi bas", "Kermes", "Eski arşivden", "Hepsi")) assertTrue(k, m.contains(k)); shot(h.get(), "yapilanlar"); tasma(v)
            findView(v) { it is DurumIsaret }!!.performClick(); idle(); assertTrue(texts(v).contains("Dilekçe kabul edildi")); shot(h.get(), "yapilanlar2"); h.pause().stop().destroy()
            val af = Yapilan.hepsi().first { it.text == "Afişi bas" }; Yapilan.geriAl(af); assertTrue("grubu silinmişse grup da döner", Goals.groups.any { it.name == "Kermes" && it.tasks.single().let { t -> !t.done && t.text == "Afişi bas" } }); assertEquals(bas + 3, Yapilan.hepsi().size)
            Goals.groups.removeAll { it.name == "Kermes" }; Yapilan.sil(Yapilan.hepsi().first { it.id == eskiArsiv.id }); assertEquals("buradan silinen gerçekten gider", bas + 2, Yapilan.hepsi().size); grp.tasks.remove(acikIs); Goals.save() }
        // sekmeli görünüm: önce özet, sekmeye dokununca yalnız o grubun işleri
        run { Db.setFlag("tgKart", false); Yol.init(a); val eskiCall = Arama.calls(); val g0 = Goals.groups[0]; val g1 = Goals.groups[1]; val bn = GoalTask(Goals.newId(), "Koli listesini bitir", day = Db.today()); val ds = GoalTask(Goals.newId(), "Afişi matbaaya ver"); val bt = GoalTask(Goals.newId(), "Veliyi ara", done = true, doneDay = Db.today()); val bk = GoalTask(Goals.newId(), "Belediyeden haber", bekle = "?"); bk.durum += Durum(System.currentTimeMillis(), "Aradım, dönecekler")
            val ek = GoalTask(Goals.newId(), "Depoyu düzenle"); g0.tasks.addAll(0, listOf(bn, ek, bt, bk)); g1.tasks.add(0, ds); Arama.callsGroup = true; Arama.halGroup = true; Arama.saveCalls(listOf(Arama.Call(78L, "Tesisatçı Ali", "0532", "kombi bakımı", Db.today())))
            val t = TasksPage(a); a.setContentView(t.view); t.refresh(); idle(); val oz = texts(t.view); for (k in listOf("Özet", "Koli listesini bitir", "Tesisatçı Ali", "Bekleyenler", "Görünüm: sekmeler", "Yapılanlar")) assertTrue(k + " / " + oz, oz.contains(k)); assertTrue("özette bütün grupların işi", oz.contains("Afişi matbaaya ver") && oz.contains("${g1.name}  ›")); assertEquals("bugünkü iş iki kez yazılmaz", 1, Regex("Koli listesini bitir").findAll(oz).count()); shot(a, "gorev_ozet"); tasma(t.view)
            assertFalse("eklemek kilitlemez", oz.contains("sosyal medya, video ve oyun kapalı")); bn.kilit = true; Db.setFlag("kilitHaber", true); t.refresh(); idle(); assertTrue(texts(t.view).contains("Kilitli iş bitmeden")); assertTrue(findView(t.view) { it is KilitIsaret } != null); shot(a, "gorev_kilit"); tasma(t.view)
            for (iste in listOf(false, true)) { val gi = if (iste) GateActivity.friction(ctx, "com.instagram.android", null, false, workOnly = true, reason = Goals.tutanSebep(listOf(bn))) else GateActivity.block(ctx, "com.instagram.android", Goals.tutanSebep(listOf(bn)), true)
                val gc = Robolectric.buildActivity(GateActivity::class.java, gi).setup(); idle(); val gt = texts(gc.get().window.decorView); assertTrue("$iste $gt", gt.contains("Koli listesini bitir") && gt.contains("Bitti")); shot(gc.get(), if (iste) "gate_kilit_is" else "gate_kilit")
                if (iste) { findText(gc.get().window.decorView, "Bitti")!!.performClick(); idle(); assertTrue(bn.done && Goals.tutan(ctx).isEmpty()) }; gc.pause().stop().destroy() }
            bn.done = false; bn.doneDay = ""; bn.kilit = false; Db.setFlag("kilitHaber", false); a.setContentView(t.view); t.refresh(); idle()
            fun cip(ad: String) = findView(t.view) { it is android.widget.TextView && it.tag == "sekme" && it.text.toString().startsWith(ad) }!!
            // yazıya dokunmak bitirmez; daire üç saniyede bitirir, arada dokununca vazgeçilir
            run { val d = { findView(t.view) { it.tag == "daire" && it.contentDescription.toString().endsWith(bn.text) }!! }; (d().parent as View).performClick(); idle(4000); assertFalse("yazı bitirmez", bn.done); (org.robolectric.shadows.ShadowDialog.getLatestDialog())?.dismiss()
                d().performClick(); idle(1500); assertFalse(bn.done); shot(a, "gorev_dolar"); d().performClick(); idle(4000); assertFalse("vazgeçildi", bn.done); d().performClick(); idle(3200); assertTrue("bitti", bn.done); d().performClick(); idle(); assertFalse("geri alındı", bn.done) }
            cip(g0.name).performClick(); idle(); val s0 = texts(t.view); assertTrue(s0, s0.contains("Koli listesini bitir") && s0.contains("Veliyi ara") && s0.contains("Belediyeden haber") && !s0.contains("Afişi matbaaya ver") && s0.contains("İş ekle")); shot(a, "gorev_sekme"); tasma(t.view)
            cip(g1.name).performClick(); idle(); assertTrue(texts(t.view).contains("Afişi matbaaya ver")); cip("Arayacaklarım").performClick(); idle(); assertTrue(texts(t.view).contains("kombi bakımı")); shot(a, "gorev_ara"); cip("Hal hatır").performClick(); idle(); cip("Özet").performClick(); idle()
            g0.tasks.removeAll(listOf(bn, ek, bt, bk)); g1.tasks.remove(ds); Goals.save(); Arama.callsGroup = false; Arama.halGroup = false; Arama.saveCalls(eskiCall); Db.setFlag("tgKart", true) }
        val g = TasksPage(a); a.setContentView(g.view); g.refresh(); idle(); shot(a, "gorevler"); Db.setFlag("tgKart", false)
        assertTrue(!texts(g.view).contains("İş ekle"))
        val b = TodayPage(a); a.setContentView(b.view); b.refresh(); idle(); shot(a, "bugun")
        run { val d = Db.flagStr("duzen"); val su = Db.simpleUi; Db.setFlagStr("duzen", "yeni"); Db.setFlag("simpleUi", true); val y = TodayPage(a); a.setContentView(y.view); y.refresh(); idle(1500); y.refresh(); idle(); shot(a, "bugun_yeni"); val t = texts(y.view); assertTrue(t, t.contains("Muhasebe") && t.uppercase(java.util.Locale("tr")).contains("UYGULAMALARA GÖRE")); Db.setFlagStr("duzen", d); Db.setFlag("simpleUi", su); a.setContentView(b.view) }
        a.setContentView(android.widget.LinearLayout(a).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 60, 40, 0)
            addView(DaysView(a, listOf(95L, 210L, 60L, 12L, 180L, 240L, 75L).map { it * 60_000 }, listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"), 124 * 60_000L, null), android.widget.LinearLayout.LayoutParams(-1, a.dp(140)))
            addView(HistView(a, LongArray(24) { if (it in 8..22) (it * 7 % 40) * 60_000L else 0L }), android.widget.LinearLayout.LayoutParams(-1, a.dp(104)).apply { topMargin = 60 }) })
        idle(); shot(a, "grafik")
        a.ask("Pano adı\nÖr. Ders programı", "Dersler") {}; idle()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog(); val v = d.window!!.decorView
        val w = a.dp(353); v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST)); v.layout(0, 0, w, v.measuredHeight)
        val bm = Bitmap.createBitmap(w, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(bm))
        File("build/ekran/pencere.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        assertTrue(findText(v, "Pano adı") != null && findText(v, "Tamam") != null)
    }

    /** Dua yazma: konu ve içerik → komut → cevap → defter; düğmede marka adı yok */
    @Test fun duaYazma() {
        prepare(); Yol.init(ctx)
        fun edits(v: View): List<android.widget.EditText> = if (v is android.widget.EditText) listOf(v) else (v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { edits(g.getChildAt(it)) } } ?: emptyList()
        val c = Robolectric.buildActivity(DuaYazActivity::class.java).setup(); idle(); val a = c.get(); val d = { a.window.decorView }
        edits(d())[0].setText("Sınavım kolay geçsin"); findText(d(), "Anne baba")!!.performClick(); idle(); shot(a, "dua_konu")
        assertTrue(findText(d(), "Yapay zekâ ile hazırla") != null); for (m in listOf("ChatGPT", "Gemini", "Claude")) assertTrue(m, !texts(d()).contains(m))
        findText(d(), "Komutu kopyala")!!.performClick(); idle()
        val p = YapayZeka.clip(a); assertTrue(Dua.isPrompt(p) && p.contains("Sınavım kolay geçsin") && p.contains("anne baba için dua") && p.contains("salavat"))
        assertEquals("komut cevap sanılmaz", "", edits(d())[1].text.toString())
        YapayZeka.copy(a, "Elbette!\n**BAŞLIK: Sınav duam**\n\nBismillâhirrahmânirrahîm. Allah'ım, hamd sanadır.\n\nSınavımda bana kolaylık ver. Âmin.")
        a.onWindowFocusChanged(true); idle(); shot(a, "dua_cevap")
        assertEquals("Sınav duam", edits(d())[0].text.toString()); assertTrue(edits(d())[1].text.toString().startsWith("Bismillâh"))
        findText(d(), "Deftere ekle")!!.performClick(); idle()
        val l = Dua.list(); assertEquals(1, l.size); assertEquals("Sınav duam", l[0].optString("t")); assertTrue(l[0].optString("m").endsWith("Âmin.")); assertEquals(null, Dua.taslak()); assertTrue(a.isFinishing)
    }

    /** Arapça okuyamayan da zikir çekebilir: okunuş ve anlam "Yalnız Arapça" seçiliyken de görünür */
    @Test fun zikirOkunusu() {
        assertEquals("Allâhümme salli alâ Muhammed", DuaAr.soyle("Salavat")); assertEquals("Estağfirullah", DuaAr.soyle("Estağfirullah"))
        assertEquals("Allah'ı hamd ederek tesbih ederim.", DuaAr.zikirOf("Sübhanallahi ve bihamdihî")!!.anlam)
        assertEquals("birleşik zikir ilk parçasıyla karışmaz", null, DuaAr.zikirOf("Allâhu ekber, lâ ilâhe illallâh, elhamdülillâh"))
        prepare(); Yol.init(ctx); Db.featYol = true; Yol.setFlag("zikir", true); Db.setFlagInt("duaShow", 1)
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val y = YolPage(a); a.setContentView(y.view); y.refresh(); idle()
        findText(y.view, "Zikir")?.let { v -> var x: View? = v; while (x != null && !x.isClickable) x = x.parent as? View; if (!texts(y.view).contains("Allâhümme salli")) x?.performClick() }; idle()
        val v = findText(y.view, "Allâhümme salli alâ Muhammed")
        assertTrue("okunuş görünür", v != null)
        val k = v!!.parent.parent.parent as View; val b = Bitmap.createBitmap(k.width, k.height, Bitmap.Config.ARGB_8888); Canvas(b).let { it.drawColor(Look.bg); k.draw(it) }
        File("build/ekran/zikir.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    /** Saat penceresi: oklar, hazır dakikalar, rakamla yazma ve aynı pencerede aralık */
    @Test fun saatSecme() {
        prepare(); val a = Robolectric.buildActivity(Bos::class.java).setup().get()
        fun top() = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog
        fun cek(n: String) { val v = top().window!!.decorView; val w = a.dp(353)
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST)); v.layout(0, 0, w, v.measuredHeight)
            val bm = Bitmap.createBitmap(w, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(bm)); File("build/ekran/$n.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
        fun by(d: String, v: View = top().window!!.decorView): View? = if (v.contentDescription == d) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { by(d, g.getChildAt(it)) } }
        var tek = -1; a.saatSec("İşin saati", 23 * 60 + 7) { tek = it }; idle(); cek("saat_tek")
        by("Saat artır")!!.performClick(); by("Dakika artır")!!.performClick()                 // 23:07 → 00:10
        top().getButton(-1).performClick(); idle(); assertEquals(10, tek)
        a.saatSec("İşin saati", 9 * 60) { tek = it }; idle()
        (by("Saat") as android.widget.EditText).setText("7"); (by("Dakika") as android.widget.EditText).setText("42")
        top().getButton(-1).performClick(); idle(); assertEquals(7 * 60 + 42, tek)             // rakamla yazılan
        var ar = 0 to 0; a.saatAralik("Uyku", "Yatış", 23 * 60, "Kalkış", 6 * 60 + 30) { x, y -> ar = x to y }; idle(); cek("saat_aralik")
        assertTrue(findText(top().window!!.decorView, "7 saat 30 dk · ertesi güne geçer") != null)
        findText(top().window!!.decorView, ":30")!!.performClick()                            // yatış 23:30
        (findText(top().window!!.decorView, "Kalkış")!!.parent as View).performClick(); by("Saat artır")!!.performClick()
        top().getButton(-1).performClick(); idle(); assertEquals(23 * 60 + 30 to 7 * 60 + 30, ar)
        a.saatAralik("Ders", "Başlangıç", 600, "Bitiş", 600) { _, _ -> }; idle(); assertTrue("eşit saat kaydedilmez", !top().getButton(-1).isEnabled)
        assertEquals(listOf(10, 5, 0, 55), listOf(Saat.minStep(7, true), Saat.minStep(7, false), Saat.minStep(55, true), Saat.minStep(0, false)))
    }

    /** Telefonun kendi ana ekranına çıkınca sayaç durur, dönünce kaldığı yerden sürer; uzun çıkışta oturum biter */
    @Test fun anaEkrandaSayacDurur() { prepare(); val p = "com.instagram.android"; val s = Robolectric.buildService(FocusService::class.java).get(); val c = FocusService::class.java
        fun m(n: String, vararg t: Class<*>) = c.getDeclaredMethod(n, *t).apply { isAccessible = true }
        fun al(n: String) = c.getDeclaredField(n).apply { isAccessible = true }.get(s)
        val now = System.currentTimeMillis(); val eski = Db.endOnLeave; try { Db.endOnLeave = true; Db.setSession(p, now - 15 * 60_000L, now + 20 * 60_000L); m("switchTo", String::class.java).invoke(s, p); assertEquals(0L, Db.sessionLeft(p))
            val e = android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = "com.miui.home"; className = "com.miui.home.launcher.Launcher" }
            s.onAccessibilityEvent(e); assertTrue("çıkış yazıldı", Db.sessionLeft(p) > 0); assertEquals(true, al("disarida")); assertEquals(false, al("counterRunning"))
            s.check(); idle(6000); assertEquals("ana ekranda sayaç yeniden başlamaz", false, al("counterRunning")); assertTrue(al("counter") == null)
            // 10 saniye dışarıda: bitiş 10 saniye ileri
            val son = Db.sessionEnd(p); Db.setSessionLeft(p, System.currentTimeMillis() - 10_000); m("afterRoot", String::class.java, String::class.java).invoke(s, p, null)
            assertEquals(false, al("disarida")); assertEquals(0L, Db.sessionLeft(p)); assertTrue(Db.sessionEnd(p) - son in 9_000..12_000)
            s.onAccessibilityEvent(e); Db.setSessionLeft(p, System.currentTimeMillis() - 10 * 60_000L); m("afterRoot", String::class.java, String::class.java).invoke(s, p, null); assertTrue("uzun çıkış", Db.sessionGone(p))
        } finally { Db.endOnLeave = eski; Db.setSession(p, now - 2, now - 1); Db.setSessionLeft(p, 0L); idle(1000) } }

    /** Bahçeyle paylaşım resimleri; uzun yazı sığmazsa null. Bekleme ekranı açılamazsa kart ve uyarı */
    @Test fun bahcePaylas() { prepare(); Yol.init(ctx); Quran.load(ctx); val a = Robolectric.buildActivity(Bos::class.java).setup().get(); File("build/ekran").mkdirs()
        fun goster(ad: String, b: android.graphics.Bitmap) { a.setContentView(android.widget.ImageView(a).apply { setImageBitmap(b) }); idle(200); shot(a, ad) }
        goster("paylas_bahce", Paylas.bahce(a, "")!!)
        val g = Quran.sures[93].start + 4; goster("paylas_ayet", Paylas.bahce(a, "${Quran.ar[g]}\n\n${Quran.tr[g]}\n— İnşirâh 5")!!); Yol.hadisToday()?.let { h -> Paylas.bahce(a, "${h.first}\n— ${h.second}")?.let { goster("paylas_hadis", it) } }
        assertTrue("çok uzun yazı resme zorlanmaz", Paylas.bahce(a, "uzun yazı ".repeat(900)) == null)
        val s = Robolectric.buildService(FocusService::class.java).get(); try { GateActivity.sonAcilis = 0L; s.kapiBak(1L); assertTrue(Db.flag(FocusService.KAPI_YOK)); FocusService.kapiGeldi(); assertFalse(Db.flag(FocusService.KAPI_YOK)); GateActivity.sonAcilis = 5L; s.kapiBak(1L); assertFalse("ekran açıldıysa uyarı yok", Db.flag(FocusService.KAPI_YOK)) } finally { Db.setFlag(FocusService.KAPI_YOK, false) } }

    /** Ana ekrana ekleme: yalnız ana ekranı başka olana; eklenen bir daha önerilmez; pano simgesi kendi panosunu açar */
    @Test fun anaEkranaEkle() { prepare(); Boards.load(ctx); val el = Boards.list.toList(); val sd = Db.flag("setupDone"); val sm = ctx.getSystemService(android.content.pm.ShortcutManager::class.java); org.robolectric.Shadows.shadowOf(sm).setIsRequestPinShortcutSupported(true)
        try { Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true); Db.setFlag("hub_yardim", true); val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); idle(300); shot(a, "ekle_ayar"); assertTrue(findText(a.window.decorView, "Ana ekranına ekle") != null); assertTrue(findText(a.window.decorView, "Kısayol ekle") == null)
            assertTrue(Kisayol.gorunur(a, "yol")); assertTrue(Kisayol.satir(a, "gorev") != null); Kisayol.bolum(a, "gorev"); idle(300); assertTrue("${Kisayol.eklenen(a)}", "gorev" in Kisayol.eklenen(a)); assertFalse("eklenince yazmaz", Kisayol.gorunur(a, "gorev")); assertTrue(Kisayol.satir(a, "gorev") == null)
            val b = Board(88L, "Dernek"); Boards.list.add(b); Boards.save(); Kisayol.pano(a, b); idle(300); assertTrue("pano_88" in Kisayol.eklenen(a)); val s = sm.pinnedShortcuts.first { it.id == "pano_88" }; assertEquals("Dernek", s.shortLabel.toString()); assertEquals("pano:88", s.intent!!.getStringExtra(MainActivity.EXTRA_SEC))
            b.name = "Okul"; Kisayol.tazele(a); assertEquals("Okul", sm.pinnedShortcuts.first { it.id == "pano_88" }.shortLabel.toString())
            val c = Robolectric.buildActivity(MainActivity::class.java, s.intent).setup(); idle(1500)
            fun al(n: String) = MainActivity::class.java.getDeclaredField(n).apply { isAccessible = true }.get(c.get())
            val sl = (al("slots") as List<*>)[(al("pager") as Pager).page]!!
            fun g(n: String) = sl.javaClass.getDeclaredField(n).apply { isAccessible = true }.getInt(sl)
            assertEquals(MainActivity.P_PANO, g("kind")); assertEquals("kendi panosu", Boards.list.indexOfFirst { it.id == 88L }, g("board")); shot(c.get(), "ekle_pano"); c.pause().stop().destroy()
        } finally { Boards.list.clear(); Boards.list.addAll(el); Boards.save(); Db.setFlag("setupDone", sd); SetupActivity.active = false } }

    /** Müzik serbest; kendi koyduğu kural haftada iki kez bugünlük durur; ana ekran satırı günde bir kez; Planım'da mod */
    @Test fun rahatlik() { prepare(); val yt = "com.google.android.apps.youtube.music"; val p = "com.ornek.app"; val sd = Db.flag("setupDone"); val plan = Db.flagStr("smartPlan"); try {
        assertTrue(Auto.muzik(yt) && !Auto.muzik("com.google.android.youtube")); assertFalse(Reels.watched(yt)); assertTrue(Reels.watched("com.google.android.youtube")); assertEquals(Auto.NONE, Auto.kindOf(yt)); assertTrue(Policy.decide(ctx, yt) is Policy.Decision.Allow)
        Db.setFlagStr("bgAcN", ""); Db.edit(p) { it.block = true }; assertTrue(Policy.decide(ctx, p) is Policy.Decision.Block); assertTrue(Bekleyen.bugunlukAc(p)); assertTrue(Policy.decide(ctx, p) is Policy.Decision.Allow); assertEquals(1, Bekleyen.bugunlukKalan())
        Db.setFlagStr("bgAc_$p", "2020-01-01"); assertTrue("ertesi gün geri gelir", Policy.decide(ctx, p) is Policy.Decision.Block); assertTrue(Bekleyen.bugunlukAc(p)); assertFalse("haftada iki", Bekleyen.bugunlukAc(p))
        Db.setFlag("setupDone", true); Db.setFlag("evSatirYok", false); Db.setFlagStr("evSatir", ""); val sz = "Ana ekranın Sadece Telefon olsun  ›"
        val a = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.instagram.android", null, false)).setup().get(); idle(300); shot(a, "satir_bekleme"); assertTrue(findText(a.window.decorView, sz) != null)
        val b = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.instagram.android", null, false)).setup().get(); idle(300); assertTrue("günde bir", findText(b.window.decorView, sz) == null)
        Db.setFlagStr("evSatir", ""); val c = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.openai.chatgpt", null, false)).setup().get(); idle(300); shot(c, "satir_niyet"); assertTrue(findText(c.window.decorView, sz) != null)
        findText(c.window.decorView, "gösterme")!!.performClick(); assertFalse(Koruma.satirSirasi(c))
    } finally { Db.edit(p) { it.block = false }; Db.setFlagStr("bgAcN", ""); Db.setFlagStr("bgAc_$p", ""); Db.setFlag("evSatirYok", false); Db.setFlagStr("evSatir", ""); Db.setFlag("setupDone", sd); Db.setFlagStr("smartPlan", plan) } }

    /** Oyunda iş, ders, kaydırma sorulmaz: doğrudan "ne kadar oynayacaksın"; her türün sözü kendine */
    @Test fun oyunKapisi() { val p = "com.ornek.oyun"; val eski = Db.cfg(p).cat; val tb = Db.flagInt("trig"); try { Db.edit(p) { it.cat = Auto.GAME }; Db.setFlagInt("trig", 63)
        val kotu = listOf("kaydır", " akış", "algoritma", "iş için", "işin mi var", "gerçekten işin", "izled", "hikâye", "video", "bir kardeşini ara")
        repeat(400) { val t = Nasihat.pick(ctx, p, null, false, wait = true).lowercase(java.util.Locale("tr")); if (!t.contains("—")) assertTrue(t, kotu.none { it in t }) }
        for (k in listOf(Auto.GAME, Auto.VIDEO, Auto.SOCIAL, Auto.AI, Auto.BROWSER, Auto.COMM)) assertTrue("$k", Nasihat.turSoz(k).size >= 3)
        val a = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, p, null, false)).setup().get(); idle(300); shot(a, "oyun_dur"); assertTrue("iş sorusu yok", findText(a.window.decorView, "Ne için açıyorsun?") == null); a.showStage(2); idle(400); shot(a, "oyun_sure"); assertTrue(findText(a.window.decorView, "Ne kadar oynayacaksın?")!!.isShown)
        val b = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, p, null, false, reason = "Bugünkü hakkın doldu (20 dk).", over = p)).setup().get(); idle(300); b.showStage(1); idle(400); shot(b, "oyun_doldu"); assertTrue(findText(b.window.decorView, "Önce 33 zikir, sonra oyun") != null && findText(b.window.decorView, "Dernek / okul işi") == null)
    } finally { Db.edit(p) { it.cat = eski }; Db.setFlagInt("trig", tb) } }

    /** Yalnız iş/ders kipinde boş vakit süre sayfasına geçirmez; geri tuşu süreden niyete döner */
    @Test fun beklemeYalnizIs() {
        val a = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.android.chrome", null, false, workOnly = true).putExtra("full", true)).setup().get(); idle()
        val d = a.window.decorView; a.showStage(1); idle(300)
        findText(d, "Boş vakit")!!.performClick(); idle(300); assertTrue(findText(d, "Ne için açıyorsun?")!!.isShown)
        findText(d, "Ders / sohbet")!!.performClick(); idle(300); assertTrue(findText(d, "Ne kadar?")!!.isShown)
        a.onBack(); idle(300); assertTrue(findText(d, "Ne için açıyorsun?")!!.isShown && !a.isFinishing)
    }

    private fun findText(v: View, t: String): View? = if (v is android.widget.TextView && v.text.toString() == t) v else if (v.contentDescription == t) v
        else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { findText(v.getChildAt(it), t) } else null

    private fun texts(v: View): String = (if (v is android.widget.TextView && v.isShown) v.text.toString() + "\n" else "") + if (v is ViewGroup) (0 until v.childCount).joinToString("") { texts(v.getChildAt(it)) } else ""

    /** Bekleme ekranını denemek: iki yol da gösterilir, hiçbir sayaca yazılmaz */
    @Test fun dene() { prepare(); Db.setFlag("denendi", false); val once = Db.logDay(Db.today()).toString()
        val c = Robolectric.buildActivity(DeneActivity::class.java).setup(); val a = c.get(); val d = a.window.decorView; idle(300); shot(a, "dene_1"); tasma(d)
        idle(6000); assertTrue(findText(d, "Devam etmek\niçin dokun") != null); shot(a, "dene_2"); findText(d, "Vazgeç")!!.performClick(); idle(300); shot(a, "dene_3")
        findText(d, "Devam etmeyi de göster")!!.performClick(); idle(6500); findText(d, "Devam etmek için daire")!!.performClick(); idle(300); shot(a, "dene_4"); findText(d, "5 dk")!!.performClick(); idle(300); shot(a, "dene_5"); tasma(d)
        assertTrue(findText(d, "Vazgeçmeyi de göster") == null); findText(d, "Anladım")!!.performClick(); assertTrue(a.isFinishing && Db.flag("denendi")); assertEquals(once, Db.logDay(Db.today()).toString()) }

    /** Koruma kapalıyken kural yok; açmak hemen, kapatmak yarın; haftada bir eksik olan sorulur */
    @Test fun korumaKapisi() { prepare(); Db.setFlag("setupDone", true); Db.setFlag("onb4", false); Bekleyen.sil("koruma", "")
        val m = System.currentTimeMillis(); val hafta = 8 * 86_400_000L
        try { Koruma.sec(Koruma.KAPILAR[0]); Koruma.oner = true; Db.setFlagStr("kapiSon", "1"); assertEquals("ikisi de açıksa soru yok", null, Koruma.sirada())
            Koruma.sec(Koruma.KAPILAR[3]); assertTrue(Vicdan.tam && Koruma.kapali); assertTrue(Policy.decide(ctx, "com.instagram.android") is Policy.Decision.Allow); assertTrue(Perms.eksik(ctx).isEmpty())
            Db.setFlagStr("kapiSon", ""); assertEquals(null, Koruma.sirada(m)); assertEquals("ilk hafta sorulmaz", null, Koruma.sirada(m + 86_400_000L)); assertEquals("koruma", Koruma.sirada(m + hafta))
            Db.setFlagStr("kapiNe", "koruma"); assertEquals("sırayla", "ev", Koruma.sirada(m + hafta)); Koruma.oner = false; assertEquals(null, Koruma.sirada(m + hafta)); Koruma.oner = true
            Db.setFlagStr("kapiSon", "1"); val a = Robolectric.buildActivity(Bos::class.java).setup().get(); assertTrue(Koruma.sor(a)); idle(300); org.robolectric.shadows.ShadowDialog.getLatestDialog()!!.let { x -> assertTrue(texts(x.window!!.decorView).contains("sade bir ekran")); shot2(x, "kapi_soru"); x.dismiss() }; assertFalse("aynı hafta ikinci kez sorulmaz", Koruma.sor(a))
            Koruma.yaz(true); assertFalse(Vicdan.tam); assertTrue("ilk 3 gün deneme", Koruma.deneme(ctx, m + 2 * 86_400_000L)); assertFalse(Koruma.deneme(ctx, m + 4 * 86_400_000L))
            Bekleyen.add(Bekleyen.Item("koruma", "", 0, Db.today(), "Koruma kapanır")); Bekleyen.apply(); assertTrue("bugün kapanmaz", Koruma.acik); Bekleyen.sil("koruma", ""); Bekleyen.add(Bekleyen.Item("koruma", "", 0, "20200101", "Koruma kapanır")); Bekleyen.apply(); assertTrue(Koruma.kapali)
        } finally { Koruma.sec(Koruma.KAPILAR[0]); Db.setFlagStr("kapiSon", ""); Db.setFlagStr("kapiNe", ""); Db.setFlag("setupDone", false) } }

    /** Günün aynası: yalnız sayısı olan söz çıkar, en çok üç ayna ve bir iyi haber; kaydırınca sıra sıra gelir */
    @Test fun gunHikayesi() { prepare(); val saat = IntArray(24).also { for (i in 8..23) it[i] = 12; it[22] = 48; it[1] = 35 }
        val l = GunHikaye.laflar(GunHikaye.Veri(130, "X", 98, 96, saat, 64, 5, -40), 4); assertEquals(4, l.size); assertEquals("İYİ HABER", l.last().ust); assertTrue(l.any { it.buyuk == "65 sayfa" })
        assertTrue("boş günde söz yok", GunHikaye.laflar(GunHikaye.Veri(0, null, 0, 0, IntArray(24), 0, 0, null), 1).isEmpty())
        for (g in 0..1) for (x in GunHikaye.laflar(GunHikaye.Veri(130, "X", 98, 96, saat, 64, 0, null), g) + GunHikaye.laflar(GunHikaye.Veri(4, null, 0, 10, saat, 0, 3, null), g)) assertFalse(x.soz, x.soz.contains("null"))
        val c = Robolectric.buildActivity(StoryActivity::class.java, Intent().putExtra(StoryActivity.OFF, 0)).setup(); val a = c.get(); idle(300)
        fun f(n: String) = StoryActivity::class.java.getDeclaredField(n).apply { isAccessible = true }
        val sl = f("slides").get(a) as ArrayList<Any>; val k = sl[0].javaClass.declaredConstructors.first { it.parameterCount == 5 }.apply { isAccessible = true }
        sl.clear(); sl += k.newInstance(Look.SWATCH[1].second, "BUGÜN TELEFONDA", "5 sa 26 dk", "Dün bu saate göre 1 sa 41 dk fazla.\nEn çok X: 1 sa 38 dk.", null); l.forEachIndexed { n, x -> sl += k.newInstance(Look.SWATCH[intArrayOf(3, 6, 4, 2)[n]].second, x.ust, x.buyuk, x.soz, null) }
        f("ozetli").setBoolean(a, true); StoryActivity::class.java.getDeclaredMethod("show", Int::class.javaPrimitiveType).apply { isAccessible = true }.invoke(a, 0); idle(400)
        fun kay(x0: Float, x1: Float) { val t = android.os.SystemClock.uptimeMillis(); for ((e, x) in listOf(0 to x0, 2 to (x0 + x1) / 2, 1 to x1)) { val m = android.view.MotionEvent.obtain(t, t + 50, e, x, 600f, 0); a.dispatchTouchEvent(m); m.recycle() }; idle(400) }
        for (n in l.indices) { kay(300f, 60f); assertTrue(texts(a.window.decorView).contains(l[n].soz)); shot(a, "hikaye_$n") }; kay(60f, 300f); assertTrue(texts(a.window.decorView).contains(l[2].soz)); c.pause().stop().destroy() }

    /** Ekran okuyucu: simge düğmenin adı var, süs okunmaz, adsız düğme kalmadı */
    @Test fun ekranOkuyucu() { prepare(); Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true)
        assertEquals("Kapat", Okunur.soz("✕", true).ad); assertEquals("Ayarlar", Okunur.soz("Ayarlar  ›", true).ad); assertTrue(Okunur.soz("✓  Yalnız koruma", true).let { it.secili && it.ad == "Yalnız koruma" })
        val adsiz = ArrayList<String>()
        fun metin(v: View): Boolean = v.contentDescription?.isNotBlank() == true || (v is android.widget.TextView && (v.text.any { it.isLetterOrDigit() } || Okunur.soz(v.text, true).ad.any { it.isLetter() } || v.hint?.isNotBlank() == true)) || (v is ViewGroup && (0 until v.childCount).any { metin(v.getChildAt(it)) })
        fun gez(v: View, ad: String, yol: String) { if (!v.isShown) return; if (v.isClickable && !metin(v)) adsiz += "$ad: $yol/${v.javaClass.simpleName} ${(v as? android.widget.TextView)?.text ?: ""} ${v.width}x${v.height}"; if (v is ViewGroup) for (k in 0 until v.childCount) gez(v.getChildAt(k), ad, yol + "/" + v.javaClass.simpleName) }
        for (k in listOf(MainActivity::class.java, SettingsActivity::class.java, MuhasebeActivity::class.java, StoryActivity::class.java, SmartActivity::class.java, SetupActivity::class.java, DeneActivity::class.java, AnlatimActivity::class.java)) { val c = Robolectric.buildActivity(k).setup(); idle(500); gez(c.get().window.decorView, k.simpleName, ""); c.pause().stop().destroy() }
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); for ((n, v) in listOf("gorev" to TasksPage(a).also { it.refresh() }.view, "bugun" to TodayPage(a).also { it.refresh() }.view, "yol" to YolPage(a).also { it.refresh() }.view)) { a.setContentView(v); idle(400); gez(v, n, "") }
        val g = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.android.chrome", null, false).putExtra("full", true)).setup(); idle(300); gez(g.get().window.decorView, "bekleme", ""); g.pause().stop().destroy()
        assertTrue(adsiz.distinct().joinToString("\n"), adsiz.isEmpty()) }

    /** Mağaza görselleri: izinler tamam, konum var, örnek veri */
    @Test fun magaza() { prepare(); val cacheYaz = { x: List<AppEntry> -> Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }.set(Apps, x) }; val f = FocusService::class.java.getDeclaredField("instance").apply { isAccessible = true }; val eski = f.get(null); val fav = Db.favorites; val sus = Db.flagStr("izinSus"); val stil = Db.favStyleRaw; val lat = Db.lat; val lon = Db.lon; val on = Apps.cache; val tema = Db.theme
        try { f.set(null, Robolectric.buildService(FocusService::class.java).get()); Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true); Db.setFlagStr("izinSus", "usage,notif,battery,home"); Db.setFlagInt("cekN", 9); Db.setFlag("anketKapat", true); Db.setFlag("tips", false); Db.lat = 41.02; Db.lon = 28.95; Db.theme = 0
            fun e(ad: String, p: String) = AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
            val l = listOf(e("Telefon", "com.a.tel"), e("Mesajlar", "com.a.mesaj"), e("Harita", "com.a.harita"), e("Kamera", "com.a.kamera"), e("Takvim", "com.a.takvim"), e("Sosyal medya", "com.a.sosyal")); cacheYaz(l); Db.favorites = l.take(5).map { it.key }; Db.favStyleRaw = 2
            val c = Robolectric.buildActivity(MainActivity::class.java).setup(); val m = c.get(); idle(900); Thread.sleep(300); idle(300); m.goLogical(MainActivity.P_HOME); idle(700); cacheYaz(l)
            MainActivity::class.java.getDeclaredField("apps").apply { isAccessible = true }.set(m, l); MainActivity::class.java.getDeclaredMethod("refreshHome").apply { isAccessible = true }.invoke(m); (findText(m.window.decorView, "00:00") as? android.widget.TextView)?.text = "09:24"; idle(200); shot(m, "mag_ev"); c.pause().stop().destroy()
            Db.theme = 6; val spl = Db.flagStr("smartPlan"); Db.setFlagStr("smartPlan", "{}"); Db.setFlag("evSatirYok", true); val g = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.a.sosyal", null, false).putExtra("full", true)).setup(); idle(2500); shot(g.get(), "mag_bekleme"); g.pause().stop().destroy(); Db.setFlagStr("smartPlan", spl); Db.setFlag("evSatirYok", false)
            val evs = Koruma.ev; Koruma.ev = false; Koruma.oner = false; try { val k = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(1200); (findText(k.get().window.decorView, "00:00") as? android.widget.TextView)?.text = "09:24"; idle(200); assertFalse(texts(k.get().window.decorView).contains("Koruma durdu")); shot(k.get(), "mag_konuk"); k.pause().stop().destroy() } finally { Koruma.ev = evs; Koruma.oner = true }
        } finally { f.set(null, eski); Db.favorites = fav; Db.setFlagStr("izinSus", sus); Db.favStyleRaw = stil; Db.lat = lat; Db.lon = lon; cacheYaz(on); Db.theme = tema; Db.setFlag("tips", true); Db.setFlag("anketKapat", false); Db.setFlag("setupDone", false) } }

    /** Ana ekranı başka olan: alt menü, kaldığı bölüm, sade ekran en sağda; durum satırı hep tek satır */
    @Test fun konuk() { prepare(); val ev = Koruma.ev; try { Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true); Db.setFlagInt("konukSon", 0); Koruma.ev = false; Koruma.oner = false
            val c = Robolectric.buildActivity(MainActivity::class.java).setup(); val m = c.get(); val d = m.window.decorView; idle(900)
            fun sayfa(): Int { val sl = MainActivity::class.java.getDeclaredField("slots").apply { isAccessible = true }.get(m) as List<*>; val p = (MainActivity::class.java.getDeclaredField("pager").apply { isAccessible = true }.get(m) as Pager).page; return sl[p]!!.javaClass.getDeclaredField("kind").apply { isAccessible = true }.getInt(sl[p]) }
            assertEquals("ilk açılış", MainActivity.P_HOME, sayfa()); shot(m, "konuk_ana"); tasma(d); texts(d).let { x -> assertTrue(x, listOf("Muhasebe", "Bildirimler", "Planım", "Ayarlar").all { it in x } && "yukarı çek" !in x) }
            fun bas(ad: String) { findView(d) { it is android.widget.LinearLayout && it.isClickable && it.contentDescription?.toString() == ad }!!.performClick(); idle(700) }
            val evI = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME); val simge = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            assertTrue(MainActivity.evGorevi(evI, 1, true)); assertFalse("ana ekranken kapanmaz", MainActivity.evGorevi(evI, 1, false)); assertFalse("Ayarlar açıkken kapanmaz", MainActivity.evGorevi(evI, 2, true)); assertFalse(MainActivity.evGorevi(simge, 1, true))
            bas("Görevler"); assertEquals(MainActivity.P_TASKS, sayfa()); shot(m, "konuk_gorev"); tasma(d); bas("Kur'an"); assertEquals(MainActivity.P_KURAN, sayfa()); shot(m, "konuk_kuran"); bas("Pano"); assertEquals(MainActivity.P_PANO, sayfa()); shot(m, "konuk_pano"); run { val y = findText(d, "+ Pano")!!; val b = IntArray(2); y.getLocationOnScreen(b); assertTrue("pano görünür ${b[0]}", b[0] in 1 until d.width) }
            m.goLogical(MainActivity.P_HOME); idle(700); val sl = MainActivity::class.java.getDeclaredField("slots").apply { isAccessible = true }.get(m) as List<*>; assertEquals("en başta", MainActivity.P_HOME, sl.first()!!.javaClass.getDeclaredField("kind").apply { isAccessible = true }.getInt(sl.first())); assertTrue(texts(d).contains("hep böyle açılsın mı")); shot(m, "konuk_ev")
            val alan = { n: String -> MainActivity::class.java.getDeclaredField(n).apply { isAccessible = true } }; val tv = alan("modeTv").get(m) as android.widget.TextView
            alan("durumBas").set(m, listOf("Akıllı plan", "Odaklanma ve çalışma", "17:30'a kadar")); alan("durumAd").set(m, "Odaklanma ve çalışma"); alan("durumEk").set(m, listOf("12 bildirim", "haftalık muhasebe", "Ahiret Yolum 3/8")); MainActivity::class.java.getDeclaredMethod("durumSigdir").apply { isAccessible = true }.invoke(m); idle(200)
            assertEquals(1, tv.lineCount); assertEquals(1, tv.maxLines); assertTrue(tv.text.toString(), tv.text.contains("Odaklanma ve çalışma") && !tv.text.contains("Ahiret Yolum")); c.pause().stop().destroy()
            // dersi kendisi isterse ana ekranı başka olsa da gelir
            SetupActivity.active = false; IlkDers.bastan(); val c2 = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(1200); texts(c2.get().window.decorView).let { x -> assertTrue("gerekli ${IlkDers.gerekli()} adim ${Db.flagInt("dersAdim")} kosuyor ${Db.flag("setupRunning")} aktif ${SetupActivity.active} gun ${Db.flagStr("setupAutoDay")} $x", x.contains("Uygulamaların burada")) }; shot(c2.get(), "konuk_ders"); findText(c2.get().window.decorView, "Geç")!!.performClick(); idle(200); assertFalse(IlkDers.gerekli()); c2.pause().stop().destroy()
            val k = Robolectric.buildActivity(MainActivity::class.java, Kisayol.niyet(ctx, MainActivity.P_TASKS)).setup(); idle(900); val p2 = MainActivity::class.java.getDeclaredField("pager").apply { isAccessible = true }.get(k.get()) as Pager; val s2 = MainActivity::class.java.getDeclaredField("slots").apply { isAccessible = true }.get(k.get()) as List<*>
            assertEquals("kısayol soğuk açılışta da o bölümü açar", MainActivity.P_TASKS, s2[p2.page]!!.javaClass.getDeclaredField("kind").apply { isAccessible = true }.getInt(s2[p2.page])); k.pause().stop().destroy()
        } finally { Koruma.ev = ev; Koruma.oner = true; Db.setFlag("setupDone", false); Db.setFlagInt("konukSon", 0) } }

    /** Kutular çizilir; sade ekrandan çıkış on saniye bekletir */
    @Test fun kutular() { prepare(); val lat = Db.lat; val lon = Db.lon; try { Db.lat = 41.02; Db.lon = 28.95; val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val f = android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF5A6E82.toInt()) }; a.setContentView(f)
            var y = 30; for ((k, h) in listOf(YolWidget() to 150, GorevWidget() to 220, KuranWidget() to 90, PanoWidget() to 170)) { val v = k.ciz(ctx).apply(a, f); f.addView(v, android.widget.FrameLayout.LayoutParams(a.dp(if (k is PanoWidget) 170 else 260), a.dp(h)).apply { leftMargin = a.dp(20); topMargin = a.dp(y) }); y += h + 14; assertTrue(k.javaClass.simpleName, texts(v).isNotBlank()) }
            idle(400); shot(a, "kutular"); 
            // tam sayfa: pano kesilmez, Kur'an sayfasının bütün ayetleri görünür, görevlerde gruplar da gelir
            val yazili = Board(77L, "Ders").apply { bg = 3; strokes += Stroke(1, .01f, 255, floatArrayOf(.1f, .1f, .9f, .3f, .2f, 1.7f)) }; val al = PanoWidget.alan(yazili, 150, 150); val ic = Boards.exportArea(yazili)
            assertTrue("pano sığar $al $ic", al.left <= ic.left && al.right >= ic.right - .001f && al.top <= ic.top && al.bottom >= ic.bottom - .001f); assertEquals(1f, al.height() / al.width(), .01f)
            Quran.load(ctx); val mt = KuranWidget.metin(3, false).toString(); for (g in Quran.pageFirst(3)..Quran.pageLast(3)) assertTrue("ayet $g", mt.contains(Quran.ar[g]))
            val el = Boards.list.toList(); val ps = Db.flagStr("panoSon"); try { Boards.load(ctx); Boards.list.add(yazili); Db.setFlagStr("panoSon", "77")
                for ((n, k) in listOf("yol" to YolTam(), "gorev" to GorevTam(), "pano" to PanoTam(), "kuran" to KuranTam(), "sure" to AnaTam())) { val f2 = android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF5A6E82.toInt()) }; a.setContentView(f2); f2.addView(k.ciz(ctx).apply(a, f2), android.widget.FrameLayout.LayoutParams(a.dp(330), a.dp(560)).apply { leftMargin = a.dp(20); topMargin = a.dp(60) }); idle(300); shot(a, "sayfa_$n") }
            } finally { Boards.list.clear(); Boards.list.addAll(el); Db.setFlagStr("panoSon", ps) }
            a.setContentView(android.widget.ImageView(a).apply { setBackgroundColor(-16777216); setImageResource(R.drawable.acilis_beyaz) }); idle(200); shot(a, "acilis")
            Koruma.sec(Koruma.KAPILAR[0]); Koruma.ayar(a) {}; idle(300); val m = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!; findText(m.window!!.decorView, "Yalnız koruma")!!.let { v -> var x: View? = v; while (x != null && !x.isClickable && x.parent !is android.widget.ListView) x = x.parent as? View; val lv = generateSequence(v.parent) { it.parent }.filterIsInstance<android.widget.ListView>().firstOrNull(); if (lv != null) lv.performItemClick(x, lv.getPositionForView(v), 0) else x!!.performClick() }; idle(300)
            val e = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog; val b = e.getButton(-1); assertFalse("önce bekler", b.isEnabled); shot2(e, "ev_cik"); idle(11000); assertTrue(b.isEnabled); assertTrue(Koruma.ev); b.performClick(); idle(200); assertFalse(Koruma.ev)
        } finally { Db.lat = lat; Db.lon = lon; Koruma.sec(Koruma.KAPILAR[0]) } }

    /** Haftanın resmi, widget yazısı ve Ramazan saatleri */
    @Test fun buyume() { prepare(); val b = Paylas.ciz("3 sa 40 dk", "Geçen haftaya göre her gün bu kadar daha az telefona baktım."); File("build/ekran").mkdirs()
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); a.setContentView(android.widget.ImageView(a).apply { setImageBitmap(b) }); idle(300); shot(a, "paylas")
        val w = AnaWidget().ciz(ctx).apply(a, android.widget.FrameLayout(a)); a.setContentView(android.widget.FrameLayout(a).apply { addView(w, android.widget.FrameLayout.LayoutParams(a.dp(170), a.dp(110)).apply { leftMargin = a.dp(20); topMargin = a.dp(60) }) }); idle(300); assertTrue(texts(w).isNotBlank()); shot(a, "widget")
        Yol.init(ctx); val fix = Yol.num("hijriFix", 0); try { var n = 0; while (Yol.hijri(n).let { it.second != 8 || it.first != 1 }) n++; Yol.setNum("hijriFix", n); assertTrue(Ramazan.icinde); assertTrue("${Ramazan.kalan()}", Ramazan.kalan() in 29..30)
            val (y, k) = Ramazan.saatler(); assertTrue("yatış $y kalkış $k", k in 90..420 && y % 15 == 0 && k % 15 == 0); Yol.setNum("hijriFix", n - 1); assertFalse(Ramazan.icinde); assertTrue(Ramazan.kalan() in 30..31); Yol.setNum("hijriFix", n - 2); assertEquals(0, Ramazan.kalan()) } finally { Yol.setNum("hijriFix", fix) } }

    /** Yeni kurulum kısa; bildirimler dengeli; kalan adımlar günde bir */
    @Test fun kisaKurulum() {
        val c = Robolectric.buildActivity(SetupActivity::class.java).setup(); idle(300)
        assertTrue(Db.flag("onb4")); assertEquals(1, Koc.level())
        val n = Regex("ADIM 1 / (\\d+)").find(texts(c.get().window.decorView))!!.groupValues[1].toInt()
        assertTrue("adım sayısı $n", n in 8..11)                       // mağaza dışı kurulumda "Önce kilidi aç", telefon üreticisinin kendi pil ayarı
        shot(c.get(), "kurulum_1")
        // kullanım seçimi: yalnız içindekiler seçilince izin ve ana ekran adımları kalkar, dörtlü geri gelince döner
        fun k() = c.get().window.decorView
        fun adim() = Regex("ADIM (\\d+) / (\\d+)").find(texts(k()))!!.groupValues[2].toInt()
        findText(k(), "Bismillah, devam")!!.performClick(); idle(300); shot(c.get(), "kurulum_kapi"); tasma(k()); assertTrue(Koruma.acik && Koruma.ev)
        findText(k(), "Yalnız koruma")!!.let { (it.parent as View).performClick() }; assertTrue(Koruma.acik && !Koruma.ev)
        findText(k(), "İkisi de olmasın")!!.let { (it.parent as View).performClick() }; assertTrue(Koruma.kapali && Vicdan.tam && !Koruma.ev); findText(k(), "Devam")!!.performClick(); idle(300)
        (org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog).let { x -> shot2(x, "kapi_emin"); val y = x.getButton(-1); assertFalse(y.isEnabled); idle(11000); assertTrue(y.isEnabled); y.performClick(); idle(300) }
        assertTrue(texts(k()), texts(k()).contains("HAZIR")); shot(c.get(), "kurulum_icindekiler")
        c.get().onBack(); idle(300); findText(k(), "İkisi birden (önerilen)")?.let { (it.parent as View).performClick() } ?: Koruma.sec(Koruma.KAPILAR[0]); findText(k(), "Devam")!!.performClick(); idle(300)
        // temadan sonra görünüş ve uygulamalar: en sade hâlle başlar, seçim örnekte ve ana ekranda geçerli olur, tema değişince bozulmaz
        val stil0 = Db.favStyleRaw; val im = Db.flagInt("iconMode"); val kart = Db.flag("quoteCard", true); val tm = Db.theme
        assertTrue(texts(k()), texts(k()).contains("Ekranın nasıl görünsün?")); assertEquals(2, Look.favStyle); assertFalse(Look.icons); assertFalse(Ev.acik("soz")); shot(c.get(), "kurulum_ev0"); tasma(k())
        findText(k(), "Simgeler")!!.performClick(); idle(200); assertEquals(1, Look.favStyle); assertTrue(Look.icons); shot(c.get(), "kurulum_ev1"); temaSec(1, ilk = !EvGorunum.secildi); assertEquals(1, Look.favStyle); Db.theme = tm
        findText(k(), "Kartlar")!!.performClick(); idle(200); assertEquals(0, Look.favStyle); findText(k(), "Ayet ve söz")!!.performClick(); idle(200); assertTrue(Ev.acik("soz")); shot(c.get(), "kurulum_ev2"); tasma(k())
        findText(k(), "Devam")!!.performClick(); idle(300); assertTrue(texts(k()), texts(k()).contains("Hangi uygulamalar")); shot(c.get(), "kurulum_favs"); findText(k(), "Devam")!!.performClick(); idle(300)
        Db.favStyleRaw = stil0; Db.setFlagInt("iconMode", im); Db.setFlag("quoteCard", kart); Db.setFlag("evSecildi", false)
        assertTrue(texts(k()), texts(k()).contains("Önce bir dene") && adim() == n); shot(c.get(), "kurulum_dene"); Db.setFlag("setupDone", false)
        c.pause().stop().destroy()
        Db.setFlagStr("setupStep", "finish")
        val f = Robolectric.buildActivity(SetupActivity::class.java).setup(); idle(300); shot(f.get(), "kurulum_son")
        assertTrue(texts(f.get().window.decorView).contains("her gün bir küçük adım"))
        findText(f.get().window.decorView, "Bismillah, başlayalım")!!.performClick()
        assertTrue(f.get().isFinishing && Db.flag("setupDone") && !Db.flag("setupRunning"))
        val m = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(300)
        assertFalse("izin kutusu varken ikinci uyarı yok", texts(m.get().window.decorView).contains("Bugünün adımı")); shot(m.get(), "ana_adim")
        assertEquals("plan", IlkHafta.today(ctx)!!.id); assertEquals("plan", IlkHafta.today(ctx)!!.id)
        Db.setFlagStr("haftaGun", "dun"); assertEquals("loc", IlkHafta.today(ctx)!!.id)       // yapılmadıysa ertesi gün sıradaki
        // tek adım ekranı kurulumun kaldığı yere dokunmaz
        val o = Robolectric.buildActivity(SetupActivity::class.java, Intent().putExtra(SetupActivity.ONE, "amac")).setup(); idle(300); shot(o.get(), "adim_amac")
        findText(o.get().window.decorView, "Devam")!!.performClick(); idle()
        assertTrue(o.get().isFinishing && Db.flag("amacAsked")); assertEquals("finish", Db.flagStr("setupStep"))
    }

    /** Kurulum bitmişse baştan açılmaz: hiç verilmeyen izin sorulmaz, sonradan kapanan yalnız kendisiyle sorulur */
    @Test fun izinKapaninca() { prepare(); Db.setFlag("setupDone", true); Db.setFlag("setupRunning", true); Db.setFlagStr("setupStep", "finish"); Db.setFlag("tourSeen", true); Db.setFlag("onb4", false); Db.setFlagStr("izinVardi", ""); Db.setFlagStr("setupAutoDay", ""); SetupActivity.active = false
        fun acilan(m: MainActivity): List<String> { val sh = shadowOf(m); val l = ArrayList<String>(); while (true) { l += (sh.nextStartedActivity ?: break).component?.className ?: "" }; return l }
        val m = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(400); assertFalse("son sayfadan ana ekran tuşuyla çıkan kurulumda kalmaz", Db.flag("setupRunning"))
        assertTrue("izinler yokken bile kurulum açılmaz", SetupActivity::class.java.name !in acilan(m.get())); assertTrue(Perms.kapanan(ctx).isEmpty()); m.pause().stop().destroy()
        Db.setFlagStr("izinVardi", "home,a11y,usage"); val k = Perms.kapanan(ctx); assertTrue("$k", "a11y" in k && "notif" !in k)
        val m2 = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(600); assertTrue(SetupActivity::class.java.name !in acilan(m2.get()))
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!; val dt = texts(d.window!!.decorView); assertTrue(dt, dt.contains("Ayarların duruyor") && dt.contains("Odak servisi")); d.dismiss(); m2.pause().stop().destroy()
        val s = Robolectric.buildActivity(SetupActivity::class.java, Perms.ac(ctx, k)).setup(); idle(400); val st = texts(s.get().window.decorView); assertTrue(st, st.contains("kayıtların duruyor") && st.contains("/ ${k.size}")); shot(s.get(), "izin_kapandi"); s.pause().stop().destroy()
        Db.setFlagStr("izinHaberGun", ""); assertTrue(Perms.kapananBildir(ctx)); assertEquals(Db.today(), Db.flagStr("izinHaberGun")); Db.setFlagStr("izinVardi", ""); SetupActivity.active = false }

    @Test fun desteyeBasiliTut() {
        prepare(); val d = Kart.newDeck("Biyoloji 9")
        val c = Robolectric.buildActivity(KartActivity::class.java).setup(); idle()
        var v: View = findText(c.get().window.decorView, "Biyoloji 9")!!
        while (!v.isLongClickable) v = v.parent as View
        v.performLongClick(); idle()
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        assertTrue(texts(dlg.window!!.decorView).let { it.contains("Arşivle") && it.contains("Sil") && it.contains("Kart ekle") })
        findText(dlg.window!!.decorView, "Arşivle")!!.performClick(); idle(); assertTrue(d.archived)
        shot(c.get(), "kart_sayfa")
    }

    @Test fun haftaSirasi() {
        val ids = listOf("a", "b", "c")
        assertEquals("b", IlkHafta.pick(ids, setOf("a"), emptyMap())); assertEquals("a", IlkHafta.pick(ids, emptySet(), mapOf("a" to 1, "b" to 1, "c" to 1)))
        assertEquals("c", IlkHafta.pick(ids, setOf("a"), mapOf("b" to 1))); assertEquals(null, IlkHafta.pick(ids, setOf("a"), mapOf("b" to 2, "c" to 2)))
        Db.setFlag("setupDone", true); assertEquals("eski kullanıcı", null, IlkHafta.today(ctx))
        assertEquals("eski kullanıcının düzeyi değişmez", 2, Koc.level())
    }

    /** Bildirimlerin yeni görünümü: mesajlar önde, toplananlar raf raf; satıra dokununca açılır */
    @Test fun bildirimPano() {
        prepare(); val n = System.currentTimeMillis(); fun h(i: Int, p: String, b: String, m: String, r: String = "") = NotifService.Held("p$i", p, b, m, n - i * 240_000L, null, r)
        val setup = Db.flag("setupDone")
        try { Db.setFlag("setupDone", true); Db.setFlagStr("topluKip", ""); BildirimPano.acik.clear()
            val s = Robolectric.buildActivity(NotificationsActivity::class.java).setup().get(); idle(400); shot(s, "bildirim_soru"); tasma(s.window.decorView); assertTrue(texts(s.window.decorView).contains("Bildirimlerini toplayalım mı?"))
            Toplu.kip = "namaz"; NotifService.held.clear(); NotifService.held += listOf(h(1, "com.whatsapp", "Ahmet", "Akşam geliyor musun?"), h(2, "com.whatsapp", "Dernek Yönetim", "Mehmet: Toplantı saat sekize alındı, herkes teyit edebilir mi?"), h(3, "com.akbank.android", "Hesabına para geldi", "Bakiyen güncellendi"),
                h(4, "com.trendyol", "Sepetin seni bekliyor", "Bugüne özel", "alisveris"), h(5, "com.trendyol", "Yeni kampanya", "Kaçırma", "alisveris"), h(6, "com.pozitron.hepsiburada", "Süper fırsat", "", "alisveris"), h(7, "com.instagram.android", "ali_v", "fotoğrafını beğendi", "sosyal"), h(8, "com.google.android.youtube", "Yeni video", "Kanal", "video"), h(9, "com.google.android.youtube", "Canlı", "Kanal", "video"))
            Db.edit("com.oyun.x") { it.notif = 2 }; NotifService.held += h(10, "com.oyun.x", "Canların doldu", "", "oyun")
            val a = Robolectric.buildActivity(NotificationsActivity::class.java).setup().get(); idle(400); shot(a, "bildirim_pano"); tasma(a.window.decorView); val x = texts(a.window.decorView)
            assertTrue(x.contains("Mesajlar") && x.contains("Ahmet") && x.contains("Namazlardan sonra") && x.contains("Alışveriş") && x.contains("Susturulanlar")); assertFalse("raf kapalı gelir", x.contains("Sepetin seni bekliyor")); assertEquals(6, Toplu.bekleyenler().size)
            var v: View? = findText(a.window.decorView, "Alışveriş"); while (v != null && !v.hasOnClickListeners()) v = v.parent as? View; v!!.performClick(); idle(300); shot(a, "bildirim_pano2"); tasma(a.window.decorView); findText(a.window.decorView, "Bu rafı temizle")!!.performClick(); idle(300); assertEquals(3, Toplu.bekleyenler().size)
            val d = Robolectric.buildActivity(NotifRulesActivity::class.java).setup().get(); idle(400); shot(d, "bildirim_duzen"); tasma(d.window.decorView)
        } finally { NotifService.held.clear(); BildirimPano.acik.clear(); Db.edit("com.oyun.x") { it.notif = 0 }; Db.setFlagStr("topluKip", ""); Db.setFlagStr("topluBas", ""); Db.setFlagStr("topluAt", ""); Db.setFlag("setupDone", setup) }
    }
    @Test fun bildirimlerTekSayfa() {
        for (p in listOf("bildirim", "koc", "notif")) {
            val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, p)).setup(); idle()
            val t = texts(c.get().window.decorView); assertTrue(t.contains("Ne kadar gelsin") && t.contains("Gelen mesajlar".uppercase(java.util.Locale("tr"))))
            if (p == "bildirim") { shot(c.get(), "bildirimler"); assertTrue(!t.contains("Gece kullanımı"))
                (findText(c.get().window.decorView, "▸  Telefon kullanımı")!!.parent as View).performClick(); idle(); shot(c.get(), "bildirimler_acik")
                assertTrue(texts(c.get().window.decorView).contains("Gece kullanımı")) }
        }
        val a = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PAGE, "bildirim").putExtra(SettingsActivity.FIND, "Gece kullanımı")).setup(); idle()
        assertTrue(texts(a.get().window.decorView).contains("Gece kullanımı"))
    }

    @Test fun kalemMenusu() {
        val e = board(0, "pano_kalem")
        findText(e.view, "Kalem")!!.performClick(); idle()
        fun pop(n: String) { val v = e.popupView!!; v.measure(0, 0); v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            assertTrue("menü ekrana sığar", v.measuredWidth <= e.view.width)
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
            File("build/ekran").resolve("$n.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
        pop("menu_kalem"); findText(e.popupView!!, "Tüm renkler")!!.performClick(); idle(); pop("menu_renkler")
    }

    @Test fun yazmaAlani() {
        val e = board(0, "pano_x"); findText(e.view, "Yazma alanı: büyük yaz, küçük yerleşsin")!!.performClick(); idle(); idle()
        shot(e.view.context as Activity, "pano_yazma")
    }

    @Test fun kartEkleme() {
        prepare(); val d = Kart.newDeck("Biyoloji 9")
        val c0 = Robolectric.buildActivity(KartActivity::class.java, Intent().putExtra(KartActivity.EXTRA_DECK, d.id)).setup(); idle(); shot(c0.get(), "kart_bos")
        val i = Intent().putExtra(KartEkleActivity.EXTRA_DECK, d.id)
        val c = Robolectric.buildActivity(KartEkleActivity::class.java, i).setup(); idle()
        fun edit(v: View): android.widget.EditText? = if (v is android.widget.EditText) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { edit(v.getChildAt(it)) } else null
        edit(c.get().window.decorView)!!.setText("Kalbin yapısı"); idle(); shot(c.get(), "kart_konu")
        findText(c.get().window.decorView, "Komutu kopyala")!!.performClick(); idle()
        // ana ekrana dönüldü, sayfa kapandı: baştan açılınca aynı adımda
        c.pause().stop().destroy()
        assertEquals("Kalbin yapısı", KartTaslak.pending()!!.topic)
        val r = Robolectric.buildActivity(KartEkleActivity::class.java, Intent()).setup(); idle()
        assertTrue(findText(r.get().window.decorView, "Cevabı getir") != null)
        assertEquals("komut cevap sanılmaz", "", edit(r.get().window.decorView)!!.text.toString())
        edit(r.get().window.decorView)!!.setText("| Soru | Cevap |\n|--|--|\n| Kalp kaç odacıklıdır? | Dört |\n| Kanı akciğere hangi bölüm gönderir? | Sağ karıncık |"); idle(); shot(r.get(), "kart_cevap")
        findText(r.get().window.decorView, "2 kart ekle")!!.performClick(); idle()
        assertEquals(2, d.cards.size); assertEquals(null, KartTaslak.load()); assertTrue(r.get().isFinishing)
        c0.pause().resume(); idle(); shot(c0.get(), "kart_dolu")
    }

    @Test fun kartlar() {
        prepare()
        Kart.newDeck("5. sınıf Arapça", kind = Kart.ARAPCA)
        Kart.decks[0].cards.take(12).forEach { it.reps = 3; it.iv = 9; it.due = Kart.today() + 4 }
        Kart.answer(Kart.decks[0].cards[20], 2); Kart.answer(Kart.decks[0].cards[21], 2)
        val c = Robolectric.buildActivity(KartActivity::class.java).setup(); idle(); shot(c.get(), "kartlar")
        val d = Robolectric.buildActivity(KartActivity::class.java, Intent().putExtra(KartActivity.EXTRA_DECK, Kart.decks[0].id)).setup(); idle(); shot(d.get(), "deste")
        // uzun bir ayet önce gelsin
        val k = Kart.decks[0].cards[16]; Kart.decks[0].cards.clear(); Kart.decks[0].cards += k
        val r = Robolectric.buildActivity(KartActivity::class.java, Intent().putExtra(KartActivity.EXTRA_REVIEW, true)).setup(); idle(300); shot(r.get(), "tekrar_on")
        fun find(v: View, t: String): View? = if (v is android.widget.TextView && v.text.toString() == t) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), t) } else null
        find(r.get().window.decorView, "Cevabı göster")!!.performClick(); idle(400); idle(400)
        assertTrue(find(r.get().window.decorView, "Bildim") != null)
        shot(r.get(), "tekrar_arka")
        find(r.get().window.decorView, "Zor bildim · 1 gün")!!.performClick(); idle(400)
        assertEquals(1, k.reps); shot(r.get(), "tekrar_bitti")
    }

    /** Bilinemeyen kart aynı turda geri gelmez; tur bitince "şimdi çalış" ya da "yarına bırak" */
    @Test fun bilemedimArtArdaSormaz() {
        Db.theme = 6; Kart.resetForTest(); val d = Kart.newDeck("Hayvanlar"); (1..3).forEach { Kart.addCard(d, "soru$it", "cevap$it") }
        val a = Robolectric.buildActivity(KartActivity::class.java, Intent().putExtra(KartActivity.EXTRA_REVIEW, true)).setup().get(); idle(300)
        val v = { a.window.decorView }; val seen = ArrayList<String>()
        repeat(3) { k -> seen += (1..3).map { "soru$it" }.first { findText(v(), it) != null }
            findText(v(), "Cevabı göster")!!.performClick(); idle(400); idle(400)
            (findText(v(), if (k == 0) "Bildim" else "Bilemedim")!!.parent as View).performClick(); idle(400) }
        assertEquals("her kart bir kez", 3, seen.toSet().size)
        shot(a, "tekrar_bilemedim")
        assertTrue(findText(v(), "Yarına bırak") != null); assertEquals(0, Kart.dueCount())
        findText(v(), "Şimdi çalış · 2")!!.performClick(); idle(400)
        assertEquals(OyunActivity::class.java.name, org.robolectric.Shadows.shadowOf(a).nextStartedActivity.component!!.className)
    }

    /** Kart oyunu baştan sona: eşleştir → seç → şıksız hatırla; yalnız son adım kaydedilir */
    @Test fun kartOyunu() {
        prepare(); Kart.resetForTest(); val d = Kart.addReady("a:erkeksahabe", ctx)!!; val l = d.cards.take(7).map { d to it }
        l.forEach { Kart.answer(it.second, 0) }
        val bos = Robolectric.buildActivity(Bos::class.java).setup().get(); OyunActivity.start(bos, l); val a = Robolectric.buildActivity(OyunActivity::class.java).setup().get(); idle(300)
        val v = { a.window.decorView }; fun tag(t: String) = v().findViewWithTag<View>(t)
        shot(a, "oyun_esles")
        tag("sol0").performClick(); tag("sag1").performClick(); idle(700)                          // yanlış: ikisi de açık kalır
        for (k in 0..4) { tag("sol$k").performClick(); tag("sag$k").performClick(); if (k == 1) shot(a, "oyun_esles2") }
        idle(900)
        for (k in 0..4) { val ok = Oyun.cevap(d, l[k].second, 110); assertTrue("soru $k", findText(v(), ok) != null); if (k == 0) shot(a, "oyun_sik")
            if (k == 1) { val y = Oyun.siklar(d, l[k].second).size; assertEquals(4, y)
                val yanlis = d.cards.map { Oyun.cevap(d, it, 110) }.first { it != ok && findText(v(), it) != null }; findText(v(), yanlis)!!.performClick(); idle(1000); shot(a, "oyun_yanlis"); findText(v(), "Devam")!!.performClick() }
            else findText(v(), ok)!!.performClick(); idle(900) }
        assertEquals("ilk iki adım kaydedilmez", 0, Db.logDay(Db.today()).optInt("kartSerbest"))
        for (k in 0..4) { findText(v(), "Cevabı göster")!!.performClick(); idle(); if (k == 0) shot(a, "oyun_hatirla"); findText(v(), if (k < 3) "Bildim" else "Bilemedim")!!.performClick(); idle() }
        assertTrue(findText(v(), "3 / 5") != null); assertTrue("bugün bilinse de listede kalır", Kart.weak(l[0].second)); assertEquals(5, Db.logDay(Db.today()).optInt("kartSerbest"))
        shot(a, "oyun_bitti"); findText(v(), "Sıradaki 2 kart")!!.performClick(); idle(); assertTrue(findText(v(), "Eşleştir") != null)
        // Arapça deste
        val ar = Kart.addReady("gunluk", ctx)!!; OyunActivity.start(bos, ar.cards.take(5).map { ar to it })
        val b = Robolectric.buildActivity(OyunActivity::class.java).setup().get(); idle(300); shot(b, "oyun_arapca")
    }

    @Test fun oyunKurallari() {
        Kart.resetForTest(); val d = Kart.newDeck("P"); listOf("Hz. Mûsâ.\n\nUzun açıklama", "Hz. Mûsâ.\n\nBaşka", "Hz. Nûh.", "Hz. Hûd.").forEachIndexed { i, s -> Kart.addCard(d, "soru $i", s) }
        val l = d.cards.map { d to it }
        assertEquals("Hz. Mûsâ", Oyun.cevap(d, d.cards[0]))
        assertEquals("aynı cevap iki kez gelmez", 3, Oyun.esles(l).size); assertEquals("tek kart desteden tamamlanır", 3, Oyun.esles(l.take(1)).size)
        val s = Oyun.siklar(d, d.cards[0]); assertEquals(3, s.size); assertEquals(1, s.count { it == "Hz. Mûsâ" })
        val t = Kart.newDeck("Tek"); Kart.archive(d); assertTrue(Oyun.siklar(t, Kart.addCard(t, "a", "b")).isEmpty()); assertTrue(Oyun.esles(listOf(t to t.cards[0])).isEmpty())
        // bütün hazır kartlarda kutuya sığan, boş olmayan cevap
        for (k in Kart.READY.map { it.first }) Kart.buildReady(ctx, k).let { r -> if (k.startsWith("a:")) assertEquals(k, Regex("\\((\\d+)\\)").find(Kart.READY.first { it.first == k }.second)!!.groupValues[1].toInt(), r.cards.size); for (c in r.cards) { val x = Oyun.cevap(r, c); assertTrue("$k: ${c.f}", x.length in 1..75) } }
    }

    /** PDF tam ekran: boş kenarlar dışarıda, yazı büyür; kapanınca sayfa eski hâline döner */
    @Test fun pdfTamEkran() {
        prepare(); val b = Bitmap.createBitmap(1000, 1560, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFDF5.toInt()) }
        val p = android.graphics.Paint().apply { color = 0xFF202020.toInt(); textSize = 34f }
        Canvas(b).let { c -> for (i in 0..30) c.drawText("Yazı satırı örneği, sayfanın eni boyunca uzanır $i", 112f, 150f + i * 42, p) }
        val (k, paper) = metinKutusu(b); assertEquals(0xFFFFFDF5.toInt(), paper); assertTrue("$k", k!!.left in 60f..112f && k.top in 60f..150f && k.bottom in 1400f..1470f)
        assertEquals(null, metinKutusu(Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }).first)
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val z = ZoomView(a); a.setContentView(z); idle()
        fun sol(): Int { val o = Bitmap.createBitmap(z.width, z.height, Bitmap.Config.ARGB_8888); Canvas(o).let { it.drawColor(paper); z.draw(it) }
            return (0 until o.width).first { x -> (0 until o.height step 2).any { y -> android.graphics.Color.red(o.getPixel(x, y)) < 120 } } }
        z.setBitmap(b, k); val dar = sol(); z.setBackgroundColor(paper); z.trimOn = true; val genis = sol(); shot(a, "pdf_tam")
        assertTrue("kenar boşluğu azalır: $dar → $genis", genis < dar / 2 && genis > 0)
        z.trimOn = false; assertEquals(dar, sol())
    }

    /** Tam ekranda sayfa parmağı izler; bırakınca çevrilir ya da geri döner; ilk ve son sayfada ilerlemez */
    @Test fun pdfSayfaCevirme() {
        prepare(); val p = android.graphics.Paint().apply { color = 0xFF202020.toInt(); textSize = 40f }
        fun sayfa(n: Int) = Bitmap.createBitmap(1000, 1560, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFDF5.toInt()); val c = Canvas(this); for (i in 0..30) c.drawText("Sayfa $n · satır $i · yazı örneği böyle sürer", 100f, 150f + i * 42, p) }
        fun yap(n: Int) = sayfa(n).let { ZoomView.Yaprak(it, metinKutusu(it).first, 0xFFFFFDF5.toInt(), mutableListOf()) }
        val a = Robolectric.buildActivity(Bos::class.java).setup().get(); val z = ZoomView(a); a.setContentView(z); idle(); z.trimOn = true; val b = sayfa(5); z.setBitmap(b, metinKutusu(b).first)
        var cevrilen = 0; val hazirla = { z.sonrakiY = yap(6); z.oncekiY = yap(4); z.varSonraki = true; z.varOnceki = true }; z.onCevrildi = { cevrilen = it; hazirla() }; hazirla(); z.cevir = 1
        var t0 = 1000L; fun el(tur: Int, x: Float, dt: Long = 60) { t0 += dt; val e = android.view.MotionEvent.obtain(1000L, t0, tur, x, 600f, 0); z.onTouchEvent(e); e.recycle() }
        val w = z.width.toFloat(); fun cek(x0: Float, x1: Float) { el(0, x0); for (i in 1..6) el(2, x0 + (x1 - x0) * i / 6) }
        cek(w * .9f, w * .35f); assertTrue("parmağı izler ${z.kay}", z.kay < -w * .4f); shot(a, "pdf_kay"); el(1, w * .35f, 400); idle(600); assertEquals(1, cevrilen); assertEquals(0f, z.kay)
        cevrilen = 0; cek(w * .9f, w * .8f); el(1, w * .8f, 400); idle(600); assertEquals("az çekince döner", 0, cevrilen); assertEquals(0f, z.kay)
        cek(w * .1f, w * .7f); shot(a, "pdf_kay_geri"); el(1, w * .7f, 400); idle(600); assertEquals(-1, cevrilen)
        z.cevir = 2; cek(w * .95f, w * .5f); shot(a, "pdf_kivrik"); el(1, w * .5f, 400); idle(600); assertEquals(1, cevrilen)
        z.filter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))); z.ilerYon = 1; cevrilen = 0; cek(w * .2f, w * .7f); shot(a, "pdf_kivrik_gece"); el(1, w * .7f, 400); idle(600); assertEquals("mushafta sağa çekmek ilerletir", 1, cevrilen); z.filter = null
        z.varSonraki = false; cevrilen = 0; cek(w * .1f, w * .9f); assertTrue(Math.abs(z.kay) <= w * .11f); el(1, w * .9f, 400); idle(600); assertEquals("son sayfa", 0, cevrilen); assertTrue(z.cevirYap(-1)); idle(600); assertEquals("kenara dokunma", -1, cevrilen)
        // çubuklar
        val f = android.widget.FrameLayout(a); a.setContentView(f); (z.parent as? ViewGroup)?.removeView(z); f.addView(z); val k = PdfCubuk(a, "Hayâtü's-Sahâbe 1. Cilt", 543, false); f.addView(k.ust, android.widget.FrameLayout.LayoutParams(-1, -2, 48)); f.addView(k.alt, android.widget.FrameLayout.LayoutParams(-1, -2, 80))
        k.goster(150, 12, true); idle(300); shot(a, "pdf_cubuk"); val t = texts(f); for (s in listOf("151 / 543 · %27", "↩ s. 13", "Ayraç ✓")) assertTrue(s, t.contains(s)); var basti = false; k.ara = { basti = true }; findView(f) { it.contentDescription == "Kitapta ara" }!!.performClick(); assertTrue(basti); tasma(f)
    }

    /** Plan kapalıyken ana ekranda ve Muhasebe'de "Planı şimdi başlat" */
    @Test fun araBitirme() {
        prepare(); Vicdan.basla(Vicdan.TAM)
        val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(600); shot(m, "ara_ana")
        val tv = findText(m.window.decorView, Vicdan.kisa() + "\n" + Vicdan.BASLAT + "  ›"); assertTrue(tv != null && tv.isShown)
        tv!!.performClick(); idle(300); assertTrue("önce sorar", Vicdan.tam)
        (org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(300); assertTrue(!Vicdan.acik)
        Vicdan.basla(Vicdan.TAM); val h = Robolectric.buildActivity(MuhasebeActivity::class.java).setup().get()
        repeat(40) { if (!texts(h.window.decorView).contains(Vicdan.BASLAT)) { Thread.sleep(50); idle(100) } }
        shot(h, "ara_muhasebe"); assertTrue(texts(h.window.decorView).contains(Vicdan.BASLAT)); Vicdan.bitir()
    }

    /** Muhasebe'de Reels kutucuğu: sayı, süre, grafik */
    @Test fun reelsKutucuk() {
        prepare(); val ig = "com.instagram.android"
        repeat(40) { Db.logInc("reels"); Db.logInc("rl:$ig"); Reels.sureYaz(9_000) }; repeat(30) { Db.logInc("reelsIs"); Db.logInc("rw:$ig"); Reels.sureYaz(14_000) }
        repeat(12) { Db.logInc("reels"); Db.logInc("rl:com.google.android.youtube"); Reels.sureYaz(20_000) }
        val h = Robolectric.buildActivity(Bos::class.java).setup().get()
        val c = android.widget.LinearLayout(h).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 40, 40, 40); setBackgroundColor(Look.bg) }; h.setContentView(c)
        Gosterge.full(h, Gosterge.frame(h, c, "Reels, Shorts", null), "reels", Gosterge.compute(ctx, 1, 0), null) {}
        idle(300); shot(h, "reels_kutucuk"); val t = texts(h.window.decorView)
        assertTrue(t, t.contains("82 video") && t.contains("yaklaşık") && t.contains("İş için") && t.contains("Video başına")); assertTrue("reels" !in MuhasebeActivity.defHidden())
    }

    /** Ana ekran düzeni: araç kısayolu, sıradaki görev, iki tarih; düzenleme sayfası; gece kapısı; Muhasebe gece kutucuğu */
    @Test fun anaEkranVeGece() {
        prepare(); val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        fun e(ad: String, p: String) = AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
        val l = listOf(e("WhatsApp", "com.whatsapp"), e("Instagram", "com.instagram.android"), e("Chrome", "com.android.chrome")); alan.set(Apps, l)
        try {
            Db.featTasks = true; Goals.load(ctx); Goals.groups.first().tasks += GoalTask(9, "Veli toplantısı afişini gönder", day = Db.today(), at = System.currentTimeMillis() + 3_600_000L)
            Db.favorites = listOf(l[0].key, "tool:kitap", "tool:kart", "tool:kuran")
            val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(800)
            run { var h: View = findText(m.window.decorView, "Veli toplantısı afişini gönder")!!; while (h.parent.let { it is ViewGroup && it.parent !is Pager }) h = h.parent as View
                val bm = Bitmap.createBitmap(h.width.coerceAtLeast(1), h.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); val cv = Canvas(bm); cv.drawColor(Look.bg); h.draw(cv)
                File("build/ekran/ev_ana.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
            val t = texts(m.window.decorView)
            assertTrue(t, t.contains("Veli toplantısı") && t.contains("Kitap") && t.contains(Ev.hicri()))
            // yerinde düzenleme: aç, araçları kart yap, sürükle, geri bas
            fun izg(v: View): List<Izgara> = (if (v is Izgara) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { izg(g.getChildAt(it)) } } ?: emptyList())
            Db.favorites = l.map { it.key } + listOf("tool:kitap", "tool:kart", "tool:kuran", "tool:gorev")
            val ap = MainActivity::class.java.getDeclaredField("apps").apply { isAccessible = true }; alan.set(Apps, l); ap.set(m, l); val pg = MainActivity::class.java.getDeclaredField("pager").apply { isAccessible = true }.get(m) as Pager
            m.goLogical(MainActivity.P_HOME); idle(600); pg.scrollTo(pg.page * pg.width, 0); idle(100)
            fun dok(a: Int, x: Float, y: Float) { val e = android.view.MotionEvent.obtain(0, 0, a, x, y, 0); m.dispatchTouchEvent(e); e.recycle() }
            // gerçek dokunuş: uygulamalar ile araçlar arasındaki boşluğa basılı tut
            fun yer(t: String) = IntArray(2).also { findText(m.window.decorView, t)!!.getLocationOnScreen(it) }
            val bx = pg.width / 2f; val by = (yer("Veli toplantısı afişini gönder")[1] + yer("Kitap")[1]) / 2f
            dok(0, bx, by); idle(200); dok(2, bx, by - 200); idle(600); dok(3, bx, by - 200); assertTrue("kaydırma düzenleme açmaz", findText(m.window.decorView, "Bitti") == null)
            dok(0, bx, by); idle(700); dok(1, bx, by); idle(300); fun altta(v: View): String { val p = IntArray(2); v.getLocationOnScreen(p); return if (v.visibility != View.VISIBLE || bx < p[0] || bx >= p[0] + v.width || by < p[1] || by >= p[1] + v.height) "" else "${v.javaClass.simpleName}(${v.isClickable},${v.isLongClickable}) " + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).joinToString("") { altta(g.getChildAt(it)) } } ?: "") }
            assertTrue("boş yere basılı tutunca açılır x=$bx y=$by sayfa=${pg.page} kay=${pg.scrollX} odak=${m.hasWindowFocus()} ${altta(m.window.decorView)}", findText(m.window.decorView, "Bitti") != null)
            shot(m, "ev_duzen"); val dz = findText(m.window.decorView, "Bitti")!!.let { var p: View = it; while (p !is Duzen) p = p.parent as View; p }
            val ar = izg(dz).last(); assertEquals("tool:kitap", ar.getChildAt(0).tag)
            fun ev(a: Int, x: Float, y: Float) { val e = android.view.MotionEvent.obtain(0, 0, a, x, y, 0); m.dispatchTouchEvent(e); e.recycle() }
            val p0 = IntArray(2); ar.getChildAt(0).getLocationOnScreen(p0); val p2 = IntArray(2); ar.getChildAt(2).getLocationOnScreen(p2); val o = ar.getChildAt(0).width / 3f
            ev(0, p0[0] + o, p0[1] + o); idle(200); ev(2, p2[0] + o, p2[1] + o); idle(50); shot(m, "ev_surukle"); ev(1, p2[0] + o, p2[1] + o); idle(400)
            assertEquals(listOf("tool:kart", "tool:kuran", "tool:kitap", "tool:gorev"), Ev.secili()); assertEquals(l.map { it.key }, Ev.uygulamalar())
            findText(m.window.decorView, "Görünüm: Şerit")!!.performClick(); idle(100); assertEquals(1, Ev.stil); shot(m, "ev_duzen2")
            m.onBack(); idle(600); fun anaCiz(ad: String) { var h: View = findText(m.window.decorView, "Veli toplantısı afişini gönder")!!; while (h.parent.let { it is ViewGroup && it.parent !is Pager }) h = h.parent as View
                val bm = Bitmap.createBitmap(h.width.coerceAtLeast(1), h.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); val cv = Canvas(bm); cv.drawColor(Look.bg); h.draw(cv); File("build/ekran/$ad.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
            anaCiz("ev_kart"); Ev.stil = 0; m.duzenAc(); idle(100); m.onBack(); idle(500); anaCiz("ev_serit")
            Db.setFlagStr("smartPlan", "{\"stage\":1}"); val id = (0..5000).first { Smart.isPlanMode(it) }; Db.modes.removeAll { it.id == id }; Db.modes += Mode(id, "Uyku").apply { dnd = true; mute = true; block.addAll(listOf("com.instagram.android", "com.android.chrome")) }
            Db.schedule.clear(); for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, id); Medya.ac(20, setOf("com.instagram.android"))
            val ig = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.instagram.android", null, false, true)).setup().get(); idle(300); shot(ig, "gece_medya"); assertTrue(texts(ig.window.decorView).let { it.contains("İş · 15 dk") && it.contains("gündüz bitir") && !it.contains("nefes") })
            val ch = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, "com.android.chrome", null, false)).setup().get(); idle(300); shot(ch, "gece_tarayici"); assertTrue(texts(ch.window.decorView).contains("Aç · 10 dk"))
            Smart.profile = Smart.Profile().apply { needed.addAll(listOf("com.google.android.youtube", "com.anthropic.claude")) }
            fun kapi(p: String, ad: String): String { val g = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, p, null, false)).setup().get(); idle(300); shot(g, ad); return texts(g.window.decorView) }
            assertTrue(kapi("com.google.android.youtube", "gece_youtube").let { it.contains("Yalnız iş ya da ders") && !it.contains("Reels") && it.contains("İş · 15 dk") })
            assertTrue(kapi("com.anthropic.claude", "gece_yz").let { it.contains("30 dk daha rahat") && it.contains("Aç · 15 dk") && !it.contains("Ne için") })
            repeat(3) { Gece.gir("com.instagram.android") }
            val h = Robolectric.buildActivity(Bos::class.java).setup().get(); val c = android.widget.LinearLayout(h).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 40, 40, 40); setBackgroundColor(Look.bg) }; h.setContentView(c)
            Gosterge.full(h, Gosterge.frame(h, c, "Uyku saatinde", null), "gece", Gosterge.compute(ctx, 1, 0), null) {}; idle(300); shot(h, "gece_kutucuk"); assertTrue(texts(h.window.decorView).contains("1 gece · 3 giriş"))
        } finally { alan.set(Apps, old) }
    }

    /** Mola Muhasebe'de açıkta durmaz; konuşmada seçenekler yetmeyince önerilir */
    @Test fun molaKonusmaIcinde() {
        prepare(); Db.setFlagStr("smartPlan", "{\"stage\":1}"); Db.setFlagStr("konusAt", "${System.currentTimeMillis()}"); Konusma.step = 0
        val h = Robolectric.buildActivity(Bos::class.java).setup().get(); val c = android.widget.LinearLayout(h).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 40, 40, 40); setBackgroundColor(Look.bg) }; h.setContentView(c)
        val d = Gosterge.compute(ctx, 1, 0); fun ciz() { c.removeAllViews(); Konusma.draw(h, c, d, null, { ciz() }) {} }; ciz()
        fun bas(t: String) { findText(c, t)!!.performClick(); idle(50) }
        assertTrue(!texts(c).contains("Mola")); bas("Zorlanıyorum"); assertTrue(!texts(c).contains("Mola")); bas("Çok sıkılıyorum"); assertTrue(!texts(c).contains("Mola")); bas("Hiçbiri iyi gelmiyor")
        assertTrue(texts(c).contains("Mola ver")); shot(h, "mola_konusma"); bas("Yetmez, silesim geliyor"); assertTrue(texts(c).contains("Silesin mi geliyor?")); Konusma.step = 0
        val m = Robolectric.buildActivity(MuhasebeActivity::class.java).setup().get(); idle(800); assertTrue(!texts(m.window.decorView).contains("Mola ver"))
    }

    @Test fun medyaciModlarda() {
        prepare(); Db.setFlagStr("smartPlan", "{\"stage\":1}"); val m = Robolectric.buildActivity(ModesActivity::class.java).setup().get(); idle(200)
        assertTrue(texts(m.window.decorView).contains("Ben Medyacıyım")); Medya.ac(20, setOf("com.instagram.android")); assertTrue(Medya.durum().contains("Reels bugün 0 / 20 dk"))
        var v: View = findText(m.window.decorView, "Ben Medyacıyım")!!; while (v !is android.widget.ScrollView && v.parent is View) v = v.parent as View; v.scrollTo(0, 100_000); idle(50); shot(m, "modlar")
    }

    /** İngilizce: çevirisi biten ekranlarda Türkçe metin kalmaz; Arapça durur */
    /** İngilizcede bütün ekranlar açılır; ekranda kalan Türkçe metin listelenir (en_kalan.txt) */
    @Test fun ingilizceTumEkranlar() {
        prepare(); val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        fun e(ad: String, p: String) = AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
        val l = listOf(e("WhatsApp", "com.whatsapp"), e("Instagram", "com.instagram.android"), e("Chrome", "com.android.chrome"), e("YouTube", "com.google.android.youtube"), e("ChatGPT", "com.openai.chatgpt")); alan.set(Apps, l)
        val kalan = LinkedHashSet<String>(); val hata = ArrayList<String>()
        val trHarf = Regex("[çğışÇĞİŞ]"); val trSoz = Regex("\\b(bir|ve|ile|için|bu|gün|yok|var|dk|sa|kez|namaz|hadis|ayet|olsun|saat)\\b", RegexOption.IGNORE_CASE)
        fun gez(v: View, ad: String) { fun bak(t: CharSequence?) { val x = t?.toString() ?: return; for (r in x.replace("'ve", "").lines()) if (r.none { it in '\u0600'..'\u06FF' } && (trHarf.containsMatchIn(r) || trSoz.containsMatchIn(r))) kalan += "$ad: ${r.take(160)}" }
            if (v is android.widget.TextView) { bak(v.text); bak(v.hint) }; bak(v.contentDescription); if (v is ViewGroup) for (i in 0 until v.childCount) gez(v.getChildAt(i), ad) }
        var son: org.robolectric.android.controller.ActivityController<*>? = null
        fun <T : Activity> ac(c: Class<T>, ad: String, cek: Boolean = false, i: Intent = Intent()): T? = try { son?.let { runCatching { it.pause().stop().destroy() } }; val h = Robolectric.buildActivity(c, i).setup(); son = h; val a = h.get(); idle(400); if (a is MainActivity && i.hasExtra(MainActivity.EXTRA_PAGE)) { a.goLogical(i.getIntExtra(MainActivity.EXTRA_PAGE, 0)); idle(900) } else if (cek) idle(1500); gez(a.window.decorView, ad); if (cek) shot(a, "en_$ad"); a } catch (x: Throwable) { hata += "$ad: $x"; null }
        try {
            Dil.secim = "en"; Dil.izle = true; Dil.eksik.clear(); Db.featYol = true; Yol.setText("duaDefter", "")
            val m = ac(MainActivity::class.java, "ana", true)
            for ((k, ad) in listOf("yol", "gorev", "ana2", "bugun", "pano", "kuran", "oku", "kart").withIndex()) { m!!.goLogical(k); idle(if (k == 0) 9000 else 1200); gez(m.window.decorView, "s_$ad"); if (ad != "ana2") shot(m, "en_s_$ad") }
            for (p in listOf("", "sorun", "setup", "gate", "bildirim", "limits", "cats", "prayer", "yol", "look", "content", "genc", "security", "backup", "privacy", "ogren", "tarayici", "medyaci", "mola", "ev")) ac(SettingsActivity::class.java, "ayar_" + p.ifEmpty { "ana" }, p in listOf("", "sorun", "gate", "prayer", "look", "backup", "yol"), Intent().putExtra(SettingsActivity.PAGE, p))
            ac(SettingsActivity::class.java, "ayar_bul")?.let { a -> fun et(v: View): android.widget.EditText? = v as? android.widget.EditText ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { et(g.getChildAt(it)) } }
                et(a.window.decorView)?.setText("short video"); idle(300); gez(a.window.decorView, "ayar_bul"); shot(a, "en_ayar_bul"); assertTrue(texts(a.window.decorView).contains("hort video")) }
            for (p in listOf("otur", "dua", "dinle", "dusun", "yaz", "defter", "niyet", "diger", "bugun", "gunsonu")) ac(HuzurActivity::class.java, "avlu_$p", p in listOf("otur", "dua", "diger", "bugun", "gunsonu"), Intent().putExtra(HuzurActivity.M, p))
            for (h in Huzur.HAL.indices) ac(HuzurActivity::class.java, "hal_$h", h == 0, Intent().putExtra(HuzurActivity.M, "hal").putExtra(HuzurActivity.K, Huzur.HAL[h].k))
            for (t in listOf("sunnet", "defter", "zaman", "benna")) ac(IcerikActivity::class.java, "icerik_$t", t == "benna", Intent().putExtra(IcerikActivity.TOPIC, t))
            for (t in 0..5) { Db.setFlagInt("ic_dua2", t); ac(IcerikActivity::class.java, "dua_$t", t == 0, Intent().putExtra(IcerikActivity.TOPIC, "dua")) }; Db.setFlagInt("ic_dua2", 0)
            for ((c, ad) in listOf(KartActivity::class.java to "kart", KartEkleActivity::class.java to "kartekle", DuaYazActivity::class.java to "duayaz", PlanYazActivity::class.java to "planyaz", HedefActivity::class.java to "hedef", ListeActivity::class.java to "liste",
                MuhasebeActivity::class.java to "muhasebe", ModesActivity::class.java to "modlar", ScheduleActivity::class.java to "program", SmartActivity::class.java to "akilli", SetupActivity::class.java to "kurulum", OnbActivity::class.java to "onb", EzberActivity::class.java to "ezber",
                DeneActivity::class.java to "dene", AnlatimActivity::class.java to "anlatim", FavActivity::class.java to "favori", RaporActivity::class.java to "rapor", StoryActivity::class.java to "hikaye", AhiretActivity::class.java to "ahiret", UsageActivity::class.java to "kullanim",
                NotificationsActivity::class.java to "bildirimler", WeekActivity::class.java to "hafta", YeniActivity::class.java to "yeni", VeliActivity::class.java to "veli", KayitActivity::class.java to "kayit", FikirActivity::class.java to "fikir", SohbetActivity::class.java to "sohbet",
                NotifRulesActivity::class.java to "bildirimkural", LockActivity::class.java to "kilit")) ac(c, ad, true)
            for (k in Liste.ALL) ac(ListeActivity::class.java, "liste_$k", false, Intent().putExtra(ListeActivity.EXTRA_KIND, k))
            for (k in Anlatim.KONULAR) { val a = ac(AnlatimActivity::class.java, "anlat_${k.id}", k.id == "pano", Intent().putExtra(AnlatimActivity.KONU, k.id)) ?: continue
                repeat(k.kareler.size - 1) { findText(a.window.decorView, "Next")?.performClick(); idle(40); gez(a.window.decorView, "anlat_${k.id}") } }
            // kurulum ve akıllı planlama adımları
            for ((c, ad, alanAd) in listOf(Triple(SetupActivity::class.java, "kurulum", "steps"), Triple(SmartActivity::class.java, "akilli", "pages"))) { val a = ac(c as Class<out Activity>, ad + "_a") ?: continue
                val n = runCatching { ((c.getDeclaredField(alanAd).apply { isAccessible = true }.get(a)) as Collection<*>).size }.getOrDefault(0); val ix = c.getDeclaredField("idx").apply { isAccessible = true }; val r = c.getDeclaredMethod("render").apply { isAccessible = true }
                for (i in 0 until n) runCatching { ix.setInt(a, i); r.invoke(a); idle(300); gez(a.window.decorView, "$ad$i"); if (i % 4 == 1 || i == 4) shot(a, "en_$ad$i") } }
            // hazır desteler, komutlar
            for ((k, _) in Kart.READY) { val d = Kart.buildReady(ctx, k); for (c in d.cards) for (t in listOf(c.f, c.b, c.src, c.okunus) + c.words.map { it.second }) Dil.t(t).let { x -> x.lines().forEach { r -> if (r.none { it in '\u0600'..'\u06FF' } && trHarf.containsMatchIn(r)) kalan += "deste $k: $r" } } }
            val komut = listOf(Kart.prompt(Kart.GENEL, "photosynthesis", 20, 3), Kart.prompt(Kart.HADIS, "patience", 10), Kart.prompt(Kart.ARAPCA, "greetings", 10, 0, listOf("a", "b"))) + Liste.ALL.map { Liste.prompt(it, "patience", 12) } + Dua.prompt("my exam", setOf(0, 2), 1) + Hedef.komut()
            File("build/ekran").mkdirs(); File("build/ekran/en_komut.txt").writeText(komut.joinToString("\n====\n").lines().joinToString("\n") { "EN-KOMUT $it" })
            assertTrue(hata.joinToString("\n"), hata.isEmpty())
            File("build/ekran/en_kalan.txt").writeText((hata.map { "EN-HATA $it" } + kalan.map { "EN-KALAN $it" }).joinToString("\n") + "\n" + Dil.eksik.joinToString("\n") { "EN-EKSIK " + it.replace("\n", "\\n").take(200) })
        } finally { alan.set(Apps, old); Dil.secim = "tr"; Dil.izle = false; Dil.eksik.clear() }
    }

    @Test fun ingilizceEkranlar() {
        prepare(); val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        fun e(ad: String, p: String) = AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
        val l = listOf(e("WhatsApp", "com.whatsapp"), e("Instagram", "com.instagram.android"), e("Chrome", "com.android.chrome"), e("YouTube", "com.google.android.youtube")); alan.set(Apps, l)
        val tr = Regex("[çğışÇĞİŞ]")
        try {
            Dil.secim = "en"; Dil.izle = true; Dil.eksik.clear()
            fun kapi(p: String, ad: String, i: android.content.Intent = GateActivity.friction(ctx, p, null, false)): String { val g = Robolectric.buildActivity(GateActivity::class.java, i).setup().get(); idle(300); shot(g, ad); return texts(g.window.decorView) }
            val k = kapi("com.instagram.android", "en_bekleme"); assertTrue(k, k.contains("breathe in"))
            Db.setFlagStr("smartPlan", "{\"stage\":1}"); val id = (0..5000).first { Smart.isPlanMode(it) }; Db.modes.removeAll { it.id == id }; Db.modes += Mode(id, "Uyku").apply { dnd = true; mute = true; block.addAll(l.map { it.pkg }) }
            Db.schedule.clear(); for (g in 0..6) Db.schedule += Slot(1 shl g, 0, 1439, id); Smart.profile = Smart.Profile().apply { needed.add("com.google.android.youtube") }
            for ((p, ad) in listOf("com.android.chrome" to "en_gece_tarayici", "com.google.android.youtube" to "en_gece_youtube")) kapi(p, ad).let { assertTrue(it, it.contains("sleep time") && it.contains("Cancel") && !tr.containsMatchIn(it)) }
            Db.schedule.clear(); Db.favorites = listOf(l[0].key, l[1].key, "tool:kitap", "tool:kart", "tool:kuran")
            val m = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(800); val ap = MainActivity::class.java.getDeclaredField("apps").apply { isAccessible = true }; ap.set(m, l); m.duzenAc(); idle(300); shot(m, "en_duzen")
            val d = texts(m.window.decorView); assertTrue(d, d.contains("Drag to arrange") && d.contains("Flashcards")); m.onBack(); idle(300)
            shot(Robolectric.buildActivity(SettingsActivity::class.java).setup().get().also { idle(300) }, "en_ayarlar")
            File("build/ekran/en_eksik.txt").writeText(Dil.eksik.joinToString("\n") { "EN-EKSIK " + it.replace("\n", "\\n") })
        } finally { alan.set(Apps, old); Dil.secim = "tr"; Dil.izle = false; Dil.eksik.clear() }
    }

    @Test fun yeniliklerVeAnket() {
        prepare(); val y = Robolectric.buildActivity(YeniActivity::class.java).setup().get(); idle(300); shot(y, "yeni_not")
        findText(y.window.decorView, "○  Bazen atlıyor")!!.performClick(); assertEquals(1, YeniActivity.cevap("kural"))
        val sc = findText(y.window.decorView, "WhatsApp ile gönder")!!; var p: View = sc; while (p !is android.widget.ScrollView) p = p.parent as View
        p.scrollTo(0, 100_000); idle(100); shot(y, "yeni_anket2"); p.scrollTo(0, (p as ViewGroup).getChildAt(0).height / 2 - 200); shot(y, "yeni_anket")
        val sh = shadowOf(y); while (sh.nextStartedActivity != null) {}; sc.performClick()
        val i = sh.nextStartedActivity; assertTrue(i.dataString!!, i.dataString!!.startsWith("https://wa.me/") && android.net.Uri.decode(i.dataString).contains("Bazen atlıyor")); assertTrue(Db.flag("anketGitti"))
        findText(y.window.decorView, "E-posta ile gönder")!!.performClick(); assertEquals(Intent.ACTION_SENDTO, sh.nextStartedActivity.action)
    }

    @Test fun tarayiciEkrani() {
        prepare(); val x = "com.mi.globalbrowser"; val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }
        fun e(ad: String, p: String) = AppEntry(ad, p, android.content.ComponentName(p, "x"), android.os.Process.myUserHandle(), false, 0L)
        alan.set(Apps, listOf(e("Chrome", "com.android.chrome"), e("Firefox", "org.mozilla.firefox"), e("Mi Browser", x)))
        Oturum.browserSet = setOf(x); Oturum.browserFor = Apps.cache
        try {
            val a = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, x, null, false)).setup().get(); idle(300); shot(a, "tarayici_bilinmeyen")
            assertTrue(texts(a.window.decorView).let { it.contains("Firefox") && it.contains("en çok 5 dk") })
            findText(a.window.decorView, "Firefox")!!.performClick(); idle(); assertEquals("org.mozilla.firefox", Tarayici.tercih())
        } finally { alan.set(Apps, old); Oturum.browserSet = null; Oturum.browserFor = null }
    }

    /** Plan yokken bekleme ekranları, ayar araması, plan sorusu */
    @Test fun plansizEkran() {
        prepare(); val ig = "com.instagram.android"
        val a = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, ig, null, false)).setup().get(); idle(300); shot(a, "plansiz_bekleme")
        assertTrue(texts(a.window.decorView).contains("Planın yok, 10 saniye bekletiyorum"))
        assertTrue("en çok 10 sn", GateActivity::class.java.getDeclaredField("left").apply { isAccessible = true }.getInt(a) in 0..10)
        Db.setFlag("hub_kural", true); val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); idle(300); shot(s, "ayarlar_plansiz")
        fun et(v: View): android.widget.EditText? = if (v is android.widget.EditText) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { et(v.getChildAt(it)) } else null
        et(s.window.decorView)!!.setText("medyacı"); idle(300); assertTrue(findText(s.window.decorView, "Ben Medyacıyım") != null)
        et(s.window.decorView)!!.setText("mola"); idle(300); shot(s, "arama_mola"); assertTrue(findText(s.window.decorView, "Mola ver") != null)
        // kurulum sorusunda medyacı ve Reels hakkı
        val old = Apps.cache; val alan = Apps::class.java.getDeclaredField("cache").apply { isAccessible = true }; Db.setFlag("planTanitim", true)
        val p = Robolectric.buildActivity(SmartActivity::class.java).setup().get(); idle(300)
        alan.set(Apps, listOf(AppEntry("Instagram", ig, android.content.ComponentName(ig, "x"), android.os.Process.myUserHandle(), false, 0L)))
        try {
            val git = p.javaClass.getDeclaredMethod("go", Int::class.javaPrimitiveType).apply { isAccessible = true }
            git.invoke(p, 2); idle(300); assertTrue(texts(p.window.decorView).contains("Ben Medyacıyım")); assertTrue(!Medya.on)
            Medya.ac(20, Medya.ilk()); git.invoke(p, 2); idle(300); assertTrue(texts(p.window.decorView).contains("İşini hangisinde yapıyorsun?"))
            fun sv(v: View): android.widget.ScrollView? = if (v is android.widget.ScrollView) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { sv(v.getChildAt(it)) } else null
            sv(p.window.decorView)!!.let { it.scrollTo(0, 100000) }; idle(300); shot(p, "plan_medyaci")
            val mg = Robolectric.buildActivity(GateActivity::class.java, GateActivity.friction(ctx, ig, null, false)).setup().get(); idle(300); shot(mg, "medya_giris")
            assertTrue(texts(mg.window.decorView).let { it.contains("İş · içerik") && it.contains("Boş vakit") && it.contains("20 dk kaldı") && !it.contains("nefes") }); Medya.on = false
        } finally { alan.set(Apps, old) }
        Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true); Plansiz.sor(s); idle(300)
        val dl = org.robolectric.shadows.ShadowDialog.getLatestDialog(); assertTrue(dl != null && dl.isShowing); assertEquals(Db.today(), Db.flagStr("planSorGun"))
    }

    @Test fun favoriler() {
        prepare()
        Favs.addBook("İlim, amel edilmedikçe sahibine yüktür.", "/x/a.epub", "İhyâ", "Bölüm 3", 2)
        Favs.addText("hadis", "Kişi sevdiğiyle beraberdir.", "Buhârî, Edeb 96")
        val c = Robolectric.buildActivity(FavActivity::class.java).setup(); idle(); shot(c.get(), "favoriler")
    }
}
