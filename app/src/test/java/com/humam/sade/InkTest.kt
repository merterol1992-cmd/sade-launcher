package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InkTest : DbTestBase() {
    private fun st(x: Float, y: Float) = Stroke(0, 0.006f, 255, floatArrayOf(x, y, x + 0.02f, y + 0.03f))

    @Test fun yakinCizgilerTekParca() {
        val b = Board(1, "t")
        val a1 = st(0.10f, 0.10f); val a2 = st(0.14f, 0.10f)   // yan yana harfler
        val far = st(0.70f, 0.60f)                              // uzakta
        b.strokes += listOf(a1, a2, far)
        assertTrue(Ink.group(b, listOf(a1, a2, far)))
        assertEquals(0, b.strokes.size)
        assertEquals(2, b.items.count { it.type == "ink" })
        // yeni harf mevcut bloğa eklenir
        val a3 = st(0.18f, 0.10f); b.strokes += a3
        Ink.group(b, listOf(a3))
        assertEquals(2, b.items.size)
        val blk = b.items.first { it.ink.size == 3 }
        // pano koordinatları korunur
        val back = Ink.toBoard(blk).flatMap { it.pts.toList() }
        assertEquals(0.10f, back.filterIndexed { i, _ -> i % 2 == 0 }.min(), 0.0005f)
        // kayıt ve geri okuma
        val r = Board.from(b.toJson())
        assertEquals(3, r.items.first { it.ink.size == 3 }.ink.size)
        // silgi: bloğun bir harfi
        assertTrue(Ink.erase(r, 0.18f, 0.10f, 0.01f))
        assertEquals(2, r.items.first { it.type == "ink" && it.x < 0.5f }.ink.size)
    }

    @Test fun panoBoyutuKaydedilir() {
        val b = Board(2, "t"); b.size = 4
        b.strokes += st(0.1f, 0.1f)
        val r = Board.from(b.toJson())
        assertEquals(4, r.size)
        val a = Boards.exportArea(r)
        assertEquals(2f, a.width(), 0.001f); assertEquals(1.4142f, a.height(), 0.001f)
        r.size = 5
        assertTrue(Boards.exportArea(r).width() >= 1f)
    }
}
