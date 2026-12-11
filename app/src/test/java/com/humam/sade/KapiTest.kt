package com.humam.sade

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Gevşetme kapıları: bekleme süreleri, Serbest bütçesi, 24 saat kuralı, acil durum hakkı. */
class KapiTest : DbTestBase() {
    private val DAY = 24 * HOUR

    private fun countedToday(n: Int) = Db.setFlagStr("kapiDay", JSONObject().put("d", Db.today()).put("n", n).toString())

    // ---------------------------------------------------------------- bekleme süreleri

    @Test fun noProfileIsBalanced() = assertEquals(1, Kapi.tempo)

    @Test fun softAlways30() {
        tempo(0); assertEquals(30, Kapi.waitSec(true))
        countedToday(3); assertEquals(30, Kapi.waitSec(true))
    }

    @Test fun balancedEscalatesOnce() {
        tempo(1); assertEquals(45, Kapi.waitSec(true))
        countedToday(1); assertEquals(90, Kapi.waitSec(true))
        countedToday(4); assertEquals(90, Kapi.waitSec(true))
    }

    @Test fun strictDoubles() {
        tempo(2)
        assertEquals(60, Kapi.waitSec(true))
        countedToday(1); assertEquals(120, Kapi.waitSec(true))
        countedToday(2); assertEquals(240, Kapi.waitSec(true))
        countedToday(7); assertEquals(240, Kapi.waitSec(true))
    }

    @Test fun workReasonDoesNotEscalate() { tempo(2); countedToday(2); assertEquals(60, Kapi.waitSec(false)) }

    @Test fun yesterdaysCountResets() {
        tempo(2)
        Db.setFlagStr("kapiDay", JSONObject().put("d", "20000101").put("n", 3).toString())
        assertEquals(0, Kapi.countToday()); assertEquals(60, Kapi.waitSec(true))
    }

    // ---------------------------------------------------------------- Serbest bütçesi

    @Test fun budgetsByTempo() {
        tempo(0); assertEquals(90, Kapi.budget())
        tempo(1); assertEquals(60, Kapi.budget())
        tempo(2); assertEquals(30, Kapi.budget())
    }

    private fun freeLog(vararg e: JSONObject) = Db.setFlagStr("kapiFree", JSONArray().apply { e.forEach { put(it) } }.toString())
    private fun entry(startAgoMin: Long, untilInMin: Long, acil: Boolean = false, endedAgoMin: Long? = null) = JSONObject()
        .put("s", now() - startAgoMin * MIN).put("u", now() + untilInMin * MIN)
        .apply { if (acil) put("x", 1); endedAgoMin?.let { put("e", now() - it * MIN) } }

    /** Gün başlangıcından önceki kısım sayılmaz; test gün başına yakın çalışırsa beklenen buna göre */
    private fun expectUsed(startAgoMin: Long, endAgoMin: Long = 0): Int {
        val s = maxOf(now() - startAgoMin * MIN, Gun.startMs()); val e = now() - endAgoMin * MIN
        return ((e - s).coerceAtLeast(0) / MIN).toInt()
    }

    @Test fun runningFreeCounts() {
        tempo(1); freeLog(entry(20, 40))
        val u = Kapi.freeUsed(); assertTrue("used=$u", u in expectUsed(20) - 1..expectUsed(20) + 1)
        assertEquals(60 - u, Kapi.freeLeft())
    }

    @Test fun stoppedFreeCountsOnlyUntilStop() {
        tempo(1); freeLog(entry(30, 30, endedAgoMin = 20))
        val u = Kapi.freeUsed(); val ex = expectUsed(30, 20)
        assertTrue("used=$u", u in ex - 1..ex + 1)
    }

    @Test fun freeStopClosesRunningEntry() {
        tempo(1); freeLog(entry(10, 50))
        Kapi.freeStop()
        val o = JSONArray(Db.flagStr("kapiFree")).getJSONObject(0)
        assertTrue(o.has("e"))
    }

    @Test fun acilNotInBudget() { tempo(1); freeLog(entry(30, 30, acil = true)); assertEquals(0, Kapi.freeUsed()) }

    @Test fun budgetNeverNegative() { tempo(2); freeLog(entry(50, 10)); assertTrue(Kapi.freeLeft() >= 0) }

    @Test fun freeActiveNeedsOverride() {
        freeLog(entry(5, 25))
        assertNull(Kapi.freeActive())                                  // elle mod yoksa bildirim de yok
        Db.overrideMode = 0; Db.overrideUntil = now() + 25 * MIN
        assertTrue(Kapi.freeActive() != null)
    }

    // ---------------------------------------------------------------- 24 saat kuralı

    private fun pending(atAgo: Long, elAgo: Long) =
        Kapi.Pending("stop", "Planı durdur", now() - atAgo, SystemClock.elapsedRealtime() - elAgo, "", "")

    @Test fun notReadyBefore24h() = assertFalse(pending(23 * HOUR, 23 * HOUR).ready())
    @Test fun readyAfter24h() = assertTrue(pending(25 * HOUR, 25 * HOUR).ready())

    /** Telefonun saatini ileri almak işe yaramaz: açık kalma süresi 24 saati doldurmalı */
    @Test fun clockForwardDetected() = assertFalse(pending(25 * HOUR, HOUR).ready())

    /** Yeniden başlatılınca açık kalma süresi sıfırlanır: yalnız saate bakılır */
    @Test fun afterRebootWallClockOnly() = assertTrue(pending(25 * HOUR, -HOUR).ready())

