package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Başka uygulamaların hiç açılmayan bildirimleri: say, öner; kendimiz kapatmayız.
 * Bizim bildirimlerimiz sayılmaz (hadis ya da dua dokunmadan da okunur). Mesaj, telefon, banka ve öncelikli uygulamalar önerilmez:
 * onların bildirimi dokunmadan da işe yarar.
 */
object BildirimOneri {
    private val last = HashMap<String, Long>()
    /** Aynı bildirimin güncellenmesi (indirme çubuğu, erteleme dönüşü) yeniden sayılmaz */
    fun posted(pkg: String, key: String, post: Long) {
        val b = last[key]; if (b != null && post - b < 10 * 60_000L) return
        if (last.size > 400) last.clear()
        last[key] = post; Db.logInc("nb:$pkg")
    }
    fun clicked(pkg: String) = Db.logInc("nc:$pkg")

    fun oner(posted: Int, clicked: Int, usedMin: Int) = posted >= 15 && clicked == 0 && usedMin < 20

    private val KORU = listOf("bank", "ziraat", "garanti", "akbank", "ykb", "yapikredi", "denizbank", "kuveyt", "albaraka", "enpara", "papara", "fintech", "wallet", "authenticator", "edevlet", "turkiye.gov", "eczane", "saglik", "enabiz", "calendar", "alarm", "sms", "cargo", "kargo")
    fun protectedPkg(pkg: String) = KORU.any { it in pkg.lowercase() }

    class Item(val pkg: String, val n: Int)
    /** Arka planda çağır: son 14 gün */
    fun list(ctx: Context): List<Item> {
        val c = java.util.Calendar.getInstance(); val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        val n = HashMap<String, Int>(); val k = HashMap<String, Int>()
        repeat(14) {
            val o = Db.logDay(f.format(c.time)); c.add(java.util.Calendar.DAY_OF_MONTH, -1)
            for (key in o.keys()) when { key.startsWith("nb:") -> n.merge(key.drop(3), o.optInt(key), Int::plus); key.startsWith("nc:") -> k.merge(key.drop(3), o.optInt(key), Int::plus) }
        }
        val used = HashMap<String, Long>()
        for (i in 1..7) Gunluk.stored(ctx, i)?.perApp?.forEach { (p, ms) -> used.merge(p, ms, Long::plus) }
        return n.filter { (p, x) -> oner(x, k[p] ?: 0, ((used[p] ?: 0L) / 60_000).toInt()) && !Db.flag("nbIgn_$p") && Db.cfg(p).notif == 0 &&
            !Kapi.isMsg(p) && !Advice.excluded(ctx, p) && !protectedPkg(p) && !protectedPkg(Apps.labelOf(ctx, p)) }
            .map { Item(it.key, it.value) }.sortedByDescending { it.n }.take(3)
    }

    fun menu(a: Activity, i: Item, done: () -> Unit) = a.choose("${Apps.labelOf(a, i.pkg)}\n${i.n} bildirim geldi, hiçbirini açmadın.",
        listOf("Bildirimini kapat (telefonun ayarı açılır)", "Kapatma, hep bekletilenlere koy", "Böyle kalsın")) { w ->
        when (w) {
            0 -> runCatching { a.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, i.pkg)) }
            1 -> { Db.edit(i.pkg) { it.notif = 2 }; a.toast("Artık bekletilenlere düşer") }
        }
        Db.setFlag("nbIgn_${i.pkg}", true); done()
    }
}
