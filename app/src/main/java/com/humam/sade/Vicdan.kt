package com.humam.sade

import android.app.Activity
import android.content.Context

/**
 * Plana ara verme. İki hâli var, ikisi de kendiliğinden biter:
 *  - Mola (1 ya da 7 gün): günlük haklar iki katı, planın kapalı saatleri bekletmeli. Uyku, namaz ve elle başlatılan modlar aynı.
 *  - "Silesim geliyor" (7 gün): hiçbir kural yok; plan silinmez, kayıt sürer. Yalnız kişinin o an elle başlattığı mod uygulanır.
 * Kolay kaçış değildir: 1 günlük mola 30 günde 2; 7 günlük mola ile tam kapatma ortak hak, 30 günde 1. Veli PIN'i varken yok.
 */
object Vicdan {
    private const val KEY = "molaBitis"; private const val DAY = 86_400_000L
    const val ARALIK = 30
    const val BIR = "1"; const val YEDI = "7"; const val TAM = "tam"
    private fun bitis() = Db.flagStr(KEY).toLongOrNull() ?: 0L
    private fun tur() = Db.flagStr("molaTur")
    /** Tam kapatma o anda geçerli mi (ileri saatler için de sorulabilir) */
    fun tamAt(now: Long): Boolean = Koruma.kapali || (!Db.pinOn && tur() == TAM && bitis() > now)
    val tam: Boolean get() = tamAt(System.currentTimeMillis())
    val mola: Boolean get() = !Db.pinOn && tur() != TAM && bitis() > System.currentTimeMillis() && Smart.planVar
    val acik: Boolean get() = tam || mola
    /** Günlük hakların katı */
    val kat: Int get() = if (mola) 2 else 1
    fun bittiAt(): Long = bitis().takeIf { it in 1..System.currentTimeMillis() } ?: 0L

    fun basla(t: String, now: Long = System.currentTimeMillis()) {
        val b = now + (if (t == BIR) 1 else 7) * DAY
        Db.setFlagStr("molaTur", t); Db.setFlagStr(KEY, "$b"); Db.setFlagStr("molaSon", "$now")
        if (t == BIR) Db.setFlagStr("molaBir", (birler() + now).takeLast(4).joinToString(",")) else Db.setFlagStr("molaYedi", "$now")
        if (t != TAM) Db.setFlagStr("molaAralik", (araliklar() + "$now-$b").takeLast(8).joinToString(","))
        Db.logInc(if (t == TAM) "rahat" else "mola"); runCatching { FocusService.poke() }
    }
    fun bitir(now: Long = System.currentTimeMillis()) {
        if (tur() != TAM) araliklar().toMutableList().let { l -> if (l.isNotEmpty()) { l[l.size - 1] = l.last().substringBefore('-') + "-$now"; Db.setFlagStr("molaAralik", l.joinToString(",")) } }
        Db.setFlagStr(KEY, "$now"); runCatching { FocusService.poke() }
    }
    private fun birler() = Db.flagStr("molaBir").split(',').mapNotNull { it.toLongOrNull() }
    private fun araliklar() = Db.flagStr("molaAralik").split(',').filter { it.contains('-') }
    /** Geçmiş bir günün hak katı: mola günleri seriyi eski hakla bozmasın */
    fun katAt(from: Long, to: Long): Int = if (araliklar().any { a -> val s = a.substringBefore('-').toLongOrNull() ?: 0L; val e = a.substringAfter('-').toLongOrNull() ?: 0L; s < to && e > from }) 2 else 1

    /** Yanlışlıkla ya da denemek için başlatıldıysa: ilk 1 saatte bitirilirse hak yanmaz (30 günde bir) */
    private fun iadeOlur(now: Long): Boolean = (Db.flagStr("molaSon").toLongOrNull() ?: 0L).let { now - it in 0..3_600_000L } && now - (Db.flagStr("molaIade").toLongOrNull() ?: 0L) >= ARALIK * DAY
    fun erkenBitir(now: Long = System.currentTimeMillis()): Boolean {
        val iade = iadeOlur(now)
        if (iade) { if (tur() == BIR) Db.setFlagStr("molaBir", birler().dropLast(1).joinToString(",")) else Db.setFlagStr("molaYedi", ""); Db.setFlagStr("molaIade", "$now") }
        bitir(now); return iade
    }

