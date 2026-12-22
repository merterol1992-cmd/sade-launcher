package com.humam.sade

import android.content.Context
import android.graphics.Typeface

/**
 * Kelime kelime meal: hazır Arapça destesindeki her ifadenin kelimeleri ve Türkçe karşılıkları.
 * Sıra Yol.ARABIC_KURAN ile aynıdır; her satırdaki karşılık sayısı ifadenin kelime sayısına eşittir (KartTest denetler).
 * Olumsuzluk ve bağlaç gibi tek başına çevrilmeyen kelimeler görevleriyle yazılır ("-mez", "-de").
 */
object Kelime {
    private val MEANINGS = listOf(
        "asra, zamana yemin olsun",
        "artık sabır|güzel",
        "Rabbim|bana artır|ilim",
        "şüphesiz|beraber|zorlukla|bir kolaylık",
        "-ince, o zaman|boş kaldın, bitirdin|hemen koyul, yorul",
        "ahiret ise|daha hayırlı|ve daha kalıcı",
        "sizi oyaladı|çoğalma yarışı",
        "ancak, yalnızca|müminler|kardeştir",
        "ve söyleyin|insanlara|güzel (söz)",
        "öyleyse yarışın|hayırlarda",
        "öyleyse beni anın|ben de sizi anayım",
        "şüphesiz|Allah|beraberdir|sabredenlerle",
        "şüphesiz biz|Allah'a aitiz|ve şüphesiz biz|O'na|dönücüleriz",
        "olabilir ki|-meniz (bağlaç)|hoşlanmazsınız|bir şeyden|oysa o|hayırlıdır|sizin için",
        "-mez (olumsuz)|yükümlü tutar|Allah|hiç kimseyi|ancak, başka|gücünün yettiği",
        "Rabbimiz|kabul buyur|bizden",
        "Rabbimiz|bize ver|-da, içinde|dünya|bir iyilik|ve -da|ahiret|bir iyilik",
        "bize yeter|Allah|ve ne güzel|vekildir",
        "her|nefis, can|tadıcıdır|ölümü",
        "ve değildir|hayatı|dünya|ancak, başka|geçimlik|aldanma, aldatma",
        "de ki|geçimliği|dünyanın|azdır",
        "şüphesiz|namaz|-dır (olmuştur)|üzerine|müminler|yazılmış bir farz|vakitleri belirli",
        "ve yardımlaşın|üzerinde|iyilik|ve takva",
        "-me (yasaklama)|üzülürsün|şüphesiz|Allah|bizimle beraberdir",
        "şüphesiz|Allah|-maz (olumsuz)|boşa çıkarır|ecrini, karşılığını|iyilik yapanların",
        "ve değildir|başarım|ancak, başka|Allah ile",
        "bilin ki|anmakla|Allah'ı|huzur bulur|kalpler",
        "andolsun, eğer|şükrederseniz|elbette size artırırım",
        "o şey ki|sizin yanınızdadır|tükenir|ve o şey ki|katındadır|Allah'ın|kalıcıdır",
        "ve de ki|Rabbim|o ikisine merhamet et|gibi|ikisi beni yetiştirdi|küçükken",
        "ve -me (yasaklama)|yürürsün|-de, üzerinde|yeryüzü|böbürlenerek",
        "Rabbim|aç, genişlet|benim için|göğsümü",
        "o gün ki|-maz (olumsuz)|fayda verir|mal|ve ne de|oğullar, evlat",
        "ve -ma (yasaklama)|unutursun|nasibini|-dan|dünya",
        "bana dua edin|karşılık vereyim|size",
        "-meyin (yasaklama)|ümit kesersiniz|-den|rahmeti|Allah'ın",
        "ve O|sizinle beraberdir|nerede|her (pekiştirme)|olursanız",
        "ve kim|tevekkül ederse|-e, üzerine|Allah|O (Allah)|ona yeter",
        "kılacak, verecek|Allah|-den sonra|bir zorluk|bir kolaylık",
        "ve Allah|en hayırlısıdır|rızık verenlerin",
        "her|gün, an|O|-de, içinde|bir iş",
        "o hâlde hangi|nimetlerini|ikinizin Rabbinin|yalanlarsınız",
        "yaklaştı|saat (kıyamet)",
        "ve kıldık|geceyi|bir örtü",
        "ve kıldık|gündüzü|geçim vakti",
        "ve şu ki|yoktur|insan için|ancak, başka|o şey ki|çalıştı",
        "artık kim|yaparsa|ağırlığınca|zerre|bir hayır|onu görür",
        "ve elbette ileride|sana verecek|Rabbin|sen de razı olacaksın",
        "fakat, aksine|tercih ediyorsunuz|hayatını|dünya",
        "sandınız mı|yalnızca (ki)|sizi yarattık|boş yere",
    )

    /** İfadeyi boşluklardan kelimelere ayırır */
    fun split(ar: String): List<String> = ar.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** i. hazır ifadenin kelimeleri ve karşılıkları */
    fun ready(i: Int): List<Pair<String, String>> {
        val m = MEANINGS.getOrNull(i)?.split("|") ?: return emptyList()
        return split(Yol.ARABIC_KURAN[i].ar).zip(m)
    }

    val size get() = MEANINGS.size
    fun count(i: Int) = MEANINGS[i].split("|").size

    /** Düzenleme alanı: her satır "kelime = karşılık" */
    fun toText(w: List<Pair<String, String>>) = w.joinToString("\n") { "${it.first} = ${it.second}" }
    fun fromText(t: String): List<Pair<String, String>> = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
        .map { l -> l.substringBefore("=").trim() to l.substringAfter("=", "").trim() }.filter { it.first.isNotEmpty() }

    /** Arapça değişince kelimeleri yeniden ayırır; daha önce yazılan karşılıklar korunur */
    fun resplit(ar: String, old: List<Pair<String, String>>): List<Pair<String, String>> {
        val left = old.toMutableList()
        return split(ar).map { w ->
            val k = left.indexOfFirst { it.first == w }
            if (k >= 0) left.removeAt(k) else w to ""
        }
    }

    private var tf: Typeface? = null
    /** Harekeli Arapça için yazı tipi (Kur'an metni yüklenmeden de kullanılır) */
    fun font(ctx: Context): Typeface? {
        Quran.font?.let { return it }
        if (tf == null) tf = runCatching { Typeface.createFromAsset(ctx.assets, "quran/AmiriQuran.ttf") }.getOrNull()
        return tf
    }
}
