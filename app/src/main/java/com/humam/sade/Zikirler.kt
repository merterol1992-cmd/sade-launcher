package com.humam.sade

/** Eklenebilecek zikirler: Peygamberimizden ﷺ gelen sözler, kaynağıyla. Hedef sayı, hadiste sayı varsa odur; yoksa yalnız öneridir. */
object Zikirler {
    /** sayili: hedef sayı hadiste geçiyor mu */
    class Z(val ad: String, val ar: String, val anlam: String, val kaynak: String, val hedef: Int, val sayili: Boolean = false)
    val LIST = listOf(
        Z("Estağfirullah", "أَسْتَغْفِرُ اللّٰهَ", "Allah'tan bağışlanma dilerim.", "Günde yüz kez istiğfar ederdi · Müslim, Zikir 41 (2702)", 100, true),
        Z("Sübhanallahi ve bihamdihî", "سُبْحَانَ اللّٰهِ وَبِحَمْدِهِ", "Allah'ı hamd ederek tesbih ederim.", "Günde yüz kez · Buhârî, Daavât 65 (6405)", 100, true),
        Z("Salavat", "اللّٰهُمَّ صَلِّ عَلَى مُحَمَّدٍ", "Allah'ım, Muhammed'e salât eyle.", "Bir salavata on rahmet · Müslim, Salât 70 (408)", 100),
        Z("Lâ ilâhe illallâh", "لَا إِلٰهَ إِلَّا اللّٰهُ", "Allah'tan başka ilah yoktur.", "Zikrin en faziletlisi · Tirmizî, Daavât 9 (3383)", 100),
        Z("Sübhânallâhi velhamdülillâhi ve lâ ilâhe illallâhu vallâhu ekber", "سُبْحَانَ اللّٰهِ وَالْحَمْدُ لِلّٰهِ وَلَا إِلٰهَ إِلَّا اللّٰهُ وَاللّٰهُ أَكْبَرُ", "Allah'ı tesbih ederim, hamd O'nadır, O'ndan başka ilah yoktur, O en büyüktür.", "Güneşin doğduğu her şeyden sevimli · Müslim, Zikir 32 (2695)", 33),
        Z("Sübhânallâhi ve bihamdihî, sübhânallâhi'l-azîm", "سُبْحَانَ اللّٰهِ وَبِحَمْدِهِ سُبْحَانَ اللّٰهِ الْعَظِيمِ", "Allah'ı hamd ile tesbih ederim; yüce Allah'ı tesbih ederim.", "Dile hafif, mizanda ağır · Buhârî, Daavât 65 (6406)", 33),
        Z("Lâ havle ve lâ kuvvete illâ billâh", "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللّٰهِ", "Güç ve kuvvet ancak Allah'tandır.", "Cennet hazinelerinden · Buhârî, Daavât 50 (6384)", 33),
        Z("Hasbünallâhu ve ni'me'l-vekîl", "حَسْبُنَا اللّٰهُ وَنِعْمَ الْوَكِيلُ", "Allah bize yeter; O ne güzel vekildir.", "Âl-i İmrân 173; Buhârî, Tefsîr 3/13 (4563)", 33),
        Z("Lâ ilâhe illâ ente sübhâneke innî küntü mine'z-zâlimîn", "لَا إِلٰهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ", "Senden başka ilah yok. Seni tesbih ederim; ben kendime yazık edenlerden oldum.", "Yûnus aleyhisselamın duası · Enbiyâ 87; Tirmizî, Daavât 81 (3505)", 33),
        Z("Yâ Hayyu yâ Kayyûm, bi-rahmetike estağîs", "يَا حَيُّ يَا قَيُّومُ بِرَحْمَتِكَ أَسْتَغِيثُ", "Ey diri olan, her şeyi ayakta tutan! Rahmetinle yardım isterim.", "Bir iş onu sıkınca söylerdi · Tirmizî, Daavât 91 (3524)", 10),
        Z("Rabbi'ğfir lî ve tüb aleyye inneke ente't-tevvâbü'r-rahîm", "رَبِّ اغْفِرْ لِي وَتُبْ عَلَيَّ إِنَّكَ أَنْتَ التَّوَّابُ الرَّحِيمُ", "Rabbim! Beni bağışla, tövbemi kabul et; tövbeleri kabul eden, merhamet eden sensin.", "Bir mecliste yüz kez · Ebû Dâvûd, Vitir 26 (1516)", 100, true),
        Z("Yâ mukallibe'l-kulûb, sebbit kalbî alâ dînik", "يَا مُقَلِّبَ الْقُلُوبِ ثَبِّتْ قَلْبِي عَلَى دِينِكَ", "Ey kalpleri çeviren! Kalbimi dinin üzere sabit kıl.", "Bunu çok söylerdi · Tirmizî, Kader 7 (2140)", 10),
        Z("Sübhânallâhi ve bihamdihî adede halkıhî ve rızâ nefsihî ve zinete arşihî ve midâde kelimâtih", "سُبْحَانَ اللّٰهِ وَبِحَمْدِهِ عَدَدَ خَلْقِهِ وَرِضَا نَفْسِهِ وَزِنَةَ عَرْشِهِ وَمِدَادَ كَلِمَاتِهِ", "Yarattıkları sayısınca, razı olacağı kadar, arşının ağırlığınca ve kelimeleri çokluğunca Allah'ı hamd ile tesbih ederim.", "Sabah üç kez · Müslim, Zikir 79 (2726)", 3, true),
        Z("Sübhânallâh", "سُبْحَانَ اللّٰهِ", "Allah her türlü eksiklikten uzaktır.", "Allah'ın en sevdiği dört sözden · Müslim, Âdâb 12 (2137)", 33),
        Z("Elhamdülillâh", "الْحَمْدُ لِلّٰهِ", "Hamd Allah'a mahsustur.", "Allah'ın en sevdiği dört sözden · Müslim, Âdâb 12 (2137)", 33),
        Z("Allâhu ekber", "اللّٰهُ أَكْبَرُ", "Allah en büyüktür.", "Allah'ın en sevdiği dört sözden · Müslim, Âdâb 12 (2137)", 33))
    fun bul(ad: String): Z? { val n = DuaAr.sade(ad.substringBefore('(')); return LIST.firstOrNull { DuaAr.sade(it.ad) == n } ?: if (Dil.ceviri) LIST.firstOrNull { DuaAr.sade(Dil.t(it.ad)) == n } else null }
    /** Listedeki yeri; yoksa -1. Yazılış farkı (şapka, ek) sayılmaz: "Sübhânallâh" ile "Subhanallah" aynıdır */
    fun yeri(ad: String): Int { val z = DuaAr.zikirOf(ad); val n = DuaAr.sade(ad); return Yol.zikirItems().indexOfFirst { DuaAr.sade(it.first) == n || (z != null && DuaAr.zikirOf(it.first)?.ar == z.ar) } }

