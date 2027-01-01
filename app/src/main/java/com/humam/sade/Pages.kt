package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Yatay sayfalar: 0 Görevler · 1 Ana ekran · 2 Bugün. Kaydırma hareketle tetiklenir, parmakla sürüklenmez. */
class Pager(ctx: Context) : HorizontalScrollView(ctx) {
    val strip = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    var page = 2
        private set
    var onPage: ((Int) -> Unit)? = null
    /** Sayfalar yeniden kuruldu: genişlikler oturunca seçili sayfaya hizalanır (yoksa iki sayfanın arasında ya da boşlukta kalabiliyordu) */
    private var otur = false
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(ch, l, t, r, b)
        if (otur && width > 0 && strip.width >= (page + 1) * width) { otur = false; scrollTo(page * width, 0) } }

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isFillViewport = true
        addView(strip, android.widget.FrameLayout.LayoutParams(WRAP, MATCH))
    }

    fun addPage(v: View) {
        // önceki kurulumdan (eski şeritten) kalan sayfa önce oradan ayrılır
        (v.parent as? android.view.ViewGroup)?.removeView(v)
        strip.addView(v, LinearLayout.LayoutParams(1, MATCH))
    }

    /** Sayfa sayısı değişince genişlikleri yeniden ayarlar. */
    fun relayoutPages() {
        val w = width
        otur = true
        if (w <= 0) return
        for (i in 0 until strip.childCount) {
            val lp = strip.getChildAt(i).layoutParams
            if (lp.width != w) { lp.width = w; strip.getChildAt(i).layoutParams = lp }
        }
        strip.requestLayout()
        post { scrollTo(page * w, 0) }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w != ow) otur = true
        post {
            for (i in 0 until strip.childCount) {
                val lp = strip.getChildAt(i).layoutParams
                lp.width = w
                strip.getChildAt(i).layoutParams = lp
            }
            strip.requestLayout()
            post { scrollTo(page * w, 0) }
        }
    }

    fun go(p: Int, animate: Boolean = true) {
        val target = p.coerceIn(0, strip.childCount - 1)
        val changed = target != page
        page = target
        if (width == 0 || strip.width < (target + 1) * width) otur = true
        // düzen oturmadan başlayan yumuşak kaydırma 0'a gidip sayfayı boşlukta bırakıyordu
        if (animate && width > 0 && !otur) smoothScrollTo(page * width, 0) else scrollTo(page * width, 0)
        if (changed) onPage?.invoke(page)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean = false
}

// ======================================================================== Görevler

/** İşin durumu olduğunu gösteren küçük işaret: bekleyende saat, yalnız not varsa iki satır; açıkken yukarı ok */
class DurumIsaret(c: android.content.Context, private val bekliyor: Boolean, private val acik: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    override fun onDraw(c: android.graphics.Canvas) { val d = resources.displayMetrics.density; p.strokeWidth = 1.5f * d; p.color = if (acik) Look.gray else Look.accent; c.translate(width / 2f, height / 2f); c.scale(d, d); p.strokeWidth = 1.5f
        if (acik) { c.drawLine(-5f, 2.5f, 0f, -2.5f, p); c.drawLine(0f, -2.5f, 5f, 2.5f, p) }
        else if (bekliyor) { c.drawCircle(0f, 0f, 7.5f, p); c.drawLine(0f, 0f, 0f, -4.2f, p); c.drawLine(0f, 0f, 3.2f, 1.6f, p) }
        else { c.drawLine(-6.5f, -3f, 6.5f, -3f, p); c.drawLine(-6.5f, 3f, 2.5f, 3f, p) } }
}

/** Kişinin kilitlediği iş: küçük asma kilit */
class KilitIsaret(c: android.content.Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 1.5f }
    override fun onDraw(c: android.graphics.Canvas) { val d = resources.displayMetrics.density; p.color = Look.accent; c.translate(width / 2f, height / 2f); c.scale(d, d)
        c.drawRoundRect(-6f, -1f, 6f, 8f, 2f, 2f, p); c.drawArc(-3.8f, -8f, 3.8f, .5f, 180f, 180f, false, p); c.drawLine(-3.8f, -3.8f, -3.8f, -1f, p); c.drawLine(3.8f, -3.8f, 3.8f, -1f, p) }
}

