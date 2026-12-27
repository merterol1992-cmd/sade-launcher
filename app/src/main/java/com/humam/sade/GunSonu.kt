package com.humam.sade

import android.app.Activity
import android.content.Context
import java.util.Calendar

/**
 * Gün sonu, iki ayrı yerde: telefon (Hikâyem'in ilk ekranı: üç cümle ve yarın için en çok bir öneri) ve Ahiret Yolum (bahçede açan çiçekler ve en çok bir nazik öneri).
 * Öneri hep azaltmaya ya da küçük bir adıma dönüktür, kabul edilmeden hiçbir şey değişmez; "Şimdi değil" denirse o konu üç gün sorulmaz.
 */
object GunSonu {
    /** k: konu (susturma anahtarı) · soru · düğme · kabul edilince yapılacak */
    class Oneri(val k: String, val soru: String, val evet: String, val yap: (Activity) -> Unit)
    class Ozet(val dk: Int, val fark: Int?, val enCok: String?, val enCokDk: Int, val reelsDk: Int, val reelsN: Int, val sosyal: Int, val vazgec: Int)

    fun dur(m: Int) = if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
    private fun bes(x: Double) = (Math.round(x / 5).toInt() * 5).coerceAtLeast(5)
    private fun sustu(k: String) = Db.flagStr("gs_$k") > Gun.key(0)
    fun sustur(k: String, gun: Int = 3) = Db.setFlagStr("gs_$k", Gun.key(-gun))

    // ---------------------------------------------------------------- telefon

    /** off 0: bugün (şu ana kadar, dünün aynı saatiyle karşılaştırılır) · 1: dün (önceki günle) */
    fun ozet(ctx: Context, off: Int): Ozet? {
        if (!Usage.granted(ctx)) return null
        val gun = 86_400_000L; val bas = Gun.startMs() - off * gun; val son = if (off == 0) System.currentTimeMillis() else bas + gun
        fun al(s: Long, e: Long) = Usage.range(ctx, s, e).perApp.filterKeys { it != ctx.packageName }
        val u = al(bas, son); val once = (al(bas - gun, son - gun).values.sum() / 60_000L).toInt(); val dk = (u.values.sum() / 60_000L).toInt()
        val log = Db.logDay(Gun.key(off)); val ust = u.filter { Auto.kindOf(it.key) != Auto.NONE }.maxByOrNull { it.value }?.takeIf { it.value >= 5 * 60_000L }
        return Ozet(dk, if (once < 5) null else dk - once, ust?.let { Apps.labelOf(ctx, it.key) }, ((ust?.value ?: 0L) / 60_000L).toInt(), (Reels.sureMs(log) / 60_000L).toInt(), Reels.adet(log),
            (u.filter { Auto.kindOf(it.key) == Auto.SOCIAL }.values.sum() / 60_000L).toInt(), log.optInt("cancel"))
    }
    /** Büyük sayının altındaki en çok üç cümle */
    fun cumleler(o: Ozet, off: Int): List<String> = listOfNotNull(
        o.fark?.let { f -> val b = off == 0
            if (f <= -5) (if (b) "Dün bu saate göre ${dur(-f)} az. Maşallah." else "Önceki günden ${dur(-f)} az. Maşallah.") else if (f >= 5) (if (b) "Dün bu saate göre ${dur(f)} fazla." else "Önceki günden ${dur(f)} fazla.")
            else if (b) "Dün bu saatteki kadar." else "Önceki günle aynı." },
        o.enCok?.let { "En çok $it: ${dur(o.enCokDk)}." },
        if (o.reelsDk > 0) "Kısa videoya ${dur(o.reelsDk)} gitti (${o.reelsN} video)." else if (o.vazgec > 0) "Bekleme ekranında ${o.vazgec} kez vazgeçtin." else null)

