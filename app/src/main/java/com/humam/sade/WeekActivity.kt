package com.humam.sade

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Haftalık muhasebe: son 7 gün ile önceki 7 günün karşılaştırması.
 * Ekran süresi, gün gün dağılım, en çok vakit giden uygulamalar,
 * bekleme ekranında vazgeçme sayısı ve açılış niyetleri.
 */
class WeekActivity : PageActivity() {
    private lateinit var body: LinearLayout

    companion object {
        fun weekKey(c: Calendar = Calendar.getInstance()): String {
            val k = c.clone() as Calendar
            k.firstDayOfWeek = Calendar.MONDAY
            k.minimalDaysInFirstWeek = 4
            return "${k.get(Calendar.YEAR)}-${k.get(Calendar.WEEK_OF_YEAR)}"
        }

        /** Pazar 18:00'den sonra ve bu hafta açılmadıysa ana ekranda hatırlatılır. */
        fun due(): Boolean {
            if (!Db.featWeekly) return false
            val c = Calendar.getInstance()
            val sundayEvening = c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY && c.get(Calendar.HOUR_OF_DAY) >= 18
            return sundayEvening && Db.weeklySeen != weekKey(c)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // artık Muhasebe ekranı (hafta görünümü); eski bağlantılar oraya gider
        startActivity(android.content.Intent(this, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, 1)); finish(); return
    }

    @Suppress("unused")
    private fun legacy() {
        title("Haftalık muhasebe")
        note("Son 7 gün, önceki 7 günle karşılaştırılır: ekran süresi, Ahiret Yolum ve gün sonu muhasebeleri bir arada.")
        body = box()
        Db.weeklySeen = weekKey()
        if (!Usage.granted(this)) {
            body.addView(label("Ekran süresi için Kullanım erişimi izni gerekli (Ayarlar › Kurulum).", 15f, Look.gray))
        }
        body.addView(label("Hesaplanıyor…", 15f, Look.dim))
        val ctx = applicationContext
        Thread {
            val days = (0 until 14).map { back -> dayRange(back) }
            val usage = days.map { (s, e) -> Usage.range(ctx, s, e) }
            runOnUiThread { if (!isFinishing) render(days, usage) }
        }.start()
    }

    /**
     * back=0 bugün, 1 dün ... Gün, uygulamanın her yerindeki gibi "yeni gün" saatinden başlar (Hikâyem, haklar, plan).
     * Eskiden takvim günüydü (00:00): gece yarısından sonraki kullanım ertesi güne yazılıyor, Hikâyem ile tutmuyordu.
     */
    private fun dayRange(back: Int): Pair<Long, Long> {
        val start = Gun.startMs() - back * 24 * 3600_000L
        val end = if (back == 0) System.currentTimeMillis() else start + 24 * 3600_000L
        return start to end
    }

    private fun render(days: List<Pair<Long, Long>>, usage: List<Usage.Today>) {
        body.removeAllViews()
        val thisWeek = usage.subList(0, 7)
        val lastWeek = usage.subList(7, 14)
        val total = thisWeek.sumOf { it.total }
        val prev = lastWeek.sumOf { it.total }
        // karşılaştırma: tamamlanmış günlerin günlük ortalaması; telefonun tutmadığı (boş) günler hesaba girmez
        val doneThis = thisWeek.drop(1).filter { it.total > 0 }
        val donePrev = lastWeek.filter { it.total > 0 }
        val avgThis = if (doneThis.isNotEmpty()) doneThis.sumOf { it.total } / doneThis.size else 0L
        val avgPrev = if (donePrev.isNotEmpty()) donePrev.sumOf { it.total } / donePrev.size else 0L

        // ---- toplam ve fark
        if (Usage.granted(this)) {
            body.addView(label(Usage.fmt(total), 48f).apply { typeface = Look.thin })
            val diff = if (avgPrev > 0) ((avgThis - avgPrev) * 100 / avgPrev).toInt() else 0
            val diffText = when {
                donePrev.size < 3 || avgPrev == 0L -> "geçen haftanın verisi eksik; karşılaştırma yok"
                diff < 0 -> "günlük ortalama geçen haftadan %${-diff} az  ↓"
                diff > 0 -> "günlük ortalama geçen haftadan %$diff fazla  ↑"
                else -> "geçen haftayla aynı"
            }
            body.addView(label("ekran süresi · günde ortalama ${Usage.fmt(total / 7)}", 14f, Look.gray))
            body.addView(label(diffText, 15f).apply { setPadding(0, dp(6), 0, 0) })

            // ---- günler
            sectionIn("Günler")
            val fmt = SimpleDateFormat("EEE", Locale("tr"))
            val max = (thisWeek.maxOfOrNull { it.total } ?: 1L).coerceAtLeast(1L).toFloat()
            for (i in 6 downTo 0) {
                val t = thisWeek[i].total
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(5), 0, dp(5))
                }
                row.addView(label(fmt.format(days[i].first), 14f, Look.gray), LinearLayout.LayoutParams(dp(44), WRAP))
                val frac = (t / max).coerceIn(0.01f, 1f)
                val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                bar.addView(View(this).apply { setBackgroundColor(if (i == 0) Look.fg else Look.gray) },
                    LinearLayout.LayoutParams(0, dp(6), frac))
                bar.addView(View(this), LinearLayout.LayoutParams(0, dp(6), 1f - frac + 0.0001f))
                row.addView(bar, LinearLayout.LayoutParams(0, WRAP, 1f))
                row.addView(label(Usage.fmt(t), 13f, Look.gray).apply { gravity = Gravity.END },
                    LinearLayout.LayoutParams(dp(84), WRAP))
                body.addView(row)
            }

            // ---- en çok vakit giden
            sectionIn("En çok vakit giden")
            val perApp = HashMap<String, Long>()
            thisWeek.forEach { d -> d.perApp.forEach { (p, ms) -> perApp[p] = (perApp[p] ?: 0L) + ms } }
            val prevApp = HashMap<String, Long>()
            lastWeek.forEach { d -> d.perApp.forEach { (p, ms) -> prevApp[p] = (prevApp[p] ?: 0L) + ms } }
            perApp.entries.sortedByDescending { it.value }.take(3).forEachIndexed { i, (pkg, ms) ->
                val before = prevApp[pkg] ?: 0L
                val arrow = when {
                    before == 0L -> ""
                    ms < before -> "  ↓"
                    ms > before -> "  ↑"
                    else -> ""
                }
                body.addView(pair("${i + 1}.  ${Apps.labelOf(this, pkg)}", Usage.fmt(ms) + arrow))
            }
            body.addView(pair("Kilit açma", "${thisWeek.sumOf { it.unlocks }}  ·  günde ${thisWeek.sumOf { it.unlocks } / 7}"))

            // ---- türlere göre
            sectionIn("Nereye gitti")
            val byKind = HashMap<Int, Long>()
            val byKindPrev = HashMap<Int, Long>()
            perApp.forEach { (p, ms) -> val k = Auto.reportKind(p); byKind[k] = (byKind[k] ?: 0L) + ms }
            prevApp.forEach { (p, ms) -> val k = Auto.reportKind(p); byKindPrev[k] = (byKindPrev[k] ?: 0L) + ms }
            val kinds = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.COMM, Auto.BROWSER, Auto.NONE)
            for (k in kinds) {
                val ms = byKind[k] ?: 0L
                if (ms < 60_000) continue
                val pct = if (total > 0) ms * 100 / total else 0
                val before = byKindPrev[k] ?: 0L
                val arrow = when { before == 0L -> ""; ms < before -> "  ↓"; ms > before -> "  ↑"; else -> "" }
                body.addView(pair(Auto.kindName(k), "${Usage.fmt(ms)}  ·  %$pct$arrow", Look.catColor(k)))
            }
            // iletişim kısıtlanmaz; çok yoğunsa yalnızca soru
            perApp.filter { Auto.reportKind(it.key) == Auto.COMM && it.value / 7 >= 3 * 3_600_000L }.keys.firstOrNull()?.let { p ->
                body.addView(hint("${Apps.labelOf(this, p)}'da günde ortalama ${Usage.fmt((perApp[p] ?: 0L) / 7)}. Bunun ne kadarı mesajlaşma, ne kadarı kanal ve grup kaydırmaydı?"))
            }
            val distract = (byKind[Auto.SOCIAL] ?: 0L) + (byKind[Auto.VIDEO] ?: 0L) + (byKind[Auto.GAME] ?: 0L)
            if (distract > 0) body.addView(hint("Sosyal medya, video ve oyun: haftada ${Usage.fmt(distract)}, günde ortalama ${Usage.fmt(distract / 7)}."))

