package com.humam.sade

import android.content.Context
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Kademeli plan: kullanımı ölçer, mevcut halin biraz ilerisinden başlar, her hafta duruma göre
 * bir adım sıkılaştırır, aynı hedefle tekrar dener ya da bir adım geri çekilir.
 *
 * Dayanak (özet): ani ve tam bırakma yerine azaltma daha kalıcı sonuç verir; dışarıdan dayatılan
 * katı sınırlara uyum düşüktür; kişinin kendi onayladığı hedef ve "eğer … o zaman" planları işe yarar;
 * tek bir kayma "her şey bitti" diye yorumlanmamalıdır. Bu yüzden: öneri hep kullanıcıya sorulur,
 * adımlar küçüktür, başarısız hafta "tekrar deneyelim" olur, üst üste zorlanınca geri çekilir.
 *
 * Plan yalnızca sosyal medya, video, oyun ve yapay zekâ için çalışır; Dava Yolum plana girmez.
 */
object Plan {
    val LEVELS = arrayOf("Yumuşak", "Dengeli", "Kararlı")
    val LEVEL_DESC = arrayOf(
        "Haftada ~%10 azaltır. Yoğun saatlerde bekleme ekranı; kategori geneli serbest.",
        "Haftada ~%15 azaltır. Yoğun saatlerde bekleme, 2. haftadan az kullanılanlar o saatlerde kapalı.",
        "Haftada ~%25 azaltır. Az kullanılanlar yoğun saatlerde kapalı, gün boyu bekleme, gece sınırı baştan."
    )
    private val PCT = doubleArrayOf(0.10, 0.15, 0.25)