    private fun yaz(l: List<Pair<String, Int>>) = Yol.setText("zikir", l.joinToString("\n") { "${it.first} = ${it.second}" })
    /** Sona eklenir. Geçmiş günler o günkü listeyle değerlendirilir: zikir eklemek seriyi bozmaz */
    fun ekle(ad0: String, hedef: Int): Boolean {
        val ad = ad0.replace('=', ' ').replace('\n', ' ').trim(); if (ad.isEmpty() || yeri(ad) >= 0) return false
        val l = Yol.zikirItems()
        for (i in 1..60) { val k = Yol.dayKey(i); val o = Yol.day(k); if (!o.has("g_zikir") && l.indices.any { o.optInt("z$it") > 0 }) Yol.edit(k) { it.put("g_zikir", l.size) } }
        yaz(if (Yol.on("zikir")) l + (ad to hedef.coerceIn(1, 10000)) else listOf(ad to hedef.coerceIn(1, 10000))); if (!Yol.on("zikir")) Ahiret.ekle("zikir"); return true
    }
    fun hedefKoy(i: Int, n: Int) = yaz(Yol.zikirItems().mapIndexed { j, z -> if (j == i) z.first to n.coerceIn(1, 10000) else z })
    /** Çıkarınca sonrakilerin sayıları da kayar (kayıt sıraya bağlı) */
    fun cikar(i: Int): Boolean {
        val l = Yol.zikirItems(); if (l.size < 2 || i !in l.indices) return false
        for (g in 0..60) { val k = Yol.dayKey(g); val o = Yol.day(k); if (l.indices.none { o.has("z$it") }) continue
            Yol.edit(k) { d -> for (j in i until l.size) if (d.has("z${j + 1}")) d.put("z$j", d.optInt("z${j + 1}")) else d.remove("z$j"); val e = d.optInt("g_zikir", 0); if (e > i) d.put("g_zikir", e - 1) } }
        yaz(l.filterIndexed { j, _ -> j != i }); return true
    }
}
