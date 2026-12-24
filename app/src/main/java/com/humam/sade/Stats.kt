package com.humam.sade

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Seri ve kazanılan vakit.
 *  Seri: sosyal medya + video + oyun toplamının günlük hedefin altında kaldığı ardışık gün sayısı.
 *  Kazanılan vakit (tahmini): bekleme ekranında vazgeçme sayısı × ortalama oturum süresi.
 */
object Stats {

    private val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)

    private fun dayStart(back: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, -back)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Bir günün sosyal medya + video + oyun toplamı (ms). */
    fun distractOn(ctx: Context, back: Int): Long {
        val s = dayStart(back)
        val e = if (back == 0) System.currentTimeMillis() else s + 24 * 3600_000L
        return Usage.range(ctx, s, e).perApp.filter { Auto.kindOf(it.key) != Auto.NONE }.values.sum()
    }

    fun distractToday(ctx: Context): Long =
        Usage.today(ctx).perApp.filter { Auto.kindOf(it.key) != Auto.NONE }.values.sum()

    @Volatile private var exemptCache: Map<String, Long> = emptyMap()
    @Volatile private var exemptAt = 0L

    /** İş/ders oturumlarında geçen süre, uygulama başına (ms). 15 sn önbellek. */
    private val closedWork = HashMap<String, Long>()

    fun workUsed(ctx: Context): Map<String, Long> {
        val now = System.currentTimeMillis()
        if (now - exemptAt < 30_000) return exemptCache
        val m = HashMap<String, Long>()
        if (Usage.granted(ctx)) {
            for ((pkg, s, e) in Db.workSessions()) {
                val end = minOf(e, now)
                if (end <= s) continue
                // biten oturum bir daha değişmez: bir kez sorulur (her seferinde kullanım kaydını taramak servisi yoruyordu)
                val key = "$pkg|$s|$e"
                val ms = if (e <= now) closedWork.getOrPut(key) { Usage.range(ctx, s, end).perApp[pkg] ?: 0L }
                    else Usage.range(ctx, s, end).perApp[pkg] ?: 0L
                m[pkg] = (m[pkg] ?: 0L) + ms
            }
            if (closedWork.size > 200) closedWork.clear()
        }
        exemptCache = m; exemptAt = now
        return m
    }

    /** Geçmiş bir aralıkta iş/ders oturumlarında geçen süre (ms) */
    fun workIn(ctx: Context, from: Long, to: Long): Map<String, Long> {
        val m = HashMap<String, Long>()
        for ((pkg, s, e) in Db.workBetween(from, to)) m[pkg] = (m[pkg] ?: 0L) + (Usage.range(ctx, maxOf(s, from), minOf(e, to)).perApp[pkg] ?: 0L)
        return m
    }

    /** İş/ders süresi çıkarılmış kullanım: sınırlar yalnız boş vakti sayar */
    fun net(perApp: Map<String, Long>, work: Map<String, Long>): Map<String, Long> =
        if (work.isEmpty()) perApp else perApp.mapValues { (p, ms) -> (ms - (work[p] ?: 0L)).coerceAtLeast(0L) }

    fun workUsedTotal(ctx: Context): Long = workUsed(ctx).values.sum()

    /** Bugün bir kategoride geçen süre (ms); iş/ders oturumları hariç. */
    fun catTodayMs(ctx: Context, k: Int): Long {
        val raw = Usage.today(ctx).perApp.filter { Auto.kindOf(it.key) == k }.values.sum()
        val exempt = workUsed(ctx).filter { Auto.kindOf(it.key) == k }.values.sum()
        // tarayıcıda bu türden sitelerde geçen süre de sayılır
        return (raw - exempt).coerceAtLeast(0L) + Oturum.webKindMs(k)
    }

    private fun byCat(perApp: Map<String, Long>): Map<Int, Long> {
        val m = HashMap<Int, Long>()
        perApp.forEach { (p, ms) -> val k = Auto.kindOf(p); if (k != Auto.NONE) m[k] = (m[k] ?: 0L) + ms }
        return m
    }

    /** O gün hedefler içinde kalındı mı? Kategori hakkı tanımlıysa her biri kendi hakkına, yoksa genel hedefe bakılır. */
    private fun dayOk(perApp: Map<String, Long>, kat: Int): Boolean = overs(null, perApp, kat).isEmpty()

    /**
     * O gün aşılan sınırlar: kategori hakları, uygulama/plan sınırları; hiçbiri tanımlı değilse
     * genel hedef (yapay zekâ hariç: iş için kullanılıyor olabilir).
     */
    fun overs(ctx: Context?, perApp: Map<String, Long>, kat: Int = Vicdan.kat): List<String> {
        val out = ArrayList<String>()
        val m = byCat(perApp)
        val limited = Auto.CATS.filter { Db.catLimit(it) > 0 }
        for (k in limited) { val u = (m[k] ?: 0L) / 60_000; if (u > Db.catLimit(k) * kat) out += "${Auto.kindName(k)} $u/${Db.catLimit(k) * kat} dk" }
        var appLimits = 0
        for ((pkg, ms) in perApp) {
            val lim = runCatching { Policy.limitRaw(pkg) * kat }.getOrDefault(0)
            if (lim <= 0) continue
            appLimits++
            val u = ms / 60_000
            if (u > lim) out += "${ctx?.let { Apps.labelOf(it, pkg) } ?: pkg} $u/$lim dk"
        }
        if (limited.isEmpty() && appLimits == 0) {
            val t = m.filterKeys { it != Auto.AI }.values.sum() / 60_000
            if (t > Db.dailyGoal) out += "Toplam $t/${Db.dailyGoal} dk"
        }
        return out
    }

    /** Bugün seriyi bozan sınırlar (arka planda çağır) */
    fun oversToday(ctx: Context): List<String> = overs(ctx, net(Usage.today(ctx).perApp, workUsed(ctx)))

    private fun limitsKey(): String = "v3/" + Auto.CATS.joinToString(",") { "${Db.catLimit(it)}" } + "/" + Db.dailyGoal

    /**
     * Dünden geriye ardışık "hedef altında" gün sayısı; günde bir kez hesaplanıp saklanır.
     * Arka planda çağır (Usage sorguları).
     */
    fun baseStreak(ctx: Context): Int {
        val key = Db.today() + "_" + limitsKey()
        if (Db.flagStr("streakKey") == key) return Db.flagInt("streakVal")
        if (!Usage.granted(ctx)) return 0
        var n = 0
        // Android kullanım kayıtlarını genelde birkaç hafta tutar
        for (back in 1..60) {
            val s = dayStart(back)
            val day = Usage.range(ctx, s, s + 24 * 3600_000L)
            if (day.total == 0L) break // kayıt yok (telefon yeni / kayıt silinmiş)
            if (!dayOk(net(day.perApp, workIn(ctx, s, s + 24 * 3600_000L)), Vicdan.katAt(s, s + 24 * 3600_000L))) break
            n++
        }
        Db.setFlagStr("streakKey", key)
        Db.setFlagInt("streakVal", n)
        return n
    }

    /** Bugün hedefin altındaysa bugünü de sayar. */
    fun streak(ctx: Context): Int {
        val base = baseStreak(ctx)
        return if (dayOk(net(Usage.today(ctx).perApp, workUsed(ctx)), Vicdan.kat)) base + 1 else 0
    }

    /** Tahmini kazanılan dakika: vazgeçme × ortalama seçilen oturum (yoksa 5 dk). */
    fun savedMinutes(days: Int = 1): Int {
        var cancel = 0; var opens = 0; var mins = 0
        for (back in 0 until days) {
            val o = Db.logDay(dayFmt.format(dayStart(back)))
            cancel += o.optInt("cancel"); opens += o.optInt("open"); mins += o.optInt("min")
        }
        val avg = if (opens > 0) (mins / opens).coerceIn(2, 30) else 5
        return cancel * avg
    }

    fun cancelsToday(): Int = Db.logDay(Db.today()).optInt("cancel")

    /** Bekleme ekranındaki kısa satır (önbellekteki seri ile, hızlı). */
    fun gateLine(ctx: Context, pkg: String): String? {
        if (!Usage.granted(ctx)) return null
        val base = if (Db.flagStr("streakKey").startsWith(Db.today())) Db.flagInt("streakVal") else 0
        val parts = mutableListOf<String>()
        if (base > 0) parts += "$base gündür süreni aşmadın"
        val k = Auto.kindOf(pkg)
        if (k != Auto.NONE && Policy.catLimit(k) > 0) {
            parts += "${Auto.kindName(k).lowercase(Locale("tr"))} hakkı: ${catTodayMs(ctx, k) / 60_000} / ${Policy.catLimit(k)} dk"
        } else {
            parts += "bugün ${distractToday(ctx) / 60_000} / ${Db.dailyGoal} dk"
        }
        val saved = savedMinutes()
        if (saved > 0) parts += "vazgeçerek ~$saved dk kazandın"
        return parts.joinToString("  ·  ")
    }
}
