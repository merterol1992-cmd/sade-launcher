package com.humam.sade

import android.content.Context
import android.provider.Telephony
import android.telecom.TelecomManager
import java.util.Calendar

/** Şu an hangi mod geçerli ve bir uygulama açılabilir mi? */
object Policy {

    class Active(val mode: Mode, val until: Long?, val manual: Boolean)

    sealed class Decision {
        object Allow : Decision()
        class Friction(val expired: Boolean, val workOnly: Boolean = false, val reason: String? = null, val over: String? = null) : Decision()
        class Block(val reason: String, val until: Long?, val tasks: Boolean = false) : Decision()
    }

    /** Pazartesi = 0 ... Pazar = 6 */
    fun dayIndex(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    private fun at(base: Calendar, addDays: Int, minute: Int): Long =
        (base.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, addDays)
            set(Calendar.HOUR_OF_DAY, minute / 60)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    fun current(now: Long = System.currentTimeMillis()): Active {
        if (Db.silenceUntil > now) return Active(silenceMode(), Db.silenceUntil, true)
        if (Db.overrideMode >= 0 && now < Db.overrideUntil) {
            Db.mode(Db.overrideMode)?.let { return Active(it, Db.overrideUntil, true) }
        }
        return scheduled(now)
    }

    /** Elle kurulmuş takvim yalnız velinin (PIN) ya da "Gençler için kurulum"unsa geçerli; yoksa saatleri akıllı plan belirler */
    val elTakvim: Boolean get() = Db.pinOn || Db.flag("elTakvim")

    /** Elle seçim olmadan geçerli olacak mod (namaz penceresi + takvim). */
    fun scheduled(now: Long = System.currentTimeMillis()): Active {
        if (Vicdan.tamAt(now)) return Active(Db.freeMode, null, false)
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        prayerWindow(cal, m)?.let { end -> Db.mode(Db.PRAYER_MODE)?.let { return Active(it, at(cal, 0, end), false) } }
        val (u0, p0) = slotsAt(now)
        // aynı mod hemen ardından devam ediyorsa (ör. 23:00–00:00 ve 00:00–06:30) bitiş sonraki dilimin sonu
        fun extend(x: Pair<Mode, Long>?, plan: Boolean): Pair<Mode, Long>? {
            var cur = x ?: return null
            repeat(4) {
                val nx = slotsAt(cur.second).let { if (plan) it.second else it.first } ?: return cur
                if (nx.first.id != cur.first.id || nx.second <= cur.second) return cur
                cur = cur.first to nx.second
            }
            return cur
        }
        val u = extend(u0, false); val p = extend(p0, true)
        if (u != null && p != null) return Active(merge(p.first, u.first), minOf(u.second, p.second), false)
        if (u != null) return Active(u.first, u.second, false)
        if (p != null) return Active(p.first, p.second, false)
        return Active(Db.freeMode, null, false)
    }

    /** O anda geçerli kullanıcı dilimi ve plan dilimi (mod, bitiş) */
    private fun slotsAt(now: Long): Pair<Pair<Mode, Long>?, Pair<Mode, Long>?> {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val d = dayIndex(cal)
        // Kademeli planın dilimleri kullanıcının dilimleriyle birleşir: ikisinin kısıtları birlikte geçerli.
        var user: Pair<Mode, Long>? = null
        var plan: Pair<Mode, Long>? = null
        // bugün için elle düzenlenmiş plan (yalnızca o takvim günü)
        val ov = BugunPlan.override(cal)
        if (ov != null) {
            val i = (m / BugunPlan.CELL).coerceIn(0, ov.size - 1); val md = ov[i]
            if (md >= 0) { var j = i; while (j < ov.size && ov[j] == md) j++; Db.mode(md)?.let { plan = it to at(cal, 0, j * BugunPlan.CELL) } }
        }
        val el = elTakvim
        for (s in Db.schedule) {
            if (!el && !Smart.isPlanMode(s.mode)) continue
            val mode = Db.mode(s.mode) ?: continue
            val end: Long? = if (s.start < s.end) {
                if (s.has(d) && m >= s.start && m < s.end) at(cal, 0, s.end) else null
            } else if (s.start > s.end) { // gece yarısını geçen dilim
                if (s.has(d) && m >= s.start) at(cal, 1, s.end)
                else if (s.has((d + 6) % 7) && m < s.end) at(cal, 0, s.end) else null
            } else null
            if (end == null) continue
            if (Smart.isPlanMode(s.mode)) { if (ov == null && plan == null) plan = mode to end } else if (user == null) user = mode to end
            if (user != null && (plan != null || ov != null)) break
        }
        return user to plan
    }

    /** Plan modu + kullanıcının modu: engeller ve beklemeler birleşir; kullanıcının mod kimliği korunur. */
    private fun merge(plan: Mode, user: Mode): Mode {
        if (user.id == 0) return plan
        return Mode(user.id, "${user.name} + plan").apply {
            block.addAll(user.block); block.addAll(plan.block)
            friction.addAll(user.friction); friction.addAll(plan.friction); friction.removeAll(block)
            mute = user.mute || plan.mute; dnd = user.dnd || plan.dnd; gray = user.gray || plan.gray
        }
    }

    /**
     * Sessizlik: bütün modların engel listelerinin birleşimi + sosyal medya, video, oyun.
     * Bildirimler bekletilir, Rahatsız Etmeyin açılır.
     */
    fun silenceMode(): Mode = Mode(Db.SILENCE_MODE, if (Db.silenceSohbet) "Sohbet" else "Sessizlik").apply {
        for (m in Db.modes) { block.addAll(m.block); friction.addAll(m.friction) }
        friction.removeAll(block)
        mute = true; dnd = true
    }

    fun startSilence(minutes: Int, sohbet: Boolean) {
        Db.silenceSohbet = sohbet
        Db.silenceStart = System.currentTimeMillis()
        Db.silenceUntil = System.currentTimeMillis() + minutes * 60_000L
        FocusService.poke()
    }

    fun endSilence() {
        Db.silenceUntil = 0L
        Db.silenceSohbet = false
        FocusService.poke()
    }

    private var prayerDay = ""
    private var prayerTimes: IntArray? = null

    /**
     * Ezan vakti girdikten sonraki N dakika içindeysek pencerenin bitiş dakikasını döndürür.
     * Vakitler: İmsak (sabah), Öğle, İkindi, Akşam, Yatsı. Güneş doğuşu hariç.
     */
    private fun prayerWindow(cal: Calendar, minute: Int): Int? {
        if (!Db.featPrayer || !Db.hasLocation) return null
        val key = Db.today() + Db.lat + Db.lon + Db.offsetsText
        if (key != prayerDay || prayerTimes == null) {
            prayerTimes = PrayerTimes.compute(cal, Db.lat, Db.lon, Db.offsets)
            prayerDay = key
        }
        val t = prayerTimes ?: return null
        val len = Db.prayerMinutes
        if (Db.flag("cumaMode") && cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY && minute >= t[2] - 45 && minute < t[2] + 45) return t[2] + 45
        for (i in intArrayOf(0, 2, 3, 4, 5)) {
            if (minute >= t[i] && minute < t[i] + len) return (t[i] + len).coerceAtMost(24 * 60 - 1)
        }
        return null
    }

    /** Modun sıkılığı: engelliler ağır, bekletmeliler hafif, bildirim bekletme küçük katkı. */
    fun strictness(m: Mode): Int = if (m.id == 0) 0 else if (m.id == Db.SILENCE_MODE) 100_000 else m.block.size * 3 + m.friction.size + (if (m.mute) 1 else 0) + 1

    fun untilText(until: Long?): String {
        if (until == null) return ""
        val c = Calendar.getInstance().apply { timeInMillis = until }
        return PrayerTimes.hhmm(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)) + "'e kadar"
    }

