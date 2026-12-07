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

    fun startOfDay(): Long = Gun.startMs()

    private fun midnight(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * Kayıtları sırayla işleyen toplayıcı. Bugün için saklanır: her yenilemede tüm gün yeniden okunmaz,
     * yalnızca son okunan kayıttan sonrası işlenir (pil için önemli: limit kontrolü sık yapılıyor).
     */
    private class Acc(val self: String, val dayStart: Long) {
        val open = HashMap<String, Long>()   // "paket/sınıf" -> başlangıç
        val total = HashMap<String, Long>()
        var unlocks = 0
        val opens = HashMap<String, Int>()
        var lastFg: String? = null
        val hours = LongArray(24)
        val appHours = HashMap<String, LongArray>()
        var lastTs = 0L
        private val cal = Calendar.getInstance()

        /** [a, b) aralığını saat dilimlerine bölerek ekler. */
        fun addHours(h: LongArray, ah: LongArray?, a: Long, b: Long) {
            var t = a
            while (t < b) {
                cal.timeInMillis = t
                val hr = cal.get(Calendar.HOUR_OF_DAY)
                cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                val next = minOf(b, cal.timeInMillis + 3600_000L)
                h[hr] += next - t
                if (ah != null) ah[hr] += next - t
                t = next
            }
        }

        fun close(key: String, ts: Long) {
            val st = open.remove(key) ?: return
            val pkg = key.substringBefore('/')
            if (ts <= st) return
            total[pkg] = (total[pkg] ?: 0L) + (ts - st)
            if (pkg != self) addHours(hours, appHours.getOrPut(pkg) { LongArray(24) }, st, ts)
        }

        fun feed(events: UsageEvents) {
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.timeStamp > lastTs) lastTs = e.timeStamp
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
        }

        /** Şu anki durum; açık oturumlar (ekran açıksa) şimdiye kadar sayılır, toplayıcı değişmez */
        fun snapshot(now: Long, countOpen: Boolean): Today {
            val t = HashMap(total)
            val h = hours.copyOf()
            val ah = HashMap<String, LongArray>(); appHours.forEach { (k, v) -> ah[k] = v.copyOf() }
            if (countOpen) for ((key, st) in open) {
                val pkg = key.substringBefore('/')
                if (now <= st) continue
                t[pkg] = (t[pkg] ?: 0L) + (now - st)
                if (pkg != self) addHours(h, ah.getOrPut(pkg) { LongArray(24) }, st, now)
            }
            t.remove(self)
            return Today(t, unlocks, now, h, HashMap(opens), ah)
        }
    }

    /** maxAgeMs: önbellek ne kadar eski olabilir */
    fun today(ctx: Context, maxAgeMs: Long = 15_000): Today {
        val now = System.currentTimeMillis()
        cache?.let { if (now - it.at < maxAgeMs && it.at >= startOfDay()) return it }
        val t = compute(ctx, now)
        cache = t
        return t
    }

    fun todayMs(ctx: Context, pkg: String): Long = today(ctx).perApp[pkg] ?: 0L

    @Volatile private var acc: Acc? = null
    private val accLock = Any()

    private fun compute(ctx: Context, now: Long): Today = synchronized(accLock) {
        if (!granted(ctx)) return Today(emptyMap(), 0, now)
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val sod = startOfDay()
        var a = acc
        if (a == null || a.dayStart != sod) {
            a = Acc(ctx.packageName, sod)
            usm.queryEvents(sod, now)?.let { a.feed(it) }
            if (a.lastTs < sod) a.lastTs = sod
            acc = a
        } else {
            usm.queryEvents(a.lastTs + 1, now)?.let { a.feed(it) }
        }
        val interactive = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        return a.snapshot(now, interactive)
    }

    /** [start, end) aralığındaki kullanım. Bitiş şimdiyse açık oturum da sayılır. */
    fun range(ctx: Context, start: Long, end: Long): Today {
        if (!granted(ctx)) return Today(emptyMap(), 0, end)
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val a = Acc(ctx.packageName, start)
        usm.queryEvents(start, end)?.let { a.feed(it) }
        val isNow = System.currentTimeMillis() - end < 60_000
        val interactive = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        return a.snapshot(end, !isNow || interactive)
    }

    fun fmt(ms: Long): String {
        val m = (ms / 60_000).toInt()
        return if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
    }
}
