package com.humam.sade

import android.content.Context
import java.io.File

/**
 * Çökme kaydı: uygulama çökünce sebebini telefona yazar; bir sonraki açılışta
 * kullanıcıya gönderip göndermeyeceği sorulur (WhatsApp ile geliştiriciye). İnternet kullanılmaz.
 */
object Crash {
    private var installed = false

    private fun file(ctx: Context) = File(ctx.filesDir, "crash.txt")

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            if (!sistem(e)) runCatching {
                val ver = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: ""
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                val txt = "Sadece Telefon $ver · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}\n" +
                    java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + " · iş parçacığı: ${t.name}\n\n" + sw
                file(app).writeText(txt.take(6000))
            }
            prev?.uncaughtException(t, e)
        }
    }

    /** Telefonun kendi sistemi çöktü ya da yeniden başlıyor (DeadSystem): uygulamanın hatası değildir, kişiye sorulmaz */
    fun sistem(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(8).any { sistemAdi(it.javaClass.name) }
    fun sistemAdi(s: String) = s.contains("android.os.DeadSystem")

    fun pending(ctx: Context): String? = file(ctx).takeIf { it.exists() }?.readText()?.let { if (sistemAdi(it)) { clear(ctx); null } else it }

    fun clear(ctx: Context) { runCatching { file(ctx).delete() } }

    /** WhatsApp'ta geliştiriciye; mesaj sınırı için kısaltılmış */
    fun send(a: android.app.Activity, txt: String) {
        val body = "Çökme kaydı\n\n" + txt.lines().filter { it.isNotBlank() }.take(40).joinToString("\n").take(3000)
        val uri = android.net.Uri.parse("https://wa.me/905355589122?text=" + android.net.Uri.encode(body))
        try { a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }
        catch (_: Exception) { a.toast("WhatsApp açılamadı") }
        clear(a)
    }
}
