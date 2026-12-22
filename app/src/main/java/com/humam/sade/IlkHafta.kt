package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Kısa kurulumun devamı: ilk gün yalnız telefonun çalışması için şart olanlar sorulur, gerisi ana ekranda günde bir adım.
 * Yalnız kısa kurulumla başlayanlarda (onb4) çalışır; eski kullanıcılarda hiçbir şey değişmez.
 * Yapılmayan adım en çok iki kez önerilir, sonra susar (hepsi Ayarlar'dan her zaman yapılabilir).
 */
object IlkHafta {
    class Adim(val id: String, val text: String, val done: (Context) -> Boolean, val open: (Activity) -> Unit)

    private fun one(id: String): (Activity) -> Unit = { a ->
        a.startActivity(Intent(a, SetupActivity::class.java).putExtra(SetupActivity.ONE, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }

    val ALL = listOf(
        Adim("plan", "Birkaç soruyla planını kur", { Smart.current != null }) { a -> a.startActivity(Intent(a, SmartActivity::class.java)) },
        Adim("loc", "Namaz vakitleri için konumunu bir kez al", { Db.hasLocation }, one("loc")),
        Adim("bildirim", "Ne kadar hatırlatma gelsin, seç", { Db.flag("onbNotifDone") }) { a ->
            a.startActivity(Intent(a, OnbActivity::class.java).putExtra(OnbActivity.PHASE, "notif")) },
        Adim("recents", "\"Tümünü temizle\" kuralları kapatmasın: kartı kilitle", { Db.flag("recentLock") }, one("recents")),
        Adim("amac", "Boş kalan vakit nereye gitsin: kitap, kart, hatim", { Db.flag("amacAsked") }, one("amac")),
        Adim("favs", "Ana ekrandaki uygulamaları düzenle", { Db.flag("favsAsked") }, one("favs")))

    const val MAX = 2

    /** Sıradaki adım: yapılmamış, iki kezden az önerilmiş; en az önerilen önce, eşitse sıradaki */
    fun pick(ids: List<String>, done: Set<String>, shown: Map<String, Int>): String? =
        ids.filter { it !in done && (shown[it] ?: 0) < MAX }.minByOrNull { shown[it] ?: 0 }

    fun active(): Boolean = Db.flag("onb4") && Db.flag("setupDone") && !Db.flag("haftaBitti")

    /** Bugünün adımı: günde bir tane; yapıldıysa o gün yenisi gelmez */
    fun today(ctx: Context): Adim? {
        if (!active()) return null
        val day = Db.today()
        fun ok(a: Adim) = runCatching { a.done(ctx) }.getOrDefault(false)
        if (Db.flagStr("haftaGun") == day) return ALL.firstOrNull { it.id == Db.flagStr("haftaId") }?.takeIf { !ok(it) && !Db.flag("haftaGec_${it.id}") }
        val done = ALL.filter { ok(it) || Db.flag("haftaGec_${it.id}") }.map { it.id }.toSet()
        val id = pick(ALL.map { it.id }, done, ALL.associate { it.id to Db.flagInt("haftaN_${it.id}") })
        if (id == null) { Db.setFlag("haftaBitti", true); return null }
        Db.setFlagStr("haftaGun", day); Db.setFlagStr("haftaId", id); Db.setFlagInt("haftaN_$id", Db.flagInt("haftaN_$id") + 1)
        return ALL.first { it.id == id }
    }

    /** Uzun basınca: bu adım bir daha önerilmez */
    fun skip(id: String) = Db.setFlag("haftaGec_$id", true)
}