            // ---- saatlere göre
            sectionIn("Günün hangi saatinde")
            val hours = LongArray(24)
            thisWeek.forEach { d -> for (h in 0 until 24) hours[h] += d.hours[h] }
            body.addView(HistView(this, hours), LinearLayout.LayoutParams(MATCH_P, dp(80)).apply { topMargin = dp(4) })
            val peak = hours.indices.maxByOrNull { hours[it] } ?: 0
            val night = (listOf(23, 0, 1, 2, 3, 4)).sumOf { hours[it] }
            body.addView(pair("En yoğun saat", String.format(Locale.US, "%02d:00–%02d:00", peak, (peak + 1) % 24)))
            body.addView(pair("Gece (23:00–05:00)", Usage.fmt(night)))
            if (night > 2 * 3600_000L) {
                body.addView(hint("Gece kullanımı uykuyu ve sabah namazını zorlar. Uyku modunu 23:00'te başlatmayı düşünebilirsin."))
            }
            val busiest = (0 until 7).maxByOrNull { thisWeek[it].total } ?: 0
            body.addView(pair("En yoğun gün", "${SimpleDateFormat("EEEE", Locale("tr")).format(days[busiest].first)}  ·  ${Usage.fmt(thisWeek[busiest].total)}"))
        }

        loosenSection()
        if (Db.featYol) yolSection()

        // ---- bekleme ekranı ve niyetler
        sectionIn("Bekleme ekranı")
        var cancel = 0; var opens = 0
        val intents = IntArray(4)
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        for (i in 0 until 7) {
            val o = Db.logDay(dayFmt.format(days[i].first))
            cancel += o.optInt("cancel"); opens += o.optInt("open")
            for (k in 0 until 4) intents[k] += o.optInt("i$k")
        }
        var workMin = 0
        for (i in 0 until 7) workMin += Db.logDay(dayFmt.format(days[i].first)).optInt("workmin")
        val tries = cancel + opens
        body.addView(pair("Vazgeçtin", "$cancel kez"))
        body.addView(pair("Devam ettin", "$opens kez"))
        if (workMin > 0) body.addView(pair("İş / ders için ayrılan", Usage.fmt(workMin * 60_000L)))
        if (tries > 0) {
            body.addView(hint("Bekleme ekranına gelen her ${tries} girişin ${cancel} tanesinde vazgeçtin (%${cancel * 100 / tries})."))
        }
        // niyet ekranı aynası: "işim var" deyip kısa kalınanlar
        var nyIs = 0; var nyKisa = 0; var nyBak = 0; var nightOpen = 0
        for (i in 0 until 7) Db.logDay(dayFmt.format(days[i].first)).let { o -> nyIs += o.optInt("niyetIs"); nyKisa += o.optInt("niyetKisa"); nyBak += o.optInt("niyetBak"); nightOpen += o.optInt("nightOpen") }
        if (nyIs + nyBak > 0) {
            sectionIn("İş uygulamaları")
            if (nyIs > 0) body.addView(pair("\"İşim var\"", "$nyIs kez"))
            if (nyBak > 0) body.addView(pair("\"Bir bakıp çıkacağım\"", "$nyBak kez"))
            if (nyKisa > 0) body.addView(hint("\"İşim var\" dediğin $nyIs girişin $nyKisa tanesi 3 dakikadan kısa sürdü." +
                if (nyIs >= 5 && nyKisa * 2 >= nyIs) " Çoğu bir bakış olabilir; dürüstçe \"Bir bakıp çıkacağım\" demek de bir adım." else ""))
        }
        if (nightOpen > 0) body.addView(pair("Gece mesajlaşma girişi", "$nightOpen kez"))
        if (Db.featIntent && intents.sum() > 0) {
            sectionIn("Niyetler")
            val sum = intents.sum()
            GateActivity.INTENTS.forEachIndexed { k, name ->
                if (intents[k] > 0) body.addView(pair(name, "${intents[k]}  ·  %${intents[k] * 100 / sum}"))
            }
            val idle = intents[3] * 100 / sum
            if (idle >= 40) body.addView(hint("Açılışların %$idle'i boş vakit içindi. Bu uygulamalar için günlük limit düşünebilirsin."))
        }

        body.addView(label("Hesaba çekilmeden önce kendinizi hesaba çekin. — Hz. Ömer", 13f, Look.dim).apply {
            setPadding(0, dp(32), 0, 0)
        })
    }

    /** Yol: son 7 gün, önceki 7 günle; muhasebe sorularında en zayıf olanlar. */
    private fun yolSection() {
        sectionIn("Ahiret Yolum")
        val now = (0 until 7).map { Yol.day(Yol.dayKey(it)) }
        val prev = (7 until 14).map { Yol.day(Yol.dayKey(it)) }
        fun cmp(a: Int, b: Int) = when { a > b -> "  ↑"; a < b -> "  ↓"; else -> "" }
        for (k in Yol.STREAK_KEYS.filter { Yol.on(it) }) {
            val n = now.count { Yol.met(k, it) == true }
            val p = prev.count { Yol.met(k, it) == true }
            body.addView(pair(Yol.PILLARS.first { it.first == k }.second, "$n / 7 gün${cmp(n, p)}"))
        }
        if (Yol.on("kuran")) body.addView(pair("Kur'an okunan", "${now.sumOf { it.optInt("kuran") }} sayfa"))
        if (Yol.on("kitap")) body.addView(pair("Kitap okunan", "${now.sumOf { it.optInt("kitap") }} sayfa"))
        if (Yol.on("zikir")) body.addView(pair("Zikir", "${now.sumOf { o -> Yol.zikirItems().indices.sumOf { o.optInt("z$it") } }}"))
        if (Yol.on("oruc")) now.count { it.optBoolean("oruc") || it.optBoolean("kaza") }.takeIf { it > 0 }?.let { body.addView(pair("Oruç", "$it gün")) }
        if (Yol.on("spor")) body.addView(pair("Spor", "${now.count { it.optBoolean("spor") }} / ${Yol.sporGoal} gün"))
        if (Yol.on("ilgi")) {
            val ppl = Yol.people()
            if (ppl.isNotEmpty()) body.addView(pair("Hal hatır", "${ppl.count { Yol.daysSince(it) in 0..6 }} kişi · ${ppl.count { Yol.due(it) }} bekliyor"))
        }
        if (Fikir.enabled) Fikir.inbox().size.takeIf { it > 0 }?.let { body.addView(pair("Gelen kutusu", "$it fikir ayıklanmayı bekliyor")) }

        if (Yol.on("muhasebe")) {
            sectionIn("Niyet ve muhasebe")
            val withNiyet = now.filter { Yol.niyet(it).isNotEmpty() }
            if (withNiyet.isNotEmpty()) {
                val kept = withNiyet.count { it.optInt("niyetOk", -1) == 2 }
                val part = withNiyet.count { it.optInt("niyetOk", -1) == 1 }
                body.addView(pair("Niyet tutuldu", "$kept / ${withNiyet.size} gün" + if (part > 0) " · $part kısmen" else ""))
            } else body.addView(hint("Bu hafta niyet seçilmedi. Sabah Ahiret Yolum'da tek bir niyet seç."))
            val ans = now.filter { it.has("tq") }
            if (ans.isNotEmpty()) body.addView(pair("Tavsiye ${Yol.focus() + 1}", "${ans.count { it.optInt("tq") == 1 }} / ${ans.size} gün"))
            val notes = now.mapNotNull { it.optString("not").takeIf { n -> n.isNotEmpty() } }
            if (notes.isNotEmpty()) body.addView(hint("Bu haftanın notları:\n" + notes.take(5).joinToString("\n") { "· $it" }))
        }
    }

    /** Serbest moda geçişler: sebep ve o sürede en çok açılan uygulamalar. */
    private fun loosenSection() {
        val ls = Plan.loosens(7)
        if (ls.isEmpty()) return
        sectionIn("Gevşetmeler")
        val fmt = java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale("tr"))
        for (l in ls.sortedByDescending { it.start }.take(10)) {
            val end = minOf(l.end, System.currentTimeMillis())
            val top = if (Usage.granted(this) && end > l.start)
                Usage.range(this, l.start, end).perApp.filter { it.key != packageName && it.value >= 60_000 }
                    .entries.sortedByDescending { it.value }.take(2)
                    .joinToString(", ") { "${Apps.labelOf(this, it.key)} ${it.value / 60_000} dk" }
            else ""
            body.addView(pair("${fmt.format(java.util.Date(l.start))} · ${Plan.REASONS.getOrElse(l.reason) { "?" }}",
                top.ifEmpty { "→ ${l.to}" }, if (Plan.counts(l.reason)) Look.accent else Look.fg))
        }
        val counted = ls.count { Plan.counts(it.reason) }
        body.addView(hint("Plana gevşetme sayılan: $counted (dinlenme ve dayanamadım). İş, ders ve iletişim sayılmaz; söylenen sebep ile açılan uygulama yan yana görünür."))
    }

    private fun hint(t: String): View = label(t, 13f, Look.dim).apply {
        setLineSpacing(0f, 1.2f)
        setPadding(0, dp(6), 0, dp(4))
    }

    private fun sectionIn(t: String) {
        body.addView(label(t.uppercase(Locale("tr")), 12f, Look.gray).apply {
            letterSpacing = 0.15f
            setPadding(0, dp(28), 0, dp(6))
        })
    }

    private fun pair(l: String, r: String, dot: Int? = null): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(7), 0, dp(7))
        if (dot != null && Look.colored) addView(View(this@WeekActivity).apply {
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(dot) }
        }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(10) })
        addView(label(l, 16f), LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(label(r, 15f, Look.gray), LinearLayout.LayoutParams(WRAP, WRAP))
    }

    private val WRAP = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH_P = android.view.ViewGroup.LayoutParams.MATCH_PARENT
}
