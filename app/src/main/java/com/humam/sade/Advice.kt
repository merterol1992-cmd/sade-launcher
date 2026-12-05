package com.humam.sade

import android.content.Context
import android.provider.Telephony
import android.telecom.TelecomManager
import java.util.Calendar

/**
 * Kısıtsız uygulamalar için uyarı ve öneriler (sosyal medya / video / oyun dışındakiler
 * ya da henüz kural konmamış olanlar). Yasaklamaz; fark ettirir ve tek dokunuşla sınır önerir.
 */
object Advice {

    /** Uyarı ve öneri dışı: telefon, SMS, harita, kamera, saat, ayarlar, ana ekran. */
    fun excluded(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName) return true
        val fixed = setOf(
            "com.google.android.apps.maps", "com.waze", "com.yandex.yandexmaps", "ru.yandex.yandexnavi",
            "com.android.settings", "com.android.camera", "com.sec.android.app.camera", "com.google.android.GoogleCamera",
            "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
            "com.android.phone", "com.google.android.dialer", "com.android.dialer", "com.android.contacts",
            "com.miui.home", "com.google.android.apps.nexuslauncher"
        )
        if (pkg in fixed) return true
        if (pkg.contains("camera") || pkg.contains("launcher")) return true
        runCatching { if (Telephony.Sms.getDefaultSmsPackage(ctx) == pkg) return true }
        runCatching { if ((ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage == pkg) return true }
        return false
    }

    /** Uygulamaya zaten bir kural konmuş mu (o zaman uyarı gereksiz)? */
    fun restricted(pkg: String): Boolean {
        val c = Db.cfg(pkg)
        if (c.block || c.friction || Policy.limitOf(pkg) > 0) return true
        val k = Auto.kindOf(pkg)
        if (k != Auto.NONE && (Db.catRule(k) >= 1 || Db.catLimit(k) > 0)) return true
        return false
    }

    fun watchable(ctx: Context, pkg: String): Boolean = !excluded(ctx, pkg) && !restricted(pkg)

    class Suggestion(val pkg: String, val avgMs: Long, val todayMs: Long, val opensToday: Int, val reason: String)

    @Volatile private var cacheDay = ""
    @Volatile private var cacheList: List<Suggestion> = emptyList()

    /** Arka planda çağır: son 7 günün ortalamasına göre öneriler (en fazla 3). */
    fun suggestions(ctx: Context): List<Suggestion> {
        if (!Db.featAdvice || !Usage.granted(ctx)) return emptyList()
        val key = Db.today() + Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (key == cacheDay) return cacheList.filter { it.pkg !in Db.adviceIgnored && !restricted(it.pkg) }

        val sums = HashMap<String, Long>()
        var days = 0
        for (back in 1..7) {
            val s = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_MONTH, -back)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val d = Usage.range(ctx, s, s + 24 * 3600_000L)
            if (d.total == 0L) continue
            days++
            d.perApp.forEach { (p, ms) -> sums[p] = (sums[p] ?: 0L) + ms }
        }
        val today = Usage.today(ctx, 0)
        val out = mutableListOf<Suggestion>()
        val pkgs = (sums.keys + today.perApp.keys).toSet()
        for (p in pkgs) {
            if (!watchable(ctx, p) || p in Db.adviceIgnored) continue
            val avg = if (days > 0) (sums[p] ?: 0L) / days else 0L
            val t = today.perApp[p] ?: 0L
            val o = today.opens[p] ?: 0
            val reason = when {
                avg >= 45 * 60_000L -> "Son 7 günde günde ortalama ${Usage.fmt(avg)}"
                t >= 60 * 60_000L -> "Bugün ${Usage.fmt(t)}"
                o >= 30 -> "Bugün $o kez açtın"
                else -> null
            } ?: continue
            out += Suggestion(p, avg, t, o, reason)
        }
        val res = out.sortedByDescending { maxOf(it.avgMs, it.todayMs) + it.opensToday * 60_000L }.take(3)
        cacheDay = key; cacheList = res
        return res
    }

    /** Önerilen günlük sınır: ortalamanın yaklaşık üçte ikisi, 15 dk adımlarla. */
    fun suggestedLimit(s: Suggestion): Int {
        val base = maxOf(s.avgMs, s.todayMs) / 60_000 * 2 / 3
        return ((base / 15).toInt().coerceAtLeast(1) * 15).coerceIn(15, 180)
    }
}
