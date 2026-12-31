package com.humam.sade

/**
 * Günün hikâyesindeki vurucu sayfalar: her biri o günün kendi sayısından çıkan tek cümle. Esprili ama vakarlı; kişiyle değil telefonla şakalaşır.
 * Söyleyecek bir şey yoksa sayfa çıkmaz. En çok üç ayna, bir de iyi haber; hikâye hep iyi haberle biter. İbadetle ilgili söz yoktur.
 */
object GunHikaye {
    class Laf(val ust: String, val buyuk: String, val soz: String)
    /** dakika cinsinden; kilit ve vazgec adet; saat: saat başına dakika (0-23) */
    class Veri(val oyalayan: Int, val enCok: String?, val enCokDk: Int, val kilit: Int, val saat: IntArray, val reels: Int, val vazgec: Int, val fark: Int?)

    fun veri(o: GunSonu.Ozet, d: Gunluk.Day?): Veri = Veri(d?.perApp?.filter { Auto.kindOf(it.key) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }?.values?.sum()?.let { (it / 60_000L).toInt() } ?: o.sosyal,
        o.enCok, o.enCokDk, d?.unlocks ?: 0, IntArray(24) { ((d?.hours?.get(it) ?: 0L) / 60_000L).toInt() }, o.reelsN, o.vazgec, o.fark)

    /** gun: aynı söz üst üste gelmesin diye günün sayısı */
    fun laflar(v: Veri, gun: Int): List<Laf> { fun sec(vararg s: String) = s[Math.floorMod(gun, s.size)]
        val ayna = ArrayList<Pair<Int, Laf>>(); val iyi = ArrayList<Laf>()
        val sayfa = v.oyalayan / 2
        if (v.oyalayan >= 40) ayna += v.oyalayan to Laf("KİTAP HESABI", "$sayfa sayfa", sec(
            "Sosyal medya, video ve oyunda geçen ${GunSonu.dur(v.oyalayan)}, yaklaşık bu kadar sayfa kitap ederdi. Kitap küsmedi, hâlâ rafta bekliyor.",
            "${GunSonu.dur(v.oyalayan)} kaydırdın; okusaydın yaklaşık bu kadar sayfa ilerlerdin. İkisi de aynı parmakla yapılıyor."))
        val acik = v.saat.count { it > 0 }; val ara = if (v.kilit > 0) acik * 60 / v.kilit else 0
        if (v.kilit >= 40 && acik >= 4 && ara in 1..30) ayna += (70 - ara) to Laf("AÇ, BAK, KAPAT", "${v.kilit} kez", sec(
            "Kullandığın saatlerde ortalama $ara dakikada bir telefonu açtın. Çaydanlığa bu kadar bakılsa su utanıp kaynardı.",
            "Ortalama $ara dakikada bir “bir şey var mı?” diye baktın. Telefonun cevabı hep aynı: olsaydı söylerdim."))
        val gece = (0..3).sumOf { v.saat[it] }
        if (gece >= 20) ayna += (gece + 40) to Laf("GECE YARISINDAN SONRA", GunSonu.dur(gece), sec(
            "Uyku kapıya kadar geldi, telefonu açık görünce rahatsız etmek istemedi.",
            "Şehir uyudu, telefon uyumadı; sana da nöbet yazdı. Bu gece nöbeti ona bırak."))
        val s = (4..23).maxByOrNull { v.saat[it] } ?: 20
        if (v.saat[s] >= 30) ayna += v.saat[s] to Laf("EN YOĞUN SAAT", "$s:00", sec(
            "Bu saatte ${v.saat[s]} dakika telefondaydın. Telefon mesaiye kalmış, faturası sana kesilmiş.",
            "Bir saatin ${v.saat[s]} dakikası ekranda geçti. Geriye kalan ${(60 - v.saat[s]).coerceAtLeast(0)} dakika da herhâlde şarj aradı."))
        if (v.reels >= 20) ayna += (30 + v.reels / 2) to Laf("KISA VİDEO", "${v.reels} video", sec(
            "Kaçını hatırlıyorsun? Üç tanesini sayabilirsen hafızana maşallah.",
            "Her biri “sadece on beş saniye” dedi. Hepsi aynı şeyi söyledi, hepsi de sözünde durmadı."))
        if (v.fark != null && v.fark <= -20) iyi += Laf("İYİ HABER", GunSonu.dur(-v.fark), sec("Önceki günden bu kadar az. Telefon biraz alınmış olabilir; alışır.", "Önceki günden bu kadar az. Bu vakit telefondan alındı, asıl sahibine verildi."))
        if (v.vazgec >= 1) iyi += Laf("KAPIDAN DÖNDÜN", "${v.vazgec} kez", sec("Açacaktın, vazgeçtin. Kimse görmedi, kimse alkışlamadı; kıymeti de biraz orada.", "Elin gitti, sen gitmedin. Küçük görünür, birikince alışkanlık olur."))
        if (v.oyalayan < 10 && acik > 0) iyi += Laf("SESSİZ GÜN", "${v.oyalayan} dk", sec("Sosyal medya seni aradı, bulamadı. Merak etmesin, iyisin.", "Kaydırılacak çok şey vardı, kaydırmadın. Dünya da yerinde duruyor."))
        return ayna.sortedByDescending { it.first }.take(3).map { it.second } + iyi.take(1) }
}