    /** Bu tür için yeni hakka kalan gün (0: var) */
    fun kalanGun(t: String, now: Long = System.currentTimeMillis()): Int {
        val son = if (t == BIR) birler().filter { now - it < ARALIK * DAY }.let { if (it.size < 2) null else it[it.size - 2] } else Db.flagStr("molaYedi").toLongOrNull()
        return if (son == null) 0 else ((son + ARALIK * DAY - now + DAY - 1) / DAY).toInt().coerceAtLeast(0)
    }

    private fun kalanText(): String = ((bitis() - System.currentTimeMillis() + 3_600_000L - 1) / 3_600_000L).let { if (it > 24) "${(it + 23) / 24} gün" else "$it saat" }
    fun ad(): String = if (Koruma.kapali) "Koruma kapalı" else if (tam) "Kurallar kapalı" else if (mola) "Moladasın" else "Mola ver"
    fun durum(): String = when {
        Koruma.kapali -> "Uygulamalar bekletilmeden açılıyor · dokun: korumayı aç"
        tam -> "Plan ${kalanText()} sonra döner · dokun: şimdi aç"
        mola -> "Haklar 2 katı · ${kalanText()} kaldı · dokun: erken bitir"
        Smart.current == null -> "Önce plan gerekir"
        else -> "1 ya da 7 gün: haklar 2 katı"
    }
    /** Ana ekrandaki kısa durum */
    fun kisa(): String = if (Koruma.kapali) "Koruma kapalı" else if (tam) "Kurallar kapalı · ${kalanText()}" else "Mola · ${kalanText()}"

    /** Tam kapatmada: yalnız kişinin o an elle başlattığı mod ya da Sessizlik uygulanır */
    fun decide(ctx: Context, pkg: String, now: Long): Policy.Decision {
        val a = Policy.current(now)
        if (pkg != ctx.packageName && a.manual && (pkg in a.mode.block || (a.mode.id == Db.SILENCE_MODE && Auto.kindOf(pkg) != Auto.NONE)))
            return Policy.Decision.Block("${a.mode.name}. ${Policy.untilText(a.until)}".trim() + " Bunu sen başlattın.", a.until)
        return Policy.Decision.Allow
    }