    fun decide(ctx: Context, pkg: String, now: Long = System.currentTimeMillis()): Decision {
        if (Vicdan.tam) return Vicdan.decide(ctx, pkg, now)
        // veli PIN'i varken dolan hak bekleyerek uzatılmaz: yalnız veli onayı açar
        val d = decideRaw(ctx, pkg, now).let { if (Db.pinOn && it is Decision.Friction && it.over != null && !it.over.startsWith("mode:")) Decision.Block(it.reason ?: "Bugünkü hakkın doldu.", null) else it }
        if (Oturum.unknownBrowser(ctx, pkg)) return d      // sitesi görülmeyen tarayıcı niyetle uzun açılmaz
        // uykuda gerekli uygulama ve yapay zekâ: plan listesinde olmasa da gece kapısından geçer
        if (d is Decision.Allow && pkg != ctx.packageName && Gece.sureli(pkg) > 0 && !Db.sessionActive(pkg, now) && Db.grantUntil(pkg) <= now) return Decision.Friction(false)
        if (d is Decision.Allow || pkg == ctx.packageName || !Oturum.niyetNow(pkg)) return d
        // gece mesajlaşma kendi akışında (yalnız uyarı)
        if (Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg)) return d
        // kişinin ya da velinin açık kuralları niyet ekranıyla aşılmaz
        if (d is Decision.Block && (d.tasks || Db.cfg(pkg).block || d.reason == Veli.NEW_APP || (Db.pinOn && d.reason.startsWith("Bugünkü")) || d.reason.contains("bugün kapalı") ||
                d.reason.startsWith("İlk ") || d.reason.contains("kategori kuralı"))) return d
        // medyacı, plandaki serbest saatte: karışılmaz; süre olağan sosyal medya hakkından düşer, hak dolunca sorulur
        if (d is Decision.Friction && !d.workOnly && d.over == null && d.reason == null && Medya.gerekli(pkg) && !Db.cfg(pkg).friction && serbestSaat(now)) return Decision.Allow
        // yalnız işe açık durum (görev kilidi, kapalı gün, elle başlatılan mod): "Boş vakit" ile aşılmaz
        if (d is Decision.Friction && d.workOnly) return if (Db.sessionActive(pkg, now) && Db.isWork(pkg)) Decision.Allow else d
        // gerekli / yapay zekâ: bekleme ve engel yerine niyet ekranı; seçilen oturum sürerken açık
        // hak dolmuşken ya da planın kapalı saatinde "Boş vakit" oturumu tek başına yetmez: ek süre bekleme ekranından alınır
        val engel = d is Decision.Block || (d as? Decision.Friction)?.over != null
        val gecer = !engel || !Oturum.risky(pkg) || Db.isWork(pkg) || Oturum.bakista(pkg, now)
        return if (Db.sessionActive(pkg, now) && gecer) Decision.Allow else Decision.Friction(false)
    }

    /** Akıllı planın serbest saati (elle başlatılmış mod yokken) */
    fun serbestSaat(now: Long = System.currentTimeMillis()): Boolean = Smart.planVar && current(now).let { it.mode.id == 0 && !it.manual }

    /** Niyet ekranının arkasındaki asıl kural: "Boş vakit" seçilirse bu geçerli */
    fun asil(ctx: Context, pkg: String, now: Long = System.currentTimeMillis()): Decision = decideRaw(ctx, pkg, now)

    private fun decideRaw(ctx: Context, pkg: String, now: Long): Decision {
        if (pkg == ctx.packageName) return Decision.Allow
        val c = if (Bekleyen.bugunluk(pkg)) AppCfg() else Db.cfg(pkg)      // "bugünlük aç": kendi koyduğu kurallar bugün durur
        val a = current(now)
        if (c.block && !(Db.pinOn && Db.grantUntil(pkg) > now)) return Decision.Block("Bu uygulama her zaman engelli.", null)
        // engel ekranından kazanılan izin: bir sayfa Kur'an okunduysa 15 dk
        runCatching {
            val e = Db.flagStr("earnK").split('|')
            if (e.size == 3 && e[0] == pkg && e[2] == Db.today()) {
                Yol.init(ctx)
                if (Yol.day().optInt("kuran") > (e[1].toIntOrNull() ?: 0)) {
                    Db.setFlagStr("earnK", ""); Db.logInc("earn"); Db.setFlagInt("earnTotal", Db.flagInt("earnTotal") + 1); Db.setGrant(pkg, now + 15 * 60_000L)
                }
            }
        }
        if (Db.grantUntil(pkg) > now) return Decision.Allow
        // velinin uygulamaya koyduğu günlük süre: iş/ders seçmek de aşmaz
        if (Db.pinOn && c.limit > 0 && Usage.granted(ctx) && (Usage.todayMs(ctx, pkg) + Oturum.webMs(pkg)) / 60_000 >= c.limit) return Decision.Block("Bugünkü hakkın doldu (${c.limit} dk).", null)
        // uyku diliminde mesajlaşma (arama, rehber, SMS hariç): Kararlı'da kapalı (yalnız 5 dk acil), diğerlerinde bekleme ve kısa süre
        if (isSleep(a.mode) && Kapi.isMsg(pkg)) {
            val why = "Uyku saati: mesajlar sabaha kalabilir."
            // Kararlı'da kanallı/videolu olanlar (Telegram) kapalı; WhatsApp gibi saf mesajlaşma kişiler gibi: bekletilir
            if (Uyku.tempo == 2 && !Kapi.isPureMsg(pkg)) return Decision.Block(why, a.until)
            if (!Db.sessionActive(pkg, now)) return Decision.Friction(false, reason = why)
            return Decision.Allow
        }
        val kind = Auto.kindOf(pkg)
        // gün seçimi: kategori o gün kapalıysa hiç açılmaz (veli onayı ya da ertesi açık gün); plan ve iş istisnasından önce
        if (kind != Auto.NONE && Db.catRule(kind) != 2 && !Veli.open(kind) && !Vicdan.mola) {
            // medyacı, işini yaptığı uygulamada: kapalı günde de yalnız iş için
            if (Medya.gerekli(pkg) && !Db.pinOn && !Oturum.strictNow() && Db.workCap - Stats.workUsedTotal(ctx) / 60_000 > 0)
                return if (Db.isWork(pkg) && Db.sessionActive(pkg, now)) Decision.Allow else Decision.Friction(false, workOnly = true, reason = Veli.closedReason(kind) + " Yalnız iş için açılır.")
            return Decision.Block(Veli.closedReason(kind), null)
        }
        // PIN açıkken ilk kez açılan kategori: veli gün ve süreyi seçene kadar bekler
        if (Db.pinOn && kind in Veli.ASK && !Veli.asked(kind)) return Decision.Block("İlk ${Auto.kindName(kind).lowercase(java.util.Locale("tr"))} · velinle birlikte ayarla.", null)
        // PIN konduktan sonra yüklenen, türü bilinmeyen uygulama
        if (Veli.newUnknown(ctx, pkg)) return Decision.Block(Veli.NEW_APP, null)
        // İş/ders istisnası: dernek hesabı, ders videosu gibi işler için mod engeli ve görev kilidi
        // "yalnızca iş/ders niyetiyle" açılmaya döner. Namaz, Uyku ve Sessizlik'te geçerli değildir
        // (Sohbet'te yalnızca video için geçerli: kürsüde video/slayt gösterebilmek için).
        val workable = kind != Auto.NONE && kind != Auto.GAME && a.mode.id != Db.PRAYER_MODE && !isSleep(a.mode) &&
            (a.mode.id != Db.SILENCE_MODE || (Db.silenceSohbet && kind == Auto.VIDEO))
        val workLeft = Db.workCap > 0 && Db.workCap - Stats.workUsedTotal(ctx) / 60_000 > 0
        // iş/ders oturumu: çıkıp 3 dk'dan uzun kalınca biter (eskiden süre bitene kadar sorulmadan açılıyordu)
        if (workable && Db.isWork(pkg) && Db.sessionActive(pkg, now)) return Decision.Allow
        // işi sosyal medya olan: uyku saatinde de yalnız iş için, gecede tek kısa tur
        if ((Medya.night(pkg, a.mode) && (pkg in a.mode.block || pkg in a.mode.friction)) || Gece.oyalayan(pkg, a.mode)) {
            if (Db.isWork(pkg) && Db.sessionActive(pkg, now)) return Decision.Allow
            val nl = Gece.medyaKalan(a.until)
            if (nl > 0 && workLeft) return Decision.Friction(false, workOnly = true, reason = "Uyku saati: iş için bu gece $nl dk kaldı.")
            if (nl > 0) return Decision.Block(if (Db.workCap > 0) "Uyku saati: bugünkü iş/ders hakkın doldu. İşlerini gündüz bitir." else "Uyku saati.", a.until)
            return Decision.Block("Uyku saati: bu gecenin iş süresi doldu (${Gece.medyaDk} dk). İşlerini gündüz bitir.", a.until)
        }
        if (a.mode.id == Db.SILENCE_MODE && kind != Auto.NONE) {
            val why = "${a.mode.name}. ${untilText(a.until)}".trim()
            if (workable && workLeft) return Decision.Friction(false, workOnly = true, reason = why + ".")
            return Decision.Block(why, a.until)
        }
        // sitesini okuyamadığımız tarayıcı: her saatte aynı; takip edilebilen biri önerilir, gerekirse en çok 5 dk (uyku, namaz ve sessizlikte kapalı)
        if (Oturum.unknownBrowser(ctx, pkg)) {
            val gerekli = Oturum.needed(pkg)
            if (!gerekli && Oturum.strictNow()) return Decision.Block("${a.mode.name}. Bu tarayıcıda hangi sitede olduğunu göremiyorum; bu saatte kapalı.", a.until)
            if (Db.sessionActive(pkg, now)) return Decision.Allow
            if (!gerekli && Tarayici.bugun(ctx) >= Tarayici.GUNLUK) return Decision.Block("Takip edemediğim tarayıcılarda bugünkü ${Tarayici.GUNLUK} dakika doldu.", null)
            return Decision.Friction(false, reason = "Bu tarayıcının sitesini göremiyorum: en çok 5 dk.")
        }
        // uyku saatinde takip edilen tarayıcı: hiç kapanmaz (nöbetçi eczane, banka), kısa açılır; içindeki oyalayıcı siteler kapalı
        if (Gece.tarayici(pkg, a.mode)) return if (Db.sessionActive(pkg, now)) Decision.Allow else Decision.Friction(false, reason = "Uyku saati: tarayıcı kısa süre açılır.")
        val pass = Db.overPass(pkg) > now
        // mola: planın kapalı saatleri bekletmeli olur (uyku, namaz, sessizlik ve elle başlatılan mod aynı)
        val molada = Vicdan.mola && !a.manual && !isSleep(a.mode) && a.mode.id != Db.PRAYER_MODE && a.mode.id != Db.SILENCE_MODE
        // takip edilebilen tarayıcı planda beklemeden açılır (siteleri ayrı izlenir); eski planın listesinde kalmış olabilir
        val izlenen = pkg in Oturum.URL_BAR && kind == Auto.NONE && Smart.isPlanMode(a.mode.id) && !isSleep(a.mode)
        // uykuya alışmanın ilk adımı: kapatmaz, bekletip hatırlatır
        val alisma = pkg in a.mode.block && !a.manual && Uyku.hatirlatir(a.mode)
        if (pkg in a.mode.block && !izlenen && !molada && !alisma && !(Smart.isPlanMode(a.mode.id) && (pass || Smart.extUntil("mode:$pkg") > now))) {
            val why = "${a.mode.name} modu. ${untilText(a.until)}".trim()
            // akıllı planın engeli (uyku hariç): acil durumda bekleyerek kısa süre açılabilir
            if (Smart.isPlanMode(a.mode.id) && !a.mode.dnd) return Decision.Friction(false, reason = "$why Plan bu saatte kapalı tutuyor.", over = "mode:$pkg")
            if (workable && workLeft) return Decision.Friction(false, workOnly = true, reason = why + ".")
            return Decision.Block(why, a.until)
        }
        // Ahiret Yolum kilidi: kişinin bugüne kilitle aldığı işler bitmeden dikkat dağıtıcılar kapalı
        if (kind != Auto.NONE || c.friction || pkg in a.mode.friction) {
            val yl = runCatching { YolBugun.openLocks(ctx) }.getOrDefault(emptyList())
            if (yl.isNotEmpty()) {
                val why = "Önce: " + yl.joinToString { YolBugun.name(it.k) } + "."
                if (workable && workLeft) return Decision.Friction(false, workOnly = true, reason = why)
                return Decision.Block(why, null, tasks = true)
            }
        }
        // Görev kilidi: kişinin kilitlediği iş bitmeden dikkat dağıtıcılar kapalı (iş/ders hariç)
        if ((kind != Auto.NONE || c.friction || pkg in a.mode.friction)) {
            val tutan = Goals.tutan(ctx)
            if (tutan.isNotEmpty()) {
                val why = Goals.tutanSebep(tutan)
                if (workable && workLeft) return Decision.Friction(false, workOnly = true, reason = why)
                return Decision.Block(why, null, tasks = true)
            }
        }
        val lim = limitOf(pkg)
        if (lim > 0 && Usage.granted(ctx) && !Db.isWork(pkg)) {
            // tarayıcıda aynı sitede geçen süre de bu uygulamanın hakkından düşer
            val used = (Usage.todayMs(ctx, pkg) + Oturum.webMs(pkg)) / 60_000
            val ext = Smart.extMin(pkg)
            // hak dolunca tamamen kilitlemez: bekleyip iş/ders oturumu ya da kısa ek süre (haftalık raporda görünür)
            if (used >= lim + ext && !pass) return Decision.Friction(false,
                reason = "Bugünkü hakkın doldu ($lim dk" + (if (ext > 0) " + $ext dk ek" else "") + ").", over = pkg)
        }
        // kategori kuralları: sosyal medya / video / oyun
        val k = Auto.kindOf(pkg)
        var catFriction = false
        if (k != Auto.NONE) {
            val rule = Db.catRule(k)
            if (rule == 2) return Decision.Block("${Auto.kindName(k)} kapalı (kategori kuralı).", null)
            val lim = catLimit(k)
            if (lim > 0 && Usage.granted(ctx) && !Db.isWork(pkg)) {
                val used = Stats.catTodayMs(ctx, k) / 60_000
                val ext = Smart.extMin("cat$k")
                if (used >= lim + ext && !pass) return Decision.Friction(false,
                    reason = "Bugünkü ${Auto.kindName(k).lowercase(java.util.Locale("tr"))} hakkın doldu ($lim dk" + (if (ext > 0) " + $ext dk ek" else "") + ").",
                    over = "cat$k")
            }
            catFriction = catFriction || rule == 1
        }
        // akıllı plan sürerken sonradan yüklenen dikkat dağıtıcı: haftalık kontrole kadar bekletmeli
        val unknownToPlan = Smart.isPlanMode(a.mode.id) && kind in Plan.KINDS && pkg !in Smart.profile.needed && !Smart.known(pkg)
        if (c.friction || (pkg in a.mode.friction && !izlenen) || catFriction || unknownToPlan || (molada && pkg in a.mode.block) || alisma || Plansiz.bekler(pkg) || (kind == Auto.NONE && Auto.belirsiz(pkg) && !serbestSaat(now))) {
            val end = Db.sessionEnd(pkg)
            val neden = if (alisma) "Uyku saatindesin. Şimdilik kapatmıyorum, yalnız hatırlatıyorum." else null
            if (Db.sessionGone(pkg, now)) return Decision.Friction(expired = false, reason = neden)
            if (!Db.sessionActive(pkg, now)) return Decision.Friction(expired = end > 0 && now - end < 30 * 60_000, reason = neden)
        }
        return Decision.Allow
    }

    /** Uygulama içinde süre takibi yapılacak mı (ilerleme çubuğu, hatırlatma)? */
    fun watched(pkg: String): Boolean {
        val c = Db.cfg(pkg)
        val k = Auto.kindOf(pkg)
        val cat = k != Auto.NONE && (Db.catRule(k) == 1 || Db.catLimit(k) > 0)
        return c.friction || limitOf(pkg) > 0 || cat || pkg in current().mode.friction
    }

    /** Bildirim dinleyicisi için: bu bildirim bekletilsin mi? */
    fun shouldHold(ctx: Context, pkg: String): Boolean {
        val c = Db.cfg(pkg)
        if (c.notif == 1) return false
        if (c.notif == 2) return true
        if (pkg in temel(ctx)) return false
        return current().mode.mute
    }

    /** Varsayılan telefon ve SMS uygulaması, kullanıcı aksini seçmedikçe asla susturulmaz. */
    fun temel(ctx: Context): Set<String> {
        val s = HashSet<String>()
        runCatching { Telephony.Sms.getDefaultSmsPackage(ctx)?.let { s += it } }
        runCatching {
            (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage?.let { s += it }
        }
        return s
    }

    /** Uyku modu: elle kurulan Uyku (4) ya da akıllı planın uyku dilimi (rahatsız etme açık plan modu). */
    fun isSleep(m: Mode): Boolean = m.id == 4 || (Smart.isPlanMode(m.id) && m.dnd)

    /** Etkin günlük hak: kullanıcının kendi limiti ile planın limitinden küçüğü (0 = yok). */
    fun limitOf(pkg: String): Int = limitRaw(pkg) * Vicdan.kat
    /** Mola katı olmadan */
    fun limitRaw(pkg: String): Int = effectiveLimit(if (Bekleyen.bugunluk(pkg)) 0 else Db.cfg(pkg).limit, Smart.planLimit(pkg))
    /** Kategorinin bugün geçerli hakkı (molada iki katı) */
    fun catLimit(k: Int): Int = Db.catLimit(k) * Vicdan.kat

    fun effectiveLimit(own: Int, plan: Int): Int = when {
        own > 0 && plan > 0 -> minOf(own, plan)
        own > 0 -> own
        else -> maxOf(plan, 0)
    }

    /** Bir uygulamanın şu anki durumunu adım adım açıklar: (metin, 0 geçti / 1 bekleme / 2 kapalı) */
    fun explain(ctx: Context, pkg: String): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        val c = Db.cfg(pkg)
        val a = current()
        val k = Auto.kindOf(pkg)
        val tr = java.util.Locale("tr")
        if (c.block) out += "Uygulama ayarı: her zaman engelli." to 2
        val src = when {
            a.manual -> "elle seçildi"
            a.mode.id == Db.PRAYER_MODE -> "namaz vakti"
            Smart.isPlanMode(a.mode.id) -> "Akıllı plan"
            a.mode.id == 0 -> "planda dilim yok"
            else -> "takvim"
        }
        val inMode = when { pkg in a.mode.block -> 2; pkg in a.mode.friction -> 1; else -> 0 }
        out += ("Mod: ${a.mode.name} ($src)" + untilText(a.until).let { if (it.isEmpty()) "" else ", $it" } +
            " · bu uygulama " + arrayOf("serbest", "bekletmeli", "kapalı")[inMode] + ".") to inMode
        if (Medya.gerekli(pkg)) out += (if (isSleep(a.mode)) "Gerekli: medyacı olduğun için. Uyku saatinde yalnız iş için; bu gece ${Gece.medyaKalan(a.until)} / ${Gece.medyaDk} dk kaldı (Reels en çok ${Gece.reelsDk})." else "Gerekli: medyacı olduğun için. Beklemeden \"İş / Boş vakit\" sorar.") to (if (isSleep(a.mode)) 1 else 0)
        else if (Gece.tarayici(pkg, a.mode)) out += ("Tarayıcı uyku saatinde kısa açılır: bir açılışta ${Gece.tarAdim} dk" + (if (Gece.tarToplam > 0) ", gecede ${Gece.tarToplam} dk." else ".")) to 1
        else if (Gece.oyalayan(pkg, a.mode)) out += "Gerekli ama oyalayan: uyku saatinde yalnız iş/ders için; bu gece ${Gece.medyaKalan(a.until)} / ${Gece.medyaDk} dk kaldı." to 1
        else if (Gece.sureli(pkg, a.mode) > 0) Gece.sureli(pkg, a.mode).let { g -> val n = Gece.gecen(ctx, g)
            out += ("Uyku saatinde kapanmaz: bu gece ${Gece.grupAdi(g)} $n dk oldu; ilk ${Gece.rahat} dk rahat, sonra " + (if (g == Gece.YZ) "her girişte uzayan bekleme" else "kısa bekleme") + ".") to (if (n >= Gece.rahat) 1 else 0) }
        else if (Smart.neededNow(pkg)) out += ("Gerekli işaretli" + if (k == Auto.NONE) "." else ", ama ${Auto.kindName(k).lowercase(tr)} sayıldığı için girerken \"Ne için açıyorsun?\" sorar.") to (if (k == Auto.NONE) 0 else 1)
        else if (runCatching { pkg in Smart.profile.needed }.getOrDefault(false)) out += "Gerekli işaretli, ama yalnız iş/ders saatinde; şu an o saat değil." to 1
        if (k == Auto.NONE && Auto.belirsiz(pkg)) out += "Kendini sosyal medya diye tanıtıyor, emin değilim: sen cevaplayana kadar yalnız bekletmeli. Kategori'den \"Diğer\" dersen serbest olur." to 1
        if (a.mode.id == Db.SILENCE_MODE && k != Auto.NONE) out += "Sessizlik/Sohbet: dikkat dağıtıcılar kapalı." to 2
        if (k != Auto.NONE || c.friction || pkg in a.mode.friction) {
            val yl = runCatching { YolBugun.openLocks(ctx) }.getOrDefault(emptyList())
            if (yl.isNotEmpty()) out += ("Ahiret Yolum kilidi: önce " + yl.joinToString { YolBugun.name(it.k) } + ".") to 2
        }
        val left = Goals.tutan(ctx).size
        if ((left > 0 || Db.featTaskGate) && (k != Auto.NONE || c.friction || pkg in a.mode.friction)) {
            out += (if (left > 0) "Görev kilidi: $left iş bitince açılır." else "Görev kilidi: bugünün işleri bitti.") to (if (left > 0) 2 else 0)
        }
        val own = c.limit; val plan = Smart.planLimit(pkg); val lim = effectiveLimit(own, plan) * Vicdan.kat
        if (lim > 0) {
            val used = if (Usage.granted(ctx)) Usage.todayMs(ctx, pkg) / 60_000 else 0
            val ext = Smart.extMin(pkg)
            val whose = listOfNotNull(if (own > 0) "senin $own dk" else null, if (plan > 0) "plan $plan dk" else null).joinToString(", ")
            out += "Günlük hak: $used / $lim dk ($whose)" + (if (ext > 0) " + $ext dk ek süre" else "") + "." to (if (used >= lim + ext) 1 else 0)
        } else out += "Günlük hak: yok." to 0
        if (k != Auto.NONE) {
            val kn = Auto.kindName(k).lowercase(tr)
            when (Db.catRule(k)) { 2 -> out += "Kategori ($kn): kapalı." to 2; 1 -> out += ("Kategori ($kn): bekletmeli." + if (c.cat >= 0) " Türünü elle seçmişsin." else "") to 1 }
            val cl = catLimit(k)
            if (cl > 0) {
                val used = Stats.catTodayMs(ctx, k) / 60_000
                out += "Kategori hakkı ($kn): $used / $cl dk." to (if (used >= cl + Smart.extMin("cat$k")) 1 else 0)
            }
        }
        if (c.friction) out += "Uygulama ayarı: her açılışta bekleme." to 1
        Db.sessionText(pkg)?.let { out.add(0, "Şu an açık: $it." to 0) }
        if (Db.workCap > 0) {
            val wl = Db.workCap - Stats.workUsedTotal(ctx) / 60_000
            if (k in 1..3) out += "İş/ders hakkı: bugün ${wl.coerceAtLeast(0)} dk kaldı (oturum açılırsa haktan düşmez)." to 0
        }
        return out
    }
}
