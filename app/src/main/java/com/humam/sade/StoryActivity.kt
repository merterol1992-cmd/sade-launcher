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
        val root = FrameLayout(this).apply { rootBg() }
        holder = FrameLayout(this)
        root.addView(holder, FrameLayout.LayoutParams(-1, -1))
        bars = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(14), dp(14), dp(14), 0) }
        root.addView(bars, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        // hangi günün hikâyesi: her zaman görünür
        val cal = java.util.Calendar.getInstance().apply { time = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(Gun.key(off)) ?: time }
        val dateTxt = java.text.SimpleDateFormat("d MMMM EEEE", Dil.yerel).format(cal.time)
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
            if (e.action == android.view.MotionEvent.ACTION_UP && !(ozetli && i == 0)) { if (e.x < v.width * 0.3f) show(i - 1) else show(i + 1) }
            true
        }
        setContentView(root)
        show(0)
    }

    /** İlk ekran gün özeti mi: orada dokunmak sayfa çevirmez, ayrıntılar isteyene */
    private var ozetli = false
    private fun show(n: Int) {
        if (n >= slides.size) { finish(); return }
        i = n.coerceAtLeast(0)
        bars.removeAllViews(); bars.visibility = if (ozetli && i == 0) View.INVISIBLE else View.VISIBLE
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
        if (i == slides.size - 1 && s.extra == null && !(ozetli && i == 0)) col.addView(label("Kapat", 18f, Look.gray).apply { setPadding(0, dp(30), 0, 0) })
        else if (i == 0 && !ozetli) col.addView(label("dokundukça devam eder  ›", 13f, Look.gray).apply { setPadding(0, dp(30), 0, 0) })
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
        val granted = Usage.granted(this)
        val dayStart = Gun.startMs() - off * 86_400_000L
        val u = if (!granted) null else if (off == 0) Usage.today(this) else Usage.range(this, dayStart, Gun.startMs())
        val per = u?.perApp?.filterKeys { it != packageName } ?: emptyMap()
        val totalMin = per.values.sum() / 60_000
        fun cat(k: Int) = per.filter { Auto.kindOf(it.key) == k }.values.sum() / 60_000
        val social = cat(Auto.SOCIAL); val video = cat(Auto.VIDEO); val game = cat(Auto.GAME)
        val log = Db.logDay(Gun.key(off))
        val reels = Reels.adet(log)
        val cancels = log.optInt("cancel")
        val saved = cancels * (if (log.optInt("open") > 0) (log.optInt("min") / log.optInt("open")).coerceIn(2, 30) else 5)
        val tries = log.optInt("blockTry"); val earn = log.optInt("earn"); val acil = log.optInt("acil")
        val yk = Yol.dayKey(off)
        val o = Yol.day(yk)
        val bugun = if (off == 0) "Bugün" else "Dün"

        // 1 · açılış
        val oz = GunSonu.ozet(this, off)
        if (oz != null) { ozetli = true; ozetSayfasi(oz) } else slides += Slide(c(1), if (off == 0) "BUGÜNÜN HİKÂYESİ" else "DÜNÜN HİKÂYESİ", "",
            if (off == 0) Hitap.fmt("Gün bitmeden bakalım{,h}: bugün nasıl geçti?") else Hitap.fmt("Günaydın{,h}. Dün nasıl geçti, birlikte bakalım; eksik kalan varsa burada tamamlarız."))

        // 2 · ekran
        if (granted) {
            val p = betterThan(totalMin.toDouble(), 244.0)
            val good = totalMin < 244
            slides += Slide(c(7), "EKRAN", fmt(totalMin),
                if (good) "$bugun telefonda geçen süre bu. Bağlam için: Türkiye'de günlük telefon ortalaması ~4 saat; tahminen insanların %$p'inden daha az baktın. Maşallah."
                else "$bugun telefonda geçen süre bu. Ortalamanın (~4 saat) üstündesin. Yarın biraz daha az olsun; sana güveniyorum.")
        }
        // 3 · sosyal medya, video, oyun
        if (granted && social + video + game > 0) {
            val parts = listOfNotNull(if (social > 0) "sosyal medya ${fmt(social)}" else null, if (video > 0) "video ${fmt(video)}" else null, if (game > 0) "oyun ${fmt(game)}" else null)
            // asıl ölçü kişinin kendi hedefi; Türkiye ortalaması yalnızca bağlam (Digital 2026: haftada 25 sa 4 dk ≈ günde 3 sa 35 dk)
            val dist = social + video + game
            val target = runCatching { if (Smart.current != null) Smart.profile.socialMin else 0 }.getOrDefault(0)
            val own = if (target > 0) {
                if (dist <= target) "Hedefin ${fmt(target.toLong())}; içinde kaldın, maşallah. "
                else "Hedefin ${fmt(target.toLong())}; ${fmt(dist - target)} fazla. Yarın hedefe dönelim. "
            } else ""
            val ctx = if (social < 215) "Bağlam için: Türkiye'de sosyal medya ortalaması günde ~3 sa 35 dk." else "Sosyal medyada Türkiye ortalamasının (~3 sa 35 dk) da üstündesin; dikkat etmeliyiz."
            slides += Slide(c(4), "DİKKAT DAĞITANLAR", fmt(dist),
                parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ". " + own + ctx +
                    (per.filter { Auto.kindOf(it.key) != Auto.NONE }.maxByOrNull { it.value }?.let { " En çok ${Apps.labelOf(this, it.key)}." } ?: ""))
        } else if (granted) slides += Slide(c(0), "DİKKAT DAĞITANLAR", "0 dk", "Bugün sosyal medya, video ve oyuna hiç girmedin. Bu nadir bir gün; tadını çıkar.")
        // 4 · kısa video
        if (reels > 0) slides += Slide(c(6), "KISA VİDEO", "$reels",
            "$bugun $reels kısa video kaydırdın; yaklaşık ${fmt((Reels.sureMs(log) / 60_000).coerceAtLeast(1))}. " +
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
        // 7 · namaz: her vakit için açıkça "Kıldım" / "Kılamadım"
        if (Db.featYol && Yol.on("namaz") && Mazeret.count(o) < 5) {
            val farz = (0..4).count { o.optBoolean("f$it") }
            slides += Slide(c(0), "NAMAZ", "$farz / 5",
                if (farz == 5) "Beş vakit tam. Allah kabul etsin."
                else "Her vaktin yanında durumu yazıyor. Kıldıysan \"Kıldım\"a bas; kılamadıysan \"Kılamadım\" de, kazaya yazılır. Yanlış bastıysan öbürüne bas, düzelir.") { col ->
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, 0) }
                for (v in 0..4) if (Ahiret.vakitOn(v) && !o.optBoolean("m$v")) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
                    val st = label("", 16f, Look.fg)
                    lateinit var yes: TextView; lateinit var no: TextView
                    fun paint() {
                        val d = Yol.day(yk)
                        val kil = d.optBoolean("f$v"); val kz = d.optBoolean("q$v")
                        st.text = VAKIT[v] + "\n" + when { kil -> "kılındı ✓"; kz -> "kazaya kaldı"; else -> "işaretlenmedi" }
                        st.setTextColor(if (kil) Look.fg else Look.gray)
                        yes.alpha = if (kil) 1f else 0.55f; no.alpha = if (kz && !kil) 1f else 0.55f
                    }
                    yes = chip("Kıldım") { _ ->
                        val d = Yol.day(yk)
                        if (d.optBoolean("q$v")) Yol.unKaza(yk, v) else Yol.edit(yk) { it.put("f$v", true) }
                        buzz(); paint()
                    }
                    no = chip("Kılamadım") { _ ->
                        val d = Yol.day(yk)
                        Yol.edit(yk) { it.remove("f$v"); if (!d.optBoolean("q$v")) it.put("q$v", true) }
                        if (!d.optBoolean("q$v")) Db.setFlagInt("kaza", Db.flagInt("kaza") + 1)
                        buzz(); paint()
                    }
                    row.addView(st, LinearLayout.LayoutParams(0, -2, 1f)); row.addView(yes); row.addView(no)
                    paint(); box.addView(row)
                }
                col.addView(box)
            }
            // kaza borcu: kıldıkça düş, yanlışsa geri al
            val kaza = Db.flagInt("kaza")
            if (kaza > 0 && Yol.kazaGor) slides += Slide(c(0), "KAZA", "$kaza", "Kaza borcun bu kadar vakit. Bir kaza namazı kıldıysan \"Bir kaza kıldım\" de; yanlış bastıysan \"Geri al\".") { col ->
                lateinit var t: TextView
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
                row.addView(chip("Bir kaza kıldım") { _ -> Db.setFlagInt("kaza", (Db.flagInt("kaza") - 1).coerceAtLeast(0)); t.text = "Kalan: ${Db.flagInt("kaza")} vakit"; buzz() })
                row.addView(chip("Geri al") { _ -> Db.setFlagInt("kaza", Db.flagInt("kaza") + 1); t.text = "Kalan: ${Db.flagInt("kaza")} vakit"; buzz() })
                t = label("Kalan: $kaza vakit", 16f, Look.gray).apply { setPadding(0, dp(10), 0, 0) }
                col.addView(row); col.addView(t)
            }
        }

        // 8 · Ahiret Yolu: planladıkların; yapılan ✓, yapılmayanı buradan işaretle
        if (Db.featYol) {
            class Item(val name: String, val done: () -> Boolean, val set: (Boolean) -> Unit, val detail: () -> String)
            fun num(key: String, goal: Int, unit: String) = Item("", { Yol.day(yk).optInt(key) >= goal }, { on ->
                Yol.edit(yk) { d ->
                    if (on) { d.put("${key}_prev", d.optInt(key)); d.put(key, maxOf(goal, d.optInt(key))) }
                    else d.put(key, d.optInt("${key}_prev").coerceAtMost(goal - 1).coerceAtLeast(0))
                }
            }, { "${Yol.day(yk).optInt(key)} / $goal $unit" })
            fun flag(key: String) = Item("", { Yol.day(yk).optBoolean(key) }, { on -> Yol.edit(yk) { d -> if (on) d.put(key, true) else d.remove(key) } }, { "" })
            val items = ArrayList<Pair<String, Item>>()
            if (Yol.on("kuran")) items += "Kur'an" to num("kuran", Yol.kuranGoal, "sayfa")
            if (Yol.on("meal")) items += "Meal" to num("meal", Yol.mealGoal, "sayfa")
            items += "Dua" to flag("dua")
            if (Yol.on("hadis")) items += "Günün hadisi" to flag("hadis")
            if (Yol.on("kitap")) items += "Kitap" to num("kitap", Yol.kitapGoal, "sayfa")
            if (Yol.on("arapca")) items += "Günün Arapçası" to flag("arapca")
            if (Yol.on("ezber")) items += "Ezber tekrarı" to flag("ezber")
            val doneN = items.count { it.second.done() }
            slides += Slide(c(2), if (off == 0) "BUGÜN YAPTIKLARIN" else "DÜN YAPTIKLARIN", "$doneN / ${items.size}",
                "Planındakiler aşağıda. Yaptıysan ama işaretlemeyi unuttuysan \"Yaptım\"a bas; yanlışsa \"Yapmadım\".") { col ->
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, 0) }
                for ((nm, it) in items) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5)) }
                    val st = label("", 16f, Look.fg)
                    lateinit var yes: TextView; lateinit var no: TextView
                    fun paint() {
                        val d = it.done()
                        st.text = nm + "\n" + (if (d) "yapıldı ✓" else "yapılmadı") + it.detail().let { x -> if (x.isNotEmpty()) "  · $x" else "" }
                        st.setTextColor(if (d) Look.fg else Look.gray)
                        yes.alpha = if (d) 1f else 0.55f; no.alpha = if (d) 0.55f else 1f
                    }
                    yes = chip("Yaptım") { _ -> if (!it.done()) it.set(true); buzz(); paint() }
                    no = chip("Yapmadım") { _ -> if (it.done()) it.set(false); buzz(); paint() }
                    row.addView(st, LinearLayout.LayoutParams(0, -2, 1f)); row.addView(yes); row.addView(no)
                    paint(); box.addView(row)
                }
                col.addView(box)
            }
        }

        // 10 · seri
        if (granted) {
            // geçmiş günün hikâyesinde bugün sayılmaz
            val st = if (off == 0) Stats.streak(this) else Stats.baseStreak(this)
            if (st >= 2) slides += Slide(c(3), "TELEFON SÜRESİ", "$st gün", "$st gündür üst üste günlük süre sınırını aşmadın: sosyal medya, video ve oyunda kendi hakkının içinde kaldın. Böyle devam.")
        }

        // 11 · niyet: seçili olan görünür, değiştirilebilir
        val niyet = listOf("Daha erken yatmak", "Güne telefonsuz başlamak", "Sosyal medyayı yarıya indirmek", "Bir kardeşimin halini sormak", "Kur'an'a sabah başlamak")
        val nKey = Gun.key(if (off == 0) -1 else 0)
        // tek kaynak: Ahiret Yolum'daki günün niyeti (eski kayıt yedek olarak okunur)
        val curNiyet = Yol.niyet(Yol.day(nKey)).ifEmpty { null }
            ?: Db.flagStr("niyetYarin").split('|').takeIf { it.size == 2 && it[0] == nKey }?.get(1)
        val setNiyet = { t: String -> Yol.edit(nKey) { it.put("niyet", t); it.remove("niyetOk") }; Db.setFlagStr("niyetYarin", "$nKey|$t") }
        slides += Slide(c(5), if (off == 0) "YARIN" else "BUGÜN", "", (Smart.myWhy().takeIf { it.isNotEmpty() }?.let { "Kendi sözün: “$it”\n\n" } ?: "") +
            (if (curNiyet != null) "Niyetin: $curNiyet. İstersen değiştir." else if (off == 0) "Yarın için tek bir niyet seç; sabah sana hatırlatayım." else "Bugün için tek bir niyet seç.")) { col ->
            val chips = ArrayList<TextView>()
            var ownChip: TextView? = null
            for (t in niyet) {
                val ch = chip((if (t == curNiyet) "●  " else "○  ") + t) { b ->
                    setNiyet(t); buzz()
                    chips.forEach { x -> x.text = "○  " + x.tag }
                    ownChip?.text = "✎  Kendim yazayım"
                    b.text = "●  $t"; toast("Niyet: $t · inşallah")
                }.apply { tag = t; (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(8) }
                chips += ch; col.addView(ch)
            }
            val own = curNiyet?.takeIf { it !in niyet }
            ownChip = chip(if (own != null) "●  $own" else "✎  Kendim yazayım") { b ->
                ask("Niyetin", own ?: "") { t ->
                    val v = t.trim(); if (v.isEmpty()) return@ask
                    setNiyet(v); buzz()
                    chips.forEach { x -> x.text = "○  " + x.tag }
                    b.text = "●  $v"; toast("Niyet: $v · inşallah")
                }
            }.apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(8) }
            col.addView(ownChip)
        }
        if (off == 0) Db.setFlagStr("storySeen", Db.today()) else Db.setFlagStr("storySeenPrev", Gun.key(1))
    }

    /** Gün özeti: bir sayı, en çok üç cümle, yarın için en çok bir öneri; gerisi "Ayrıntılar"da */
    private fun ozetSayfasi(o: GunSonu.Ozet) {
        slides += Slide(c(1), if (off == 0) "BUGÜN TELEFONDA" else "DÜN TELEFONDA", GunSonu.dur(o.dk), GunSonu.cumleler(o, off).joinToString("\n")) { col ->
            runCatching { GunSonu.oneri(this, o, off) }.getOrNull()?.let { x -> col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = KartPage.round(this@StoryActivity, 18, Look.card, Look.accent); setPadding(dp(18), dp(14), dp(18), dp(14))
                addView(label(x.soru, 18f, Look.fg).apply { setLineSpacing(0f, 1.25f); setPadding(0, 0, 0, dp(12)) }); val kart = this
                fun bitti(t: String) { kart.removeAllViews(); kart.addView(label(t, 17f, Look.gray)) }
                addView(LinearLayout(this@StoryActivity).apply { addView(chip(x.evet) { x.yap(this@StoryActivity); GunSonu.sustur(x.k, 5); buzz(); bitti("Tamam. Hayırlı olsun.") }); addView(chip("Şimdi değil") { GunSonu.sustur(x.k); buzz(); bitti("Peki, böyle kalsın.") }) })
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) }) }
            fun bag(t: String, f: () -> Unit) = col.addView(label(t, 16f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setOnClickListener { buzz(); f() } }, LinearLayout.LayoutParams(-1, -2))
            col.addView(View(this), LinearLayout.LayoutParams(1, dp(14)))
            val g = Yol.day(Yol.dayKey(off)); val eksik = if (Db.featYol && Yol.on("namaz")) (0..4).count { Ahiret.vakitOn(it) && !g.optBoolean("m$it") && !g.optBoolean("f$it") && !g.optBoolean("q$it") } else 0
            if (eksik > 0 && off == 1) slides.indexOfFirst { it.kicker == "NAMAZ" }.takeIf { it > 0 }?.let { n -> bag("$eksik vakit namaz işaretlenmedi  ›") { show(n) } }
            if (Db.featYol && off == 0) bag("Bahçem bugün  ›") { Avlu.ac(this, "gunsonu") }
            if (slides.size > 1) bag("Ayrıntılar  ›") { show(1) }
            bag("Kapat") { finish() }
        }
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