    /** Sosyal medya, video ve oyunda günlük ortalama (dk), [from, to) */
    private fun ort(ctx: Context, from: Long, to: Long): Int {
        val gun = ((to - from) / DAY.toDouble()).coerceAtLeast(1.0)
        return (Usage.range(ctx, from, to).perApp.filter { Auto.kindOf(it.key) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.values.sum() / 60_000 / gun).toInt()
    }
    /** Bitince bir kez: o günler ile öncesinin gerçek sayısı */
    fun bitisMesaji(ctx: Context): Pair<String, String>? {
        val b = bittiAt(); val s = Db.flagStr("molaSon").toLongOrNull() ?: return null
        if (b == 0L || b <= s || System.currentTimeMillis() - b > 2 * DAY || Db.flagStr("molaSoz") == "$b") return null
        Db.setFlagStr("molaSoz", "$b")
        val m = ort(ctx, s, b); val o = ort(ctx, s - 7 * DAY, s)
        return "Hoş geldin, kaldığın yerden" to "Mola bitti, planın geri geldi. " + if (Usage.granted(ctx) && b - s > DAY) "Sosyal medya, video ve oyun: molada günde $m dk, önceki hafta $o dk." else "Hiçbir kaydın silinmedi."
    }

    /** Mola bitince uygulama ilk açıldığında bir kez: suçlamadan karşılar, ağır geliyorsa hafifletmeyi önerir */
    fun donus(a: Activity): Boolean { val b = bittiAt(); val s = Db.flagStr("molaSon").toLongOrNull() ?: return false
        if (b == 0L || b <= s || acik || !Smart.planVar || b - s < DAY / 2 || System.currentTimeMillis() - b > 5 * DAY || Db.flagStr("molaDonus") == "$b") return false
        Db.setFlagStr("molaDonus", "$b"); Db.setFlagStr("molaSoz", "$b")
        Pencere(a).setTitle("Hoş geldin, kaldığın yerden").setMessage("Mola bitti, planın geri geldi. Hiçbir kaydın silinmedi.\n\nİlk gün ağır gelirse bir kuralı hafiflet; hepsini kapatmaktan iyidir.")
            .setPositiveButton("Bismillah, devam", null).setNegativeButton("Planı hafiflet") { _, _ -> Konusma.openMuhasebe(a) }.show(); return true }

    val BASLAT: String get() = if (Koruma.kapali) "Korumayı aç" else if (Smart.planVar) "Planı şimdi başlat" else "Kuralları şimdi başlat"
    /** Arayı erken bitirir. Hak ayda bir olduğu için yanlış dokunuşla yanmasın: bir kez sorulur. */
    fun geriAc(a: Activity, done: () -> Unit) {
        if (Koruma.kapali) { Koruma.ac(a, "koruma"); return }
        if (!acik) { done(); return }
        Pencere(a).setTitle(if (Smart.current == null) "Kurallar yeniden başlasın mı?" else "Plan şimdi başlasın mı?").setMessage("${if (tam) "Kapalı kalma" else "Mola"} süren daha bitmedi: ${kalanText()} var. " + if (iadeOlur(System.currentTimeMillis())) "İlk 1 saat içindesin: şimdi başlatırsan hakkın yanmaz." else "Şimdi başlatırsan kalan süre geri gelmez.")
            .setNegativeButton("Vazgeç", null).setPositiveButton("Başlat") { _, _ -> erkenBitir(); a.toast(if (Smart.current == null) "Kurallar yeniden geçerli" else "Planın yeniden geçerli"); done() }.show()
    }

    /** Hak dolu: kapanmadığı açıkça söylenir */
    fun hakYok(a: Activity, t: String, ayarla: (() -> Unit)?) {
        val g = kalanGun(t)
        Pencere(a).setTitle("Şu an kapatamıyorum").setMessage((if (t == BIR) "1 günlük mola 30 günde 2 kez verilir; ikisini de kullandın." else "7 günlük mola ve tamamen kapatma 30 günde 1 kez; bu hakkını kullandın.") + "\n\nKurallar aynen sürüyor. Hakkın $g gün sonra yenilenir.")
            .setNegativeButton("Anladım", null).apply { if (ayarla != null) setPositiveButton("Kuralı gevşet") { _, _ -> ayarla() } }.show()
    }

    fun sor(a: Activity, done: () -> Unit) {
        if (acik) { geriAc(a, done); return }
        if (Db.pinOn) { a.toast("Veli PIN'i açıkken mola verilemez"); return }
        // Kararlı'da 24 saat dolduysa ikinci onay aynı satırdan verilir
        Kapi.pending()?.let { p -> if (p.kind == "mola" && p.ready()) { Kapi.confirmPending(a, done); return } }
        val plan = Smart.current != null
        fun hak(t: String, bos: String) = kalanGun(t).let { if (it > 0) "$it gün sonra" else bos }
        val turler = if (plan) listOf(BIR, YEDI) else emptyList()
        val opts = turler.map { if (it == BIR) "1 günlük mola · ${hak(BIR, "ayda 2")}" else "7 günlük mola · ${hak(YEDI, "ayda 1")}" } +
            (if (plan) emptyList() else listOf("Planımı kur")) + "Tek bir kural zorluyor" + "Silesim geliyor · ${hak(TAM, "7 gün tamamen kapat")}"
        a.choose(if (plan) "Mola\nHaklar 2 katına çıkar, kapalı saatler bekletmeli olur. Uyku ve namaz aynı kalır." else "Mola için önce plan gerekir", opts) { w ->
            when {
                w < turler.size -> {
                    val t = turler[w]
                    if (kalanGun(t) > 0) { hakYok(a, t) { Konusma.openMuhasebe(a) }; return@choose }
                    val gun = if (t == BIR) "1 gün" else "7 gün"
                    Kapi.permanent(a, "$gun mola", "$gun boyunca günlük haklar 2 katı, planın kapalı saatleri bekletmeli olur. Uyku ve namaz aynı kalır. Sonra plan kendiliğinden döner.", "mola", t) { basla(t); a.toast("Mola başladı"); done() }
                }
                !plan && w == 0 -> a.startActivity(android.content.Intent(a, SmartActivity::class.java))
                w == opts.size - 1 -> if (kalanGun(TAM) > 0) hakYok(a, TAM) { Konusma.openMuhasebe(a) } else Konusma.openSilesim(a)
                else -> Konusma.openMuhasebe(a)
            }
        }
    }
}

/** Eski sürümden güncelleyenler: sürmekte olan durumlar yarıda kalmasın (bir kez) */
object Gecis {
    fun calis(now: Long = System.currentTimeMillis()) {
        // 1.2.72-1.2.91 denemelerinde harcanan mola hakları sayılmaz
        if (!Db.flag("gecis2")) { Db.setFlag("gecis2", true); if (Db.flagStr("molaBitis").let { (it.toLongOrNull() ?: 0L) <= now }) { Db.setFlagStr("molaYedi", ""); Db.setFlagStr("molaBir", "") } }
        // görev kilidi artık kişinin seçimi: herkeste kapanır, veli PIN'i olan telefonda olduğu gibi kalır
        if (!Db.flag("gecis3")) { Db.setFlag("gecis3", true); val acikti = Db.eskiGorevKilidi()
            if (Db.pinOn) Db.featTaskGate = acikti else { Db.featTaskGate = false; if (acikti && Db.flag("setupDone")) Db.setFlag("kilitHaber", true) } }
        if (Db.flag("gecis1")) return
        Db.setFlag("gecis1", true)
        // "rahat hafta" sürüyorsa kalan günleri tam kapatma olarak sürer
        val r = Db.flagStr("rahatUntil").toLongOrNull() ?: 0L
        if (r > now && Db.flagStr("molaBitis").isEmpty() && !Db.pinOn) { Db.setFlagStr("molaTur", Vicdan.TAM); Db.setFlagStr("molaBitis", "$r"); Db.setFlagStr("molaSon", "$now"); Db.setFlagStr("molaYedi", "$now") }
        // PIN'siz "Gençler için kurulum": takvimi tam o kurulumun bıraktığı gibiyse geçerli kalır
        val s = Db.schedule
        if (!Smart.planVar && s.size in 1..2 && s[0].days == 127 && s[0].mode == 4 && (s.size == 1 || (s[1].days == 31 && s[1].start == 510 && s[1].end == 930 && s[1].mode == 1))) Db.setFlag("elTakvim", true)
    }
}

/**
 * Plan kurulmamışsa: sosyal medya, video ve oyun zaten bekletmeli; tarayıcı da niyet sorar. Serbest saat yoktur, elle takvim de yoktur.
 * Velinin (PIN) ya da "Gençler için kurulum"un kendi takvimi varsa bu hâl geçerli değildir.
 */
object Plansiz {
    val aktif: Boolean get() = !Smart.planVar && !Policy.elTakvim
    /** Plan yokken sosyal medya, video ve oyun her açılışta bu kadar bekletir, artmaz; tarayıcı serbesttir */
    const val SN = 10
    const val NEDEN = "Planın yok, $SN saniye bekletiyorum"

