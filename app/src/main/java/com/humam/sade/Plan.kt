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
        "Haftada ~%10 azaltır. Günlük hak; bekleme ekranı yalnızca riskli saatlerde.",
        "Haftada ~%15 azaltır. 2. haftadan bekleme ekranı; riskli saatlerde de bekleme.",
        "Haftada ~%25 azaltır. Bekleme ve gece sınırı baştan; 2. haftadan riskli saatler kapalı."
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
        Db.setFlagStr("planWins", "")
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
            if (phase == 0 || pending() != null) return@Thread
            val days = ((System.currentTimeMillis() - since) / 86_400_000L).toInt()
            if (days >= 7) runCatching { makeProposal(app, first = phase == 1) }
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
        // saat ritmi: kullanım belli saatlere yığılıyorsa o saatlere pencere
        val all = Rhythm.days()
        val wins = org.json.JSONArray()
        val notes = org.json.JSONArray()
        val act = if (level == 2 && !first) 2 else 1
        for (k in KINDS) {
            if (!included(k)) continue
            val r = Rhythm.analyze(k, all)
            for (w in r.wins) wins.put(w.toJson().put("a", act))
            notes.put(JSONObject().put("k", k).put("n", r.note))
        }
        out.put("wins", wins).put("rnotes", notes).put("rdays", all.size)
        out.put("lines", lines)
        out.put("at", System.currentTimeMillis())
        Db.setFlagStr("planProp", out.toString())
    }

    fun pending(): JSONObject? = Db.flagStr("planProp").takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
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
        Db.setFlagStr("planWins", (p.optJSONArray("wins") ?: org.json.JSONArray()).toString())
        newWeek()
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

    // ---------------------------------------------------------------- saat pencereleri

    class ActiveWin(val w: Rhythm.Win, val act: Int)

    fun windows(): List<ActiveWin> {
        val a = runCatching { org.json.JSONArray(Db.flagStr("planWins").ifEmpty { "[]" }) }.getOrNull() ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { ActiveWin(Rhythm.Win.from(it), it.optInt("a", 1)) }
    }

    fun proposedWindows(p: JSONObject): List<ActiveWin> {
        val a = p.optJSONArray("wins") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { ActiveWin(Rhythm.Win.from(it), it.optInt("a", 1)) }
    }

    fun removeWindow(i: Int) {
        val a = runCatching { org.json.JSONArray(Db.flagStr("planWins")) }.getOrNull() ?: return
        if (i in 0 until a.length()) a.remove(i)
        Db.setFlagStr("planWins", a.toString())
        FocusService.poke()
    }

    /** Şu an bu kategori için plan penceresi var mı? (bitiş zamanı ile) */
    fun windowAt(k: Int, now: Long = System.currentTimeMillis()): Pair<ActiveWin, Long>? {
        if (phase != 2) return null
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val d = Policy.dayIndex(cal)
        for (aw in windows()) {
            val w = aw.w
            if (w.kind != k || ((w.days shr d) and 1) == 0 || m < w.start || m >= w.end) continue
            val end = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis + w.end * 60_000L
            return aw to end
        }
        return null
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

    fun summary(ctx: Context): String = when (phase) {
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

    fun hhmm(m: Int) = String.format(java.util.Locale.US, "%02d:%02d", (m / 60) % 24, m % 60)
}
