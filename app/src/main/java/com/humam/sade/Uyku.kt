package com.humam.sade

import android.content.Context

/**
 * Uykuya alışma: uyku saatindeki kurallar ilk geceden tam gelmesin isteyen için haftalık adımlar.
 *  1 Hatırlatma: hiçbir şey kapanmaz, her açılışta bekletip hatırlatır
 *  2 Yarım: sosyal medya, video ve oyun kapalı; gecede bir kez 15 dk
 *  3 Tam: temponun kendi uyku kuralları
 * Arama, alarm ve acil kapısı her adımda açık. Zor geçen haftadan sonra ilerlemeden önce sorulur; ileri gitmek her zaman serbesttir.
 */
object Uyku {
    private const val KEY = "uykuAl"; private const val HAFTA = 7 * 86_400_000L
    val AD = arrayOf("", "Hatırlatma", "Yarım", "Tam")
    /** Kayıt yoksa tam: eski kullanıcılarda hiçbir şey değişmez */
    val adim: Int get() = kayit()?.first ?: 3
    private fun kayit(): Pair<Int, Long>? = Db.flagStr(KEY).split('|').takeIf { it.size == 2 }?.let { val a = it[0].toIntOrNull() ?: return null; val t = it[1].toLongOrNull() ?: return null; if (a in 1..2) a to t else null }
    fun ilkAdim(tempo: Int) = if (tempo <= 0) 1 else 2
    /** Kaç haftada tam olur */
    fun hafta(tempo: Int) = 3 - ilkAdim(tempo)
    fun ayarla(alisma: Boolean, tempo: Int, now: Long = System.currentTimeMillis()) { Db.setFlagStr(KEY, if (alisma) "${ilkAdim(tempo)}|$now" else ""); Db.setFlagStr("uykuSor", ""); Db.setFlagStr("uykuHaber", "") }
    fun anlat(a: Int): String = when (a) { 1 -> "Uyku saatinde hiçbir şey kapanmaz; açınca bekletip hatırlatır."; 2 -> "Uyku saatinde sosyal medya, video ve oyun kapalı; gecede bir kez 15 dakika açabilirsin."; else -> "Uyku saatinde sosyal medya, video ve oyun kapalı." }

    /** Uykudaki kurallar hangi tempoyla işler: alışırken en yumuşağıyla */
    val tempo: Int get() = if (adim < 3) 0 else Kapi.tempo
    /** İlk adım: bu modun kapattıkları yalnız bekletilir */
    fun hatirlatir(m: Mode): Boolean = Smart.isPlanMode(m.id) && Policy.isSleep(m) && adim == 1

    /** Son yedi gecenin kaçında uyku saatinde telefona girildi */
    fun zorGece(gunler: List<Rhythm.DayData> = Rhythm.days(), a: Int = adim, p: Smart.Profile = Smart.effectiveProfile()): Int = gunler.filter { it.ago in 1..7 }.count { d ->
        val dp = p.forDay(d.dayIndex); d.apps.filter { Auto.kindOf(it.key) in Plan.KINDS && !dp.neededIn(it.key, Smart.T_SLEEP) }.values.sumOf { h -> (0..23).filter { Smart.inRange(it * 60 + 30, dp.sleep, dp.wake) }.sumOf { h[it] } } >= (if (a == 1) 15 else 20) }

    val sorulur: Boolean get() = adim < 3 && Db.flagStr("uykuSor") == "1"
    fun ileri(now: Long = System.currentTimeMillis()) { val a = adim; if (a >= 3) return; val y = a + 1; Db.setFlagStr(KEY, if (y >= 3) "" else "$y|$now"); Db.setFlagStr("uykuSor", "")
        Db.setFlagStr("uykuHaber", "Bu gece yeni adım başlıyor. " + anlat(y)); runCatching { FocusService.poke() } }
    /** Yalnız zor geçen haftadan sonra: aynı adımda bir hafta daha */
    fun kal(now: Long = System.currentTimeMillis()) { if (!sorulur) return; Db.setFlagStr(KEY, "$adim|$now"); Db.setFlagStr("uykuSor", "") }
    fun kalanGun(now: Long = System.currentTimeMillis()): Int = kayit()?.let { ((it.second + HAFTA - now + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(0) } ?: 0

    /** Yatışı haftada bir öne çeken adım (dk) */
    fun kayma(tempo: Int) = intArrayOf(15, 20, 30)[tempo.coerceIn(0, 2)]
    /** Yatış hedefe en çok bir adım yaklaşır; hedefi geçmez */
    fun sonrakiYatis(sleep: Int, hedef: Int, tempo: Int): Int { val fark = Math.floorMod(sleep - hedef, 1440); return if (hedef < 0 || fark == 0 || fark > 720) sleep else Math.floorMod(sleep - minOf(fark, kayma(tempo)), 1440) }
    /** Geç mi yatıyor: gece yarısından sabaha kadar */
    fun gec(sleep: Int) = sleep in 0 until 5 * 60

    /** Günde birkaç kez çağrılır, haftada bir iş yapar. Arka planda */
    fun tik(ctx: Context, now: Long = System.currentTimeMillis()) {
        if (Smart.current == null || Vicdan.acik || Smart.period != null) return
        val k = kayit(); val hafta = k != null && now - k.second >= HAFTA
        val zor = if (hafta) zorGece() else 0
        if (hafta) { if (zor >= 3) { if (Db.flagStr("uykuSor") != "1") { Db.setFlagStr("uykuSor", "1"); Db.setFlagStr("uykuHaber", "Bu hafta $zor gece uyku saatinde telefondaydın. Bu adımda bir hafta daha kalalım mı?") } } else ileri(now) }
        val p = Smart.profile; if (p.yatisHedef < 0 || p.shift == 2) return
        val son = Db.flagStr("yatisAt").toLongOrNull() ?: run { Db.setFlagStr("yatisAt", "$now"); return }
        if (now - son < HAFTA) return
        Db.setFlagStr("yatisAt", "$now"); if (zorGece() >= 3) return      // zor geçen haftada yatış yerinde kalır
        val y = sonrakiYatis(p.sleep, p.yatisHedef, p.tempo); if (y == p.sleep) return
        Smart.profile = p.also { it.sleep = y; if (y == it.yatisHedef) it.yatisHedef = -1 }; Smart.rebuild(ctx)
        Db.setFlagStr("uykuHaber", "Bu hafta yatışın ${Smart.hh(y)}. Hazırlığa ${Smart.hh(y - 30)} gibi başla.")
    }
}
