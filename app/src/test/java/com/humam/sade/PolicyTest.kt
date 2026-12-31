package com.humam.sade

import org.junit.Assert.assertTrue
import org.junit.Test

/** Açma kararı: bekleme ekranı mı, engel mi, serbest mi. */
class PolicyTest : DbTestBase() {
    private val IG = "com.instagram.android"
    private val WA = "com.whatsapp"
    private val DIALER = "com.google.android.dialer"

    private fun decide(pkg: String) = Policy.decide(ctx, pkg, now())
    private fun assertAllow(pkg: String) { val d = decide(pkg); assertTrue("$pkg: $d", d is Policy.Decision.Allow) }
    private fun assertFriction(pkg: String) { val d = decide(pkg); assertTrue("$pkg: $d", d is Policy.Decision.Friction) }
    private fun assertBlock(pkg: String) { val d = decide(pkg); assertTrue("$pkg: $d", d is Policy.Decision.Block) }
    private fun assertNotAllow(pkg: String) { val d = decide(pkg); assertTrue("$pkg: $d", d !is Policy.Decision.Allow) }

    // ---------------------------------------------------------------- bekletmeli uygulama

    @Test fun frictionWithoutSession() { frictionMode(IG); assertFriction(IG) }

    @Test fun sessionAllows() {
        frictionMode(IG); Db.setSession(IG, now() - MIN, now() + 10 * MIN)
        assertAllow(IG)
    }

    @Test fun shortLeaveAllows() {
        frictionMode(IG); Db.setSession(IG, now() - MIN, now() + 10 * MIN); Db.setSessionLeft(IG, now() - 10_000)
        assertAllow(IG)
    }

    @Test fun longLeaveAsksAgain() {
        frictionMode(IG); Db.setSession(IG, now() - MIN, now() + 10 * MIN); Db.setSessionLeft(IG, now() - 40_000)
        assertFriction(IG)
    }

    @Test fun expiredSessionAsksAgain() {
        frictionMode(IG); Db.setSession(IG, now() - 20 * MIN, now() - MIN)
        assertFriction(IG)
    }

    @Test fun grantAllows() { frictionMode(IG); Db.setGrant(IG, now() + 5 * MIN); assertAllow(IG) }

    @Test fun otherAppsUnaffected() { frictionMode(IG); assertAllow(WA) }

    // ---------------------------------------------------------------- iş/ders oturumu (bildirilen Chrome hatası)

    private fun workSession() {
        frictionMode(IG)
        Db.setSession(IG, now() - 5 * MIN, now() + 25 * MIN); Db.setWork(IG, true)
    }

    @Test fun workSessionAllows() { workSession(); assertAllow(IG) }

    @Test fun workShortLeaveAllows() { workSession(); Db.setSessionLeft(IG, now() - 2 * MIN); assertAllow(IG) }

    @Test fun workLongLeaveAsksAgain() { workSession(); Db.setSessionLeft(IG, now() - 4 * MIN); assertNotAllow(IG) }

    @Test fun workReopenAsksAgain() {
        workSession(); Db.setSessionLeft(IG, now() - 5_000); Db.sessionReturn(IG, now(), reopen = true)
        assertNotAllow(IG)
    }

    // ---------------------------------------------------------------- uyku: mesajlaşma

    private fun sleep() = activeMode(4)

    @Test fun nightMessagingWaitsInBalanced() { sleep(); assertFriction(WA) }

    @Test fun nightMessagingWaitsInSoft() { tempo(0); sleep(); assertFriction(WA) }

    private val TG = "org.telegram.messenger"

    /** WhatsApp kişiler gibi: Kararlı'da da kapanmaz, bekletilir */
    @Test fun nightWhatsAppWaitsEvenInStrict() { tempo(2); sleep(); assertFriction(WA) }

    /** Telegram kanallar/videolar: Kararlı'da gece kapalı */
    @Test fun nightTelegramBlockedInStrict() { tempo(2); sleep(); assertBlock(TG) }

    @Test fun nightTelegramWaitsInBalanced() { sleep(); assertFriction(TG) }

    @Test fun nightMessagingSessionAllows() {
        sleep(); Db.setSession(WA, now() - MIN, now() + 4 * MIN)
        assertAllow(WA)
    }

    @Test fun nightMessagingLongLeaveAsks() {
        // mesajlaşmada çıkış toleransı 3 dk (galeriye gidip gelmek oturumu bitirmesin)
        sleep(); Db.setSession(WA, now() - 5 * MIN, now() + 4 * MIN); Db.setSessionLeft(WA, now() - 4 * MIN)
        assertFriction(WA)
    }

    @Test fun nightAcilGrantAllowsInStrict() { tempo(2); sleep(); Db.setGrant(WA, now() + 5 * MIN); assertAllow(WA) }

    @Test fun nightPhoneIsNeverLimited() { tempo(2); sleep(); assertAllow(DIALER) }

    @Test fun dayMessagingFree() { tempo(2); frictionMode(IG); assertAllow(WA) }

    /** Bugün'e iş eklemek kilitlemez; yalnız kişinin kilitlediği iş kapatır */
    @Test fun gorevKilidi() {
        Goals.load(ctx); Goals.groups.clear(); val g = Goal(1, "Dernek"); Goals.groups += g; val t = GoalTask(5L, "Koli listesi", day = Db.today()); g.tasks += t
        Db.featTaskGate = false; assertTrue(Goals.tutan(ctx).isEmpty()); val once = decide(IG).toString().substringBefore('@')
        t.kilit = true; val d = decide(IG); val sebep = (d as? Policy.Decision.Friction)?.reason ?: (d as? Policy.Decision.Block)?.reason
        assertTrue("$d $sebep", sebep != null && sebep.startsWith(Goals.KILIT) && sebep.contains("Koli listesi")); assertAllow(DIALER)
        t.done = true; t.doneDay = Db.today(); assertTrue(Goals.tutan(ctx).isEmpty()); org.junit.Assert.assertEquals(once, decide(IG).toString().substringBefore('@'))
        t.done = false; t.day = "20200101"; assertTrue("kilit yalnız o gün", Goals.tutan(ctx).isEmpty())
        t.day = Db.today(); t.kilit = false; Db.featTaskGate = true; assertTrue("ayar açıksa hepsi", Goals.tutan(ctx).single() === t); Db.featTaskGate = false
        // güncelleme: PIN'siz telefonda kapanır ve bir kez söylenir
        Db.setFlag("gecis3", false); Db.featTaskGate = true; Db.setFlag("setupDone", true); Gecis.calis(); assertTrue(!Db.featTaskGate && Db.flag("kilitHaber")); Db.setFlag("kilitHaber", false)
        Db.featTaskGate = true; Gecis.calis(); assertTrue("sonradan kendisi açtıysa dokunulmaz", Db.featTaskGate); Db.featTaskGate = false; Goals.groups.clear(); Goals.save()
    }
}
