package com.humam.sade

import android.app.Activity
import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * "Düzgün çalışmıyor mu?": uygulamanın kendi görebildiği eksikler, telefon üreticisinin uygulamaya bildirmediği ayarlar
 * (otomatik başlatma, kendi pil tasarrufu) ve hata raporu. Üretici ayarları okunamadığı için kişiye sorulur, "Yaptım" derse not edilir.
 */
object Sorun {
    /** Uygulamanın kendisinin göremediği ayar */
    class Elle(val id: String, val ad: String, val nasil: String, val durum: (Context) -> Boolean? = { null }, val ac: (Activity) -> Unit)

    private fun marka(vararg k: String) = Build.MANUFACTURER.lowercase().let { m -> k.any { it in m } }

    /** Xiaomi'nin kendi izinleri (10008 otomatik başlatma, 10021 arka planda pencere): bazı sürümlerde okunur; true açık, false kapalı, null bilinmiyor */
    fun miIzin(c: Context, op: Int): Boolean? = if (!Perms.isXiaomi()) null else runCatching {
        val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
        when (m.invoke(c.getSystemService(Context.APP_OPS_SERVICE), op, android.os.Process.myUid(), c.packageName) as Int) { AppOpsManager.MODE_ALLOWED -> true; AppOpsManager.MODE_IGNORED -> false; else -> null } }.getOrNull()

    private fun git(a: Activity, vararg hedef: Pair<String, String>) {
        for ((p, s) in hedef) if (runCatching { a.startActivity(Intent().setComponent(ComponentName(p, s))) }.isSuccess) return
        Perms.openAppInfo(a)
    }
    private fun izin(a: Activity, id: String) = Perms.items(a).firstOrNull { it.id == id }?.open?.invoke(a) ?: Perms.openAppInfo(a)

    fun elle(): List<Elle> {
        val l = ArrayList<Elle>()
        when {
            Perms.isXiaomi() -> {
                l += Elle("mi_auto", "Otomatik başlatma", "Açılan listede \"Sadece Telefon\"u bul, anahtarını aç. Kapalıysa telefon yeniden başlayınca ve arka planda kurallar durur.", { miIzin(it, 10008) }) { izin(it, "mi_auto") }
                l += Elle("mi_battery", "Xiaomi pil tasarrufu", "\"Kısıtlama yok\"u seç. Android'in pil izninden ayrı bir ayardır.") { izin(it, "mi_battery") }
                l += Elle("mi_popup", "Arka planda pencere açma", "Açılan sayfada \"Arka planda çalışırken yeni pencereler açın\" ve \"Kilit ekranında görüntüle\" için \"Her zaman izin ver\"i seç. Kapalıysa bekleme ekranı çıkmaz.", { miIzin(it, 10021) }) { izin(it, "mi_popup") }
            }
            marka("samsung") -> l += Elle("sam_uyku", "Hiç uyumayan uygulamalar", "Samsung, uygulamaları uykuya alıp durdurabilir. Ayarlar › Pil › Arka plan kullanım sınırları › \"Hiç uyumayan uygulamalar\" listesine \"Sadece Telefon\"u ekle.") {
                git(it, "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity", "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity") }
            marka("huawei", "honor") -> l += Elle("hua_auto", "Uygulama başlatma", "Listede \"Sadece Telefon\"u bul, otomatik yönetimi kapat; açılan pencerede üç anahtarı da açık bırak.") {
                git(it, "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity", "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity") }
            marka("oppo", "realme", "oneplus") -> {
                l += Elle("opp_auto", "Otomatik başlatma", "Listede \"Sadece Telefon\"u bul, anahtarını aç.") { git(it, "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity", "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.StartupAppListActivity") }
                l += Elle("opp_pil", "Arka plan etkinliği", "Uygulama bilgisi › Pil kullanımı › \"Arka plan etkinliğine izin ver\"i aç.") { Perms.openAppInfo(it) }
            }
            marka("vivo", "iqoo") -> l += Elle("viv_auto", "Otomatik başlatma", "Listede \"Sadece Telefon\"u bul, anahtarını aç.") { git(it, "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity") }
            else -> l += Elle("pil_sinirsiz", "Pil: kısıtlanmamış", "Uygulama bilgisi › Pil › \"Kısıtlanmamış\"ı seç. Telefonunda \"Otomatik başlatma\" diye bir ayar varsa onu da aç.") { Perms.openAppInfo(it) }
        }
        l += Elle("recents", "Son uygulamalarda kilitle", "\"Tümünü temizle\"ye basınca Sadece Telefon da kapanmasın: kilit kartını aç, son uygulamalarda kilitle.", { if (Db.flag("recentLock")) true else null }) { LockActivity.open(it) }
        return l
    }

