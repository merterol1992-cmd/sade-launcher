package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ahiret Yolum planı: zaten yaptıkları, sıra ve dışarıda bıraktıkları. Android gerektirmez. */
class AhiretPlanTest {
    private val keys = Ahiret.ITEMS.map { it.key }
    private fun plan(st: Map<String, Int>) = Ahiret.plan(Ahiret.Answers(1, 0, st, emptyMap()))

    @Test fun farzIsNotAnOptionalItem() = assertFalse("namaz" in keys)

    @Test fun everyItemIsQueuedWhenNothingDone() {
        val p = plan(emptyMap())
        assertEquals(keys.toSet(), p.queue.toSet())                            // PRIORITY'ye eklenmeyi unutulan madde kalmasın
        assertTrue(p.base.isEmpty()); assertTrue(p.out.isEmpty())
    }

    @Test fun queueStartsWithSunnetThenTesbihat() {
        val q = plan(emptyMap()).queue
        assertEquals(listOf("sunnet", "tesbihat", "meal", "kuran"), q.take(4))
    }

    @Test fun eachItemInExactlyOneList() {
        val st = keys.mapIndexed { i, k -> k to i % 3 }.toMap()
        val p = plan(st)
        assertEquals(keys.size, p.base.size + p.queue.size + p.out.size)
        assertEquals(keys.toSet(), (p.base + p.queue + p.out).toSet())
    }

    @Test fun doneItemsStartFromDayOne() {
        val p = plan(mapOf("sunnet" to 0, "zikir" to 0, "meal" to 2))
        assertEquals(setOf("sunnet", "zikir"), p.base.toSet())
        assertEquals(listOf("meal"), p.out)
        assertFalse("sunnet" in p.queue); assertFalse("meal" in p.queue)
        assertEquals("tesbihat", p.queue.first())
    }

    @Test fun everyItemHasAnAnchor() = keys.forEach { assertTrue("ANCHOR yok: $it", Ahiret.ANCHOR.containsKey(it)) }

    @Test fun fourLevels() = assertEquals(4, Ahiret.LEVELS.size)
}
