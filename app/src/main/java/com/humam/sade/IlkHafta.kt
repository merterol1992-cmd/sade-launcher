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
    class Adim(val id: String, val text: String, val done: (Context) -> Boolean, val gun: Int = 0, val open: (Activity) -> Unit)

    private fun one(id: String): (Activity) -> Unit = { a ->
        a.startActivity(Intent(a, SetupActivity::class.java).putExtra(SetupActivity.ONE, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }

    val ALL = listOf(
        Adim("plan", "Birkaç soruyla planını kur", { Smart.current != null }) { a -> a.startActivity(Intent(a, SmartActivity::class.java)) },
        // kurulumda sorulmayan iki şey: kendiliğinden yazılan mola doğru mu, bunu neden istiyor
        Adim("mola", "Öğle molan doğru mu, bir bak", { Smart.profile.let { p -> !p.hasWork || p.shift != 0 } || "mola" !in Db.flagStr("planOto").split(',') }, 1) { a -> molaSor(a) },
        Adim("neden", "Bunu neden istiyorsun? Zor anda hatırlatayım", { Smart.myWhy().isNotEmpty() }, 3) { a -> nedenSor(a) },
        Adim("notif", "Bildirimler odak saatinde sessizce beklesin", { NotifService.granted(it) }, 0, one("notif")),
        Adim("loc", "Namaz vakitleri için konumunu bir kez al", { Db.hasLocation }, 0, one("loc")),
        Adim("bildirim", "Ne kadar hatırlatma gelsin, seç", { Db.flag("onbNotifDone") }) { a ->
            a.startActivity(Intent(a, OnbActivity::class.java).putExtra(OnbActivity.PHASE, "notif")) },
        Adim("recents", "\"Tümünü temizle\" kuralları kapatmasın: kartı kilitle", { Db.flag("recentLock") }, 0, one("recents")),
        Adim("amac", "Boş kalan vakit nereye gitsin: kitap, kart, hatim", { Db.flag("amacAsked") }, 0, one("amac")),
        Adim("hitap", "Sana nasıl seslenelim?", { Hitap.chosen() }) { a -> hitapSor(a) },
        Adim("favs", "Ana ekrandaki uygulamaları düzenle", { Db.flag("favsAsked") }, 0, one("favs")))

    /** Plan başlayalı kaç gün oldu; plan yoksa -1 */
    private fun planGun(): Int = (Db.flagStr("planBas").toLongOrNull() ?: 0L).let { if (it <= 0L || Smart.current == null) -1 else ((System.currentTimeMillis() - it) / 86_400_000L).toInt() }
    /** Korumayı ya da sade ana ekranı seçmeyene onların adımı gelmez */
    private fun ilgili(id: String) = when (id) { "plan", "mola", "neden", "recents", "notif" -> Koruma.acik; "favs" -> Koruma.ev; else -> true }
    private fun hitapSor(a: Activity) = a.choose("Sana nasıl seslenelim?", Hitap.OPTIONS.map { it.second }) { i -> val k = Hitap.OPTIONS[i].first
        if (k == "ad") a.ask("Adın", Db.flagStr("userName")) { v -> if (v.isNotBlank()) Hitap.set("ad", v) } else Hitap.set(k) }
    private fun vakti(a: Adim) = a.gun == 0 || planGun() >= a.gun

    private fun molaSor(a: Activity) { val p = Smart.profile; val m = p.breaks.joinToString(", ") { "${Smart.hh(it[0])}–${Smart.hh(it[1])}" }
        fun tamam() = Db.setFlagStr("planOto", Db.flagStr("planOto").split(',').filter { it != "mola" }.joinToString(","))
        Pencere(a).setTitle(if (m.isEmpty()) "Arada molan yok diye yazdım" else "Molanı $m diye yazdım").setMessage("Mola saatlerinde ${p.workName().lowercase(java.util.Locale("tr"))} kuralları işlemez. Doğru mu?")
            .setNegativeButton("Değiştir") { _, _ -> a.startActivity(Intent(a, SmartActivity::class.java).putExtra(SmartActivity.INCE, "mola")) }.setPositiveButton("Doğru") { _, _ -> tamam() }.show() }
    private fun nedenSor(a: Activity) { val l = Smart.GOALS.toList() + "Kendim yazayım"
        a.choose("Bunu neden istiyorsun?", l) { i -> if (i < Smart.GOALS.size) { Db.setFlagStr("myWhy", Smart.GOALS[i]); a.toast("Zor anda hatırlatırım") } else a.ask("Kendi cümlenle", "") { t -> if (t.isNotBlank()) { Db.setFlagStr("myWhy", t.trim().take(140)); a.toast("Zor anda hatırlatırım") } } } }

    const val MAX = 2

    /** Sıradaki adım: yapılmamış, iki kezden az önerilmiş; en az önerilen önce, eşitse sıradaki */
    fun pick(ids: List<String>, done: Set<String>, shown: Map<String, Int>): String? =
        ids.filter { it !in done && (shown[it] ?: 0) < MAX }.minByOrNull { shown[it] ?: 0 }

    fun active(): Boolean = Db.flag("onb4") && Db.flag("setupDone") && !Db.flag("haftaBitti")

    /** Bugünün adımı: günde bir tane; yapıldıysa o gün yenisi gelmez */
    fun today(ctx: Context): Adim? {
        if (!active()) return null
        val day = Db.today()
        fun ok(a: Adim) = !ilgili(a.id) || runCatching { a.done(ctx) }.getOrDefault(false)
        if (Db.flagStr("haftaGun") == day) return ALL.firstOrNull { it.id == Db.flagStr("haftaId") }?.takeIf { !ok(it) && !Db.flag("haftaGec_${it.id}") }
        // vakti gelmemiş adım bugün önerilmez ama liste de bitmiş sayılmaz
        val sonra = ALL.filter { !vakti(it) && !ok(it) }.map { it.id }.toSet()
        val done = ALL.filter { it.id in sonra || ok(it) || Db.flag("haftaGec_${it.id}") }.map { it.id }.toSet()
        val id = pick(ALL.map { it.id }, done, ALL.associate { it.id to Db.flagInt("haftaN_${it.id}") })
        if (id == null) { if (sonra.isEmpty() || Smart.current == null || Koruma.kapali) Db.setFlag("haftaBitti", true); return null }
        Db.setFlagStr("haftaGun", day); Db.setFlagStr("haftaId", id); Db.setFlagInt("haftaN_$id", Db.flagInt("haftaN_$id") + 1)
        return ALL.first { it.id == id }
    }

    /** Uzun basınca: bu adım bir daha önerilmez */
    fun skip(id: String) = Db.setFlag("haftaGec_$id", true)
}
