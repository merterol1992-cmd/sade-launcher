package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build

/** Hata bildir · öneri: e-posta uygulaması hazır konu ve cihaz bilgisiyle açılır (uygulamanın internet izni yok) */
object Feedback {
    const val MAIL = "merterol1992@gmail.com"
    private const val WA = "https://wa.me/905355589122?text="

    private fun prop(k: String): String = runCatching {
        val c = Class.forName("android.os.SystemProperties")
        c.getMethod("get", String::class.java).invoke(null, k) as String
    }.getOrDefault("")

    fun info(a: Activity): String {
        val ver = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull() ?: ""
        val miui = prop("ro.miui.ui.version.name").ifEmpty { prop("ro.mi.os.version.name") }
        val focus = when {
            FocusService.instance != null -> "çalışıyor"
            Perms.focusEnabledInSettings(a) -> "açık ama takılmış"
            else -> "kapalı"
        }
        val lines = mutableListOf(
            "Sürüm: $ver",
            "Telefon: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" + (if (miui.isNotEmpty()) " · $miui" else ""),
            "Odak servisi: $focus",
            "Bildirim servisi: " + if (NotifService.connected) "bağlı" else "bağlı değil",
            "Ana ekran: " + if (Perms.isDefaultHome(a)) "Sadece Telefon" else "başka",
            "Tempo: ${Kapi.tempo} · Veli PIN: ${if (Db.pinOn) "açık" else "kapalı"}")
        FocusService.lastError?.let { lines += "Son hata: ${it.take(300)}" }
        Crash.pending(a)?.let { lines += "Çökme kaydı:\n" + it.lines().filter { l -> l.isNotBlank() }.take(25).joinToString("\n") }
        return lines.joinToString("\n")
    }

    /** Tek giriş: e-posta (cihaz bilgisi ve çökme kaydıyla) ya da WhatsApp (kısa) */
    fun send(a: Activity) {
        a.choose("Hata bildir · öneri", listOf("E-posta: cihaz bilgisi ve hata kaydıyla", "WhatsApp: kısa mesaj")) { w ->
            if (w == 0) mail(a) else whatsapp(a)
        }
    }

    /** Kısa anketin cevabı: mesaj ya da e-posta uygulaması hazır metinle açılır, gönder tuşuna kişi basar */
    fun gonder(a: Activity, metin: String, eposta: Boolean, konu: String = "anket"): Boolean {
        val paylas = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_EMAIL, arrayOf(MAIL)).putExtra(Intent.EXTRA_SUBJECT, "Sadece Telefon · $konu").putExtra(Intent.EXTRA_TEXT, metin), Dil.t("Gönder"))
        val i = if (eposta) Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(MAIL)).putExtra(Intent.EXTRA_SUBJECT, "Sadece Telefon · $konu").putExtra(Intent.EXTRA_TEXT, metin)
            else Intent(Intent.ACTION_VIEW, Uri.parse(WA + Uri.encode(metin)))
        return runCatching { a.startActivity(i) }.recoverCatching { a.startActivity(paylas) }.onFailure { a.toast("Gönderecek uygulama bulunamadı: $MAIL") }.isSuccess
    }
    /** "Düzgün çalışmıyor mu?" raporu: kişi başına kendi cümlesini ekleyip gönderir */
    fun rapor(a: Activity, r: String, eposta: Boolean) = gonder(a, "Kısaca anlat (ne yaparken oldu):\n\n\n— Rapor (değiştirme) —\n" + r.take(if (eposta) 6000 else 2500), eposta, "hata raporu")
    fun kisaBilgi(a: Activity): String = "Sürüm ${runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull() ?: ""} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"

    private fun whatsapp(a: Activity) {
        val ver = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull() ?: ""
        val text = "Sadece Telefon $ver · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n\nGeri bildirim: "
        try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WA + Uri.encode(text)))) }
        catch (_: Exception) { mail(a) }
    }

    private fun mail(a: Activity) {
        val ver = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull() ?: ""
        val body = "Ne oldu? (ne yaparken, hangi ekranda):\n\n\n" +
            "Ekran görüntüsü eklersen çok yardımcı olur.\n\n— Bilgi (değiştirme) —\n" + info(a)
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(MAIL))
            putExtra(Intent.EXTRA_SUBJECT, "Sadece Telefon $ver · hata / öneri")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try { a.startActivity(i) } catch (_: Exception) {
            // e-posta uygulaması yoksa paylaş menüsü
            runCatching { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_EMAIL, arrayOf(MAIL)).putExtra(Intent.EXTRA_SUBJECT, "Sadece Telefon $ver · hata / öneri")
                .putExtra(Intent.EXTRA_TEXT, body), "Gönder")) }.onFailure { a.toast("E-posta uygulaması bulunamadı: $MAIL") }
        }
    }
}