    /** Son uyku diliminde dikkat dağıtıcıda geçen dakika. Uyku saati kişinin kendi düzeninden (gece çalışan, vardiyalı) alınır; bilinmiyorsa 0 */
    fun uykudaDk(ctx: Context, now: Long = System.currentTimeMillis()): Int { val (s, e) = sonUyku(now) ?: return 0
        return (Usage.range(ctx, s, e).perApp.filter { Auto.kindOf(it.key) != Auto.NONE }.values.sum() / 60_000L).toInt() }
    /** En son bitmiş uyku dilimi (başlangıç, bitiş) */
    fun sonUyku(now: Long = System.currentTimeMillis()): Pair<Long, Long>? { if (!Smart.hasProfile) return null
        val p0 = Smart.effectiveProfile()
        for (geri in 0..2) { val c = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -geri) }; val p = p0.forDay(Policy.dayIndex(c))
            c.set(Calendar.HOUR_OF_DAY, p.sleep / 60); c.set(Calendar.MINUTE, p.sleep % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            val s = c.timeInMillis; val e = s + Smart.sleepLen(p) * 60_000L; if (e <= now) return if (now - e < 24 * 3_600_000L) s to e else null }
        return null }

    /** Yarın için tek öneri. Sıra: uyku, kısa video, sosyal medya. Veli kilidindeki kurallara dokunmaz */
    fun oneri(ctx: Context, o: Ozet, off: Int): Oneri? {
        val g = if (off == 0) "Yarın" else "Bugün"; val nKey = Yol.dayKey(if (off == 0) -1 else 0)
        if (!sustu("uyku") && Yol.niyet(Yol.day(nKey)).isEmpty()) { val u = uykudaDk(ctx)
            if (u >= 10) return Oneri("uyku", "Uyku saatinde $u dk telefondaydın. Bu sefer telefonu başka odada bırakıp yatalım mı?", "Niyet ettim") { Yol.edit(nKey) { it.put("niyet", "Telefonu başka odada bırakıp yatmak") } } }
        if (Db.pinOn || Vicdan.tam) return null
        if (!sustu("reels")) {
            if (!KisaHak.on && o.reelsDk >= 15) { val x = bes(o.reelsDk * .75).coerceAtMost(o.reelsDk - 5).coerceAtLeast(5)
                return Oneri("reels", "$g kısa video en çok $x dk olsun mu? (yaklaşık ${KisaHak.video(x)} video)", "Olsun") { Bekleyen.kisaHak(KisaHak.DK + x) } }
            val h = KisaHak.hak
            if (h in KisaHak.DK until KisaHak.ORAN && (1..3).all { Db.logDay(Gun.key(it)).let { l -> l.length() > 0 && l.optLong("kvMs") <= KisaHak.dkOf(h) * 60_000L } }) { val d = KisaHak.dkOf(h)
                if (d > 10) return Oneri("reels", "Üç gündür kısa video süreni aşmadın. $d dk yerine ${d - 5} dk olsun mu?", "Olsun") { Bekleyen.kisaHak(h - 5) } }
        }
        // plan varsa sosyal medya süresini haftalık adımlarla plan indirir
        if (!sustu("sosyal") && Smart.current == null) { val lim = Db.catLimit(Auto.SOCIAL)
            if (lim == 0 && o.sosyal >= 45) { val x = bes(o.sosyal * .85).coerceAtMost(o.sosyal - 5); return Oneri("sosyal", "$g sosyal medya en çok ${dur(x)} olsun mu?", "Olsun") { sosyalYaz(x) } }
            if (lim > 15 && o.sosyal <= lim) { val l = (1..3).map { Plan.day(ctx, it) }
                if (l.all { it.any && (it.byKind[Auto.SOCIAL] ?: 0) <= lim }) { val x = bes(lim * .9).coerceAtMost(lim - 5); return Oneri("sosyal", "Üç gündür sosyal medya süreni aşmadın. ${dur(lim)} yerine ${dur(x)} olsun mu?", "Olsun") { sosyalYaz(x) } } } }
        return null
    }
    private fun sosyalYaz(x: Int) { Db.setCatLimit(Auto.SOCIAL, x); Db.clearCatLimitPending(Auto.SOCIAL); runCatching { FocusService.poke() } }

    /** Yatmadan önceki bildirim: tek bakışta sonuç */
    fun bildirim(ctx: Context): String { val o = runCatching { ozet(ctx, 0) }.getOrNull() ?: return "Dokun, günü birlikte kapatalım."
        val on = runCatching { oneri(ctx, o, 0) }.getOrNull()
        return listOfNotNull("Bugün telefonda ${dur(o.dk)}.", cumleler(o, 0).firstOrNull(), on?.soru ?: "Dokun, günü birlikte kapatalım.").joinToString(" ") }

    // ---------------------------------------------------------------- bahçe

    private val SAYI = arrayOf("", "Bir", "İki", "Üç", "Dört", "Beş")
    /** Bugün açanlar: vakit namazları tek satırda toplanır */
    fun acanlar(o: org.json.JSONObject = Yol.day()): List<String> { val n = (0..4).count { Bitki.yapti(it, o) }
        return listOfNotNull(if (n > 0) "${SAYI[n]} vakit namaz" else null) + (5 until Bitki.AD.size).filter { Bitki.yapti(it, o) }.map { Bitki.AD[it] } }
    fun bahceYazi(n: Int) = if (n == 0) "Bugün bahçen sessiz geçti." else if (n == 1) "Bugün bahçende bir çiçek açtı." else "Bugün bahçende $n çiçek açtı."

    /** Yatsı girdikten imsaka kadar, günde bir kez kendiliğinden sorulur */
    fun bekler(): Boolean = Db.flag("gsBahce", true) && Avlu.vakitNo() == 4 && Db.flagStr("bgSon") != Yol.dayKey() && (0..13).any { Avlu.cicek(Yol.day(Yol.dayKey(it))) > 0 }
    fun goruldu() = Db.setFlagStr("bgSon", Yol.dayKey())

    private class Amel(val k: String, val i: Int, val soru: String, val niyet: String)
    private val AMEL = listOf(
        Amel("namaz", 0, "Sabah namazı üç gündür işaretlenmedi. Bu gece ona niyet ederek yatalım mı?", "Sabah namazına kalkmak"),
        Amel("kuran", 5, "Üç gündür Kur'an'a vakit kalmadı. Yarın bir sayfaya niyet edelim mi?", "Kur'an'dan bir sayfa okumak"),
        Amel("zikir", 6, "Üç gündür zikre vakit kalmadı. Yarın otuz üç istiğfara niyet edelim mi?", "Otuz üç kez istiğfar etmek"),
        Amel("hadis", 9, "Üç gündür günün hadisine vakit kalmadı. Yarın bir hadise niyet edelim mi?", "Günün hadisini okumak"),
        Amel("kitap", 11, "Üç gündür kitaba vakit kalmadı. Yarın birkaç sayfaya niyet edelim mi?", "Kitaptan birkaç sayfa okumak"))
    /** En çok bir nazik öneri: üç gündür boş kalan bir amel ya da yerleşmiş bir amelde küçük bir adım. Mazeretli günler ve yarına niyeti olan için sorulmaz */
    fun yolOneri(): Oneri? {
        val gun = (0..6).map { Yol.day(Yol.dayKey(it)) }; val yarin = Yol.dayKey(-1)
        // yeni başlayana "üç gündür" denmez
        val eski = (3..14).any { Avlu.cicek(Yol.day(Yol.dayKey(it))) > 0 }
        if (eski && Yol.niyet(Yol.day(yarin)).isEmpty() && gun.take(3).none { Mazeret.count(it) > 0 })
            AMEL.firstOrNull { x -> Yol.on(x.k) && !sustu("yol_${x.k}") && (x.i != 0 || Ahiret.vakitOn(0)) && gun.take(3).none { Bitki.yapti(x.i, it) } }?.let { x -> return Oneri("yol_${x.k}", x.soru, "Niyet ettim") { Yol.edit(yarin) { it.put("niyet", x.niyet) } } }
        val h = Yol.kuranGoal
        if (Yol.on("kuran") && !sustu("yol_art") && h < 3 && Yol.hatimDaysLeft() == null && gun.all { it.optInt("kuran") >= h })
            return Oneri("yol_art", "Yedi gündür Kur'an'ı bırakmadın. Günde $h sayfayı ${h + 1} yapalım mı?", "Yapalım") { Yol.setNum("kuranGoal", h + 1) }
        return null
    }
}
