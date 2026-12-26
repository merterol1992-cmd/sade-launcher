package com.humam.sade

import android.app.Activity

/** Ahiret Yolum'un günlük işleri: "Bugün" sayfası ve girişteki tek hatırlatma. Kayıtlar klasik sayfayla ortaktır */
object Isler {
    val AD = linkedMapOf("kuran" to "Kur'an", "meal" to "Kur'an meali", "zikir" to "Zikir", "hadis" to "Günün hadisi", "arapca" to "Günün Arapçası", "ezber" to "Ezber", "kitap" to "Kitap")
    /** Vakte göre öncelik: 0 sabah … 4 yatsı */
    private val SIRA = listOf(
        listOf("arapca", "kuran", "meal", "zikir", "ezber", "hadis", "kitap"),
        listOf("hadis", "arapca", "meal", "kuran", "zikir", "ezber", "kitap"),
        listOf("arapca", "zikir", "kuran", "hadis", "meal", "ezber", "kitap"),
        listOf("zikir", "hadis", "kuran", "meal", "ezber", "kitap", "arapca"),
        listOf("hadis", "kitap", "zikir", "meal", "ezber", "kuran", "arapca"))

    private fun ezberIs(): List<String> = Yol.ezberler().let { l -> (l.filter { Yol.ezberDue(it) } + l.filter { !it.learned }).map { it.name } }
    fun bitti(k: String, o: org.json.JSONObject = Yol.day()) = Yol.met(k, o) == true
    /** Bugünün listesi: açık olan işler. Mazeret gününde Kur'an, tekrar edecek bir şey yoksa ezber çıkmaz */
    fun liste(): List<String> { val o = Yol.day()
        return AD.keys.filter { k -> Yol.on(k) && Yol.met(k, o) != null && (k != "ezber" || bitti(k, o) || ezberIs().isNotEmpty()) && (k != "hadis" || Yol.hadisToday() != null) } }

    /** "Bugün değil" denen işler, yalnız o gün için */
    private fun susan(): List<String> { val p = Db.flagStr("yvIsSus").split('|'); return if (p.size == 2 && p[0] == Yol.dayKey()) p[1].split(',').filter { it.isNotEmpty() } else emptyList() }
    fun sustur(k: String) = Db.setFlagStr("yvIsSus", "${Yol.dayKey()}|${(susan() + k).distinct().joinToString(",")}")
    val acik: Boolean get() = Db.flag("yvIs", true)

    /** Girişteki tek hatırlatma: (iş, soru mu). Vaktin ilk üç işi sırayla döner; aynı iş bir soruyla, bir kendisiyle gelir */
    fun hatirla(v: Int, no: Int = Db.flagInt("yvIsNo")): Pair<String, Boolean>? {
        if (!acik) return null
        val l = liste(); val s = susan(); val w = SIRA[v.coerceIn(0, 4)].filter { it in l && it !in s && !bitti(it) }.take(3)
        if (w.isEmpty()) return null
        val soru = (if (w.size % 2 == 1) no else no + no / w.size) % 2 == 0
        return w[no % w.size] to soru
    }
    fun soru(k: String) = when (k) {
        "arapca" -> "Bugünkü Arapça ifadeni kullanmaya hazır mısın?"; "hadis" -> "Bugünün hadisini okumaya hazır mısın?"; "zikir" -> "Zikrine hazır mısın?"
        "kuran" -> "Bugünkü Kur'an'ını okumaya hazır mısın?"; "meal" -> "Biraz meal okumaya hazır mısın?"; "ezber" -> "Ezberini tekrar etmeye hazır mısın?"
        else -> "Kitabından birkaç sayfaya hazır mısın?" }
    /** Tek satıra sığan hâli */
    fun kisaSoru(k: String) = when (k) { "arapca" -> "Arapça ifadene"; "hadis" -> "Günün hadisine"; "zikir" -> "Zikrine"; "kuran" -> "Kur'an'a"; "meal" -> "Meal okumaya"; "ezber" -> "Ezber tekrarına"; else -> "Kitabına" } + " hazır mısın?"
    /** İşin kendisi: (Arapça, söz, altındaki küçük satır). Gösterilecek bir şey yoksa ya da hadis kısalmadan sığmıyorsa null: soru gelir */
    fun kendisi(k: String): Triple<String, String, String>? = when (k) {
        "arapca" -> Yol.arabicToday().let { Triple(it.ar, it.anlam, "Bugün bunu nerede söyleyeceksin?") }
        "hadis" -> Yol.hadisToday()?.takeIf { it.first.length <= 120 }?.let { Triple("", "“${it.first}”", it.second) }
        "zikir" -> Yol.zikirItems().getOrNull(zikirSira())?.first?.let { Triple("", DuaAr.soyle(it), DuaAr.zikirOf(it)?.anlam ?: "Şimdi birkaç kere söyle.") }
        "kuran" -> Yol.num("hatimPage", 0).takeIf { it > 0 }?.let { Triple("", "Kur'an'da $it. sayfada kalmıştın.", "Bir sayfa daha?") }
        "meal" -> Yol.num("hatimMPage", 0).takeIf { it > 0 }?.let { Triple("", "Mealde $it. sayfada kalmıştın.", "Bir sayfa daha?") }
        "ezber" -> ezberIs().firstOrNull()?.let { Triple("", it, "Bakmadan okuyabilir misin?") }
        else -> Yol.text("kitapAd").takeIf { it.isNotBlank() }?.let { Triple("", it, "Kaldığın yerden birkaç sayfa?") } }
    /** Sırası gelen zikir: hedefi dolmamış ilki */
    fun zikirSira(o: org.json.JSONObject = Yol.day()): Int = Yol.zikirItems().withIndex().indexOfFirst { (i, z) -> o.optInt("z$i") < z.second }.coerceAtLeast(0)

    /** "Bugün" sayfasındaki küçük satır */
    fun durum(k: String): String { val o = Yol.day(); return when (k) {
        "kuran" -> "${o.optInt("kuran")} / ${Yol.kuranGoal} sayfa"; "meal" -> "${o.optInt("meal")} / ${Yol.mealGoal} sayfa"
        "kitap" -> listOf(Yol.text("kitapAd"), "${o.optInt("kitap")} / ${Yol.kitapGoal} sayfa").filter { it.isNotBlank() }.joinToString(" · ")
        "zikir" -> Yol.zikirItems().withIndex().joinToString("\n") { (i, z) -> "${z.first}  ${o.optInt("z$i")} / ${z.second}" }
        "hadis" -> Yol.hadisToday()?.first?.let { if (it.length > 70) it.take(68).substringBeforeLast(' ') + "…" else it } ?: ""
        "arapca" -> Yol.arabicToday().let { "${it.okunus} · ${it.anlam}" }
        "ezber" -> ezberIs().take(3).joinToString(", "); else -> "" } }

    /** Doğrudan işin kendisini açar; dönüş: başka bir sayfaya geçildi (açan ekran kapanabilir) */
    fun ac(a: Activity, k: String): Boolean = when (k) {
        "kuran" -> { Avlu.yap(a, "kuran"); true }
        "meal" -> { Db.setFlag("kuranPdf", false); QuranText.openMode = 2; Avlu.sayfa(a, MainActivity.P_KURAN); true }
        "ezber" -> { Avlu.iceriden = true; a.startActivity(android.content.Intent(a, EzberActivity::class.java)); false }
        else -> { Avlu.ac(a, "is", k); false } }
}
