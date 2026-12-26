package com.humam.sade

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Pano: düz çizgi silinir, çizgilerle çevrili alan boyanır, şekil basılı tutup taşınır. Gerçek dokunuşlarla. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h790dp-440dpi")
class SekilTest : DbTestBase() {
    private fun line(x0: Float, y0: Float, x1: Float, y1: Float) = Stroke(1, 0.008f, 255, BoardView.shapePoints(BoardView.LINE, x0, y0, x1, y1))
    private fun shape(k: Int, x0: Float, y0: Float, x1: Float, y1: Float) = Stroke(1, 0.008f, 255, BoardView.shapePoints(k, x0, y0, x1, y1))
    /** Ayrı dört çizgi; köşelerde küçük boşluklar */
    private fun box(gap: Float = 0.015f) = listOf(line(0.2f, 0.2f, 0.7f, 0.2f), line(0.7f, 0.2f + gap, 0.7f, 0.6f), line(0.7f - gap, 0.6f, 0.2f, 0.6f), line(0.2f, 0.6f - gap, 0.2f, 0.2f))

    private fun view(b: Board): BoardView {
        Boards.load(ctx)
        val a = Robolectric.buildActivity(EkranTest.Bos::class.java).setup().get()
        val v = BoardView(a, b); a.setContentView(v); shadowOf(Looper.getMainLooper()).idle()
        return v
    }
    private fun ev(v: BoardView, act: Int, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis(); val e = MotionEvent.obtain(t, t, act, x * v.width, y * v.width, 0); v.onTouchEvent(e); e.recycle()
    }
    private fun bekle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun tap(v: BoardView, x: Float, y: Float) {
        ev(v, MotionEvent.ACTION_DOWN, x, y); ev(v, MotionEvent.ACTION_UP, x, y); bekle(10)
        repeat(300) { if (!v.fillBusy) return; Thread.sleep(10); bekle(1) }   // boya arka planda hesaplanır
    }
    private fun drag(v: BoardView, x0: Float, y0: Float, x1: Float, y1: Float, hold: Long = 0) {
        ev(v, MotionEvent.ACTION_DOWN, x0, y0); if (hold > 0) bekle(hold)
        for (i in 1..5) ev(v, MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 5, y0 + (y1 - y0) * i / 5)
        ev(v, MotionEvent.ACTION_UP, x1, y1); bekle(10)
    }
    private fun shot(v: View, name: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        val k = Bitmap.createScaledBitmap(b, 540, 540 * b.height / b.width, true)
        File("build/ekran").apply { mkdirs() }.resolve("$name.jpg").outputStream().use { k.compress(Bitmap.CompressFormat.JPEG, 78, it) }
    }

