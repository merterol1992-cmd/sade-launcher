package com.humam.sade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Günün hikâyesi: Instagram hikâyesi gibi, dokundukça yeni sayfa. Sayılar değil cümleler:
 * bugün ne yaptın, ortalamaya göre neredesin, nerede zorlandın, eksik kalan ne (ve hemen işaretle),
 * en sonda yarın için tek bir niyet. Hepsi telefondaki verilerden; hiçbir şey dışarı gitmez.
 *
 * Kıyas için Türkiye ortalamaları (Digital 2025 Türkiye, We Are Social / Meltwater):
 * mobilde internet günde ~4 sa 4 dk, sosyal medya günde ~2 sa 43 dk. Yüzdelik tahminîdir.
 */
class StoryActivity : BaseActivity() {
    private class Slide(val tone: Int, val kicker: String, val big: String, val text: String, val extra: ((LinearLayout) -> Unit)? = null)

    private val slides = ArrayList<Slide>()
    private var i = 0
    private lateinit var bars: LinearLayout
    private lateinit var holder: FrameLayout

    /** 0 = bugün, 1 = dün */
    private var off = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Yol.init(this)
        off = intent.getIntExtra(OFF, -1).takeIf { it >= 0 } ?: run {
            // gün içinde açınca dünün (tamamlanmış günün) hikâyesi; hikâye saatinden sonra bugünün
            val c = java.util.Calendar.getInstance(); val m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
            val st = Koc.storyMin()
            if (m >= st - 60 || m < Gun.startMin()) 0 else 1
        }
        runCatching { build() }
        if (slides.isEmpty()) slides += Slide(Look.SWATCH[1].second, "BUGÜN", "Henüz veri yok", "Kullanım erişimi izni açıkken gün boyunca veriler birikir.")
        val root = FrameLayout(this).apply { setBackgroundColor(Look.bg) }
        holder = FrameLayout(this)
        root.addView(holder, FrameLayout.LayoutParams(-1, -1))
        bars = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(14), dp(14), dp(14), 0) }
        root.addView(bars, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        // hangi günün hikâyesi: her zaman görünür
        val cal = java.util.Calendar.getInstance().apply { time = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(Gun.key(off)) ?: time }
        val dateTxt = java.text.SimpleDateFormat("d MMMM EEEE", java.util.Locale("tr")).format(cal.time)
        root.addView(label((if (off == 0) "Bugün · " else "Dün · ") + dateTxt, 13f, Look.gray).apply { setPadding(dp(18), dp(30), 0, 0) },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        // gün değiştir
        root.addView(label(if (off == 0) "dün  ›" else "bugün  ›", 13f, Look.accent).apply {
            setPadding(dp(18), dp(10), dp(18), dp(18))
            setOnClickListener { startActivity(Intent(this@StoryActivity, StoryActivity::class.java).putExtra(OFF, 1 - off)); finish() }
        }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        root.addView(label("✕", 22f, Look.gray).apply { setPadding(dp(18), dp(28), dp(18), dp(10)); setOnClickListener { finish() } },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))
        // sağa dokun: ileri, sola dokun: geri
        root.setOnTouchListener { v, e ->
            if (e.action == android.view.MotionEvent.ACTION_UP) { if (e.x < v.width * 0.3f) show(i - 1) else show(i + 1) }
            true
        }
        setContentView(root)
        show(0)
    }

    private fun show(n: Int) {
        if (n >= slides.size) { finish(); return }
        i = n.coerceAtLeast(0)
        bars.removeAllViews()
        slides.indices.forEach { k ->
            bars.addView(View(this).apply { setBackgroundColor(if (k <= i) Look.fg else Look.dim) },
                LinearLayout.LayoutParams(0, dp(3), 1f).apply { if (k < slides.size - 1) rightMargin = dp(4) })
        }
        val s = slides[i]
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(30), dp(70), dp(30), dp(50))
            background = tintBg(s.tone, 0, force = true)
        }
        col.addView(label(s.kicker, 13f, Look.textFor(s.tone)).apply { letterSpacing = 0.18f })
        if (s.big.isNotEmpty()) col.addView(label(s.big, 46f, Look.fg).apply { typeface = Look.thin; setPadding(0, dp(10), 0, dp(6)) })
        col.addView(label(s.text, 22f, Look.fg).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })
        s.extra?.invoke(col)
        if (i == slides.size - 1 && s.extra == null) col.addView(label("Kapat", 18f, Look.gray).apply { setPadding(0, dp(30), 0, 0) })
        else if (i == 0) col.addView(label("dokundukça devam eder  ›", 13f, Look.gray).apply { setPadding(0, dp(30), 0, 0) })
        holder.removeAllViews()
        holder.addView(col, FrameLayout.LayoutParams(-1, -1))
        col.alpha = 0f; col.animate().alpha(1f).setDuration(220).start()
    }

    // ---------------------------------------------------------------- sayfalar

    private fun c(k: Int) = Look.SWATCH[k].second
    private fun fmt(min: Long) = if (min >= 60) "${min / 60} sa ${min % 60} dk" else "$min dk"

    /** Ortalamaya göre "insanların yüzde kaçından az" (log-normal varsayımı, tahminî) */
    private fun betterThan(mine: Double, avg: Double): Int {
        if (mine <= 0) return 99
        val z = (ln(mine) - ln(avg * 0.85)) / 0.65
        val phi = 0.5 * (1 + erf(z / sqrt(2.0)))
        return ((1 - phi) * 100).toInt().coerceIn(1, 99)
    }

    private fun erf(x: Double): Double {
        val t = 1 / (1 + 0.3275911 * Math.abs(x))
        val y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return if (x >= 0) y else -y
    }

    private fun build() {
        val name = Db.flagStr("userName").ifEmpty { "kardeşim" }
        val granted = Usage.granted(this)
        val dayStart = Gun.startMs() - off * 86_400_000L
        val u = if (!granted) null else if (off == 0) Usage.today(this) else Usage.range(this, dayStart, Gun.startMs())
        val per = u?.perApp?.filterKeys { it != packageName } ?: emptyMap()
        val totalMin = per.values.sum() / 60_000
        fun cat(k: Int) = per.filter { Auto.kindOf(it.key) == k }.values.sum() / 60_000
        val social = cat(Auto.SOCIAL); val video = cat(Auto.VIDEO); val game = cat(Auto.GAME)
        val log = Db.logDay(Gun.key(off))
        val reels = log.optInt("reels")
        val cancels = log.optInt("cancel")
        val saved = cancels * (if (log.optInt("open") > 0) (log.optInt("min") / log.optInt("open")).coerceIn(2, 30) else 5)
        val tries = log.optInt("blockTry"); val earn = log.optInt("earn"); val acil = log.optInt("acil")
        val yk = Yol.dayKey(off)
        val o = Yol.day(yk)
        val bugun = if (off == 0) "Bugün" else "Dün"

        // 1 · açılış
        slides += Slide(c(1), if (off == 0) "BUGÜNÜN HİKÂYESİ" else "DÜNÜN HİKÂYESİ", "",
            if (off == 0) "Gün bitmeden bakalım, $name: bugün nasıl geçti?" else "Günaydın, $name. Dün nasıl geçti, birlikte bakalım; eksik kalan varsa burada tamamlarız.")

        // 2 · ekran
        if (granted) {
            val p = betterThan(totalMin.toDouble(), 244.0)
            val good = totalMin < 244
            slides += Slide(c(7), "EKRAN", fmt(totalMin),
                if (good) "$bugun telefonda geçen süre bu. Türkiye ortalaması günde ~4 saat; tahminen insanların %$p'inden daha az baktın. Maşallah."
                else "$bugun telefonda geçen süre bu. Ortalamanın (~4 saat) üstündesin. Yarın biraz daha az olsun; sana güveniyorum.")
        }
        // 3 · sosyal medya, video, oyun
        if (granted && social + video + game > 0) {
            val parts = listOfNotNull(if (social > 0) "sosyal medya ${fmt(social)}" else null, if (video > 0) "video ${fmt(video)}" else null, if (game > 0) "oyun ${fmt(game)}" else null)
            val p = betterThan(social.toDouble().coerceAtLeast(1.0), 163.0)
            slides += Slide(c(4), "DİKKAT DAĞITANLAR", fmt(social + video + game),
                parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ". " +
                    (if (social < 163) "Sosyal medyada tahminen insanların %$p'inden daha azsın." else "Sosyal medyada ortalamanın (~2 sa 43 dk) üstündesin; dikkat etmeliyiz.") +
                    (per.filter { Auto.kindOf(it.key) != Auto.NONE }.maxByOrNull { it.value }?.let { " En çok ${Apps.labelOf(this, it.key)}." } ?: ""))
        } else if (granted) slides += Slide(c(0), "DİKKAT DAĞITANLAR", "0 dk", "Bugün sosyal medya, video ve oyuna hiç girmedin. Bu nadir bir gün; tadını çıkar.")
        // 4 · kısa video
        if (reels > 0) slides += Slide(c(6), "KISA VİDEO", "$reels",
            "$bugun $reels kısa video kaydırdın; yaklaşık ${fmt((reels / 3).toLong().coerceAtLeast(1))}. " +
                if (reels > 60) "Birbirine bağlanmayan parçalar dikkati yorar. Yarın yarısı olsun mu?" else "Çok değil; ama sıfır en güzeli.")
        // 5 · direnç: vazgeçme, engel, kazanılan izin
        if (cancels + tries + earn > 0) {
            val t = buildString {
                if (cancels > 0) append("Bekleme ekranında $cancels kez vazgeçtin" + (if (saved > 0) ", ~$saved dk kazandın" else "") + ". Allah bereket versin. ")
                if (tries > 1) append("Engel ekranına $tries kez geldin; el alışkanlıkla uzanıyor. ")
                if (earn > 0) append("$earn kez hakkını zikir ya da Kur'anla kazandın. ")
                if (acil > 0) append("$acil kez \"acil\" dedin; gerçekten acil miydi, bir düşün.")
            }
            slides += Slide(c(0), "İRADE", if (cancels > 0) "$cancels" else "", t.trim())
        }
        // 6 · dün gece
        if (granted) runCatching {
            val end = Gun.startMs() - (if (off == 0) 0L else 0L); val start = end - 6 * 3_600_000L
            val r = Usage.range(this, start, end)
            var lastH = -1
            for ((pkg, arr) in r.appHours) if (Auto.kindOf(pkg) != Auto.NONE) for (hh in arr.indices) if (arr[hh] > 60_000L && (hh <= 5 || hh >= 23)) {
                val ord = if (hh >= 23) hh - 24 else hh
                if (lastH == -1 || ord > (if (lastH >= 23) lastH - 24 else lastH)) lastH = hh
            }
            if (lastH >= 0 && (lastH <= 5 || lastH >= 23)) slides += Slide(c(7), "DÜN GECE", "%02d:00".format(lastH),
                "Dün gece bu saatte hâlâ dikkat dağıtıcılardaydın. Geç yatmak sabah namazını ve günü zorlaştırıyor. Bu gece biraz daha erken?")
        }
        // 7 · namaz (eksik varsa hemen işaretle)
        if (Db.featYol && Yol.on("namaz")) {
            val farz = (0..4).count { o.optBoolean("f$it") }
            val missing = (0..4).filter { Ahiret.vakitOn(it) && !o.optBoolean("f$it") }
            slides += Slide(c(0), "NAMAZ", "$farz / 5",
                if (farz == 5) "Beş vakit tam. Allah kabul etsin."
                else "Kıldığın vakte dokun, işaretlensin; yanlış dokunduysan bir daha dokun, geri alınır." +
                    if (missing.any { o.optBoolean("q$it") }) " Kazaya yazılmış ama kıldıysan dokunman yeter." else "") { col ->
                // beş vakit, açık-kapalı: işaretli ● / boş ○; kazaya kalmış olanın yanında "kaza"
                val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, 0) }
                for (v in 0..4) if (Ahiret.vakitOn(v)) {
                    lateinit var b: TextView
                    fun paint() {
                        val d = Yol.day(yk)
                        b.text = (if (d.optBoolean("f$v")) "●  " else "○  ") + VAKIT[v] + if (!d.optBoolean("f$v") && d.optBoolean("q$v")) "   · kaza" else ""
                        b.alpha = if (d.optBoolean("f$v")) 1f else 0.75f
                    }
                    b = chip("") { _ ->
                        val d = Yol.day(yk)
                        when {
                            d.optBoolean("f$v") -> Yol.edit(yk) { it.remove("f$v") }     // geri al
                            d.optBoolean("q$v") -> Yol.unKaza(yk, v)                    // kılmıştı: kazayı düş
                            else -> Yol.edit(yk) { it.put("f$v", true) }
                        }
                        buzz(); paint()
                    }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(6) }
                    paint(); row.addView(b)
                }
                col.addView(row)
            }
            // kaza borcu: kıldıkça düş, yanlışsa geri al
            val kaza = Db.flagInt("kaza")
            if (kaza > 0) slides += Slide(c(0), "KAZA", "$kaza", "Kaza borcun. Kıldıkça düş; Allah kolaylık versin.") { col ->
                lateinit var t: TextView
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
                row.addView(chip("Bir kaza kıldım (−1)") { _ -> Db.setFlagInt("kaza", (Db.flagInt("kaza") - 1).coerceAtLeast(0)); t.text = "Kalan: ${Db.flagInt("kaza")}"; buzz() })
                row.addView(chip("Geri al (+1)") { _ -> Db.setFlagInt("kaza", Db.flagInt("kaza") + 1); t.text = "Kalan: ${Db.flagInt("kaza")}"; buzz() })
                t = label("Kalan: $kaza", 16f, Look.gray).apply { setPadding(0, dp(10), 0, 0) }
                col.addView(row); col.addView(t)
            }
        }
        // 8 · ibadet ve ilim
        if (Db.featYol) {
            val parts = ArrayList<String>()
            if (Yol.on("kuran")) parts += "${o.optInt("kuran")} sayfa Kur'an"
            if (Yol.on("meal")) o.optInt("meal").takeIf { it > 0 }?.let { parts += "$it sayfa meal" }
            if (Yol.on("zikir")) { val zs = Yol.zikirItems().withIndex().sumOf { (k, _) -> o.optInt("z$k") }; if (zs > 0) parts += "$zs zikir" }
            parts += if (o.optBoolean("dua")) "dua ettin" else "dua işaretlenmedi"
            if (Yol.on("hadis") && o.optBoolean("hadis")) parts += "günün hadisini okudun"
            if (Yol.on("kitap")) o.optInt("kitap").takeIf { it > 0 }?.let { parts += "$it sayfa kitap" }
            slides += Slide(c(2), "AHİRET YOLU", "", parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ". " +
                if (!o.optBoolean("dua")) "Gün bitmeden iki dakika dua: en kısa yol O'na." else "Az ama devamlı; Allah'a en sevimli amel budur.") { col ->
                if (!o.optBoolean("dua")) col.addView(chip("○  Dua ettim") { b ->
                    val on = !Yol.day(yk).optBoolean("dua")
                    Yol.edit(yk) { if (on) it.put("dua", true) else it.remove("dua") }
                    b.text = if (on) "●  Dua ettim · Allah kabul etsin" else "○  Dua ettim"; buzz()
                })
            }
        }
        // 9 · seri
        if (granted) {
            val st = Stats.streak(this)
            if (st >= 2) slides += Slide(c(3), "SERİ", "$st gün", "Üst üste $st gündür sınırında kaldın. Ben de olsam böyle yapardım; bırakma.")
        }
        // 10 · yarın için tek niyet
        val niyet = listOf("Daha erken yatmak", "Güne telefonsuz başlamak", "Sosyal medyayı yarıya indirmek", "Bir kardeşimin halini sormak", "Kur'an'a sabah başlamak")
        slides += Slide(c(5), if (off == 0) "YARIN" else "BUGÜN", "", (Smart.myWhy().takeIf { it.isNotEmpty() }?.let { "Kendi sözün: “$it”\n\n" } ?: "") +
            if (off == 0) "Yarın için tek bir niyet seç; sabah sana hatırlatayım." else "Bugün için tek bir niyet seç.") { col ->
            for (t in niyet) col.addView(chip(t) { _ ->
                Db.setFlagStr("niyetYarin", Gun.key(if (off == 0) -1 else 0) + "|" + t); buzz(); toast("Niyet: $t · inşallah"); finish()
            }.apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(8) })
        }
        if (off == 0) Db.setFlagStr("storySeen", Db.today())
    }

    private val VAKIT = arrayOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")

    /** Hikâyede dokunulabilir düğme (sayfa geçişini tetiklemez) */
    private fun chip(t: String, onClick: (TextView) -> Unit): TextView = label(t, 16f, Look.fg).apply {
        background = cardBg(20); setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) }
        setOnClickListener { onClick(this) }
    }

    companion object {
        const val OFF = "off"
        fun open(ctx: Context) = ctx.startActivity(Intent(ctx, StoryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