    fun yapti(e: Elle) = Db.flag("elle_${e.id}")
    fun yaptiYaz(e: Elle, v: Boolean) = Db.setFlag("elle_${e.id}", v)
    /** true: tamam · false: kapalı görünüyor · null: bilinmiyor ve kişi de işaretlemedi */
    fun durum(c: Context, e: Elle): Boolean? = if (yapti(e)) true else e.durum(c)

    /** Uygulamanın görebildiği eksikler (önce zorunlular) */
    fun eksik(c: Context): List<Perms.Item> = Perms.items(c).filter { it.id != "mi_gesture" && runCatching { it.state(c) }.getOrDefault(Perms.State.UNKNOWN).let { s -> s == Perms.State.MISSING || s == Perms.State.PARTIAL } }.sortedBy { if (it.required) 0 else 1 }

    /** Son üç günde uygulama kaç kez (telefon tarafından, hata vererek) kapandı; Android 11 öncesinde bilinmez */
    fun kapanma(c: Context): Pair<Int, Int> { if (Build.VERSION.SDK_INT < 30) return 0 to 0
        return runCatching { val l = kayitlar(c).filter { System.currentTimeMillis() - it.timestamp < 3 * 86_400_000L }; l.count { it.reason in TELEFON } to l.count { it.reason in HATA } }.getOrDefault(0 to 0) }
    @android.annotation.TargetApi(30) private fun kayitlar(c: Context) = (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getHistoricalProcessExitReasons(null, 0, 30)
    // ApplicationExitInfo: 2 sinyal, 3 bellek, 9 kaynak, 10 kişi/temizleme, 13 diğer · 4-5 çökme, 6 yanıt vermedi
    private val TELEFON = setOf(2, 3, 9, 10, 13); private val HATA = setOf(4, 5, 6)

    /** Ayarların en üstündeki satır */
    fun ozet(c: Context): String { val e = eksik(c).count { it.required }; val s = elle().count { durum(c, it) != true }
        return when { e > 0 -> "$e ayar eksik · birlikte düzeltelim"; s > 0 -> "Telefonunun $s ayarını göremiyorum · doğru mu, birlikte bakalım"; else -> "Her şey yerinde görünüyor · yine de sorun varsa bildir" } }

    val BELIRTI = listOf("Bekleme ekranı çıkmıyor, engellemiyor", "Süreyi yanlış sayıyor ya da saymıyor", "Bildirimler gelmiyor ya da bekletilmiyor", "Ezan ya da alarm zamanında çalmıyor",
        "Ana ekran kapanıyor ya da değişiyor", "Telefon yavaşladı, donuyor", "Uygulama kendiliğinden kapanıyor", "Başka bir şey")

    /** Geliştiriciye giden rapor: ayar durumları, kapanma kayıtları, sürüm. Mesaj, yazı, uygulama listesi yoktur */
    fun rapor(a: Activity, belirti: String): String = buildString {
        if (belirti.isNotEmpty()) append("Sorun: $belirti\n\n")
        append(Feedback.info(a)).append("\n\nİzinler:\n")
        for (i in Perms.items(a)) append("${when (runCatching { i.state(a) }.getOrDefault(Perms.State.UNKNOWN)) { Perms.State.OK -> "+"; Perms.State.PARTIAL -> "~"; Perms.State.MISSING -> "-"; else -> "?" }} ${i.id}\n")
        append("Elle bakılanlar:\n"); for (e in elle()) append("${e.id}: okunan=${e.durum(a) ?: "?"} yaptım=${yapti(e)}\n")
        if (Build.VERSION.SDK_INT >= 30) runCatching { kayitlar(a).take(8) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { l -> append("Kapanmalar:\n")
            val f = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.US); for (x in l) append("${f.format(java.util.Date(x.timestamp))} neden=${x.reason} ${x.description?.take(60) ?: ""}\n") }
    }.trim()

    fun bildir(a: Activity) = a.choose("Ne oluyor?", BELIRTI) { i -> a.choose("Raporu nasıl göndereyim?\nSürüm, telefon modeli, izin durumları ve kapanma kayıtları gider. Mesajların, yazdıkların ve uygulama listen gitmez.", listOf("E-posta", "WhatsApp", "Raporu gör")) { w ->
        val r = rapor(a, BELIRTI[i]); when (w) { 0 -> Feedback.rapor(a, r, true); 1 -> Feedback.rapor(a, r, false)
            else -> Pencere(a).setTitle("Gidecek rapor").setMessage(r).setNegativeButton("Kapat", null).setPositiveButton("Gönder") { _, _ -> Feedback.rapor(a, r, true) }.show() } } }
}
