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

/** Özel yazıların parolası, atlanan kayıtlar ve sağlamlık denetimi */
class OzelTest : DbTestBase() {
    private fun sp(n: String) = ctx.getSharedPreferences(n, android.content.Context.MODE_PRIVATE)
    private fun yaz(k: String, v: String) = sp("yol").edit().putString(k, v).commit()
    private fun al(): ByteArray { val o = java.io.ByteArrayOutputStream(); Backup.write(ctx, o); return o.toByteArray() }
    private fun ac(b: ByteArray): Map<String, String> { val m = HashMap<String, String>(); java.util.zip.ZipInputStream(b.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; m[e.name] = z.readBytes().decodeToString() } }; return m }
    private fun yukle(b: ByteArray) { assertTrue(Backup.restore(ctx, b.inputStream())); Db.resetReload(ctx) }
    @org.junit.Before fun bosalt() { sp("yol").edit().clear().commit(); java.io.File(ctx.filesDir, "ozel_bekleyen.enc").delete() }

    @Test fun kilitliYedek() {
        val gizli = JSONArray().put(JSONObject().put("d", "20261226").put("t", "gizli cümlem")).toString()
        yaz("t_avluDefter", gizli); yaz("t_duaDefter", "[{\"t\":\"annem için\"}]"); yaz("t_hedef_2027", "{\"nefs\":\"gizli-nefs\"}"); yaz("t_zikir", "Salavat = 3"); Db.setFlagStr("avluTaslak", "yarım-yazı")
        assertTrue("parolasız yedek açıktır", ac(al()).values.any { it.contains("gizli cümlem") })
        Ozel.parolaKoy("bahçe123"); val anahtar = Db.flagStr("ozelAnahtar").split('|')[1]; val b = al(); val hep = ac(b).values.joinToString("\n")
        for (s in listOf("gizli cümlem", "annem için", "gizli-nefs", "yarım-yazı", anahtar, "bahçe123")) assertTrue(s, !hep.contains(s)); assertTrue(hep.contains("Salavat = 3"))
        // aynı telefon: sormadan açılır
        yaz("t_avluDefter", "[]"); yukle(b); assertTrue(sp("yol").getString("t_avluDefter", "")!!.contains("gizli cümlem")); assertTrue(!Ozel.bekleyen(ctx)); assertTrue(Ozel.parolali)
        // yeni telefon: gerisi yüklenir, yazılar parolayı bekler; yanlış parola bozmaz; telefondaki yazı silinmez, birleşir
        Ozel.parolaKoy(""); yaz("t_avluDefter", "[{\"t\":\"yeni yazı\"}]"); yaz("t_duaDefter", "[]"); yaz("t_hedef_2027", ""); yukle(b)
        assertEquals("Salavat = 3", sp("yol").getString("t_zikir", "")); assertTrue(Ozel.bekleyen(ctx)); assertTrue(sp("yol").getString("t_avluDefter", "")!!.contains("yeni yazı"))
        val ara = al()                                                        // beklerken alınan yedek kilitli parçayı da taşır
        assertTrue(!Ozel.bekleyeniAc(ctx, "yanlış1")); assertTrue(Ozel.bekleyen(ctx)); assertTrue(Ozel.bekleyeniAc(ctx, "bahçe123")); assertTrue(!Ozel.bekleyen(ctx))
        val son = sp("yol").getString("t_avluDefter", "")!!; assertTrue(son.contains("gizli cümlem") && son.contains("yeni yazı")); assertTrue(sp("yol").getString("t_hedef_2027", "")!!.contains("gizli-nefs"))
        yaz("t_avluDefter", "[]"); yukle(ara); assertTrue(Ozel.bekleyen(ctx)); assertTrue(Ozel.bekleyeniAc(ctx, "bahçe123"))
    }
    @Test fun buTelefonaAitOlanlarTasinmaz() {
        Db.setFlagStr("yedekKlasor", "content://eski"); Db.setFlagStr("devam", "x"); Db.setFlagStr("kalan", "evet"); val b = al(); val kur = Db.flagStr("kurId"); assertTrue(kur.length == 8)
        val s = ac(b)["prefs/sade.json"]!!; for (k in listOf("yedekKlasor", "fs_devam", "fs_kurId")) assertTrue(k, !s.contains(k)); assertTrue(ac(b)["meta.json"]!!.contains(kur))
        Db.setFlagStr("yedekKlasor", "content://yeni"); Db.setFlagStr("kurId", "baskabir"); yukle(b)
        assertEquals("content://yeni", Db.flagStr("yedekKlasor")); assertEquals("baskabir", Db.flagStr("kurId")); assertEquals("evet", Db.flagStr("kalan"))
    }
    @Test fun bozukYedekAnlasilir() {
        for (i in 1..400) yaz("d_2026%04d".format(i), "{\"dua\":true,\"n\":$i}"); val t = System.nanoTime(); val b = al(); val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue(Backup.saglam(b.inputStream())); assertTrue("yarım kalmış dosya", !Backup.saglam(b.copyOf(b.size / 3).inputStream())); assertTrue(!Backup.saglam("selam".byteInputStream())); assertEquals(400, Backup.gunSay(ctx)); assertTrue("400 günlük yedek $ms ms", ms < 3000)
    }
    /** Klasör seçimi duvar kâğıdı seçimiyle aynı numarayı kullanıyordu: "Temizle" bu yüzden çalışmıyordu */
    @Test fun istekNumaralariAyri() {
        val l = SettingsActivity::class.java.declaredFields.filter { it.name.startsWith("REQ_") }.map { it.isAccessible = true; it.getInt(null) }
        assertTrue("$l", l.size >= 4 && l.distinct().size == l.size && Ozel.ISTEK !in l)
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

    /** Bildirilen hata: yedekten dönünce PDF'ler açılmıyor. Birden çok kitabın hepsi, listeden düşenler ve ikinci yükleme */
    @Test fun bircokKitap() {
        fun yap(i: Int) = java.io.File(ctx.filesDir, "secilen/b$i.pdf").apply { parentFile?.mkdirs(); writeBytes(ByteArray(100 + i)) }.let { android.net.Uri.fromFile(it).toString() }
        val u = listOf(1, 10, 2, 3).map { yap(it) }; val boy = listOf(101L, 110L, 102L, 103L)
        fun liste() = JSONArray(Db.flagStr("readerBooks")).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        fun boylar() = liste().map { java.io.File(android.net.Uri.parse(it.getString("u")).path!!).length() }
        Db.setFlagStr("docEski", ""); Db.setFlagStr("readerQuran", JSONObject().put("u", u[3]).put("n", "Mushaf").put("p", 77).toString()); Db.setFlagStr("readerBooks", JSONArray(u.take(3).mapIndexed { i, x -> JSONObject().put("u", x).put("n", "K$i").put("p", i + 5) }).toString())
        val out = java.io.ByteArrayOutputStream(); Backup.write(ctx, out, withDocs = true); java.io.File(ctx.filesDir, "secilen").deleteRecursively(); assertEquals(4, Backup.eksik(ctx).size)
        assertTrue(Backup.restore(ctx, out.toByteArray().inputStream())); assertEquals("hepsi yerinde", boy.take(3), boylar()); assertEquals(listOf(5, 6, 7), liste().map { it.getInt("p") }); assertTrue(Backup.eksik(ctx).isEmpty())
        assertEquals(103L, java.io.File(android.net.Uri.parse(JSONObject(Db.flagStr("readerQuran")).getString("u")).path!!).length())
        // yalnız kitap dosyası, liste boşalmışken: adı ve sayfasıyla döner; ikinci kez yüklenince çoğalmaz
        val k = java.io.ByteArrayOutputStream(); java.util.zip.ZipOutputStream(k).use { z -> java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { g -> while (true) { val e = g.nextEntry ?: break; if (e.name.startsWith("prefs/") || e.name.startsWith("files/")) continue; z.putNextEntry(java.util.zip.ZipEntry(e.name)); g.copyTo(z); z.closeEntry() } } }
        Db.setFlagStr("readerBooks", "[]"); Db.setFlagStr("readerQuran", ""); Db.setFlagStr("docEski", ""); assertTrue(Backup.restore(ctx, k.toByteArray().inputStream()))
        assertEquals(listOf("K0", "K1", "K2"), liste().map { it.getString("n") }.sorted()); assertEquals(boy.take(3).sorted(), boylar().sorted()); assertEquals(77, JSONObject(Db.flagStr("readerQuran")).getInt("p"))
        assertTrue(Backup.restore(ctx, k.toByteArray().inputStream())); assertEquals("çoğalmaz", 3, liste().size); assertTrue(Backup.eksik(ctx).isEmpty()); assertEquals("artık kopya kalmaz", 4, java.io.File(ctx.filesDir, "docs").listFiles()!!.size)
        Db.setFlagStr("readerBooks", "[]"); Db.setFlagStr("readerQuran", ""); Db.setFlagStr("docEski", ""); java.io.File(ctx.filesDir, "docs").deleteRecursively()
    }

    @Test fun garbageIsRejected() = org.junit.Assert.assertFalse(Backup.restore(ctx, java.io.ByteArrayInputStream("selam".toByteArray())))
}
