package com.humam.sade

import android.app.Activity

/**
 * Günlük kısa video sınırı (Reels, Shorts…), video sayısıyla. İsteğe bağlıdır; önce birkaç gün sayılır, sonra ölçüme göre önerilir.
 * Dolunca bir daha kaydıran uygulamadan çıkarılır; mesaj için yeniden açabilir. Azaltmak hemen, artırmak yarın geçerli olur.
 * Medyacının iş için izledikleri buna girmez: onların süresi ayrı işler.
 */
object KisaHak {
    var hak: Int
        get() = Db.flagInt("kvHak")
        set(v) { Db.setFlagInt("kvHak", v.coerceIn(0, 500)); runCatching { FocusService.poke() } }
    val on: Boolean get() = hak > 0
    /** Molada iki katı */
    fun tavan(): Int = hak * Vicdan.kat
    fun bugun(): Int = Reels.today()

    class Olcum(val gun: Int, val adet: Int, val dk: Int)
    /** Bugün hariç son 7 günde kısa video izlenen günler: kaç gün, günde ortalama kaç video ve dakika */
    fun olcum(): Olcum {
        val l = (1..7).map { Db.logDay(Gun.key(-it)) }.filter { it.optInt("reels") > 0 }
        if (l.isEmpty()) return Olcum(0, 0, 0)
        return Olcum(l.size, l.sumOf { it.optInt("reels") } / l.size, (l.sumOf { Reels.sureMs(it) } / l.size / 60_000L).toInt())
    }
    /** Ölçülenin yarısı ve üçte biri; ölçüm yoksa bilinen basamaklar */
    fun oneri(adet: Int): List<Int> = if (adet < 10) listOf(30, 20, 10) else listOf(adet * 2 / 3, adet / 2, adet / 4).map { (it / 5 * 5).coerceAtLeast(5) }.distinct()
    fun olcumYazi(o: Olcum): String = "Kısa videoya günde ortalama ${o.adet} video" + (if (o.dk > 0) ", yaklaşık ${if (o.dk >= 60) "${o.dk / 60} sa ${o.dk % 60} dk" else "${o.dk} dk"}" else "") + " gidiyor."

    /** Ana ekranda: üç gün ölçüldüyse ve sayı yüksekse bir kez, "şimdi değil" denirse iki hafta sonra bir kez daha */
    fun sor(a: Activity): Boolean {
        if (on || Vicdan.tam || Db.pinOn || !Db.flag("setupDone") || !Db.flag("tourSeen") || Db.flagInt("kvSor") >= 2) return false
        val g = System.currentTimeMillis() / 86_400_000L; if (g - (Db.flagStr("kvSorGun").toLongOrNull() ?: 0L) < 14) return false
        val o = olcum(); if (o.gun < 3 || o.adet < 15) return false
        Db.setFlagStr("kvSorGun", "$g"); Db.setFlagInt("kvSor", Db.flagInt("kvSor") + 1)
        sec(a, "${olcumYazi(o)}\nGünlük bir sınır koyayım mı?", oneri(o.adet), "Şimdi değil") {}
        return true
    }
    /** Ayarlardan */
    fun ayar(a: Activity, done: () -> Unit) { val o = olcum()
        sec(a, "Günlük kısa video sınırı\n" + (if (o.gun > 0) olcumYazi(o) else "Reels, Shorts ve benzerleri birlikte sayılır.") + if (on) "\nŞu an günde $hak. Azaltmak hemen, artırmak yarın başlar." else "", (oneri(o.adet) + hak).filter { it > 0 }.distinct().sortedDescending(), if (on) "Sınırı kaldır" else "Vazgeç") { if (it == 0) { if (on) kur(a, 0, done) } else done() } }
    private fun sec(a: Activity, t: String, l: List<Int>, son: String, done: (Int) -> Unit) = a.choose(t, l.map { "Günde $it video" } + "Kendim yazayım" + son) { w ->
        when { w < l.size -> kur(a, l[w]) { done(l[w]) }
            w == l.size -> a.ask("Günde kaç kısa video?", if (on) "$hak" else "") { s -> s.trim().toIntOrNull()?.takeIf { it > 0 }?.let { v -> kur(a, v) { done(v) } } }
            else -> done(0) } }
    fun kur(a: Activity, v0: Int, done: () -> Unit) { val v = v0.coerceIn(0, 500); val gevsek = on && (v == 0 || v > hak)
        fun yaz(veli: Boolean) { if (Bekleyen.kisaHak(v, veli)) a.toast("Yarın başlayacak. Vazgeçmek için: Muhasebe") else if (v > 0) a.toast("Günde $v kısa video. Sayısı izlerken üstte görünür"); done() }
        if (Db.pinOn && gevsek) a.withParent("Kısa video sınırı gevşesin mi?") { yaz(true) } else yaz(false) }
    fun durum(): String = (if (on) "Günde $hak video · bugün ${bugun()}" else "Yok · bugün ${bugun()} video") + (Bekleyen.deger("kvHak", "")?.let { if (it == 0) " · yarın kalkar" else " · yarından itibaren $it" } ?: "")
    fun bittiYazi() = "Bugünkü ${tavan()} kısa video hakkın doldu. Bir daha kaydırırsan kapanır."
}
