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
