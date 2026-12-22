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
    }

    private fun prepare() {
        Db.theme = 6
        Kart.resetForTest(); Kart.addReady("arapca")
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", "/x/a.epub").put("t", "epub").put("n", "İhyâ").put("at", 1)).toString())
    }

    private fun gate(name: String) {
        prepare()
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

    private fun findText(v: View, t: String): View? = if (v is android.widget.TextView && v.text.toString() == t) v else if (v.contentDescription == t) v
        else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { findText(v.getChildAt(it), t) } else null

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

    @Test fun favoriler() {
        prepare()
        Favs.addBook("İlim, amel edilmedikçe sahibine yüktür.", "/x/a.epub", "İhyâ", "Bölüm 3", 2)
        Favs.addText("hadis", "Kişi sevdiğiyle beraberdir.", "Buhârî, Edeb 96")
        val c = Robolectric.buildActivity(FavActivity::class.java).setup(); idle(); shot(c.get(), "favoriler")
    }
}
