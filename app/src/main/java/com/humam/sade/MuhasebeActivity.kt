package com.humam.sade

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Muhasebe: ekran süresi ayrıntıları ile haftalık muhasebenin birleşimi.
 * Gün / Hafta / Ay; ‹ › ile geriye gidilir. Kıyas, elde ne kadar veri varsa ona göre seçilir.
 * Kutucuklar kişinin: gizlenir, sıralanır (başlığa basılı tut ya da ⋯).
 */
class MuhasebeActivity : PageActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        val MODES = listOf("Gün", "Hafta", "Ay")
        private val LEN = intArrayOf(1, 7, 30)
        private const val ORD = "muhOrd"
        val DEF = listOf("ozet", "gunler", "kategori", "encok", "saat", "bekleme", "esnetme", "yol", "ogrenme", "dikkat", "kilit", "uygulama", "niyet", "takas")
        val NAMES = mapOf("ozet" to "Özet", "gunler" to "Günler", "kategori" to "Nereye gitti (halka)", "encok" to "En çok kullanılanlar",
            "saat" to "Günün saatleri", "bekleme" to "Bekleme ekranı", "esnetme" to "Esnetmeler", "yol" to "Ahiret Yolum", "ogrenme" to "Öğrenme",
            "dikkat" to "Dikkat isteyenler", "kilit" to "Kilit açma ve açılışlar", "uygulama" to "Uygulama halkası", "niyet" to "Niyetler ve iş uygulamaları",
            "takas" to "Takas")
        private val HIDDEN_DEF = setOf("kilit", "uygulama", "niyet", "takas")
        fun hidden(): Set<String> = Db.flagStr("muhHidden").let { if (it.isEmpty() && !Db.flag("muhHiddenSet")) HIDDEN_DEF else it.split("|").filter { s -> s.isNotEmpty() }.toSet() }
        fun setHidden(s: Set<String>) { Db.setFlagStr("muhHidden", s.joinToString("|")); Db.setFlag("muhHiddenSet", true) }
    }

    private lateinit var head: LinearLayout
    private lateinit var body: LinearLayout
    private var mode = 0
    private var off = 0
    private var job = 0
    private val tr = Locale("tr")

    /** Hesaplanmış dönem */
    private class Agg(val days: List<Gunluk.Day>) {
        val data = days.filter { !it.empty }
        val total = days.sumOf { it.total }
        val unlocks = days.sumOf { it.unlocks }
        val perApp = HashMap<String, Long>().apply { days.forEach { d -> d.perApp.forEach { (k, v) -> put(k, (get(k) ?: 0L) + v) } } }
        val opens = HashMap<String, Int>().apply { days.forEach { d -> d.opens.forEach { (k, v) -> put(k, (get(k) ?: 0) + v) } } }
        val hours = LongArray(24).apply { days.forEach { d -> for (i in 0 until 24) this[i] += d.hours[i] } }
        val kindHours = HashMap<Int, LongArray>().apply { days.forEach { d -> d.kindHours.forEach { (k, h) -> val a = getOrPut(k) { LongArray(24) }; for (i in 0 until 24) a[i] += h[i] } } }
        /** Günlük ortalama: veri olan günler; bugün (yarım gün) başka gün varsa sayılmaz */
        val full = data.filter { it.back != 0 }.ifEmpty { data }
        val avg = if (full.isEmpty()) 0L else full.sumOf { it.total } / full.size
        fun log(k: String) = days.sumOf { it.log.optInt(k) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getIntExtra(EXTRA_MODE, -1).takeIf { it in 0..2 } ?: Db.flagInt("muhMode").coerceIn(0, 2)
        if (mode == 1) Db.weeklySeen = WeekActivity.weekKey()
        title("Muhasebe")
        head = box(); body = box()
        Gunluk.ensure(this)
        load()
    }

    // ---------------------------------------------------------------- dönem seçici

    private fun header() {
        head.removeAllViews()
        val seg = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(10)) }
        MODES.forEachIndexed { i, n ->
            val on = i == mode
            seg.addView(label(n, 15f, if (on) Look.bg else Look.fg).apply {
                gravity = Gravity.CENTER; setPadding(dp(18), dp(8), dp(18), dp(8))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(18).toFloat(); if (on) setColor(if (Look.colored) Look.accent else Look.fg) else setStroke(dp(1), Look.cardStroke) }
                setOnClickListener { buzz(); if (mode != i) { mode = i; off = 0; Db.setFlagInt("muhMode", i); load() } }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        head.addView(seg)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nav.addView(label("‹", 28f, Look.fg).apply { setPadding(dp(4), 0, dp(16), 0); setOnClickListener { buzz(); off++; load() } })
        nav.addView(label(periodName(), 17f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(label("›", 28f, if (off > 0) Look.fg else Look.dim).apply { setPadding(dp(16), 0, dp(4), 0); setOnClickListener { if (off > 0) { buzz(); off--; load() } } })
        head.addView(nav)
    }

    private fun periodName(): String {
        val len = LEN[mode]; val from = off * len; val to = from + len - 1
        val f = SimpleDateFormat("d MMM", tr)
        return when {
            mode == 0 && off == 0 -> "Bugün"
            mode == 0 && off == 1 -> "Dün"
            mode == 0 -> SimpleDateFormat("d MMMM EEEE", tr).format(Gunluk.start(off))
            off == 0 -> "Son ${len} gün"
            else -> "${f.format(Gunluk.start(to))} – ${f.format(Gunluk.start(from))}"
        }
    }

    private fun load() {
        header()
        body.removeAllViews()
        body.addView(label("Hesaplanıyor…", 15f, Look.dim).apply { setPadding(0, dp(20), 0, 0) })
        val my = ++job; val len = LEN[mode]; val o = off; val ctx = applicationContext
        Thread {
            val cur = Agg(Gunluk.range(ctx, o * len, len))
            // kıyas için: aynı uzunlukta önceki dönem; gün için önceki 7 gün
            val prev = Agg(Gunluk.range(ctx, (o + 1) * len, if (len == 1) 7 else len))
            val dataDays = Gunluk.dataDays(ctx)
            runOnUiThread { if (!isFinishing && my == job) render(cur, prev, dataDays) }
        }.start()
    }

    // ---------------------------------------------------------------- kutucuklar

    private fun render(cur: Agg, prev: Agg, dataDays: Int) {
        body.removeAllViews()
        if (!Usage.granted(this)) body.addView(label("Ekran süresi için Kullanım erişimi izni gerekli (Ayarlar › Kurulum). Ahiret Yolum ve bekleme ekranı kutucukları yine çalışır.", 13f, Look.dim))
        val hid = hidden()
        for (id in Sirala.order(ORD, DEF)) if (id !in hid) runCatching { widget(id, cur, prev, dataDays) }
        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(22), 0, dp(8)) }
        foot.addView(label("Kutucukları seç  ›", 15f, Look.accent).apply { setOnClickListener { buzz(); pickWidgets() } })
        foot.addView(View(this), LinearLayout.LayoutParams(dp(26), 1))
        foot.addView(label("Sırala  ›", 15f, Look.accent).apply { setOnClickListener { sortSheet(null) } })
        body.addView(foot)
        body.addView(label("Hesaba çekilmeden önce kendinizi hesaba çekin. — Hz. Ömer", 13f, Look.dim).apply { setPadding(0, dp(18), 0, dp(10)) })
    }

    private fun sortSheet(lifted: String?) {
        buzz()
        Sirala.sheet(this, "Kutucukları sırala", Sirala.order(ORD, DEF).filter { it !in hidden() }.map { it to NAMES[it]!! }, lifted) { res ->
            Sirala.save(ORD, res + Sirala.order(ORD, DEF).filter { it !in res }); load()
        }
    }

    private fun pickWidgets() {
        val all = Sirala.order(ORD, DEF); val hid = hidden().toMutableSet()
        val on = BooleanArray(all.size) { all[it] !in hid }
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Hangi kutucuklar görünsün?")
            .setMultiChoiceItems(all.map { NAMES[it]!! }.toTypedArray(), on) { _, i, v -> on[i] = v }
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Tamam") { _, _ -> setHidden(all.filterIndexed { i, _ -> !on[i] }.toSet()); load() }.show()
    }

    private fun card(id: String): LinearLayout {
        val title = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(24), 0, dp(6)) }
        title.addView(label(NAMES[id]!!.substringBefore(" (").uppercase(tr), 12f, Look.gray).apply { letterSpacing = 0.15f }, LinearLayout.LayoutParams(0, -2, 1f))
        title.addView(label("⋯", 18f, Look.gray).apply {
            setPadding(dp(14), 0, dp(4), 0)
            setOnClickListener { buzz(); choose(NAMES[id]!!, listOf("Yukarı al", "Aşağı al", "Gizle", "Sırala")) { w -> when (w) {
                0, 1 -> { val l = Sirala.order(ORD, DEF).toMutableList(); val vis = l.filter { it !in hidden() }; val i = vis.indexOf(id); val j = if (w == 0) i - 1 else i + 1
                    if (j in vis.indices) { val a = l.indexOf(id); val b = l.indexOf(vis[j]); l[a] = vis[j]; l[b] = id; Sirala.save(ORD, l); load() } }
                2 -> { setHidden(hidden() + id); toast("Gizlendi · \"Kutucukları seç\" ile geri gelir"); load() }
                else -> sortSheet(id)
            } } }
        })
        title.setOnLongClickListener { sortSheet(id); true }
        body.addView(title)
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = cardBg(16); setPadding(dp(18), dp(14), dp(18), dp(14)) }
        body.addView(c, LinearLayout.LayoutParams(-1, -2))
        return c
    }

    private fun pair(c: LinearLayout, l: String, r: String, dot: Int? = null, click: (() -> Unit)? = null) = c.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6))
        if (dot != null) addView(View(this@MuhasebeActivity).apply {
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(dot) }
        }, LinearLayout.LayoutParams(dp(9), dp(9)).apply { rightMargin = dp(10) })
        addView(label(l, 15.5f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(label(r, 14.5f, Look.gray))
        if (click != null) setOnClickListener { buzz(); click() }
    })

    private fun hint(c: LinearLayout, t: String) = c.addView(label(t, 13f, Look.dim).apply { setLineSpacing(0f, 1.2f); setPadding(0, dp(6), 0, dp(2)) })

    private fun pct(a: Long, b: Long): String {
        if (b <= 0) return ""
        val d = ((a - b) * 100 / b).toInt()
        return when { d <= -3 -> "%${-d} az ↓"; d >= 3 -> "%$d fazla ↑"; else -> "aynı" }
    }

    private fun arrow(a: Long, b: Long) = when { b <= 0 -> ""; a < b * 0.9 -> "  ↓"; a > b * 1.1 -> "  ↑"; else -> "" }

    private fun kindColor(k: Int, i: Int): Int = if (Look.colored) Look.catColor(k).takeIf { it != Look.gray } ?: DonutView.PALETTE[i % DonutView.PALETTE.size] else DonutView.shades(6)[i % 6]

    private fun widget(id: String, cur: Agg, prev: Agg, dataDays: Int) {
        val len = LEN[mode]
        val dayFmt = SimpleDateFormat(if (len > 7) "d" else "EEE", tr)
        when (id) {
            "ozet" -> {
                val c = card(id)
                c.addView(label(Usage.fmt(cur.total), 44f).apply { typeface = Look.thin })
                if (len > 1) c.addView(label("günde ortalama ${Usage.fmt(cur.avg)} · ${cur.data.size} günün verisi", 13.5f, Look.gray))
                // kıyas: veri ne kadarsa
                val cmp = when {
                    mode == 0 && off == 0 -> {
                        val base = prev.data.filter { it.back > 0 }
                        if (base.isEmpty()) "Kıyas için en az bir günün daha verisi lazım."
                        else { val b = base.sumOf { Gunluk.untilNow(it) } / base.size
                            "Önceki ${base.size} günün bu saatine göre " + pct(cur.total, b) }
                    }
                    mode == 0 -> if (prev.data.isEmpty()) "" else "Önceki ${prev.data.size} günün ortalamasına göre " + pct(cur.total, prev.avg)
                    prev.data.size >= maxOf(3, len / 3) -> "${if (mode == 1) "Önceki haftaya" else "Önceki aya"} göre günlük ortalama " + pct(cur.avg, prev.avg)
                    off == 0 && cur.data.count { it.back > 0 } >= 1 -> {
                        val base = cur.data.filter { it.back > 0 }; val b = base.sumOf { Gunluk.untilNow(it) } / base.size
                        val today = cur.days.firstOrNull { it.back == 0 }?.total ?: 0L
                        "Önceki ${if (mode == 1) "hafta" else "ay"} için yeterli veri yok. Bugün, önceki ${base.size} günün bu saatine göre " + pct(today, b)
                    }
                    else -> "Kıyas için yeterli veri yok."
                }
                if (cmp.isNotEmpty()) c.addView(label(cmp, 15f).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.2f) })
                c.addView(label("veri: $dataDays gün", 11.5f, Look.dim).apply { setPadding(0, dp(8), 0, 0) })
            }
            "gunler" -> {
                val c = card(id)
                if (len == 1) {
                    c.addView(HistView(this, cur.hours), LinearLayout.LayoutParams(-1, dp(84)))
                    val vals = prev.days.reversed().map { it.total } + cur.total
                    val labs = prev.days.reversed().map { dayFmt.format(it.start) } + dayFmt.format(cur.days[0].start)
                    hint(c, "Son 8 gün · bir güne dokun:")
                    c.addView(DaysView(this, vals, labs, 0L) { i -> off += vals.size - 1 - i; load() }, LinearLayout.LayoutParams(-1, dp(80)).apply { topMargin = dp(6) })
                } else {
                    val ds = cur.days.reversed()
                    c.addView(DaysView(this, ds.map { it.total }, ds.map { dayFmt.format(it.start) }, cur.avg) { i -> mode = 0; off = ds[i].back; Db.setFlagInt("muhMode", 0); load() },
                        LinearLayout.LayoutParams(-1, dp(120)))
                    hint(c, "Kesikli çizgi: günlük ortalama. Bir güne dokununca o gün açılır.")
                    val busiest = cur.data.maxByOrNull { it.total }
                    if (busiest != null && len > 1) pair(c, "En yoğun gün", "${SimpleDateFormat("d MMM EEEE", tr).format(busiest.start)} · ${Usage.fmt(busiest.total)}")
                }
            }
            "kategori" -> {
                val c = card(id)
                val kinds = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.COMM, Auto.NONE)
                val by = kinds.associateWith { k -> cur.perApp.filter { Auto.reportKind(it.key) == k }.values.sum() }
                val byP = kinds.associateWith { k -> prev.perApp.filter { Auto.reportKind(it.key) == k }.values.sum() }
                val shown = kinds.filter { (by[it] ?: 0L) >= 60_000 }
                val parts = shown.mapIndexed { i, k -> (by[k] ?: 0L) to kindColor(k, i) }
                val distract = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).sumOf { by[it] ?: 0L }
                c.addView(DonutView(this, parts, Usage.fmt(cur.total), if (cur.total > 0) "%${distract * 100 / cur.total} oyalanma" else ""), LinearLayout.LayoutParams(-1, dp(170)))
                val sc = prev.total.toFloat().takeIf { it > 0 }?.let { cur.total / it } ?: 1f
                shown.forEachIndexed { i, k ->
                    val ms = by[k] ?: 0L
                    pair(c, Auto.kindName(k), "${Usage.fmt(ms)} · %${if (cur.total > 0) ms * 100 / cur.total else 0}${arrow(ms, ((byP[k] ?: 0L) * sc).toLong())}", kindColor(k, i))
                }
                hint(c, "Oyalanma: sosyal medya, video ve oyun. Bir uygulamanın türü yanlışsa \"En çok kullanılanlar\"da ona dokun, \"Türü\" ile değiştir.")
            }
            "uygulama" -> {
                val c = card(id)
                val top = cur.perApp.entries.sortedByDescending { it.value }.take(5)
                val rest = cur.total - top.sumOf { it.value }
                val parts = top.mapIndexed { i, e -> e.value to DonutView.PALETTE[i % 5] } + (rest to Look.cardStroke)
                c.addView(DonutView(this, parts, Usage.fmt(cur.total), "ilk 5"), LinearLayout.LayoutParams(-1, dp(170)))
                top.forEachIndexed { i, e -> pair(c, Apps.labelOf(this, e.key), "${Usage.fmt(e.value)} · %${if (cur.total > 0) e.value * 100 / cur.total else 0}", DonutView.PALETTE[i % 5]) }
                if (rest > 60_000) pair(c, "Diğer", Usage.fmt(rest), Look.cardStroke)
            }
            "encok" -> {
                val c = card(id)
                val top = cur.perApp.entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(8)
                if (top.isEmpty()) hint(c, "Bu dönemde 1 dakikayı geçen kullanım yok.")
                val max = top.firstOrNull()?.value?.toFloat() ?: 1f
                val sc = if (prev.data.isNotEmpty() && cur.data.isNotEmpty()) cur.data.size.toFloat() / prev.data.size else 1f
                for ((pkg, ms) in top) {
                    val lim = Policy.limitOf(pkg)
                    pair(c, Apps.labelOf(this, pkg), Usage.fmt(ms) + (if (lim > 0 && len == 1) " / $lim dk" else "") + arrow(ms, ((prev.perApp[pkg] ?: 0L) * sc).toLong()), kindColor(Auto.reportKind(pkg), 0)) { appDetail(pkg) }
                    c.addView(View(this).apply { setBackgroundColor(if (Look.colored) Look.catColor(Auto.reportKind(pkg)) else Look.gray); alpha = 0.55f },
                        LinearLayout.LayoutParams((ms / max * (resources.displayMetrics.widthPixels - dp(84))).toInt().coerceAtLeast(dp(3)), dp(3)).apply { bottomMargin = dp(4) })
                }
                hint(c, "Dokun: o uygulamanın son 14 günü.")
            }
            "saat" -> {
                val c = card(id)
                c.addView(HistView(this, cur.hours), LinearLayout.LayoutParams(-1, dp(84)))
                val peak = cur.hours.indices.maxByOrNull { cur.hours[it] } ?: 0
                val night = listOf(23, 0, 1, 2, 3, 4).sumOf { cur.hours[it] }
                if (cur.total > 0) pair(c, "En yoğun saat", String.format(Locale.US, "%02d:00–%02d:00", peak, (peak + 1) % 24))
                pair(c, "Gece (23:00–05:00)", Usage.fmt(night) + if (len > 1 && cur.data.isNotEmpty()) " · günde ${Usage.fmt(night / cur.data.size)}" else "")
                // oyalanmanın en yoğun saati: plan bu saati hedeflerse daha az zorlar
                val dh = LongArray(24); listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).forEach { k -> cur.kindHours[k]?.let { for (i in 0 until 24) dh[i] += it[i] } }
                val dp0 = dh.indices.maxByOrNull { dh[it] } ?: 0
                if (dh[dp0] >= 10 * 60_000) pair(c, "Oyalanmanın en yoğun saati", String.format(Locale.US, "%02d:00–%02d:00 · %s", dp0, (dp0 + 1) % 24, Usage.fmt(dh[dp0])))
                if (len > 1 && cur.data.isNotEmpty() && night / cur.data.size > 40 * 60_000) hint(c, "Gece kullanımı uykuyu ve sabah namazını zorlar. Uyku modunu 23:00'te başlatmayı düşünebilirsin.")
            }
            "kilit" -> {
                val c = card(id)
                pair(c, "Kilit açma", "${cur.unlocks}" + if (len > 1 && cur.data.isNotEmpty()) " · günde ${cur.unlocks / cur.data.size}" else "")
                val op = cur.opens.filter { it.key != packageName }.entries.sortedByDescending { it.value }.take(3)
                op.forEach { (p, n) -> pair(c, Apps.labelOf(this, p), "$n kez açıldı") }
                val tot = cur.opens.values.sum()
                if (tot > 0 && cur.total > 0) hint(c, "Uygulama başına ortalama oturum: ${Usage.fmt(cur.total / tot)}. Kısa ve sık açılış refleks, uzun oturum dalma işaretidir.")
            }
            "dikkat" -> {
                val c = card(id)
                var any = false
                for ((pkg, ms) in cur.perApp.entries.sortedByDescending { it.value }) {
                    val lim = Policy.limitOf(pkg)
                    val over = if (lim > 0) cur.days.count { (it.perApp[pkg] ?: 0L) > lim * 60_000L } else 0
                    val p = prev.perApp[pkg] ?: 0L
                    val ca = if (cur.data.isNotEmpty()) ms / cur.data.size else 0L; val pa = if (prev.data.isNotEmpty()) p / prev.data.size else 0L
                    when {
                        over > 0 -> { pair(c, Apps.labelOf(this, pkg), "$over gün sınırı aştı", Look.red); any = true }
                        pa >= 10 * 60_000 && ca > pa * 1.5 && ca - pa >= 15 * 60_000 -> { pair(c, Apps.labelOf(this, pkg), "günde ${Usage.fmt(pa)} → ${Usage.fmt(ca)}", Look.red); any = true }
                    }
                }
                if (!any) hint(c, "Sınırı aşan ya da hızla artan uygulama yok.")
            }
            "bekleme" -> {
                val c = card(id)
                val cancel = cur.log("cancel") + cur.log("kapiCancel"); val open = cur.log("open")
                pair(c, "Vazgeçtin", "$cancel kez"); pair(c, "Devam ettin", "$open kez")
                cur.log("yerine").takeIf { it > 0 }?.let { pair(c, "\"Yerine\" önerisini seçtin", "$it kez") }
                cur.log("workmin").takeIf { it > 0 }?.let { pair(c, "İş / ders için ayrılan", Usage.fmt(it * 60_000L)) }
                val tries = cancel + open
                if (tries > 0) {
                    val pc = prev.log("cancel") + prev.log("kapiCancel"); val pt = pc + prev.log("open")
                    hint(c, "Bekleme ekranına gelen $tries girişin $cancel tanesinde vazgeçtin (%${cancel * 100 / tries})." +
                        if (pt >= 5) " Önceki dönem: %${pc * 100 / pt}." else "")
                }
            }
            "esnetme" -> {
                val c = card(id)
                val rows = listOf("Acil dedin" to (cur.log("acil") + cur.log("kapiAcil")) , "Planı gevşettin" to (cur.log("loosen") + cur.log("planLoose")),
                    "Süre bitince devam ettin" to cur.log("ltDevam"), "Gece devam ettin" to cur.log("nightDevam"), "Kısa video sınırında atıldın" to cur.log("reelsKick"))
                val prevRows = listOf(prev.log("acil") + prev.log("kapiAcil"), prev.log("loosen") + prev.log("planLoose"), prev.log("ltDevam"), prev.log("nightDevam"), prev.log("reelsKick"))
                var any = false
                rows.forEachIndexed { i, (n, v) -> if (v > 0 || prevRows[i] > 0) { pair(c, n, "$v kez${arrow(v.toLong(), prevRows[i].toLong())}"); any = true } }
                if (off == 0 && len > 1) {
                    val ls = Plan.loosens(len)
                    if (ls.isNotEmpty()) {
                        val fmt = SimpleDateFormat("EEE HH:mm", tr)
                        hint(c, "Son gevşetmeler:")
                        for (l in ls.sortedByDescending { it.start }.take(5)) pair(c, "${fmt.format(java.util.Date(l.start))} · ${Plan.REASONS.getOrElse(l.reason) { "?" }}", "→ ${l.to}", if (Plan.counts(l.reason)) Look.accent else null)
                    }
                }
                if (!any) hint(c, "Bu dönemde esnetme yok.")
                else hint(c, "Bir kuralı sık esnetiyorsan kural yanlış olabilir: ya çok sıkı ya yanlış saatte. Hiç zorlanmıyorsan bir adım ileri gidebilirsin.")
            }
            "niyet" -> {
                val c = card(id)
                val nyIs = cur.log("niyetIs"); val nyBak = cur.log("niyetBak"); val nyKisa = cur.log("niyetKisa"); val night = cur.log("nightOpen")
                if (nyIs > 0) pair(c, "\"İşim var\"", "$nyIs kez"); if (nyBak > 0) pair(c, "\"Bir bakıp çıkacağım\"", "$nyBak kez")
                if (nyKisa > 0) hint(c, "\"İşim var\" dediğin $nyIs girişin $nyKisa tanesi 3 dakikadan kısa sürdü.")
                if (night > 0) pair(c, "Gece mesajlaşma girişi", "$night kez")
                val intents = IntArray(4) { k -> cur.log("i$k") }
                if (intents.sum() > 0) GateActivity.INTENTS.forEachIndexed { k, n -> if (intents[k] > 0) pair(c, n, "${intents[k]} · %${intents[k] * 100 / intents.sum()}") }
                if (nyIs + nyBak + night + intents.sum() == 0) hint(c, "Bu dönemde niyet kaydı yok.")
            }
            "yol" -> {
                if (!Db.featYol) return
                val c = card(id)
                val now = cur.days.map { it.yol }; val pv = prev.days.take(cur.days.size).map { it.yol }
                val n = cur.days.size
                for (k in Yol.STREAK_KEYS.filter { Yol.on(it) }) {
                    val a = now.count { Yol.met(k, it) == true }; val b = pv.count { Yol.met(k, it) == true }
                    pair(c, Yol.PILLARS.first { it.first == k }.second, if (n == 1) (if (a > 0) "✓" else "—") else "$a / $n gün${arrow(a.toLong(), b.toLong())}")
                }
                if (Yol.on("kuran")) pair(c, "Kur'an okunan", "${now.sumOf { it.optInt("kuran") }} sayfa")
                if (Yol.on("kitap")) pair(c, "Kitap okunan", "${now.sumOf { it.optInt("kitap") }} sayfa")
                // en çok atlanan: hedefi küçültmek bırakmaktan iyidir
                if (n >= 7) Yol.STREAK_KEYS.filter { Yol.on(it) }.minByOrNull { k -> now.count { Yol.met(k, it) == true } }?.let { k ->
                    val a = now.count { Yol.met(k, it) == true }
                    if (a * 2 < n) hint(c, "En çok atlanan: ${Yol.PILLARS.first { it.first == k }.second} ($a / $n gün). Hedefi küçültmek bırakmaktan iyidir.")
                }
            }
            "ogrenme" -> {
                val c = card(id)
                pair(c, "Tekrar edilen kart", "${cur.log("kart") + cur.log("kartSerbest")}${arrow((cur.log("kart") + cur.log("kartSerbest")).toLong(), (prev.log("kart") + prev.log("kartSerbest")).toLong())}")
                cur.log("kartYeni").takeIf { it > 0 }?.let { pair(c, "Yeni öğrenilen kart", "$it") }
                Kart.weakCards().size.takeIf { it > 0 && off == 0 }?.let { pair(c, "Bilemediklerim", "$it kart", Look.red) }
                val pages = cur.days.sumOf { it.yol.optInt("kuran") + it.yol.optInt("kitap") }
                if (pages > 0) pair(c, "Okunan sayfa", "$pages")
            }
            "takas" -> {
                val c = card(id)
                val distract = cur.perApp.filter { Auto.reportKind(it.key) in setOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.values.sum()
                val min = (distract / 60_000).toInt()
                if (min < 10) { hint(c, "Bu dönemde oyalanmaya giden süre çok az."); return }
                pair(c, "Oyalanmaya giden", Usage.fmt(distract))
                pair(c, "Bu süre yaklaşık", "${min / 2} sayfa kitap")
                pair(c, "ya da", "${min * 3} kart tekrarı")
                hint(c, "Yaklaşık hesap: sayfa 2 dakika, kart 20 saniye. Suçlama değil, sadece bilgi.")
            }
        }
    }

    /** Bir uygulamanın son 14 günü */
    private fun appDetail(pkg: String) {
        val ctx = applicationContext
        Thread {
            val ds = Gunluk.range(ctx, 0, 14).reversed()
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(6), dp(20), dp(6)) }
                val vals = ds.map { it.perApp[pkg] ?: 0L }
                val data = ds.filter { !it.empty }
                val avg = if (data.isEmpty()) 0L else data.sumOf { it.perApp[pkg] ?: 0L } / data.size
                box.addView(DaysView(this, vals, ds.map { SimpleDateFormat("d", tr).format(it.start) }, avg, null), LinearLayout.LayoutParams(-1, dp(110)))
                box.addView(label("14 gün: ${Usage.fmt(vals.sum())} · günde ortalama ${Usage.fmt(avg)}", 14f, Look.gray).apply { setPadding(0, dp(10), 0, 0) })
                val op = ds.sumOf { it.opens[pkg] ?: 0 }
                if (op > 0) box.addView(label("$op kez açıldı · oturum başına ${Usage.fmt(vals.sum() / op)}", 14f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
                val lim = Policy.limitOf(pkg)
                if (lim > 0) box.addView(label("Günlük sınır: $lim dk · ${ds.count { (it.perApp[pkg] ?: 0L) > lim * 60_000L }} gün aşıldı", 14f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
                android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle(Apps.labelOf(this, pkg)).setView(box).setPositiveButton("Tamam", null)
                    .setNeutralButton("Türü: ${Auto.kindName(Auto.reportKind(pkg))}") { _, _ ->
                        val kinds = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.COMM, Auto.NONE)
                        choose("${Apps.labelOf(this, pkg)} hangi türde sayılsın?\nHalka ve raporlar buna göre hesaplanır.", kinds.map { Auto.kindName(it) }) { i ->
                            Db.edit(pkg) { it.cat = kinds[i] }; FocusService.poke(); load()
                        }
                    }.show()
            }
        }.start()
    }
}
