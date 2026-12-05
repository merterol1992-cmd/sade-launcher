package com.humam.sade

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import java.util.Calendar

/** Android'in kendi kullanım kayıtlarından bugünkü süreleri hesaplar (Kullanım erişimi izni gerekir). */
object Usage {

    class Today(
        val perApp: Map<String, Long>,
        val unlocks: Int,
        val at: Long,
        /** Günün saatlerine göre kullanım (ms), 0..23 */
        val hours: LongArray = LongArray(24),
        /** Uygulamanın kaç kez öne geldiği */
        val opens: Map<String, Int> = emptyMap(),
        /** Uygulama başına saat dağılımı (ms), 0..23 */
        val appHours: Map<String, LongArray> = emptyMap()
    ) {
        val total: Long get() = perApp.values.sum()
    }

    @Volatile private var cache: Today? = null

    fun granted(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** maxAgeMs: önbellek ne kadar eski olabilir */
    fun today(ctx: Context, maxAgeMs: Long = 15_000): Today {
        val now = System.currentTimeMillis()
        cache?.let { if (now - it.at < maxAgeMs && it.at >= startOfDay()) return it }
        val t = compute(ctx, now)
        cache = t
        return t
    }

    fun todayMs(ctx: Context, pkg: String): Long = today(ctx).perApp[pkg] ?: 0L

    private fun compute(ctx: Context, now: Long): Today = range(ctx, startOfDay(), now)

    /** [start, end) aralığındaki kullanım. Bitiş şimdiyse açık oturum da sayılır. */
    fun range(ctx: Context, start: Long, end: Long): Today {
        val now = end
        if (!granted(ctx)) return Today(emptyMap(), 0, now)
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(start, end) ?: return Today(emptyMap(), 0, now)
        val e = UsageEvents.Event()
        val open = HashMap<String, Long>()   // "paket/sınıf" -> başlangıç
        val total = HashMap<String, Long>()
        var unlocks = 0
        val opens = HashMap<String, Int>()
        var lastFg: String? = null
        val hours = LongArray(24)
        val appHours = HashMap<String, LongArray>()
        val cal = java.util.Calendar.getInstance()

        /** [a, b) aralığını saat dilimlerine bölerek ekler. */
        fun addHours(pkg: String, a: Long, b: Long) {
            val ah = appHours.getOrPut(pkg) { LongArray(24) }
            var t = a
            while (t < b) {
                cal.timeInMillis = t
                val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
                cal.set(java.util.Calendar.MINUTE, 0); cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
                val next = minOf(b, cal.timeInMillis + 3600_000L)
                hours[h] += next - t
                ah[h] += next - t
                t = next
            }
        }

        fun close(key: String, ts: Long) {
            val start = open.remove(key) ?: return
            val pkg = key.substringBefore('/')
            if (ts <= start) return
            total[pkg] = (total[pkg] ?: 0L) + (ts - start)
            if (pkg != ctx.packageName) addHours(pkg, start, ts)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            val key = pkg + "/" + (e.className ?: "")
            when (e.eventType) {
                1 -> {                                       // ACTIVITY_RESUMED
                    // Aynı anda tek uygulama önde olabilir: "kapandı" kaydı eksik düşen
                    // (arka plana geçmiş) diğer uygulamaların süresi burada kapatılır.
                    open.keys.filter { it.substringBefore('/') != pkg }.forEach { close(it, e.timeStamp) }
                    open[key] = e.timeStamp
                    if (pkg != lastFg) { opens[pkg] = (opens[pkg] ?: 0) + 1; lastFg = pkg }
                }
                2, 23 -> close(key, e.timeStamp)              // ACTIVITY_PAUSED, ACTIVITY_STOPPED
                16, 26 -> open.keys.toList().forEach { close(it, e.timeStamp) } // ekran kapandı / kapatma
                18 -> unlocks++                               // KEYGUARD_HIDDEN
            }
        }
        val isNow = System.currentTimeMillis() - end < 60_000
        val interactive = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        if (!isNow || interactive) open.keys.toList().forEach { close(it, now) }

        total.remove(ctx.packageName)
        return Today(total, unlocks, now, hours, opens, appHours)
    }

    fun fmt(ms: Long): String {
        val m = (ms / 60_000).toInt()
        return if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
    }
}
