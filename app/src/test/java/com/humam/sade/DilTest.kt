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

    /** Her dilin dosyaları eksiksiz ve kaynakla aynı sırada: sûre adları, meal, günün Arapçası, desteler */
    @Test fun dilDosyalari() {
        for (d in Dil.DILLER.drop(1)) { Dil.secim = d.kod
            val s = Dil.satirlar(ctx, "sure.txt")!!.map { it.split("\t") }; assertEquals(114, s.size); for (i in 0..113) { assertEquals(i + 1, s[i][0].toInt()); assertEquals(Quran.sures[i].count, s[i][3].toInt()) }
            Dil.satirlar(ctx, "meal.txt")?.let { assertEquals(6236, it.size) }
            for (a in ArapcaGunluk.LIST) { assertEquals(a.ar, Kelime.split(a.ar).size, a.words.size); assertTrue(a.anlam.isNotEmpty() && a.ne.isNotEmpty()) }
            for ((k, n, kind) in Kart.LIBRARY) if (Kart.READY.any { it.first == "a:$k" }) { val x = Kart.buildReady(ctx, "a:$k"); assertEquals("${d.kod} $k", Regex("\\((\\d+)\\)").find(n)!!.groupValues[1].toInt(), x.cards.size); assertEquals(kind, x.kind) } }
    }

    @Test fun mealVeSure() {
        Dil.secim = "tr"; Quran.load(ctx); val tr = Quran.tr[0]
        Dil.secim = "en"; assertTrue(Quran.tr[0].startsWith("In the name of Allah")); assertTrue(Quran.mealAd.contains("QuranEnc")); assertEquals("Al-Baqarah", Quran.sures[1].ad); assertEquals("Bakara", Quran.sures[1].name)
        val g = Quran.g(2, 255); for (q in listOf("al-baqarah 255", "baqarah 255", "bakara 255", "2:255", "Al Baqarah 255")) assertEquals(q, g, Quran.parseRef(q))
        assertEquals("Al-Baqarah 255", Dil.t(Quran.ref(g))); assertEquals("Surah Al-Mulk", Dil.t("Mülk suresi")); assertTrue(Quran.search("neither drowsiness").contains(g))
        assertEquals(g..g, EzberUi.parse("Surah Al-Baqarah 255"))
        Dil.secim = "tr"; assertEquals(tr, Quran.tr[0]); assertEquals("Bakara", Quran.sures[1].ad)
    }

    /** Komut İngilizce gider, İngilizce cevap da Türkçe cevap da okunur */
    @Test fun komutVeCevap() {
        Dil.secim = "en"
        val k = Kart.prompt(Kart.GENEL, "photosynthesis", 20, 3); assertTrue(k, Kart.isPrompt(k) && k.contains("photosynthesis") && !Regex("[çğıışÇĞİŞ]").containsMatchIn(k))
        val d = Dua.prompt("my exam", setOf(0), 0); assertTrue(d, Dua.isPrompt(d) && !Regex("[çğıışÇĞİŞ]").containsMatchIn(d))
        assertEquals("Ease in my exam", Dua.parse("Here you are:\nTITLE: Ease in my exam\nO Allah, make it easy for me.").first); assertEquals("Kolaylık", Dua.parse("BAŞLIK: Kolaylık\nAllah'ım kolaylaştır.").first)
        assertEquals(1, Kart.parse("Front | Back\nWhat is water? | H2O", Kart.GENEL).size)
        val dal = Hedef.DALLAR.first { it.k != "nefs" }; val g = listOf("GÜNLÜK", "ZİKİR", "HATIRLAT", "BUGÜN", "ADIM").associateWith { Dil.t(it) }
        val c = "${Dil.t(Hedef.ISARET)}\n${g["ADIM"]} | ${Dil.t(dal.ad)} | Two pages after Fajr | One page after Fajr\n${g["GÜNLÜK"]} | Qur'an | 2\n${g["GÜNLÜK"]} | ${Dil.t("Kitap")} | 5\n${g["ZİKİR"]} | Astaghfirullah | 100\n${g["HATIRLAT"]} | Maghrib\n${g["BUGÜN"]} | Read one page"
        assertTrue(c, Hedef.cevapMi(c)); val p = Hedef.plan(c); assertEquals("Two pages after Fajr" to "One page after Fajr", p.adim[dal.k]); assertTrue(p.kur.toString(), p.kur.containsAll(listOf("kuran=2", "kitap=5")) && p.kur.any { it.startsWith("zikir:") && it.endsWith("=100") }); assertEquals(3, p.vakit); assertEquals("Read one page", p.bugun)
        Hedef.komut().let { assertTrue(it, Hedef.komutMu(it) && !it.contains("{") && !Hedef.cevapMi(it)) }
    }
}