    /** Ana ekranda günde bir kez */
    fun sor(a: Activity) {
        if (!aktif || Vicdan.tam || !Db.flag("setupDone") || !Db.flag("tourSeen") || Db.flagStr("planSorGun") == Db.today()) return
        Db.setFlagStr("planSorGun", Db.today())
        val eski = Db.schedule.isNotEmpty() && !Db.flag("eskiTakvimSoz"); Db.setFlag("eskiTakvimSoz", true)
        Pencere(a).setTitle("Planını kuralım mı?")
            .setMessage((if (eski) "Elle kurulan takvim kalktı; saatleri artık akıllı plan belirliyor.\n\n" else "") +
                "Plan olmadan sosyal medya, video ve oyun her açılışta 10 saniye bekletir. Birkaç soruyla serbest saatlerini ve günlük haklarını belirleyelim.")
            .setNegativeButton("Sonra", null)
            .setPositiveButton("Planımı kur") { _, _ -> a.startActivity(android.content.Intent(a, SmartActivity::class.java)) }.show()
    }
}

/**
 * "Ben Medyacıyım": işini yaptığı uygulamalar ([apps]) kendiliğinden gerekli sayılır; nefesli bekleme yerine "İş / Boş vakit" sorulur.
 * "İş" oturumunda Reels, Shorts akışında geçen süre günde en çok [dk] dakikadır ([MAX]); dolunca bir kez daha kaydıran uygulamadan çıkarılır.
 * Boş vakit herkesle aynıdır: olağan sosyal medya hakkı. Uykuda yalnız iş için, gecede tek kısa tur.
 */
object Medya {
    const val MAX = 30
    /** Tek videoya en çok bu kadar süre yazılır: akıştan mesaja geçiş her zaman görülemez */
    const val TEK = 90_000L
    val SURE = intArrayOf(10, 20, 30)
    private const val IG = "com.instagram.android"
    var on: Boolean
        get() = Db.flag("medya")
        set(v) { Db.setFlag("medya", v); runCatching { FocusService.poke() } }
    /** Günlük Reels süresi (dk). 1.2.79-80'de video sayısıydı: 20/40/60 → 10/20/30 dk */
    var dk: Int
        get() = ((Db.flagInt("medyaAdet") / 2).takeIf { it > 0 } ?: Db.flagInt("medyaDk").takeIf { it > 0 } ?: 20).coerceIn(10, MAX)
        set(v) { Db.setFlagInt("medyaAdet", 0); Db.setFlagInt("medyaDk", v.coerceIn(10, MAX)) }
    /** İşini yaptığı uygulamalar */
    var apps: Set<String>
        get() = Db.flagStr("medyaApps").split(',').filter { it.isNotEmpty() }.toSet().ifEmpty { setOf(IG) }
        set(v) = Db.setFlagStr("medyaApps", v.joinToString(","))
    fun gerekli(pkg: String): Boolean = on && pkg in apps

