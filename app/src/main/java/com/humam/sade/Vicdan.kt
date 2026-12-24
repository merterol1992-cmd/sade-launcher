package com.humam.sade

import android.app.Activity
import android.content.Context

/**
 * "Mola": kurallar bir süre uygulanmaz; dikkat dağıtan uygulama açılırken yalnız hatırlatma ekranı çıkar.
 * Bildirimler, sayaçlar ve kayıt aynen sürer, plan silinmez.
 *
 * Planı olan için kolay kaçış değildir: en uzun 7 gün, 30 günde bir kez, kendiliğinden biter ve uyku saatinde kurallar yine geçerlidir.
 * Süresiz hâli yalnız plansız kişiye açıktır; plan kurulunca biter. Planı durdurmak kısa yol değildir: [ARALIK] gün planlı gibi sayılır.
 * Veli PIN'i açıkken geçersizdir. Kişinin elle başlattığı mod ya da Sessizlik kendi isteğidir, uygulanır.
 */
object Vicdan {
    private const val KEY = "molaBitis"; private const val DAY = 86_400_000L
    const val ARALIK = 30
    /** Bitiş anı; -1 süresiz (yalnız plansız), 0 hiç */
    private fun bitis() = Db.flagStr(KEY).toLongOrNull() ?: 0L
    /** Planı var ya da son [ARALIK] günde durdurdu: süresiz kapatma yok */
    fun korumali(now: Long = System.currentTimeMillis()): Boolean =
        Smart.current != null || (Db.flagStr("planDurdu").toLongOrNull()?.let { now - it < ARALIK * DAY } ?: false)
    /** Plan durduruldu: süresiz hâl varsa düşer, yeniden canlanmaz */
    fun planDurdu(now: Long = System.currentTimeMillis()) { Db.setFlagStr("planDurdu", now.toString()); if (bitis() == -1L) Db.setFlagStr(KEY, "") }
    /** Mola başlatılmış ve sürüyor mu (uyku saatinden bağımsız) */
    val acik: Boolean get() = !Db.pinOn && bitis().let { it > System.currentTimeMillis() || (it == -1L && !korumali()) }
    /** Şu an kurallar yerine yalnız hatırlatma mı geçerli */
    val on: Boolean get() = acik && !(korumali() && Policy.isSleep(Policy.current().mode))
    /** Kendiliğinden ya da erken bitmiş son molanın bitişi */
    fun bittiAt(): Long = bitis().takeIf { it in 1..System.currentTimeMillis() } ?: 0L

    fun basla(gun: Int, now: Long = System.currentTimeMillis()) {
        // bugünlük: gece yarısına kadar
        val b = when (gun) { -1 -> -1L; 1 -> java.util.Calendar.getInstance().apply { timeInMillis = now; add(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0) }.timeInMillis
            else -> now + minOf(gun, 7) * DAY }
        Db.setFlagStr(KEY, b.toString()); if (gun > 0) Db.setFlagStr("molaSon", now.toString())
        Db.logInc("mola"); runCatching { FocusService.poke() }
    }
    fun bitir() { Db.setFlagStr(KEY, System.currentTimeMillis().toString()); runCatching { FocusService.poke() } }
    /** Yeni mola hakkına kalan gün (0: var) */
    fun kalanGun(now: Long = System.currentTimeMillis()): Int {
        val son = Db.flagStr("molaSon").toLongOrNull() ?: return 0
        return ((son + ARALIK * DAY - now + DAY - 1) / DAY).toInt().coerceAtLeast(0)
    }

    fun durum(): String = bitis().let { b -> when {
        !acik -> if (!korumali()) "Kurallar yerine yalnız hatırlatma ekranı" else if (kalanGun() > 0) "Yeni mola ${kalanGun()} gün sonra" else "En çok 7 gün, ayda bir; uyku saati yine kapalı"
        b == -1L -> "Yalnız hatırlatma ekranı çıkar · dokun: kuralları aç"
        else -> ((b - System.currentTimeMillis() + 3_600_000L - 1) / 3_600_000L).let { if (it > 24) "${(it + 23) / 24} gün kaldı" else "$it saat kaldı" } + " · dokun: erken bitir"
    } }

    /** Girişten sonra 6 saat; çıkınca 3 dk içinde dönmezse ekran yeniden gelir */
    private const val PASS = 6 * 3_600_000L
    const val GRACE = 3 * 60_000L
    private fun until(pkg: String) = Db.flagStr("vic_$pkg").toLongOrNull() ?: 0L
    fun enter(pkg: String, now: Long = System.currentTimeMillis()) = Db.setFlagStr("vic_$pkg", (now + PASS).toString())
    fun left(pkg: String, now: Long) { if (until(pkg) > now + GRACE) Db.setFlagStr("vic_$pkg", (now + GRACE).toString()) }

