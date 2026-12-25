package com.humam.sade

import android.content.Context

/**
 * Uyku saatinde gerekli uygulamalar:
 *  - medyacının iş uygulaması ve oyalayan gerekliler (YouTube…): yalnız iş için, ikisi aynı gecelik süreden; dolunca sabaha kadar kapalı
 *  - tarayıcı: kısa açılış, gecelik toplam, dolunca acil
 *  - yapay zekâ: ilk süre rahat, sonra her girişte büyüyen bekleme; hiç kapanmaz
 *  - diğer gerekliler (banka, ders, not): ilk süre beklemesiz, sonra sabit kısa bekleme; hiç kapanmaz
 * Sınır bekletmek değil süredir; ikisi de tempoya göre değişir.
 * Bir gece, uykunun bitiş saatiyle tanınır: gece yarısı ya da gün dönümü geçince haklar yenilenmez.
 */
object Gece {
    private fun t(vararg v: Int) = v[Kapi.tempo.coerceIn(0, 2)]
    /** Medyacı: gecelik toplam ve bunun içinde en çok Reels (dk) */
    val medyaDk: Int get() = t(20, 15, 10)
    val reelsDk: Int get() = t(10, 10, 5)
    val bekle: Int get() = t(0, 10, 20)
    /** Tarayıcı: bir açılış ve gecelik toplam (0 = sınırsız), dk */
    val tarAdim: Int get() = t(15, 10, 5)
    val tarToplam: Int get() = t(0, 30, 15)

    private fun nk(until: Long?) = ((until ?: System.currentTimeMillis()) / 3_600_000L).toString()
    /** Bu gecenin başlangıcı; ilk soruşta bulunur, gece boyunca değişmez */
    private fun bas(until: Long?): Long {
        val p = Db.flagStr("geceBas").split('|'); val k = nk(until)
        if (p.size == 2 && p[0] == k) return p[1].toLongOrNull() ?: 0L
        val s = System.currentTimeMillis() - Kapi.sleepElapsedMin() * 60_000L
        Db.setFlagStr("geceBas", "$k|$s"); return s
    }

    /** Medyacının bu gece iş için kalan süresi (dk): gerçekte kalınan süre sayılır, erken çıkanın hakkı yanmaz */
    fun medyaKalan(until: Long? = Policy.current().until): Int {
        val b = bas(until); val son = b + 14 * 3_600_000L
        val ms = Db.workBetween(b, son).filter { it.first in Medya.apps || oyalayici(it.first) }.sumOf { minOf(it.third, son) - maxOf(it.second, b) }
        return ((medyaDk * 60_000L - ms) / 60_000L).toInt().coerceAtLeast(0)
    }

    fun reelsMs(until: Long? = Policy.current().until): Int = Db.flagStr("geceReels").split('|').let { if (it.size == 2 && it[0] == nk(until)) it[1].toIntOrNull() ?: 0 else 0 }
    fun reelsEkle(ms: Int, until: Long? = Policy.current().until) = Db.setFlagStr("geceReels", "${nk(until)}|${reelsMs(until) + ms}")

    /** Tarayıcı bu saatte gece kapısından mı geçer (yalnız akıllı planın uykusunda; velinin kendi listesi olduğu gibi kalır) */
    fun tarayici(pkg: String, m: Mode = Policy.current().mode): Boolean = pkg in Oturum.URL_BAR && Policy.isSleep(m) && Smart.isPlanMode(m.id)
    /** Bu gece tarayıcılarda geçen süre (dk) */
    fun tarKullanilan(ctx: Context): Int = if (!Usage.granted(ctx)) 0 else
        (Usage.range(ctx, bas(Policy.current().until), System.currentTimeMillis()).perApp.filterKeys { it in Oturum.URL_BAR }.values.sum() / 60_000).toInt()

