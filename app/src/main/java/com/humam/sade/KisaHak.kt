package com.humam.sade

import android.app.Activity

/**
 * Günlük kısa video sınırı (Reels, Shorts, TikTok birlikte). Süreyle konur: sosyal medya süresinin yarısı, üçte biri ya da kişinin yazdığı dakika;
 * oran seçilirse sosyal medya süresi azaldıkça bu da azalır. Yanında kaç video ettiği, kişinin kendi hızıyla yazar.
 * Dolunca bir daha kaydıran uygulamadan çıkarılır; mesaj için yeniden açabilir. Azaltmak hemen, artırmak yarın geçerli olur.
 * Medyacının iş için izledikleri buna girmez: onların süresi ayrı işler.
 */
object KisaHak {
    /** Tek sayıda saklanır: 1–500 video sayısı (eski sınırlar) · 1000 + dakika · 2000 + sosyal medya süresinin yüzdesi */
    const val DK = 1000; const val ORAN = 2000
    const val YARISI = ORAN + 50; const val UCTEBIR = ORAN + 33
    var hak: Int
        get() = Db.flagInt("kvHak")
        set(v) { Db.setFlagInt("kvHak", sinir(v)); runCatching { FocusService.poke() } }
    private fun sinir(v: Int) = when { v <= 0 -> 0; v < DK -> v.coerceAtMost(500); v < ORAN -> DK + (v - DK).coerceIn(5, 300); else -> ORAN + (v - ORAN).coerceIn(10, 100) }
    val on: Boolean get() = hak > 0
    /** Süreyle mi (yoksa eski usul video sayısıyla) */
    val sure: Boolean get() = hak >= DK

    /** Oranın hesaplandığı günlük sosyal medya süresi (dk) */
    fun sosyalDk(): Int { val l = Db.catLimit(Auto.SOCIAL); val p = if (Smart.planVar) Smart.profile.socialMin else 0
        return listOf(l, p).filter { it > 0 }.minOrNull() ?: 60 }
    private fun bes(x: Int) = ((x + 2) / 5 * 5).coerceAtLeast(5)
    /** Sınırın dakikası; video sayısıyla konanlar da karşılaştırmak için dakikaya çevrilir */
    fun dkOf(kod: Int, sosyal: Int = sosyalDk()): Int = when { kod <= 0 -> 0; kod < DK -> (kod * saniye() / 60).coerceAtLeast(1); kod < ORAN -> kod - DK; else -> bes(sosyal * (kod - ORAN) / 100) }
    /** Yeni sınır eskisinden gevşek mi */
    fun gevsek(yeni: Int, eski: Int): Boolean = eski > 0 && (yeni == 0 || if (yeni / 1000 == eski / 1000) yeni > eski else dkOf(yeni) > dkOf(eski))

    /** Molada iki katı */
    fun tavan(): Int = (if (sure) dkOf(hak) else hak) * Vicdan.kat
    fun bugunMs(): Long = Db.logDay(Db.today()).optLong("kvMs")
    fun bugun(): Int = if (sure) (bugunMs() / 60_000L).toInt() else Reels.today()
    /** Kalan pay; eksiye düştüyse dolmuştur */
    fun kalanMs(): Long = tavan() * 60_000L - bugunMs()
    /** Kaydırırken üstteki yuvarlak */
    fun balon(): String = if (sure) "${bugun()} / ${tavan()} dk" else "${bugun()} / ${tavan()}"