    /** "Yine de gir"in açılması (sn): her girişte uzar. Yalnız mesaj yetmiyor; vazgeçme düğmesi ve kısa gecikme etkili (one sec, PNAS 2023). */
    fun bekle(count: Int): Int = (5 + 5 * count).coerceAtMost(30)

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
        val kalan = runCatching { Goals.todayOpen(ctx) }.getOrDefault(0)
        return when {
            m.id == Db.PRAYER_MODE -> "Namaz vakti girdi. Önce namaz mı?"
            Policy.isSleep(m) -> "Uyku saatin. Yarınki sen buna ne der?"
            lim in 1..dk -> "Bugün $dk dk oldu. Kendine koyduğun süre $lim dk idi."
            kalan > 0 -> "Bugün için yazdığın $kalan iş seni bekliyor."
            else -> null
        }
    }

    /** Sosyal medya, video ve oyunda günlük ortalama (dk), [from, to) */
    private fun ort(ctx: Context, from: Long, to: Long): Int {
        val gun = ((to - from) / DAY.toDouble()).coerceAtLeast(1.0)
        return (Usage.range(ctx, from, to).perApp.filter { Auto.kindOf(it.key) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.values.sum() / 60_000 / gun).toInt()
    }
    /** Mola bitince bir kez: mola günleri ile öncesinin gerçek sayısı */
    fun bitisMesaji(ctx: Context): Pair<String, String>? {
        val b = bittiAt(); val s = Db.flagStr("molaSon").toLongOrNull() ?: return null
        if (b == 0L || b <= s || System.currentTimeMillis() - b > 2 * DAY || Db.flagStr("molaSoz") == "$b") return null
        Db.setFlagStr("molaSoz", "$b")
        val m = ort(ctx, s, b); val o = ort(ctx, s - 7 * DAY, s)
        return "Molan bitti, kuralların geri geldi" to if (Usage.granted(ctx) && b - s > DAY) "Sosyal medya, video ve oyun: molada günde $m dk, önceki hafta $o dk." else "Plan kaldığı yerden sürüyor."
    }

    fun sor(a: Activity, done: () -> Unit) {
        if (acik) { bitir(); a.toast("Kurallar yeniden açık"); done(); return }
        if (Db.pinOn) { a.toast("Veli PIN'i açıkken kurallar kapatılamaz"); return }
        // Kararlı'da 24 saat dolduysa ikinci onay aynı satırdan verilir
        Kapi.pending()?.let { p -> if (p.kind == "mola" && p.ready()) { Kapi.confirmPending(a, done); return } }
        val plan = korumali()
        if (plan && kalanGun() > 0) { Pencere(a).setTitle("Mola hakkın ${kalanGun()} gün sonra").setMessage("Mola $ARALIK günde bir. Seni tek bir kural zorluyorsa onu birlikte ayarlayalım.")
            .setNegativeButton("Tamam", null).setPositiveButton("Ayarlayalım") { _, _ -> Konusma.openMuhasebe(a) }.show(); return }
        val opts = listOf("Tek bir uygulama ya da kural") + if (plan) listOf("Bugün farklı bir gün: bugünlük mola", "Hepsi ağır geldi: 7 gün mola") else listOf("Hiç kural istemiyorum, yalnız hatırlatsın")
        a.choose("Seni zorlayan ne?", opts) { w ->
            if (w == 0) { Konusma.openMuhasebe(a); return@choose }
            val gun = if (!plan) -1 else if (w == 1) 1 else 7
            Kapi.permanent(a, if (plan) "Mola ver" else "Kuralları kapat", (if (plan) "Kurallar ${if (gun == 1) "bugünlük" else "7 gün"} durur, sonra kendiliğinden geri gelir. Uyku saatinde yine geçerlidir. Mola hakkı $ARALIK günde bir."
                else "Süre sınırları ve engeller uygulanmaz. Akıllı planı kurarsan kurallar yeniden başlar.") + "\n\nSosyal medya, video ve oyun açılırken hatırlatma ekranı çıkar. Bildirimler ve kullanım kaydı sürer.", "mola", "$gun") { basla(gun); a.toast(if (plan) "Mola başladı" else "Kurallar kapandı"); done() }
        }
    }
}

/**
 * "İşim sosyal medya": Reels, Shorts akışında iş için sınırlı süre. Akış işin kendisi değil, kaynaklardan yalnız biridir;
 * bu yüzden izin turlarla verilir: tur en çok [TUR] dk, aralarında [ARA] dk, günde en çok [MAX] dk. Yalnız "İşim var" oturumunda.
 * Tur bitince akışa devam edilirse uygulama kapanır; paylaşım, mesaj, hesap işleri için yeniden "İşim var" denebilir. Uykuda uygulama kapalıdır; gecede tek kısa tur.
 */
object Medya {
    const val MAX = 30; const val TUR = 10; const val ARA = 45; const val NIGHT = 10
    val SURE = intArrayOf(10, 20, 30)
    var on: Boolean
        get() = Db.flag("medya")
        set(v) { Db.setFlag("medya", v); runCatching { FocusService.poke() } }
    var dk: Int
        get() = (Db.flagInt("medyaDk").takeIf { it > 0 } ?: 20).coerceAtMost(MAX)
        set(v) = Db.setFlagInt("medyaDk", v.coerceIn(10, MAX))

