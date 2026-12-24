package com.humam.sade

import android.content.Context

/** Ana ekranın düzeni: hangi parça açık, hangi sırada; tarih biçimi; araç kısayolları. Saat ve "kurallar çalışmıyor" uyarısı hep yerinde. */
object Ev {
    val ADLAR = linkedMapOf("vakit" to "Namaz vakti", "durum" to "Durum satırı", "gorev" to "Sıradaki görev", "devam" to "Devam et", "uygulama" to "Uygulamalar", "arac" to "Araçlar", "soz" to "Söz kartı")
    const val EN_COK_ARAC = 4

    fun sira(): List<String> = Sirala.order("evSira", ADLAR.keys.toList())
    fun siraYaz(l: List<String>) = Sirala.save("evSira", l)
    fun acik(id: String): Boolean = if (id == "soz") Db.flag("quoteCard", true) else !Db.flag("evGizli_$id")
    fun setAcik(id: String, v: Boolean) = if (id == "soz") Db.setFlag("quoteCard", v) else Db.setFlag("evGizli_$id", !v)
    /** Değişince ana ekran yeniden kurulur */
    fun iz(): String = sira().joinToString(",") { it + if (acik(it)) "1" else "0" } + "/" + tarih + "/" + stil

    val TARIH = listOf("Miladi ve hicri", "Yalnız miladi", "Yalnız hicri")
    var tarih: Int
        get() = Db.flagInt("evTarih").coerceIn(0, 2)
        set(v) = Db.setFlagInt("evTarih", v)
    /** Araçların görünümü: 0 simge şeridi, 1 canlı kart */
    val STIL = listOf("Şerit", "Kart")
    var stil: Int
        get() = Db.flagInt("evStil").coerceIn(0, 1)
        set(v) = Db.setFlagInt("evStil", v)
    // uygulamalar ve araçlar aynı listede saklanır, ana ekranda iki ayrı parçadır
    fun uygulamalar(): List<String> = Db.favorites.filter { !it.startsWith("tool:") }
    fun secili(): List<String> = Db.favorites.filter { it.startsWith("tool:") }.take(EN_COK_ARAC)
    fun uygulamaYaz(l: List<String>) { Db.favorites = l + secili() }
    fun aracYaz(l: List<String>) { Db.favorites = uygulamalar() + l.take(EN_COK_ARAC) }
    fun hicri(): String = runCatching { Yol.hijri().let { (d, m, _) -> "$d ${Yol.HIJRI_MONTHS[m]}" } }.getOrDefault("")

    // ---- araç kısayolları: sık kullanılanların arasında "tool:" ile durur
    private val SABIT = linkedMapOf("tool:gorev" to "Görevler", "tool:kitap" to "Kitap", "tool:kuran" to "Kur'an", "tool:kart" to "Kartlar", "tool:fikir" to "Notlar ve fikirler", "tool:favori" to "Favori sözler", "tool:yol" to "Ahiret Yolum", "tool:muhasebe" to "Muhasebe")
    /** Eklenebilecek araçlar: sabitler, her pano, her deste */
    fun araclar(ctx: Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>(); SABIT.forEach { (k, v) -> out += k to v }
        runCatching { Boards.load(ctx); Boards.list.forEach { out += "tool:pano:${it.id}" to "Pano · ${it.name}" } }
        runCatching { Kart.init(ctx); Kart.decks.filter { !it.archived }.forEach { out += "tool:deste:${it.id}" to "Deste · ${it.name}" } }
        return out
    }
    fun ad(ctx: Context, key: String): String? = SABIT[key] ?: araclar(ctx).firstOrNull { it.first == key }?.second
    fun simge(key: String): String = when { key.startsWith("tool:pano:") -> "pano"; key.startsWith("tool:deste:") -> "kart"; else -> key.removePrefix("tool:") }

    class Bilgi(val ad: String, val alt: String = "", val oran: Float = -1f, val rozet: Int = 0)
    /** Kartta görünen: nerede kalındı, kaç iş bekliyor */
    fun bilgi(ctx: Context, key: String): Bilgi? {
        val ad = ad(ctx, key)?.substringAfter("· ") ?: return null
        return runCatching { when {
            key == "tool:gorev" -> Goals.todayOpen(ctx).let { Bilgi(ad, if (it > 0) "bugün $it iş" else "bugün iş yok", rozet = it) }
            key == "tool:kart" -> Kart.dueCount().let { Bilgi(ad, if (it > 0) "$it tekrar bekliyor" else "bugünlük tamam", rozet = it) }
            key == "tool:kuran" -> { val d = if (Db.flag("kuranPdf")) runCatching { org.json.JSONObject(Db.flagStr("readerQuran")) }.getOrNull() else null
                if (d != null) { val c = d.optInt("c"); val p = d.optInt("p") + 1; Bilgi(ad, "sayfa $p", if (c > 0) p / c.toFloat() else -1f) }
                else { val p = Db.flagInt("qtPage").coerceAtLeast(1); Bilgi(ad, "sayfa $p", p / 604f) } }
            key == "tool:kitap" -> { val a = org.json.JSONArray(Db.flagStr("readerBooks").ifEmpty { "[]" })
                val d = (0 until a.length()).map { a.getJSONObject(it) }.maxByOrNull { it.optLong("at") }
                if (d == null) Bilgi(ad, "kitap ekle") else if (d.optString("t") == "epub") { val n = d.optInt("chs"); val b = d.optInt("ch") + 1; Bilgi(d.optString("n"), if (n > 0) "bölüm $b / $n" else "başlanmadı", if (n > 0) b / n.toFloat() else -1f) }
                else { val c = d.optInt("c"); val p = d.optInt("p") + 1; Bilgi(d.optString("n"), if (c > 0) "sayfa $p / $c" else "sayfa $p", if (c > 0) p / c.toFloat() else -1f) } }
            key.startsWith("tool:deste:") -> { val d = Kart.decks.first { "tool:deste:${it.id}" == key }; val n = Kart.dueIn(d); Bilgi(ad, if (n > 0) "$n kart bekliyor" else "bugünlük tamam", rozet = n) }
            key.startsWith("tool:pano:") -> Bilgi(ad, "pano")
            else -> Bilgi(ad)
        } }.getOrDefault(Bilgi(ad))
    }

    /** Sıradaki görev: bugünün bitmemiş işlerinden saati en yakın olan; saatli yoksa listedeki ilki */
    fun siradaki(ctx: Context): GoalTask? {
        Goals.load(ctx)
        val l = Goals.today().filter { !it.done && it.text.isNotBlank() }
        return l.filter { it.at > 0L }.minByOrNull { it.at } ?: l.firstOrNull()
    }
    fun bitir(ctx: Context, t: GoalTask) { t.done = true; t.doneDay = Db.today(); Goals.save(); Reminders.cancel(ctx, t.id) }
}