    @Test fun ezberBandi() {
        val b = Board(1, "t"); b.strokes += line(0.2f, 0.4f, 0.6f, 0.4f); val v = view(b); v.mode = BoardView.BANT
        drag(v, 0.15f, 0.4f, 0.65f, 0.41f); val it = b.items.single(); assertEquals("bant", it.type); assertTrue("yazıyı örter", it.y < 0.39f && it.y + it.h > 0.42f)
        fun renk() = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).let { x -> v.draw(Canvas(x)); x.getPixel((v.width * .5f).toInt(), (v.width * .4f).toInt()) }
        val kapali = renk(); assertTrue("çizgi bandın altında", kapali != Boards.penColor(1)); tap(v, 0.4f, 0.4f); assertTrue(Bant.acik(it)); assertTrue(renk() != kapali); tap(v, 0.4f, 0.4f); assertFalse(Bant.acik(it))
        v.mode = BoardView.MOVE; drag(v, 0.4f, 0.4f, 0.4f, 0.6f); assertTrue("bant taşınır, altındaki kalır", it.y > 0.5f && b.strokes.single().pts[1] < 0.41f); assertFalse(Bant.acik(it)); bekle(600)
        v.locked = true; val y = it.y + it.h / 2; tap(v, 0.4f, y); assertTrue("kilitliyken de açılır", Bant.acik(it)); tap(v, 0.4f, y); assertFalse(Bant.acik(it))
        Bant.hepsi(b, true); assertTrue(Bant.acik(it))
    }
    private fun cok(v: BoardView, act: Int, t0: Long, t: Long, tur: Int, vararg p: Float) {
        val n = p.size / 2; val pr = Array(n) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = tur } }; val pc = Array(n) { i -> MotionEvent.PointerCoords().apply { x = p[2 * i] * v.width; y = p[2 * i + 1] * v.width; pressure = 1f; size = 1f } }
        val e = MotionEvent.obtain(t0, t, act, n, pr, pc, 0, 0, 1f, 1f, 0, 0, 0, 0); v.onTouchEvent(e); e.recycle()
    }
    @Test fun avucVeKalem() {
        val b = Board(1, "t"); val v = view(b); v.mode = BoardView.PEN; Db.setFlagInt("kalemKip", 0); val P = MotionEvent.TOOL_TYPE_FINGER; val K = MotionEvent.TOOL_TYPE_STYLUS; val down2 = MotionEvent.ACTION_POINTER_DOWN or (1 shl 8); val up2 = MotionEvent.ACTION_POINTER_UP or (1 shl 8)
        // parmakla yazarken avuç değer: çizgi kesilmez, avuç iz bırakmaz
        cok(v, 0, 1000, 1000, P, .1f, .3f); for (i in 1..6) cok(v, 2, 1000, 1000L + i * 60, P, .1f + i * .04f, .3f); cok(v, down2, 1000, 1400, P, .36f, .3f, .8f, .9f); cok(v, 2, 1000, 1450, P, .45f, .3f, .8f, .9f); cok(v, up2, 1000, 1500, P, .45f, .3f, .8f, .9f); cok(v, 2, 1000, 1550, P, .5f, .3f); cok(v, 1, 1000, 1600, P, .5f, .3f); bekle(10)
        val s = b.strokes.single(); assertTrue("${s.box}", s.box.right > .48f && s.box.bottom < .4f); assertEquals(1f, v.zoomNow)
        // kısa sürede iki parmak: eskisi gibi yakınlaştırma
        cok(v, 0, 3000, 3000, P, .4f, .4f); cok(v, down2, 3000, 3030, P, .4f, .4f, .6f, .6f); cok(v, up2, 3000, 3060, P, .4f, .4f, .6f, .6f); cok(v, 1, 3000, 3080, P, .4f, .4f); assertEquals(1, b.strokes.size)
        // kalem görülünce: kalem yazar, parmak yazmaz
        var haber = 0; v.onKalem = { haber++ }; cok(v, 0, 5000, 5000, K, .1f, .6f); cok(v, 2, 5000, 5040, K, .3f, .6f); cok(v, 1, 5000, 5080, K, .3f, .6f); assertEquals(1, haber); assertEquals(1, BoardView.kalemKip); assertEquals(2, b.strokes.size + b.items.size)
        for (t in listOf(5200L, 9000L)) { cok(v, 0, t, t, P, .2f, .7f); cok(v, 2, t, t + 50, P, .5f, .7f); cok(v, 1, t, t + 90, P, .5f, .7f) }; assertEquals(2, b.strokes.size + b.items.size)
        BoardView.kalemKip = 2; cok(v, 0, 12000, 12000, P, .2f, .8f); cok(v, 2, 12000, 12050, P, .5f, .8f); cok(v, 1, 12000, 12090, P, .5f, .8f); assertEquals(3, b.strokes.size + b.items.size); BoardView.kalemKip = 0
    }
    @Test fun kutuVeKement() {
        assertTrue(Kement.kutuMu(listOf(0f, 0f, .3f, .28f, .6f, .6f))); val c = (0..20).flatMap { listOf(.5f + .3f * Math.cos(it * Math.PI / 10.5).toFloat(), .5f + .3f * Math.sin(it * Math.PI / 10.5).toFloat()) }; assertFalse(Kement.kutuMu(c))
        val ic = Kement.icinde(c); assertTrue(ic(.5f, .5f)); assertFalse("köşe dairenin dışında", ic(.22f, .22f)); assertTrue(Kement.icinde(listOf(.2f, .2f, .5f, .5f, .8f, .8f))(.22f, .75f))
    }

    @Test fun duzCizgiOrtasindanSilinir() {
        val b = Board(1, "t"); b.strokes += line(0.1f, 0.3f, 0.9f, 0.3f); b.strokes += line(0.1f, 0.6f, 0.9f, 0.6f)
        val v = view(b); v.mode = BoardView.ERASE
        tap(v, 0.5f, 0.45f); assertEquals(2, b.strokes.size)      // boşluk
        tap(v, 0.5f, 0.3f); assertEquals(1, b.strokes.size)
        v.undo(); assertEquals(2, b.strokes.size)
        drag(v, 0.5f, 0.2f, 0.5f, 0.8f); assertEquals(0, b.strokes.size)   // üstünden hızlı geçmek
    }

    @Test fun cizgilerleCevriliAlanBoyanir() {
        val b = Board(1, "t"); b.strokes += box(); b.strokes += line(0.45f, 0.15f, 0.45f, 0.65f)   // ortadan bölünmüş
        val v = view(b); v.mode = BoardView.FILL; v.penColor = 2
        tap(v, 0.3f, 0.4f)
        val f = b.strokes.single { it.fill }
        assertEquals(0.25f * 0.4f, Sekil.area(f.pts), 0.012f)      // yalnız sol yarı
        v.penColor = 3; tap(v, 0.3f, 0.4f); assertEquals(3, b.strokes.single { it.fill }.color)   // renk değişir, üst üste binmez
        v.penColor = 4; tap(v, 0.6f, 0.4f); assertEquals(2, b.strokes.count { it.fill })
        tap(v, 0.85f, 0.4f); assertEquals(2, b.strokes.count { it.fill })   // dışarısı boyanmaz
        shot(v, "pano_boya")
    }

    @Test fun buyukAlanBoyanir() {
        // eskiden dokunulan noktanın ±1.3 genişliği dışına taşan alan "açık" sanılıyordu
        val big = listOf(line(0.1f, 0.1f, 3.6f, 0.1f), line(3.6f, 0.1f, 3.6f, 2.6f), line(3.6f, 2.6f, 0.1f, 2.6f), line(0.1f, 2.6f, 0.1f, 0.1f))
        val r = Sekil.region(big, 0.3f, 0.3f)
        assertNotNull(r)
        assertEquals(3.5f * 2.5f, Sekil.area(r!!), 0.25f)
        assertNull(Sekil.region(big.take(3), 0.3f, 0.3f))
        // biraz daha geniş uç boşluğu da kapanır
        assertNotNull(Sekil.region(box(0.05f), 0.4f, 0.4f))
    }

    @Test fun halkaninOrtasiBoyanmaz() {
        // dış kare ve iç kare: aradaki halkaya dokununca iç kare boşluk olarak kalır
        val outer = listOf(line(0.1f, 0.1f, 0.9f, 0.1f), line(0.9f, 0.1f, 0.9f, 0.9f), line(0.9f, 0.9f, 0.1f, 0.9f), line(0.1f, 0.9f, 0.1f, 0.1f))
        val inner = listOf(line(0.4f, 0.4f, 0.6f, 0.4f), line(0.6f, 0.4f, 0.6f, 0.6f), line(0.6f, 0.6f, 0.4f, 0.6f), line(0.4f, 0.6f, 0.4f, 0.4f))
        val (o, h) = Sekil.regionFull(outer + inner, 0.2f, 0.2f)!!
        assertEquals(1, h.size)
        val st = Stroke(1, 0f, 255, o, true, h)
        assertTrue(Boards.inside(st, 0.2f, 0.2f)); assertTrue(!Boards.inside(st, 0.5f, 0.5f))
        // kaydedip geri okununca boşluk kalır, taşıyınca boşluk da taşınır
        val back = Board.strokesFrom(Board.strokesJson(listOf(st), 1000.0))[0]
        assertEquals(1, back.holes.size)
        assertTrue(!Boards.inside(Sekil.moved(back, 1f, 0f), 1.5f, 0.5f))
    }

    @Test fun normalSilgiParcaSiler() {
        val l = line(0.1f, 0.5f, 0.9f, 0.5f)
        val c = Sekil.cut(l, 0.5f, 0.5f, 0.03f)!!
        assertEquals(2, c.size)                                   // ortadan kesildi: iki parça
        assertTrue(c.all { it.pts.size >= 4 && !Sekil.near(it, 0.5f, 0.5f, 0.02f) })
        assertTrue(Sekil.near(c[0], 0.15f, 0.5f, 0.01f) && Sekil.near(c[1], 0.85f, 0.5f, 0.01f))
        assertNull(Sekil.cut(l, 0.5f, 0.8f, 0.03f))               // değmedi
        assertEquals(0, Sekil.cut(line(0.5f, 0.5f, 0.51f, 0.5f), 0.5f, 0.5f, 0.05f)!!.size) // tamamı silindi
        // el yazısı bloğunda da
        val b = Board(1, "t"); b.strokes += line(0.1f, 0.3f, 0.9f, 0.3f); Ink.group(b, b.strokes.toList())
        assertTrue(Ink.cut(b, 0.5f, 0.3f, 0.03f))
        assertEquals(2, Ink.toBoard(b.items.single { it.type == "ink" }).size)
    }

    @Test fun bloktakiBoyanınUstuneBoyanir() {
        // eski boya el yazısı bloğunun içindeyse yeni boya da o bloğa, onun üstüne girer
        val b = Board(1, "t"); b.strokes += line(0.1f, 0.1f, 0.9f, 0.1f); Ink.group(b, b.strokes.toList())
        val it = b.items.single { it.type == "ink" }
        val red = Stroke(2, 0f, 255, floatArrayOf(0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f), true)
        b.items[0] = Ink.make(it.id, Ink.toBoard(it) + red)
        val gray = Stroke(3, 0f, 255, floatArrayOf(0.4f, 0.4f, 0.6f, 0.4f, 0.6f, 0.6f, 0.4f, 0.6f), true)
        assertTrue(Ink.putFill(b, gray, 0.5f, 0.5f))
        val l = Ink.toBoard(b.items[0])
        assertTrue(l.indexOfFirst { it.color == 3 } > l.indexOfFirst { it.color == 2 })
        assertTrue(!Ink.putFill(b, gray, 0.95f, 0.95f))
    }

    /** Bildirilen resim: çatının içinde kalan baca parçası ayrı renge boyanmalı. Ekran görüntüsündeki yerlerle, kalemle çizilerek. */
    private fun baca(grup: Boolean) {
        val b = Board(1, "t"); val v = view(b)
        fun q(x: Int, y: Int) = floatArrayOf((x - 11) / 1598f, (y - 213) / 1598f)
        fun ciz(vararg p: Int) { val l = p.toList().chunked(2).map { q(it[0], it[1]) }; v.mode = BoardView.PEN
            ev(v, MotionEvent.ACTION_DOWN, l[0][0], l[0][1])
            for (i in 1 until l.size) for (k in 1..6) ev(v, MotionEvent.ACTION_MOVE, l[i - 1][0] + (l[i][0] - l[i - 1][0]) * k / 6, l[i - 1][1] + (l[i][1] - l[i - 1][1]) * k / 6)
            ev(v, MotionEvent.ACTION_UP, l.last()[0], l.last()[1]); bekle(if (grup) 2000 else 10) }
        fun boya(x: Int, y: Int, c: Int) { v.mode = BoardView.FILL; v.penColor = c; val k = q(x, y); tap(v, k[0], k[1]) }
        fun renk(x: Int, y: Int): Int { val m = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(m)); val k = q(x, y); return m.getPixel((k[0] * v.width).toInt(), (k[1] * v.width).toInt()) }
        ciz(248, 1224, 460, 975, 580, 820, 675, 768, 760, 935, 860, 1072, 966, 1258, 890, 1258, 640, 1238, 250, 1231)
        boya(500, 1100, 1)
        ciz(719, 1055, 719, 829, 895, 798, 857, 1000, 857, 1110, 840, 1104, 695, 1102); ciz(725, 937, 726, 1131)
        boya(830, 900, 14)
        boya(770, 1050, 2)
        shot(v, "pano_baca_$grup")
        assertEquals("baca altı", Boards.penColor(2), renk(770, 1050)); assertEquals("çatı", Boards.penColor(1), renk(500, 1100)); assertEquals("baca üstü", Boards.penColor(14), renk(830, 900))
    }
    @Test fun bacaninAltiBoyanir() = baca(false)
    @Test fun bacaninAltiGruplanmisCizgideBoyanir() = baca(true)

    @Test fun acikAlanBoyanmaz() {
        assertNull(Sekil.region(box().take(3), 0.4f, 0.4f))
        assertNotNull(Sekil.region(listOf(line(0.5f, 0.2f, 0.8f, 0.7f), line(0.8f, 0.7f, 0.2f, 0.7f), line(0.2f, 0.7f, 0.5f, 0.2f)), 0.5f, 0.5f))
    }

    @Test fun basiliTutuncaSekilTasinir() {
        val b = Board(1, "t"); b.strokes += shape(BoardView.RECT, 0.2f, 0.2f, 0.5f, 0.4f); b.strokes += line(0.1f, 0.8f, 0.9f, 0.8f)
        val v = view(b); v.mode = BoardView.RECT
        drag(v, 0.35f, 0.3f, 0.55f, 0.5f, hold = 600)             // içinden
        assertEquals(2, b.strokes.size); assertEquals(0.4f, b.strokes[0].pts[0], 0.01f); assertEquals(0.4f, b.strokes[0].pts[1], 0.01f)
        v.undo(); assertEquals(0.2f, b.strokes[0].pts[0], 0.001f)
        drag(v, 0.5f, 0.8f, 0.5f, 0.7f, hold = 600); assertEquals(0.7f, b.strokes[1].pts[1], 0.01f)   // düz çizgi
        drag(v, 0.35f, 0.3f, 0.6f, 0.6f); assertEquals(3, b.strokes.size)   // beklemeden: yeni şekil çizilir
        assertFalse(v.grabbing)
    }

    @Test fun tasiAraciBeklemedenTasir() {
        val b = Board(1, "t"); b.strokes += shape(BoardView.CIRCLE, 0.2f, 0.2f, 0.5f, 0.5f)
        val v = view(b); v.mode = BoardView.MOVE
        drag(v, 0.35f, 0.35f, 0.45f, 0.35f); assertEquals(0.3f, b.strokes[0].box.left, 0.015f)
    }

    /** Boyalı çokgen çizgileriyle birlikte gider; ilgisiz çizgi yerinde kalır */
    @Test fun boyaliAlanCizgileriyleTasinir() {
        val b = Board(1, "t"); b.strokes += box(); b.strokes += line(0.1f, 1.0f, 0.9f, 1.0f)
        val v = view(b); v.mode = BoardView.FILL; v.penColor = 2; tap(v, 0.45f, 0.4f)
        drag(v, 0.45f, 0.4f, 0.55f, 0.5f, hold = 600)
        val (f, l) = b.strokes.partition { it.fill }
        assertEquals(1, f.size); assertEquals(0.3f, f[0].box.left, 0.02f)
        assertEquals(0.3f, l[0].pts[0], 0.01f); assertEquals(0.8f, l[1].pts[0], 0.01f); assertEquals(1.0f, l[4].pts[1], 0.001f)
        shot(v, "pano_tasindi")
    }

    @Test fun kalemleYazarkenSekilIciTutmaz() {
        val b = Board(1, "t"); b.strokes += shape(BoardView.RECT, 0.1f, 0.2f, 0.9f, 0.9f)
        val v = view(b); v.mode = BoardView.PEN
        drag(v, 0.5f, 0.5f, 0.6f, 0.5f, hold = 600)
        assertEquals(0.1f, b.strokes[0].pts[0], 0.001f); assertTrue(b.strokes.size + b.items.size == 2)
    }
}
