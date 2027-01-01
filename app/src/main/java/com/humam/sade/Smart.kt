package com.humam.sade

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Akıllı planlama: anket + kullanım verisi (uygulama × saat, açılış, kilit açma) + davranış
 * (engelden kaçış, gevşetme sebepleri) → değerlendirme → kendi modları ve takvimi olan tedavi planı.
 *
 * İlkeler:
 *  - Veri yoksa kısıt yalnızca kişinin kendi cevaplarından gelir (uyku, okul/iş); geri kalan ölçülür.
 *  - Engel ancak kanıtla gelir: o saatlerde zaten az kullanılıyorsa (kayma önlenir) ya da kademe ilerlediyse.
 *  - Çok kullanılan saatte önce bekleme + kendi ortalamasından kademeli inen hak.
 *  - Engel kaçışla aşılıyorsa (engellendi → Serbest'e geçti → aynı uygulamayı açtı) bekleme ile değiştirilir.
 *  - Her karar gerekçesiyle kişiye gösterilir.
 */
object Smart {

    // ================================================================ anket

    val ROLES = arrayOf("Öğrenciyim", "Çalışıyorum", "Hem okuyorum hem çalışıyorum", "İkisi de değil")
    val WINDOWS = arrayOf("Kahvaltıda", "Öğle arasında / molada", "Okul / iş dönüşü", "Akşamleyin")
    val AMOUNTS = intArrayOf(15, 30, 45, 60, 90, 120)
    val GOALS = arrayOf("Derslerime / işime odaklanmak", "Daha iyi uyumak", "İbadetlerime vakit", "Aileme ve arkadaşlarıma vakit", "Kendime vakit (okuma, spor…)", "Kafamın dağınıklığından kurtulmak")
    val TEMPOS = arrayOf("Yumuşak", "Dengeli", "Kararlı")
    val TEMPO_DESC = arrayOf(
        "Yavaş ama emin: önce bekleme ekranları, engeller sonra. Serbest moda geçiş 30 sn, günde 90 dk. Uykuda gecede bir kez 15 dk. WhatsApp gece de serbest: her açışta bir uyarı, süre yok.",
        "Önerilen: bekleme + kademeli haklar. Serbest moda geçiş 45 sn (tekrarında 90), günde 60 dk; kendi sözün hatırlatılır. Uykuda Serbest yok. WhatsApp gece de serbest: her açışta bir uyarı ve 10 sn, süre yok.",
        "Kendini bağla: sabah ve iş saatleri baştan kapalı, haklar hızlı iner. Serbest moda geçiş 60 → 120 → 240 sn, sebebini yazarsın, günde 30 dk. Uykuda Serbest ve Telegram gibi kanallı uygulamalar yok (yalnız 5 dk acil); WhatsApp 5 dk'da bir sorar (gecede 20 dk, 2 saatten sonra 5 dk). Planı gevşetmek 24 saat sonra, yeniden onayla. Ayda 2 acil durum hakkı."
    )

    class Profile(
        var role: Int = -1,
        var workDays: Int = 0x1F,
        var workStart: Int = 8 * 60 + 30,
        var workEnd: Int = 15 * 60 + 30,
        var wake: Int = 7 * 60,
        var sleep: Int = 23 * 60,
        var windows: Int = 0,          // bit: WINDOWS
        var socialMin: Int = 60,
        var goals: Int = 0,            // bit: GOALS
        var tempo: Int = 1,
        val needed: MutableSet<String> = HashSet()   // ders/iş/iletişim için gerekli
    ) {
        /** Gerekli ama yalnız iş/ders saatinde (YouTube derste gerekli, gece değil); needed'ın alt kümesi */
        val needWork: MutableSet<String> = HashSet()
        /** O blok türünde gerekli mi */
        fun neededIn(pkg: String, type: Int) = pkg in needed && (pkg !in needWork || !hasWork || type == T_WORK)

        /** İş/okul arasındaki molalar (başlangıç, bitiş dk); brSet: soru cevaplandı mı (eski profillerde false) */
        val breaks: MutableList<IntArray> = ArrayList()
        var brSet = false
        /** Serbest saatlerin kişiye göre saatleri: [başlangıç, bitiş] × 4; -1 varsayılan */
        val winT = IntArray(8) { -1 }
        /** Çalışma düzeni: 0 düzenli gündüz, 1 düzenli gece, 2 vardiyalı */
        var shift = 0
        /** Vardiyalar: [iş başı, iş sonu, yatış, kalkış] (en çok 3) */
        val shifts: MutableList<IntArray> = ArrayList()
        /** Oyun için günlük hedef (dk); -1: sorulmadı, varsayılan hedef */
        var gameMin = -1
        /** Sorularda seçilen açık günler [sosyal, video, oyun]; uygulanınca kategori ayarına yazılır ve profilden silinir */
        var days: IntArray? = null
        /** Yatışın haftada bir öne çekileceği hedef saat; -1: yok */
        var yatisHedef = -1
        /** Uygulanınca işlenir, profilde kalmaz: uykuya alışma (-1 dokunma, 0 hemen tam, 1 alışma) ve günün başlangıcı (null: dokunma) */
        var uykuSec = -1
        var gunBas: Int? = null

        fun copy(): Profile = Profile(role, workDays, workStart, workEnd, wake, sleep, windows, socialMin, goals, tempo).also {
            it.needed.addAll(needed); it.needWork.addAll(needWork); it.breaks.addAll(breaks.map { b -> b.copyOf() }); it.brSet = brSet; winT.copyInto(it.winT)
            it.shift = shift; it.shifts.addAll(shifts.map { s -> s.copyOf() })
            it.gameMin = gameMin; it.days = days?.copyOf(); it.yatisHedef = yatisHedef; it.uykuSec = uykuSec; it.gunBas = gunBas
        }

        /** Vardiyalıda o haftanın gününe düşen vardiyayla profil (önümüzdeki 7 gün; izin: o gün iş yok) */
        fun forDay(day: Int): Profile {
            if (shift != 2 || shifts.isEmpty()) return this
            val i = shiftOfWeekday(day)
            return copy().also { p ->
                p.breaks.clear(); p.brSet = true
                if (i < 0 || i >= shifts.size) p.workDays = p.workDays and (1 shl day).inv()
                else { val s = shifts[i]; p.workStart = s[0]; p.workEnd = s[1]; p.sleep = s[2]; p.wake = s[3]; p.workDays = p.workDays or (1 shl day) }
            }
        }

        /** i. serbest saatin aralıkları (o gün için) */
        fun windowRanges(i: Int, work: Boolean): List<IntArray> {
            fun t(def: IntArray) = if (winT[i * 2] >= 0 && winT[i * 2 + 1] >= 0) listOf(intArrayOf(winT[i * 2], winT[i * 2 + 1])) else listOf(def)
            return when (i) {
                0 -> t(intArrayOf(wake + 15, wake + 60))
                1 -> when {
                    work && breaks.isNotEmpty() -> breaks.map { it.copyOf() }
                    work && brSet -> emptyList()            // molam yok dedi: iş saatini delmez
                    else -> t(intArrayOf(12 * 60 + 15, 13 * 60 + 30))
                }
                2 -> if (winT[4] >= 0 && winT[5] >= 0) t(intArrayOf(0, 0)) else { val st = if (work) workEnd else 15 * 60 + 30; listOf(intArrayOf(st, st + 120)) }
                else -> t(intArrayOf(19 * 60 + 30, 21 * 60 + 30))
            }
        }
        val hasWork get() = role in 0..2
        fun workName() = when (role) { 0 -> "Okul"; 1 -> "İş"; 2 -> "Okul / iş"; else -> "" }
        fun toJson() = JSONObject().put("r", role).put("wd", workDays).put("ws", workStart).put("we", workEnd)
            .put("wk", wake).put("sl", sleep).put("w", windows).put("sm", socialMin).put("g", goals).put("t", tempo)
            .put("n", JSONArray(needed.toList())).put("nw", JSONArray(needWork.filter { it in needed }))
            .put("br", JSONArray().apply { breaks.forEach { put(JSONArray().put(it[0]).put(it[1])) } }).put("brs", brSet)
            .put("wt", JSONArray().apply { winT.forEach { put(it) } })
            .put("sh", shift).put("shs", JSONArray().apply { shifts.forEach { s -> put(JSONArray().apply { s.forEach { put(it) } }) } })
            .put("gm", gameMin).put("yh", yatisHedef).apply { if (uykuSec >= 0) put("ua", uykuSec); gunBas?.let { put("gb", it) }; days?.let { d -> put("cd", JSONArray().apply { d.forEach { put(it) } }) } }
        companion object {
            fun from(o: JSONObject) = Profile(o.optInt("r", -1), o.optInt("wd", 0x1F), o.optInt("ws", 510), o.optInt("we", 930),
                o.optInt("wk", 420), o.optInt("sl", 1380), o.optInt("w"), o.optInt("sm", 60), o.optInt("g"), o.optInt("t", 1)).apply {
                o.optJSONArray("n")?.let { a -> for (i in 0 until a.length()) needed += a.getString(i) }
                o.optJSONArray("nw")?.let { a -> for (i in 0 until a.length()) needWork += a.getString(i) }
                o.optJSONArray("br")?.let { a -> for (i in 0 until a.length()) a.optJSONArray(i)?.let { b -> breaks += intArrayOf(b.optInt(0), b.optInt(1)) } }
                brSet = o.optBoolean("brs")
                o.optJSONArray("wt")?.let { a -> for (i in 0 until minOf(8, a.length())) winT[i] = a.optInt(i, -1) }
                shift = o.optInt("sh")
                o.optJSONArray("shs")?.let { a -> for (i in 0 until a.length()) a.optJSONArray(i)?.let { b -> if (b.length() == 4) shifts += IntArray(4) { b.optInt(it) } } }
                gameMin = o.optInt("gm", -1); yatisHedef = o.optInt("yh", -1); uykuSec = o.optInt("ua", -1); if (o.has("gb")) gunBas = o.optInt("gb")
                o.optJSONArray("cd")?.let { a -> if (a.length() == 3) days = IntArray(3) { a.optInt(it, 127) } }
            }
        }
    }

    var profile: Profile
        get() = runCatching { Profile.from(JSONObject(Db.flagStr("smartProfile"))) }.getOrDefault(Profile())
        set(v) = Db.setFlagStr("smartProfile", v.toJson().toString())

    val hasProfile get() = Db.flagStr("smartProfile").isNotEmpty()

    // ================================================================ engel kayıtları (kaçış ölçümü için)

    /** Şu an iş/ders saatinde mi (molalar hariç) */
    fun workNow(): Boolean { val c = java.util.Calendar.getInstance()
        return runCatching { grid(effectiveProfile(), Policy.dayIndex(c))[c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)] == T_WORK }.getOrDefault(false) }
    /** Uygulama şu an gerekli mi: "yalnız iş/ders saatinde" işaretliler o saat dışında olağan kurala uyar */
    fun neededNow(pkg: String): Boolean = Medya.gerekli(pkg) || runCatching { val p = profile; pkg in p.needed && (pkg !in p.needWork || !p.hasWork || workNow()) }.getOrDefault(false)

    fun logBlock(pkg: String) {
        val a = runCatching { JSONArray(Db.flagStr("blockLog").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
        val now = System.currentTimeMillis()
        if (a.length() > 0) {
            val last = a.getJSONObject(a.length() - 1)
            if (last.optString("p") == pkg && now - last.optLong("t") < 60_000) return
        }
        a.put(JSONObject().put("p", pkg).put("t", now))
        val keep = JSONArray()
        for (i in maxOf(0, a.length() - 150) until a.length()) keep.put(a.get(i))
        Db.setFlagStr("blockLog", keep.toString())
    }

    class Escape(val pkg: String, val at: Long, val minutes: Int)

    /** Engellendikten sonraki 10 dk içinde daha serbest moda geçip aynı uygulamayı açtığı anlar. */
    fun escapes(ctx: Context, days: Int): List<Escape> {
        val blocks = runCatching { JSONArray(Db.flagStr("blockLog").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
        val bl = (0 until blocks.length()).map { blocks.getJSONObject(it) }.map { it.optString("p") to it.optLong("t") }
        val out = ArrayList<Escape>()
        for (l in Plan.loosens(days)) {
            val cand = bl.filter { (_, t) -> t <= l.start && l.start - t <= 10 * 60_000 }.map { it.first }.distinct()
            if (cand.isEmpty()) continue
            val after = Usage.range(ctx, l.start, l.start + 45 * 60_000)
            for (p in cand) {
                val ms = after.perApp[p] ?: 0L
                if (ms >= 60_000) out += Escape(p, l.start, (ms / 60_000).toInt())
            }
        }
        return out
    }

    // ================================================================ analiz

    class AppStat(val pkg: String, val avg: Int, val opens: Int, val session: Int, val peakFrom: Int, val peakTo: Int,
                  val peakShare: Int, val escapes: Int, val escapeMin: Int)

    class Finding(val title: String, val detail: String, val level: Int)   // level 0 iyi, 1 dikkat, 2 sorun

    class Analysis(
        val days: Int, val conf: Int, val totalAvg: Int, val opensAvg: Int, val unlocksAvg: Int,
        val peakHour: Int, val hourly: DoubleArray, val morning: Int, val night: Int, val atWork: Int,
        val escapes: List<Escape>, val apps: List<AppStat>, val findings: List<Finding>, val raw: List<Rhythm.DayData>
    ) {
        val confText get() = arrayOf("düşük", "orta", "yüksek")[conf]
    }

    internal fun inRange(m: Int, a: Int, b: Int) = if (a <= b) m in a until b else (m >= a || m < b)

    fun analyze(ctx: Context, p: Profile = profile): Analysis {
        runCatching { Rhythm.collect(ctx) }
        val all = Rhythm.days()
        val n = all.size
        val conf = when { n >= 28 -> 2; n >= 14 -> 1; else -> 0 }
        val inc = Plan.KINDS.toSet()
        val hourly = DoubleArray(24)
        val sum = HashMap<String, Int>()
        val opens = HashMap<String, Int>()
        val appHour = HashMap<String, DoubleArray>()
        var unlocks = 0; var opensDays = 0
        var morning = 0.0; var night = 0.0; var atWork = 0.0; var workDaysN = 0
        for (d in all) {
            if (d.opens.isNotEmpty() || d.unlocks > 0) opensDays++
            unlocks += d.unlocks
            val isWork = p.hasWork && ((p.workDays shr d.dayIndex) and 1) == 1
            if (isWork) workDaysN++
            for ((pkg, h) in d.apps) {
                if (Auto.kindOf(pkg) !in inc) continue
                sum[pkg] = (sum[pkg] ?: 0) + h.sum()
                val ah = appHour.getOrPut(pkg) { DoubleArray(24) }
                for (i in 0..23) {
                    hourly[i] += h[i].toDouble(); ah[i] += h[i].toDouble()
                    val mid = i * 60 + 30
                    if (inRange(mid, p.wake, p.wake + 60)) morning += h[i]
                    if (inRange(mid, p.sleep, p.wake)) night += h[i]
                    if (isWork && inRange(mid, p.workStart, p.workEnd) && p.breaks.none { b -> inRange(mid, b[0], b[1]) }) atWork += h[i]
                }
            }
            for ((pkg, c) in d.opens) opens[pkg] = (opens[pkg] ?: 0) + c
        }
        val nn = maxOf(1, n)
        for (i in 0..23) hourly[i] /= nn
        val esc = runCatching { escapes(ctx, 30) }.getOrDefault(emptyList())
        val apps = sum.keys.map { pkg ->
            val avg = sum[pkg]!! / nn
            val op = if (opensDays > 0) (opens[pkg] ?: 0) / opensDays else 0
            val ah = appHour[pkg]!!
            val tot = ah.sum().coerceAtLeast(1.0)
            var bs = 0; var bsum = -1.0
            for (s in 0..21) { val v = ah[s] + ah[s + 1] + ah[s + 2]; if (v > bsum) { bsum = v; bs = s } }
            val e = esc.filter { it.pkg == pkg }
            AppStat(pkg, avg, op, if (op > 0) avg / op else 0, bs, bs + 3, (bsum / tot * 100).toInt(), e.size, e.sumOf { it.minutes })
        }.filter { it.avg >= 3 }.sortedByDescending { it.avg }
        val total = apps.sumOf { it.avg }
        val opensAvg = apps.sumOf { it.opens }
        val peak = hourly.indices.maxByOrNull { hourly[it] } ?: 0
        val a = Analysis(n, conf, total, opensAvg, if (opensDays > 0) unlocks / opensDays else 0, peak, hourly,
            (morning / nn).roundToInt(), (night / nn).roundToInt(), if (workDaysN > 0) (atWork / workDaysN).roundToInt() else 0,
            esc, apps, emptyList(), all)
        return Analysis(a.days, a.conf, a.totalAvg, a.opensAvg, a.unlocksAvg, a.peakHour, a.hourly, a.morning, a.night,
            a.atWork, a.escapes, a.apps, findings(ctx, a, p), all)
    }

    fun dur(m: Int) = if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
    private fun name(ctx: Context, p: String) = Apps.labelOf(ctx, p)

    /** Son 7 günün davranış kayıtları: kısa video, iş/ders bahanesi, Ahiret Yolum kilidi */
    class Signals(val reels: Int, val reelsWork: Int, val reelsFocus: Int, val kicks: Int, val top: Pair<String, Int>?,
                  val workMin: Int, val ybOk: Int, val ybMiss: Int, val ybMan: Int) {
        val reelsOff get() = reelsWork + reelsFocus
    }

    fun signals(): Signals = Signals(Reels.sum("reels", 7), Reels.sum("reelsWork", 7), Reels.sum("reelsFocus", 7), Reels.sum("reelsKick", 7),
        Reels.topApp(7), Reels.sum("workmin", 7), Reels.sum("ybOk", 7), Reels.sum("ybMiss", 7), Reels.sum("ybMan", 7))

    private fun signalFindings(ctx: Context, p: Profile): List<Finding> {
        val s = signals()
        val f = ArrayList<Finding>()
        if (s.reels >= 70) f += Finding("Kısa video", "Son 7 günde ${s.reels} kısa video (günde ~${s.reels / 7})" +
            (s.top?.let { ". En çok: ${name(ctx, it.first)}" } ?: "") + ". Kısa videolar dikkat süresini kısaltır; her kaydırma küçük bir ödül, bırakmayı zorlaştırır.", if (s.reels >= 140) 2 else 1)
        if (s.reelsOff >= 15) f += Finding("Odakta kısa videoya kayma", "İş/ders oturumunda ya da odak saatinde ${s.reelsOff} kısa video" +
            (if (s.kicks > 0) ", ${s.kicks} kez uygulama kapatıldı" else "") + ". Uyarı eşiği sıkılaşıyor.", 2)
        s.top?.let { (pkg, n) -> if (pkg in p.needed && n >= 50) f += Finding("Gerekli ama kısa videoya kayıyor: ${name(ctx, pkg)}",
            "İş için gerekli dedin; bu hafta içinde $n kısa video izlendi. İş için açtığında bekleme ekranında \"iş/ders\" seç ki kısa videoya geçince uyarı gelsin.", 1) }
        if (s.workMin >= 600 && s.reelsWork >= 10) f += Finding("İş/ders bahanesi", "Bu hafta iş/ders oturumlarında ${dur(s.workMin)}; bunların içinde ${s.reelsWork} kısa video. \"İş/ders\" seçeneği bir kaçış kapısına dönüşüyor olabilir.", 2)
        if (s.ybMiss >= 3) f += Finding("Ahiret Yolum kilidi tutmuyor", "Son 7 günde ${s.ybMiss} kez kilitli iş gün bitmeden yapılmadı. Daha az iş ya da \"saate kadar\" kilit daha gerçekçi olabilir.", 1)
        else if (s.ybOk >= 5) f += Finding("Ahiret Yolum kilidi tuttu", "Bu hafta ${s.ybOk} kilitli işin tamamı sosyal medyadan önce yapıldı.", 0)
        // bekleme ekranının uygulama uygulama etkisi
        Apps.cache.map { it.pkg }.distinct().filter { Auto.kindOf(it) in Plan.KINDS }.map { it to Etki.of(it) }.filter { it.second.n >= 20 }.sortedByDescending { it.second.n }.take(6).let { l ->
            l.firstOrNull { Etki.useless(it.second) }?.let { (pkg, o) -> f += Finding("Bekleme burada durdurmuyor: ${name(ctx, pkg)}",
                "Son iki haftada ${o.n} kez bekleme ekranı geldi, yalnız ${o.cancel} kez vazgeçtin. Beklemeyi uzatmıyorum; günlük süre koymak daha çok işe yarar.", 1) }
            l.maxByOrNull { it.second.pct }?.takeIf { it.second.pct >= 40 }?.let { (pkg, o) -> f += Finding("Bekleme işe yarıyor: ${name(ctx, pkg)}",
                "Son iki haftada %${o.pct} oranında vazgeçtin. Kısa bekleme yetiyor, süreyi uzatmıyorum.", 0) }
        }
        Koc.bestNudge()?.let { (t, r) -> if (r >= 30) f += Finding("Seni en çok durduran söz", "\u201c$t\u201d · gösterildiğinde %$r oranında bıraktın. Bildirimler bu sözü daha sık seçiyor.", 0) }
        val tr = Db.flagInt("trig")
        TRIGGERS.indices.filter { tr and (1 shl it) != 0 }.take(2).forEach { i -> f += Finding("Seni çeken: ${TRIGGERS[i].first.lowercase(java.util.Locale("tr"))}", TRIGGER_TIP[i], 1) }
        if (Db.flagInt("bed") == 1) f += Finding("Telefon yatağın yanında", "Gece kaydırmasının en kolay çaresi telefonu yatak odası dışında şarj etmek. Alarm için ucuz bir çalar saat yeter.", 1)
        if (Db.flagInt("morn") == 1) f += Finding("Sabah ilk iş telefon", "Güne ekranla başlamak bütün günün dikkatini dağıtır. Sabah namazından sonraki ilk yarım saati telefonsuz geçirmeyi dene.", 1)
        val bt = Reels.sum("blockTry", 7); val ac = Reels.sum("acil", 7); val ea = Reels.sum("earn", 7)
        if (bt >= 20) f += Finding("Engele çarpma", "Bu hafta engel ekranına $bt kez geldin. Kapalı saatlerde el alışkanlıkla uzanıyor; o saatlerde telefonu uzağa koymak işe yarar.", 1)
        if (ac >= 5) f += Finding("Acil izin sık", "Bu hafta $ac kez \"acil işim var\" dedin. Gerçekten acilse plan saatlerini birlikte gözden geçirelim.", 2)
        if (ea > 0) f += Finding("Hakkını hayırla kazandın", "Bu hafta $ea kez zikir ya da Kur'an karşılığında izin aldın. Allah kabul etsin.", 0)
        val pl = periodLog()
        if (pl.size >= 2) f += Finding("Sık dönem", "Son 30 günde ${pl.size} dönem açıldı (${pl.joinToString { it.second }}). Dönem istisnadır; sık açılınca plan kendi kurallarını kaybeder.", 2)
        else if (pl.isNotEmpty() && Reels.sum("period", 7) > 0) f += Finding("Bu hafta dönem açıldı", "${pl.last().second}. Bitince plan normal saatlerine döner.", 0)
        // akıllı oturum: gerekli uygulamalarda yoklama cevapları ve tarayıcı
        Oturum.weekly().let { o ->
            val dv = o.optInt("devam"); val bt = o.optInt("bitir"); val su = o.optInt("sure"); val wk = o.optInt("web")
            if (dv + bt + su >= 5) {
                if (dv >= 2 * maxOf(1, bt)) f += Finding("Gerekli uygulamada sürükleniyorsun", "Bu hafta yoklamada $dv kez \"devam\", $bt kez \"bitir\" dedin" +
                    (if (su > 0) ", $su kez cevap vermedin" else "") + ". İş genelde sandığından kısa sürüyor; ilk yoklama kendiliğinden öne alındı.", 2)
                else f += Finding("Gerekli uygulamayı işin kadar kullandın", "Bu hafta yoklamada $bt kez \"bitir\" dedin. Akıllı oturum tutuyor.", 0)
            }
            val lr = Reels.sum("ltReel", 7)
            if (lr >= 3) f += Finding("Gerekli uygulamada kısa videoya", "Bu hafta $lr kez niyetle açtığın gerekli uygulamada kısa videoya kaydın ve kapatıldın. Açtığın videoyu izleyip çıkmak alışkanlık olunca bu sayı düşer.", 1)
            if (wk >= 3) f += Finding("Tarayıcıdan kaçış", "Bu hafta $wk kez tarayıcıdan dikkat dağıtıcı bir siteye girip kapatıldın. Uygulama kapalıyken site de kapalı sayılır.", 1)
        }
        BugunPlan.recurring().take(2).forEach { (day, seg, op) -> f += Finding("Tekrar eden değişiklik: $day", "Son haftalarda ${day.lowercase(java.util.Locale("tr"))} günleri \"$seg\" dilimini $op. Hep böyleyse Soruları yeniden yanıtla; plan bu saatlerle kurulsun (yarından geçerli).", 1) }
        Reels.sum("planLoose", 7).let { if (it >= 3) f += Finding("Bugünlük gevşetme sık", "Bu hafta $it kez günün planını gevşettin. Gerçekten günlerin değiştiyse saatleri kalıcı güncelleyelim; değilse plan anlamını yitirir.", 2) }
        if (s.ybMan >= 4) f += Finding("Elle tamamlama sık", "Bu hafta ${s.ybMan} kez \"başka yerde yaptım\" dedin. Doğruysa sorun yok; değilse kilit anlamını yitirir.", 1)
        return f
    }

    /** Odakta uyarıdan sonra kaç kısa videoda kapanacağı: kayma arttıkça sıkılaşır */
    private fun reelsAfterFor(s: Signals, prev: Int): Int = when {
        s.reelsOff >= 30 || s.kicks >= 10 -> 2
        s.reelsOff >= 15 -> 3
        s.reelsOff <= 3 -> minOf(5, prev + 1)
        else -> prev
    }

    private fun findings(ctx: Context, a: Analysis, p: Profile): List<Finding> {
        val f = ArrayList<Finding>()
        runCatching { f += signalFindings(ctx, p) }
        if (a.days < 5) {
            f += Finding("Yeterli veri yok", "Telefonda yalnızca ${a.days} günlük kayıt bulundu. Bu plan senin cevaplarına göre kuruldu; kullandıkça analiz edilip her hafta isabetlenecek.", 1)
            return f
        }
        val lvl = when { a.totalAvg >= 180 -> 2; a.totalAvg >= 60 -> 1; else -> 0 }
        f += Finding(
            when (lvl) { 2 -> "Yüksek kullanım"; 1 -> "Orta düzey kullanım"; else -> "Kontrollü kullanım" },
            "Sosyal medya, video, oyun ve yapay zekâda günde ortalama ${dur(a.totalAvg)}. Hedefin ${dur(p.socialMin)}." +
                if (lvl == 0) " Zaten iyi durumdasın; plan bunu korumaya yönelik." else "", lvl)
        if (a.opensAvg >= 40) {
            val ses = if (a.opensAvg > 0) a.totalAvg.toDouble() / a.opensAvg else 0.0
            f += Finding("Kontrol dürtüsü", "Bu uygulamaları günde ~${a.opensAvg} kez açıyorsun" +
                (if (ses < 3) ", oturumlar kısa (ort. ${"%.1f".format(ses)} dk). Boşlukta ya da sıkılınca telefona uzanma alışkanlığı: bekleme ekranı en çok burada işe yarar." else "."), 2)
        }
        a.apps.filter { it.session >= 12 && it.avg >= 20 }.take(2).forEach {
            f += Finding("Takılma: ${name(ctx, it.pkg)}", "Her açışta ortalama ${it.session} dk kalıyorsun (günde ${dur(it.avg)}). Burada süre hakkı ve oturum sonu hatırlatması önemli.", 2)
        }
        a.apps.firstOrNull { it.peakShare >= 45 && it.avg >= 20 }?.let {
            f += Finding("Yoğun saat: ${name(ctx, it.pkg)}", "Kullanımının %${it.peakShare}'i ${hh(it.peakFrom * 60)}–${hh(it.peakTo * 60)} arasında. Alışkanlık bu saate bağlı.", 1)
        }
        if (a.morning >= 10) f += Finding("Güne telefonla başlamak", "Uyandıktan sonraki ilk saatte ortalama ${a.morning} dk. Günün ilk saati dikkatin en taze olduğu zaman.", 2)
        if (a.night >= 15) f += Finding("Gece kullanımı", "Yatma saatinden (${hh(p.sleep)}) sonra ortalama ${a.night} dk. Uykuyu doğrudan etkiler.", 2)
        if (p.hasWork && a.atWork >= 20) f += Finding("${p.workName()} saatinde", "${p.workName()} saatlerinde günde ortalama ${a.atWork} dk.", 2)
        if (a.escapes.isNotEmpty()) {
            val top = a.escapes.groupBy { it.pkg }.maxByOrNull { it.value.size }!!
            f += Finding("Kaçış", "Son 30 günde ${a.escapes.size} kez bir engelden sonra daha serbest moda geçip aynı uygulamayı açtın (toplam ${dur(a.escapes.sumOf { it.minutes })}). En çok: ${name(ctx, top.key)}. Engel burada tutmuyor; önce bekleme ile başlanacak.", 2)
        }
        a.apps.filter { it.pkg in p.needed && it.avg >= 120 && Auto.kindOf(it.pkg) == Auto.NONE }.forEach {
            f += Finding("Gerekli ama çok: ${name(ctx, it.pkg)}", "Gerekli olarak işaretledin ve kısıt konmadı; yine de günde ${dur(it.avg)}. İş/ders dışı kullanımı bekleme ekranında \"iş/ders\" seçmeden aç ki ayrışsın.", 1)
        }
        if (f.none { it.level == 2 }) f += Finding("Güçlü yanın", "Belirgin bir sorun örüntüsü yok. Plan düzenini korumaya odaklanacak.", 0)
        return f
    }

    fun hh(m: Int) = if (m == 1440) "24:00" else PrayerTimes.hhmm(((m % 1440) + 1440) % 1440)

    // ================================================================ tedavi planı

    const val T_OTHER = 0; const val T_MORNING = 1; const val T_BED = 2; const val T_WORK = 3; const val T_SOCIAL = 4; const val T_SLEEP = 5
    fun typeName(t: Int, p: Profile) = when (t) {
        T_MORNING -> "Güne başlangıç"; T_BED -> "Yatmadan önce"; T_WORK -> p.workName().ifEmpty { "Odak" }
        T_SOCIAL -> "Senin saatin"; T_SLEEP -> "Uyku"; else -> "Gün içi"
    }

    /** Günün dakika haritası: her dakikanın blok türü.
     *  Sıra önemlidir: serbest saatler (pencereler) iş saatini, yatmadan önceki saati ve uyanıştan sonraki ilk 15 dk'yı delemez;
     *  molalar iş saatinden sayılmaz; uyku en son ve her şeyin üstünde. */
    fun grid(p0: Profile, day: Int): IntArray {
        val p = p0.forDay(day)
        val g = IntArray(1440) { T_OTHER }
        fun norm(x: Int) = ((x % 1440) + 1440) % 1440
        fun each(a: Int, b: Int, f: (Int) -> Unit) { var m = norm(a); val e = norm(b); var guard = 0; while (m != e && guard++ < 1440) { f(m); m = (m + 1) % 1440 } }
        fun paint(a: Int, b: Int, t: Int) = each(a, b) { g[it] = t }
        paint(p.wake, p.wake + 60, T_MORNING)
        paint(p.sleep - 60, p.sleep, T_BED)
        val work = p.hasWork && ((p.workDays shr day) and 1) == 1
        if (work) { paint(p.workStart, p.workEnd, T_WORK); for (b in p.breaks) paint(b[0], b[1], T_OTHER) }
        val wakeGuard = BooleanArray(1440).also { arr -> each(p.wake, p.wake + 15) { arr[it] = true } }
        for (i in 0..3) if (p.windows and (1 shl i) != 0) {
            // eski profiller (mola sorusu yokken) öğle arasını iş saatinin içine koyabiliyordu: onlarda aynen kalır
            val overWork = i == 1 && !p.brSet
            for (r in p.windowRanges(i, work)) each(r[0], r[1]) { m ->
                if (g[m] == T_BED || wakeGuard[m] || (g[m] == T_WORK && !overWork)) return@each
                g[m] = T_SOCIAL
            }
        }
        // uyku: yatmadan kalkışa
        paint(p.sleep, p.wake, T_SLEEP)
        return g
    }

    /** Uyku süresi (dk) */
    fun sleepLen(p: Profile) = ((p.wake - p.sleep) % 1440 + 1440) % 1440

    /** Seçilen pencerenin kırpılan kısmı var mı (iş, yatmadan önce, uyanış, uyku): dakika */
    fun clipped(p: Profile, i: Int): Int {
        val day = (0..6).firstOrNull { p.hasWork && (p.workDays shr it) and 1 == 1 } ?: 5
        val g = grid(p, day); var n = 0
        val work = p.hasWork && (p.workDays shr day) and 1 == 1
        for (r in p.windowRanges(i, work)) { var m = ((r[0] % 1440) + 1440) % 1440; val e = ((r[1] % 1440) + 1440) % 1440; var guard = 0
            while (m != e && guard++ < 1440) { if (g[m] != T_SOCIAL) n++; m = (m + 1) % 1440 } }
        return n
    }

    /** Plan modunun kapsadığı blok türleri (mod id → türler) */
    fun modeTypes(plan: JSONObject? = current): Map<Int, List<Int>> {
        val out = HashMap<Int, List<Int>>()
        val modes = plan?.optJSONArray("modes") ?: return out
        for (i in 0 until modes.length()) modes.getJSONObject(i).let { o ->
            val ts = o.optJSONArray("types") ?: return@let
            out[o.getInt("id")] = (0 until ts.length()).map { ts.getInt(it) }
        }
        return out
    }

    /** Bir saatin adı: modun birleşik adı yerine o saatin gerçek türü ("Yatmadan önce", "Gün içi"…) */
    fun nameAt(cal: java.util.Calendar, minute: Int, modeId: Int, types: Map<Int, List<Int>> = modeTypes()): String? {
        val p = effectiveProfile()
        val gt = runCatching { grid(p, Policy.dayIndex(cal))[((minute % 1440) + 1440) % 1440] }.getOrNull() ?: return null
        if (modeId < 0 || modeId == 0) return if (gt == T_SOCIAL) "Senin saatin" else if (gt == T_OTHER) "Gün içi · serbest" else null
        val ts = types[modeId] ?: return null
        return typeName(if (gt in ts) gt else ts.first(), p)
    }

    class Rule(val pkg: String, val type: Int, val r: Int, val why: String)

    var stage: Int
        get() = Db.flagInt("smartStage").coerceIn(0, 3)
        set(v) = Db.setFlagInt("smartStage", v.coerceIn(0, 3))

    /** Uygulamanın, o blok türüne düşen saatlerdeki günlük ortalaması */
    private fun minutesIn(a: Analysis, p: Profile, pkg: String, type: Int): Double {
        if (a.raw.isEmpty()) return 0.0
        var s = 0.0
        val grids = (0..6).map { grid(p, it) }
        for (d in a.raw) { val h = d.apps[pkg] ?: continue; val g = grids[d.dayIndex]; for (i in 0..23) if (g[i * 60 + 30] == type) s += h[i] }
        return s / a.raw.size
    }

    private fun rule(a: Analysis, p: Profile, st: AppStat?, pkg: String, type: Int, stg: Int, ctx: Context): Rule {
        val noData = a.days < 5
        val esc = st?.escapes ?: 0
        if (p.neededIn(pkg, type)) {
            // gerekli ama dikkat dağıtıcı (YouTube, Instagram…): işe yarar ama en çok da oyalar.
            // Serbest saat dışında her açılışta bekleme; "iş/ders" seçilirse süre günlük haktan düşmez.
            val k = Auto.kindOf(pkg)
            if (k == Auto.SOCIAL || k == Auto.VIDEO || k == Auto.GAME) return when (type) {
                T_SOCIAL -> Rule(pkg, type, 0, "gerekli; serbest saatte günlük hak geçerli")
                else -> Rule(pkg, type, 1, "gerekli ama dikkat dağıtıcı: bekleme; iş/ders seçersen haktan düşmez")
            }
            return if (type == T_SLEEP) Rule(pkg, type, 1, "gerekli; uykuda yalnızca bekleme")
                else Rule(pkg, type, 0, "gerekli olarak işaretledin")
        }
        // hiç ya da çok az kullanılan (günde 3 dk altı): kapatmanın bedeli yok, kaçış yeri olmasın
        if (!noData && (st == null || st.avg < 3)) return when (type) {
            T_SOCIAL -> Rule(pkg, type, 0, "kendi seçtiğin kullanım saati")
            T_SLEEP -> Rule(pkg, type, 2, "uyku saati")
            else -> Rule(pkg, type, 2, "kullanmıyorsun; başka uygulama kapanınca buraya kaçılmasın")
        }
        fun soft(r: Int, why: String): Rule =
            if (r == 2 && esc >= 3 && type != T_SLEEP) Rule(pkg, type, 1, "engeli ${esc} kez kaçışla aştın; önce bekleme") else Rule(pkg, type, r, why)
        return when (type) {
            T_SLEEP -> Rule(pkg, type, 2, "uyku saati")
            T_WORK -> if (noData || stg == 0) soft(1, "${p.workName().lowercase()} saati: her açılışta bekleme")
                      else soft(2, "${p.workName().lowercase()} saati")
            T_MORNING -> if (stg >= 1) soft(2, "güne telefonla başlamamak") else Rule(pkg, type, 1, "güne başlarken bekleme")
            T_BED -> if (stg >= 2) soft(2, "uykuya hazırlık") else Rule(pkg, type, 1, "yatmadan önce bekleme")
            T_SOCIAL -> Rule(pkg, type, 0, "kendi seçtiğin kullanım saati (günlük hak geçerli)")
            else -> {
                if (noData) return Rule(pkg, type, 0, "veri yok: ölçülüyor")
                val m = minutesIn(a, p, pkg, type)
                when {
                    m >= 15 -> Rule(pkg, type, 1, "bu saatlerde günde ${m.roundToInt()} dk: bekleme")
                    m < 3 && stg >= 1 -> soft(2, "bu saatlerde zaten kullanmıyorsun; kullanım buraya kaymasın")
                    stg >= 3 -> soft(2, "kademe ilerledi")
                    else -> Rule(pkg, type, if (m >= 5 || stg >= 2) 1 else 0, if (m >= 5 || stg >= 2) "bu saatlerde günde ${m.roundToInt()} dk: bekleme" else "az kullanılıyor: serbest")
                }
            }
        }
    }

    /** Planı üretir (JSON). prev: bir önceki plan (fark için). */
    fun build(ctx: Context, a: Analysis, p: Profile, prev: JSONObject?, stg: Int = stage): JSONObject {
        val out = JSONObject().put("at", System.currentTimeMillis()).put("stage", stg).put("days", a.days).put("conf", a.conf)
        out.put("m", JSONObject().put("total", a.totalAvg).put("opens", a.opensAvg).put("unlocks", a.unlocksAvg)
            .put("peak", a.peakHour).put("morning", a.morning).put("night", a.night).put("work", a.atWork)
            .put("esc", a.escapes.size).put("escMin", a.escapes.sumOf { it.minutes }).put("apps", a.apps.size)
            .put("hourly", JSONArray(a.hourly.map { it.roundToInt() })))
        val fj = JSONArray()
        a.findings.forEach { fj.put(JSONObject().put("t", it.title).put("d", it.detail).put("l", it.level)) }
        out.put("findings", fj)
        val top = JSONArray()
        a.apps.take(8).forEach { top.put(JSONObject().put("p", it.pkg).put("avg", it.avg).put("o", it.opens).put("s", it.session)
            .put("pf", it.peakFrom).put("pt", it.peakTo).put("ps", it.peakShare).put("e", it.escapes)) }
        out.put("top", top)
        // kapsanan uygulamalar: verisi olanlar + veri yoksa kurulu dikkat dağıtıcılar
        val stats = a.apps.associateBy { it.pkg }
        val pkgs = LinkedHashSet<String>()
        a.apps.forEach { pkgs += it.pkg }
        // kullanılmayanlar da plana girer: biri kapanınca kullanım onlara kaymasın
        Apps.cache.filter { Auto.kindOf(it.pkg) in Plan.KINDS && !it.work }.forEach { pkgs += it.pkg }
        // blok türü → kural vektörü
        val present = (0..6).flatMap { d -> grid(p, d).toSet() }.toSet()
        val typeRules = HashMap<Int, List<Rule>>()
        for (t in present) typeRules[t] = pkgs.map { rule(a, p, stats[it], it, t, stg, ctx) }
        fun flags(t: Int) = when (t) { T_SLEEP -> "mdg"; T_WORK -> "m"; else -> "" }
        fun sig(t: Int) = typeRules[t]!!.joinToString(",") { "${it.pkg}=${it.r}" } + "|" + flags(t)
        val order = intArrayOf(T_SLEEP, T_WORK, T_MORNING, T_BED, T_OTHER, T_SOCIAL)
        val groups = LinkedHashMap<String, MutableList<Int>>()
        for (t in order) if (t in present) groups.getOrPut(sig(t)) { ArrayList() } += t
        val modes = JSONArray()
        val typeMode = HashMap<Int, Int>()
        var id = 90
        for ((_, ts) in groups) {
            val rules = typeRules[ts[0]]!!
            val fl = flags(ts[0])
            val free = rules.all { it.r == 0 } && fl.isEmpty()
            if (free) { ts.forEach { typeMode[it] = -1 }; continue }
            val mid = id++
            ts.forEach { typeMode[it] = mid }
            val rj = JSONArray()
            for (t in ts) for (r in typeRules[t]!!) if (t == ts[0]) rj.put(JSONObject().put("p", r.pkg).put("r", r.r).put("w", r.why))
            modes.put(JSONObject().put("id", mid).put("name", ts.joinToString(" · ") { typeName(it, p) })
                .put("types", JSONArray(ts.toList())).put("mute", 'm' in fl).put("dnd", 'd' in fl).put("gray", 'g' in fl).put("rules", rj))
        }
        out.put("modes", modes)
        // takvim: gün gün blokları sıkıştır, aynı günleri birleştir
        val dayRuns = (0..6).map { d ->
            val g = grid(p, d); val runs = ArrayList<IntArray>()
            var s = 0
            for (m in 1..1440) if (m == 1440 || g[m] != g[s]) { val mode = typeMode[g[s]] ?: -1; if (mode >= 0) runs += intArrayOf(s, m, mode); s = m }
            runs
        }
        val slots = JSONArray()
        val done = BooleanArray(7)
        for (d in 0..6) {
            if (done[d]) continue
            var mask = 1 shl d
            val key = dayRuns[d].joinToString(";") { it.joinToString(",") }
            for (e in d + 1..6) if (!done[e] && dayRuns[e].joinToString(";") { it.joinToString(",") } == key) { mask = mask or (1 shl e); done[e] = true }
            done[d] = true
            for (r in dayRuns[d]) slots.put(JSONObject().put("d", mask).put("s", r[0]).put("e", r[1]).put("m", r[2]))
        }
        out.put("slots", slots)
        // saat şeridi için: gün başına 24 saatlik mod
        val strip = JSONArray()
        for (d in 0..6) { val g = grid(p, d); strip.put(JSONArray((0..23).map { typeMode[g[it * 60 + 30]] ?: -1 })) }
        out.put("strip", strip)
        // günlük haklar
        val pct = doubleArrayOf(0.10, 0.15, 0.25)[p.tempo.coerceIn(0, 2)]
        val prevLim = HashMap<String, Int>()
        prev?.optJSONArray("apps")?.let { arr -> for (i in 0 until arr.length()) arr.getJSONObject(i).let { prevLim[it.getString("p")] = it.optInt("to") } }
        val kindAvg = HashMap<Int, Int>()
        a.apps.forEach { kindAvg[Auto.kindOf(it.pkg)] = (kindAvg[Auto.kindOf(it.pkg)] ?: 0) + it.avg }
        val week7 = a.raw.filter { it.ago <= 7 }
        val appsJ = JSONArray()
        for (st in a.apps) {
            val k = Auto.kindOf(st.pkg)
            // gerekli iletişim uygulamalarına hak konmaz; gerekli ama dikkat dağıtıcı olanlara konur (iş/ders oturumu haktan düşmez)
            if (st.avg < 15 || (st.pkg in p.needed && k != Auto.SOCIAL && k != Auto.VIDEO && k != Auto.GAME)) continue
            val tgt = if (k == Auto.SOCIAL || k == Auto.VIDEO) p.socialMin else if (k == Auto.GAME && p.gameMin > 0) p.gameMin else Plan.target(k)
            val floor = max(Plan.MIN_FLOOR, r5(tgt * st.avg.toDouble() / maxOf(1, kindAvg[k] ?: 1)))
            val c = prevLim[st.pkg] ?: 0
            // iş/ders oturumu haktan düşmez: haftanın değerlendirmesi de yalnız boş vakti sayar
            val fa = if (a.raw.isEmpty()) st.avg else a.raw.sumOf { it.free(st.pkg) } / a.raw.size
            val ok = week7.count { it.free(st.pkg) <= (if (c > 0) c else fa) }
            val (to, v) = when {
                c <= 0 -> if (fa <= floor) floor to "hedefte" else max(floor, r5(fa * (1 - pct))) to "ilk adım"
                ok >= 5 -> max(floor, c - max(5, r5(c * pct))).let { it to if (it == c) "hedefte" else "bir adım ileri" }
                ok >= 3 -> c to "aynı hakla tekrar"
                else -> min(max(c, fa), c + max(5, r5(c * pct / 2))) to "bir adım geri"
            }
            appsJ.put(JSONObject().put("p", st.pkg).put("from", c).put("to", to).put("v", v).put("avg", st.avg).put("ok", ok))
        }
        out.put("apps", appsJ)
        out.put("reelsAfter", reelsAfterFor(signals(), prev?.optInt("reelsAfter", 5) ?: 5))
        out.put("diff", diff(ctx, prev, out, p))
        return out
    }

    private fun r5(x: Double): Int = max(5, (x / 5.0).roundToInt() * 5)

    private fun ruleMap(plan: JSONObject?): Map<String, Int> {
        val m = HashMap<String, Int>()
        val modes = plan?.optJSONArray("modes") ?: return m
        for (i in 0 until modes.length()) {
            val o = modes.getJSONObject(i); val nm = o.getString("name"); val rs = o.getJSONArray("rules")
            for (j in 0 until rs.length()) rs.getJSONObject(j).let { m["${it.getString("p")}@$nm"] = it.getInt("r") }
        }
        return m
    }

    private fun diff(ctx: Context, prev: JSONObject?, cur: JSONObject, p: Profile): JSONArray {
        val out = JSONArray()
        if (prev == null) return out
        val ps = prev.optInt("stage"); val cs = cur.optInt("stage")
        if (cs > ps) out.put("Kademe $ps → $cs: geçen hafta iyi gitti, kısıtlar bir adım ilerledi.")
        if (cs < ps) out.put("Kademe $ps → $cs: geçen hafta zorlandın, bir adım geri çekildik. Bu başarısızlık değil, ayar.")
        val a = ruleMap(prev); val b = ruleMap(cur)
        val word = arrayOf("serbest", "bekleme", "kapalı")
        var n = 0
        for ((k, v) in b) {
            val old = a[k] ?: continue
            if (old != v && n < 8) { val (pkg, mode) = k.split("@", limit = 2); out.put("${Apps.labelOf(ctx, pkg)} · $mode: ${word[old]} → ${word[v]}"); n++ }
        }
        val pa = cur.optJSONArray("apps") ?: JSONArray()
        for (i in 0 until pa.length()) pa.getJSONObject(i).let { o ->
            if (o.optInt("from") > 0 && o.optInt("from") != o.optInt("to"))
                out.put("${Apps.labelOf(ctx, o.getString("p"))} hakkı ${o.optInt("from")} → ${o.optInt("to")} dk (${o.optInt("ok")}/7 gün tuttu)")
        }
        // kısa video eşiği ve haftanın davranış kayıtları
        val ra = prev.optInt("reelsAfter", 5); val rb = cur.optInt("reelsAfter", 5)
        if (ra != rb) out.put("Kısa video: odakta uyarıdan sonra $ra → $rb videoda uygulama kapanır.")
        val s = signals()
        if (s.reels > 0) out.put("Bu hafta ${s.reels} kısa video" + (if (s.reelsOff > 0) ", ${s.reelsOff} tanesi odakta/iş sırasında" else "") + ".")
        if (s.ybOk + s.ybMiss > 0) out.put("Ahiret Yolum kilidi: ${s.ybOk} tuttu, ${s.ybMiss} kaçtı.")
        // ek süreler (hak dolunca / plan engelinde)
        val ext = Plan.loosens(7).filter { it.from == "Hak/engel" }
        if (ext.isNotEmpty()) {
            val top = ext.groupBy { it.to }.maxByOrNull { it.value.size }!!
            val hard = ext.count { Plan.counts(it.reason) }
            out.put("Bu hafta ${ext.size} kez ek süre aldın (en çok ${top.key}, ${top.value.size} kez)" +
                (if (hard > 0) "; $hard tanesi boş vakit için." else "; hepsi iş, ders ya da iletişim için."))
        }
        if (out.length() == 0) out.put("Değişiklik yok: aynı planla bir hafta daha.")
        return out
    }

    /** Geçen haftanın başarısına göre kademe. */
    fun nextStage(a: Analysis, prev: JSONObject?): Int {
        val cur = stage
        if (prev == null) return cur
        val apps = prev.optJSONArray("apps") ?: JSONArray()
        val week7 = a.raw.filter { it.ago <= 7 }
        if (week7.isEmpty()) return cur
        var ok = 0; var all = 0
        for (i in 0 until apps.length()) apps.getJSONObject(i).let { o ->
            val lim = o.optInt("to"); if (lim <= 0) return@let
            all += week7.size; ok += week7.count { it.free(o.getString("p")) <= lim }
        }
        // ölçülecek hak yoksa başarı kanıtı da yok: plan kendiliğinden sıkılaşmaz
        if (all == 0) return cur
        val ratio = ok.toDouble() / all
        val esc = a.escapes.count { System.currentTimeMillis() - it.at < 7 * 86_400_000L }
        // odakta kısa videoya kayma sürüyorsa kademe ilerlemez
        val s = runCatching { signals() }.getOrNull()
        // gece (kişinin uyku diliminde) günde 20 dk ve üstü dikkat dağıtıcı: kademe ilerlemez
        val ep = effectiveProfile()
        var nightMin = 0
        for (d in week7) for ((pkg, h) in d.apps) if (Auto.kindOf(pkg) in Plan.KINDS) for (i in 0..23) if (inRange(i * 60 + 30, ep.sleep, ep.wake)) nightMin += h[i]
        val nightAvg = nightMin / week7.size
        val held = (s != null && (s.kicks >= 10 || s.reelsOff >= 30)) || nightAvg >= 20
        return when { ratio >= 0.7 && esc <= 1 && !held -> cur + 1; ratio < 0.4 || esc >= 4 -> cur - 1; else -> cur }.coerceIn(0, 3)
    }

    // ================================================================ uygulama

    /** Plan var mı: metni çözmeden (sık sorulan yerler için) */
    val planVar: Boolean get() = Db.flagStr("smartPlan").isNotEmpty()
    val current: JSONObject? get() = Db.flagStr("smartPlan").takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
    val pendingPlan: JSONObject? get() = Db.flagStr("smartPending").takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun setPending(p: JSONObject?) = Db.setFlagStr("smartPending", p?.toString() ?: "")

    fun isPlanMode(id: Int) = id in 90..99

    private var knownRaw: String? = null
    private var knownSet: Set<String> = emptySet()
    /** Plan bu uygulamayı biliyor mu (plan kurulduktan sonra yüklenenler bilmez) */
    fun known(pkg: String): Boolean {
        val raw = Db.flagStr("planKnown")
        if (raw.isEmpty()) return true
        if (raw != knownRaw) { knownRaw = raw; knownSet = runCatching { JSONArray(raw).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrDefault(emptySet()) }
        return pkg in knownSet
    }

    private var limCacheRaw: String? = null
    private var limCache: Map<String, Int> = emptyMap()
    /** Planın bu uygulama için koyduğu günlük hak (0 = yok) */
    fun planLimit(pkg: String): Int {
        val raw = Db.flagStr("planLimits")
        if (raw != limCacheRaw) {
            limCacheRaw = raw
            limCache = runCatching { JSONObject(raw).let { o -> o.keys().asSequence().associateWith { o.optInt(it) } } }.getOrDefault(emptyMap())
        }
        return limCache[pkg] ?: 0
    }

    /** Eski sürümler planın hakkını uygulamanın kendi limitine yazıyordu: bir kez geri al. */
    private fun migrateOwned(plan: JSONObject?) {
        val owned = runCatching { JSONArray(Db.flagStr("smartOwned").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
        if (owned.length() == 0) return
        val prev = HashMap<String, Int>()
        current?.optJSONArray("apps")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { prev[it.getString("p")] = it.optInt("to") } }
        for (i in 0 until owned.length()) owned.getString(i).let { pk ->
            // yalnızca hâlâ planın yazdığı değerse sıfırla (kullanıcı sonradan değiştirdiyse dokunma)
            if (Db.cfg(pk).limit == (prev[pk] ?: -1)) Db.edit(pk) { it.limit = 0 }
        }
        Db.setFlagStr("smartOwned", "[]")
    }

    // ================================================================ acil ek süre (hak dolunca / plan engelinde)

    private fun extObj(): JSONObject {
        val o = runCatching { JSONObject(Db.flagStr("ext")) }.getOrDefault(JSONObject())
        return if (o.optString("d") == Db.today()) o else JSONObject().put("d", Db.today())
    }
    fun extMin(key: String): Int = extObj().optJSONObject(key)?.optInt("m") ?: 0
    fun extCount(key: String): Int = extObj().optJSONObject(key)?.optInt("n") ?: 0
    fun extUntil(key: String): Long = extObj().optJSONObject(key)?.optLong("u") ?: 0L
    fun addExt(key: String, minutes: Int) {
        val o = extObj()
        val e = o.optJSONObject(key) ?: JSONObject()
        e.put("m", e.optInt("m") + minutes).put("n", e.optInt("n") + 1).put("u", System.currentTimeMillis() + minutes * 60_000L)
        o.put(key, e)
        Db.setFlagStr("ext", o.toString())
        Db.logAdd("extmin", minutes)
    }
    /** Bugün toplam kaç kez ek süre alındı */
    fun extTotal(): Int { val o = extObj(); return o.keys().asSequence().filter { it != "d" }.sumOf { o.optJSONObject(it)?.optInt("n") ?: 0 } }

    fun aiApps(): List<String> = Apps.cache.filter { Auto.reportKind(it.pkg) == Auto.AI && !it.work }.map { it.pkg }.distinct()

    /** Planı uygular: eski takvim bir kez saklanır, takvim ve plan modları tamamen planınkiyle değişir. */
    fun apply(ctx: Context, plan: JSONObject, p: Profile, newWeek: Boolean = true) {
        Db.setFlagInt("reelsAfter", plan.optInt("reelsAfter", 5))
        if (Policy.elTakvim && Db.flagStr("smartBackup").isEmpty()) {   // yalnız velinin takvimi saklanır
            val sch = JSONArray(); Db.schedule.forEach { sch.put(it.toJson()) }
            Db.setFlagStr("smartBackup", JSONObject().put("schedule", sch).toString())
        }
        // bugünlük düzenleme eski mod numaralarını tutar; yeni planda aynı numara başka bir dilim olabilir: türüne göre çevir
        val ovCal = java.util.Calendar.getInstance()
        val ov = BugunPlan.override(ovCal)
        val oldTypes = modeTypes(current)
        Db.modes.removeAll { isPlanMode(it.id) }
        val modes = plan.getJSONArray("modes")
        if (ov != null) {
            val newTypeMode = HashMap<Int, Int>()
            for ((id, ts) in modeTypes(plan)) ts.forEach { newTypeMode[it] = id }
            val map = oldTypes.mapValues { (_, ts) -> ts.firstNotNullOfOrNull { newTypeMode[it] } ?: -1 }
            BugunPlan.saveRaw(BugunPlan.translate(ov, map), ovCal)
        }
        for (i in 0 until modes.length()) {
            val o = modes.getJSONObject(i)
            val m = Mode(o.getInt("id"), o.getString("name")).apply {
                mute = o.optBoolean("mute"); dnd = o.optBoolean("dnd"); gray = o.optBoolean("gray")
                val rs = o.getJSONArray("rules")
                for (j in 0 until rs.length()) rs.getJSONObject(j).let { when (it.getInt("r")) { 2 -> block += it.getString("p"); 1 -> friction += it.getString("p") } }
            }
            Db.modes += m
        }
        Db.schedule.clear()
        val slots = plan.getJSONArray("slots")
        for (i in 0 until slots.length()) slots.getJSONObject(i).let { Db.schedule += Slot(it.getInt("d"), it.getInt("s"), it.getInt("e"), it.getInt("m")) }
        Db.saveModes(); Db.saveSchedule()
        // planın tanıdığı uygulamalar (sonradan kurulanlar bekletilir)
        val known = JSONArray()
        for (i in 0 until modes.length()) modes.getJSONObject(i).getJSONArray("rules").let { rs -> for (j in 0 until rs.length()) known.put(rs.getJSONObject(j).getString("p")) }
        Db.setFlagStr("planKnown", known.toString())
        // kategori kuralları: modlar ve uygulama hakları yönetir
        for (k in Plan.KINDS) { Db.setCatRule(k, 0); Db.setCatLimit(k, 0) }
        migrateOwned(plan)
        // planın hakları kullanıcının kendi limitlerinden ayrı tutulur; etkin hak ikisinin küçüğüdür
        val apps = plan.optJSONArray("apps") ?: JSONArray()
        val lim = JSONObject()
        for (i in 0 until apps.length()) apps.getJSONObject(i).let { o -> lim.put(o.getString("p"), o.optInt("to")) }
        Db.setFlagStr("planLimits", lim.toString())
        stage = plan.optInt("stage")
        Db.setFlagStr("smartPlan", plan.toString())
        setPending(null)
        Plan.level = p.tempo
        Plan.phase = 2
        if (newWeek) { Plan.week = Plan.week + 1; Plan.since = System.currentTimeMillis() }
        Db.setFlagStr("planProp", "")
        FocusService.poke()
    }

    /** Planı durdurur: sosyal medya, video ve oyun 10 sn bekletir. Yalnız velinin takvimi geri gelir. */
    fun stop() {
        Db.modes.removeAll { isPlanMode(it.id) }
        val b = runCatching { JSONObject(Db.flagStr("smartBackup")) }.getOrNull()
        Db.schedule.clear()
        if (Policy.elTakvim) b?.optJSONArray("schedule")?.let { a -> for (i in 0 until a.length()) Db.schedule += Slot.from(a.getJSONObject(i)) }
        Db.saveModes(); Db.saveSchedule()
        migrateOwned(null)
        Db.setFlagStr("planLimits", "")
        Db.setFlagStr("smartBackup", "")
        Db.setFlagStr("smartPlan", "")
        setPending(null)
        Plan.phase = 0
        Plan.week = 0
        FocusService.poke()
    }

    // ================================================================ dönem (Ramazan, tatil, sınav)

    val PERIODS = arrayOf("Ramazan", "Tatil", "Sınav dönemi")

    class Period(val name: String, val wake: Int, val sleep: Int, val workOff: Boolean, val end: Long)

    val period: Period? get() = runCatching {
        val o = JSONObject(Db.flagStr("smartPeriod"))
        Period(o.getString("n"), o.getInt("wk"), o.getInt("sl"), o.optBoolean("wo"), o.getLong("end"))
    }.getOrNull()?.takeIf { it.end > System.currentTimeMillis() }

    /** Dönem varsa onun saatleriyle profil */
    fun effectiveProfile(): Profile {
        val p = profile
        val d = period ?: return p
        return p.copy().also { it.role = if (d.workOff) 3 else p.role; it.wake = d.wake; it.sleep = d.sleep; if (d.workOff) it.shift = 0 }
    }

    /** Planı mevcut kademeyle yeniden kurar (hafta sayacı değişmez). Ağır: arka planda çağır. */
    /** Gün sorusu kategorilerin sırası (Profile.days) */
    val DAY_CATS = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME)

    /** Sorularda seçilen günleri kategori ayarına yaz; profilde tutma (Ayarlar'daki değişikliği sonra ezmesin) */
    /** Eski uyku saatlerinden yeni planda uyku olmaktan çıkan dakika: geç yatmak, erken kalkmak ya da kaydırmak gevşetmedir */
    fun uykuAcilan(old: Profile, nw: Profile): Int {
        fun f(s0: Int, w0: Int, s1: Int, w1: Int): Int {
            fun ic(m: Int, s: Int, w: Int) = if (s <= w) m in s until w else m >= s || m < w
            return (0 until 1440).count { ic(it, s0 % 1440, w0 % 1440) && !ic(it, s1 % 1440, w1 % 1440) }
        }
        if (old.shift == 2 && nw.shift == 2 && old.shifts.size == nw.shifts.size)
            return old.shifts.indices.sumOf { val a = old.shifts[it]; val b = nw.shifts[it]; f(a[2], a[3], b[2], b[3]) }
        return f(old.sleep, old.wake, nw.sleep, nw.wake)
    }

    fun applyDays(p: Profile) {
        if (p.uykuSec >= 0) Uyku.ayarla(p.uykuSec == 1, p.tempo)
        p.gunBas?.let { if (it != Db.dayStart) Db.dayStart = it }
        if (p.yatisHedef >= 0 && Db.flagStr("yatisAt").isEmpty()) Db.setFlagStr("yatisAt", "${System.currentTimeMillis()}") else if (p.yatisHedef < 0) Db.setFlagStr("yatisAt", "")
        if (p.uykuSec >= 0 || p.gunBas != null) { p.uykuSec = -1; p.gunBas = null; profile = profile.also { it.uykuSec = -1; it.gunBas = null } }
        val d = p.days ?: return
        DAY_CATS.forEachIndexed { i, k -> if (d[i] != Db.catDays(k) || Db.catDaysPending(k) != null) Db.setCatDays(k, d[i]); Veli.setAsked(k) }
        p.days = null
        profile = profile.also { it.days = null }
    }

    /** Günlük süre hedefe hangi haftalarda iner: [build]'deki adımın aynısı, tutturulan haftalar varsayılarak */
    fun yolu(simdi: Int, hedef: Int, tempo: Int): List<Int> {
        val pct = doubleArrayOf(0.10, 0.15, 0.25)[tempo.coerceIn(0, 2)]; val l = ArrayList<Int>(); if (simdi <= hedef) return l
        var c = max(hedef, r5(simdi * (1 - pct))); l += c
        while (c > hedef && l.size < 60) { c = max(hedef, c - max(5, r5(c * pct))); l += c }
        return l
    }

    fun rebuild(ctx: Context) {
        val p = effectiveProfile()
        val a = analyze(ctx, p)
        val pl = build(ctx, a, p, current, stage)
        apply(ctx, pl, profile, newWeek = false)
    }

    // ================================================================ vardiya takvimi

    private val dfmt = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
    fun dateKey(offset: Int): String { val c = java.util.Calendar.getInstance(); c.add(java.util.Calendar.DAY_OF_MONTH, offset); return synchronized(dfmt) { dfmt.format(c.time) } }
    private fun shiftCal(): JSONObject = runCatching { JSONObject(Db.flagStr("shiftCal")) }.getOrDefault(JSONObject())
    /** Elle girilmiş vardiya (yoksa null). -1: izin */
    fun shiftSet(offset: Int): Int? = shiftCal().let { o -> val k = dateKey(offset); if (o.has(k)) o.optInt(k) else null }
    /** O günün vardiyası: elle girilmişse o; değilse önceki haftaların aynı günü; o da yoksa 1. vardiya */
    fun shiftOn(offset: Int): Int {
        shiftSet(offset)?.let { return it }
        for (w in 1..4) shiftSet(offset - 7 * w)?.let { return it }
        return 0
    }
    fun setShift(offset: Int, idx: Int) {
        val o = shiftCal(); o.put(dateKey(offset), idx)
        val cut = dateKey(-35); val keys = o.keys().asSequence().toList()
        for (k in keys) if (k < cut) o.remove(k)
        Db.setFlagStr("shiftCal", o.toString()); Db.logInc("shiftEdit")
    }
    /** Haftanın günü → önümüzdeki 7 günde o güne düşen vardiya */
    fun shiftOfWeekday(day: Int): Int {
        for (off in 0..6) { val c = java.util.Calendar.getInstance(); c.add(java.util.Calendar.DAY_OF_MONTH, off); if (Policy.dayIndex(c) == day) return shiftOn(off) }
        return 0
    }
    /** Vardiya takvimi değiştiyse (ya da gün döndüyse) planı yeniden kur. Ağır: arka planda. */
    fun shiftTick(ctx: Context) {
        val p = profile
        if (p.shift != 2 || current == null) return
        val sig = (0..6).joinToString(",") { shiftOfWeekday(it).toString() } + "|" + p.shifts.joinToString(";") { it.joinToString(",") }
        if (sig == Db.flagStr("shiftSig")) return
        Db.setFlagStr("shiftSig", sig)
        rebuild(ctx)
    }

    /** Son 30 günde açılan dönemler (zaman damgası, ad): sınav dönemi kaçış kapısına dönüşmesin */
    fun periodLog(): List<Pair<Long, String>> = Db.flagStr("periodLog").split(';').mapNotNull { e ->
        val p = e.split('|'); p.getOrNull(0)?.toLongOrNull()?.let { it to p.getOrElse(1) { "" } } }
        .filter { System.currentTimeMillis() - it.first < 30 * 86_400_000L }

    /** Bugünün planı sade bir dille: [başlangıç dk, bitiş dk, mod adı, ne oluyor] */
    class Seg(val from: Int, val to: Int, val name: String, val what: String, val now: Boolean)

    /** İlk hafta cevabına göre kademe: 0 sıkı → bir geri, 2 gevşek → bir ileri, 1 → ölçümün önerdiği */
    fun stageFor(nasil: Int, cur: Int, proposed: Int) = when (nasil) { 0 -> minOf(proposed, cur - 1); 2 -> maxOf(proposed, cur + 1); else -> proposed }.coerceIn(0, 3)

    /** Henüz başlamamış planın yarını: kalkıştan uykuya, saat saat ne olacak */
    fun tomorrow(plan: JSONObject, p: Profile, uyku: Int = Uyku.adim): List<Seg> {
        val cal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, 1) }
        val day = Policy.dayIndex(cal); val g = grid(p, day); val dp = p.forDay(day)
        val modes = plan.optJSONArray("modes") ?: return emptyList(); val byType = HashMap<Int, Mode>()
        for (i in 0 until modes.length()) { val o = modes.getJSONObject(i)
            val m = Mode(o.getInt("id"), o.getString("name")).apply { mute = o.optBoolean("mute"); dnd = o.optBoolean("dnd")
                o.getJSONArray("rules").let { rs -> for (j in 0 until rs.length()) rs.getJSONObject(j).let { when (it.getInt("r")) { 2 -> block += it.getString("p"); 1 -> friction += it.getString("p") } } } }
            o.getJSONArray("types").let { ts -> for (j in 0 until ts.length()) byType[ts.getInt(j)] = m } }
        val out = ArrayList<Seg>(); var s = 0
        for (k in 1..1440) if (k == 1440 || g[(dp.wake + k) % 1440] != g[(dp.wake + s) % 1440]) {
            val t = g[(dp.wake + s) % 1440]; out += Seg((dp.wake + s) % 1440, (dp.wake + k) % 1440, typeName(t, p), byType[t]?.let { describe(it, uyku) } ?: "serbest", false); s = k }
        return out
    }

    fun todayPlan(): List<Seg> {
        val start = Gun.startMs(); val now = System.currentTimeMillis()
        val types = modeTypes()
        val out = ArrayList<Seg>()
        var segFrom = 0; var cur: Mode? = null; var curName = ""
        fun minOf(t: Long) = java.util.Calendar.getInstance().apply { timeInMillis = t }.let { it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE) }
        fun close(toStep: Int) {
            val m = cur ?: return
            val inNow = now >= start + segFrom * 15 * 60_000L && now < start + toStep * 15 * 60_000L
            out += Seg(minOf(start + segFrom * 15 * 60_000L), minOf(start + toStep * 15 * 60_000L), curName, describe(m), inNow)
        }
        for (i in 0..96) {
            // geçici seçim (elle mod, sessizlik) yalnızca şimdiki ana aittir; diğer saatler takvime göre
            val t = start + i * 15 * 60_000L
            val inNow = now >= t && now < t + 15 * 60_000L
            val act = if (i < 96) runCatching { if (inNow) Policy.current(now) else Policy.scheduled(t) }.getOrNull() else null
            val m = act?.mode
            // ad: modun birleşik adı ("Güne başlangıç · Gün içi") yerine o saatin türü
            val name = if (m == null) "" else if (act.manual || (m.id != 0 && !isPlanMode(m.id))) m.name else {
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = t }
                runCatching { nameAt(cal, cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE), m.id, types) }.getOrNull() ?: m.name
            }
            if (i == 96 || m == null || cur == null || m.id != cur!!.id || name != curName) {
                if (cur != null) close(i)
                cur = m; segFrom = i; curName = name
            }
        }
        // son dilim gün sınırında kesilmesin (gün 03:00'te başlıyorsa uyku "23:00–03:00" değil gerçek kalkışa kadar görünsün)
        out.lastOrNull()?.let { last ->
            val lastId = runCatching { Policy.scheduled(start + 95 * 15 * 60_000L).mode.id }.getOrNull() ?: return@let
            var k = 96
            while (k < 96 + 48 && runCatching { Policy.scheduled(start + k * 15 * 60_000L).mode.id }.getOrNull() == lastId) k++
            if (k > 96) out[out.size - 1] = Seg(last.from, minOf(start + k * 15 * 60_000L), last.name, last.what, last.now)
        }
        return out
    }

    /** Bir modun dikkat dağıtıcılara etkisi: "sosyal medya kapalı · video bekletmeli" */
    fun describe(m: Mode, uyku: Int = Uyku.adim): String {
        val alisma = m.dnd && isPlanMode(m.id) && uyku == 1
        val parts = ArrayList<String>()
        for (k in listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME)) {
            val apps = Apps.cache.map { it.pkg }.distinct().filter { Auto.kindOf(it) == k }
            if (apps.isEmpty()) continue
            val b = if (alisma) 0 else apps.count { it in m.block }; val fr = apps.count { it in m.friction || (alisma && it in m.block) }
            // planın uyku dışı engeli acil ek süreyle açılabilir: "kapalı" yanıltmasın
            val st = when { b * 2 > apps.size -> if (isPlanMode(m.id) && !m.dnd) "kapalı (acil ek süre var)" else "kapalı"; (b + fr) * 2 > apps.size -> "bekletmeli"; else -> "serbest" }
            parts += "${Auto.kindName(k).lowercase(java.util.Locale("tr"))} $st"
        }
        if (m.dnd && isPlanMode(m.id) && uyku == 2) parts += "gecede bir kez 15 dk"
        if (m.dnd || m.mute) parts += "bildirimler susar"
        return parts.joinToString(" · ").ifEmpty { "kısıt yok" }
    }

    /** Telefonu açtıran sebepler (kişinin kendi beyanı) ve her birine göre tavsiye */
    val TRIGGERS = listOf(
        "Can sıkıntısı" to "boş kalınca elim gidiyor",
        "Yorgunluk, kaçış" to "dinlenmek ya da bir şeyden kaçmak için",
        "Yalnızlık" to "biriyle bağ kurmak için",
        "Bildirim gelince" to "bir bildirim beni içeri çekiyor",
        "Alışkanlık" to "farkında olmadan açıyorum",
        "İş ve ders" to "gerçekten iş için, sonra takılıyorum")
    private val TRIGGER_TIP = listOf(
        "Can sıkıntısı için hazır bir yedek belirle: bir sayfa Kur'an, kısa bir yürüyüş, bir kitap. Bekleme ekranında \"Boş vakit\" seçince önce bunlar önerilir.",
        "Yorgunken açılan ekran dinlendirmez; 10 dakika göz kapamak ya da abdest tazelemek daha çok dinlendirir.",
        "Yalnız hissettiğinde ekran yerine bir kardeşini ara. Ahiret Yolum'daki hal hatır listesi tam bunun için.",
        "Seni bildirimler çekiyorsa, öncelikli olmayanları bekletmek yeterli: Ayarlar › Bildirimler.",
        "Farkında olmadan açıyorsan bekleme ekranı tam sana göre: her açılışta bir an durdurur. Dikkat dağıtıcıları ana ekrandan kaldırmak da işe yarar.",
        "İş için açıp takılıyorsan bekleme ekranında \"iş/ders\" seç: kısa videoya geçince uyarır, sürerse kapatır.")

    /** Kişinin kendi cümlesi: "Bunu neden istiyorum?" (bildirimlerde ve engel ekranında hatırlatılır) */
    fun myWhy(): String = Db.flagStr("myWhy").trim()

    fun startPeriod(ctx: Context, name: String, wake: Int, sleep: Int, workOff: Boolean, days: Int) {
        Db.setFlagStr("periodLog", (periodLog().map { "${it.first}|${it.second}" } + "${System.currentTimeMillis()}|$name").joinToString(";"))
        Db.logInc("period")
        Db.setFlagStr("smartPeriod", JSONObject().put("n", name).put("wk", wake).put("sl", sleep).put("wo", workOff)
            .put("end", System.currentTimeMillis() + days * 86_400_000L).toString())
        rebuild(ctx)
    }

    fun endPeriod(ctx: Context) { Db.setFlagStr("smartPeriod", ""); rebuild(ctx) }

    /** Dönem süresi dolduysa normal plana döner. */
    fun periodTick(ctx: Context) {
        val raw = Db.flagStr("smartPeriod")
        if (raw.isEmpty() || period != null || current == null) return
        endPeriod(ctx)
    }

    /** Hafta dolunca arka planda yeni planı hazırlar. */
    fun weeklyIfDue(ctx: Context) {
        if (Vicdan.acik) return          // plan beklemede: kuralsız haftaya göre kademe değişmesin
        Vicdan.bittiAt().let { if (it > Plan.since && Plan.since > 0) Plan.since = it }   // ölçüm molanın bitişinden başlar
        if (Plan.phase != 2 || current == null) return
        // onaylanmamış haftalık kontrol eskimesin: üç günde bir güncel kullanımla yeniden hazırlanır
        pendingPlan?.let { if (System.currentTimeMillis() - it.optLong("at") < 3 * 86_400_000L) return }
        if (System.currentTimeMillis() - Plan.since < 7 * 86_400_000L) return
        val p = effectiveProfile()
        val a = analyze(ctx, p)
        val prev = current
        setPending(build(ctx, a, p, prev, nextStage(a, prev)).put("weekly", true))
    }
}