    @Test fun pendingExpiresAfter72h() {
        Db.setFlagStr("kapiPending", JSONObject().put("k", "stop").put("l", "x").put("at", now() - 73 * HOUR)
            .put("el", SystemClock.elapsedRealtime()).toString())
        assertNull(Kapi.pending())
    }

    @Test fun pendingStoredAndRead() {
        Db.setFlagStr("kapiPending", JSONObject().put("k", "stop").put("l", "Planı durdur").put("at", now() - HOUR)
            .put("el", SystemClock.elapsedRealtime()).put("w", "sıkıldım").toString())
        val p = Kapi.pending()!!
        assertEquals("stop", p.kind); assertEquals("sıkıldım", p.why); assertFalse(p.ready())
    }

    // ---------------------------------------------------------------- acil durum hakkı

    private fun thisMonth(): String { val c = Calendar.getInstance(); return "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}" }

    @Test fun acilTwoPerMonth() { assertEquals(2, Kapi.acilLeft()) }
    @Test fun acilUsedThisMonth() { Db.setFlagStr("kapiAcil", "${thisMonth()}|2"); assertEquals(0, Kapi.acilLeft()) }
    @Test fun acilResetsNextMonth() { Db.setFlagStr("kapiAcil", "2000-0|2"); assertEquals(2, Kapi.acilLeft()) }

    // ---------------------------------------------------------------- tempo önerisi

    @Test fun strictWithoutAcilSuggestsBalanced() {
        tempo(2); Db.setFlagStr("kapiAcil", "${thisMonth()}|2")
        assertEquals(1, Kapi.suggestion(false)?.first)
    }

    @Test fun strictStageDropSuggestsBalanced() { tempo(2); assertEquals(1, Kapi.suggestion(true)?.first) }

    @Test fun noSuggestionByDefault() { tempo(1); assertNull(Kapi.suggestion(false)) }

    // ---------------------------------------------------------------- gece mesajlaşma ayarları

    @Test fun messagingDetection() {
        assertTrue(Kapi.isMsg("com.whatsapp")); assertTrue(Kapi.isMsg("org.telegram.messenger"))
        assertFalse(Kapi.isMsg("com.google.android.dialer")); assertFalse(Kapi.isMsg("com.instagram.android"))
    }

    @Test fun telegramNightLimits() {
        val tg = "org.telegram.messenger"
        tempo(0); assertEquals(30, Kapi.nightMsgWait(tg)); assertEquals(10, Kapi.nightMsgMins(tg).max())
        tempo(1); assertEquals(60, Kapi.nightMsgWait(tg)); assertEquals(5, Kapi.nightMsgMins(tg).max())
    }

    @Test fun whatsAppIsPureTelegramIsNot() {
        assertTrue(Kapi.isPureMsg("com.whatsapp")); assertFalse(Kapi.isPureMsg("org.telegram.messenger"))
    }

    /** Gecelik toplam: uykunun ilk 2 saatinde 20 dk, sonra 5 dk */
    @Test fun nightCapShrinksAfterTwoHours() {
        assertEquals(20, Kapi.nightCap(0)); assertEquals(20, Kapi.nightCap(119)); assertEquals(5, Kapi.nightCap(120))
    }

    /** Kararlı: toplam dolmadıysa WhatsApp'ta bekleme yok, 5 dk; dolunca 60 sn */
    @Test fun whatsAppOpensWithoutWaitUntilCap() {
        tempo(2)
        assertEquals(0, Kapi.nightMsgWait("com.whatsapp")); assertEquals(5, Kapi.nightMsgMins("com.whatsapp").max())
        Kapi.addNight(20)
        assertEquals(20, Kapi.nightUsed())
        assertFalse(Kapi.pureOpen("com.whatsapp"))
        assertEquals(60, Kapi.nightMsgWait("com.whatsapp"))
    }

    /** Telegram "yalnız mesajlaşma" dendiyse WhatsApp gibi; kanal/video ya da ikisi dendiyse değil */
    @Test fun telegramFollowsUse() {
        val tg = "org.telegram.messenger"
        Db.setFlagInt("tgUse", 1); assertTrue(Kapi.isPureMsg(tg))       // 0: mesajlaşma
        Db.setFlagInt("tgUse", 2); assertFalse(Kapi.isPureMsg(tg))      // 1: kanal/video
        Db.setFlagInt("tgUse", 3); assertFalse(Kapi.isPureMsg(tg))      // 2: ikisi de
    }

    @Test fun nightCardTextsVary() {
        assertTrue(Kapi.nightCardText(5) != Kapi.nightCardText(10))
        assertTrue(Kapi.nightCardText(15).contains("15 dk"))
    }

    // saatten bağımsız: serbest mod etkinken uyku yok (varsayılan takvim CI saatinde uyku olabilir)
    @Test fun notSleepingMeansZeroElapsed() { Db.schedule.clear(); assertEquals(0, Kapi.sleepElapsedMin()) }

    @Test fun whatsappFreeAtNightExceptStrict() {
        val wa = "com.whatsapp"
        tempo(0); assertTrue(Kapi.pureFree(wa)); assertEquals(0, Kapi.nightMsgWait(wa)); assertTrue(Kapi.pureOpen(wa))
        tempo(1); assertEquals(10, Kapi.nightMsgWait(wa)); Kapi.addNight(500); assertTrue(Kapi.pureOpen(wa)); assertEquals(Kapi.FREE_SESSION, Kapi.nightMsgMins(wa)[1])
        tempo(2); assertTrue(!Kapi.pureFree(wa)); assertEquals(Kapi.NIGHT_STEP, Kapi.nightMsgMins(wa)[1])
    }
}
