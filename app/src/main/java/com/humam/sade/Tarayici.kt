package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Tarayıcı türü. İki sınıf:
 *  - Takip edilebilen ([Oturum.URL_BAR]): adres çubuğu okunur; planla beklemeden açılır, içindeki sosyal medya, video, oyun siteleri
 *    kendi uygulamasının kuralına uyar.
 *  - Tanınmayan: hangi sitede olunduğu görülemez. Her saatte aynı: takip edilebilen biri önerilir; gerekirse en çok 5 dk, günde toplam [GUNLUK] dk.
 */
object Tarayici {
    /** Gerekli işaretlenmemiş tanınmayan tarayıcıların günlük toplamı (dk): 5'er dakikayla sınırsız açılmasın */
    const val GUNLUK = 15
    private val ADLAR = listOf("com.android.chrome" to "Chrome", "org.mozilla.firefox" to "Firefox", "com.microsoft.emmx" to "Edge",
        "com.brave.browser" to "Brave", "com.sec.android.app.sbrowser" to "Samsung İnternet", "com.opera.browser" to "Opera")

    /** Yüklü ve takip edilebilen tarayıcılar; seçilmiş olan önce */
    fun yuklu(): List<AppEntry> = Apps.cache.filter { it.pkg in Oturum.URL_BAR && !it.work }.distinctBy { it.pkg }.sortedBy { it.pkg != Db.flagStr("tarayici") }
    fun tercih(): String? = Db.flagStr("tarayici").takeIf { t -> t.isNotEmpty() && Apps.cache.any { it.pkg == t } }
    fun sec(pkg: String) = Db.setFlagStr("tarayici", pkg)
    fun durum(): String = tercih()?.let { t -> Apps.cache.firstOrNull { it.pkg == t }?.sysLabel } ?: "Takip edebildiklerimizden birini seç"

    /** Tanınmayan tarayıcılarda bugün geçen süre (dk) */
    fun bugun(ctx: Context): Int = if (!Usage.granted(ctx)) 0 else (Oturum.browsers(ctx).filter { it !in Oturum.URL_BAR }.sumOf { Usage.todayMs(ctx, it) } / 60_000).toInt()

    fun sor(a: Activity, done: () -> Unit) {
        val y = yuklu()
        a.choose("Tarayıcım\nBunlarda hangi sitede olduğunu görebildiğim için beklemeden açılır. Sosyal medya ve oyun siteleri yine kurallara uyar.",
            y.map { it.sysLabel + if (it.pkg == tercih()) "  ✓" else "" } + "Başka birini yükle") { w ->
            if (w >= y.size) { yukle(a); return@choose }
            sec(y[w].pkg); done(); varsayilan(a, y[w].sysLabel)
        }
    }
    /** Bağlantılar da orada açılsın diye telefonun varsayılanı; bunu yalnız kişi değiştirebilir */
    private fun varsayilan(a: Activity, ad: String) = Pencere(a).setTitle("Bağlantılar da $ad ile açılsın mı?")
        .setMessage("Telefon ayarında \"Tarayıcı uygulaması\" satırından $ad seç. Yoksa mesajlardaki bağlantılar eski tarayıcıda açılır.")
        .setNegativeButton("Şimdi değil", null).setPositiveButton("Ayarı aç") { _, _ -> runCatching { a.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } }.show()
    fun yukle(a: Activity) {
        val l = ADLAR.filter { (p, _) -> Apps.cache.none { it.pkg == p } }
        if (l.isEmpty()) { a.toast("Hepsi yüklü"); return }
        a.choose("Hangisini yükleyelim?", l.map { it.second }) { w ->
            runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${l[w].first}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { a.toast("Mağaza açılamadı") }
        }
    }
}