    class Olcum(val gun: Int, val adet: Int, val dk: Int)
    /** Bugün hariç son 7 günde kısa video izlenen günler: kaç gün, günde ortalama kaç video ve dakika */
    fun olcum(): Olcum {
        val l = (1..7).map { Db.logDay(Gun.key(-it)) }.filter { it.optInt("reels") > 0 }
        if (l.isEmpty()) return Olcum(0, 0, 0)
        return Olcum(l.size, l.sumOf { it.optInt("reels") } / l.size, (l.sumOf { Reels.sureMs(it) } / l.size / 60_000L).toInt())
    }
    /** Bir videoya ortalama kaç saniye bakıyor: son yedi günün ölçümü; yoksa 13 (araştırmalarda 8–18 sn) */
    fun saniye(): Int { val l = (0..7).map { Db.logDay(Gun.key(it)) }; val n = l.sumOf { it.optInt("reelsOlc") }
        return if (n < 50) 13 else (l.sumOf { it.optLong("reelsMs") } / n / 1000L).toInt().coerceIn(4, 60) }
    fun video(dk: Int): Int = (dk * 60 / saniye()).let { if (it >= 20) (it + 5) / 10 * 10 else it }
    fun olcumYazi(o: Olcum): String = "Kısa videoya günde ortalama ${o.adet} video" + (if (o.dk > 0) ", yaklaşık ${if (o.dk >= 60) "${o.dk / 60} sa ${o.dk % 60} dk" else "${o.dk} dk"}" else "") + " gidiyor."
    private fun ad(kod: Int) = when (kod) { YARISI -> "Sosyal medya süremin yarısı"; UCTEBIR -> "Sosyal medya süremin üçte biri"; else -> "" }
    /** "günde 30 dk (yaklaşık 140 video)" */
    fun yazi(kod: Int, sosyal: Int = sosyalDk()): String = if (kod < DK) "günde $kod video" else dkOf(kod, sosyal).let { "günde $it dk (yaklaşık ${video(it)} video)" }

    /** Ana ekranda: üç gün ölçüldüyse ve yarıdan fazlaysa bir kez, "şimdi değil" denirse iki hafta sonra bir kez daha */
    fun sor(a: Activity): Boolean {
        if (on || Vicdan.tam || Db.pinOn || !Db.flag("setupDone") || !Db.flag("tourSeen") || Db.flagInt("kvSor") >= 2) return false
        val g = System.currentTimeMillis() / 86_400_000L; if (g - (Db.flagStr("kvSorGun").toLongOrNull() ?: 0L) < 14) return false
        val o = olcum(); if (o.gun < 3 || o.dk < 15) return false
        Db.setFlagStr("kvSorGun", "$g"); Db.setFlagInt("kvSor", Db.flagInt("kvSor") + 1)
        sec(a, "${olcumYazi(o)}\nGünlük bir sınır koyayım mı?", "Şimdi değil") {}
        return true
    }
    /** Ayarlardan */
    fun ayar(a: Activity, done: () -> Unit) { val o = olcum()
        sec(a, "Günlük kısa video sınırı\n" + (if (o.gun > 0) olcumYazi(o) else "Reels, Shorts ve benzerleri birlikte sayılır.") + if (on) "\nŞu an ${yazi(hak)}. Azaltmak hemen, artırmak yarın başlar." else "", if (on) "Sınırı kaldır" else "Vazgeç") { if (it == 0) { if (on) kur(a, 0, done) } else done() } }
    private fun sec(a: Activity, t: String, son: String, done: (Int) -> Unit) { val l = listOf(YARISI, UCTEBIR)
        a.choose(t, l.map { "${ad(it)}\n${yazi(it)}" } + "Dakikayı kendim yazayım" + son) { w ->
            when { w < l.size -> kur(a, l[w]) { done(l[w]) }
                w == l.size -> a.ask("Kısa video günde kaç dakika?", if (sure) "${dkOf(hak)}" else "") { s -> s.trim().toIntOrNull()?.takeIf { it > 0 }?.let { v -> val k = sinir(DK + v); kur(a, k) { done(k) } } }
                else -> done(0) } } }
    fun kur(a: Activity, v0: Int, done: () -> Unit) { val v = sinir(v0); val g = gevsek(v, hak)
        fun yaz(veli: Boolean) { if (Bekleyen.kisaHak(v, veli)) a.toast("Yarın başlayacak. Vazgeçmek için: Muhasebe") else if (v > 0) a.toast("Kısa video ${yazi(v)}. İzlerken üstte görünür"); done() }
        if (Db.pinOn && g) a.withParent("Kısa video sınırı gevşesin mi?") { yaz(true) } else yaz(false) }
    fun durum(): String = (if (!on) "Yok · bugün ${Reels.today()} video" else if (sure) "Günde ${dkOf(hak)} dk · bugün ${bugun()} dk" else "Günde $hak video · bugün ${bugun()}") +
        (Bekleyen.deger("kvHak", "")?.let { if (it == 0) " · yarın kalkar" else if (it < DK) " · yarından itibaren $it" else " · yarından itibaren ${dkOf(it)} dk" } ?: "")
    fun bittiYazi() = if (sure) "Bugünkü ${tavan()} dk kısa video süren doldu. Bir daha kaydırırsan kapanır." else "Bugünkü ${tavan()} kısa video hakkın doldu. Bir daha kaydırırsan kapanır."
}