class TasksPage(private val a: Activity) {
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(48))
    }
    val view: View = ScrollView(a).apply {
        isVerticalScrollBarEnabled = false
        addView(list)
    }
    private val fmtTime = SimpleDateFormat("d MMM HH:mm", Dil.yerel)
    private val collapsed = mutableSetOf<Long>()
    /** Durumu açık duran işler */
    private val durumAcik = mutableSetOf<Long>()
    private var archiveOpen = false
    private var inboxAll = false
    /** Görünüm: sekmeli (üstte Özet ve gruplar, altında yalnız seçilen) ya da kartlı (hepsi tek sayfada) */
    private val sekmeli: Boolean get() = !Db.flag("tgKart")
    private var sekme = OZET
    private companion object { const val OZET = "ozet" }

    private fun sekmeler() { val adlar = linkedMapOf(OZET to (Dil.t("Özet") to 0)); Goals.groups.forEach { g -> adlar["g:${g.id}"] = g.name to g.tasks.count { !it.done && !it.archived && !it.bekliyor } }
        if (Arama.callsGroup) adlar["calls"] = Dil.t("Arayacaklarım") to Arama.calls().size
        if (Arama.halGroup) { Yol.init(a); adlar["hal"] = Dil.t("Hal hatır") to Yol.people().count { Yol.due(it) } }
        if (sekme !in adlar) sekme = OZET
        fun cip(s: CharSequence, secili: Boolean, f: () -> Unit) = a.label("", 14.5f, if (secili) Look.bg else Look.fg).apply { text = s; gravity = Gravity.CENTER; minHeight = a.dp(42); setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(6)); isSelected = secili
            background = if (secili) KartPage.round(a, 21, Look.accent, 0) else null; setOnClickListener { a.buzz(); f() } }
        // tek satır, yana kayar; seçili olan hep görünür
        val eskiX = serit?.scrollX ?: 0
        val sira = LinearLayout(a).apply { for ((k, v) in adlar) { val sec = k == sekme; val s = android.text.SpannableStringBuilder(v.first); if (v.second > 0) { s.append("  ${v.second}"); s.setSpan(android.text.style.ForegroundColorSpan(if (sec) Look.bg else Look.gray), v.first.length, s.length, 0) }
            addView(cip(s, sec) { sekme = k; refresh() }.apply { tag = "sekme"; setOnLongClickListener { a.buzz(); sekmeMenu(k); true } }, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = a.dp(6) }) }
            addView(cip("+", false) { newGroup() }.apply { contentDescription = Dil.c("Yeni grup") }) }
        val sv = HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(a.dp(24)); addView(sira) }; serit = sv
        list.addView(sv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(10) })
        sv.post { val s = adlar.keys.indexOf(sekme).let { sira.getChildAt(it) } ?: return@post; sv.scrollTo(eskiX.coerceIn((s.right - sv.width + a.dp(24)).coerceAtLeast(0), maxOf(s.left - a.dp(24), (s.right - sv.width + a.dp(24)).coerceAtLeast(0))), 0) } }
    private var serit: HorizontalScrollView? = null
    /** Parmak sekme satırındaysa yana kaydırma satırı kaydırır, sayfayı değil */
    fun holdsTouch(x: Float, y: Float): Boolean { val s = serit?.takeIf { it.isAttachedToWindow && (it.canScrollHorizontally(1) || it.canScrollHorizontally(-1)) } ?: return false
        val l = IntArray(2); s.getLocationOnScreen(l); return x >= l[0] && x <= l[0] + s.width && y >= l[1] && y <= l[1] + s.height }
    private fun sekmeMenu(k: String) { when { k.startsWith("g:") -> Goals.groups.firstOrNull { "g:${it.id}" == k }?.let { groupMenu(it) }; k == "calls" -> callsMenu(); k == "hal" -> halMenu(); else -> sortSections() } }

    /** Tek grubun sayfası: açık işler, ekle, bugün bitenler, bekleyenler ve o grubun yapılanları */
    private fun grupSayfa(g: Goal) { val kap = cardBox(); (kap.layoutParams as? LinearLayout.LayoutParams)?.topMargin = a.dp(16)
        val acik = g.tasks.filter { !it.done && !it.archived && !it.bekliyor }
        if (acik.isEmpty()) kap.addView(a.label("Burada bekleyen iş yok.", 15f, Look.gray).apply { setPadding(0, a.dp(12), 0, a.dp(8)) })
        // bugüne alınan varsa önce o; ötekiler ayrı alt başlıkta
        val (bugun, oteki) = acik.partition { it.isToday }; var son = kap
        fun alt(ad: String, renk: Int, l: List<GoalTask>) { head(ad, renk, null, 0, false, {}, null) { sekmeMenu("g:${g.id}") }; son = cardBox(); for (t in l) son.addView(taskRow(t)) }
        if (bugun.isEmpty()) for (t in oteki) kap.addView(taskRow(t)) else { alt("Bugün", Look.accent, bugun); if (oteki.isNotEmpty()) alt("Diğer işler", Look.gray, oteki) }
        son.addView(a.label("+  İş ekle", 15f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setOnClickListener { a.buzz(); addTask(g) } })
        for (t in g.tasks.filter { it.done && !it.archived }) son.addView(taskRow(t))
        val b = g.tasks.filter { it.bekliyor }; if (b.isNotEmpty()) { head("Bekleyenler", Look.gray, null, b.size, false, {}, null) { sekmeMenu("g:${g.id}") }; val c = cardBox(); for (t in b) c.addView(taskRow(t)) }
        yapilanSatir(g.name)
        list.addView(a.label("Grubu düzenle  ›", 14f, Look.gray).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setOnClickListener { a.buzz(); groupMenu(g) } }) }

    /** Özetteki grup: adı ve bütün işleri. Bugün'de görünen iş ikinci kez yazılmaz; ada dokununca grubun sayfası açılır */
    private fun ozetGrup(g: Goal) { val l = g.tasks.filter { !it.archived && !it.bekliyor && !it.isToday }.sortedBy { it.done }; if (l.isEmpty()) return
        head("${g.name}  ›", Look.gray, null, 0, false, { a.buzz(); sekme = "g:${g.id}"; refresh() }, null) { groupMenu(g) }
        val c = cardBox(); for (t in l) c.addView(taskRow(t)) }

    private fun yapilanSatir(grup: String = "") { val biten = Yapilan.hepsi().filter { grup.isEmpty() || it.grup == grup }; if (biten.isEmpty()) return; val n = Yapilan.hafta(biten)
        list.addView(a.label(if (n > 0) "Yapılanlar · bu hafta $n  ›" else "Yapılanlar  ›", 15f, Look.gray).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setPadding(0, a.dp(12), 0, a.dp(4)); setOnClickListener { a.buzz(); a.startActivity(Intent(a, YapilanActivity::class.java).putExtra("grup", grup)) } }) }

    private fun gorunumSatir() = list.addView(a.label(if (sekmeli) "Görünüm: sekmeler  ›" else "Görünüm: kartlar  ›", 14f, Look.gray).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setOnClickListener { a.buzz()
        a.choose("Görevler nasıl görünsün?", listOf("Sekmeler: özette hepsi, gruba dokununca yalnız o", "Kartlar: bütün gruplar tek sayfada")) { w -> Db.setFlag("tgKart", w == 1); refresh() } } }).also { Kisayol.satir(a, "gorev")?.let { list.addView(it) } }

    fun refresh() {
        Goals.load(a); Goals.uyandir()
        list.removeAllViews()
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(a.pageTitle("Görevler"), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(a.yardim("gorev"))
        head.addView(Gosterge.editButton(a, "Görevler", "tgOrder", "gorev", taskNames().toList(), emptySet()) { refresh() })
        list.addView(head)
        // güncelleyene bir kez: kilit artık kendiliğinden gelmiyor
        if (Db.flag("kilitHaber")) list.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.cardBg(16); setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(6))
            addView(a.label("Görev kilidi artık senin seçimin", 17f)); addView(a.label("Bugün'e iş eklemek uygulamaları kapatmaz. Bir iş bitmeden sosyal medya açılmasın istersen işe basılı tut, “Bu bitmeden açılmasın” de.", 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0); setLineSpacing(0f, 1.2f) })
            addView(a.label("Tamam", 16f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setOnClickListener { a.buzz(); Db.setFlag("kilitHaber", false); refresh() } }) }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(10) })
        if (sekmeli) { sekmeler()
            if (sekme != OZET) { if (!sekme.startsWith("g:")) list.addView(View(a), LinearLayout.LayoutParams(1, a.dp(14))); when (sekme) { "calls" -> Arama.callsBlock(a, cardBox()) { refresh() }; "hal" -> Arama.halBlock(a, cardBox()) { refresh() }; else -> Goals.groups.firstOrNull { "g:${it.id}" == sekme }?.let { grupSayfa(it) } }; return } }

        // bölümler kişinin sırasıyla (basılı tut › sırala)
        val sections = linkedMapOf<String, () -> Unit>(
            "today" to {
                // bugünün işleri (açılır-kapanır); Ahiret Yolum'dan alınan işler de burada
                val todays = Goals.today()
                val picks = if (Db.featYol) runCatching { Yol.init(a); YolBugun.picks() }.getOrDefault(emptyList()) else emptyList()
                val todayCol = Db.flag("todayCollapsed")
                val openToday = todays.count { !it.done }
                val openPicks = picks.count { !YolBugun.done(it.k) }
                head("Bugün", Look.accent, Look.accent, openToday + openPicks, todayCol,
                    { Db.setFlag("todayCollapsed", !todayCol); refresh() }, null) {
                    a.choose("Bugün", listOf(if (todayCol) "Aç" else "Kapat", "Bölümleri sırala")) { w ->
                        if (w == 0) { Db.setFlag("todayCollapsed", !todayCol); refresh() } else sortSections("today")
                    }
                }
                if (!todayCol) {
                    val tcard = cardBox()
                    for (p in picks.filter { !YolBugun.done(it.k) } + picks.filter { YolBugun.done(it.k) }) tcard.addView(pickRow(p))
                    if (todays.isEmpty() && picks.isEmpty()) {
                        if (Goals.groups.none { it.tasks.isNotEmpty() }) tcard.addView(a.label("Bugün yapacağın işleri ekle. Bir işe uzun basıp \"Bugüne ekle\" de diyebilirsin.", 14f, Look.dim).apply {
                            setPadding(0, a.dp(10), 0, a.dp(10))
                            setOnClickListener { addTodayMenu() }
                        })
                    } else {
                        for (t in todays.filter { !it.done } + todays.filter { it.done }) tcard.addView(taskRow(t, Goals.groupOf(t)))
                    }
                    tcard.addView(a.label("+  Ekle" + if (Db.featYol && !sekmeli) "  ·  Ahiret Yolum'dan seç" else "", 14f, Look.accent).apply {
                        setPadding(0, a.dp(10), 0, a.dp(8))
                        setOnClickListener { addTodayMenu() }
                    })
                    val locks = runCatching { YolBugun.openLocks(a) }.getOrDefault(emptyList())
                    if (locks.isNotEmpty())
                        list.addView(a.label("Önce " + locks.joinToString { YolBugun.name(it.k) } + ": bitmeden sosyal medya, video ve oyun kapalı.", 12f, Look.gray).apply { setPadding(0, a.dp(6), 0, 0) })
                    else if (todays.any { Goals.tutuyor(it) }) {
                        list.addView(a.label(if (Db.featTaskGate) "Bunlar bitmeden sosyal medya, video ve oyun kapalı." else "Kilitli iş bitmeden sosyal medya, video ve oyun kapalı.", 12f, Look.gray).apply { setPadding(0, a.dp(6), 0, 0) })
                    } else if (Db.featTaskGate && todays.isNotEmpty()) {
                        list.addView(a.label("Bugünün işleri bitti. Sosyal medya serbest (modun izin verdiği kadar).", 12f, Look.accent).apply { setPadding(0, a.dp(6), 0, 0) })
                    }
                }

            },
            "remind" to {
                // yaklaşan hatırlatıcılar
                val up = Goals.upcoming().take(5)
                if (up.isNotEmpty()) {
                    head("Hatırlatıcılar", Look.gray, null, up.size, false, {}, null) { sortSections("remind") }
                    val card = cardBox()
                    for (t in up) {
                        val g = Goals.groupOf(t)?.name ?: ""
                        card.addView(pairRow(t.text, fmtTime.format(Date(t.remindAt)), Look.fg) { taskMenu(t) }.apply {
                            contentDescription = Dil.c(g)
                        })
                    }
                }

            })
        Goals.groups.forEachIndexed { i, g -> sections["g:${g.id}"] = { if (sekmeli) ozetGrup(g) else groupBlock(g, i) } }
        sections["wait"] = {
            val l = Goals.bekleyen()
            if (l.isNotEmpty()) {
                // özette kapalı durur: sayısı görünür, dokununca açılır
                val col = if (sekmeli) !Db.flag("tgAcik_wait") else Db.flag("tgCol_wait"); val cevir = { if (sekmeli) Db.setFlag("tgAcik_wait", col) else Db.setFlag("tgCol_wait", !col); refresh() }
                head("Bekleyenler", Look.gray, null, l.size, col, cevir, null) { a.choose("Bekleyenler", listOf(if (col) "Aç" else "Kapat", "Bölümleri sırala")) { w -> if (w == 0) cevir() else sortSections("wait") } }
                if (!col) { val card = cardBox(); for (t in l) card.addView(taskRow(t, Goals.groupOf(t))) }
            }
        }
        if (Arama.callsGroup) sections["calls"] = { callsSection() }
        if (Arama.halGroup) sections["hal"] = { halSection() }
        if (Fikir.enabled && inboxShown) sections["inbox"] = inbox@{
                // gelen kutusu (en altta): yakalanan fikirler burada ayıklanır (göreve, nota ya da silinir)
                if (Fikir.enabled) {
                    val items = Fikir.inbox()
                    val col = Db.flag("tgCol_inbox")
                    val hot = items.isNotEmpty()
                    head("Gelen kutusu", if (hot) Look.accent else Look.gray, if (hot) Look.accent else null, items.size, col,
                        { Db.setFlag("tgCol_inbox", !col); refresh() }, { FikirActivity.open(a) }) {
                        a.choose("Gelen kutusu", listOf(if (col) "Aç" else "Kapat", "Bölümleri sırala", "Görevler'den kaldır (ampulden görünür)")) { w ->
                            when (w) { 0 -> { Db.setFlag("tgCol_inbox", !col); refresh() }; 1 -> sortSections("inbox"); else -> { inboxShown = false; refresh() } }
                        }
                    }
                    if (col || items.isEmpty()) return@inbox
                    val ic = cardBox()
                    run {
                        // her fikre dokun: göreve, bugüne, panoya ya da sohbet konularına taşı; düzenle; sil
                        val old = System.currentTimeMillis() - 7 * 86_400_000L
                        val shown = if (inboxAll) items else items.take(5)
                        for (it in shown) ic.addView(LinearLayout(a).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                            minimumHeight = a.dp(44)
                            setOnClickListener { _ -> Fikir.menu(a, it) { refresh() } }
                            addView(a.label(it.text, 16f, if (it.at < old) Look.gray else Look.fg).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, WRAP, 1f))
                            addView(a.label(Fikir.KINDS[it.kind.coerceIn(0, 2)].lowercase(Locale("tr")) + "  ›", 12f, Look.dim).apply { setPadding(a.dp(10), 0, 0, 0) })
                        })
                        if (items.size > 5) ic.addView(a.label(if (inboxAll) "Daha az göster" else "Tümünü göster (${items.size})", 14f, Look.accent).apply {
                            setPadding(0, a.dp(6), 0, a.dp(6)); setOnClickListener { inboxAll = !inboxAll; refresh() }
                        })
                        ic.addView(a.label("Dokun: göreve, bugüne, panoya ya da sohbet konularına taşı" + if (items.any { it.at < old }) " · gri olanlar bir haftadan eski" else "", 12f, Look.dim).apply { setPadding(0, a.dp(4), 0, a.dp(6)) })
                    }
                }


        }
        // bölümler ve eklenen göstergeler (Düzenle: sağ üstte)
        if (sekmeli) { sections.keys.removeAll { it == "remind" || it == "calls" || it == "hal" || it == "inbox" && Fikir.inbox().isEmpty() }
            val bugun = sections.getValue("today"); sections["today"] = { bugun(); if ((Arama.callsGroup || Arama.halGroup) && Arama.bugunVar(a)) { head("Aranacaklar", Look.gray, null, 0, false, {}, null) {}; val kap = cardBox(); Arama.bugunBlock(a, kap, { ad, alt, f -> sadeSatir(ad, alt, null, f) }) { refresh() } } } }
        val tnames = taskNames()
        Gosterge.layout(a, list, "tgOrder", "gorev", "Görevler", sections, tnames, emptySet()) { refresh() }

        if (Goals.groups.isEmpty() && !Arama.callsGroup && !Arama.halGroup) {
            list.addView(a.label("İşlerini gruplara ayırabilirsin: okul, ev, dernek…", 15f, Look.dim).apply { setPadding(0, a.dp(24), 0, 0) })
        }
        if (!sekmeli) list.addView(a.label("+  Yeni grup", 15f, Look.accent).apply { setPadding(0, a.dp(20), 0, a.dp(8)); setOnClickListener { newGroup() } })
        yapilanSatir()
        val arch = Goals.archived()
        if (arch.isNotEmpty()) {
            val open = archiveOpen
            list.addView(a.label((if (open) "▾  " else "›  ") + "ARŞİV  ${arch.size}", 12f, Look.gray).apply {
                letterSpacing = 0.15f
                setPadding(0, a.dp(28), 0, a.dp(6))
                setOnClickListener { archiveOpen = !archiveOpen; refresh() }
            })
            if (open) {
                val card = cardBox()
                for ((g, t) in arch.sortedByDescending { it.second.doneDay }) {
                    card.addView(LinearLayout(a).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        minimumHeight = a.dp(42)
                        setOnClickListener {
                            a.choose(t.text, listOf("Geri al", "Kalıcı olarak sil")) { w ->
                                if (w == 0) { t.archived = false; t.done = false; t.doneDay = "" }
                                else g.tasks.remove(t)
                                Goals.save(); refresh()
                            }
                        }
                        addView(a.label(t.text, 15f, Look.gray).apply {
                            maxLines = 2
                            if (t.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                        }, LinearLayout.LayoutParams(0, WRAP, 1f))
                        addView(a.label(g.name, 12f, Look.dim).apply { setPadding(a.dp(10), 0, 0, 0) })
                    })
                }
                card.addView(a.label("Arşivi boşalt", 13f, Look.gray).apply {
                    setPadding(0, a.dp(10), 0, a.dp(6))
                    setOnClickListener {
                        Pencere(a)
                            .setTitle("Arşiv boşaltılsın mı?")
                            .setMessage("${arch.size} iş kalıcı olarak silinir.")
                            .setNegativeButton("Vazgeç", null)
                            .setPositiveButton("Sil") { _, _ -> Goals.groups.forEach { g -> g.tasks.removeAll { it.archived } }; Goals.save(); refresh() }
                            .show()
                    }
                })
            }
        }

        gorunumSatir()
        list.addView(a.label("Daireye dokun: yapıldı · yazıya dokun: durum yaz, düzenle, hatırlat, taşı", 12f, Look.dim).apply {
            setPadding(0, a.dp(28), 0, 0)
        })
    }

    /** Grubun tonu: seçilen renk; seçilmediyse Bahar temasında sıradaki pastel, diğer temalarda yok */
    private fun groupTone(g: Goal, i: Int): Int? = when {
        g.color >= 0 -> Look.SWATCH[g.color.coerceIn(0, Look.SWATCH.size - 1)].second
        Look.colored -> Look.SWATCH[Math.floorMod(i, 10)].second
        else -> null
    }

    /** Grubun işareti: başlıktaki nokta ve "Bugün"deki şerit. Renk seçilmediyse kuruluş sırasına göre, grupların yeri değişse de aynı kalır */
    private fun isaret(g: Goal): Int = groupTone(g, Goals.groups.indexOf(g)) ?: Look.SWATCH[Goals.groups.sortedBy { it.id }.indexOf(g).coerceAtLeast(0) % minOf(10, Look.SWATCH.size)].second
    /** "Bugün"deki işin solundaki renk şeridi */
    private fun serit(row: LinearLayout, renk: Int, silik: Boolean) = row.addView(View(a).apply { alpha = if (silik) .35f else 1f
        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(2).toFloat(); setColor(renk) } }, LinearLayout.LayoutParams(a.dp(4), a.dp(30)).apply { rightMargin = a.dp(12) })

    private fun pickColor(g: Goal) =
        a.choose("${g.name} rengi", listOf("Kendiliğinden") + Look.SWATCH.map { it.first }) { c -> g.color = c - 1; Goals.save(); refresh() }

    private fun groupBlock(g: Goal, idx: Int) {
        val tone = groupTone(g, idx)
        val color = tone?.let { Look.textFor(it) } ?: Look.gray
        val open = g.tasks.count { !it.done && !it.archived && !it.bekliyor }
        val isCollapsed = g.id in collapsed
        // renk noktası: dokununca grubun rengi seçilir (her temada)
        head(g.name, color, isaret(g), open, isCollapsed, { if (!collapsed.add(g.id)) collapsed.remove(g.id); refresh() },
            { addTask(g) }, dotClick = { pickColor(g) }, menu = { groupMenu(g) })
        if (isCollapsed) return

        // boş grup yalnız başlık satırıdır; ekleme başlıktaki + ile
        if (g.tasks.none { !it.archived && !it.bekliyor }) return
        // özel tasarımda gruba dokunmak grubun rengini değiştirir
        val card = cardBox(tone?.let { a.tintBg(it, 16, force = true) }) {
            g.color = if (g.color + 1 >= Look.SWATCH.size) -1 else g.color + 1
            Goals.save(); refresh()
        }
        val ordered = g.tasks.filter { !it.done && !it.archived && !it.bekliyor } + g.tasks.filter { it.done && !it.archived }
        for (t in ordered) card.addView(taskRow(t))
    }

    /** grup verilirse (Bugün listesi) işin hangi gruptan geldiği rengi ve adıyla görünür */
    private fun taskRow(t: GoalTask, grup: Goal? = null): View {
        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = a.dp(44)
            // yazıya dokunmak işi bitirmez, menüsünü açar: kaydırırken yanlış dokunuşla iş kaybolmasın. Bitirmek soldaki daireyle
            setOnClickListener { a.buzz(); taskMenu(t) }
            setOnLongClickListener { taskMenu(t); true }
        }
        if (sekmeli) return sadeIs(t, grup, row)
        val renk = grup?.let { isaret(it) }
        if (renk != null) { serit(row, renk, t.done); row.setPadding(0, a.dp(5), 0, a.dp(5)) }
        row.addView(daire(t, renk?.let { Look.textFor(it) } ?: Look.gray), LinearLayout.LayoutParams(a.dp(44), a.dp(44)).apply { leftMargin = -a.dp(11); rightMargin = -a.dp(4) })
        val yazi = a.label(t.text, 16f, if (t.done) Look.dim else Look.fg).apply {
            maxLines = 3
            if (t.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        }
        row.addView(if (grup == null || renk == null) yazi else LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(yazi)
            addView(a.label(grup.name, 12.5f, if (t.done) Look.dim else Look.textFor(renk)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        if (t.at > 0 && !t.done) {
            val today = Db.today() == SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(t.at))
            val f = if (today) SimpleDateFormat("HH:mm", Dil.yerel) else fmtTime
            row.addView(a.label(f.format(Date(t.at)) + when { t.lead < 0 -> ""; t.alarm -> " ⏰"; else -> " •" }, 13f,
                if (t.at < System.currentTimeMillis()) Look.dim else Look.accent).apply { setPadding(a.dp(10), 0, 0, 0) })
        } else if (t.remindAt > System.currentTimeMillis() && !t.done && !t.bekliyor) {
            row.addView(a.label(fmtTime.format(Date(t.remindAt)), 12f, Look.gray).apply { setPadding(a.dp(10), 0, 0, 0) })
        }
        if (t.kilit && Goals.tutuyor(t)) row.addView(KilitIsaret(a).apply { contentDescription = Dil.c("Kilitli iş"); setOnClickListener { a.buzz(); kilitSor(t) } }, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        if (t.durum.isEmpty() && !t.bekliyor) return row
        // durumu olan işin yanında küçük bir işaret; dokununca durum altında açılır
        val acik = t.id in durumAcik
        row.addView(DurumIsaret(a, t.bekliyor, acik).apply {
            contentDescription = Dil.c(if (acik) "Durumu gizle" else "Durumu göster")
            setOnClickListener { a.buzz(); if (!durumAcik.add(t.id)) durumAcik.remove(t.id); refresh() }
        }, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        return if (!acik) row else LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(row); addView(durumPane(t)) }
    }

    /** Bitiriliyor: daire [SURE] ms'de dolar, dolmadan yeniden dokunulursa vazgeçilir */
    private val doluyor = HashMap<Long, Pair<Long, Runnable>>(); private val el = android.os.Handler(android.os.Looper.getMainLooper()); private val SURE = 3000L
    private fun bitir(t: GoalTask, v: Boolean) { t.done = v; t.doneDay = if (v) Db.today() else ""; if (v) t.bekle = ""; Goals.save(); if (v) Reminders.cancel(a, t.id) else Reminders.schedule(a, t); refresh() }
    private fun daireBas(t: GoalTask, v: View) { a.buzz(); if (t.done) { bitir(t, false); return }
        doluyor.remove(t.id)?.let { el.removeCallbacks(it.second); v.invalidate(); a.toast("Vazgeçildi"); return }
        // ekran okuyucuda bekletilmez: orada yanlış dokunuş olmaz
        if ((a.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true) { bitir(t, true); return }
        val r = Runnable { doluyor.remove(t.id); Goals.find(t.id)?.let { bitir(it, true) } }; doluyor[t.id] = android.os.SystemClock.uptimeMillis() to r; el.postDelayed(r, SURE); v.invalidate() }
    private fun daire(t: GoalTask, renk: Int): View = object : View(a) { val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: android.graphics.Canvas) { val d = resources.displayMetrics.density; val r = 9 * d; val x = width / 2f; val y = height / 2f; p.style = Paint.Style.FILL
            if (t.done) { p.color = Look.dim; c.drawCircle(x, y, r, p); p.color = Look.bg; p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; c.drawLine(x - 4 * d, y, x - d, y + 3 * d, p); c.drawLine(x - d, y + 3 * d, x + 4.5f * d, y - 3.5f * d, p); return }
            val b = doluyor[t.id]; p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = if (b != null) Look.dim else renk; c.drawCircle(x, y, r, p)
            if (b != null) { val k = ((android.os.SystemClock.uptimeMillis() - b.first) / SURE.toFloat()).coerceIn(0f, 1f); p.color = Look.accent; p.strokeWidth = 3 * d; c.drawArc(x - r, y - r, x + r, y + r, -90f, 360 * k, false, p); postInvalidateDelayed(33) } }
    }.apply { tag = "daire"; contentDescription = Dil.t(if (t.done) "Yapıldı, geri al" else "Yapıldı işaretle") + ": " + t.text; setOnClickListener { daireBas(t, this) } }

    /** Sekmeli görünümün tek satır biçimi: solda daire, yanında iş, altında küçük gri bilgi. Renk ve ikinci bir hiza yok */
    private fun sadeSatir(ad: String, alt: String, biten: Boolean?, tikla: () -> Unit, row: LinearLayout = LinearLayout(a), sol: View? = null): LinearLayout = row.apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = a.dp(52); setPadding(0, a.dp(6), 0, a.dp(6))
        if (!row.hasOnClickListeners()) setOnClickListener { a.buzz(); tikla() }
        // görevde daire (dokun: bitti), aranacak kişide telefon
        if (sol != null) addView(sol, LinearLayout.LayoutParams(a.dp(44), a.dp(44)).apply { leftMargin = -a.dp(11); rightMargin = a.dp(1) }) else addView(if (biten == null) android.widget.ImageView(a).apply { setImageResource(R.drawable.ic_phone); setColorFilter(Look.gray) } else View(a).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; if (biten) setColor(Look.dim) else { setColor(0); setStroke(a.dp(2), Look.gray) } } },
            LinearLayout.LayoutParams(a.dp(18), a.dp(18)).apply { rightMargin = a.dp(16) })
        addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
            addView(a.label("", 16.5f, if (biten == true) Look.dim else Look.fg).apply { text = ad; maxLines = 3; if (biten == true) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG })
            if (alt.isNotEmpty()) addView(a.label("", 13f, if (biten == true) Look.dim else Look.gray).apply { text = alt; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, a.dp(1), 0, 0) }) }, LinearLayout.LayoutParams(0, WRAP, 1f)) }

    private fun sadeIs(t: GoalTask, grup: Goal?, row: LinearLayout): View {
        val saat = if (t.done) "" else if (t.at > 0) (if (Db.today() == SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(t.at))) SimpleDateFormat("HH:mm", Dil.yerel) else fmtTime).format(Date(t.at)) + if (t.alarm && t.lead >= 0) " · " + Dil.t("alarm") else ""
            else if (t.remindAt > System.currentTimeMillis() && !t.bekliyor) fmtTime.format(Date(t.remindAt)) else ""
        sadeSatir(t.text, listOf(grup?.name ?: "", saat).filter { it.isNotEmpty() }.joinToString(" · "), t.done, {}, row, daire(t, Look.gray))
        if (t.kilit && Goals.tutuyor(t)) row.addView(KilitIsaret(a).apply { contentDescription = Dil.c("Kilitli iş"); setOnClickListener { a.buzz(); kilitSor(t) } }, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        if (t.durum.isEmpty() && !t.bekliyor) return row
        val acik = t.id in durumAcik
        row.addView(DurumIsaret(a, false, true).apply { rotation = if (acik) 0f else 180f; contentDescription = Dil.c(if (acik) "Durumu gizle" else "Durumu göster")
            setOnClickListener { a.buzz(); if (!durumAcik.add(t.id)) durumAcik.remove(t.id); refresh() } }, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        return if (!acik) row else LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(row); addView(durumPane(t).apply { setPadding(a.dp(34), 0, 0, a.dp(8)) }) }
    }

    private val gunYaz = SimpleDateFormat("d MMMM EEEE", Dil.yerel)
    private fun gunAdi(k: String) = runCatching { gunYaz.format(SimpleDateFormat("yyyyMMdd", Locale.US).parse(k)!!) }.getOrDefault(k)

    /** İşin altında açılan durum: en üstte ne beklediği, sonra son yazılan, altında öncekiler */
    private fun durumPane(t: GoalTask): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), 0, 0, a.dp(8))
        if (t.bekliyor) addView(a.label(if (t.bekle == "?") "Bekliyor" else "Bekliyor · ${gunAdi(t.bekle)} günü geri gelir", 13.5f, Look.accent).apply { setPadding(0, 0, 0, a.dp(4)) })
        val g = SimpleDateFormat("d MMM", Dil.yerel)
        t.durum.reversed().forEachIndexed { i, d -> addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(5), 0, a.dp(5))
            addView(a.label(g.format(Date(d.at)), 13f, Look.gray).apply { setPadding(0, a.dp(1), 0, 0) }, LinearLayout.LayoutParams(a.dp(58), WRAP))
            addView(a.label("", 15f, if (i == 0) Look.fg else Look.gray).apply { text = d.soz }, LinearLayout.LayoutParams(0, WRAP, 1f))
            setOnClickListener { a.choose(d.soz, listOf("Düzenle", "Sil")) { w ->
                if (w == 0) a.ask("Görevin durumu", d.soz) { n -> if (n.isNotEmpty()) { d.soz = n; Goals.save(); refresh() } }
                else { t.durum.remove(d); Goals.save(); refresh() } } }
        }) }
        addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL
            fun bag(s: String, f: () -> Unit) = addView(a.label(s, 14f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(44); setPadding(0, 0, a.dp(22), 0); setOnClickListener { a.buzz(); f() } })
            bag("+  Durum yaz") { durumYaz(t) }
            if (t.bekliyor) { bag("Günü değiştir") { bekleSor(t) }; bag("Bugüne al") { Goals.beklemesin(a, t); refresh() } }
        })
    }

    /** Ne olduğunu yazar, sonra ne zaman dönüleceğini sorar. Soru cevapsız kalsa da yazılan durur */
    private fun durumYaz(t: GoalTask) = a.ask("Görevin durumu\nNe oldu? Örnek: Aradım, haber bekliyorum", "") { s ->
        if (s.isEmpty()) return@ask
        t.durum += Durum(System.currentTimeMillis(), s); durumAcik.add(t.id); Goals.save(); refresh(); bekleSor(t, true)
    }

    private fun bekleSor(t: GoalTask, yeni: Boolean = false) {
        fun gun(n: Int) = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, n) }
        fun anahtar(c: Calendar) = SimpleDateFormat("yyyyMMdd", Locale.US).format(c.time)
        fun koy(k: String) { val yap = { Goals.beklet(a, t, k); a.toast(if (k == "?") "Bekleyenler'e alındı" else "Geri gelir: ${gunAdi(k)}"); refresh() }
            if (Build.VERSION.SDK_INT >= 33 && k != "?" && !Reminders.canNotify(a)) a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9)
            if (Goals.tutuyor(t)) a.slowConfirm("Beklemeye alınsın mı?", "Bu iş görev kilidini tutuyor.", 15, quick = true) { yap() } else yap() }
        val pzt = (1..7).first { gun(it).get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY }
        val s = mutableListOf<Pair<String, () -> Unit>>("Yarın" to { koy(anahtar(gun(1))) })
        if (pzt > 1) s += "Pazartesi" to { koy(anahtar(gun(pzt))) }
        s += "Bir hafta sonra" to { koy(anahtar(gun(7))) }
        s += "Başka gün…" to { val n = gun(1); DatePickerDialog(a, Look.dialogTheme, { _, y, mo, d -> koy(String.format(Locale.US, "%04d%02d%02d", y, mo + 1, d)) },
            n.get(Calendar.YEAR), n.get(Calendar.MONTH), n.get(Calendar.DAY_OF_MONTH)).apply { datePicker.minDate = gun(1).timeInMillis - 1000 }.show() }
        s += "Belli değil, bekliyorum" to { koy("?") }
        if (yeni) s += (if (t.bekliyor) "Günü değişmesin" else "Beklemeye alma, yalnız yaz") to {}
        a.choose("Ne zaman dönelim?\nO güne kadar Bekleyenler'de durur, günü gelince hatırlatılır.", s.map { it.first }) { s[it].second() }
    }

    private fun cardBox(bg: android.graphics.drawable.Drawable? = null, cycle: (() -> Unit)? = null): LinearLayout {
        if (sekmeli) return LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }.also { list.addView(it, LinearLayout.LayoutParams(MATCH, WRAP)) }
        // grup kartının kendi rengi var (renk noktası); diğer kartlar (Bugün, gelen kutusu) tek tek boyanabilir
        val c = (if (bg != null || cycle != null) PCard(a, "tg", 16, cycle) { bg ?: a.areaBg("gorev", 16) }
            else PCard(a, "t", 16, null) { a.areaBg("gorev", 16) }).apply {
            setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(6))
        }
        list.addView(c, LinearLayout.LayoutParams(MATCH, WRAP))
        return c
    }

    private fun section(t: String) {
        list.addView(a.label(t.uppercase(Locale("tr")), 12f, Look.gray).apply {
            letterSpacing = 0.15f
            setPadding(0, a.dp(26), 0, a.dp(6))
        })
    }

    private fun pairRow(l: String, r: String, color: Int, onClick: () -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = a.dp(44)
        setOnClickListener { onClick() }
        addView(a.label(l, 16f, color).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(a.label(r, 13f, Look.gray).apply { setPadding(a.dp(10), 0, 0, 0) })
    }

    // ---- işlemler

    private fun newGroup() {
        val opts = mutableListOf("Görev grubu")
        if (!Arama.callsGroup) opts += "Arayacaklarım (bir kez aranacaklar)"
        if (!Arama.halGroup) opts += "Hal hatır (düzenli aranacaklar)"
        if (Fikir.enabled && !inboxShown) opts += "Gelen kutusu (fikirler)"
        if (opts.size == 1) { newTaskGroup(); return }
        a.choose("Yeni grup", opts) { w ->
            when {
                opts[w].startsWith("Arayacaklarım") -> { Arama.callsGroup = true; refresh() }
                opts[w].startsWith("Hal hatır") -> { Arama.halGroup = true; Yol.init(a); refresh() }
                opts[w].startsWith("Gelen kutusu") -> { inboxShown = true; refresh() }
                else -> newTaskGroup()
            }
        }
    }

    /** Arayacaklarım ve Hal hatır grupları (kaldırılınca kayıtlar silinmez) */
    private fun callsMenu() = a.choose("Arayacaklarım", listOf("Kişi ekle", "Bölümleri sırala", "Grubu Görevler'den kaldır")) { w ->
        when (w) { 0 -> Arama.editCall(a, null) { refresh() }; 1 -> sortSections("calls"); else -> { Arama.callsGroup = false; refresh() } } }
    private fun halMenu() = a.choose("Hal hatır", listOf("Kişi ekle", "Bölümleri sırala", "Grubu Görevler'den kaldır")) { w ->
        when (w) { 0 -> Arama.editPerson(a, null) { refresh() }; 1 -> sortSections("hal"); else -> { Arama.halGroup = false; refresh() } } }
    private fun callsSection() {
        val n = Arama.dueCalls()
        val open = specialHead("calls", "Arayacaklarım", Arama.calls().size, n > 0, { Arama.editCall(a, null) { refresh() } }) { callsMenu() }
        if (open) Arama.callsBlock(a, cardBox()) { refresh() }
    }

    private fun halSection() {
        Yol.init(a)
        val n = Yol.people().count { Yol.due(it) }
        val open = specialHead("hal", "Hal hatır", Yol.people().size, n > 0, { Arama.editPerson(a, null) { refresh() } }) { halMenu() }
        if (!open) return
        Arama.halBlock(a, cardBox()) { refresh() }
        if (Db.featYol && Yol.on("ilgi")) list.addView(a.label("Bu liste Ahiret Yolum'daki hal hatır listesiyle aynıdır.", 12f, Look.dim).apply { setPadding(0, a.dp(6), 0, 0) })
    }

    private fun taskNames(): LinkedHashMap<String, String> = linkedMapOf<String, String>("today" to "Bugün").apply {
        put("remind", "Hatırlatıcılar"); Goals.groups.forEach { put("g:${it.id}", it.name) }; put("wait", "Bekleyenler")
        if (Arama.callsGroup) put("calls", "Arayacaklarım"); if (Arama.halGroup) put("hal", "Hal hatır"); if (Fikir.enabled && inboxShown) put("inbox", "Gelen kutusu")
    }

    /** Görevler'deki bölümleri sürükleyerek sırala */
    fun sortSections(lifted: String? = null) {
        val names = linkedMapOf<String, String>("today" to "Bugün")
        if (Goals.upcoming().isNotEmpty()) names["remind"] = "Hatırlatıcılar"
        Goals.groups.forEach { names["g:${it.id}"] = it.name }
        if (Goals.bekleyen().isNotEmpty()) names["wait"] = "Bekleyenler"
        if (Arama.callsGroup) names["calls"] = "Arayacaklarım"
        if (Arama.halGroup) names["hal"] = "Hal hatır"
        if (Fikir.enabled && inboxShown) names["inbox"] = "Gelen kutusu"
        val all = linkedMapOf<String, String>().apply { put("today", ""); put("remind", ""); Goals.groups.forEach { put("g:${it.id}", "") }; put("wait", ""); put("calls", ""); put("hal", ""); put("inbox", "") }
        val ord = Sirala.order("tgOrder", all.keys.toList()).filter { it in names }
        Sirala.sheet(a, "Bölümleri sırala", ord.map { it to names[it]!! }, lifted) { res ->
            // görünmeyenler eski yerlerine göre korunur
            val full = Sirala.order("tgOrder", all.keys.toList()).toMutableList()
            val slots = full.withIndex().filter { it.value in names }.map { it.index }
            res.forEachIndexed { i, k -> full[slots[i]] = k }
            Sirala.save("tgOrder", full)
            // grupların kendi sırası da aynı olsun
            val gs = res.filter { it.startsWith("g:") }.mapNotNull { k -> Goals.groups.firstOrNull { "g:${it.id}" == k } }
            if (gs.size == Goals.groups.size) { Goals.groups.clear(); Goals.groups.addAll(gs); Goals.save() }
            refresh()
        }
    }

    private var inboxShown: Boolean
        get() = Db.flag("tgInbox", true)
        set(v) = Db.setFlag("tgInbox", v)

    /**
     * Bütün bölümlerin tek tip başlığı: [nokta] BAŞLIK … sayı  +
     * Dokun: aç/kapat (kapalıyken başta ›). Basılı tut: menü. Sayı açıkken de kapalıyken de görünür.
     * dot: renkli nokta; null ise içi boş halka (başlıklar aynı hizada dursun).
     */
    private fun head(title: String, titleColor: Int, dot: Int?, count: Int, collapsed: Boolean,
                     toggle: () -> Unit, add: (() -> Unit)?, dotClick: (() -> Unit)? = null, menu: () -> Unit) {
        // sekmeli görünümde başlık yalnız bir yazı: nokta, kutu ve menü düğmesi yok (menü basılı tutunca)
        if (sekmeli) { list.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(20), 0, 0); minimumHeight = a.dp(44)
            setOnClickListener { toggle() }; setOnLongClickListener { a.buzz(); menu(); true }
            addView(a.label((if (collapsed) "›  " else "") + title, 14f, titleColor), LinearLayout.LayoutParams(0, WRAP, 1f))
            if (count > 0 && collapsed) addView(a.label("$count", 13f, Look.gray))
            if (add != null) addView(a.label("+", 22f, Look.gray).apply { setPadding(a.dp(14), 0, a.dp(4), 0); setOnClickListener { add() } }) }); return }
        list.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(18), 0, a.dp(4))
            setOnClickListener { toggle() }
            setOnLongClickListener { a.buzz(); menu(); true }
            addView(android.widget.FrameLayout(a).apply {
                setPadding(0, a.dp(8), a.dp(12), a.dp(8))
                addView(View(a).apply {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        if (dot != null) setColor(dot) else { setColor(0); setStroke(a.dp(1), Look.gray) }
                    }
                }, android.widget.FrameLayout.LayoutParams(a.dp(12), a.dp(12)))
                if (dotClick != null) setOnClickListener { dotClick() }
            })
            addView(a.label((if (collapsed) "›  " else "") + title.uppercase(Locale("tr")), 12f, titleColor).apply { letterSpacing = 0.15f }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(a.label(if (count > 0) "$count" else "", 12f, Look.dim).apply { setPadding(a.dp(8), 0, a.dp(6), 0) })
            addView(a.label(if (add != null) "+" else "⋯", if (add != null) 22f else 20f, Look.gray).apply {
                setPadding(a.dp(12), 0, a.dp(4), 0)
                setOnClickListener { if (add != null) add() else menu() }
            })
        })
    }

    /** Özel grup başlığı (Arayacaklarım, Hal hatır): tek tip başlıkla. Döndürür: açık mı */
    private fun specialHead(key: String, t: String, count: Int, hot: Boolean, add: () -> Unit, menu: () -> Unit): Boolean {
        val col = Db.flag("tgCol_$key")
        head(t, if (hot) Look.accent else Look.gray, if (hot) Look.accent else null, count, col,
            { Db.setFlag("tgCol_$key", !col); refresh() }, add, menu = menu)
        return !col
    }

    private fun newTaskGroup() = a.ask("Grup adı (ör. Dernek hedefleri)", "") { n ->
        if (n.isEmpty()) return@ask
        a.choose("$n · renk", listOf("Renksiz") + Look.SWATCH.map { it.first }) { c ->
            val g = Goal(Goals.newId(), n, c - 1); Goals.groups += g; sekme = "g:${g.id}"
            Goals.save(); refresh()
        }
    }

    /** Görev kutusundaki "+ Ekle" */
    fun yeniIs() = addTodayTask()
    private fun addTodayMenu() {
        if (!Db.featYol) { addTodayTask(); return }
        a.choose("Bugüne ekle", listOf("Yeni iş yaz", "Ahiret Yolum'dan seç")) { w ->
            if (w == 0) addTodayTask() else YolBugun.pickFlow(a) { refresh() }
        }
    }

    /** Ahiret Yolum'dan gelen iş satırı: tamamlanma kendiliğinden, kilit yanında yazar */
    private fun pickRow(p: YolBugun.Pick): View {
        val done = YolBugun.done(p.k)
        val open = {
            val m = a as? MainActivity
            when {
                m == null -> {}
                p.k == "kuran" || p.k == "meal" -> { QuranText.openMode = if (p.k == "meal") 2 else 0; m.openKuran() }
                else -> m.goLogical(MainActivity.P_YOL)
            }
        }
        if (sekmeli) return sadeSatir(Dil.t(YolBugun.name(p.k)), Dil.t("Ahiret Yolum · " + YolBugun.lockText(p)), done, { if (!done) open() }).apply { setOnLongClickListener { YolBugun.menu(a, p, open) { refresh() }; true } }
        return LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = a.dp(48)
            setOnClickListener { if (!done) open() }
            setOnLongClickListener { YolBugun.menu(a, p, open) { refresh() }; true }
            serit(this, Look.areaColor("ibadet"), done)
            addView(a.label(if (done) "●" else "○", 14f, if (done) Look.dim else Look.areaColor("ibadet")), LinearLayout.LayoutParams(a.dp(22), WRAP))
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                addView(a.label(YolBugun.name(p.k), 17f, if (done) Look.dim else Look.fg).apply {
                    if (done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                })
                addView(a.label("Ahiret Yolum · " + YolBugun.lockText(p), 12f, Look.dim))
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (!done && YolBugun.lockActive(p)) addView(a.label("kilit", 12f, Look.accent).apply { setPadding(a.dp(10), 0, 0, 0) })
        }
    }

    private fun addTodayTask() = a.ask("Bugünün işi", "") { text ->
        if (text.isEmpty()) return@ask
        val g = Goals.groups.firstOrNull { it.name == "Kişisel" } ?: Goals.groups.firstOrNull()
            ?: Goal(Goals.newId(), "Kişisel").also { Goals.groups += it }
        g.tasks.add(0, GoalTask(Goals.newId(), text, day = Db.today()))
        Goals.save(); refresh()
    }

    private fun addTask(g: Goal) = a.ask("${g.name} · yeni iş", "") { text ->
        if (text.isEmpty()) return@ask
        g.tasks.add(0, GoalTask(Goals.newId(), text))
        collapsed.remove(g.id)
        Goals.save(); refresh()
    }

    private fun groupMenu(g: Goal) {
        a.choose(g.name, listOf("Yeniden adlandır", "Bitenleri Yapılanlar'a taşı", "Bölümleri sırala", "Grubu sil", "Renk")) { w ->
            when (w) {
                4 -> pickColor(g)
                0 -> a.ask("Grup adı", g.name) { n -> if (n.isNotEmpty()) { g.name = n; Goals.save(); refresh() } }
                1 -> { Yapilan.tasi { it in g.tasks }; refresh() }
                2 -> sortSections("g:${g.id}")
                3 -> Pencere(a)
                    .setTitle("${g.name} silinsin mi?")
                    .setMessage(if (g.tasks.any { it.done }) "İçindeki işler de silinir. Bitenler Yapılanlar'da kalır." else "İçindeki ${g.tasks.size} iş de silinir.")
                    .setNegativeButton("Vazgeç", null)
                    .setPositiveButton("Sil") { _, _ ->
                        g.tasks.forEach { Reminders.cancel(a, it.id) }; Yapilan.tasi { it in g.tasks }
                        Goals.groups.remove(g); Goals.save(); refresh()
                    }.show()
            }
        }
    }

    /** Kilit yalnız burada konur ve kaldırılır; ne yaptığı söylenir */
    private fun kilitSor(t: GoalTask) {
        if (t.kilit) { a.slowConfirm("Kilit kalksın mı?", "Bu iş bitmeden sosyal medya, video ve oyun açılmasın demiştin.", 15) { t.kilit = false; Goals.save(); FocusService.poke(); refresh() }; return }
        Pencere(a).setTitle("Bu bitmeden açılmasın").setMessage("Bu işi bitirene kadar sosyal medya, video ve oyun açılmaz. Yalnız bugün için geçerli; mesajlar ve aramalar etkilenmez.").setNegativeButton("Vazgeç", null)
            .setPositiveButton("Kilitle") { _, _ -> if (t.bekliyor) Goals.beklemesin(a, t); t.kilit = true; t.day = Db.today(); Goals.save(); FocusService.poke(); refresh() }.show() }

    private fun taskMenu(t: GoalTask) {
        val hasRem = t.remindAt > System.currentTimeMillis() || t.at > 0
        val items = mutableListOf(if (t.done) "Yapılmadı say" else "Yapıldı", "Durum yaz", "Düzenle", if (t.isToday) "Bugünden çıkar" else "Bugüne ekle",
            if (hasRem) "Saati / hatırlatmayı değiştir" else "Saat ve hatırlatma")
        if (hasRem) items += "Saati kaldır"
        if (!t.done) items += if (t.kilit && t.isToday) "Kilidi kaldır" else "Bu bitmeden açılmasın"
        items += "Başka gruba taşı"
        if (!t.done) items += "Arşive taşı"
        items += "Sil"
        a.choose(t.text, items) { w ->
            when (items[w]) {
                "Yapıldı", "Yapılmadı say" -> bitir(t, !t.done)
                "Durum yaz" -> durumYaz(t)
                "Kilidi kaldır" -> kilitSor(t)
                "Bu bitmeden açılmasın" -> { t.kilit = false; kilitSor(t) }
                "Düzenle" -> a.ask("İş", t.text) { n ->
                    if (n.isNotEmpty()) { t.text = n; Goals.save(); Reminders.schedule(a, t); refresh() }
                }
                "Bugüne ekle" -> { if (t.bekliyor) Goals.beklemesin(a, t); t.day = Db.today(); t.done = false; Goals.save(); refresh() }
                "Arşive taşı" -> {
                    val doIt = { t.archived = true; Reminders.cancel(a, t.id); Goals.save(); refresh() }
                    if (Goals.tutuyor(t)) a.slowConfirm("Arşive taşınsın mı?", "Bu iş görev kilidini tutuyor.", 15, quick = true) { doIt() }
                    else doIt()
                }
                "Bugünden çıkar" -> {
                    val doIt = { t.day = ""; t.kilit = false; Goals.save(); refresh() }
                    if (Goals.tutuyor(t)) a.slowConfirm("Bugünden çıkarılsın mı?", "Bu iş görev kilidini tutuyor.", 15) { doIt() }
                    else doIt()
                }
                "Saat ve hatırlatma", "Saati / hatırlatmayı değiştir" -> pickReminder(t)
                "Saati kaldır" -> { t.remindAt = 0; t.at = 0; t.lead = -1; Reminders.cancel(a, t.id); Goals.save(); refresh() }
                "Başka gruba taşı" -> {
                    val others = Goals.groups.filter { t !in it.tasks }
                    if (others.isEmpty()) { a.toast("Başka grup yok"); return@choose }
                    a.choose("Taşı", others.map { it.name }) { i ->
                        Goals.groupOf(t)?.tasks?.remove(t)
                        others[i].tasks.add(0, t)
                        Goals.save(); refresh()
                    }
                }
                "Sil" -> {
                    val doIt = {
                        Reminders.cancel(a, t.id)
                        // bitmiş iş listeden kalkar ama Yapılanlar'da durur; bitmemiş iş tamamen gider
                        if (t.done) { Yapilan.tasi { it === t }; a.toast("Listeden kalktı, Yapılanlar'da duruyor") } else { Goals.groupOf(t)?.tasks?.remove(t); Goals.save() }
                        refresh()
                    }
                    if (Goals.tutuyor(t)) a.slowConfirm("Silinsin mi?", "Bu iş görev kilidini tutuyor.", 15) { doIt() }
                    else doIt()
                }
            }
        }
    }

    /** İşin saati (gün + saat) ve kaç dakika önce haber verileceği. */
    private fun pickReminder(t: GoalTask) {
        if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(a)) {
            a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9)
        }
        val now = Calendar.getInstance()
        val base = if (t.at > 0) Calendar.getInstance().apply { timeInMillis = t.at } else null
        fun pickTime(y: Int, mo: Int, d: Int) {
            a.saatSec("İşin saati", base?.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) } ?: ((now.get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(23) * 60)) { v ->
                val c = Calendar.getInstance().apply { set(y, mo, d, v / 60, v % 60, 0); set(Calendar.MILLISECOND, 0) }
                if (c.timeInMillis <= System.currentTimeMillis()) { a.toast("Geçmiş bir saat seçtin"); return@saatSec }
                pickLead(t, c.timeInMillis)
            }
        }
        val days = listOf("Bugün", "Yarın", "Başka gün…")
        a.choose("İşin günü", days) { w ->
            when (w) {
                0 -> pickTime(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
                1 -> { val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }; pickTime(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)) }
                else -> DatePickerDialog(a, Look.dialogTheme, { _, y, mo, d -> pickTime(y, mo, d) },
                    now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
            }
        }
    }

    private fun pickLead(t: GoalTask, at: Long) {
        val leads = listOf(0 to "Tam vaktinde", 15 to "15 dk önce", 30 to "30 dk önce", 45 to "45 dk önce",
            60 to "1 saat önce", 120 to "2 saat önce", -1 to "Haber verme")
        val hhmm = SimpleDateFormat("d MMM HH:mm", Dil.yerel).format(Date(at))
        a.choose("$hhmm · ne zaman haber verilsin?", leads.map { it.second }) { w ->
            val lead = leads[w].first
            t.at = at; t.lead = lead; t.bekle = ""
            if (lead < 0) {
                t.remindAt = 0; Reminders.cancel(a, t.id); Goals.save(); refresh()
                a.toast("Saat: $hhmm")
                return@choose
            }
            var r = at - lead * 60_000L
            if (r <= System.currentTimeMillis() + 30_000) r = System.currentTimeMillis() + 60_000 // vakti geçtiyse hemen
            pickKind(t, r)
        }
    }

    /** Bildirim mi alarm mı; alarm bir kısıt moduna denk geliyorsa sorar. */
    private fun pickKind(t: GoalTask, r: Long) {
        a.choose("Nasıl haber verilsin?", listOf("Bildirim", "Alarm (titreşerek çalar, Tamam diyene kadar)")) { w ->
            if (w == 0) { t.alarm = false; setReminder(t, r); return@choose }
            if (!TaskAlarm.canFullScreen(a)) {
                Pencere(a).setTitle("Tam ekran bildirim kapalı")
                    .setMessage("Bu izin kapalıyken alarm kilit ekranında açılmaz, yalnızca bildirim olarak gelir; düzgün çalışmaz. Açmak ister misin?")
                    .setPositiveButton("Aç") { _, _ -> runCatching { a.startActivity(android.content.Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", android.net.Uri.parse("package:${a.packageName}"))) } }
                    .setNegativeButton("Böyle kalsın", null).show()
            }
            val sch = Policy.scheduled(r)
            val m = sch.mode
            if (m.id == 0) { t.alarm = true; setReminder(t, r); return@choose }
            val hhmm = SimpleDateFormat("HH:mm", Dil.yerel).format(Date(r))
            val endTxt = sch.until?.let { SimpleDateFormat("HH:mm", Dil.yerel).format(Date(it)) }
            val opts = mutableListOf("Yine de alarm çalsın", "Sessiz bildirim olsun")
            if (sch.until != null) opts += "${m.name} bitince çalsın ($endTxt)"
            a.choose("$hhmm · ${m.name} zamanına denk geliyor", opts) { c ->
                when (c) {
                    0 -> { t.alarm = true; setReminder(t, r) }
                    1 -> { t.alarm = false; setReminder(t, r) }
                    else -> { t.alarm = true; setReminder(t, (sch.until ?: r) + 60_000L) }
                }
            }
        }
    }

    private fun setReminder(t: GoalTask, at: Long) {
        t.remindAt = at
        t.done = false
        Goals.save()
        Reminders.schedule(a, t)
        a.toast("Hatırlatıcı: ${fmtTime.format(Date(at))}")
        refresh()
    }
}

// ======================================================================== Bugün

class TodayPage(private val a: Activity) {
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(24), a.dp(16), a.dp(24), a.dp(48))
    }
    val view: View = ScrollView(a).apply {
        isVerticalScrollBarEnabled = false
        addView(list)
    }
    private val timeFmt = SimpleDateFormat("HH:mm", Dil.yerel)

    fun refresh() {
        list.removeAllViews()
        val top = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(a.pageTitle("Bugün"), LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(a.yardim("bugun"))
        top.addView(Gosterge.editButton(a, "Bugün", ORD_KEY, "bugun", ORD_DEF.map { it to ORD_NAMES[it]!! }, defHidden()) { refresh() })
        list.addView(top)
        if (OnbActivity.reminderCardDue(a)) reminderCard()
        if (Toplu.sorulsun) list.addView(Toplu.kart(a) { refresh() }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(12) })
        // bölümler ve eklenen göstergeler kişinin sırasıyla (Düzenle ya da başlığa basılı tut)
        // sade görünüm: seri ve öneriler başta kapalı
        val simple = Db.simpleUi
        val bolum = linkedMapOf<String, () -> Unit>(
            "notif" to { secNotif() }, "plan" to { secPlan() }, "week" to { secWeek() },
            "seri" to { secSeri() }, "advice" to { secAdvice() }, "usage" to { secUsage() })
        Gosterge.layout(a, list, ORD_KEY, "bugun", "Bugün", ORD_DEF.associateWith { bolum.getValue(it) }, ORD_NAMES, defHidden()) { refresh() }
        list.addView(a.label(if (simple) "Gelişmiş görünüm: seri, hafta, öneriler  ›" else "Sade görünüm  ›", 14f, Look.gray).apply {
            setPadding(0, a.dp(20), 0, a.dp(24))
            setOnClickListener { a.buzz(); Db.setFlag("simpleUi", !simple); refresh() }
        })
    }

    /** Kurulumun son adımı atlandı, bildirim izni yok: bir kez sor */
    private fun reminderCard() {
        val c = card()
        c.addView(a.label("Hatırlatmalar kapalı", 17f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
        c.addView(a.label("Ezan, namaz ve diğer hatırlatmalar gelemiyor; bildirim izni verilmedi.", 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, a.dp(10)) })
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(a.label("Aç", 16f, Look.accent).apply { setPadding(0, a.dp(6), a.dp(28), a.dp(6)); setOnClickListener {
            a.buzz(); Db.setFlag("notifCardDone", true)
            if (Build.VERSION.SDK_INT >= 33) a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9)
            refresh()
        } })
        row.addView(a.label("İstemiyorum", 16f, Look.gray).apply { setPadding(0, a.dp(6), 0, a.dp(6)); setOnClickListener {
            a.buzz(); Db.setFlag("notifCardDone", true); OnbActivity.remindersOff(a); refresh()
        } })
        c.addView(row)
        list.addView(c, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(12) })
    }

    /** Yeni düzende başta: Muhasebe, Bildirimler, uygulamalara göre halka. Plan kartı yalnız haftalık kontrol hazır olunca çıkar */
    private fun defHidden(): Set<String> = if (!Db.simpleUi) emptySet() else if (!Gosterge.yeniDuzen("bugun")) setOf("seri", "advice")
        else setOf("seri", "advice", "usage") + if (Smart.current != null && runCatching { Plan.pending() }.getOrNull() != null) emptySet() else setOf("plan")
    private val ORD_KEY = "todayOrd"
    private val ORD_DEF: List<String> get() = if (Gosterge.yeniDuzen("bugun")) listOf("week", "advice", "notif", "usage", "seri", "plan") else listOf("notif", "plan", "week", "seri", "advice", "usage")
    private val ORD_NAMES = mapOf("notif" to "Bildirimler", "plan" to "Akıllı plan", "week" to "Muhasebe",
        "seri" to "Seri", "advice" to "Öneriler", "usage" to "Ekran süresi")

    /** Bugün sayfasının bölümlerini sürükleyerek sırala */
    private fun sortSheet(lifted: String?) {
        a.buzz()
        Gosterge.pressMenu(a, ORD_NAMES[lifted] ?: "Bölüm", ORD_KEY, "bugun", lifted ?: "", ORD_DEF.map { it to ORD_NAMES[it]!! }, defHidden(),
            { Gosterge.editor(a, "Bugün", ORD_KEY, "bugun", ORD_DEF.map { it to ORD_NAMES[it]!! }, defHidden(), lifted) { refresh() } }) { refresh() }
    }

    private fun View.sortable(id: String): View = apply { setOnLongClickListener { sortSheet(id); true } }

    private fun secNotif() {
        // önce bildirimler (bakılacak şey), sonra kullanım ve seri (düşünülecek şey)
        // ---- bildirimler: panel + bekletilenler
        val active = NotifService.active()
        val held = NotifService.snapshot()
        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(16), 0, a.dp(6))
        }
        head.sortable("notif")
        head.addView(a.label("BİLDİRİMLER" + if (active.size + held.size > 0) "  ${active.size + held.size}" else "", 12f, Look.gray).apply {
            letterSpacing = 0.15f
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(a.label("temizle", 14f, Look.gray).apply {
            setPadding(a.dp(14), a.dp(6), 0, a.dp(6))
            setOnClickListener {
                NotifService.clear(); NotifService.clearSystem()
                a.toast("Bildirimler temizlendi"); refresh()
            }
        })
        list.addView(head)

        if (!NotifService.connected && NotifService.granted(a)) {
            NotifService.ensureBound(a)
            list.addView(card().apply {
                addView(a.label("İzin verilmiş ama sistem bağlantıyı kurmadı", 16f))
                addView(a.label("Güncellemeden sonra olabilir; birkaç dakikada kendiliğinden bağlanır. Bağlanmazsa telefonu yeniden başlat.", 13f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
                addView(a.label("Yeniden bağlan  ›", 15f, Look.fg).apply {
                    setPadding(0, a.dp(10), 0, a.dp(4))
                    setOnClickListener {
                        NotifService.ensureBound(a, force = true)
                        a.toast("Bağlanıyor…")
                        view.postDelayed({ refresh() }, 2500)
                    }
                })
                addView(a.label("Olmazsa: Ayarlar › Uygulamalar › Sadece Telefon › Otomatik başlatma'yı aç, Pil tasarrufu'nu \"Kısıtlama yok\" yap. Son çare: bildirim erişimi anahtarını kapatıp tekrar aç.", 13f, Look.gray).apply {
                    setPadding(0, a.dp(6), 0, 0)
                })
            }, LinearLayout.LayoutParams(MATCH, WRAP))
        } else if (!NotifService.connected) {
            list.addView(card().apply {
                addView(a.label("Bildirim okuma erişimi kapalı", 16f))
                addView(a.label("Aç  ›  (Android 13+: önce Uygulama bilgisi › ⋮ › Kısıtlanmış ayarlara izin ver)", 13f, Look.gray).apply {
                    setPadding(0, a.dp(4), 0, 0)
                })
                setOnClickListener { a.startActivity(Intent(a, SettingsActivity::class.java)) }
            }, LinearLayout.LayoutParams(MATCH, WRAP))
        } else if (active.isEmpty() && held.isEmpty()) {
            list.addView(a.label("Bildirim yok.", 15f, Look.dim))
        } else {
            BildirimPano(a, list) { refresh() }.ciz(active, held)
        }
        // hiç açılmayan bildirimler: kapatmayı önerir
        val oneri = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; list.addView(oneri)
        Thread { val l = runCatching { BildirimOneri.list(a.applicationContext) }.getOrDefault(emptyList())
            if (l.isNotEmpty()) a.runOnUiThread { l.firstOrNull()?.let { i -> oneri.addView(card().apply {
                addView(a.label("${Apps.labelOf(a, i.pkg)}: ${i.n} bildirim, hiç açmadın", 16f)); addView(a.label("Kapatayım mı?  ›", 14f, Look.accent).apply { setPadding(0, a.dp(3), 0, 0) })
                setOnClickListener { a.buzz(); BildirimOneri.menu(a, i) { refresh() } } }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(10) }) } } }.start()
        list.addView(link("Bildirim düzeni  ›") {
            a.startActivity(Intent(a, NotifRulesActivity::class.java))
        })
    }

    private fun secPlan() {
        // ---- kademeli plan
        if (Smart.current != null) {
            section("Akıllı plan", "plan")
            val pend = Plan.pending()
            val c = card().apply { sortable("plan") }
            list.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            c.addView(a.label(Plan.summary(a), 15f).apply { setLineSpacing(0f, 1.25f) })
            if (pend != null) c.addView(a.label("Haftalık kontrol hazır  ›", 15f, Look.accent).apply {
                setPadding(0, a.dp(8), 0, 0)
            })
            c.setOnClickListener { a.startActivity(Intent(a, SmartActivity::class.java)) }
        } else if ((Plan.active || Db.flagInt("planHint") < 3) && Usage.granted(a)) {
            section("Plan", "plan")
            val c = card().apply { sortable("plan") }
            list.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            c.addView(a.label("Akıllı planlama: birkaç soru + kullanım analizi → sana özel takvim.  ›", 15f, Look.gray))
            c.setOnClickListener { a.startActivity(Intent(a, SmartActivity::class.java)) }
        }
    }

    /** Muhasebe: her zaman burada (taşınabilir); pazar akşamı "haftanın muhasebesi hazır" diye öne çıkar */
    private fun secWeek() {
        val ask = Konusma.dueReason(a) != null
        val due = WeekActivity.due() || ask
        list.addView(card().apply {
            addView(a.label(if (ask) "Muhasebe · bir sorum var ?" else if (due) "Haftanın muhasebesi hazır  ›" else "Muhasebe  ›", 17f, if (due) Look.accent else Look.fg))
            val alt = a.label("Gün, hafta, ay", 14f, Look.gray).apply { setPadding(0, a.dp(3), 0, 0) }; addView(alt)
            // kart konuşsun: bugünün iki sayısı
            if (Usage.granted(a)) Thread { val t = runCatching { Usage.today(a) }.getOrNull(); a.runOnUiThread { if (t != null && (t.total >= 60_000 || t.unlocks > 0)) alt.text = "Bugün ${Usage.fmt(t.total)} · ${t.unlocks} kez kilit açtın" } }.start()
            sortable("week")
            setOnClickListener { a.buzz(); a.startActivity(Intent(a, MuhasebeActivity::class.java).apply { if (due) putExtra(MuhasebeActivity.EXTRA_MODE, 1) }) }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(16) })
    }

    private fun secSeri() {
        // ---- seri ve kazanılan vakit
        if (Usage.granted(a)) {
            section("Seri", "seri")
            val sc = card().apply { sortable("seri") }
            val big = a.label("…", 34f, if (Look.colored) Look.accent else Look.fg).apply { typeface = Look.thin }
            val sub = a.label("", 13f, Look.gray)
            val saved = a.label("", 14f, Look.fg).apply { setPadding(0, a.dp(8), 0, 0) }
            sc.addView(big); sc.addView(sub); sc.addView(saved)
            list.addView(sc, LinearLayout.LayoutParams(MATCH, WRAP))
            Thread {
                val st = runCatching { Stats.streak(a) }.getOrDefault(0)
                val today = Stats.distractToday(a) / 60_000
                val sv = Stats.savedMinutes(1)
                val sv7 = Stats.savedMinutes(7)
                val cancels = Stats.cancelsToday()
                val over = runCatching { Stats.oversToday(a) }.getOrDefault(emptyList())
                a.runOnUiThread {
                    big.text = if (st > 0) "$st gün" else "Bugün yeniden başla"
                    sub.text = if (over.isNotEmpty()) "Bugün aşılan: " + over.take(3).joinToString(" · ")
                        else "Seri: bütün sınırların içinde kaldığın günler"
                    saved.text = if (cancels > 0) "Bugün $cancels kez vazgeçtin · ~$sv dk kazandın (7 günde ~$sv7 dk)"
                    else "Bekleme ekranında vazgeçtiğin her giriş burada vakit olarak birikir."
                }
            }.start()
        }
    }

    private fun secAdvice() {
        // ---- öneriler (kısıtsız ama çok kullanılan uygulamalar)
        if (Db.featAdvice && Usage.granted(a)) {
            val holder = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            list.addView(holder)
            Thread {
                val sugs = runCatching { Advice.suggestions(a) }.getOrDefault(emptyList())
                a.runOnUiThread { if (sugs.isNotEmpty()) renderAdvice(holder, sugs) }
            }.start()
        }
    }

    private fun secUsage() {
        // ---- ekran süresi
        section("Ekran süresi", "usage")
        if (!Usage.granted(a)) {
            list.addView(a.label("Kullanım erişimi izni yok (Ayarlar › Kurulum).", 15f, Look.gray))
        } else {
            val t = Usage.today(a)
            val c = card().apply { sortable("usage") }
            c.addView(a.label(Usage.fmt(t.total), 40f).apply { typeface = Look.thin })
            c.addView(a.label("${t.unlocks} kez açıldı", 13f, Look.gray).apply { setPadding(0, 0, 0, a.dp(8)) })
            for (k in Auto.CATS) {
                val ms = t.perApp.filter { Auto.kindOf(it.key) == k }.values.sum()
                val lim = Policy.catLimit(k)
                if (ms < 60_000 && lim == 0) continue
                c.addView(pair(Auto.kindName(k), Usage.fmt(ms) + if (lim > 0) " / $lim dk" else "", Look.catColor(k)))
            }
            c.addView(HistView(a, t.hours), LinearLayout.LayoutParams(MATCH, a.dp(64)).apply { topMargin = a.dp(10); bottomMargin = a.dp(8) })
            for ((pkg, ms) in t.perApp.entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(5)) {
                val lim = Policy.limitOf(pkg)
                c.addView(pair(Apps.labelOf(a, pkg), Usage.fmt(ms) + if (lim > 0) " / $lim dk" else "", Look.catColor(Auto.reportKind(pkg))))
            }
            list.addView(c, LinearLayout.LayoutParams(MATCH, WRAP))
            val links = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            c.setOnClickListener { a.buzz(); a.startActivity(Intent(a, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, 0)) }
            links.addView(link("Muhasebe: günler, haftalar, halka  ›") { a.startActivity(Intent(a, MuhasebeActivity::class.java)) })
            list.addView(links)
        }
    }

    private fun card(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        background = a.cardBg(16)
        setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
    }

    private fun renderAdvice(holder: LinearLayout, sugs: List<Advice.Suggestion>) {
        holder.removeAllViews()
        holder.addView(a.label("ÖNERİLER", 12f, if (Look.colored) Look.accent else Look.gray).apply {
            letterSpacing = 0.15f
            sortable("advice")
            setPadding(0, a.dp(26), 0, a.dp(6))
        })
        for (sg in sugs) {
            val c = card()
            val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            if (Look.colored) Apps.cache.firstOrNull { it.pkg == sg.pkg }?.let { Apps.icon(a, it) }?.let { ic ->
                head.addView(android.widget.ImageView(a).apply { setImageDrawable(ic) },
                    LinearLayout.LayoutParams(a.dp(24), a.dp(24)).apply { rightMargin = a.dp(10) })
            }
            head.addView(a.label(Apps.labelOf(a, sg.pkg), 17f), LinearLayout.LayoutParams(0, WRAP, 1f))
            c.addView(head)
            c.addView(a.label(sg.reason + ". Bir sınır koymak ister misin?", 13.5f, Look.gray).apply { setPadding(0, a.dp(4), 0, a.dp(10)) })
            val lim = Advice.suggestedLimit(sg)
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            fun btn(t: String, strong: Boolean, on: () -> Unit) = a.label(t, 14f, if (strong) Look.bg else Look.fg).apply {
                gravity = Gravity.CENTER
                setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8))
                background = if (strong) android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = a.dp(16).toFloat(); setColor(if (Look.colored) Look.accent else Look.fg)
                } else a.cardBg(16)
                setOnClickListener { on() }
            }
            row.addView(btn("Günde $lim dk", true) {
                Db.edit(sg.pkg) { it.limit = lim }; FocusService.poke()
                a.toast("${Apps.labelOf(a, sg.pkg)}: günde $lim dk"); refresh()
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = a.dp(8) })
            row.addView(btn("Bekletmeli", false) {
                Db.edit(sg.pkg) { it.friction = true }; FocusService.poke(); refresh()
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = a.dp(8) })
            row.addView(btn("Yoksay", false) {
                Db.adviceIgnored = Db.adviceIgnored + sg.pkg; refresh()
            })
            c.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) })
            holder.addView(c, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = a.dp(10) })
        }
    }

    private fun section(t: String, id: String? = null) {
        list.addView(a.label(t.uppercase(Locale("tr")), 12f, Look.gray).apply {
            letterSpacing = 0.15f
            if (id != null) sortable(id)
            setPadding(0, a.dp(26), 0, a.dp(6))
        })
    }

    private fun pair(l: String, r: String, dot: Int? = null): View = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, a.dp(5), 0, a.dp(5))
        if (dot != null && Look.colored) addView(View(a).apply {
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(dot) }
        }, LinearLayout.LayoutParams(a.dp(8), a.dp(8)).apply { rightMargin = a.dp(10) })
        addView(a.label(l, 15f), LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(a.label(r, 14f, Look.gray))
    }

    private fun link(t: String, onClick: () -> Unit): TextView = a.label(t, 14f, Look.gray).apply {
        setPadding(0, a.dp(12), 0, a.dp(4))
        setOnClickListener { onClick() }
    }
}

