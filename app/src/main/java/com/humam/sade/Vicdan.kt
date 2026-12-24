package com.humam.sade

import android.app.Activity
import android.content.Context

/**
 * "Engeller kapalı" kipi: akıllı plan, süre sınırları ve kilitler uygulanmaz; dikkat dağıtan uygulama açılırken
 * yalnız süresiz bir hatırlatma ekranı çıkar, karar kişinindir. Bildirimler, sayaçlar ve kayıt aynen sürer.
 * Plan ve kurallar silinmez: yeniden açılınca kaldığı yerden devam eder.
 * Veli PIN'i açıkken geçersizdir. Kişinin elle başlattığı mod ya da Sessizlik kendi isteğidir, uygulanır.
 */
object Vicdan {
    private const val KEY = "engelKapali"
    val on: Boolean get() = Db.flag(KEY) && !Db.pinOn
    fun set(v: Boolean) { Db.setFlag(KEY, v); Db.logInc(if (v) "vicdanAc" else "vicdanKapat"); runCatching { FocusService.poke() } }

    /** Girişten sonra 6 saat; çıkınca 3 dk içinde dönmezse ekran yeniden gelir */
    private const val PASS = 6 * 3_600_000L
    const val GRACE = 3 * 60_000L
    private fun until(pkg: String) = Db.flagStr("vic_$pkg").toLongOrNull() ?: 0L
    fun enter(pkg: String, now: Long = System.currentTimeMillis()) = Db.setFlagStr("vic_$pkg", (now + PASS).toString())
    fun left(pkg: String, now: Long) { if (on && until(pkg) > now + GRACE) Db.setFlagStr("vic_$pkg", (now + GRACE).toString()) }

    fun decide(ctx: Context, pkg: String, now: Long): Policy.Decision {
        if (pkg == ctx.packageName) return Policy.Decision.Allow
        val a = Policy.current(now); val kind = Auto.kindOf(pkg); val c = Db.cfg(pkg)
        if (a.manual && (pkg in a.mode.block || (a.mode.id == Db.SILENCE_MODE && kind != Auto.NONE)))
            return Policy.Decision.Block("${a.mode.name}. ${Policy.untilText(a.until)}".trim() + " Bunu sen başlattın.", a.until)
        val dikkat = kind == Auto.SOCIAL || kind == Auto.VIDEO || kind == Auto.GAME || c.block || c.friction
        return if (!dikkat || until(pkg) > now) Policy.Decision.Allow else Policy.Decision.Friction(false)
    }

    /** Hatırlatma ekranında o ana uyan satır: engellemez, yalnız gerçeği söyler */
    fun satir(ctx: Context, pkg: String): String? {
        val m = Policy.current().mode; val kind = Auto.kindOf(pkg); val dk = if (Usage.granted(ctx)) Usage.todayMs(ctx, pkg) / 60_000 else 0L
        val lim = listOf(Policy.limitOf(pkg), if (kind != Auto.NONE) Db.catLimit(kind) else 0).filter { it > 0 }.minOrNull() ?: 0
        val is_ = runCatching { Goals.todayOpen(ctx) }.getOrDefault(0)
        return when {
            m.id == Db.PRAYER_MODE -> "Namaz vakti girdi. Önce namaz mı?"
            Policy.isSleep(m) -> "Uyku saatin. Yarınki sen buna ne der?"
            lim in 1..dk -> "Bugün $dk dk oldu. Kendine koyduğun süre $lim dk idi."
            is_ > 0 -> "Bugün için yazdığın $is_ iş seni bekliyor."
            else -> null
        }
    }

    /** Kapatma, planı gevşetmek gibidir: tempoya göre bekletir, Kararlı'da 24 saat sonra ikinci onay ister. Açmak anında. */
    fun sor(a: Activity, done: () -> Unit) {
        if (Db.flag(KEY)) { set(false); a.toast("Akıllı plan ve engeller yeniden açık"); done(); return }
        if (Db.pinOn) { a.toast("Veli PIN'i açıkken kapatılamaz"); return }
        // Kararlı'da 24 saat dolduysa ikinci onay aynı satırdan verilir
        Kapi.pending()?.let { p -> if (p.kind == "vicdan" && p.ready()) { Kapi.confirmPending(a, done); return } }
        Kapi.permanent(a, "Engelleri kapat", "Bütün uygulamalar serbest olur. Sosyal medya, video ve oyun açılırken yalnız süresiz bir hatırlatma ekranı çıkar.\n\n" +
            "Bildirimler, sayaçlar ve kullanım kaydı sürer. Planın silinmez; istediğin an tek dokunuşla geri açarsın.", "vicdan") { set(true); a.toast("Engeller kapandı"); done() }
    }
}

/**
 * "İşim sosyal medya": kısa video izlemesi gereken kişi. İş oturumunda günlük süresi kadar Reels/Shorts uyarılmaz ve kapatılmaz;
 * izlenen süre ayrı sayılır. Uyku saatinde uygulama yine kapalıdır, iş için gecede en çok [NIGHT] dk açılır.
 */
object Medya {
    const val NIGHT = 20
    val SURE = intArrayOf(30, 60, 90, 120, 180)
    var on: Boolean
        get() = Db.flag("medya")
        set(v) { Db.setFlag("medya", v); if (v) dk = dk; runCatching { FocusService.poke() } }
    /** Günde işi için kaç dakika kısa video izlemesi gerekiyor (kişinin cevabı) */
    var dk: Int
        get() = Db.flagInt("medyaDk").takeIf { it > 0 } ?: 60
        // iş oturumlarının günlük toplamı bundan kısa kalmasın (paylaşım, mesaj da iş)
        set(v) { Db.setFlagInt("medyaDk", v); if (Db.workCap < v + 60) Db.workCap = v + 60 }

    fun usedSec(): Int = Db.logDay(Db.today()).optInt("medyaSn")
    fun leftMin(): Int = ((dk * 60 - usedSec() + 59) / 60).coerceAtLeast(0)
    /** İki kısa video arasındaki süre izlenmiş sayılır; uzun ara (en çok 60 sn) sayılmaz */
    fun watch(gapMs: Long) { Db.logInc("reelsIs"); Db.logAdd("medyaSn", if (gapMs in 0..60_000L) (gapMs / 1000).toInt() else 5) }

    fun night(pkg: String, mode: Mode): Boolean = on && Db.workCap > 0 && Reels.watched(pkg) && Policy.isSleep(mode)
    /** Gece kaydı uykunun bitiş saatine bağlıdır: gece yarısı geçince hak yenilenmez */
    private fun nk(until: Long?) = ((until ?: System.currentTimeMillis()) / 3_600_000L).toString()
    fun nightLeft(until: Long? = Policy.current().until): Int {
        val p = Db.flagStr("medyaGece").split('|')
        return (NIGHT - if (p.size == 2 && p[0] == nk(until)) p[1].toIntOrNull() ?: 0 else 0).coerceAtLeast(0)
    }
    fun addNight(min: Int, until: Long? = Policy.current().until) = Db.setFlagStr("medyaGece", "${nk(until)}|${NIGHT - nightLeft(until) + min}")
}
