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
        MuhasebeActivity.setHidden(setOf("ozet"))
        assertEquals(setOf("ozet"), MuhasebeActivity.hidden())
        val d = Gunluk.get(ctx, 3)
        assertTrue(d.empty)
        assertEquals(Gunluk.keyOf(Gunluk.start(3)), d.key)
    }
}
