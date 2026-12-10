package com.humam.sade

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Yedek: okuyucudaki PDF'ler bulunuyor mu (bildirilen hata: kitaplar hiç yedeklenmiyordu). */
class BackupTest : DbTestBase() {
    @Test fun findsQuranMealAndBooks() {
        Db.setFlagStr("readerQuran", JSONObject().put("u", "content://x/kuran.pdf").toString())
        Db.setFlagStr("readerMeal", JSONObject().put("u", "content://x/meal.pdf").toString())
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", "content://x/a.pdf")).put(JSONObject().put("u", "content://x/b.pdf")).toString())
        val u = Backup.docUris(ctx)
        assertEquals(4, u.size)
        assertTrue("content://x/b.pdf" in u)
    }

    @Test fun noBooksNoDocs() = assertEquals(0, Backup.docCount(ctx))

    @Test fun sameFileCountedOnce() {
        Db.setFlagStr("readerQuran", JSONObject().put("u", "content://x/kuran.pdf").toString())
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", "content://x/kuran.pdf")).toString())
        assertEquals(1, Backup.docCount(ctx))
    }
}
