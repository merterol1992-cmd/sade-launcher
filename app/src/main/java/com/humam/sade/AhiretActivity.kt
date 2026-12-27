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
    private var level = -1
    private var read = -1
    private val status = HashMap<String, Int>()      // 0 yapıyorum · 1 henüz değil · 2 dışarıda
    private val goals = HashMap<String, Int>()

    private val pages = mutableListOf<() -> Unit>()
    private var idx = 0
    private val M = -1; private val W = -2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(14), dp(22), dp(14)); rootBg() }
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
        // veli PIN'i açıksa Ahiret Yolum ayarları da velinin
        if (Db.pinOn && !Veli.parentNow()) { root.visibility = android.view.View.INVISIBLE; withParent("Ahiret Yolum ayarları", onCancel = { finish() }) { root.visibility = android.view.View.VISIBLE } }
        // mevcut ayarlar varsayılan olsun (planı yeniden kurarken)
        if (Ahiret.done) {
            level = Ahiret.level; read = Yol.num("ayRead", 0)
            val out = Ahiret.out()
            for (it in Ahiret.ITEMS) status[it.key] = if (Yol.on(it.key)) 0 else if (it.key in out) 2 else 1
            goals["kuran"] = Yol.kuranGoal; goals["meal"] = Yol.mealGoal; goals["kitap"] = Yol.kitapGoal
        }
        buildPages()
        go(0)
    }

    override fun onBack() { if (idx > 0) go(idx - 1) else finish() }

    private fun buildPages() {
        pages.clear()
        pages += ::pIntro
        pages += ::pLevel
        if (level == 0) pages += ::pStart
        pages += ::pRead
        pages += ::pItems
        pages += ::pPlan
    }

    private fun go(i: Int) {
        if (i < 0) { finish(); return }
        // cevapsız ilerleme yok
        if (i > idx) {
            val cur = pages[idx]
            if (cur == ::pLevel && level < 0) { toast("Birini seç"); return }
            if (cur == ::pRead && read < 0) { toast("Birini seç"); return }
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
        p("Günlük ibadetlerini takip ettiğin, küçük ama devamlı hedeflerle ilerlediğin sayfa.")
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = cardBg()
            for ((n, t) in listOf("1" to "Birkaç soru: neredesin, ne istiyorsun.", "2" to "2–3 hedef seçersin. Her gün yaptığını işaretlersin.",
                    "3" to "Bir hedef oturunca sıradakini öneririm; zorlanırsan hafifletirim.", "4" to "Senin onayın olmadan hiçbir şey değişmez. Kimse görmez, puan yok."))
                addView(label("$n.  $t", 14f, Look.fg).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(4), 0, dp(4)) })
        }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(14) })
        quote(Ahiret.DEVAM)
        if (Ahiret.done) note("Planını yeniden kuruyorsun; kayıtların (namaz, Kur'an, hatim) silinmez.")
    }

    private fun pLevel() {
        h1("Neredesin?")
        p("Namaz, hesabın ilk sorulacağı amel. Dürüst cevap, sana uygun tempoyu kurar; seviye sen ilerledikçe kendiliğinden önerilir.")
        val views = ArrayList<LinearLayout>()
        Ahiret.LEVELS.forEachIndexed { i, (t, sub) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(13), dp(16), dp(13))
                addView(label(t, 16f)); addView(label(sub, 13f, Look.gray))
            }
            views += row
            row.setOnClickListener { buzz(); level = i; views.forEachIndexed { j, v -> paintSel(v, j == i, Ahiret.LEVELS[j].first) } }
            paintSel(row, i == level, t)
            body.addView(row, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
        }
        note("Farz namaz her seviyede ilk günden takip edilir; seviye yalnızca nafile ve diğer amellerin ne hızla ekleneceğini belirler.")
    }

    private fun paintSel(v: LinearLayout, on: Boolean, t: String) {
        v.background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (on) Look.card else 0); setStroke(dp(1), if (on) Look.accent else Look.dim) }
        (v.getChildAt(0) as TextView).text = (if (on) "✓  " else "") + t
    }

    private fun pStart() {
        h1("Namaza başlamak")
        quote(Ahiret.HESAP)
        p("Beş vakit de farzdır; plan beşini birlikte takip eder. Başka bir şey eklemeden önce namazın oturmasını bekleyeceğim.")
        note("Vakti gelince hatırlatırım, cemaate davet ederim. Kaza takibini namaz oturunca açarım; o zamana kadar yalnız bugüne bak. Namaz kılmayı bilmiyorsan \"Namaz nasıl kılınır\" bölümünde adım adım anlatılıyor.")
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

    /** Önce temel 6 madde; gerisi "Diğerleri" altında (seçili olan varsa açık gelir) */
    private val BASIC = listOf("sunnet", "kuran", "meal", "hadis", "zikir", "icten")
    private var showAll = false
    private var countTv: TextView? = null

    private fun pItems() {
        h1("Hedeflerin")
        p("Az ama devamlı olan daha iyidir. Başlangıç için 2–3 hedef yeter.")
        // seçeneklerin anlamı
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = cardBg()
            addView(label("Hedefime ekle: bugünden Ahiret Yolum'da görünür, her gün işaretlersin.", 13f, Look.fg).apply { setLineSpacing(0f, 1.25f) })
            addView(label("Şimdilik değil: görünmez. İstediğin zaman eklersin; haftada bir öneririm.", 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(6), 0, 0) })
        }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(12) })
        // ilk açılışta hepsi "şimdilik değil" (eski kayıtta "henüz değil" olan da öyle sayılır)
        for (it in Ahiret.ITEMS) if (it.key !in status || status[it.key] == 1) status[it.key] = 2
        countTv = label("", 14f, Look.accent).apply { setPadding(0, dp(14), 0, 0) }
        body.addView(countTv)
        updateCount()
        for (it in Ahiret.ITEMS.filter { it.key in BASIC }) body.addView(itemRow(it), LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
        val rest = Ahiret.ITEMS.filter { it.key !in BASIC }
        if (rest.any { status[it.key] == 0 }) showAll = true
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = if (showAll) View.VISIBLE else View.GONE }
        var grp = ""
        for (it in rest) {
            if (it.group != grp) { grp = it.group; holder.addView(label(grp.uppercase(java.util.Locale("tr")), 11f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, dp(20), 0, 0) }) }
            holder.addView(itemRow(it), LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
        }
        if (!showAll) body.addView(label("Diğerlerini göster (${rest.size})  ›", 15f, Look.accent).apply {
            setPadding(0, dp(18), 0, dp(4))
            setOnClickListener { buzz(); showAll = true; holder.visibility = View.VISIBLE; visibility = View.GONE }
        })
        body.addView(holder)
    }

    private fun updateCount() {
        val n = status.count { (k, v) -> v == 0 && Ahiret.ITEMS.any { it.key == k } }
        countTv?.text = when {
            n == 0 -> "Henüz hedef seçmedin."
            n <= 3 -> "$n hedef seçtin. Başlangıç için ideal."
            n <= 5 -> "$n hedef seçtin."
            else -> "$n hedef seçtin. Çok fazla olabilir: \"Amellerin Allah'a en sevimlisi, az da olsa devamlı olanıdır.\""
        }
        countTv?.setTextColor(if (n > 5) Look.amber else Look.accent)
    }

    private fun itemRow(it: Ahiret.Item): LinearLayout {
        val k = it.key
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = cardBg() }
        box.addView(label(it.title + if (it.weekly) "  · haftalık" else "", 16f))
        box.addView(label(it.sub, 13f, Look.gray).apply { setPadding(0, dp(2), 0, 0) })
        if (k == "kuran" && read >= 1) box.addView(label("Okumayı bir hocadan öğrenince aç; o zamana kadar meal.", 12f, Look.amber).apply { setPadding(0, dp(4), 0, 0) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        val goalRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        // iki seçenek: hedefime ekle (0: bugünden açık) · şimdilik değil (2)
        val opts = listOf("Hedefime ekle", "Şimdilik değil")
        val codes = listOf(0, 2)
        val chips = ArrayList<TextView>()
        fun paint() {
            chips.forEachIndexed { i, c -> val on = status[k] == codes[i]
                c.setTextColor(if (on) Color.WHITE else Look.fg)
                c.background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); if (on) setColor(if (i == 1) Look.gray else Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } }
            }
            goalRow.visibility = if (status[k] == 0 && k in GOAL_OPTS) View.VISIBLE else View.GONE
        }
        opts.forEachIndexed { i, t ->
            val c = label(t, 13f).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)); setOnClickListener { buzz(); status[k] = codes[i]; paint(); updateCount() } }
            chips += c
            row.addView(c, LinearLayout.LayoutParams(0, W, 1f).apply { if (i < 1) rightMargin = dp(6) })
        }
        box.addView(row)
        GOAL_OPTS[k]?.let { vals ->
            if (k !in goals) goals[k] = vals[1]
            goalRow.addView(label("Günde ", 13f, Look.gray), LinearLayout.LayoutParams(W, W).apply { gravity = Gravity.CENTER_VERTICAL })
            val gv = ArrayList<TextView>()
            fun gpaint() { gv.forEachIndexed { j, c -> val on = goals[k] == vals[j]; c.setTextColor(if (on) Color.WHITE else Look.fg)
                c.background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } } } }
            vals.forEach { v ->
                val c = label("$v", 13f).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(6)); setOnClickListener { buzz(); goals[k] = v; gpaint() } }
                gv += c; goalRow.addView(c, LinearLayout.LayoutParams(0, W, 1f).apply { leftMargin = dp(5) })
            }
            goalRow.addView(label(" sayfa", 13f, Look.gray), LinearLayout.LayoutParams(W, W).apply { gravity = Gravity.CENTER_VERTICAL })
            gpaint()
            box.addView(goalRow)
        }
        paint()
        return box
    }

    private val GOAL_OPTS = mapOf("kuran" to listOf(1, 2, 5, 10, 20), "meal" to listOf(1, 2, 5, 10, 20), "kitap" to listOf(5, 10, 20, 30, 50))

    private fun answers() = Ahiret.Answers(level.coerceAtLeast(0), read.coerceAtLeast(0), HashMap(status), HashMap(goals))

    private fun pPlan() {
        val a = answers()
        val pl = Ahiret.plan(a)
        h1("Planın")
        p("İlk günden:")
        val firstDay = listOf("Beş vakit namaz") + pl.base.map { k -> when (k) {
            "kuran" -> "Kur'an: günde ${goals["kuran"]} sayfa"
            "meal" -> "Meal: günde ${goals["meal"]} sayfa"
            "kitap" -> "Kitap: günde ${goals["kitap"]} sayfa"
            else -> Ahiret.nameOf(k)
        } }
        for (t in firstDay) body.addView(label("•  $t", 17f).apply { setPadding(0, dp(6), 0, 0) })
        if (pl.queue.isNotEmpty()) {
            p("Sırayla eklenecek:")
            val k0 = pl.queue.first()
            body.addView(label("İlk: ${Ahiret.nameOf(k0)}" + (Ahiret.ANCHOR[k0]?.let { "  ·  $it" } ?: ""), 15f).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })
            if (pl.queue.size > 1) body.addView(label("Sonra: " + pl.queue.drop(1).joinToString(" · ") { Ahiret.nameOf(it) }, 14f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })
        }
        if (pl.out.isNotEmpty()) {
            p("Şimdilik dışarıda (haftada bir hatırlatırım):")
            body.addView(label(pl.out.joinToString(" · ") { Ahiret.nameOf(it) }, 14f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })
        }
        note(when (a.level) {
            0 -> "Önce beş vakit. Namaz oturunca sıradakini öneririm; kaza takibi de o zaman açılır."
            1 -> "Zaten yaptıkların korunur. Namaz son iki haftada %80'i bulunca ve yerleşmekte olan amelin oturunca bir sonrakini öneririm; aynı anda bir yeni amel."
            2 -> "Aynı anda en çok iki yeni amel yerleşir; zaten yaptıkların aksarsa önce onları toparlarız."
            else -> "Aynı anda en çok üç yeni amel yerleşir; adımlar daha sık gelir. Zaten yaptıkların aksarsa önce onları toparlarız."
        } + " Bir amel, iki haftanın neredeyse her gününde ve çoğu gün aynı saatlerde yapılınca oturmuş sayılır.")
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

    private fun button(t: String, primary: Boolean, onClick: () -> Unit) = MetinView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 16f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else Look.fg)
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); if (primary) setColor(Look.accent) else { setColor(Look.card); setStroke(dp(1), Look.cardStroke) } }
        setOnClickListener { buzz(); onClick() }
    }
}
