package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Oturumlar: uygulamadan çıkış, dönüş, kapatıp açma, kalan süre. */
class SessionTest : DbTestBase() {
    private val P = "com.android.chrome"

    private fun session(work: Boolean = false, light: Boolean = false) {
        val n = now()
        Db.setSession(P, n - 10 * MIN, n + 20 * MIN)
        if (work) { Db.setWork(P, true); Db.setFlag("ltw_$P", true) }
        if (light) Db.setFlag("lt_$P", true)
    }

    @Test fun sessionTextShowsGrace() {
        val n = now(); Db.setSession(P, n - 28 * MIN, n + 32 * MIN); Db.setWork(P, true)
        assertEquals("iş/ders oturumu · 32 dk kaldı", Db.sessionText(P, n))
        Db.setSessionLeft(P, n - MIN); assertTrue(Db.sessionText(P, n)!!.endsWith("2 dk içinde dönmezsen kapanır"))
        Db.setSessionLeft(P, n - 4 * MIN); assertNull(Db.sessionText(P, n))
    }

    @Test fun noLeaveIsActive() { session(); assertTrue(Db.sessionActive(P)) }

    @Test fun expiredIsNotActive() {
        Db.setSession(P, now() - 30 * MIN, now() - 1)
        assertFalse(Db.sessionActive(P))
    }

    @Test fun shortLeaveStillActive() {
        session(); Db.setSessionLeft(P, now() - 20_000)
        assertFalse(Db.sessionGone(P)); assertTrue(Db.sessionActive(P))
    }

    @Test fun shortLeavePausesTimer() {
        session(); val end = Db.sessionEnd(P); val n = now()
        Db.setSessionLeft(P, n - 20_000)
        Db.sessionReturn(P, n)
        assertEquals(0L, Db.sessionLeft(P))
        assertEquals(end + 20_000, Db.sessionEnd(P))           // dışarıdaki 20 sn süreden düşmez
    }

    @Test fun normalLongLeaveEnds() {
        session(); Db.setSessionLeft(P, now() - 40_000)
        assertTrue(Db.sessionGone(P)); assertFalse(Db.sessionActive(P))
    }

    @Test fun workGraceIsThreeMinutes() {
        session(work = true)
        Db.setSessionLeft(P, now() - 2 * MIN); assertFalse(Db.sessionGone(P))
        Db.setSessionLeft(P, now() - 4 * MIN); assertTrue(Db.sessionGone(P))
    }

    @Test fun lightGraceIsThreeMinutes() {
        session(light = true)
        Db.setSessionLeft(P, now() - 2 * MIN); assertFalse(Db.sessionGone(P))
        Db.setSessionLeft(P, now() - 4 * MIN); assertTrue(Db.sessionGone(P))
    }

    /** Bildirilen hata: kapatıp simgeden açınca sorulmadan devam ediyordu */
    @Test fun reopenFromHomeEndsImmediately() {
        session(work = true); val n = now()
        Db.setSessionLeft(P, n - 5_000)
        Db.sessionReturn(P, n, reopen = true)
        assertTrue(Db.sessionGone(P, n)); assertFalse(Db.sessionActive(P, n))
    }

    @Test fun longLeaveKeepsEndForResume() {
        session(work = true); val end = Db.sessionEnd(P); val n = now()
        Db.setSessionLeft(P, n - 5 * MIN)
        Db.sessionReturn(P, n)
        assertEquals(end, Db.sessionEnd(P))                       // süre yenilenmez, uzamaz
        assertTrue(Db.sessionGone(P, n))
    }

    @Test fun resumeSameIntentGivesRemaining() {
        session(work = true); Db.setSessionLeft(P, now() - 5 * MIN)
        val left = Oturum.resumeLeft(P, work = true)
        assertNotNull(left); assertTrue(left!! in 19..21)
    }

    @Test fun resumeOtherIntentIsFresh() {
        session(work = true); Db.setSessionLeft(P, now() - 5 * MIN)
        assertNull(Oturum.resumeLeft(P, work = false))
    }

    @Test fun resumeOnlyAfterLeaving() { session(work = true); assertNull(Oturum.resumeLeft(P, work = true)) }

    @Test fun newSessionClearsReopen() {
        session(work = true); val n = now()
        Db.setSessionLeft(P, n - 5_000); Db.sessionReturn(P, n, reopen = true)
        Db.setSession(P, n, n + 30 * MIN)
        assertFalse(Db.sessionGone(P)); assertTrue(Db.sessionActive(P))
    }

    @Test fun endOnLeaveOffNeverEnds() {
        Db.endOnLeave = false
        session(); Db.setSessionLeft(P, now() - HOUR)
        assertFalse(Db.sessionGone(P)); assertTrue(Db.sessionActive(P))
    }

    @Test fun newSessionDropsOldWorkFlag() {
        session(work = true)
        Db.setSession(P, now(), now() + 10 * MIN)
        assertFalse(Db.isWork(P))                                  // boş vakit oturumuna iş işareti geçmez
    }
}
