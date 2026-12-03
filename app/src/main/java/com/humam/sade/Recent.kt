package com.humam.sade

import android.app.usage.UsageStatsManager
import android.content.Context

/**
 * Son kullanılan uygulamalar.
 * Kullanım erişimi varsa Android'in kayıtlarından (bildirimden açılanlar dahil) son 7 gün;
 * yoksa yalnızca Sade üzerinden açılanlar.
 */
object Recent {
    private var cache: Map<String, Long> = emptyMap()
    private var cacheAt = 0L

    fun lastUsed(ctx: Context): Map<String, Long> {
        val now = System.currentTimeMillis()
        if (now - cacheAt < 20_000) return cache
        val out = HashMap<String, Long>()
        // Sade'den açılanlar
        for ((i, pkg) in Db.recent.withIndex()) out[pkg] = Db.recentAt - i  // sıra korunur
        if (Usage.granted(ctx)) {
            try {
                val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - 7L * 24 * 3600_000, now)
                for (s in stats) {
                    if (s.totalTimeInForeground <= 0 || s.lastTimeUsed <= 0) continue
                    val prev = out[s.packageName] ?: 0L
                    if (s.lastTimeUsed > prev) out[s.packageName] = s.lastTimeUsed
                }
            } catch (_: Exception) {
            }
        }
        out.remove(ctx.packageName)
        cache = out
        cacheAt = now
        return out
    }

    /** Sade üzerinden açılan her uygulama kaydedilir. */
    fun record(pkg: String) {
        Db.recent = (listOf(pkg) + Db.recent.filter { it != pkg }).take(20)
        Db.recentAt = System.currentTimeMillis()
        cacheAt = 0L
    }
}
