package com.humam.sade

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout

/** Ana ekranın düzeni: hangi parça açık, hangi sırada; tarih biçimi; araç kısayolları. Saat ve "kurallar çalışmıyor" uyarısı hep yerinde. */
object Ev {
    val ADLAR = linkedMapOf("vakit" to "Namaz vakti", "durum" to "Durum satırı", "gorev" to "Sıradaki görev", "devam" to "Devam et", "uygulama" to "Uygulamalar ve araçlar", "soz" to "Söz kartı")
    private val ACIKLAMA = mapOf("durum" to "Mod, bildirim ve Ahiret Yolum özeti", "gorev" to "Görev varsa görünür", "devam" to "Yarım kalan kitap, pano ya da kart")
    fun aciklama(id: String) = ACIKLAMA[id]
    const val EN_COK_ARAC = 4

    fun sira(): List<String> = Sirala.order("evSira", ADLAR.keys.toList())
    fun siraYaz(l: List<String>) = Sirala.save("evSira", l)
    fun acik(id: String): Boolean = if (id == "soz") Db.flag("quoteCard", true) else !Db.flag("evGizli_$id")
    fun setAcik(id: String, v: Boolean) = if (id == "soz") Db.setFlag("quoteCard", v) else Db.setFlag("evGizli_$id", !v)
    /** Değişince ana ekran yeniden kurulur */
    fun iz(): String = sira().joinToString(",") { it + if (acik(it)) "1" else "0" } + "/" + tarih

    val TARIH = listOf("Miladi ve hicri", "Yalnız miladi", "Yalnız hicri")
    var tarih: Int
        get() = Db.flagInt("evTarih").coerceIn(0, 2)
        set(v) = Db.setFlagInt("evTarih", v)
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
    fun alt(ctx: Context, key: String): String = runCatching { when (key) {
        "tool:gorev" -> Goals.todayOpen(ctx).let { if (it > 0) "$it iş" else "araç" }
        "tool:kart" -> Kart.dueCount().let { if (it > 0) "$it tekrar" else "araç" }
        else -> "araç"
    } }.getOrDefault("araç")

    /** Sıradaki görev: bugünün bitmemiş işlerinden saati en yakın olan; saatli yoksa listedeki ilki */
    fun siradaki(ctx: Context): GoalTask? {
        Goals.load(ctx)
        val l = Goals.today().filter { !it.done && it.text.isNotBlank() }
        return l.filter { it.at > 0L }.minByOrNull { it.at } ?: l.firstOrNull()
    }
    fun bitir(ctx: Context, t: GoalTask) { t.done = true; t.doneDay = Db.today(); Goals.save(); Reminders.cancel(ctx, t.id) }
}

/** Ana ekranı düzenle: boş yere basılı tutunca ya da Ayarlar'dan */
class EvActivity : PageActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); ciz() }

    private fun ciz() {
        col.removeAllViews()
        title("Ana ekranı düzenle")
        section("Parçalar")
        note("Anahtarla aç ya da kapat, oklarla yerini değiştir. Saat ve kural uyarıları hep görünür.")
        val s = Ev.sira()
        s.forEachIndexed { i, id ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
            val ac = Ev.acik(id)
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(Ev.ADLAR[id]!!, 17f, if (ac) Look.fg else Look.dim))
                Ev.aciklama(id)?.let { addView(label(it, 12.5f, Look.gray)) }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            fun ok(t: String, ad: String, olur: Boolean, d: Int) = row.addView(label(t, 20f, if (olur) Look.fg else Look.dim).apply {
                contentDescription = "${Ev.ADLAR[id]}: $ad"; setPadding(dp(12), dp(8), dp(12), dp(8))
                if (olur) setOnClickListener { buzz(); val l = s.toMutableList(); l[i] = l[i + d].also { l[i + d] = l[i] }; Ev.siraYaz(l); ciz() }
            })
            ok("↑", "yukarı", i > 0, -1); ok("↓", "aşağı", i < s.size - 1, 1)
            row.addView(android.widget.Switch(this).apply { isChecked = ac; contentDescription = Ev.ADLAR[id]; setOnCheckedChangeListener { _, c -> buzz(); Ev.setAcik(id, c); ciz() } })
            col.addView(row)
        }
        section("Tarih")
        action("${Ev.TARIH[Ev.tarih]}  ›", 17f) { choose("Tarih", Ev.TARIH) { Ev.tarih = it; ciz() } }
        if (Ev.tarih != 1) note("Bugün ${Ev.hicri()}. Hicri tarih hesaplamadır; Diyanet takviminden bir gün farklı olabilir. Düzeltmek için: Ahiret Yolum › Oruç.")
        section("Araçlar")
        val sec = Db.favorites.filter { it.startsWith("tool:") }
        note("Uygulamaların arasında, tek dokunuşla açılır. En çok ${Ev.EN_COK_ARAC} araç: ekran sade kalsın.")
        sec.forEach { k ->
            val ad = Ev.ad(this, k) ?: return@forEach
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(label(ad, 17f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(label("Çıkar", 14f, Look.gray).apply { contentDescription = "$ad: çıkar"; setPadding(dp(12), dp(12), dp(4), dp(12)); setOnClickListener { buzz(); Db.favorites = Db.favorites - k; ciz() } })
            })
        }
        if (sec.size < Ev.EN_COK_ARAC) action("Araç ekle  ›", 17f) {
            val l = Ev.araclar(this).filter { it.first !in sec }
            choose("Hangi araç?", l.map { it.second }) { Db.favorites = Db.favorites + l[it].first; ciz() }
        }
        section("Uygulamalar")
        note("Uygulama eklemek için: uygulama listesinde uygulamaya basılı tut › Favorilere ekle.")
        if (Db.favorites.size > 1) action("Sırala  ›", 17f) {
            val ad = Db.favorites.map { k -> k to (Ev.ad(this, k) ?: Apps.cache.firstOrNull { it.key == k }?.label ?: k.removePrefix("folder:").substringAfterLast('.')) }
            Sirala.sheet(this, "Uygulamalar ve araçlar", ad) { Db.favorites = it; ciz() }
        }
        action("Görünüm: ${Look.FAV_STYLES[Look.favStyle]}  ›", 17f) { choose("Görünüm", Look.FAV_STYLES.toList()) { Db.favStyleRaw = it; ciz() } }
    }
}
