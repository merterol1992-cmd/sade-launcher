package com.humam.sade

import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Yıl hedefleri: "Bu yıl nasıl bir kul olmak istiyorum?" ve kulluğun dalları. Yıl aya, ay haftaya, hafta bugüne iner.
 * Ay ve hafta adımı kendi dönemine yazılır; dönem değişince boş gelir ve yeniden sorulur, eskisi silinmez.
 */
object Hedef {
    class Dal(val k: String, val ad: String, val alt: String, val yil: String, val ay: String, val hafta: String)
    val DALLAR = listOf(
        Dal("rab", "Rabbimle", "Namazım, Kur'an'ım, gecem", "Beş vakti vaktinde kılmak", "Sabah namazından sonra bir sayfa", "Üç gece iki rekât"),
        Dal("ilim", "İlim", "Ne öğreneceğim, ne okuyacağım", "Bir siyer, bir akaid kitabı bitirmek", "Kitabın ilk yarısı", "Hafta içi yatmadan üç sayfa"),
        Dal("nefs", "Nefsim", "Bırakmak, düzeltmek istediğim. Yalnız sende kalır", "Adını yazmasan da olur", "Onu tetikleyen saati bilmek", "O saatte abdestli olmak"),
        Dal("aile", "Ailem", "Eşim, çocuklarım, annem babam", "Sofrada telefonsuz bir ev", "Haftada bir akşam yalnız onlara", "Cuma akşamı birlikte Kur'an"),
        Dal("kardes", "Kardeşlerim ve ümmet", "Komşu, akraba, yetim, dava", "Her ay bir yetime el uzatmak", "Küs olduğum biriyle barışmak", "Bir hasta ziyareti"),
        Dal("beden", "Bedenim ve rızkım", "Sağlık, uyku, helal kazanç", "Erken yatıp erken kalkmak", "23:00'te yatakta olmak", "Üç gün yürüyüş"))

    /** Aralık ayında gelecek yıl, yoksa bu yıl */
    fun yil(c: Calendar = Calendar.getInstance()): Int = c.get(Calendar.YEAR) + if (c.get(Calendar.MONTH) == Calendar.DECEMBER) 1 else 0
    fun ayKey(c: Calendar = Calendar.getInstance()): String = String.format(Locale.US, "%d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    fun ayAd(c: Calendar = Calendar.getInstance()): String = java.text.SimpleDateFormat("LLLL", Locale("tr")).format(c.time)
    /** Haftanın pazartesisi */
    fun haftaKey(c0: Calendar = Calendar.getInstance()): String { val c = c0.clone() as Calendar; c.add(Calendar.DAY_OF_MONTH, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7)); return String.format(Locale.US, "%d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)) }

    private fun oku(y: Int = yil()): JSONObject = runCatching { JSONObject(Yol.text("hedef_$y")) }.getOrDefault(JSONObject())
    private fun yaz(f: (JSONObject) -> Unit) { val o = oku(); f(o); Yol.setText("hedef_${yil()}", o.toString()) }

    var cumle: String
        get() = oku().optString("cumle")
        set(v) = yaz { it.put("cumle", v.trim()) }
    /** kat: "yil", "ay", "hafta" */
    private fun anahtar(dal: String, kat: String) = when (kat) { "ay" -> "$dal|ay|${ayKey()}"; "hafta" -> "$dal|hafta|${haftaKey()}"; else -> "$dal|yil" }
    fun al(dal: String, kat: String): String = oku().optString(anahtar(dal, kat))
    fun koy(dal: String, kat: String, v: String) = yaz { val k = anahtar(dal, kat); if (v.isBlank()) it.remove(k) else it.put(k, v.trim()) }
    fun dolu(): List<Dal> = DALLAR.filter { al(it.k, "yil").isNotEmpty() }
    /** Bu dönemin adımları: (dal, metin) */
    fun adimlar(kat: String): List<Pair<Dal, String>> = DALLAR.mapNotNull { d -> al(d.k, kat).takeIf { it.isNotEmpty() }?.let { d to it } }
    /** Yıl hedefi var ama bu ay için adım yazılmamış dallar */
    fun ayBekleyen(): List<Dal> = dolu().filter { al(it.k, "ay").isEmpty() }

    fun sayi(k: String, d: Int): Int = oku().optInt("n_$k", d)
    fun sayiKoy(k: String, v: Int) = yaz { it.put("n_$k", v) }

    /** Sayfa hedefini güne indirir: hafta içi n, hafta sonu 2n. Dönüş: (hafta içi sayfa, kaç hafta pay kalır) */
    fun bol(toplam: Int, haftaIci: Int, haftaSonu: Int): Pair<Int, Int> {
        val birim = (haftaIci + 2 * haftaSonu).coerceAtLeast(1)
        val n = ((toplam + birim - 1) / birim).coerceAtLeast(1)
        return n to ((n * birim - toplam) / (n * 9)).coerceAtLeast(0)
    }
    /** Hedef yılında kalan hafta içi ve hafta sonu günleri */
    fun gunler(c0: Calendar = Calendar.getInstance()): Pair<Int, Int> {
        val y = yil(c0); val c = (c0.clone() as Calendar); if (c.get(Calendar.YEAR) < y) c.set(y, Calendar.JANUARY, 1)
        var a = 0; var b = 0
        while (c.get(Calendar.YEAR) == y) { if (c.get(Calendar.DAY_OF_WEEK).let { it == Calendar.SATURDAY || it == Calendar.SUNDAY }) b++ else a++; c.add(Calendar.DAY_OF_MONTH, 1) }
        return a to b
    }

    // ---------------------------------------------------------------- yapay zekâ ile bölme (komut kopyalanır, cevap yapıştırılır)

    const val ISARET = "HEDEF PLANI"
    /** "Nefsim" dalı komuta hiç girmez */
    fun komut(): String {
        val d = dolu().filter { it.k != "nefs" }
        return "Bir Müslüman olarak ${yil()} yılı hedeflerimi küçük adımlara böl. Az ama devamlı, gerçekçi ve yoğun bir hayata sığacak adımlar öner; hafta içi ile hafta sonunu ayır.\n\n" +
            (if (cumle.isNotEmpty()) "Bu yıl olmak istediğim kişi: $cumle\n\n" else "") + "Hedeflerim:\n" + d.joinToString("\n") { "- ${it.ad}: ${al(it.k, "yil")}" } +
            "\n\nCevabı yalnız şu biçimde ver, başka açıklama yazma. İlk satır: $ISARET. Sonra her hedef için tek satır:\nBaşlık | bu ayın adımı | bu haftanın adımı\nBaşlıkları aynen kullan: ${d.joinToString(", ") { it.ad }}. Her adım en çok 8 kelime olsun."
    }
    fun cevapMi(s: String) = s.contains(ISARET) && !s.contains("Hedeflerim:") && coz(s).isNotEmpty()
    /** dal → (ay, hafta) */
    fun coz(s: String): Map<String, Pair<String, String>> = s.lines().mapNotNull { l ->
        val p = l.trim().trim('|').split('|').map { it.trim().trim('*', '-', '•', ' ') }
        val d = p.firstOrNull()?.lowercase(Locale("tr"))?.let { a -> DALLAR.firstOrNull { it.ad.lowercase(Locale("tr")) == a } }
        if (d == null || d.k == "nefs" || p.size < 3 || p[1].isEmpty()) null else d.k to (p[1] to p[2])
    }.toMap()
}
