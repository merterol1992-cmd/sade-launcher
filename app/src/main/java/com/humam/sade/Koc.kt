package com.humam.sade

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * Koç: telefon kullanımına bakarak yerinde ve az bildirim gönderir.
 * Yapay zekâ değil, telefonda çalışan kurallardır; internete veri gitmez.
 *
 * İki ses: Ahiret Yolum açıkken İslami ve dava eksenli; kapalıyken sade dijital denge dili.
 * Kurallar: yalnızca ekran açıkken, günde en çok N bildirim, iki bildirim arası en az 30 dk,
 * her tür günde bir (namaz soruları vakit başına bir), Sessizlik/Sohbet sırasında susar.
 */
object Koc {
    private const val CH = "koc"
    const val CH_NAMAZ = "koc_namaz"
    private const val NID = 7800

    val enabled: Boolean get() = Db.flag("koc", true)

    /** Bildirim türleri (Ayarlar'dan tek tek kapatılabilir) */
    val TYPES = listOf(
        "burst" to "Son bir saatte çok sık giriş", "cat" to "Günlük hakkın %80'i", "night" to "Gece kullanımı",
        "unlock" to "Çok kilit açma", "morning" to "Sabah: günün tavsiyesi ve 3 işi", 
        "tesbih" to "Namaz sonrası: tesbihat", "cuma" to "Cuma sabahı", "held" to "Bekleyen bildirim özeti", "good" to "Olumlu geri bildirim", "hikaye" to "Hikâyem: akşam günün özeti",
        "ogut" to "Eksiğe göre: haftanın hedefi ve tavsiye", "mubarek" to "Mübarek günler (bir gün önce)",
        "orucH" to "Pazartesi-perşembe orucu (bir akşam önce)", "infak" to "İnfak günü",
        "duaEzan" to "Dua: ezan ile kamet arası (günde bir)", "duaCuma" to "Dua: cuma günündeki saat", "duaGece" to "Dua: gecenin son üçte biri (teheccüd açıksa)",
        "gunDua" to "Günün duası (Peygamberimizin dualarından)", "sunGun" to "Haftanın sünneti (her sabah)",
        "duaHatir" to "Dua: üç gündür dua işaretlenmediyse",
        "hzGun" to "Gün içinde: kalbin nasıl?", "hzAksam" to "Yatsıdan sonra: yarın için ne hazırladın?", "hzHedef" to "Bu yılki hedefim: seçtiğin namazdan sonra bir hatırlatma",
        "ybKilit" to "Ahiret Yolum kilidi: bekleyen iş (öğleden sonra)", "reels" to "Kısa video: günlük sayı",
        "risk" to "Zor saatin yaklaşırken önceden hatırlatma", "basari" to "Başarılar: rozet ve tebrik",
        "soon" to "Vakte az kala dikkat dağıtıcıdaysan", "kildin" to "Kıldın mı? (vakit girdikten bir süre sonra)",
        "serbest" to "Serbest modda: geçen süre, 20 dk'da bir hatırlatma, sabah özeti", "uyku" to "Uyku: 20 dk kala ve uyku başlarken",
        "geceIs" to "İşleri gündüz bitir: gece iş için giriyorsan uykudan 1 saat önce")

    /** Bir türün son günlerde kaç kez geldiği (Bildirimler sayfası) */
    fun sentCount(type: String, days: Int = 7): Int = Reels.sum("nt:$type", days)
    fun countSent(type: String) = Db.logInc("nt:$type")
    fun typeOn(k: String) = Db.flag("kocT_$k", true)

