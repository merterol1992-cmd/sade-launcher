package com.humam.sade

import org.junit.Assert.assertEquals
import org.junit.Test

/** Profil kaydedilip okununca hiçbir ayar kaybolmasın (JSON için Robolectric gerekir). */
class ProfileJsonTest : DbTestBase() {
    private fun h(hh: Int, mm: Int = 0) = hh * 60 + mm

    @Test fun roundTripKeepsEverything() {
        val p = Smart.Profile(role = 1, workDays = 0x7F, workStart = h(22), workEnd = h(6), wake = h(15), sleep = h(8),
            windows = 10, socialMin = 45, tempo = 2).apply {
            shift = 2; breaks += intArrayOf(h(2), h(2, 30)); brSet = true; winT[6] = h(19); winT[7] = h(21)
            shifts += intArrayOf(h(8), h(16), h(23), h(6, 30)); needed += "com.android.chrome"
        }
        val q = Smart.Profile.from(p.toJson())
        assertEquals(p.toJson().toString(), q.toJson().toString())
    }

    @Test fun savedProfileIsRead() {
        Smart.profile = Smart.Profile(tempo = 2).apply { shift = 1 }
        assertEquals(2, Smart.profile.tempo); assertEquals(1, Smart.profile.shift); assertEquals(2, Kapi.tempo)
    }
}