/** Bekletilen bir bildirimi açar (Android 14 arka plan başlatma kuralına uygun). */
fun Activity.openHeld(h: NotifService.Held) {
    BildirimOneri.clicked(h.pkg)
    val pi = h.intent
    if (pi == null) { Apps.start(this, null, h.pkg); return }
    try {
        if (Build.VERSION.SDK_INT >= 34) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            pi.send(this, 0, null, null, null, null, opts.toBundle())
        } else {
            pi.send()
        }
    } catch (_: Exception) {
        Apps.start(this, null, h.pkg)
    }
}


/** 24 saatlik kullanım çubukları. Alt etikette 0 · 6 · 12 · 18. */
class HistView(ctx: Context, private val hours: LongArray) : View(ctx) {
    private val bar = Paint().apply { color = if (Look.colored) Look.accent else Look.gray; alpha = if (Look.colored) 150 else 255; isAntiAlias = true }
    private val now = Paint().apply { color = Look.fg; isAntiAlias = true }
    private val txt = Paint().apply {
        color = Look.gray; isAntiAlias = true
        textSize = 10.5f * ctx.resources.displayMetrics.scaledDensity
    }
    private val cur = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

    override fun onDraw(canvas: android.graphics.Canvas) {
        val labelH = txt.textSize + 4f
        val top0 = txt.textSize + 6f
        val h = height - labelH - top0
        val w = width / 24f
        val max = (hours.maxOrNull() ?: 0L).coerceAtLeast(60_000L).toFloat()
        for (i in 0 until 24) {
            val v = hours[i] / max
            if (v <= 0f) continue
            val bh = (h * v).coerceAtLeast(2f)
            canvas.drawRect(i * w + w * 0.18f, top0 + h - bh, (i + 1) * w - w * 0.18f, top0 + h, if (i == cur) now else bar)
        }
        // ölçek: en uzun saat, tepedeki ince çizgide yazar
        if ((hours.maxOrNull() ?: 0L) >= 60_000L) {
            txt.textAlign = Paint.Align.RIGHT; canvas.drawText(Dil.t("en çok ${Usage.fmt(max.toLong())}"), width.toFloat(), txt.textSize, txt); txt.textAlign = Paint.Align.LEFT
            txt.alpha = 90; canvas.drawLine(0f, top0, width.toFloat(), top0, txt); txt.alpha = 255
        }
        for (i in intArrayOf(0, 6, 12, 18)) canvas.drawText("$i", i * w + w * 0.18f, height.toFloat() - 2f, txt)
    }
}