    /** Günün hikâyesinin saati: yatıştan 30 dk önce; yatış bilinmiyorsa yatsıdan 30 dk sonra ya da 21:30 */
    fun storyMin(): Int {
        if (Smart.current != null) return runCatching { val c = Calendar.getInstance().apply { timeInMillis = Gun.startMs() }; Math.floorMod(Smart.effectiveProfile().forDay(Policy.dayIndex(c)).sleep - 30, 24 * 60) }.getOrDefault(22 * 60 + 30)
        return runCatching { if (Db.hasLocation) PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets)[5] + 30 else null }.getOrNull() ?: (21 * 60 + 30)
    }
    /** Günün kapanış vakti mi: hikâye saatinden bir saat önce başlar, yeni gün başlayınca biter (gündüz uyuyanda da doğru) */
    fun kapanis(m: Int, st: Int = storyMin(), yeniGun: Int = Gun.startMin()): Boolean { val b = st - 60; return Math.floorMod(m - b, 1440) < Math.floorMod(yeniGun - b, 1440).coerceAtMost(12 * 60) }
    /** Telefon kullanımı uyarıları için günlük sınır; SINIRSIZ = sınır yok */
    val maxPerDay: Int get() = Db.flagInt("kocMax").let { if (it <= 0) SINIRSIZ else it }
    /** Ahiret Yolum bildirimleri (dua, sünnet, hedef, mübarek gün…) için ayrı sınır */
    val maxYol: Int get() = Db.flagInt("kocMaxY").let { if (it <= 0) SINIRSIZ else it }
    const val SINIRSIZ = 999

    val PRESETS = listOf("Az: yalnızca namaz ve sabah", "Dengeli: günde en çok 8 kullanım, 10 Ahiret Yolum", "Sınırsız: hepsi gelsin")
    private val ESSENTIAL = setOf("hikaye", "soon", "kildin", "morning", "tesbih", "cuma", "mubarek")

    /** Hazır bildirim düzeyi: 0 az · 1 dengeli · 2 sınırsız (namaz hatırlatmaları her düzeyde gelir) */
    fun preset(w: Int) {
        Db.setFlag("koc", true); Db.setFlag("remindersOff", false)
        for ((k, _) in TYPES) Db.setFlag("kocT_$k", when (w) { 0 -> k in ESSENTIAL; 1 -> k !in setOf("unlock", "good", "duaGece", "held"); else -> true })
        when (w) {
            0 -> { Db.setFlagInt("kocMax", 3); Db.setFlagInt("kocMaxY", 3) }
            1 -> { Db.setFlagInt("kocMax", 8); Db.setFlagInt("kocMaxY", 10) }
            else -> { Db.setFlagInt("kocMax", SINIRSIZ); Db.setFlagInt("kocMaxY", SINIRSIZ) }
        }
    }
    /** Şu anki düzey: 0 az · 1 dengeli · 2 sınırsız · -1 özel (sınırlar elle değişmiş) */
    fun level(): Int = when { maxPerDay == 3 && maxYol == 3 -> 0; maxPerDay == 8 && maxYol == 10 -> 1; maxPerDay >= SINIRSIZ && maxYol >= SINIRSIZ -> 2; else -> -1 }
    /** Ahiret Yolum türleri: kullanım uyarılarından ayrı sayılır */
    private val YOL_TYPES = listOf("ybKilit", "hzGun", "hzAksam", "hzHedef", "duaHatir", "ogut", "mubarek", "orucH", "infak", "duaEzan", "duaCuma", "duaGece", "gunDua", "sunGun", "tesbih", "cuma", "morning", "evening")
    /** Yol ve bahçe görünümünde Ahiret Yolum bildirimleri günde en çok üç; bunların yerini sabah, gün içi ve yatsı sorusu alır */
    private val SUSAN = listOf("duaHatir", "ogut", "duaEzan", "duaCuma", "duaGece", "gunDua", "sunGun", "tesbih")
    private val YENI = listOf("hzGun", "hzAksam", "hzHedef")
    fun yolTurleri(): List<String> = if (Avlu.acik) listOf("morning", "hzGun", "hzHedef", "hzAksam", "mubarek", "orucH", "infak", "ybKilit") else listOf("morning", "gunDua", "sunGun", "duaEzan", "duaCuma", "duaGece", "duaHatir", "ogut", "mubarek", "orucH", "infak", "ybKilit")
    private fun isYol(key: String) = YOL_TYPES.any { key.startsWith(it) }
    private val dava: Boolean get() = Db.featYol
    private val namazOn: Boolean get() = Db.flag("namazAsk", true) || Db.flag("namazSoon", true)

    // ---------------------------------------------------------------- durum

    private val opens = ArrayDeque<Long>()
    private var lastEval = 0L
    private var lastAlive = 0L
    private var lastHeavy = 0L

    /** FocusService: dikkat dağıtan bir uygulama öne geldi. */
    private var lastPkg = ""
    private var lastAt = 0L

    fun onForeground(pkg: String) {
        if (Auto.kindOf(pkg) == Auto.NONE) return
        val now = System.currentTimeMillis()
        // bekleme ekranından geri dönüş gibi aynı uygulamaya 1 dk içinde tekrar giriş tek sayılır
        if (pkg == lastPkg && now - lastAt < 60_000L) { lastAt = now; return }
        lastPkg = pkg; lastAt = now
        opens.addLast(now)
        while (opens.isNotEmpty() && now - opens.first() > 3_600_000L) opens.removeFirst()
    }

    /** "Kıldım" işaretlendi: hemen ardından dikkat dağıtıcıya dönülürse tesbihat hatırlatılır */
    fun markPrayed() = Db.setFlagStr("kildimAt", System.currentTimeMillis().toString())

    private fun stateDay(): String {
        val d = Db.today()
        if (Db.flagStr("kocDay") != d) {
            Db.setFlagStr("kocDay", d); Db.setFlagInt("kocCount", 0); Db.setFlagInt("kocCountY", 0); Db.setFlagStr("kocFired", "")
        }
        return d
    }

    private fun fired(key: String) = Db.flagStr("kocFired").split(",").contains(key)
    private fun markFired(key: String) = Db.setFlagStr("kocFired", Db.flagStr("kocFired") + "," + key)
    private val mutedToday: Boolean get() = Db.flagStr("kocMute") == Db.today()

    private fun canSend(important: Boolean, key: String = ""): Boolean {
        stateDay()
        if (mutedToday || Db.silenceActive) return false
        if (important) return true // namaz hatırlatıcıları kendi ayarına bağlı, günlük sınıra takılmaz
        if (!enabled) return false
        // iki grup ayrı sayılır ve ayrı aralıklanır: Ahiret Yolum / telefon kullanımı
        val y = isYol(key)
        if (Db.flagInt(if (y) "kocCountY" else "kocCount") >= (if (y) maxYol else maxPerDay)) return false
        if (y && Avlu.acik && !key.startsWith("ybKilit") && Db.flagInt("kocCountY") >= 3) return false
        val last = Db.flagStr(if (y) "kocLastY" else "kocLast").toLongOrNull() ?: 0L
        return System.currentTimeMillis() - last >= (if (y) 20 else 30) * 60_000L
    }

    // ---------------------------------------------------------------- değerlendirme

    /** FocusService her 5 sn çağırır; dakikada bir değerlendirilir. */
    fun tick(ctx: Context, current: String?, fgSince: Long, screenOn: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastEval < 60_000L) return
        lastEval = now
        if (now - lastAlive > 5 * 60_000L) { lastAlive = now; Db.setFlagStr("aliveAt", now.toString()) }
        runCatching { freeTick(ctx, now) }
        if (!screenOn) return
        if (!enabled && !namazOn) return
        runCatching { evaluate(ctx, current, fgSince, now) }
    }

    private fun evaluate(ctx: Context, current: String?, fgSince: Long, now: Long) {
        stateDay()
        runCatching { Yol.init(ctx); Yol.autoKaza() }
        if (!mutedToday && !Db.silenceActive) runCatching { Vicdan.bitisMesaji(ctx) }.getOrNull()?.let { (t, m) -> send(ctx, "mola", false, t, m) }
        val c = Calendar.getInstance()
        val min = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        // dikkat dağıtıcıda ve uygulama gerçekten açık kalabiliyorsa (mod onu zaten kapatıyorsa uyarı gereksiz)
        val distracting = current != null && Auto.kindOf(current) != Auto.NONE &&
            Policy.decide(ctx, current, now) is Policy.Decision.Allow

        // ---- namaz (yalnızca Ahiret Yolum)
        if (namazOn && Db.hasLocation) {
            val t = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)
            val idx = intArrayOf(0, 2, 3, 4, 5)
            val names = arrayOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")
            for (k in 0..4) {
                if (!Ahiret.vakitOn(k) || Yol.day().optBoolean("m$k")) continue
                val start = t[idx[k]]
                val end = if (k == 0) t[1] else if (k == 4) 24 * 60 else t[idx[k + 1]]
                // vakit yaklaşırken dikkat dağıtan uygulamadaysa
                if (Db.flag("namazSoon", true) && k > 0 && distracting && min in (start - 10) until start && !fired("soon$k")) {
                    if (send(ctx, "soon$k", true, "${names[k]} vaktine ${start - min} dk", pick(SOON))) return
                }
                // vakit çıkmadan 20 dk önce, işaretlenmediyse: kazaya yazılmadan son soru (kaza "sor" modunda; kapatılamaz ama günde vakit başına bir kez)
                if (Yol.kazaMode == 0 && k < 4 && Yol.on("namaz") && min in (end - 20) until end && !Yol.day().optBoolean("f$k") && !Yol.day().optBoolean("q$k") && !fired("end$k")) {
                    if (sendPrayerEnd(ctx, k, names[k], end - min)) return
                }
                // vakit girdi, 40 dk geçti, işaretlenmedi
                if (Db.flag("namazAsk", true) && min in (start + 40) until end && !Yol.day().optBoolean("f$k")) {
                    val snooze = Db.flagStr("kocSnooze$k").toLongOrNull() ?: 0L
                    if (!fired("ask$k") && now > snooze) {
                        if (sendPrayerAsk(ctx, k, names[k])) return
                    }
                }
            }
        }

        // ---- bugün kazaya yazılanlar: bir dokunuşla düzelt ("sor" modunda)
        Db.flagInt("kazaNew").let { bits ->
            if (bits != 0) {
                Db.setFlagInt("kazaNew", 0)
                if (Yol.kazaMode == 0 && namazOn) sendKazaNew(ctx, bits)
            }
        }

        // ---- sabah: dün işaretlenmemiş vakitler (kıldıysan bir dokunuşla işaretle; değilse kazaya yaz)
        if (namazOn && (Db.flag("namazAsk", true) || Yol.kazaMode == 0) && Db.hasLocation && Yol.on("namaz") && !fired("dun")) {
            val t0 = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)
            if (min in (t0[1] + 30) until (12 * 60)) {
                runCatching { Yol.autoKaza() }
                val y = Yol.day(Yol.dayKey(1))
                var bits = 0
                for (i in 0..4) if (y.optBoolean("qa$i")) bits = bits or (1 shl i)
                markFired("dun")
                if (bits != 0 && Db.flagStr("kazaAsked") != Yol.dayKey()) {
                    if (sendYesterday(ctx, bits)) return
                }
            }
        }

        // ---- yatsı gece yarısından sonra da kılınabilir (imsaka kadar): Ahiret Yolum günü imsakla döner
        if (namazOn && Db.flag("namazAsk", true) && Db.hasLocation && min < Yol.dayStartMin(c) - 20 && min >= 30 &&
            !Yol.day().optBoolean("f4") && !Yol.day().optBoolean("m4") && !fired("ask4late")) {
            val snooze = Db.flagStr("kocSnooze4").toLongOrNull() ?: 0L
            if (now > snooze && sendPrayerAsk(ctx, 4, "Yatsı")) { markFired("ask4late"); return }
        }

        // ---- günün hikâyesi: yatmadan yarım saat önce (yatış saati bilinmiyorsa yatsıdan sonra / 21:30).
        // Sınıra takılmaz: günü kapatmanın yeri burası. Ayarlar › Bildirimler › Teşvik'ten kapatılır.
        val st = storyMin()
        val inWin = if (st + 90 < 24 * 60) min in st until st + 90 else (min >= st || min < (st + 90) % (24 * 60))
        if (inWin && typeOn("hikaye") && !fired("hikaye") && Db.flagStr("storySeen") != Db.today()) {
            if (send(ctx, "hikaye", true, "Günün nasıl geçti?", GunSonu.bildirim(ctx), Intent(ctx, StoryActivity::class.java).putExtra(StoryActivity.OFF, 0))) { markFired("hikaye"); return }
        }

        if (!enabled) return

        // ---- uyku: 20 dk kala ve uyku başlarken (ekran açıksa). Yatış kişinin planından.
        if (Smart.hasProfile && Smart.current != null) {
            val p = Smart.effectiveProfile().let { it.forDay(Policy.dayIndex(Calendar.getInstance())) }
            val toSleep = ((p.sleep - min) % 1440 + 1440) % 1440
            val inSleep = ((min - p.sleep) % 1440 + 1440) % 1440
            val nightRule = if (Uyku.adim == 1) "Bu hafta kapatmıyorum, yalnız hatırlatıyorum." else if (Uyku.tempo == 0) "Gecede bir kez 15 dk Serbest hakkın var." else "Sabaha kadar Serbest yok; mesajlar da sabaha."
            // uykuya alışmada adım değişti ya da sorulacak bir şey var: o gece başlamadan söylenir
            if (toSleep in 21..240) Db.flagStr("uykuHaber").takeIf { it.isNotEmpty() }?.let { h -> if (send(ctx, "uyku", true, "Uyku düzenin", h, Intent(ctx, SmartActivity::class.java))) { Db.setFlagStr("uykuHaber", ""); return } }
            // son bir haftada en az 2 gece kısa kapıdan girdiyse ve gerçekten sürüyorsa: işi yatmadan bitirsin
            if (toSleep in 45..75 && !fired("geceIs") && Gece.haftaGece(1) >= 2 && (1..3).any { Db.logDay(Gun.key(it)).optInt("gcN") > 0 }) {
                if (send(ctx, "geceIs", false, "Uykuya 1 saat var", "Bu hafta ${Gece.haftaGece(1)} gece uyku saatinde girdin. Paylaşım, cevap ve bakacaklarını şimdi bitir; gece telefon dursun.")) { markFired("geceIs"); return }
            }
            if (toSleep in 1..20 && !fired("uykuOnce")) {
                val bed = if (Db.flagInt("bed") == 1) " Yatağın yanında duruyor demiştin." else ""
                if (send(ctx, "uykuOnce", false, "Uykuya $toSleep dk", "Telefonu başka odada şarja koy.$bed $nightRule")) { markFired("uykuOnce"); return }
            }
            if (inSleep in 0..40 && !fired("uykuBasla") && Kapi.sleepNow(now)) {
                if (send(ctx, "uykuBasla", false, "Uyku başladı", "$nightRule Arama ve rehber açık. ${Smart.myWhy().takeIf { it.isNotEmpty() }?.let { "\u201c$it\u201d" } ?: "Hayırlı geceler."}")) { markFired("uykuBasla"); return }
            }
        }

        // ---- yol ve bahçe: gün içinde bir soru, yatsıdan sonra bir soru
        if (dava && Avlu.acik && Db.hasLocation) {
            val t = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets); val yolAc = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL)
            // seçilen namazdan sonra bu haftanın adımları; açıksa gün içi sorunun yerini alır (günde en çok üç)
            val hv = Hedef.vakit
            if (hv >= 0 && min in (t[intArrayOf(0, 2, 3, 4, 5)[hv]] + 25) until (t[intArrayOf(0, 2, 3, 4, 5)[hv]] + 120) && !fired("hzHedef")) {
                val l = Hedef.hatirlat(); if (l.isEmpty()) markFired("hzHedef") else if (send(ctx, "hzHedef", false, l[0], (l.drop(1).joinToString("\n") { "• $it" }).ifEmpty { "Az ama devamlı." }, yolAc)) { markFired("hzHedef"); return }
            }
            if (hv < 0 && min in (t[3] - 50) until (t[4] - 20) && !distracting && !fired("hzGun") && Avlu.halSorulsun(Vakit.hesap(min, t))) {
                val s = Huzur.SORU[Vakit.hesap(min, t)]; if (send(ctx, "hzGun", false, s[c.get(Calendar.DAY_OF_YEAR) % s.size], "Bir dakikan varsa kapı açık. Yoksa sorun değil.", yolAc)) { markFired("hzGun"); return }
            }
            // mübarek gün ya da oruç akşamı varsa onun yerine geçer
            if (min in (t[5] + 45) until (23 * 60) && !fired("hzAksam") && !fired("mubarek") && !fired("orucH")) {
                if (send(ctx, "hzAksam", false, "Yarın için ne hazırladın?", (Yol.niyet(Yol.day()).takeIf { it.isNotEmpty() }?.let { "Bugünkü niyetin: $it.\n" } ?: "") + "“Herkes, yarına ne hazırladığına baksın.” (Haşr 18, meâlen) Yarına tek bir niyet yaz, telefonu bırak.",
                        Intent(ctx, HuzurActivity::class.java).putExtra(HuzurActivity.M, "niyet"))) { markFired("hzAksam"); return }
            }
        }

        // ---- eksiğe göre: haftanın hedefi
        if (dava && typeOn("ogut") && !fired("ogut") && Db.hasLocation) {
            val t = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)
            val g = Rehber.goal()
            if (g != null) {
                val p = Rehber.progress(g)
                val soz = Rehber.sozFor(g.key)
                val head = "Haftanın hedefi: ${g.title} $p/${g.target}"
                val vk = if (g.key.startsWith("namaz")) g.key.removePrefix("namaz").toIntOrNull() else null
                val idx = intArrayOf(0, 2, 3, 4, 5)
                val due = when {
                    p >= g.target -> false                 // hedef tuttu: her akşam yeniden hatırlatma
                    g.key == "oruc" -> false               // oruç, bir akşam önce kendi hatırlatmasıyla gelir
                    vk == 0 && Mazeret.active -> false
                    vk == 0 -> min in (t[5] + 45) until (23 * 60 + 30)                       // sabah: bir gece önce
                    vk != null -> min in (t[idx[vk]] + 15) until (if (vk == 4) 23 * 60 + 30 else t[idx[vk + 1]]) && !Yol.day().optBoolean("f$vk") && !Yol.day().optBoolean("m$vk")
                    else -> min in (t[4] + 30) until (23 * 60) && !Rehber.doneOn(g.key, Yol.day())
                }
                if (due) {
                    val body = (if (vk == 0) "Yarın sabah namazı. Erken yat, alarmını kur.\n" else "") + "“${soz.first}” (${soz.second})"
                    if (send(ctx, "ogut", false, head, body, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL))) return
                }
            } else if (min in (t[4] + 30) until (t[5]) && now - (Db.flagStr("ogutAdvAt").toLongOrNull() ?: 0L) > 3 * 86_400_000L) {
                // hedef yokken üç günde bir: en belirgin eksik
                Rehber.advices().firstOrNull()?.let { ad ->
                    if (send(ctx, "ogut", false, "Eksiğine göre: ${ad.title}", "${ad.why} “${ad.text}” (${ad.src})\nAhiret Yolum'da haftalık hedef yapabilirsin.",
                            Intent(ctx, RaporActivity::class.java))) { Db.setFlagStr("ogutAdvAt", now.toString()); return }
                }
            }
        }

        // ---- Ahiret Yolum takvimi: mübarek gün, sünnet oruç, infak
        if (dava && Db.hasLocation) {
            val t = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)
            val evening = min in (t[5] + 20) until (23 * 60)
            if (evening && !fired("mubarek")) {
                Icerik.yaklasan(1).firstOrNull { it.first == 1 }?.let { (_, z) ->
                    if (send(ctx, "mubarek", false, "Yarın: ${z.ad}", z.not + if (z.kaynak.isNotEmpty()) " (${z.kaynak})" else "",
                            Intent(ctx, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "zaman"))) return
                }
            }
            val dow = c.get(Calendar.DAY_OF_WEEK)
            // ---- duanın kabul vakitleri
            val defter = runCatching { org.json.JSONArray(Yol.text("duaDefter", "[]")) }.getOrNull()?.let { a -> (0 until a.length()).count { !a.getJSONObject(it).optBoolean("ok") } } ?: 0
            val dEk = if (Yol.flag("duaDefter", false) && defter > 0) " Defterindeki $defter dua seni bekliyor." else ""
            val duaIntent = Intent(ctx, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")
            if (!fired("duaEzan")) {
                val idx2 = intArrayOf(0, 2, 3, 4, 5)
                val k = (0..4).firstOrNull { min in (t[idx2[it]] + 1)..(t[idx2[it]] + 12) }
                if (k != null && send(ctx, "duaEzan", false, "${Rehber.VAKIT[k]} ezanı okundu", "Ezan ile kamet arasında yapılan dua geri çevrilmez. (Ebû Dâvûd, Salât 35)$dEk", duaIntent)) return
            }
            // üç gündür dua işaretlenmediyse: ikindiden sonra yumuşak hatırlatma
            if (min in (t[3] + 30) until (23 * 60) && !fired("duaHatir") && (0..2).none { Yol.day(Yol.dayKey(it)).optBoolean("dua") }) {
                if (send(ctx, "duaHatir", false, "Bugün Rabbinle konuştun mu?", "“Kullarım beni sana sorduklarında, (bilsinler ki) ben yakınım. Bana dua edince dua edenin duasına cevap veririm.” (Bakara 2:186) Bugün iki dakika ayır.$dEk", duaIntent)) return
            }
            // haftanın sünneti: her sabah, bugün henüz yapılmadıysa
            if (Yol.on("sunnetler") && min in (t[1] + 30) until (11 * 60) && !fired("sunGun")) {
                val sn = Sunnetler.current()
                if (Yol.day().optString("sunY") != sn[0] && send(ctx, "sunGun", false, "Haftanın sünneti: ${sn[0]}", "${sn[1]}\n“${sn[2]}” (${sn[3]})",
                        Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL))) return
            }
            // günün duası: ikindiden sonra, her gün sırayla bir dua
            if (min in (t[3] + 20) until t[4] && !fired("gunDua")) {
                val pool = Icerik.DUA.filter { it.title == "Peygamberimizin duaları" || it.title == "Sıkıntı ve hâller" }.flatMap { it.items }
                if (pool.isNotEmpty()) {
                    val d = pool[(c.get(Calendar.DAY_OF_YEAR)) % pool.size]
                    if (send(ctx, "gunDua", false, "Günün duası: ${d.title}", "${d.okunus}\n\n${d.anlam}\n— ${d.kaynak}", duaIntent)) return
                }
            }
            if (dow == Calendar.FRIDAY && min in (t[4] - 60) until t[4] && !fired("duaCuma")) {
                if (send(ctx, "duaCuma", false, "Cuma: duanın kabul saati", "Âlimlerin bir kısmı bu saati ikindiden sonra, akşama kadar arar. Ellerini kaldır.$dEk", duaIntent)) return
            }
            if (Yol.on("nafile") && !fired("duaGece")) {
                val night = (t[0] + 24 * 60 - t[4])                      // akşamdan imsaka
                val third = (t[0] - night / 3 + 24 * 60) % (24 * 60)
                val inThird = if (third < t[0]) min in third until t[0] else (min >= third || min < t[0])
                if (inThird && send(ctx, "duaGece", false, "Gecenin son üçte biri", "Rabbimiz: \"Bana dua eden yok mu, kabul edeyim\" buyurur. (Buhârî, Teheccüd 14)$dEk", duaIntent)) return
            }
            if (evening && Yol.on("oruc") && (dow == Calendar.SUNDAY || dow == Calendar.WEDNESDAY) && !fired("orucH") &&
                !Mazeret.active && Yol.hijri(1).let { (d, m, _) -> Yol.nafileOlur(d, m) }) {
                if (send(ctx, "orucH", false, "Yarın ${if (dow == Calendar.SUNDAY) "pazartesi" else "perşembe"}: sünnet oruç günü",
                        "Ameller pazartesi ve perşembe günleri arz edilir; amelimin oruçluyken arz edilmesini isterim. (Tirmizî, Savm 44) Sahur için alarmını kur.")) return
            }
            val di = (dow + 5) % 7
            if (Yol.on("infak", false) && Yol.num("infakDays", 0) and (1 shl di) != 0 && min in (10 * 60) until (t[4]) && !Yol.day().optBoolean("infak") && !fired("infak")) {
                if (send(ctx, "infak", false, "Bugün infak günün", "Sadaka malı eksiltmez. (Müslim, Birr 69) Bir yetime, bir ihtiyaç sahibine, küçük de olsa.",
                        Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL))) return
            }
        }

        // ---- namaz sonrası: kıldım dedikten sonraki 3 dk içinde dikkat dağıtıcıya döndüyse
        val kat = Db.flagStr("kildimAt").toLongOrNull() ?: 0L
        if (distracting && now - kat in 0..3 * 60_000L && !fired("tesbih$kat")) {
            if (send(ctx, "tesbih$kat", false, "Tesbihat", if (dava) "Namazdan sonra 33 sübhânallah, 33 elhamdülillah, 33 Allahu ekber. Üç dakika daha." else "Namazın huzurunu birkaç dakika daha koru.")) return
        }

        // ---- Ahiret Yolum kilidi: öğleden sonra hâlâ bekleyen iş
        if (dava && min in 13 * 60 until 17 * 60 && !fired("ybKilit")) {
            val open = runCatching { YolBugun.openLocks(ctx) }.getOrDefault(emptyList())
            if (open.isNotEmpty() && send(ctx, "ybKilit", false, "Önce: " + open.joinToString { YolBugun.name(it.k) },
                    "Bugüne kilitle aldığın iş bekliyor. Bitince sosyal medya, video ve oyun açılır.",
                    Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TASKS))) return
        }

        // ---- başarılar: yeni rozet kutlaması (saatte bir bakılır)
        if (now - lastBadgeCheck > 3_600_000L && min in 8 * 60 until 22 * 60) {
            lastBadgeCheck = now
            val neu = runCatching { Basari.check(ctx) }.getOrDefault(emptyList())
            neu.firstOrNull()?.let { r ->
                val reward = if (r.reward >= 0) " Ödül: yeni renk \u201c${Basari.EXTRA[r.reward].first}\u201d açıldı (Ayarlar › Tema › Alan renkleri)." else ""
                if (send(ctx, "basari", false, "Maşallah! Rozet: ${r.title}", r.desc + ". " + listOf("Allah bereket versin.", "Böyle devam.", "Gurur duydum.", "Bu emeğin karşılığını Allah versin.").random() + reward)) return
            }
        }

        // ---- zor saat: en çok kaydırdığın saatten 15 dk önce, önceden bir niyet (bir kez)
        runCatching {
            val peak = Smart.current?.optJSONObject("m")?.optInt("peak", -1) ?: -1
            if (peak in 1..23 && min in (peak * 60 - 15) until (peak * 60) && !fired("risk") &&
                Auto.kindOf(current ?: "") == Auto.NONE) {
                val why = Smart.myWhy()
                if (send(ctx, "risk", false, "Birazdan zor saatin", "Saat ${PrayerTimes.hhmm(peak * 60)} genelde en çok kaydırdığın saat. Şimdiden bir iş belirle; o saat seni değil, sen onu yönet." +
                        if (why.isNotEmpty()) " Kendi sözün: \u201c$why\u201d" else "")) return
            }
        }

        // ---- kısa video: gün içinde 40 ve 80
        val rn = Reels.today()
        if (rn >= 80 && !fired("reels80")) {
            markFired("reels40")
            if (send(ctx, "reels80", false, "Bugün $rn kısa video", "Yaklaşık ${Db.logDay(Db.today()).let { l -> Reels.sureMs(l) * rn / Reels.adet(l).coerceAtLeast(1) / 60_000 }.coerceAtLeast(1)} dakika, birbirine bağlanmayan parçalar. Bir mola, birkaç adım yürümek dikkatini geri getirir.")) return
        } else if (rn >= 40 && !fired("reels40")) {
            if (send(ctx, "reels40", false, "Bugün $rn kısa video", "Kaydırdıkça bırakmak zorlaşır. Şimdi bırakmak, birazdan bırakmaktan kolaydır.")) return
        }

        // ---- cuma sabahı
        if (c.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY && min in 7 * 60 until 11 * 60 && !fired("cuma") && !Mazeret.active) {
            if (send(ctx, "cuma", false, "Cuma", "Gusül, Kehf sûresi, bol salavat ve cumaya erken gitmek.")) return
        }

        // ---- bekleyen bildirim özeti (öğle ve akşam)
        val held = NotifService.tutulan().count { it.raf.isEmpty() }
        if (held >= 5 && (min in 13 * 60 until 14 * 60 || min in 19 * 60 until 20 * 60) && !fired("held${min / 360}")) {
            if (send(ctx, "held${min / 360}", false, "$held bildirim bekliyor", "Bugün sayfasında bir bakış yeter; hepsine şimdi cevap vermek zorunda değilsin.",
                    Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TODAY))) return
        }

        // ---- son bir saatte çok sık giriş
        while (opens.isNotEmpty() && now - opens.first() > 3_600_000L) opens.removeFirst()
        val lastBurst = Db.flagStr("kocBurst").toLongOrNull() ?: 0L
        if (opens.size >= 8 && now - lastBurst > 2 * 3_600_000L) {
            val app = current?.let { Apps.labelOf(ctx, it) } ?: "bu uygulamalar"
            if (send(ctx, "burst${now / 7_200_000L}", false, "Son bir saatte ${opens.size} kez", fill(pickSmart(if (dava) "bd" else "bs", if (dava) BURST_D else BURST_S), "n" to "${opens.size}", "app" to app))) {
                Db.setFlagStr("kocBurst", now.toString()); return
            }
        }

        // ---- gece
        // gece: kişinin kendi uyku dilimi (planı yoksa 23:30–04:00)
        val night = if (Smart.hasProfile && Smart.current != null) Kapi.sleepNow(now) || Kapi.freeActive()?.let { Kapi.sleepNow(it.start) } == true
            else min >= 23 * 60 + 30 || min < 4 * 60
        if (night && distracting && !fired("night")) {
            if (send(ctx, "night", false, "Saat ${PrayerTimes.hhmm(min)}", pickSmart(if (dava) "nd" else "ns", if (dava) NIGHT_D else NIGHT_S))) return
        }

        // ---- ağır kontroller (5 dk'da bir)
        if (now - lastHeavy < 5 * 60_000L) return
        lastHeavy = now
        if (!Usage.granted(ctx)) return

        // kategori günlük kullanım
        for (k in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME)) {
            if (fired("cat$k")) continue
            val used = Stats.catTodayMs(ctx, k) / 60_000
            val lim = Policy.catLimit(k)
            val high = if (lim > 0) used >= lim * 0.8 && used < lim else used >= 90
            if (high) {
                val kat = Auto.kindName(k).lowercase(java.util.Locale("tr"))
                if (send(ctx, "cat$k", false, "Bugün $kat: ${Usage.fmt(used * 60_000L)}",
                        fill(pickSmart(if (dava) "cd" else "cs", if (dava) CAT_D else CAT_S), "kat" to kat, "dk" to Usage.fmt(used * 60_000L)))) return
            }
        }

        // kilit açma
        if (min < 18 * 60 && !fired("unlock")) {
            val u = Usage.today(ctx).unlocks
            if (u >= 50) {
                if (send(ctx, "unlock", false, "Bugün $u kez açtın", fill(pick(if (dava) UNLOCK_D else UNLOCK_S), "n" to "$u"))) return
            }
        }


        // olumlu geri bildirim: dünden belirgin az
        if (min in 21 * 60 until 23 * 60 && !fired("good")) {
            val today = Stats.distractToday(ctx) / 60_000
            val y = runCatching { Plan.day(ctx, 1).byKind.filterKeys { it in Plan.KINDS }.values.sum() }.getOrDefault(0)
            if (y >= 30 && today <= y * 0.8) {
                if (send(ctx, "good", false, "Şu ana kadar dünden ${y - today} dk az", if (dava) listOf("Aferin. Kazandığın vakit emanet; akşamın kalanı ailene ve kendine.", "Maşallah, dünden iyisin. Allah bereket versin.", "Güzel gidiyor. Akşamın hayırlı olsun.").random() else "Aferin. Akşamın kalanı senin.")) return
            }
        }

        // sabah (ilk kullanımda, 07-11 arası)
        if (min in 7 * 60 until 11 * 60 && !fired("morning")) {
            val body = if (dava) {
                val di = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % 10
                val due = Yol.dueCount()
                (if (Avlu.acik) Hedef.adimlar("hafta").joinToString("\n") { "• ${it.second}" }.let { if (it.isEmpty()) "Tek bir niyet seç, akşam yalnız onu sor." else "Bu haftaki adımların:\n$it" } else Yol.BENNA[di]) + (if (due > 0) "\nHal hatır: bugün $due kardeşin seni bekliyor." else "")
            } else pick(MORNING_S)
            val tasks = Goals.today().filter { !it.done }.take(3).joinToString("\n") { "• " + it.text }
            // dün akşam hikâyede seçilen niyet
            val ny = Yol.niyet(Yol.day()).ifEmpty { null } ?: Db.flagStr("niyetYarin").split('|').takeIf { it.size == 2 && it[0] == Db.today() }?.get(1)
            val body0 = if (ny != null) "Bugünün niyeti: $ny. Bismillah.\n\n$body" else body
            // Ahiret Yolum'da bu hafta eklenen ya da hafifletilen adım (yalnızca eklendiği günün ertesi sabahı ve o gün)
            val news = Db.flagStr("ayNews").split('|').takeIf { it.size == 2 && (it[0] == Db.today() || it[0] == Yol.dayKey(1)) }?.get(1)
            val body1 = if (news != null && Db.featYol) "Ahiret Yolum'da bu hafta: $news\n\n$body0" else body0
            val body2a = if (tasks.isNotEmpty()) "$body1\n\nBugünün işleri:\n$tasks" else body1
            // bu günde planı hep aynı şekilde değiştiriyorsa sabah hatırlat (akıllı plan esnekliği)
            val body2b = runCatching { BugunPlan.todayHint() }.getOrNull()?.let { "$body2a\n\n$it" } ?: body2a
            // dün gece elle Serbest: suçlamadan, yalnızca göstererek
            val body2c = (if (typeOn("serbest")) runCatching { Kapi.lastNightLine(ctx) }.getOrNull() else null)?.let { "$it\n\n$body2b" } ?: body2b
            // dün gece mesajlaşma: sınır yok, ayna var
            val body2 = (if (typeOn("uyku")) runCatching { Kapi.nightMsgLine(ctx) }.getOrNull() else null)?.let { "$it\n\n$body2c" } ?: body2c
            send(ctx, "morning", false, if (dava && Avlu.acik) "Bugün için tek niyetin ne?" else if (dava) "Günün tavsiyesi" else "Günaydın", body2,
                if (dava) Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL) else null)
        }
    }

    // ---------------------------------------------------------------- uygulama içi kısa uyarılar (FocusService)

    fun nudgeBreak(min: Long): String = if (dava) pickSmart("brd", listOf(
        "$min dk'dır ekrandasın. Gözünün de üzerinde hakkı var; kısa bir mola.",
        "$min dk oldu. Kalk, bir abdest tazele, sonra devam et.",
        "$min dk'dır ekrandasın. Vakit sermayedir; nereye harcadığına bak."
    )) else pick(listOf(
        "$min dk'dır ekrandasın. Gözlerini dinlendir, kısa bir mola?",
        "$min dk oldu. Kalk, biraz su iç, pencereden dışarı bak.",
        "$min dk'dır ekrandasın. Telefon bekleyebilir, sen değil."
    ))

    fun nudgeSession(app: String, min: Long): String = if (dava) pickSmart("ssd", listOf(
        "$app'da $min dk oldu. Bu vakit seni davana mı yaklaştırdı?",
        "$app'da $min dk. \"Kişinin kendisini ilgilendirmeyeni terk etmesi...\" (Tirmizî)",
        "$app'da $min dk oldu. Kalk; vazifeler vakitten fazla."
    )) else pick(listOf(
        "$app'da $min dk oldu.",
        "$app'da $min dk. Sence artık yeter değil mi?",
        "$app'da $min dk oldu. Bu uygulama seni yoruyor gibi; biraz özgür kal."
    ))

    fun nudgeDaily(app: String, total: String): String = if (dava)
        "$app bugün $total oldu. Ömür sorulacak; kalanını hayra harca."
    else "$app bugün $total oldu. Sınır koymak istersen: Bugün › Öneriler."

    // ---------------------------------------------------------------- gönderme

    /**
     * Elle Serbest süresi: bildirim çubuğunda kalıcı satır (geçen/kalan, kendi sözün), 20 dk'da bir sesli hatırlatma.
     * Günlük bildirim sınırına takılmaz: kişinin kendi bilinçli seçiminin hemen yanında durur.
     */
    private fun freeTick(ctx: Context, now: Long) {
        val nm = channel(ctx)
        val f = Kapi.freeActive()
        if (f == null || !typeOn("serbest") || !Reminders.canNotify(ctx)) { nm.cancel(NID + 7); return }
        val passed = ((now - f.start) / 60_000L).toInt(); val left = ((f.until - now) / 60_000L).toInt().coerceAtLeast(0)
        val alertKey = "${f.start}:${passed / 20}"
        val alert = passed >= 20 && Db.flagStr("freeAlert") != alertKey
        if (alert) Db.setFlagStr("freeAlert", alertKey)
        val title = (if (f.acil) "Acil durum" else "Serbest mod") + " · $passed dk geçti · $left dk kaldı"
        val body = buildString {
            if (!f.acil) append("Bugün Serbest için ${Kapi.freeLeft()} dk kaldı. ")
            Smart.myWhy().takeIf { it.isNotEmpty() }?.let { append("\u201c$it\u201d") } ?: append(if (dava) "Vakit, en kıymetli sermaye." else "Ne için açtığını hatırla.")
        }
        val b = Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t(title)).setContentText(Dil.t(body)).setStyle(Notification.BigTextStyle().bigText(Dil.t(body)))
            .setOngoing(true).setOnlyAlertOnce(!alert)
            .setContentIntent(PendingIntent.getActivity(ctx, 81, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(Notification.Action.Builder(null, Dil.t("Plana dön"), pi(ctx, "planDon")).build())
        if (alert) { nm.cancel(NID + 7); countSent("serbest") }
        try { nm.notify(NID + 7, b.build()) } catch (_: SecurityException) { }
    }

    private fun channel(ctx: Context): NotificationManager {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // aynı kimlikle yeniden oluşturmak yalnızca adı günceller (eski "Koç" adı düzelir)
        nm.createNotificationChannel(NotificationChannel(CH, Dil.t("Akıllı bildirimler"), NotificationManager.IMPORTANCE_DEFAULT))
        // namaz soruları: Uyku/Namaz modunun açtığı Rahatsız Etmeyin'e takılmasın
        nm.createNotificationChannel(NotificationChannel(CH_NAMAZ, Dil.t("Namaz hatırlatmaları"), NotificationManager.IMPORTANCE_HIGH).apply { setBypassDnd(true) })
        return nm
    }

    private fun pi(ctx: Context, action: String, extra: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, action.hashCode() + extra,
            Intent(ctx, KocReceiver::class.java).setAction(action).putExtra("k", extra),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun send(ctx: Context, key: String, important: Boolean, title: String, body: String, open: Intent? = null): Boolean {
        if (if (Avlu.acik) SUSAN.any { key.startsWith(it) } else key in YENI) { markFired(key); return false }
        TYPES.firstOrNull { key.startsWith(it.first) }?.let { if (!typeOn(it.first)) { markFired(key); return false } }
        if (!canSend(important, key) || !Reminders.canNotify(ctx)) return false
        val nm = channel(ctx)
        // iki bildirim yuvası (Ahiret Yolum / telefon kullanımı) ayrı istek koduyla: yoksa biri ötekinin hedefini ezer
        val content = PendingIntent.getActivity(
            ctx, if (isYol(key)) 81 else 79, (open ?: route(ctx, key)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        // önemli = günlük sınıra takılmaz; ama yalnız namaz bildirimleri alarm sayılır (Hikâyem Rahatsız Etmeyin'i aşmasın)
        val alarm = important && key != "hikaye"
        val b = Notification.Builder(ctx, if (alarm) CH_NAMAZ else CH)
            .setSmallIcon(R.drawable.ic_bell)
            .setCategory(if (alarm) Notification.CATEGORY_ALARM else Notification.CATEGORY_RECOMMENDATION)
            .setContentTitle(Dil.t(title))
            .setContentText(Dil.t(body))
            .setStyle(Notification.BigTextStyle().bigText(Dil.t(body)))
            .setContentIntent(content)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, Dil.t("30 dk Sessizlik"), pi(ctx, "sessiz")).build())
            .addAction(Notification.Action.Builder(null, Dil.t("Bugün sus"), pi(ctx, "mute")).build())
            .addAction(Notification.Action.Builder(null, Dil.t("Yönet"), PendingIntent.getActivity(ctx, 80,
                Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "bildirim").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        try { nm.notify(if (isYol(key)) NID + 5 else NID, b.build()) } catch (_: SecurityException) { return false }
        recordSent(key)
        runCatching { tooMany(ctx) }
        return true
    }

    /** Hedefi verilmemiş bildirim: dokununca ilgili yere (zikir, namaz, Bugün…) */
    private fun route(ctx: Context, key: String): Intent {
        fun yol(sec: String? = null) = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).apply { if (sec != null) putExtra(MainActivity.EXTRA_SEC, sec) }
        fun today() = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TODAY)
        return when {
            key.startsWith("tesbih") -> yol("zikir")
            key.startsWith("burst") -> if (dava) yol("zikir") else today()
            key.startsWith("soon") || key.startsWith("kildin") -> yol("namaz")
            key.startsWith("cuma") || key.startsWith("mubarek") || key.startsWith("orucH") || key.startsWith("infak") ||
                key.startsWith("ybKilit") || key.startsWith("basari") || isYol(key) -> yol()
            else -> today()
        }
    }

    /**
     * Sınırsız seçiliyken bir günde çok hatırlatma geldiyse bir kez sor: "Çok mu geliyor? Ayarlayalım."
     * En çok iki kez, aralarında en az bir hafta.
     */
    private fun tooMany(ctx: Context) {
        if (maxPerDay < SINIRSIZ && maxYol < SINIRSIZ) return
        val n = Db.flagInt("kocCount") + Db.flagInt("kocCountY")
        if (n < 8) return
        val asked = Db.flagInt("tooManyN")
        val last = Db.flagStr("tooManyAt").toLongOrNull() ?: 0L
        val now = System.currentTimeMillis()
        if (asked >= 2 || now - last < 7 * 86_400_000L) return
        Db.setFlagInt("tooManyN", asked + 1); Db.setFlagStr("tooManyAt", now.toString())
        val open = PendingIntent.getActivity(ctx, 82, Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "bildirim")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t("Bugün $n hatırlatma geldi"))
            .setContentText(Dil.t("Çok mu geliyor? Gel, ayarlayalım: az, dengeli ya da türlerini tek tek seç."))
            .setStyle(Notification.BigTextStyle().bigText(Dil.t("Çok mu geliyor? Gel, ayarlayalım: az, dengeli ya da türlerini tek tek seç. Namaz hatırlatmaları her seçimde gelir.")))
            .setContentIntent(open).setAutoCancel(true)
        try { channel(ctx).notify(NID + 6, b.build()) } catch (_: SecurityException) { }
    }

    private fun sendPrayerAsk(ctx: Context, k: Int, name: String): Boolean {
        if (!typeOn("kildin")) return false
        if (!canSend(true) || !Reminders.canNotify(ctx)) return false
        countSent("kildin")
        val nm = channel(ctx)
        val content = PendingIntent.getActivity(
            ctx, 80, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, CH_NAMAZ).setCategory(Notification.CATEGORY_ALARM)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t("$name namazını kıldın mı?"))
            .setContentText(Dil.t(pick(ASK)))
            .setContentIntent(content)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, Dil.t("Kıldım"), pi(ctx, "kildim", k)).build())
            .addAction(Notification.Action.Builder(null, Dil.t("20 dk sonra"), pi(ctx, "snooze", k)).build())
            .build()
        try { nm.notify(NID + 1, n) } catch (_: SecurityException) { return false }
        recordSent("ask$k")
        return true
    }

    /** Vakit çıkmak üzere, işaretlenmedi: kazaya yazılmadan önce son soru (günlük sınıra takılmaz) */
    private fun sendPrayerEnd(ctx: Context, k: Int, name: String, left: Int): Boolean {
        if (!Reminders.canNotify(ctx)) return false
        val content = PendingIntent.getActivity(ctx, 83, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL)
            .putExtra(MainActivity.EXTRA_SEC, "namaz").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CH_NAMAZ).setCategory(Notification.CATEGORY_REMINDER)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t("$name vakti $left dk sonra çıkıyor"))
            .setContentText(Dil.t("Kıldıysan işaretle; işaretlenmeyen vakit kazaya yazılır."))
            .setContentIntent(content).setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, Dil.t("Kıldım"), pi(ctx, "kildim", k)).build())
            .build()
        try { channel(ctx).notify(NID + 1, n) } catch (_: SecurityException) { return false }
        markFired("end$k")
        return true
    }

    /** Bugün kazaya yazılan vakit(ler): kıldıysa bir dokunuşla düzelt */
    private fun sendKazaNew(ctx: Context, bits: Int): Boolean {
        if (!Reminders.canNotify(ctx)) return false
        val names = (0..4).filter { bits and (1 shl it) != 0 }.joinToString(", ") { Rehber.VAKIT[it] }
        val content = PendingIntent.getActivity(ctx, 84, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL)
            .putExtra(MainActivity.EXTRA_SEC, "namaz").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CH_NAMAZ).setCategory(Notification.CATEGORY_REMINDER)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t("$names kazaya yazıldı"))
            .setContentText(Dil.t("Kıldıysan ve işaretlemeyi unuttuysan düzelt."))
            .setContentIntent(content).setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, Dil.t("Kılmıştım, düzelt"), pi(ctx, "bugunKildim", bits)).build())
            .build()
        try { channel(ctx).notify(NID + 3, n) } catch (_: SecurityException) { return false }
        return true
    }

    private fun sendYesterday(ctx: Context, bits: Int): Boolean {
        if (!canSend(true) || !Reminders.canNotify(ctx)) return false
        val names = (0..4).filter { bits and (1 shl it) != 0 }.joinToString(", ") { Rehber.VAKIT[it] }
        val content = PendingIntent.getActivity(ctx, 81, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CH_NAMAZ).setCategory(Notification.CATEGORY_REMINDER)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t("Dün maalesef kazaya kalan: $names"))
            .setContentText(Dil.t("Kıldıysan ve işaretlemeyi unuttuysan düzelt. Kılamadıysan kazası var; Allah kolaylık versin."))
            .setContentIntent(content).setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, Dil.t("Kılmıştım, düzelt"), pi(ctx, "dunKildim", bits)).build())
            .build()
        try { channel(ctx).notify(NID + 2, n) } catch (_: SecurityException) { return false }
        Db.setFlagStr("kazaAsked", Yol.dayKey())
        return true
    }

    private fun recordSent(key: String) {
        markFired(key)
        countSent(TYPES.firstOrNull { key.startsWith(it.first) }?.first ?: key.takeWhile { it.isLetter() })
        val y = isYol(key)
        Db.setFlagInt(if (y) "kocCountY" else "kocCount", Db.flagInt(if (y) "kocCountY" else "kocCount") + 1)
        Db.setFlagStr(if (y) "kocLastY" else "kocLast", System.currentTimeMillis().toString())
    }

    fun handle(ctx: Context, action: String?, k: Int) {
        Db.init(ctx); Yol.init(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        when (action) {
            "kildim" -> { Yol.edit { it.put("f$k", true) }; nm.cancel(NID + 1); nm.cancel(7700); markPrayed() }
            "kaza" -> { Yol.edit { it.put("q$k", true) }; Db.setFlagInt("kaza", Db.flagInt("kaza") + 1); nm.cancel(NID + 1) }
            // dünün boş vakitleri: k = vakit bitleri
            "dunKildim" -> { for (i in 0..4) if (k and (1 shl i) != 0) Yol.unKaza(Yol.dayKey(1), i); Db.setFlagStr("kazaAsked", Yol.dayKey()); nm.cancel(NID + 2) }
            "bugunKildim" -> { for (i in 0..4) if (k and (1 shl i) != 0) Yol.unKaza(Yol.dayKey(), i); markPrayed(); nm.cancel(NID + 3) }
            "dunKaza" -> {
                Yol.edit(Yol.dayKey(1)) { o -> for (i in 0..4) if (k and (1 shl i) != 0) o.put("q$i", true) }
                Db.setFlagInt("kaza", Db.flagInt("kaza") + Integer.bitCount(k)); nm.cancel(NID + 2)
            }
            "snooze" -> {
                Db.setFlagStr("kocSnooze$k", (System.currentTimeMillis() + 20 * 60_000L).toString())
                // tekrar sorulabilmesi için işareti kaldır
                Db.setFlagStr("kocFired", Db.flagStr("kocFired").split(",").filter { it != "ask$k" }.joinToString(","))
                nm.cancel(NID + 1)
            }
            "sessiz" -> { Policy.startSilence(30, false); nm.cancel(NID) }
            "mute" -> { Db.setFlagStr("kocMute", Db.today()); nm.cancel(NID) }
            "planDon" -> { Kapi.freeStop(); Db.overrideMode = -1; Plan.closeLoosen(); FocusService.poke(); nm.cancel(NID + 7) }
        }
    }

    // ---------------------------------------------------------------- metinler

    private fun pick(l: List<String>) = l.random()

    // ---------------------------------------------------------------- hangi söz işe yarıyor?
    /*
     * Her uyarı sözünün etkisi ölçülür: söz gösterildikten sonraki 3 dakika içinde dikkat dağıtıcıdan çıkıldıysa "işe yaradı".
     * Sonraki seçimlerde çoğunlukla en çok işe yarayan söz seçilir (arada bir yenileri de denenir).
     * Kişinin kendi cümlesi ("neden istiyorum") de bir söz gibi yarışır. Hepsi telefonda, kişinin kendi davranışından.
     */
    private var lastBadgeCheck = 0L
    private var pendKey: String? = null
    private var pendAt = 0L

    private fun stats(): org.json.JSONObject = runCatching { org.json.JSONObject(Db.flagStr("nudgeStats").ifEmpty { "{}" }) }.getOrDefault(org.json.JSONObject())

    private fun pickSmart(tag: String, l: List<String>): String {
        val st = stats()
        val why = Smart.myWhy()
        val cands = l.indices.map { "$tag:$it" to l[it] } + (if (why.isNotEmpty()) listOf("why" to "Kendi sözün: \u201c$why\u201d") else emptyList())
        val score = { k: String -> st.optJSONArray(k).let { a -> ((a?.optInt(1) ?: 0) + 1.0) / ((a?.optInt(0) ?: 0) + 2.0) } }
        val (key, text) = if (Math.random() < 0.25) cands.random() else cands.maxByOrNull { score(it.first) + Math.random() * 0.05 }!!
        val a = st.optJSONArray(key) ?: org.json.JSONArray().put(0).put(0).put(text.take(160))
        a.put(0, a.optInt(0) + 1); a.put(2, text.take(160))
        st.put(key, a)
        Db.setFlagStr("nudgeStats", st.toString())
        pendKey = key; pendAt = System.currentTimeMillis()
        return text
    }

    /** Her uygulama geçişinde: son sözden sonra 3 dk içinde dikkat dağıtıcıdan çıkıldıysa söz işe yaramıştır */
    fun onSwitch(pkg: String) {
        val k = pendKey ?: return
        val now = System.currentTimeMillis()
        if (now - pendAt > 3 * 60_000L) { pendKey = null; return }
        if (Auto.kindOf(pkg) != Auto.NONE) return
        val st = stats(); val a = st.optJSONArray(k) ?: return
        a.put(1, a.optInt(1) + 1); st.put(k, a); Db.setFlagStr("nudgeStats", st.toString())
        Db.logInc("nudgeOk")
        pendKey = null
    }

    private val CHECKIN = listOf(
        "{n}: hâlâ işin için mi buradasın?",
        "{n} açılalı epey oldu. Aradığını buldun mu?",
        "Bir an dur: {n}'da hâlâ niyet ettiğin işi mi yapıyorsun?",
        "İşin bittiyse burada bırakmak en güzeli. {n}'a devam mı?",
        "Vakit sermayedir. {n}'da harcadığın şu dakikalar işine mi gidiyor?"
    )
    private val CHECKIN_WORK = listOf(
        "İş/ders için açmıştın. Hâlâ o iş mi?",
        "Ders/iş oturumun doldu. İş sürüyorsa devam; bittiyse kapatalım.",
        "İşin bitti mi? Bittiyse önerilere kapılmadan çıkalım."
    )
    private val CHECKIN_WEB = listOf(
        "Tarayıcıda epey vakit geçti. Aradığını buldun mu?",
        "Odak saatindesin. Tarayıcıda hâlâ işin için mi geziniyorsun?"
    )

    /** Akıllı oturum yoklaması: hangi sözden sonra gerçekten bırakıldığı öğrenilir (aynı etkinlik ölçüsü) */
    fun checkinText(name: String, work: Boolean, browser: Boolean): String = fill(
        when { browser -> pickSmart("ciw", CHECKIN_WEB); work -> pickSmart("cii", CHECKIN_WORK); else -> pickSmart("ci", CHECKIN) },
        "n" to name)

    /** En çok işe yarayan söz (en az 5 kez gösterilmiş) */
    fun bestNudge(): Pair<String, Int>? {
        val st = stats(); var best: Pair<String, Int>? = null
        for (k in st.keys()) {
            val a = st.optJSONArray(k) ?: continue
            val sent = a.optInt(0); if (sent < 5) continue
            val rate = a.optInt(1) * 100 / sent
            if (best == null || rate > best.second) best = a.optString(2) to rate
        }
        return best
    }
    private fun fill(s: String, vararg kv: Pair<String, String>): String {
        var r = s
        for ((k, v) in kv) r = r.replace("{$k}", v)
        return r
    }

    private val SOON = listOf(
        "Toparlanma vakti. Ezan okunurken nerede olursan ol, namaza kalk.",
        "Şimdi bırakırsan abdestli yetişirsin. Ekran bekler, vakit beklemez.",
        "Vakit giriyor. Abdest tazele; gerisini sonra konuşuruz."
    )
    private val ASK = listOf(
        "Kıldıysan işaretle, Ahiret Yolum'a yazılsın.",
        "Kıldıysan bir dokunuş yeter; kılmadıysan vakit daha çıkmadı.",
        "Vakit çıkmadan. Seni bekliyor."
    )
    private val BURST_D = listOf(
        "Son bir saatte {n} kez girdin. \"Onlar boş ve yararsız şeylerden yüz çevirirler.\" (Mü'minûn, 3) Biz de çevirelim mi?",
        "{n} kez açtın, {n} kez aynı yere döndün. Aradığın orada değil gibi.",
        "Son bir saatte {n} giriş. Kalp neyle meşgulse ona döner; biraz zikirle meşgul edelim mi?",
        "{n} kez mi? Telefon seni özledi ama sen onu özleme. Biraz ara verelim."
    )
    private val BURST_S = listOf(
        "Son bir saatte {n} kez girdin. Aradığın şey orada değil gibi; biraz ara ver.",
        "{app} seni yoruyor gibi. Telefonu 10 dakika ters çevir, sonra karar ver.",
        "{n} kez açtın. Bence artık yeter; sen de biliyorsun."
    )
    private val CAT_D = listOf(
        "Bugün {kat} {dk} oldu. İnsanların çoğunun aldandığı iki nimetten biri boş vakittir (Buhârî). Kalanını güzel kullanalım.",
        "{kat}: {dk}. Kul, ömrünü nerede tükettiği sorulmadıkça yerinden ayrılamaz (Tirmizî). Hafif bir hatırlatma, o kadar.",
        "Bugün {kat} {dk}. Bu vakti bir kardeşinin halini sormaya ayırsan, ikiniz de kazanırsınız.",
        "{kat} bugün {dk}. Fena değil ama daha iyisini yapabilirsin; ben sana güveniyorum."
    )
    private val CAT_S = listOf(
        "Bugün {kat} {dk}. Günlük hakkının çoğu gitti; kalanını bilerek kullan.",
        "{kat} bugün {dk} aldı. Daha özgür olmak, daha az bağlı olmaktır.",
        "Bugün {kat} {dk}. Bu uygulama sana mı hizmet ediyor, sen ona mı?"
    )
    private val NIGHT_D = listOf(
        "Gece ilerledi. Resûlullah yatsıdan sonra sohbeti hoş görmezdi (Buhârî). Sabah namazı için şimdi bırakalım.",
        "Uyku da ibadete hazırlıktır. Telefonu bırak; sabah seni bekliyor.",
        "Gece, kimsenin görmediği amellerin vaktidir; kaydırmanın değil.",
        "Yarın sabah \"iyi ki erken yatmışım\" diyeceksin. Söz."
    )
    private val NIGHT_S = listOf(
        "Saat geç oldu. Ekran ışığı uykunu kaçırır; yarınki sana bir iyilik yap.",
        "Bu kaydırma yarın sabah pahalıya patlayacak. Telefonu bırak.",
        "Gece en çok kaybettiren saat. Yarın daha dinç ol."
    )
    private val UNLOCK_D = listOf(
        "Bugün telefonu {n} kez açtın. Her açılış küçük bir dikkat kaybı; niyetsiz açmamaya gayret edelim.",
        "{n} kez açtın. Bir dahakine açmadan önce sor: neden açıyorum?",
        "{n} kez! Telefonun ekranı parlamaktan yoruldu. Ona da biraz izin ver."
    )
    private val UNLOCK_S = listOf(
        "Bugün {n} kez kilit açtın. Telefon sana hizmet etsin, sen ona değil.",
        "{n} kez açtın. Bir sonrakinde açmadan 5 saniye bekle; gerçekten gerekli mi?"
    )
    private val EVENING_D = listOf(
        "Yarın için bir niyet: tek bir amel, ama devamlı.",
        "Gün nasıl geçti? Yarın bir kardeşinin halini sormayı unutma.",
        "Az ama devamlı olan amel Allah'a daha sevimlidir (Buhârî).",
        "Bugün de bitti. Güzel geçen anları şükürle, eksikleri tevbeyle kapatalım."
    )
    private val MORNING_S = listOf(
        "Bugün telefonu açmadan önce bir niyet: neye ihtiyacın var?",
        "Yeni bir gün. Önce en önemli işini bitir, sonra ekrana bak.",
        "Bugün bildirimler değil, sen karar ver."
    )
}

class KocReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Koc.handle(ctx, intent.action, intent.getIntExtra("k", 0))
    }
}
