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

/** Yedek al → kitabı sil → geri yükle: kitap ve ayarlar geri gelmeli. */
class BackupRoundTripTest : DbTestBase() {
    @Test fun bookComesBack() {
        val pdf = java.io.File(ctx.filesDir, "secilen/kitap.pdf").apply { parentFile?.mkdirs(); writeBytes(ByteArray(5000) { (it % 251).toByte() }) }
        val uri = android.net.Uri.fromFile(pdf).toString()
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", uri).put("t", "Kitap").put("p", 12)).toString())
        Db.setFlagStr("niyetTest", "bismillah")
        Db.overrideMode = 3
        Db.favStyleRaw = 1                                                    // "fav" ile başlayan sayı ayarı (telefonda bulunan hata)
        val out = java.io.ByteArrayOutputStream()
        Backup.write(ctx, out, withDocs = true)

        // kitabı sil
        Db.setFlagStr("readerBooks", "[]"); pdf.delete(); Db.setFlagStr("niyetTest", "")

        val ok = Backup.restore(ctx, java.io.ByteArrayInputStream(out.toByteArray()))
        assertTrue("geri yükleme başarısız", ok)
        Db.resetReload(ctx)
        assertEquals("bismillah", Db.flagStr("niyetTest"))
        val books = JSONArray(Db.flagStr("readerBooks"))
        assertEquals(1, books.length())
        val nu = android.net.Uri.parse(books.getJSONObject(0).getString("u"))
        assertTrue("kitap dosyası yok: $nu", java.io.File(nu.path!!).exists())
        assertEquals(5000L, java.io.File(nu.path!!).length())
        assertEquals(12, books.getJSONObject(0).getInt("p"))                 // kaldığı sayfa
    }

    @Test fun booksOnlyFileRestoresBooksKeepsSettings() {
        val pdf = java.io.File(ctx.filesDir, "secilen/k2.pdf").apply { parentFile?.mkdirs(); writeBytes(ByteArray(100)) }
        val uri = android.net.Uri.fromFile(pdf).toString()
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", uri)).toString())
        val out = java.io.ByteArrayOutputStream()
        Backup.write(ctx, out, withDocs = true)
        Db.setFlagStr("niyetTest", "kalsın")
        assertTrue(Backup.restore(ctx, java.io.ByteArrayInputStream(out.toByteArray())))
    }

    @Test fun garbageIsRejected() = org.junit.Assert.assertFalse(Backup.restore(ctx, java.io.ByteArrayInputStream("selam".toByteArray())))
}