    fun usedSec(): Int = Db.logDay(Db.today()).optInt("medyaSn")
    fun leftMin(): Int = ((dk * 60 - usedSec() + 59) / 60).coerceAtLeast(0)

    enum class Tur { ACIK, AZ_KALDI, SIMDI_BITTI, KAPALI }
    /** Akışta bir video geçildi. gap: önceki videodan beri geçen süre (60 sn'den uzunu izleme sayılmaz) */
    fun watch(gap: Long, now: Long = System.currentTimeMillis()): Tur {
        val p = Db.flagStr("medyaTur").split('|'); var sec = p.getOrNull(0)?.toIntOrNull() ?: 0; val son = p.getOrNull(1)?.toLongOrNull() ?: 0L
        if (now - son >= ARA * 60_000L || now < son) sec = 0
        if (sec >= TUR * 60 || usedSec() >= dk * 60) return Tur.KAPALI
        val add = if (gap in 0..60_000L) (gap / 1000).toInt() else 5
        val yeni = sec + add
        Db.logInc("reelsIs"); Db.logAdd("medyaSn", add); Db.setFlagStr("medyaTur", "$yeni|$now")
        return when { yeni >= TUR * 60 || usedSec() >= dk * 60 -> Tur.SIMDI_BITTI; sec < (TUR - 2) * 60 && yeni >= (TUR - 2) * 60 -> Tur.AZ_KALDI; else -> Tur.ACIK }
    }
    fun bittiText() = if (leftMin() <= 0) "Bugünkü akış süren doldu ($dk dk). Paylaşım ve mesaj açık; akıştan çık." else "Tur bitti. Bulduğunu kaydet, akıştan çık. Yeni tur $ARA dk sonra."

    fun night(pkg: String, mode: Mode): Boolean = on && Db.workCap > 0 && Reels.watched(pkg) && Policy.isSleep(mode)
    /** Gece kaydı uykunun bitiş saatine bağlıdır: gece yarısı geçince hak yenilenmez */
    private fun nk(until: Long?) = ((until ?: System.currentTimeMillis()) / 3_600_000L).toString()
    fun nightLeft(until: Long? = Policy.current().until): Int {
        val p = Db.flagStr("medyaGece").split('|')
        return (NIGHT - if (p.size == 2 && p[0] == nk(until)) p[1].toIntOrNull() ?: 0 else 0).coerceAtLeast(0)
    }
    fun addNight(min: Int, until: Long? = Policy.current().until) = Db.setFlagStr("medyaGece", "${nk(until)}|${NIGHT - nightLeft(until) + min}")

    val YOLLAR = listOf(
        "Rakibin sayfasına doğrudan git" to "Akışa değil profiline gir, son 9 videosuna bak. Beş firmanın adını bir nota yaz; sıradaki işin bellidir.",
        "Akım seslerini listeden bul" to "TikTok Creative Center, akım olan sesleri ve videoları liste hâlinde gösterir. Instagram'da profesyonel hesabın varsa panelindeki öneri bölümüne bak.",
        "Kaydedilenler klasörü aç" to "Beğendiğini \"Kaydet\" ile klasöre at. Çekim günü akışa değil klasöre bak.",
        "Tura soruyla gir" to "\"Kafe videolarında ilk iki saniye nasıl açılıyor?\" gibi. Cevabı bulunca tur biter.")

    /** Açma ve kapatma. Açmak ve süreyi artırmak gevşetmedir: planı olanda tempoya göre bekletir. */
    fun sor(a: Activity, done: () -> Unit) {
        Kapi.pending()?.let { p -> if (p.kind == "medya" && p.ready()) { Kapi.confirmPending(a, done); return } }
        val opts = SURE.map { "Günde $it dk · ${it / TUR} tur" } + "Kaydırmadan nasıl bulurum?" + if (on) listOf("Kapat: işim sosyal medya değil") else emptyList()
        a.choose("Akışa iş için ne kadar bakman gerekiyor?\nÇoğu iş için 1-2 kısa tur yeter.", opts) { w ->
            if (w == SURE.size) { yollar(a); return@choose }
            if (w > SURE.size) { on = false; done(); return@choose }
            val v = SURE[w]
            if (on && v <= dk) { dk = v; done(); return@choose }
            Kapi.permanent(a, "İş için akış: günde $v dk", "\"İşim var\" diyerek girdiğinde Reels ve Shorts $TUR dakikalık turlarla açık olur, turlar arasında $ARA dk geçer. Süre dolunca akış kapanır; paylaşım ve mesaj açık kalır.\n\nUyku saatinde uygulama kapalıdır; gerçekten iş varsa gecede bir kez $NIGHT dk.", "medya", "$v") { ac(v); a.toast("Ayarlandı"); done() }
        }
    }
    fun ac(v: Int) { dk = v; on = true }
    fun yollar(a: Activity) = Pencere(a).setTitle("Kaydırmadan bul").setMessage(YOLLAR.joinToString("\n\n") { "${it.first}\n${it.second}" }).setPositiveButton("Tamam", null).show()
}