    fun usedMs(): Int = Db.logDay(Db.today()).optInt("medyaMs")
    fun usedMin(): Int = usedMs() / 60_000
    /** Bugünkü hak, dk (molada iki katı) */
    fun hak(): Int = dk * Vicdan.kat
    /** Uykuda gecelik Reels payı da sınırlar */
    fun leftMs(): Int { val g = (hak() * 60_000 - usedMs()).coerceAtLeast(0); return if (Policy.isSleep(Policy.current().mode)) minOf(g, (Gece.reelsDk * 60_000 - Gece.reelsMs()).coerceAtLeast(0)) else g }
    fun leftMin(): Int = (leftMs() + 59_999) / 60_000
    fun ekle(ms: Long) = ms.coerceIn(0L, TEK).toInt().let { if (it > 0) { Db.logAdd("medyaMs", it); if (Policy.isSleep(Policy.current().mode)) Gece.reelsEkle(it) } }

    enum class Tur { ACIK, AZ_KALDI, SIMDI_BITTI, KAPALI }
    /** İş oturumunda yeni bir videoya geçildi. gap: önceki videoda geçen süre */
    fun watch(gap: Long): Tur {
        val once = leftMs(); if (once <= 0) return Tur.KAPALI
        ekle(gap); val son = leftMs()
        return if (son <= 0) Tur.SIMDI_BITTI else if (once > 120_000 && son <= 120_000) Tur.AZ_KALDI else Tur.ACIK
    }
    fun bittiText() = (if (Policy.isSleep(Policy.current().mode) && usedMin() < hak()) "Bu geceki Reels süren doldu (${Gece.reelsDk} dk)." else "Bugünkü iş için Reels süren doldu (${hak()} dk).") + " Bir daha kaydırırsan kapanır."

    fun adlar(): String = apps.joinToString { p -> Apps.cache.firstOrNull { it.pkg == p }?.sysLabel ?: if (p == IG) "Instagram" else p.substringAfterLast('.') }
    /** Seçilebilecek uygulamalar: yüklü sosyal medya ve video; kısa videolular önce */
    fun adaylar(): List<AppEntry> = Apps.cache.filter { Auto.kindOf(it.pkg) == Auto.SOCIAL || Auto.kindOf(it.pkg) == Auto.VIDEO }.distinctBy { it.pkg }
        .sortedWith(compareBy({ it.pkg != IG }, { it.pkg !in Reels.PKGS }, { it.sysLabel }))
    /** İlk seçim: Instagram yüklüyse o, değilse ilk kısa videolu uygulama */
    fun ilk(): Set<String> = adaylar().let { l -> (l.firstOrNull { it.pkg == IG } ?: l.firstOrNull())?.let { setOf(it.pkg) } ?: setOf(IG) }

    fun night(pkg: String, mode: Mode): Boolean = gerekli(pkg) && Db.workCap > 0 && Policy.isSleep(mode)
    val YOLLAR = listOf(
        "Rakibin sayfasına doğrudan git" to "Akışa değil profiline gir, son 9 videosuna bak. Beş firmanın adını bir nota yaz; sıradaki işin bellidir.",
        "Akım seslerini listeden bul" to "TikTok Creative Center, akım olan sesleri ve videoları liste hâlinde gösterir. Instagram'da profesyonel hesabın varsa panelindeki öneri bölümüne bak.",
        "Kaydedilenler klasörü aç" to "Beğendiğini \"Kaydet\" ile klasöre at. Çekim günü akışa değil klasöre bak.",
        "Akışa soruyla gir" to "\"Kafe videolarında ilk iki saniye nasıl açılıyor?\" gibi. Cevabı bulunca çık.")

