package com.humam.sade

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Niyet ekranı (gerekli ve yapay zekâ uygulamaları) ve "gerekli mi?" önerisi */
class NiyetTest : DbTestBase() {
    private val CLAUDE = "com.anthropic.claude"
    private val NOTES = "com.example.notes"

    @Test fun aiAppGetsIntentScreenNotWait() {
        frictionMode(CLAUDE)
        val d = Policy.decide(ctx, CLAUDE, now())
        assertTrue("$d", d is Policy.Decision.Friction && d.over == null && !d.workOnly)
        assertTrue(Oturum.niyetNow(CLAUDE))
    }

    @Test fun intentSessionAllows() {
        frictionMode(CLAUDE)
        Oturum.start(CLAUDE, 30, work = true, link = false)
        assertTrue(Policy.decide(ctx, CLAUDE, now()) is Policy.Decision.Allow)
    }

    @Test fun parentPinKeepsAiUnderRules() {
        Db.setPin("1234")
        assertFalse(Oturum.niyet(CLAUDE))
        Smart.profile = Smart.profile.also { it.needed.add(CLAUDE) }
        assertTrue(Oturum.niyet(CLAUDE))
    }

    @Test fun alwaysBlockedStaysBlocked() {
        Db.edit(CLAUDE) { it.block = true }
        assertTrue(Policy.decide(ctx, CLAUDE, now()) is Policy.Decision.Block)
    }

    @Test fun suggestAfterFrequentWork() {
        assertFalse(Oturum.suggestNeeded(NOTES))
        // 3 ayrı gün, 6 açılış, 4'ünde iş niyeti
        val o = org.json.JSONObject()
            .put("20261201", org.json.JSONArray().put(2).put(2))
            .put("20261202", org.json.JSONArray().put(2).put(1))
            .put("20261203", org.json.JSONArray().put(2).put(1))
        Db.setFlagStr("na_$NOTES", o.toString())
        assertTrue(Oturum.suggestNeeded(NOTES))
        Oturum.declineNeeded(NOTES)
        assertFalse(Oturum.suggestNeeded(NOTES))
    }

    @Test fun noSuggestionInStrict() {
        tempo(2)
        val o = org.json.JSONObject()
            .put("20261201", org.json.JSONArray().put(3).put(3))
            .put("20261202", org.json.JSONArray().put(3).put(3))
            .put("20261203", org.json.JSONArray().put(3).put(3))
        Db.setFlagStr("na_$NOTES", o.toString())
        assertFalse(Oturum.suggestNeeded(NOTES))
    }
}