    /** Planlanan kategoriler */
    val KINDS = intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI)
    const val MIN_FLOOR = 10          // hiçbir hak bunun altına inmez (dk)
    const val OBS_DAYS = 7

    // ---------------------------------------------------------------- durum

    /** 0 kapalı, 1 gözlem, 2 çalışıyor */
    var phase: Int
        get() = Db.flagInt("planPhase")
        set(v) = Db.setFlagInt("planPhase", v)
    var level: Int
        get() = Db.flagInt("planLevel").coerceIn(0, 2)
        set(v) = Db.setFlagInt("planLevel", v)
    var week: Int
        get() = Db.flagInt("planWeek")
        set(v) = Db.setFlagInt("planWeek", v)
    /** Bu dönemin başladığı an */
    var since: Long
        get() = Db.flagStr("planSince").toLongOrNull() ?: 0L
        set(v) = Db.setFlagStr("planSince", v.toString())

    fun target(k: Int): Int = Db.flagInt("planT$k").let { if (it <= 0) defaultTarget(k) else it }
    fun setTarget(k: Int, v: Int) = Db.setFlagInt("planT$k", v.coerceIn(MIN_FLOOR, 600))
    fun defaultTarget(k: Int) = when (k) { Auto.GAME -> 20; Auto.AI -> 45; else -> 30 }
    /** Kategori plana dahil mi (yapay zekâ varsayılan olarak yalnızca ölçülür) */
    fun included(k: Int): Boolean = Db.flag("planInc$k", k != Auto.AI)
    fun setIncluded(k: Int, v: Boolean) = Db.setFlag("planInc$k", v)
    /** Üst üste "tekrar" sayısı */
    private fun repeats(k: Int) = Db.flagInt("planRep$k")
    private fun setRepeats(k: Int, v: Int) = Db.setFlagInt("planRep$k", v)

    /** Gece sınırı: hedef ve şu anki (dakika, gün içinde; 0 = yok) */
    var nightTarget: Int
        get() = Db.flagInt("planNightT").let { if (it <= 0) 23 * 60 else it }
        set(v) = Db.setFlagInt("planNightT", v)
    var nightNow: Int
        get() = Db.flagInt("planNight")
        set(v) = Db.setFlagInt("planNight", v)
    fun nightIncluded() = Db.flag("planNightInc", true)

    val active: Boolean get() = phase > 0

    // ---------------------------------------------------------------- ölçüm

    private fun dayRange(offset: Int): Pair<Long, Long> {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, -offset)
        }
        val s = c.timeInMillis
        c.add(Calendar.DAY_OF_MONTH, 1)
        return s to c.timeInMillis
    }

    class Day(val byKind: Map<Int, Int>, val night: Int, val any: Boolean)

    /** Geçmiş bir günün kategori dakikaları ve gece (23:00–04:00) dakikası. offset 1 = dün */
    fun day(ctx: Context, offset: Int): Day {
        val (s, e) = dayRange(offset)
        val t = Usage.range(ctx, s, e)
        val m = HashMap<Int, Int>()
        for ((p, ms) in t.perApp) {
            val k = Auto.kindOf(p)
            if (k != Auto.NONE) m[k] = (m[k] ?: 0) + (ms / 60_000).toInt()
        }
        val night = ((t.hours[23] + t.hours[0] + t.hours[1] + t.hours[2] + t.hours[3]) / 60_000).toInt()
        return Day(m, night, t.total > 5 * 60_000L)
    }

    /** Son n günden verisi olanlar (dün geriye) */
    fun history(ctx: Context, n: Int): List<Day> = (1..n).map { day(ctx, it) }.filter { it.any }

    /** Uygulamanın yeni kurulduğu telefonda geçmiş veri var mı (en az 5 gün) */
    fun hasHistory(ctx: Context): Boolean = Usage.granted(ctx) && history(ctx, 7).size >= 5

    private fun avg(days: List<Day>, k: Int): Int = if (days.isEmpty()) 0 else days.sumOf { it.byKind[k] ?: 0 } / days.size

    // ---------------------------------------------------------------- başlatma

    /**
     * Planı başlatır. Geçmiş veri varsa ilk öneri hemen hazırlanır; yoksa 7 günlük gözlem başlar
     * (gözlemde bütün kategoriler serbest, yalnızca ölçülür).
     */
    fun start(ctx: Context, lvl: Int) {
        runCatching { Rhythm.collect(ctx) }
        level = lvl
        week = 0
        for (k in KINDS) setRepeats(k, 0)
        since = System.currentTimeMillis()
        clearProposal()
        if (hasHistory(ctx)) {
            phase = 2
            makeProposal(ctx, first = true)
        } else {
            phase = 1
            for (k in KINDS) { Db.setCatRule(k, 0); Db.setCatLimit(k, 0) }
            FocusService.poke()
        }
    }

    fun stop() {
        phase = 0
        clearProposal()
        removePlanSchedule()
        FocusService.poke()
    }

    fun observationLeft(): Int {
        val d = ((System.currentTimeMillis() - since) / 86_400_000L).toInt()
        return (OBS_DAYS - d).coerceAtLeast(0)
    }

    /** Ana ekran açılınca çağrılır: dönem dolduysa öneri hazırlar. */
    fun tick(ctx: Context) {
        val app = ctx.applicationContext
        Thread {
            runCatching { Rhythm.collect(app) }
            runCatching { Smart.weeklyIfDue(app) }
        }.start()
    }

    // ---------------------------------------------------------------- öneri

    class Line(val kind: Int, val from: Int, val to: Int, val verdict: String, val note: String)

    private fun r5(x: Double): Int = (x / 5.0).roundToInt() * 5

    /** Dönemin gevşetme sayısı (mod gevşetme, hak artırma). */
    private fun loosenCount(ctx: Context): Int {
        var n = 0
        for (i in 0 until 7) {
            val key = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                .format(java.util.Date(System.currentTimeMillis() - i * 86_400_000L))
            n += Db.logDay(key).optInt("loosen")
        }
        return n
    }

    private fun makeProposal(ctx: Context, first: Boolean) {
        val days = history(ctx, 7)
        val pct = PCT[level]
        val loosen = loosenCount(ctx)
        val out = JSONObject()
        out.put("first", first).put("loosen", loosen).put("days", days.size)
        val lines = org.json.JSONArray()
        for (k in KINDS) {
            val avgMin = avg(days, k)
            val tgt = target(k)
            val cur = Db.catLimit(k)
            if (!included(k)) {
                if (avgMin > 0) lines.put(JSONObject().put("k", k).put("from", cur).put("to", cur)
                    .put("v", "ölç").put("n", "Ortalama $avgMin dk/gün · plana dahil değil"))
                continue
            }
            if (first || cur <= 0) {
                if (avgMin <= tgt) {
                    // zaten hedefin altında: hedefi koru
                    lines.put(JSONObject().put("k", k).put("from", cur).put("to", tgt).put("v", "hedefte")
                        .put("n", "Ortalama $avgMin dk/gün; hedefin ($tgt dk) zaten altında"))
                } else {
                    val start = max(tgt, r5(avgMin * (1 - pct)))
                    lines.put(JSONObject().put("k", k).put("from", cur).put("to", start).put("v", "başla")
                        .put("n", "Ortalama $avgMin dk/gün → ilk adım $start dk (hedef $tgt dk)"))
                }
                continue
            }
            val okDays = days.count { (it.byKind[k] ?: 0) <= cur }
            val step = max(5, r5(cur * pct))
            val (to, v, n) = when {
                okDays >= 5 && loosen <= 2 -> {
                    setRepeats(k, 0)
                    val t = max(tgt, cur - step)
                    Triple(t, if (t == cur) "hedefte" else "ilerle", "$okDays/7 gün hakkın içinde kaldın")
                }
                okDays >= 3 && repeats(k) < 2 -> {
                    setRepeats(k, repeats(k) + 1)
                    Triple(cur, "tekrar", "$okDays/7 gün tuttu; aynı hedefle bir hafta daha deneyelim")
                }
                else -> {
                    setRepeats(k, 0)
                    val back = min(max(cur, avgMin), cur + max(5, r5(step / 2.0)))
                    Triple(back, "geri", "$okDays/7 gün tuttu" + (if (loosen > 2) ", $loosen kez gevşetildi" else "") +
                        "; tutturulabilir bir adıma dönelim")
                }
            }
            lines.put(JSONObject().put("k", k).put("from", cur).put("to", to).put("v", v).put("n", "$n · ortalama $avgMin dk"))
        }
        // gece sınırı: gece kullanımı varsa Uyku başlangıcını kademeli öne çek
        if (nightIncluded()) {
            val night = if (days.isEmpty()) 0 else days.sumOf { it.night } / days.size
            val cur = nightNow
            val tgt = nightTarget
            val next = when {
                cur == 0 && night >= 15 -> max(tgt, 24 * 60 - 30)       // ilk adım 23:30
                cur == 0 -> 0
                night <= 10 && cur > tgt -> max(tgt, cur - 30)        // iyi gitti: 30 dk öne
                else -> cur
            }
            if (next != cur || cur > 0) out.put("night", JSONObject().put("from", cur).put("to", next).put("min", night))
        }
        analyze(out, first)
        out.put("lines", lines)
        out.put("at", System.currentTimeMillis())
        Db.setFlagStr("planProp", out.toString())
    }

    /** Hafta dolmadan yalnızca saat/uygulama analizini yeniler (kategori hakları ve hafta sayacı değişmez). */
    fun reanalyze(ctx: Context) {
        runCatching { Rhythm.collect(ctx, force = true) }
        val out = JSONObject().put("ronly", true).put("first", false).put("lines", org.json.JSONArray())
        analyze(out, first = planApps().length() == 0)
        out.put("at", System.currentTimeMillis())
        Db.setFlagStr("planProp", out.toString())
    }

    fun pending(): JSONObject? = Smart.pendingPlan
    fun legacyPending(): JSONObject? = Db.flagStr("planProp").takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
    private fun clearProposal() = Db.setFlagStr("planProp", "")

    fun lines(p: JSONObject): List<Line> {
        val a = p.optJSONArray("lines") ?: return emptyList()
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Line(o.getInt("k"), o.optInt("from"), o.optInt("to"), o.optString("v"), o.optString("n"))
        }
    }

    /** Öneri hak artırıyorsa (gevşetme) PIN/onay gerekir. */
    fun loosens(p: JSONObject): Boolean = lines(p).any { it.from > 0 && it.to > it.from } ||
        appLines(p).any { it.from > 0 && it.to > it.from } ||
        p.optJSONObject("night")?.let { it.optInt("to") > it.optInt("from") && it.optInt("from") > 0 } == true

    /** Öneriyi uygular ve yeni haftayı başlatır. */
    fun accept(ctx: Context) {
        val p = pending() ?: return
        for (l in lines(p)) {
            if (l.verdict == "ölç") continue
            Db.setCatLimit(l.kind, l.to)
            // seviyeye göre bekleme ekranı: Yumuşak yok, Dengeli 2. haftadan, Kararlı baştan
            val friction = when (level) { 0 -> false; 1 -> week >= 1; else -> true }
            Db.setCatRule(l.kind, if (friction) 1 else 0)
        }
        p.optJSONObject("night")?.let { applyNight(it.optInt("to")) }
        applyRhythm(p)
        if (p.optBoolean("ronly")) clearProposal() else newWeek()
        FocusService.poke()
    }

    /** "Şimdilik kalsın": haklar aynı, yeni hafta. */
    fun keep() { newWeek() }

    private fun newWeek() {
        phase = 2
        week += 1
        since = System.currentTimeMillis()
        clearProposal()
    }

    /** Planın yönettiği her gün Uyku dilimi (00:00 öncesi başlangıç, 07:00 bitiş). */
    private fun applyNight(start: Int) {
        nightNow = start
        val mine = Db.schedule.firstOrNull { it.mode == 4 && it.days == 127 && Db.flag("planOwnsSleep") }
        if (start <= 0) { mine?.let { Db.schedule.remove(it) }; Db.saveSchedule(); return }
        val s = start % (24 * 60)
        if (mine != null) mine.start = s
        else {
            // kullanıcı zaten bir uyku dilimi kurduysa ona dokunma, sadece daha geçse öne çek
            val user = Db.schedule.firstOrNull { it.mode == 4 && it.days == 127 }
            if (user != null) { if (later(user.start, s)) user.start = s }
            else { Db.schedule += Slot(127, s, 7 * 60, 4); Db.setFlag("planOwnsSleep", true) }
        }
        Db.saveSchedule()
    }

    /** a, b'den daha geç mi (gece yarısını geçen saatleri doğru sırala: 18:00 sonrası önce gelir) */
    private fun later(a: Int, b: Int): Boolean {
        fun n(x: Int) = if (x < 12 * 60) x + 24 * 60 else x
        return n(a) > n(b)
    }

    // ---------------------------------------------------------------- uygulama ve saat analizi

    const val MODE_PEAK = 90
    const val MODE_DAY = 91
    fun isPlanMode(id: Int) = id in 90..99
    fun planModeName(id: Int) = if (id == MODE_PEAK) "Plan · Yoğun saat" else "Plan · Gün boyu"

    class AppLine(val pkg: String, val from: Int, val to: Int, val verdict: String, val avg: Int, val ok: Int)

    private fun planApps(): JSONObject = runCatching { JSONObject(Db.flagStr("planApps").ifEmpty { "{}" }) }.getOrDefault(JSONObject())

    /**
     * Uygulama uygulama, saat saat inceler; plan modlarını, takvim dilimlerini ve uygulama haklarını önerir.
     *  - Kullanım belli saatlere yığılıyorsa: o saatlere "Plan · Yoğun saat" modu (bekleme; az kullanılan
     *    uygulamalar seviyeye göre kapalı).
     *  - Dağınıksa: 08:00–23:00 "Plan · Gün boyu" modu (çok kullanılanlara bekleme).
     *  - Her yoğun uygulamaya kendi ortalamasından kademeli inen günlük hak (3 saat kullanılan uygulama bir
     *    haftada sıfıra inmez; %10–25 iner).
     */
    private fun analyze(out: JSONObject, first: Boolean) {
        val all = Rhythm.days()
        val n = all.size
        val inc = KINDS.filter { included(it) }
        val avgApp = HashMap<String, Double>()
        for (d in all) for (p in d.apps.keys) if (Auto.kindOf(p) in inc) avgApp[p] = (avgApp[p] ?: 0.0) + d.min(p)
        for (k in avgApp.keys.toList()) avgApp[k] = avgApp[k]!! / maxOf(1, n)
        val heavy = avgApp.filter { it.value >= 10 }.keys
        out.put("rdays", n).put("conf", when { n >= 28 -> 2; n >= 14 -> 1; else -> 0 })

        // ---- saat dilimleri
        val slots = org.json.JSONArray()
        val pattern = org.json.JSONArray()
        val dayEnd = 23 * 60
        if (n < 5) pattern.put("Saat analizi için yeterli veri yok ($n gün). Bu hafta yalnızca kategori hakları; veri biriktikçe takvim kurulur.")
        else if (heavy.isEmpty()) pattern.put("Günde 10 dk'yı geçen dikkat dağıtıcı uygulama yok; takvime gerek görülmedi.")
        else {
            val groups = if (n >= 14) listOf(0x1F to "Hafta içi", 0x60 to "Hafta sonu") else listOf(0x7F to "Her gün")
            for ((mask, gname) in groups) {
                val gd = all.filter { ((mask shr it.dayIndex) and 1) == 1 }
                if (gd.size < 3) continue
                val tot = Rhythm.avgOf(gd, heavy)
                if (tot < 20) { pattern.put("$gname: günde ~${tot.toInt()} dk, saat kısıtı gerekmiyor."); continue }
                val used = BooleanArray(24)
                val w1 = Rhythm.bestWindow(gd, heavy, mask, used, 0.5, 4)
                if (w1 != null) {
                    slots.put(slotJ(mask, w1.start * 60, w1.end * 60, MODE_PEAK))
                    pattern.put("$gname: kullanımın %${w1.share}'i ${hhh(w1.start)}–${hhh(w1.end)} arasında (günlerin %${w1.hit}'inde).")
                    for (h in w1.start until w1.end) used[h] = true
                    Rhythm.bestWindow(gd, heavy, mask, used, 0.25, 3)?.let { w2 ->
                        slots.put(slotJ(mask, w2.start * 60, w2.end * 60, MODE_PEAK))
                        pattern.put("$gname: ayrıca %${w2.share}'i ${hhh(w2.start)}–${hhh(w2.end)} arasında.")
                    }
                } else {
                    slots.put(slotJ(mask, 8 * 60, dayEnd, MODE_DAY))
                    pattern.put("$gname: kullanım gün içine dağınık (~${tot.toInt()} dk/gün). Belli bir saat yok; gün boyu bekleme kuruldu.")
                }
            }
        }
        // hafta içi ve hafta sonu aynı aralıksa birleştir
        val merged = org.json.JSONArray()
        val seen = HashMap<String, JSONObject>()
        for (i in 0 until slots.length()) {
            val o = slots.getJSONObject(i)
            val key = "${o.getInt("s")}-${o.getInt("e")}-${o.getInt("m")}"
            val prev = seen[key]
            if (prev != null) prev.put("d", prev.getInt("d") or o.getInt("d")) else { seen[key] = o; merged.put(o) }
        }
        out.put("slots", merged).put("pattern", pattern)

        // ---- mod içerikleri
        fun inSlots(d: Rhythm.DayData, p: String, mode: Int): Int {
            var m = 0
            for (i in 0 until merged.length()) {
                val o = merged.getJSONObject(i)
                if (o.getInt("m") != mode || ((o.getInt("d") shr d.dayIndex) and 1) == 0) continue
                m += d.minIn(p, o.getInt("s") / 60, o.getInt("e") / 60)
            }
            return m
        }
        val modesJ = JSONObject()
        val usesPeak = (0 until merged.length()).any { merged.getJSONObject(it).getInt("m") == MODE_PEAK }
        val usesDay = (0 until merged.length()).any { merged.getJSONObject(it).getInt("m") == MODE_DAY }
        if (usesPeak) {
            val b = org.json.JSONArray(); val f = org.json.JSONArray()
            for (p in heavy) {
                val win = if (n == 0) 0.0 else all.sumOf { inSlots(it, p, MODE_PEAK) }.toDouble() / n
                val light = win < 15
                val shut = light && (level == 2 || (level == 1 && !first))
                if (shut) b.put(p) else f.put(p)
            }
            modesJ.put(MODE_PEAK.toString(), JSONObject().put("b", b).put("f", f))
        }
        if (usesDay) {
            val f = org.json.JSONArray()
            for (p in heavy) if ((avgApp[p] ?: 0.0) >= 20 || level == 2) f.put(p)
            modesJ.put(MODE_DAY.toString(), JSONObject().put("b", org.json.JSONArray()).put("f", f))
        }
        out.put("pmodes", modesJ)

        // ---- uygulama hakları
        val pct = PCT[level]
        val cur = planApps()
        val kindAvg = HashMap<Int, Double>()
        for ((p, v) in avgApp) { val k = Auto.kindOf(p); kindAvg[k] = (kindAvg[k] ?: 0.0) + v }
        val week7 = all.filter { it.ago <= 7 }
        val apps = org.json.JSONArray()
        for (p in avgApp.keys.sortedByDescending { avgApp[it] }) {
            val avg = avgApp[p]!!.roundToInt()
            if (avg < 15) continue
            val k = Auto.kindOf(p)
            val share = avg / maxOf(1.0, kindAvg[k] ?: 1.0)
            val floor = max(MIN_FLOOR, r5(target(k) * share))
            val c = cur.optInt(p)
            val ok = week7.count { it.min(p) <= (if (c > 0) c else avg) }
            val rk = "planRepA_$p"
            val (to, v) = when {
                first || c <= 0 -> if (avg <= floor) floor to "hedefte" else max(floor, r5(avg * (1 - pct))) to "başla"
                ok >= 5 -> { Db.setFlagInt(rk, 0); max(floor, c - max(5, r5(c * pct))).let { it to (if (it == c) "hedefte" else "ilerle") } }
                ok >= 3 && Db.flagInt(rk) < 2 -> { Db.setFlagInt(rk, Db.flagInt(rk) + 1); c to "tekrar" }
                else -> { Db.setFlagInt(rk, 0); min(max(c, avg), c + max(5, r5(c * pct / 2))) to "geri" }
            }
            apps.put(JSONObject().put("p", p).put("from", c).put("to", to).put("v", v).put("avg", avg).put("ok", ok))
        }
        out.put("apps", apps)
    }

    private fun slotJ(d: Int, s: Int, e: Int, m: Int) = JSONObject().put("d", d).put("s", s).put("e", e).put("m", m)
    private fun hhh(h: Int) = String.format(java.util.Locale.US, "%02d:00", h)

    fun appLines(p: JSONObject): List<AppLine> {
        val a = p.optJSONArray("apps") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            AppLine(it.getString("p"), it.optInt("from"), it.optInt("to"), it.optString("v"), it.optInt("avg"), it.optInt("ok"))
        }
    }

    /** Planın takvim dilimleri */
    fun planSlots(): List<Slot> = Db.schedule.filter { isPlanMode(it.mode) }

    private fun removePlanSchedule() {
        Db.schedule.removeAll { isPlanMode(it.mode) }
        Db.modes.removeAll { isPlanMode(it.id) }
        Db.saveSchedule(); Db.saveModes()
    }

    /** Öneriyi uygular: plan modları, takvim dilimleri (en üste), uygulama hakları. */
    private fun applyRhythm(p: JSONObject) {
        val slots = p.optJSONArray("slots")
        if (slots != null) {
            Db.schedule.removeAll { isPlanMode(it.mode) }
            val pm = p.optJSONObject("pmodes") ?: JSONObject()
            for (id in intArrayOf(MODE_PEAK, MODE_DAY)) {
                val spec = pm.optJSONObject(id.toString())
                if (spec == null) { Db.modes.removeAll { it.id == id }; continue }
                val m = Db.mode(id) ?: Mode(id, planModeName(id)).also { Db.modes += it }
                m.block.clear(); m.friction.clear()
                spec.optJSONArray("b")?.let { a -> for (i in 0 until a.length()) m.block += a.getString(i) }
                spec.optJSONArray("f")?.let { a -> for (i in 0 until a.length()) m.friction += a.getString(i) }
            }
            for (i in slots.length() - 1 downTo 0) {
                val o = slots.getJSONObject(i)
                Db.schedule.add(0, Slot(o.getInt("d"), o.getInt("s"), o.getInt("e"), o.getInt("m")))
            }
            Db.saveModes(); Db.saveSchedule()
        }
        val cur = planApps()
        for (l in appLines(p)) {
            Db.edit(l.pkg) { it.limit = l.to }
            cur.put(l.pkg, l.to)
        }
        Db.setFlagStr("planApps", cur.toString())
    }

    // ---------------------------------------------------------------- gevşetme kayıtları

    val REASONS = arrayOf("İş / dernek", "Ders", "İletişim", "Dinlenme", "Dayanamadım")
    /** Plana gevşetme sayılan sebepler (iş, ders, iletişim cezasız) */
    fun counts(reason: Int) = reason >= 3

    /** Daha serbest bir moda geçişi sebebiyle kaydeder. */
    fun logLoosen(from: String, to: String, reason: Int, until: Long) {
        if (counts(reason)) Db.logInc("loosen")
        val a = runCatching { org.json.JSONArray(Db.flagStr("loosenLog").ifEmpty { "[]" }) }.getOrDefault(org.json.JSONArray())
        a.put(JSONObject().put("s", System.currentTimeMillis()).put("e", until).put("f", from).put("t", to).put("r", reason))
        val keep = org.json.JSONArray()
        for (i in maxOf(0, a.length() - 60) until a.length()) keep.put(a.get(i))
        Db.setFlagStr("loosenLog", keep.toString())
    }

    /** Elle seçilen mod erken bitince son kaydın bitişini düzeltir. */
    fun closeLoosen() {
        val a = runCatching { org.json.JSONArray(Db.flagStr("loosenLog")) }.getOrNull() ?: return
        if (a.length() == 0) return
        val last = a.getJSONObject(a.length() - 1)
        if (last.optLong("e") > System.currentTimeMillis()) { last.put("e", System.currentTimeMillis()); Db.setFlagStr("loosenLog", a.toString()) }
    }

    class Loosen(val start: Long, val end: Long, val from: String, val to: String, val reason: Int)

    fun loosens(days: Int): List<Loosen> {
        val a = runCatching { org.json.JSONArray(Db.flagStr("loosenLog").ifEmpty { "[]" }) }.getOrNull() ?: return emptyList()
        val since = System.currentTimeMillis() - days * 86_400_000L
        return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optLong("s") >= since }
            .map { Loosen(it.optLong("s"), it.optLong("e"), it.optString("f"), it.optString("t"), it.optInt("r")) }
    }

    // ---------------------------------------------------------------- özet (Bugün kartı)

    fun summary(ctx: Context): String = if (Smart.current != null) smartSummary(ctx) else when (phase) {
        1 -> "Gözlem haftası · ${observationLeft()} gün kaldı. Kısıt yok, yalnızca ölçülüyor."
        2 -> {
            val parts = KINDS.filter { included(it) && Db.catLimit(it) > 0 }.map { k ->
                val used = (Stats.catTodayMs(ctx, k) / 60_000).toInt()
                "${Auto.kindName(k)} $used/${Db.catLimit(k)} dk"
            }
            "${week}. hafta · ${LEVELS[level]}" + if (parts.isNotEmpty()) "\n" + parts.joinToString(" · ") else ""
        }
        else -> ""
    }

    private fun smartSummary(ctx: Context): String {
        val cur = Smart.current ?: return ""
        val a = cur.optJSONArray("apps") ?: org.json.JSONArray()
        val today = Usage.today(ctx).perApp
        val parts = (0 until minOf(3, a.length())).map { a.getJSONObject(it) }.map {
            "${Apps.labelOf(ctx, it.getString("p"))} ${((today[it.getString("p")] ?: 0L) / 60_000)}/${it.optInt("to")} dk"
        }
        val mode = Policy.current().mode.name
        return "${week}. hafta · kademe ${Smart.stage} · şu an: $mode" + if (parts.isNotEmpty()) "\n" + parts.joinToString(" · ") else ""
    }

    fun hhmm(m: Int) = String.format(java.util.Locale.US, "%02d:%02d", (m / 60) % 24, m % 60)
}
