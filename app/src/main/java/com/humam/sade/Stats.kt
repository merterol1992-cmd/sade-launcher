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

    /**
     * Dünden geriye ardışık "hedef altında" gün sayısı; günde bir kez hesaplanıp saklanır.
     * Arka planda çağır (Usage sorguları).
     */
    fun baseStreak(ctx: Context): Int {
        val key = Db.today() + "_" + Db.dailyGoal
        if (Db.flagStr("streakKey") == key) return Db.flagInt("streakVal")
        if (!Usage.granted(ctx)) return 0
        val goal = Db.dailyGoal * 60_000L
        var n = 0
        // Android kullanım kayıtlarını genelde birkaç hafta tutar
        for (back in 1..60) {
            val d = distractOn(ctx, back)
            if (d > goal) break
            // hiç kayıt olmayan eski günlerde dur (telefon yeni / kayıt silinmiş)
            if (d == 0L && Usage.range(ctx, dayStart(back), dayStart(back) + 24 * 3600_000L).total == 0L) break
            n++
        }
        Db.setFlagStr("streakKey", key)
        Db.setFlagInt("streakVal", n)
        return n
    }

    /** Bugün hedefin altındaysa bugünü de sayar. */
    fun streak(ctx: Context): Int {
        val base = baseStreak(ctx)
        return if (distractToday(ctx) <= Db.dailyGoal * 60_000L) base + 1 else 0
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
    fun gateLine(ctx: Context): String? {
        if (!Usage.granted(ctx)) return null
        val base = if (Db.flagStr("streakKey").startsWith(Db.today())) Db.flagInt("streakVal") else 0
        val today = distractToday(ctx) / 60_000
        val parts = mutableListOf<String>()
        if (base > 0) parts += "$base günlük serin var"
        parts += "bugün $today / ${Db.dailyGoal} dk"
        val saved = savedMinutes()
        if (saved > 0) parts += "vazgeçerek ~$saved dk kazandın"
        return parts.joinToString("  ·  ")
    }
}
