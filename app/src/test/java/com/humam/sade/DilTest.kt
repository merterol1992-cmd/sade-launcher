package com.humam.sade

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dil: Türkçede hiçbir şey değişmez; İngilizcede tam metin, kalıp, birleşik metin ve büyük harf çevrilir */
class DilTest : DbTestBase() {
    @After fun geri() { Dil.secim = "tr"; Dil.izle = false; Dil.eksik.clear() }

    @Test fun turkcedeDokunmaz() { Dil.secim = "tr"; for (s in listOf("Vazgeç", "15 dk kaldı", "Uyku saatin.")) assertEquals(s, Dil.t(s)); assertFalse(Dil.ceviri) }

    @Test fun ceviri() {
        Dil.secim = "en"; assertTrue(Dil.ceviri)
        val f = ArrayList<String>(); fun e(tr: String, en: String) { if (Dil.t(tr) != en) f += "[$tr] beklenen [$en] çıkan [${Dil.t(tr)}]" }
        e("Vazgeç", "Cancel"); e("15 dk kaldı", "15 min left"); e("Uyku saatin.", "It's your sleep time.")
        e("ARAÇLAR", "TOOLS"); e("sosyal medya", "social media"); e("Neden?  ›", "Why?  ›")
        e("bugün 1 iş", "1 task today"); e("bugün 4 iş", "4 tasks today")
        e("Görünüm: Kart", "Appearance: Card"); e("Aç · 15 dk  ·  7", "Open · 15 min  ·  7")
        e("Bu gece yapay zekâda 12 dk oldu. 18 dk daha rahat girersin; sonra her giriş bekletir.", "Tonight: 12 min in AI apps. 18 more min of easy access; after that every opening makes you wait.")
        e("Bugünkü sosyal medya hakkın doldu (30 dk + 5 dk ek).", "Your social media limit for today is used up (30 min + 5 min extra).")
        e("Kategori (sosyal medya): bekletmeli.", "Category (social media): behind a pause.")
        e("Akıllı plan · Serbest saat · 3 bildirim  ›", "Smart plan · Free time · 3 notifications  ›")
        // Arapça, kişinin yazdığı ve bilinmeyen metin olduğu gibi
        e("سُبْحَانَ اللّٰهِ", "سُبْحَانَ اللّٰهِ"); e("Veli toplantısı afişi", "Veli toplantısı afişi"); e("21:18", "21:18"); e("Bitti: Süt al", "Done: Süt al")
        e("Günlük hak: 12 / 30 dk (plan 30 dk).", "Daily limit: 12 / 30 min (plan 30 min)."); e("1 sa 5 dk", "1 h 5 min"); e("16 Recep", "16 Rajab"); e("Bugün ilk kez  ·  toplam 1 sa 5 dk", "First time today  ·  1 h 5 min in total")
        e("Fiyat \$5: Süt", "Fiyat \$5: Süt"); e("Vazgeç", "Cancel"); assertTrue(f.joinToString("\n"), f.isEmpty())
    }
}