    // ---- gerekli uygulamalar
    const val YZ = 2; const val DIGER = 3
    /** Yapay zekâ ve diğer gereklilerin gecedeki rahat süresi (dk); ikisi ayrı sayılır, kendi içinde ortaktır */
    val rahat: Int get() = t(60, 30, 15)
    private fun oyalayici(pkg: String) = Auto.kindOf(pkg) in 1..3
    private fun planUykusu(m: Mode) = !Vicdan.tam && Policy.isSleep(m) && Smart.isPlanMode(m.id)
    /** Gerekli ama oyalayan (YouTube gibi); medyacının uygulaması kendi kuralında */
    fun oyalayan(pkg: String, m: Mode = Policy.current().mode): Boolean = planUykusu(m) && oyalayici(pkg) && Smart.neededNow(pkg) && !Medya.gerekli(pkg)
    private fun tur(pkg: String): Int = when {
        Medya.gerekli(pkg) || pkg in Oturum.URL_BAR || oyalayici(pkg) || Kapi.isPureMsg(pkg) || Auto.isPhoneComm(pkg) -> 0
        Auto.kindOf(pkg) == Auto.AI -> if (Oturum.niyet(pkg)) YZ else 0
        Smart.neededNow(pkg) && !Oturum.browserMi(pkg) -> DIGER
        else -> 0
    }
    /** Uykuda hiç kapanmayan, süreyle bekletilen tür: YZ, DIGER ya da 0 */
    fun sureli(pkg: String, m: Mode = Policy.current().mode): Int = if (planUykusu(m)) tur(pkg) else 0
    /** Bu gece o türde geçen süre (dk) */
    fun gecen(ctx: Context, g: Int): Int = if (!Usage.granted(ctx)) 0 else
        (Usage.range(ctx, bas(Policy.current().until), System.currentTimeMillis()).perApp.filterKeys { tur(it) == g }.values.sum() / 60_000).toInt()

    private fun ust(g: Int): Int = Db.flagStr("geceUst$g").split('|').let { if (it.size == 2 && it[0] == nk(Policy.current().until)) it[1].toIntOrNull() ?: 0 else 0 }
    /** Rahat süre dolduktan sonra yapılan giriş sayılır: yapay zekâda bekleme her seferinde büyür */
    fun ustGir(g: Int) = Db.setFlagStr("geceUst$g", "${nk(Policy.current().until)}|${ust(g) + 1}")
    class Kapi2(val sureler: List<Int>, val bekle: Int, val doldu: Boolean)
    fun kapi(g: Int, gecen: Int, girdi: Int = ust(g)): Kapi2 {
        val k = rahat - gecen
        if (k <= 0) return Kapi2(listOf(5), if (g == YZ) minOf(120, 30 * (girdi + 1)) else 10, true)
        val l = (if (g == YZ) listOf(5, 15) else listOf(5, 15, 30)).filter { it <= k }.ifEmpty { listOf(5) }
        return Kapi2(l, if (g == YZ) bekle else 0, false)
    }
    /** İçerideyken süre bitti, "Devam": rahat süre varken en çok 15 dk, dolunca 5 */
    fun adim(gecen: Int): Int = (rahat - gecen).coerceIn(5, 15)
    fun grupAdi(g: Int) = if (g == YZ) "yapay zekâda" else "gerekli uygulamalarda"

    /** Muhasebe ve hatırlatma için: bu gece kısa kapıdan girildi */
    fun gir(pkg: String) = Db.logToplu { Db.logInc("gcN"); Db.logInc("gc:$pkg") }
    /** Son 7 günün kaç gecesinde girildi */
    fun haftaGece(from: Int = 0): Int = (from until from + 7).count { Db.logDay(Gun.key(it)).optInt("gcN") > 0 }
    fun soz(): String = haftaGece().let { if (it >= 2) "Bu hafta $it gece girdin. İşlerini gündüz bitir; gece uykunun hakkı." else "İşlerini gündüz bitir; gece uykunun hakkı." }
}