    /** Açma ve değiştirme. Açmak, süre ya da uygulama eklemek gevşetmedir: planı olanda tempoya göre bekletir. */
    fun sor(a: Activity, done: () -> Unit) {
        Kapi.pending()?.let { p -> if (p.kind == "medya" && p.ready()) { Kapi.confirmPending(a, done); return } }
        if (!on) { sorApps(a, ilk()) { s -> sorDk(a) { v -> kur(a, v, s, done) } }; return }
        a.choose("Ben Medyacıyım\nİş için Reels: bugün ${usedMin()} / ${hak()} dk", listOf("Reels süresi: günde $dk dk", "Uygulamalar: ${adlar()}", "Kaydırmadan nasıl bulurum?", "Kapat: medyacı değilim")) { w ->
            when (w) { 0 -> sorDk(a) { v -> kur(a, v, apps, done) }; 1 -> sorApps(a, apps) { s -> kur(a, dk, s, done) }; 2 -> yollar(a); else -> { on = false; done() } }
        }
    }
    private fun sorDk(a: Activity, ok: (Int) -> Unit) = a.choose("İş için Reels'te günde ne kadar?\nÇoğu iş için 10-20 dakika yeter.", SURE.map { "$it dk" }) { ok(SURE[it]) }
    private fun sorApps(a: Activity, secili: Set<String>, ok: (Set<String>) -> Unit) {
        val l = adaylar(); if (l.isEmpty()) { ok(secili); return }
        val s = BooleanArray(l.size) { l[it].pkg in secili }
        Pencere(a).setTitle("İşini hangisinde yapıyorsun?").setMultiChoiceItems(l.map { it.sysLabel }.toTypedArray(), s) { _, i, c -> s[i] = c }
            .setNegativeButton("Vazgeç", null).setPositiveButton("Tamam") { _, _ -> val y = l.indices.filter { s[it] }.map { l[it].pkg }.toSet(); if (y.isEmpty()) a.toast("En az bir uygulama seç") else ok(y) }.show()
    }
    fun kur(a: Activity, v: Int, s: Set<String>, done: () -> Unit) {
        if ((on && v <= dk && apps.containsAll(s)) || (Smart.current == null && !Db.pinOn)) { ac(v, s); done(); return }
        Kapi.permanent(a, "Medyacı: Reels günde $v dk", "Seçtiğin uygulamalar gerekli sayılır: nefesli bekleme yerine \"İş / Boş vakit\" sorulur. İş için girdiğinde Reels'te günde $v dk kalabilirsin; dolunca bir daha kaydırırsan uygulama kapanır, mesaj ve paylaşım için yeniden açabilirsin.\n\nUyku saatinde yalnız iş için, gecede en çok ${Gece.medyaDk} dk (Reels en çok ${Gece.reelsDk}).", "medya", "d$v|${s.joinToString(",")}") { ac(v, s); a.toast("Ayarlandı"); done() }
    }
    /** Ayarlar ve Modlar'daki satırın altı */
    fun durum(): String = if (on) "${adlar()} · Reels bugün ${usedMin()} / ${hak()} dk" else "İş için Reels, Shorts'a bakman gerekiyorsa"
    fun ac(v: Int, s: Set<String> = apps) { dk = v; apps = s; on = true }
    /** Bekletilen istek: "d20|paket,paket"; eski sürümünki video sayısıydı */
    fun acArg(arg: String) { if (arg.startsWith("d")) { val p = arg.drop(1).split('|'); ac(p[0].toIntOrNull() ?: 20, p.getOrNull(1)?.split(',')?.filter { it.isNotEmpty() }?.toSet() ?: apps) } else ac((arg.toIntOrNull() ?: 40) / 2) }
    fun yollar(a: Activity) = Pencere(a).setTitle("Kaydırmadan bul").setMessage(YOLLAR.joinToString("\n\n") { "${it.first}\n${it.second}" }).setPositiveButton("Tamam", null).show()
}
