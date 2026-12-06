package com.humam.sade

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Ahiret Yolum anketi: sayfa sayfa birkaç soru, sonunda kişiye göre plan.
 * Plan yavaş yavaş artar; her adım kullanıcının onayıyla eklenir (Ahiret.suggestion).
 */
class AhiretActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var nextBtn: TextView
    private lateinit var backBtn: TextView
    private lateinit var progress: LinearLayout

    // cevaplar
    private var namaz = -1
    private var startAll = true
    private var startSet = 1 or 16          // varsayılan: sabah ve yatsı
    private var read = -1
    private var minutes = 15
    private val areas = LinkedHashSet<String>()

    private val pages = mutableListOf<() -> Unit>()
    private var idx = 0
    private val M = -1; private val W = -2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(14), dp(22), dp(14)); setBackgroundColor(Look.bg) }
        progress = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(progress, LinearLayout.LayoutParams(M, dp(3)))
        scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(22), 0, dp(24)) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(M, 0, 1f))
        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        backBtn = button("Geri", false) { go(idx - 1) }
        nextBtn = button("Başla", true) { go(idx + 1) }
        foot.addView(backBtn, LinearLayout.LayoutParams(0, dp(54), 1f).apply { rightMargin = dp(10) })
        foot.addView(nextBtn, LinearLayout.LayoutParams(0, dp(54), 2f))
        root.addView(foot)
        setContentView(root)
        // mevcut ayarlar varsayılan olsun (planı yeniden kurarken)
        if (Ahiret.done) {
            namaz = Yol.num("ayNamaz", 0); read = Yol.num("ayRead", 0); minutes = Yol.num("ayMin", 15)
            Ahiret.AREAS.forEach { (k, _, _) -> if (Yol.on(k)) areas += k }
            startSet = Ahiret.namazSet; startAll = startSet == 31
        }
        buildPages()
        go(0)
    }

    override fun onBack() { if (idx > 0) go(idx - 1) else finish() }

    private fun buildPages() {
        pages.clear()
        pages += ::pIntro
        pages += ::pNamaz
        if (namaz >= 2) pages += ::pStart
        pages += ::pRead
        pages += ::pTime
        pages += ::pAreas
        pages += ::pPlan
    }

    private fun go(i: Int) {
        if (i < 0) { finish(); return }
        // cevapsız ilerleme yok
        if (i > idx) {
            val cur = pages[idx]
            if (cur == ::pNamaz && namaz < 0) { toast("Birini seç"); return }
            if (cur == ::pRead && read < 0) { toast("Birini seç"); return }
            if (cur == ::pStart && !startAll && startSet == 0) { toast("En az bir vakit seç"); return }
        }
        buildPages()
        if (i >= pages.size) { finishPlan(); return }
        idx = i
        body.removeAllViews()
        progress.removeAllViews()
        for (k in pages.indices) progress.addView(View(this).apply { setBackgroundColor(if (k <= idx) Look.accent else Look.dim) },
            LinearLayout.LayoutParams(0, M, 1f).apply { if (k < pages.size - 1) rightMargin = dp(3) })
        pages[idx]()
        backBtn.text = if (idx == 0) "Sonra" else "Geri"
        nextBtn.text = when (idx) { 0 -> "Başla"; pages.size - 1 -> "Bu planla başla"; else -> "İleri" }
        scroll.scrollTo(0, 0)
    }

    // ================================================================ sayfalar

    private fun pIntro() {
        h1("Ahiret Yolum")
        p("Bu telefonu ahiretin için en faydalı şekilde kullanman için küçük ama devamlı adımlar.")
        p("Birkaç soru soracağım. Plan sana göre kurulur ve yavaş yavaş artar: bir hafta iyi gidersen bir adım eklemeyi öneririm, zorlanırsan hafifletmeyi. Senin onayın olmadan hiçbir şey değişmez.")
        quote(Ahiret.DEVAM)
        if (Ahiret.done) note("Planını yeniden kuruyorsun; kayıtların (namaz, Kur'an, hatim) silinmez.")
    }

    private fun pNamaz() {
        h1("Namaz")
        p("Hesabın ilk sorulacağı amel. Bugün neredesin? Dürüst cevap, sana uygun planı kurar.")
        choices(listOf("Beş vakti düzenli kılıyorum", "Kılıyorum ama bazen kaçırıyorum", "Cuma ve bayramlarda kılıyorum", "Kılmıyorum ama başlamak istiyorum"), namaz) { namaz = it }
    }

    private fun pStart() {
        h1("Namaza başlamak")
        quote(Ahiret.HESAP)
        p("Nasıl başlayalım?")
        val vakitBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        choices(listOf("Beş vaktin hepsiyle başla", "Birkaç vakitle başla, her hafta bir vakit ekleyelim"), if (startAll) 0 else 1) { w ->
            startAll = w == 0; vakitBox.visibility = if (startAll) View.GONE else View.VISIBLE
        }
        vakitBox.visibility = if (startAll) View.GONE else View.VISIBLE
        vakitBox.addView(label("Hangi vakitlerle başlayalım?", 15f, Look.gray).apply { setPadding(0, dp(16), 0, dp(6)) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..4) row.addView(chip(Rehber.VAKIT[i], startSet and (1 shl i) != 0) { on -> startSet = if (on) startSet or (1 shl i) else startSet and (1 shl i).inv() },
            LinearLayout.LayoutParams(0, W, 1f).apply { rightMargin = dp(4) })
        vakitBox.addView(row)
        body.addView(vakitBox)
        note("Beş vakit de farzdır. Bu, alışmak için bir başlangıç adımıdır; kılamadıklarını kaza etmeye niyet et. Namaz kılmayı bilmiyorsan Ahiret Yolum'da \"Namaz nasıl kılınır\" bölümünde adım adım anlatılıyor.")
        body.addView(label("Namaz nasıl kılınır  ›", 16f, Look.accent).apply { setPadding(0, dp(12), 0, 0); setOnClickListener { buzz(); startActivity(Intent(this@AhiretActivity, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "namaz")) } })
    }

    private fun pRead() {
        h1("Kur'an")
        p("Kur'an'ı Arapçasından okuyabiliyor musun?")
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        choices(listOf("Okuyabiliyorum", "Öğreniyorum", "Okuyamıyorum"), read) { read = it; info.visibility = if (it >= 1) View.VISIBLE else View.GONE }
        info.visibility = if (read >= 1) View.VISIBLE else View.GONE
        info.addView(label("Kur'an en sağlam şekilde bir hocadan, yüz yüze öğrenilir; bunu uygulama yapamaz. Yakınındaki caminin imamına ya da müftülüğün Kur'an kursuna sor. O zamana kadar mealinden, anlayarak oku.", 15f).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(16), 0, 0) })
        info.addView(label("İstanbul Alibeyköy'deysen İDADER'e yaz: Instagram'da \"İDADER Alibeyköy\" ya da WhatsApp.", 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(10), 0, 0) })
        info.addView(label("WhatsApp'tan yaz  ›", 16f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener { buzz(); safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/905355589122?text=" + Uri.encode("Selamün aleyküm, Kur'an öğrenmek istiyorum."))))}
        })
        info.addView(label("“${Ahiret.CEMAAT.first}” (${Ahiret.CEMAAT.second}). Yalnız yürünmez: bir camiye, bir sohbete, bir kardeşe bağlan.", 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(14), 0, 0) })
        body.addView(info)
    }

    private fun pTime() {
        h1("Vakit")
        p("Telefonda geçen vaktinden günde ne kadarını buna ayırabilirsin? Az ama devamlı olan, çok ama yarım kalandan iyidir.")
        val opts = listOf(5, 15, 30, 60)
        choices(opts.map { if (it < 60) "$it dakika" else "1 saat ve üzeri" }, opts.indexOf(minutes).coerceAtLeast(0)) { minutes = opts[it] }
    }

    private fun pAreas() {
        h1("Neler olsun?")
        p("İstediklerini seç. Hepsi birden açılmaz: vaktine göre birkaçıyla başlar, gerisi sırası gelince önerilir.")
        if (areas.isEmpty()) {
            areas += listOf("meal", "zikir", "hadis", "sunnetler")
            if (namaz <= 1) areas += "sunnet"
            if (read == 0) areas += "kuran"
        }
        for ((k, t, sub) in Ahiret.AREAS) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12))
                fun paint() { background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (k in areas) Look.card else 0); setStroke(dp(1), if (k in areas) Look.accent else Look.dim) } }
                paint()
                addView(label((if (k in areas) "✓  " else "") + t, 16f))
                addView(label(sub, 13f, Look.gray))
                setOnClickListener {
                    buzz(); if (k in areas) areas -= k else areas += k
                    (getChildAt(0) as TextView).text = (if (k in areas) "✓  " else "") + t; paint()
                }
            }
            body.addView(row, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
        }
    }

    private fun answers() = Ahiret.Answers(namaz, startAll, startSet, read, minutes,
        Ahiret.AREAS.map { it.first }.filter { it in areas })

    private fun pPlan() {
        val a = answers()
        val (start, later) = Ahiret.plan(a)
        h1("Planın")
        p("Bununla başlıyoruz:")
        for (k in start) body.addView(label("•  " + when (k) {
            "namaz" -> if (a.namaz >= 2 && !a.startAll) "Namaz: " + (0..4).filter { a.startSet and (1 shl it) != 0 }.joinToString(", ") { Rehber.VAKIT[it] } + " (her hafta bir vakit eklenir)" else "Beş vakit namaz"
            "kuran" -> "Kur'an: günde ${when { minutes <= 5 -> 1; minutes <= 15 -> 2; minutes <= 30 -> 4; else -> 10 }} sayfa"
            "meal" -> "Meal: günde ${when { minutes <= 15 -> 1; minutes <= 30 -> 2; else -> 5 }} sayfa"
            else -> Ahiret.nameOf(k)
        }, 17f).apply { setPadding(0, dp(8), 0, 0) })
        if (later.isNotEmpty()) {
            p("Sırası gelince önereceğim:")
            body.addView(label(later.joinToString(" · ") { Ahiret.nameOf(it) }, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })
        }
        note("Her hafta ilerlemene bakacağım: iyi gidiyorsa bir adım eklemeyi, zorlanıyorsan hafifletmeyi önereceğim. İşaretlemediğin vakitleri bildirimle soracağım; kıldıysan bir dokunuşla işaretlersin.")
        quote(Ahiret.NAFILE)
    }

    private fun finishPlan() {
        Ahiret.apply(answers())
        Tips.enablePage(MainActivity.P_YOL)
        toast("Ahiret Yolum hazır")
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    // ================================================================ yardımcılar

    private fun h1(t: String) = body.addView(label(t, 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    private fun p(t: String) = body.addView(label(t, 16f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(12), 0, 0) })
    private fun note(t: String) = body.addView(label(t, 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(16), 0, 0) })
    private fun quote(q: Pair<String, String>) = body.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = cardBg()
        addView(label("“${q.first}”", 15f).apply { setLineSpacing(0f, 1.35f) })
        addView(label("— ${q.second}", 12f, Look.gray).apply { setPadding(0, dp(6), 0, 0) })
    }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(16) })

    private fun choices(items: List<String>, sel: Int, onPick: (Int) -> Unit) {
        val views = ArrayList<TextView>()
        fun paint(i: Int, v: TextView, on: Boolean) {
            v.background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (on) Look.card else 0); setStroke(dp(1), if (on) Look.accent else Look.dim) }
            v.text = (if (on) "✓  " else "") + items[i]
        }
        items.forEachIndexed { i, t ->
            val v = label(t, 16f).apply { setPadding(dp(16), dp(15), dp(16), dp(15)) }
            views += v
            paint(i, v, i == sel)
            v.setOnClickListener { buzz(); views.forEachIndexed { j, x -> paint(j, x, j == i) }; onPick(i) }
            body.addView(v, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
        }
    }

    private fun chip(t: String, on0: Boolean, onChange: (Boolean) -> Unit): TextView {
        var on = on0
        return label(t, 14f, if (on) Color.WHITE else Look.fg).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
            fun paint() { setTextColor(if (on) Color.WHITE else Look.fg); background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } } }
            paint()
            setOnClickListener { buzz(); on = !on; paint(); onChange(on) }
        }
    }

    private fun button(t: String, primary: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 16f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else Look.fg)
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); if (primary) setColor(Look.accent) else { setColor(Look.card); setStroke(dp(1), Look.cardStroke) } }
        setOnClickListener { buzz(); onClick() }
    }
}
