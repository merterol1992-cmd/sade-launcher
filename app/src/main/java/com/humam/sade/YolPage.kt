package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Ana ekranın en solundaki "Yol" sayfası: dava adamının günlük takibi. */
class YolPage(private val a: Activity) : YolSayfa {
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(24), a.dp(16), a.dp(24), a.dp(48))
    }
    override val view: View = ScrollView(a).apply {
        isVerticalScrollBarEnabled = false
        addView(list)
    }

    private val VAKIT = arrayOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")

    // ---- Ahiret Yolum'a özel açık yeşil, saydam görünüm; yeşil = tamam
    private val G get() = Look.accent
    /** Şu an çizilen alan (Bahar temasında kart tonu) */
    private var area = "genel"
    private fun greenBg(r: Int = 18): android.graphics.drawable.Drawable = a.areaBg(area, r)

    /** "Bu hafta" şeridi: dokunulduğunda ana ekran sayfası kaymasın */
    private var strip: android.widget.HorizontalScrollView? = null
    override fun holdsTouch(rawX: Float, rawY: Float): Boolean {
        val v = strip ?: return false
        if (!v.isShown) return false
        val loc = IntArray(2); v.getLocationOnScreen(loc)
        return rawX >= loc[0] && rawX <= loc[0] + v.width && rawY >= loc[1] && rawY <= loc[1] + v.height
    }
    private val VAKIT_IDX = intArrayOf(0, 2, 3, 4, 5)

    override fun refresh() {
        Yol.init(a)
        // yeniden çizerken kaydırma yeri korunur
        val keepY = view.scrollY
        view.post { view.scrollTo(0, keepY) }
        list.removeAllViews()
        val o = Yol.day()

        // başlık
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(a.pageTitle("Ahiret Yolum"), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(a.yardim("yol"))
        head.addView(a.label("⋯", 24f, Look.gray).apply {
            contentDescription = Dil.t("Ahiret Yolum menüsü")
            setPadding(a.dp(16), a.dp(4), a.dp(4), a.dp(8)); setOnClickListener { a.buzz(); topMenu() }
        })
        list.addView(head)

        // ilk açılışta anket (yeni kullanıcı); mevcut kullanıcıya davet kartı
        if (!Ahiret.done) {
            val fresh = (1..14).none { Yol.day(Yol.dayKey(it)).length() > 0 }
            // anket kendiliğinden açılmaz (kurulumun önüne geçiyordu); bu kart davet eder
            @Suppress("UNUSED_VARIABLE") val unused = fresh
            list.addView(card().apply {
                addView(a.label("Ahiret Yolum'u sana göre kuralım", 17f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
                addView(a.label("2–3 küçük hedef seç (namaz, Kur'an, zikir…), her gün işaretle. Oturunca sıradakini öneririm; senin onayın olmadan hiçbir şey değişmez.", 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(4), 0, a.dp(8)) })
                addView(a.label("Başla  ›", 16f, G))
                setOnClickListener { a.buzz(); a.startActivity(Intent(a, AhiretActivity::class.java)) }
            }, lp(12))
        }

        // en üstte: bugün
        area = "genel"
        bugunBlock(o)
        // öğren: namaz, dualar, mübarek zamanlar
        list.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(12), 0, 0)
            for ((t, k) in (if (Db.simpleUi) listOf("Dualar" to "dua") else listOf("Dualar" to "dua", "Mübarek günler" to "zaman", "On Tavsiye" to "benna") + if (Yol.flag("duaDefter", false)) listOf("Dua defterim" to "defter") else emptyList()))
                addView(a.label(t, 13f, G).apply {
                    setPadding(a.dp(12), a.dp(7), a.dp(12), a.dp(7)); background = KartPage.round(a, 14, 0, Look.cardStroke)
                    setOnClickListener { a.buzz(); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, k)) }
                }, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = a.dp(8) })
        }) })


        val simple = Db.simpleUi
        // bu hafta: yana kayan kartlar (öneri / hedef / mübarek gün / sünnet / On Tavsiye) — gelişmiş görünümde
        if (!simple) buHaftaStrip()

        if (Yol.on("muhasebe")) niyetBlock(o)
        if (Yol.on("muhasebe") && Yol.muhasebeOpen() && !Yol.muhasebeDone(o)) muhasebeBlock(o)

        // gruplar kişinin sırasıyla (grup başlığına basılı tut › sırala)
        val groups = linkedMapOf<String, () -> Unit>(
            "g_ibadet" to {
                // dört grup; İbadet açık, diğerleri kapalı gelir (kapalıyken tek satır özet)
                val zs = Yol.zikirItems().withIndex().count { (i, z) -> o.optInt("z$i") >= z.second }
                val farz = (0..4).count { o.optBoolean("f$it") }
                if (group("g_ibadet", "İbadet", listOfNotNull(
                        if (!Yol.on("namaz")) null else if (Mazeret.count(o) == 5) null else "farz $farz/5",
                        if (o.optBoolean("dua")) "dua ✓" else "dua",
                        if (Yol.on("zikir")) "zikir $zs/${Yol.zikirItems().size}" else null).joinToString(" · "), true)) {
                    area = "ibadet"
                    if (Yol.on("namaz") || Yol.on("sunnet") || Yol.on("tesbihat") || Yol.on("nafile")) { key = "namaz"; namazBlock(o); key = "" }
                    area = "dua"
                    run { key = "dua"; duaBlock(o); key = "" }
                    if (Yol.on("zikir")) { key = "zikir"; zikirBlock(o); key = "" }
                }
            },
            "g_kuran" to {
                if ((Yol.on("kuran") || Yol.on("meal") || Yol.on("ezber")) && group("g_kuran", "Kur'an", listOfNotNull(
                        if (Yol.on("kuran")) "${o.optInt("kuran")}/${Yol.kuranGoal} sayfa" else null,
                        if (Yol.on("meal")) "meal ${o.optInt("meal")}/${Yol.mealGoal}" else null,
                        if (Yol.on("ezber")) Yol.ezberler().count { Yol.ezberDue(it) }.takeIf { it > 0 }?.let { "ezber $it tekrar" } else null).joinToString(" · "), false)) {
                    area = "kuran"
                    if (Yol.on("kuran")) { key = "kuran"; kuranBlock(o); key = "" }
                    if (Yol.on("meal")) { key = "meal"; mealBlock(o); key = "" }
                    if (Yol.on("ezber")) { key = "ezber"; ezberBlock(o); key = "" }
                }
            },
            "g_ilim" to {
                if ((Yol.on("hadis") || Yol.on("arapca") || Yol.on("kitap")) && group("g_ilim", "İlim", listOfNotNull(
                        if (Yol.on("hadis")) (if (o.optBoolean("hadis")) "hadis ✓" else "hadis") else null,
                        if (Yol.on("kitap")) "kitap ${o.optInt("kitap")}/${Yol.kitapGoal}" else null).joinToString(" · "), false)) {
                    area = "ilim"
                    if (Yol.on("hadis")) { key = "hadis"; hadisBlock(o); key = "" }
                    if (Yol.on("arapca")) { key = "arapca"; arapcaBlock(o); key = "" }
                    if (Yol.on("kitap")) { key = "kitap"; kitapBlock(o); key = "" }
                }
            },
            "g_hayat" to {
                val dueP = Yol.people().count { Yol.due(it) }
                if ((Yol.on("oruc") || Yol.on("infak", false) || Yol.on("spor")) && group("g_hayat", "Hayat", listOfNotNull(
                        if (Yol.on("oruc") && o.optBoolean("oruc")) "oruçlu" else null,
                        if (Yol.on("spor")) "spor ${Yol.sporThisWeek()}/${Yol.sporGoal}" else null).joinToString(" · "), false)) {
                    area = "kardes"
                    if (Yol.on("infak", false)) infakBlock(o)
                    area = "ibadet"
                    if (Yol.on("oruc")) orucBlock(o)
                    area = "genel"
                    if (Yol.on("spor")) sporBlock(o)
                }
            },
            "ilgi" to {
                // hal hatır: bir görev gibi, en altta ve hep açık
                if (Yol.on("ilgi")) { area = "kardes"; ilgiBlock(); area = "genel" }
            })
        Gosterge.layout(a, list, "ygOrder", "yol", "Ahiret Yolum", groups, YG_NAMES, emptySet()) { refresh() }
        if (Yol.on("muhasebe") && Yol.muhasebeOpen() && Yol.muhasebeDone(o)) {
            section("Gün sonu muhasebesi")
            list.addView(card().apply {
                val n = Yol.niyet(o)
                if (n.isNotEmpty()) addView(a.label("Niyet: $n · " + arrayOf("tutmadım", "kısmen", "tuttum")[o.optInt("niyetOk").coerceIn(0, 2)], 15f))
                addView(a.label("Tavsiye: " + if (o.optInt("tq") == 1) "evet" else "hayır", 15f))
                o.optString("not").takeIf { it.isNotEmpty() }?.let { addView(a.label("“$it”", 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) }) }
                addView(a.label("Dokun: düzelt", 12f, Look.dim).apply { setPadding(0, a.dp(6), 0, 0) })
                setOnClickListener { Yol.edit { it.remove("niyetOk"); it.remove("tq") }; refresh() }
            }, lp(0))
        }
    }

    /** Sayfanın bütün işleri tek menüde: başlık satırında yalnız ⋯ durur */
    private fun topMenu() {
        val simple = Db.simpleUi
        val acts = listOfNotNull<Pair<String, () -> Unit>>(
            if (!Avlu.acik && a is MainActivity) "Yol ve bahçe görünümüne geç" to { Db.setFlag("yolKlasik", false); a.recreate() } else null,
            if (Kisayol.gorunur(a, "yol")) "Ana ekrana ekle" to { Kisayol.bolum(a, "yol"); Unit } else null,
            "Rapor" to { openRapor() },
            "Hikâyem" to { StoryActivity.open(a) },
            "Muhasebe" to { a.startActivity(Intent(a, MuhasebeActivity::class.java)) },
            "Bölümleri düzenle" to { Gosterge.editor(a, "Ahiret Yolum", "ygOrder", "yol", YG_NAMES.toList(), emptySet()) { refresh() } },
            (if (simple) "Gelişmiş görünüm (haftalık kartlar, mübarek günler)" else "Sade görünüm") to { Db.setFlag("simpleUi", !simple); refresh() },
            if (Ahiret.done) "Planı yeniden kur" to { a.startActivity(Intent(a, AhiretActivity::class.java)) } else null,
            "Ayarlar" to { a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "yol")) })
        a.choose("Ahiret Yolum", acts.map { it.first }) { acts[it].second() }
    }

    /** Grup başlığı: büyük yeşil başlık, kapalıyken tek satır özet. Döndürür: açık mı */
    private fun group(key: String, title: String, summary: String, defaultOpen: Boolean): Boolean {
        val open = !Yol.collapsed(key, !defaultOpen)
        val ga = when (key) { "g_ibadet" -> "ibadet"; "g_kuran" -> "kuran"; "g_ilim" -> "ilim"; else -> "kardes" }
        list.addView(PCard(a, "yg", 16, null) { a.areaBg(ga, 16) }.apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
            addView(a.label(title, 18f, if (Look.pastel) Look.areaColor(ga) else G).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
            addView(a.label(if (summary.isNotEmpty()) "  $summary" else "", 13f, Look.gray).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(a.label(if (open) "−" else "+", 20f, if (Look.pastel) Look.areaColor(ga) else G))
            setOnClickListener { a.buzz(); Yol.setCollapsed(key, open); refresh() }
            setOnLongClickListener { a.buzz(); sortGroups(key); true }
        }, lp(22))
        return open
    }

    private val YG_NAMES = linkedMapOf("g_ibadet" to "İbadet", "g_kuran" to "Kur'an", "g_ilim" to "İlim", "g_hayat" to "Hayat", "ilgi" to "Hal hatır")

    /** Ahiret Yolum grubuna basılı tut: kısa menü (sırala, gizle, düzenle) */
    private fun sortGroups(lifted: String?) {
        Gosterge.pressMenu(a, YG_NAMES[lifted] ?: "Grup", "ygOrder", "yol", lifted ?: "", YG_NAMES.toList(), emptySet(),
            { Gosterge.editor(a, "Ahiret Yolum", "ygOrder", "yol", YG_NAMES.toList(), emptySet(), lifted) { refresh() } }) { refresh() }
    }

    /** Bugün: günün halkası, sıradaki vakit, en uzun seri */
    private fun bugunBlock(o: org.json.JSONObject) {
        val (done, total) = Yol.todayScore()
        val f = if (total == 0) 0f else done.toFloat() / total
        val ring = object : View(a) {
            val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
            override fun onDraw(c: android.graphics.Canvas) {
                val sw = a.dp(6).toFloat(); pt.strokeWidth = sw
                val r = android.graphics.RectF(sw, sw, width - sw, height - sw)
                pt.color = android.graphics.Color.argb(50, 76, 175, 122); c.drawArc(r, 0f, 360f, false, pt)
                pt.color = G; c.drawArc(r, -90f, 360f * f, false, pt)
            }
        }
        val box = android.widget.FrameLayout(a)
        box.addView(ring, android.widget.FrameLayout.LayoutParams(a.dp(64), a.dp(64)))
        box.addView(a.label("$done/$total", 16f).apply { gravity = Gravity.CENTER }, android.widget.FrameLayout.LayoutParams(a.dp(64), a.dp(64)))
        var next = ""
        if (Db.hasLocation) runCatching {
            val c = java.util.Calendar.getInstance()
            val m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
            val t = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)
            val idx = intArrayOf(0, 2, 3, 4, 5)
            val k = (0..4).firstOrNull { t[idx[it]] > m }
            next = if (k != null) { val d = t[idx[k]] - m; "${VAKIT[k]}a ${if (d >= 60) "${d / 60} sa ${d % 60} dk" else "$d dk"}" } else "İmsak yarın"
        }
        val best = Yol.STREAK_KEYS.filter { Yol.on(it) }.map { it to Yol.streak(it) }.maxByOrNull { it.second }
        list.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = greenBg(); setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
            addView(box)
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setPadding(a.dp(16), 0, 0, 0)
                addView(a.label(if (done >= total && total > 0) "Bugün tamam, elhamdülillah" else "Bugün", 18f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
                if (next.isNotEmpty()) addView(a.label(next, 14f, Look.gray).apply { setPadding(0, a.dp(2), 0, 0) })
                if (best != null && best.second > 0) addView(a.label("${Yol.PILLARS.firstOrNull { it.first == best.first }?.second ?: best.first} serisi ${best.second} gün · Rapor ›", 13f, G).apply { setPadding(0, a.dp(2), 0, 0) })
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            setOnClickListener { openRapor() }
        }, lp(14))
    }

    /** Bu hafta kartlarını yana kayan bir şeride toplar */
    private fun buHaftaStrip() {
        area = "genel"
        val before = list.childCount
        buHaftaBlock()
        val added = (before until list.childCount).map { list.getChildAt(it) }
        added.forEach { list.removeView(it) }
        val cards = added.filter { it !is TextView }
        if (cards.isEmpty()) { strip = null; return }
        list.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(20), 0, a.dp(6))
            addView(a.label("BU HAFTA", 11f, G).apply { letterSpacing = 0.15f }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(a.label(if (cards.size > 1) "${cards.size} kart · kaydır" else "", 11f, Look.dim))
        })
        val w = a.resources.displayMetrics.widthPixels - a.dp(48) - a.dp(28)
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        cards.forEachIndexed { i, v ->
            v.layoutParams = LinearLayout.LayoutParams(w, WRAP).apply { if (i > 0) leftMargin = a.dp(10) }
            if (v.background == null) v.background = greenBg()
            row.addView(v)
        }
        val dots = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, a.dp(8), 0, 0) }
        fun paintDots(sel: Int) {
            dots.removeAllViews()
            if (cards.size < 2) return
            for (i in cards.indices) dots.addView(View(a).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (i == sel) G else Look.dim) }
            }, LinearLayout.LayoutParams(a.dp(6), a.dp(6)).apply { leftMargin = a.dp(3); rightMargin = a.dp(3) })
        }
        var cur = stripIdx.coerceIn(0, cards.size - 1)
        // eşit kartlar: en uzunu belirler (en çok 280 dp); kısa kartlar dikeyde ortalanır, çok uzun metin kısalır
        val cap = a.dp(280)
        val hs = cards.map { v ->
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            v.measuredHeight
        }
        val tall = hs.maxOrNull() ?: 0
        val H = minOf(tall, cap)
        cards.forEachIndexed { i, v ->
            if (hs[i] > H) shorten(v)
            (v as? LinearLayout)?.gravity = Gravity.CENTER_VERTICAL
            v.layoutParams = (v.layoutParams as LinearLayout.LayoutParams).apply { height = H }
        }
        val sv = object : android.widget.HorizontalScrollView(a) {
            var x0 = 0f; var y0 = 0f; var horiz = false
            override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean {
                // küçük yatay hareketi hemen sahiplen: dikey kaydırma çalmasın
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; horiz = false }
                    android.view.MotionEvent.ACTION_MOVE -> if (!horiz && Math.abs(e.x - x0) > a.dp(6) && Math.abs(e.x - x0) > Math.abs(e.y - y0)) {
                        horiz = true; parent?.requestDisallowInterceptTouchEvent(true); return true
                    }
                }
                return super.onInterceptTouchEvent(e)
            }
            override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
                if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) { x0 = e.x; y0 = e.y }
                if (e.actionMasked == android.view.MotionEvent.ACTION_MOVE) parent?.requestDisallowInterceptTouchEvent(true)
                val r = super.onTouchEvent(e)
                if (e.actionMasked == android.view.MotionEvent.ACTION_UP || e.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                    // kısa bir kaydırma (kart genişliğinin %12'si) bile sonraki/önceki karta geçirir
                    val step = w + a.dp(10)
                    val dx = e.x - x0
                    val i = when {
                        dx < -w * 0.12f -> cur + 1
                        dx > w * 0.12f -> cur - 1
                        else -> ((scrollX + step / 2) / step)
                    }.coerceIn(0, cards.size - 1)
                    cur = i; stripIdx = i
                    post { smoothScrollTo(i * step, 0); paintDots(i) }
                }
                return r
            }
            override fun fling(velocityX: Int) { /* yapışma kendimiz */ }
        }.apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(row) }
        strip = sv
        // kartlar aynı yükseklikte: en uzunu belirler
        list.addView(sv, lp(0))
        paintDots(cur)
        if (cur > 0) sv.post { sv.scrollTo(cur * (w + a.dp(10)), 0) }
        list.addView(dots)
    }

    /** Şeritte kaldığı kart (yeniden çizimde başa dönmesin) */
    private var stripIdx = 0

    /** Kartın uzun metinlerini kısalt (dokununca ayrıntı açılır) */
    private fun shorten(v: View) {
        if (v is TextView) { if (v.text.length > 90) { v.maxLines = 4; v.ellipsize = android.text.TextUtils.TruncateAt.END }; return }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) shorten(v.getChildAt(i))
    }

    /** Bu hafta: önce plan önerisi (ekle / hafiflet), yoksa haftalık hedef ya da eksiğe göre tavsiye; altında haftanın sünneti ve On Tavsiye */
    private fun buHaftaBlock() {
        ramazanBlock()
        runCatching { Icerik.yaklasan(3) }.getOrDefault(emptyList()).firstOrNull()?.let { (off, z) ->
            list.addView(card().apply {
                addView(a.label(if (off == 0) "BUGÜN" else if (off == 1) "YARIN" else "$off GÜN SONRA", 11f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, 0, 0, a.dp(6)) })
                addView(a.label(z.ad, 18f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
                addView(a.label(z.not, 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(4), 0, 0) })
                if (z.kaynak.isNotEmpty()) addView(a.label("— ${z.kaynak}", 12f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
                setOnClickListener { a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "zaman")) }
            }, lp(12))
        }
        list.addView(a.label("BU HAFTA · rapor ›", 11f, Look.gray).apply {
            letterSpacing = 0.15f; setPadding(0, a.dp(18), 0, a.dp(6)); setOnClickListener { openRapor() }
        })
        val sug = runCatching { Ahiret.suggestion() }.getOrNull()
        val g = Rehber.goal()
        val oq = if (sug == null) runCatching { Ahiret.autoQuestion() }.getOrNull() else null
        when {
            oq != null -> list.addView(card().apply {
                addView(a.label("${Ahiret.nameOf(oq)}", 18f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
                addView(a.label("Bu ameli artık hatırlatma olmadan, düşünmeden yapıyor musun?", 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(4), 0, a.dp(10)) })
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
                for ((t, v) in listOf("Evet" to 2, "Çoğu zaman" to 1, "Hayır" to 0))
                    row.addView(chip(t, false) { Ahiret.setAuto(oq, v); a.toast(if (v > 0) "Kaydettim; oturunca sıradaki adımı önereceğim" else "Tamam, acele yok"); refresh() }, chipLp())
                addView(row)
                addView(a.label("Cevabın, bir sonraki adımın ne zaman ekleneceğini belirler.", 12f, Look.dim).apply { setPadding(0, a.dp(8), 0, 0) })
            }, lp(0))
            sug != null -> list.addView(card().apply {
                addView(a.label(sug.title, 18f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
                addView(a.label(sug.body, 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(4), 0, a.dp(8)) })
                addView(a.label("“${sug.soz.first}”", 14f).apply { setLineSpacing(0f, 1.3f) })
                addView(a.label("— ${sug.soz.second}", 12f, Look.gray).apply { setPadding(0, a.dp(4), 0, a.dp(10)) })
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(chip(if (sug.up) "Evet, ekle" else "Evet, hafiflet", true) { val ok = { Ahiret.accept(sug); a.toast("Planın güncellendi"); refresh() }; if (sug.up) ok() else a.withParent("Plan hafiflesin mi?") { ok() } }, LinearLayout.LayoutParams(WRAP, WRAP))
                row.addView(chip("Şimdi değil", false) { Ahiret.reject(sug.id); refresh() }, chipLp())
                addView(row)
            }, lp(0))
            g != null -> list.addView(RaporActivity.goalCard(a, g) { refresh() }.apply { background = greenBg(); setOnClickListener { openRapor() } }, lp(0))
            else -> Rehber.advices().firstOrNull()?.takeIf { Db.flagStr("rehberHide") != Yol.dayKey() }?.let { ad ->
                list.addView(RaporActivity.adviceCard(a, ad, true) { refresh() }.apply { background = greenBg();
                    setOnClickListener { openRapor() }
                    setOnLongClickListener { a.choose(ad.title, listOf("Bugün gösterme")) { Db.setFlagStr("rehberHide", Yol.dayKey()); refresh() }; true }
                }, lp(0))
            }
        }
        if (Yol.on("kehf") || Yol.on("toplum")) haftalikBlock()
        if (Yol.on("sunnetler")) sunnetBlock()
        if (Yol.on("benna")) {
            val di = Yol.focus()
            list.addView(card().apply {
                addView(a.label("ON TAVSİYE · ${di + 1}", 11f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, 0, 0, a.dp(6)) })
                addView(a.label(Yol.BENNA[di], 15f).apply { setLineSpacing(0f, 1.3f) })
                addView(a.label("— ${Yol.BENNA_SRC} · dokun: başka birini seç", 12f, Look.gray).apply { setPadding(0, a.dp(6), 0, 0) })
                addView(a.label("Tümünü oku ›", 14f, Look.accent).apply {
                    setPadding(0, a.dp(8), 0, 0)
                    setOnClickListener { a.buzz(); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "benna")) }
                })
                setOnClickListener {
                    a.choose("Bu hafta hangi tavsiye?", Yol.BENNA.mapIndexed { i, t -> "${i + 1}. " + t.take(60) + if (t.length > 60) "…" else "" }) { i -> Yol.setFocus(i); refresh() }
                }
                setOnLongClickListener { a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "benna")); true }
            }, lp(10))
        }
    }

    /** Haftalık: Cuma Kehf ve cemaat/sohbet/iyiliği tavsiye. Puanlanmaz; hatırlatma ve kendine soru. */
    private fun haftalikBlock() {
        val cal = java.util.Calendar.getInstance()
        val dow = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7           // pazartesi 0
        val week = (0..dow).map { Yol.day(Yol.dayKey(it)) }
        val o = Yol.day()
        list.addView(card().apply {
            addView(a.label("HAFTALIK", 11f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, 0, 0, a.dp(6)) })
            if (Yol.on("kehf")) {
                val read = week.any { it.optBoolean("kehf") }
                val friday = cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY
                addView(a.label(when { read -> "Kehf bu hafta okundu ✓"; friday -> "Bugün Cuma: Kehf sûresi"; else -> "Cuma: Kehf sûresi" }, 16f))
                if (friday || o.optBoolean("kehf")) addView(chip(if (o.optBoolean("kehf")) "Okudum ✓" else "Okudum", o.optBoolean("kehf")) { Yol.toggle("kehf"); refresh() },
                    LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = a.dp(8) })
            }
            if (Yol.on("toplum")) {
                addView(a.label("Bu hafta", 16f).apply { setPadding(0, if (Yol.on("kehf")) a.dp(14) else 0, 0, 0) })
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(8), 0, 0) }
                for ((t, f) in listOf("Cemaatle kıldım" to "cm", "Sohbete katıldım" to "sohbet", "İyiliği tavsiye ettim" to "davet")) {
                    val n = week.count { it.optBoolean(f) }
                    val on = o.optBoolean(f)
                    row.addView(chip(t + if (n > 0) " · $n" else "", on) { Yol.toggle(f); refresh() }, chipLp())
                }
                addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) })
                addView(a.label("“${Ahiret.CEMAAT.first}” — ${Ahiret.CEMAAT.second}. Puanlanmaz; kendine hatırlatma.", 12f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(8), 0, 0) })
            }
        }, lp(10))
    }

    /** Dua: hafif işaret; seriye ve puana girmez, eksik diye gösterilmez */
    private fun duaBlock(o: org.json.JSONObject) {
        val done = o.optBoolean("dua")
        val week = (0..6).count { Yol.day(Yol.dayKey(it)).optBoolean("dua") }
        val defter = runCatching { org.json.JSONArray(Yol.text("duaDefter", "[]")) }.getOrNull()?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.filter { !it.optBoolean("ok") } }?.takeIf { !Ozel.kilitli(a) } ?: emptyList()
        list.addView(card().apply {
            addView(a.label("Bugün Rabbinle konuştun mu?", 15f, Look.gray))
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(8), 0, 0) }
            row.addView(chip(if (done) "Bugün dua ettim ✓" else "Bugün dua ettim", done) {
                Yol.toggle("dua")
                if (!done && Yol.flag("duaDefter", false) && defter.isNotEmpty())
                    a.choose("Defterindeki dualar", defter.map { "• " + it.optString("t") }) { }
                refresh()
            }, LinearLayout.LayoutParams(WRAP, WRAP))
            row.addView(a.label("  bu hafta $week gün", 13f, Look.gray), LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(a.label("Dualar ›", 14f, G).apply {
                setPadding(a.dp(10), a.dp(6), 0, a.dp(6))
                setOnClickListener { a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")) }
            })
            addView(row)
            // içten dua: ikinci katman; kişinin kendine sorduğu kısa bir soru
            if (Yol.on("icten")) {
                val ic = o.optBoolean("icten")
                val icWeek = (0..6).count { Yol.day(Yol.dayKey(it)).optBoolean("icten") }
                val r2 = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(8), 0, 0) }
                r2.addView(chip(if (ic) "İçten dua ✓" else "İçten dua", ic) {
                    if (ic) { Yol.edit { it.put("icten", false) }; refresh() }
                    else a.choose("Kalbin oradaydı mı?\nNe istediğini bilerek, kabul edileceğine inanarak, dilinle birlikte kalbinle.",
                        listOf("Evet, içten dua ettim", "Hayır, dilimle söyledim")) { i ->
                        if (i == 0) { Yol.edit { it.put("icten", true); if (!it.optBoolean("dua")) it.put("dua", true) }; refresh() }
                        else a.toast("Dürüst cevap da bir adım. Bu gece secdede bir dene.")
                    }
                }, LinearLayout.LayoutParams(WRAP, WRAP))
                r2.addView(a.label("  bu hafta $icWeek gün", 13f, Look.gray), LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(r2)
                if (!ic) addView(a.label("“${Ahiret.ICTEN.first}” — ${Ahiret.ICTEN.second}", 12f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(8), 0, 0) })
            }
        }, lp(10))
    }

    /** Ramazan: sahur/iftar, oruç ve teravih işareti, hatim hedefi (Ramazan bitince eski hedefe dönülür) */
    private fun ramazanBlock() {
        val (_, m, _) = Yol.hijri()
        if (m != 8) {
            if (Yol.flag("ramGoal", false)) { Yol.setNum("kuranGoal", Yol.num("kuranGoalOld", 1)); Yol.setFlag("ramGoal", false) }
            return
        }
        val o = Yol.day()
        list.addView(card().apply {
            addView(a.label("RAMAZAN · ${Yol.hijriText()}", 11f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, 0, 0, a.dp(6)) })
            Yol.sahurIftar()?.let { addView(a.label(it, 20f, G)) }
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(10), 0, 0) }
            row.addView(chip("Oruçluyum", o.optBoolean("oruc")) { Yol.toggle("oruc"); refresh() }, LinearLayout.LayoutParams(WRAP, WRAP))
            row.addView(chip("Teravih", o.optBoolean("teravih")) { Yol.toggle("teravih"); refresh() }, chipLp())
            addView(row)
            if (Yol.on("kuran") && !Yol.flag("ramGoal", false) && Yol.kuranGoal < 20) addView(a.label("Ramazan'da hatim: günde 20 sayfa yap  ›", 14f, G).apply {
                setPadding(0, a.dp(12), 0, 0)
                setOnClickListener { Yol.setNum("kuranGoalOld", Yol.kuranGoal); Yol.setNum("kuranGoal", 20); Yol.setFlag("ramGoal", true); a.toast("Ramazan boyunca günde 20 sayfa; bayramda eski hedefe dönülür"); refresh() }
            })
            addView(a.label("“Kim inanarak ve sevabını Allah'tan umarak Ramazan orucunu tutarsa geçmiş günahları bağışlanır.” — Buhârî, Îmân 28; Müslim, Müsâfirîn 175", 12.5f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(10), 0, 0) })
        }, lp(12))
    }

    /** İnfak: haftanın seçilen günlerinde; tutar sorulmaz, sadece yapıldı işareti */
    private fun infakBlock(o: org.json.JSONObject) {
        val days = Yol.num("infakDays", 0)
        val dow = (java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7   // Pazartesi = 0
        val week = (0..dow).count { Yol.day(Yol.dayKey(it)).optBoolean("infak") }
        if (!header("infak", "İnfak", "bu hafta $week / ${Integer.bitCount(days)} gün")) return
        val c = card()
        c.addView(a.label("Hangi günler?", 13f, Look.gray))
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(6), 0, a.dp(8)) }
        listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEachIndexed { i, t ->
            row.addView(chip(t, days and (1 shl i) != 0) { Yol.setNum("infakDays", days xor (1 shl i)); refresh() }.apply { minWidth = 0; maxLines = 1; textSize = 13f; setPadding(0, a.dp(7), 0, a.dp(7)) },
                LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = a.dp(3) })
        }
        c.addView(row)
        if (days and (1 shl dow) != 0 || o.optBoolean("infak")) c.addView(chip(if (o.optBoolean("infak")) "Bugün infak ettim ✓" else "Bugün infak ettim", o.optBoolean("infak")) { Yol.toggle("infak"); refresh() })
        c.addView(a.label("“Sadaka malı eksiltmez.” — Müslim, Birr 69 · “Yetimi koruyup gözeten kimse ile ben cennette şöyle yan yanayız.” — Buhârî, Talâk 25", 12.5f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(10), 0, 0) })
        list.addView(c, lp(0))
    }

    /** Haftanın unutulmuş sünneti: hayatında olmayanlardan; her gün "bugün yaptım", yerleşince "hayatımda var" */
    private fun sunnetBlock() {
        val prevArea = area; area = "ibadet"
        val s = Sunnetler.current()
        val o = Yol.day()
        val week = (0..6).count { Yol.day(Yol.dayKey(it)).optString("sunY") == s[0] }
        val hasN = Sunnetler.has().size
        list.addView(card().apply {
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(a.label("HAFTANIN SÜNNETİ", 11f, Look.gray).apply { letterSpacing = 0.15f }, LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(a.label("Haritam $hasN/${Sunnetler.LIST.size} ›", 12f, G).apply {
                    setOnClickListener { a.buzz(); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "sunnet")) }
                })
                setPadding(0, 0, 0, a.dp(6))
            })
            addView(a.label(s[0], 18f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
            addView(a.label(s[1], 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(2), 0, a.dp(8)) })
            addView(a.label("“${s[2]}”", 14f).apply { setLineSpacing(0f, 1.3f) })
            addView(a.label("— ${s[3]}", 12f, Look.gray).apply { setPadding(0, a.dp(4), 0, a.dp(10)) })
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val doneToday = o.optString("sunY") == s[0]
            row.addView(chip(if (doneToday) "Bugün yaptım ✓" else "Bugün yaptım", doneToday) {
                Yol.edit { if (doneToday) it.remove("sunY") else it.put("sunY", s[0]) }; refresh()
            }, LinearLayout.LayoutParams(WRAP, WRAP))
            row.addView(a.label("  bu hafta $week gün", 13f, Look.gray), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(row)
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(10), 0, 0)
                addView(a.label("Hayatımda var, sıradaki ›", 14f, G).apply {
                    setOnClickListener { a.buzz(); Sunnetler.adopt(); a.toast("Elhamdülillah · sıradaki sünnet"); refresh() }
                }, LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(a.label("Başka", 14f, Look.gray).apply {
                    setPadding(a.dp(10), 0, 0, 0)
                    setOnClickListener {
                        val pool = Sunnetler.LIST.filter { it[0] !in Sunnetler.has() }
                        a.choose("Bu hafta hangi sünnet?", pool.map { it[0] }) { k -> Sunnetler.setCurrent(pool[k][0]); refresh() }
                    }
                })
            })
        }, lp(10))
        area = prevArea
    }

    // ---------------------------------------------------------------- parçalar

    private fun silenceBlock() {
        if (Db.silenceActive) {
            val m = Policy.silenceMode()
            list.addView(card().apply {
                addView(a.label("${m.name} açık", 18f, G))
                addView(a.label("${Policy.untilText(Db.silenceUntil)} · takvim askıda, dikkat dağıtıcılar kapalı, bildirimler bekletiliyor.", 13f, Look.gray).apply {
                    setPadding(0, a.dp(4), 0, 0)
                })
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(10), 0, 0) }
                if (Db.silenceSohbet) row.addView(chip("Kürsü ekranı", false) { a.startActivity(Intent(a, SohbetActivity::class.java)) }, chipLp())
                row.addView(chip("Bitir", false) {
                    a.looseConfirm("${m.name} bitsin mi?", "Takvimdeki moda dönülecek.", 10) { Policy.endSilence(); refresh() }
                }, chipLp())
                addView(row)
            }, lp(12))
            return
        }
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(12), 0, 0) }
        row.addView(bigChip("Sessizlik", "Takvimi askıya al, en ağır kısıt") { startSilence(false) }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = a.dp(5) })
        row.addView(bigChip("Sohbet", "Sessizlik + kürsü ekranı") { startSilence(true) }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = a.dp(5) })
        list.addView(row)
    }

    private fun inboxBlock() {
        val items = Fikir.inbox()
        if (items.isEmpty()) { emptyRow("Gelen kutusu", "fikir yakala") { FikirActivity.open(a) }; return }
        if (!header("inbox", "Gelen kutusu", if (items.isEmpty()) "boş" else "${items.size} fikir", { FikirActivity.open(a) }, accent = items.isNotEmpty())) return
        val c = card()
        if (items.isEmpty()) {
            c.addView(a.label("Boş. Aklına geleni ana ekrandaki ampulle ya da bildirim panelindeki \"Fikir\" kutucuğuyla yakala; burada ayıkla.", 14f, Look.dim).apply {
                setOnClickListener { FikirActivity.open(a) }
            })
        } else {
            val old = System.currentTimeMillis() - 7 * 86_400_000L
            for (it in items) {
                val row = LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, a.dp(8), 0, a.dp(8))
                    setOnClickListener { _ -> inboxMenu(it) }
                }
                row.addView(a.label(it.text, 16f, if (it.at < old) Look.gray else Look.fg).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END })
                row.addView(a.label(Fikir.KINDS[it.kind.coerceIn(0, 2)] + " · " + Yol.dateText(java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(it.at))), 12f, Look.dim))
                c.addView(row)
            }
            if (items.any { it.at < old }) c.addView(a.label("Gri olanlar bir haftadan eski: ya bir yere taşı ya da sil.", 12f, Look.gray).apply { setPadding(0, a.dp(6), 0, 0) })
        }
        list.addView(c, lp(0))
    }

    private fun inboxMenu(it: Fikir.Item) = Fikir.menu(a, it) { refresh() }

    private fun startSilence(sohbet: Boolean) {
        val durs = intArrayOf(30, 60, 90, 120, 180)
        a.choose(if (sohbet) "Sohbet ne kadar sürecek?" else "Sessizlik ne kadar?", durs.map { if (it < 60) "$it dk" else if (it % 60 == 0) "${it / 60} saat" else "${it / 60} sa ${it % 60} dk" }) { i ->
            Policy.startSilence(durs[i], sohbet)
            if (sohbet) a.startActivity(Intent(a, SohbetActivity::class.java))
            refresh()
        }
    }

    private fun namazBlock(o0: org.json.JSONObject) {
        runCatching { Yol.autoKaza() }
        val o = Yol.day()
        // tamamı düşen günde sayı yazılmaz; nedeni de yazılmaz (telefonu eline alan anlamasın)
        if (!header("namaz", "Namaz", if (Mazeret.count(o) == 5) "" else "${(0..4).count { o.optBoolean("f$it") }}/5 farz" +
                if (Yol.on("sunnet")) " · ${(0..4).count { o.optBoolean("s$it") }}/5 sünnet" else "", gear = { NamazAyar.menu(a) { refresh() } })) return
        val c = card()
        val times = if (Db.hasLocation) runCatching { PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets) }.getOrNull() else null
        if (Yol.on("namaz") || Yol.on("sunnet") || Yol.on("tesbihat")) for (i in 0..4) {
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, a.dp(4), 0, a.dp(4))
            }
            val t = (times?.let { " " + PrayerTimes.hhmm(it[VAKIT_IDX[i]]) } ?: "") + if (o.optBoolean("q$i") && !o.optBoolean("f$i")) "  · maalesef kaza" else ""
            row.addView(a.label(VAKIT[i], 16f).apply {
                append(android.text.SpannableString(Dil.t(t)).apply {
                    setSpan(android.text.style.ForegroundColorSpan(Look.gray), 0, length, 0)
                    setSpan(android.text.style.RelativeSizeSpan(0.8f), 0, length, 0)
                })
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (Yol.on("sunnet") && !o.optBoolean("m$i")) row.addView(chip("Sünnet", o.optBoolean("s$i")) { Yol.toggle("s$i"); refresh() }, chipLp())
            if (o.optBoolean("m$i") && !o.optBoolean("f$i")) row.addView(a.label("–", 16f, Look.dim).apply { setPadding(a.dp(12), a.dp(7), a.dp(12), a.dp(7)) })
            else if (Yol.on("tesbihat")) row.addView(chip("Tesbihat", o.optBoolean("t$i")) { Yol.toggle("t$i"); refresh() }, chipLp())
            if (Yol.on("namaz") && !o.optBoolean("m$i")) row.addView(chip("Farz", o.optBoolean("f$i")) {
                val was = o.optBoolean("f$i")
                when {
                    // kazaya yazılmıştı: kıldıysan düzelt
                    !was && o.optBoolean("q$i") -> { Yol.unKaza(Yol.dayKey(), i); Koc.markPrayed(); a.toast("Kaza geri alındı, Allah kabul etsin") }
                    else -> { Yol.toggle("f$i"); if (!was) Koc.markPrayed() }
                }
                refresh()
            }, chipLp())
            c.addView(row)
        }
        if (Yol.on("nafile")) {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(8), 0, a.dp(2)) }
            for ((k, n) in listOf("teheccud" to "Teheccüd", "kusluk" to "Kuşluk", "evvabin" to "Evvâbîn")) {
                row.addView(chip(n, o.optBoolean(k)) { Yol.toggle(k); refresh() }, chipLp())
            }
            c.addView(row)
        }
        if (Mazeret.active && Mazeret.dayNo() > Mazeret.limit) c.addView(a.label("Namaz ayarını gözden geçir  ›", 14f, Look.accent).apply {
            setPadding(0, a.dp(10), 0, a.dp(2)); setOnClickListener { a.buzz(); NamazAyar.menu(a) { refresh() } } })
        // seferi
        if (Db.flag("seferi")) c.addView(a.label("Seferi görünüyorsun (evden ~${Db.flagInt("seferKm")} km). Dört rekâtlı farzlar kısaltılır; cem ve sefer süresi mezhebe göre farklıdır.", 13f, Look.amber).apply {
            setPadding(0, a.dp(10), 0, 0); setLineSpacing(0f, 1.2f)
        })
        // kaza sayacı (yeni başlayana namaz oturunca açılır)
        if (Yol.on("namaz") && Ahiret.kazaOn) {
            val kaza = Db.flagInt("kaza")
            if (Yol.kazaGor) {
            val kr = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(10), 0, 0) }
            kr.addView(a.label("Kaza: $kaza vakit", 15f, if (kaza > 0) Look.fg else Look.gray), LinearLayout.LayoutParams(0, WRAP, 1f))
            kr.addView(chip("−  kıldım", false) { if (kaza > 0) { Db.setFlagInt("kaza", kaza - 1); Yol.edit { it.put("kazaK", true) }; a.buzz() }; refresh() }, chipLp())
            kr.addView(chip("+", false) { Db.setFlagInt("kaza", kaza + 1); refresh() }, chipLp())
            c.addView(kr)
            }
            c.addView(a.label("Namaz raporu  ›", 15f, G).apply { setPadding(0, a.dp(12), 0, a.dp(2)); setOnClickListener { openRapor() } })
            c.addView(a.label("Namaz nasıl kılınır  ›", 15f, Look.gray).apply { setPadding(0, a.dp(8), 0, a.dp(2)); setOnClickListener { a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "namaz")) } })
            // dün kendiliğinden kazaya yazılanlar: kıldıysan düzelt
            val yk = Yol.day(Yol.dayKey(1))
            val auto = (0..4).filter { yk.optBoolean("qa$it") }
            if (auto.isNotEmpty() && Db.flagStr("kazaAsked") != Yol.dayKey()) {
                c.addView(a.label("Dün maalesef kazaya kalan: " + auto.joinToString { VAKIT[it] } + ". Kıldıysan ve işaretlemeyi unuttuysan düzelt.", 13f, Look.gray).apply { setPadding(0, a.dp(8), 0, 0); setLineSpacing(0f, 1.2f) })
                val r2 = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
                r2.addView(chip("Kılmıştım, düzelt", false) { auto.forEach { Yol.unKaza(Yol.dayKey(1), it) }; Db.setFlagStr("kazaAsked", Yol.dayKey()); a.toast("Düzeltildi"); refresh() }, chipLp())
                r2.addView(chip("Doğru", false) { Db.setFlagStr("kazaAsked", Yol.dayKey()); refresh() }, chipLp())
                c.addView(r2)
            }
        }
        list.addView(c, lp(0))
    }

    /** Mazeretli günler: bir kez sorulur; açıksa başlat / bitti */
    private fun rehberBlock() {
        val g = Rehber.goal()
        if (g != null) {
            list.addView(a.label("HAFTANIN HEDEFİ · rapor ›", 11f, Look.gray).apply {
                letterSpacing = 0.15f; setPadding(0, a.dp(18), 0, a.dp(6)); setOnClickListener { openRapor() }
            })
            list.addView(RaporActivity.goalCard(a, g) { refresh() }.apply { background = greenBg(); setOnClickListener { openRapor() } }, lp(0))
            return
        }
        val ad = Rehber.advices().firstOrNull() ?: return
        if (Db.flagStr("rehberHide") == Yol.dayKey()) return
        list.addView(a.label("EKSİĞİNE GÖRE · rapor ›", 11f, Look.gray).apply {
            letterSpacing = 0.15f; setPadding(0, a.dp(18), 0, a.dp(6)); setOnClickListener { openRapor() }
        })
        list.addView(RaporActivity.adviceCard(a, ad, true) { refresh() }.apply { background = greenBg();
            setOnClickListener { openRapor() }
            setOnLongClickListener { a.choose(ad.title, listOf("Bugün gösterme")) { Db.setFlagStr("rehberHide", Yol.dayKey()); refresh() }; true }
        }, lp(0))
    }

    private fun openRapor() { a.buzz(); a.startActivity(android.content.Intent(a, RaporActivity::class.java)) }

    private fun kuranBlock(o: org.json.JSONObject) = readBlock(o, false)
    private fun mealBlock(o: org.json.JSONObject) = readBlock(o, true)

    /** Kur'an ve meal ayrı kartlar: bugünkü sayfa (sayaçla), hatim ayracı, kaldığın yerden oku */
    private fun readBlock(o: org.json.JSONObject, meal: Boolean) {
        // hatim planı: bitiş gününe göre günlük hedef her gün kendiliğinden ayarlanır
        if (!meal) Yol.hatimPlanGoal()?.let { if (it != Yol.kuranGoal) Yol.setNum("kuranGoal", it) }
        val f = if (meal) "meal" else "kuran"
        val goal = if (meal) Yol.mealGoal else Yol.kuranGoal
        val name = if (meal) "Kur'an meali" else "Kur'an"
        val n = o.optInt(f)
        if (!header(f, name, "$n/$goal sayfa")) return
        val c = card()
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(a.label("$n / $goal sayfa", 20f, if (n >= goal) G else Look.fg).apply {
            setOnClickListener {
                a.stepper("$name: bugün okunan", "Hedef günde $goal sayfa", n, 0, 300, "Kaydet",
                    listOf("Günlük hedefi değiştir" to { a.stepper("$name: günlük hedef", "Az ama devamlı", goal, 1, 100, "Kaydet") { v -> Yol.setNum(if (meal) "mealGoal" else "kuranGoal", v); refresh() } })) { v ->
                    Yol.edit { it.put(f, v) }; refresh()
                }
            }
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(chip("Kaldığın yerden oku ›", false) {
            Db.setFlag("kuranPdf", false)
            QuranText.openMode = if (meal) 2 else 0
            Avlu.sayfa(a, MainActivity.P_KURAN)
        }, chipLp())
        c.addView(row)
        val pk = if (meal) "hatimMPage" else "hatimPage"; val ck = if (meal) "hatimMCount" else "hatimCount"
        val hp = Yol.num(pk, 0); val hc = Yol.num(ck, 0)
        c.addView(a.label("Hatim ayracı: " + (if (hp > 0) "sayfa $hp / ${Yol.HATIM}" else "konmadı") + (if (hc > 0) " · $hc hatim tamam" else ""), 13f, Look.gray).apply {
            setPadding(0, a.dp(8), 0, 0)
            setOnClickListener { a.stepper("$name hatmi: kaldığın sayfa", "Ayracı elle düzelt (sayım yapılmaz)", hp, 0, Yol.HATIM - 1, "Kaydet") { v -> Yol.setNum(pk, v); refresh() } }
        })
        c.addView(progress(hp / Yol.HATIM.toFloat()))
        if (!meal) {
            val left = Yol.hatimDaysLeft()
            c.addView(a.label(if (left != null) "Hatim planı: $left gün kaldı · günde $goal sayfa  ›" else "Hatim planı yap  ›", 14f, G).apply {
                setPadding(0, a.dp(10), 0, 0)
                setOnClickListener {
                    a.buzz()
                    val rest = (Yol.HATIM - hp).coerceAtLeast(1)
                    val opts = listOf(30, 60, 90, 120, 180)
                    a.choose("Hatmi kaç günde bitirmek istersin?", opts.map { "$it günde · günde ${(rest + it - 1) / it} sayfa" } + listOfNotNull("Planı kaldır".takeIf { left != null })) { w ->
                        if (w < opts.size) { Yol.setHatimPlan(opts[w]); a.toast("Plan kuruldu · günde ${(rest + opts[w] - 1) / opts[w]} sayfa") }
                        else Yol.setNum("hatimEnd", 0)
                        refresh()
                    }
                }
            })
        }
        list.addView(c, lp(0))
    }

    private fun zikirBlock(o: org.json.JSONObject) {
        val zl = Yol.zikirItems(); val zs = if (zl.size > 4) "${zl.withIndex().count { (i, z) -> o.optInt("z$i") >= z.second }}/${zl.size}" else zl.withIndex().joinToString(" · ") { (i, z) -> "${o.optInt("z$i")}/${z.second}" }
        if (!header("zikir", "Zikir", zs)) return
        val c = card()
        c.addView(a.label("Sabah ve akşam zikirleri, dualar" + (if (o.optBoolean("zs")) " · sabah ✓" else "") + (if (o.optBoolean("za")) " · akşam ✓" else "") + "  ›", 14f, G).apply {
            setPadding(0, 0, 0, a.dp(8))
            setOnClickListener { a.buzz(); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")) }
        })
        Yol.zikirItems().forEachIndexed { i, (name, target) ->
            val n = o.optInt("z$i")
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, a.dp(10), 0, a.dp(10))
            }
            // adı, dille söylenişi, anlamı; Arapçası da var ama okumayı bilmeyen de çekebilsin diye okunuş hep görünür
            val z = DuaAr.zikirOf(name); val de = DuaAr.soyle(name)
            row.addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, 0, a.dp(12), 0)
                addView(a.label(name, 16f))
                if (de != name) addView(a.label(de, 15f, G).apply { setPadding(0, a.dp(2), 0, 0) })
                if (z != null) addView(a.label(z.anlam, 13f, Look.gray).apply { setPadding(0, a.dp(2), 0, 0) })
                if (z != null && DuaAr.mode != 2) addView(MetinView(a).apply {
                    text = z.ar; textSize = 17f; setTextColor(Look.gray)
                    // adın altında, solda dursun (sağa yaslanınca sayacın üstüne biniyordu)
                    textDirection = View.TEXT_DIRECTION_RTL; gravity = Gravity.LEFT; textAlignment = View.TEXT_ALIGNMENT_GRAVITY
                    setPadding(0, a.dp(2), 0, 0); Quran.font?.let { typeface = it }
                })
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            val cnt = a.label("$n / $target", 16f, if (n >= target) G else Look.gray)
            row.addView(cnt)
            row.setOnClickListener {
                Yol.addZikir(i, 1)
                a.buzz()
                val v = Yol.day().optInt("z$i")
                cnt.text = "$v / $target"
                cnt.setTextColor(if (v >= target) G else Look.gray)
            }
            row.setOnLongClickListener {
                a.choose(name, listOf("+33", "+100", "Sayıyı yaz", "Sıfırla")) { w ->
                    when (w) {
                        0 -> Yol.addZikir(i, 33)
                        1 -> Yol.addZikir(i, 100)
                        2 -> { askNum(name, n) { v -> Yol.addZikir(i, v - n); refresh() }; return@choose }
                        3 -> Yol.addZikir(i, -n)
                    }
                    refresh()
                }
                true
            }
            c.addView(row)
        }
        c.addView(a.label("Satıra dokun: +1 · uzun bas: toplu ekle", 12f, Look.dim))
        c.addView(a.label("Zikir ekle ya da çıkar  ›", 14f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(2)); setOnClickListener { a.buzz(); Avlu.ac(a, "zikirler") } })
        list.addView(c, lp(0))
    }

    private fun hadisBlock(o: org.json.JSONObject) {
        val h = Yol.hadisToday() ?: return
        if (!header("hadis", "Günün hadisi", if (o.optBoolean("hadis")) "okundu" else "")) return
        list.addView(card().apply {
            addView(a.label(h.first, 16f).apply { setLineSpacing(0f, 1.3f) })
            addView(a.label("— ${h.second}", 12f, Look.gray).apply { setPadding(0, a.dp(8), 0, a.dp(8)) })
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(chip(if (o.optBoolean("hadis")) "Okudum ✓" else "Okudum", o.optBoolean("hadis")) { Yol.toggle("hadis"); refresh() }, chipLp())
            row.addView(chip("Paylaş", false) {
                a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t("${h.first}\n— ${h.second}")), Dil.t("Paylaş")))
            }, chipLp())
            row.addView(chip("Favori", false) {
                Favs.addText(Favs.guessKind(h.second), h.first, h.second); a.toast("Favorilere eklendi"); a.offerFavOnHome()
            }, chipLp())
            row.addView(chip("Ezber", false) { addHadisEzber(h.first, h.second) }, chipLp())
            addView(row)
            addView(a.label("Başka hadis  ›", 14f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(2)); setOnClickListener { a.buzz(); Yol.degistir("hadis"); refresh() } })
            addView(listLink(Liste.HADIS))
            setOnLongClickListener {
                a.choose("Günün hadisi", listOf("Paylaş", "Kopyala", "Favorilere ekle", "Ezbere ekle")) { w ->
                    val full = "${h.first}\n— ${h.second}"
                    if (w == 3) { addHadisEzber(h.first, h.second); return@choose }
                    when (w) {
                        0 -> a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(full)), Dil.t("Paylaş")))
                        1 -> { (a.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("hadis", Dil.t(full))); a.toast("Kopyalandı") }
                        else -> { Favs.addText(Favs.guessKind(h.second), h.first, h.second); a.toast("Favorilere eklendi") }
                    }
                }
                true
            }
        }, lp(0))
    }

    /** Listeye ekleme / içe-dışa aktarma / yapay zekâ komutu */
    private fun listLink(k: String) = a.label("${Yol.let { if (k == Liste.HADIS) it.hadisAll().size else it.arabicAll().size }} ${Liste.unit(k)} · ekle, içe aktar, yapay zekâ  ›", 12.5f, Look.dim).apply {
        setPadding(0, a.dp(10), 0, 0)
        setOnClickListener { a.buzz(); a.startActivity(Intent(a, ListeActivity::class.java).putExtra(ListeActivity.EXTRA_KIND, k)) }
    }

    /** Kelime kelime anlam: sağdan sola, her kelimenin altında karşılığı */
    private fun wordGrid(w: List<Pair<String, String>>): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(0, a.dp(10), 0, a.dp(4))
        for (chunk in w.chunked(3)) {
            val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
            for (i in 0 until 3) {
                val p = chunk.getOrNull(i)
                val cell = LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(4), a.dp(6), a.dp(4), a.dp(6))
                    if (p != null) {
                        addView(a.label(p.first, 21f).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(a)?.let { typeface = it } })
                        addView(a.label(p.second.ifEmpty { "—" }, 12.5f, Look.gray).apply { gravity = Gravity.CENTER })
                    }
                }
                r.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            addView(r)
        }
    }

    private var showWords = false

    private fun arapcaBlock(o: org.json.JSONObject) {
        val (g, words) = Yol.arabicTodayFull()
        if (!header("arapca", "Günün Arapçası", if (o.optBoolean("arapca")) "tamam" else "")) return
        list.addView(card().apply {
            addView(a.label(g.ar, 28f).apply {
                gravity = Gravity.END
                textDirection = View.TEXT_DIRECTION_RTL
                typeface = Quran.font ?: android.graphics.Typeface.DEFAULT
            }, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(a.label(g.okunus, 16f, Look.fg).apply { setTypeface(typeface, android.graphics.Typeface.ITALIC); setPadding(0, a.dp(8), 0, 0) })
            addView(a.label(g.anlam, 15f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
            if (g.ne.isNotEmpty()) addView(a.label("Ne zaman: ${g.ne}", 13.5f, Look.accent).apply { setPadding(0, a.dp(6), 0, 0) })
            addView(a.label(g.yer, 12f, Look.dim).apply { setPadding(0, a.dp(4), 0, a.dp(8)) })
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            // "Kullandım" deyince kelime kelime anlamı da açılır
            row.addView(chip(if (o.optBoolean("arapca")) "Kullandım ✓" else "Kullandım", o.optBoolean("arapca")) {
                Yol.toggle("arapca"); if (Yol.day().optBoolean("arapca")) showWords = true; refresh()
            }, chipLp())
            if (words.isNotEmpty()) row.addView(chip(if (showWords) "Kelimeler ▾" else "Kelime kelime", showWords) { showWords = !showWords; refresh() }, chipLp())
            addView(row)
            addView(a.label("Bunu biliyorum, başkası gelsin  ›", 14f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(2)); setOnClickListener { a.buzz(); Yol.degistir("arapca", true); refresh() } })
            if (showWords && words.isNotEmpty()) addView(wordGrid(words))
            addView(listLink(Liste.ARAPCA))
        }, lp(0))
    }

    private fun orucBlock(o: org.json.JSONObject) {
        if (!header("oruc", "Oruç", Yol.hijriText())) return
        val c = card()
        c.addView(a.label(Yol.hijriText(), 17f).apply {
            setOnClickListener {
                a.choose("Hicri tarih düzeltmesi", listOf("-1 gün", "Düzeltme yok", "+1 gün")) { w -> Yol.setNum("hijriFix", w - 1); refresh() }
            }
        })
        Yol.orucNote()?.let { c.addView(a.label(it, 14f, G).apply { setPadding(0, a.dp(4), 0, 0) }) }
        val fasting = o.optBoolean("oruc") || o.optBoolean("kaza")
        if (fasting) Yol.sahurIftar()?.let { c.addView(a.label(it, 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) }) }
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(10), 0, 0) }
        row.addView(chip("Oruçluyum", o.optBoolean("oruc")) { Yol.toggle("oruc"); refresh() }, LinearLayout.LayoutParams(WRAP, WRAP))
        row.addView(chip("Kaza orucu", o.optBoolean("kaza")) {
            val on = !o.optBoolean("kaza")
            Yol.edit { it.put("kaza", on) }
            Yol.setNum("kazaLeft", (Yol.num("kazaLeft", 0) + if (on) -1 else 1).coerceAtLeast(0))
            refresh()
        }, chipLp())
        c.addView(row)
        val left = Yol.num("kazaLeft", 0)
        c.addView(a.label("Kaza borcu: $left gün  ›", 13f, Look.gray).apply {
            setPadding(0, a.dp(8), 0, 0)
            setOnClickListener { askNum("Kalan kaza orucu (gün)", left) { v -> Yol.setNum("kazaLeft", v); refresh() } }
        })
        c.addView(a.label("Hicri tarih hesaplamadır, Diyanet takviminden bir gün farklı olabilir; tarihe dokunup düzeltebilirsin.", 11.5f, Look.dim).apply { setPadding(0, a.dp(6), 0, 0) })
        list.addView(c, lp(0))
    }

    private fun ezberBlock(o: org.json.JSONObject) {
        val all = Yol.ezberler()
        if (all.isEmpty()) { emptyRow("Ezber", "sure, dua, hadis ekle") { addEzber() }; return }
        if (!Quran.ready) Thread { Quran.load(a); a.runOnUiThread { refresh() } }.start()
        if (!header("ezber", "Ezber", "${all.count { Yol.ezberDue(it) }} tekrar bekliyor", { addEzber() })) return
        val c = card()
        // son işlem geri alınabilir (bir sonraki işleme kadar)
        EzberUi.undo?.let { u ->
            c.addView(a.label("↶  Geri al · ${u.label}", 13f, G).apply {
                setPadding(0, 0, 0, a.dp(8)); setOnClickListener { a.buzz(); EzberUi.restore(); refresh() }
            })
        }
        val learning = all.filter { !it.learned }
        val due = all.filter { Yol.ezberDue(it) }
        fun nameCol(e: Yol.Ezber): LinearLayout = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(a.label(e.name, 16f))
            val sub = a.label(EzberUi.subLine(e), 12f, Look.gray)
            EzberUi.range(e)?.let { r -> sub.setTextColor(G); sub.setOnClickListener { a.buzz(); EzberUi.openQuran(a, r.first) } }
            if (EzberUi.range(e) == null) openKuranOnTap(sub, e.name)
            addView(sub)
            // dokun: kendini sına · basılı tut: düzenle
            setOnClickListener { a.buzz(); EzberUi.test(a, e) { refresh() } }
            setOnLongClickListener { a.buzz(); EzberUi.menu(a, e) { refresh() }; true }
        }
        for (e in learning) {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(6), 0, a.dp(6)) }
            row.addView(nameCol(e), LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(chip(if (o.optBoolean("ez_${e.id}")) "Çalıştım ✓" else "Çalıştım", o.optBoolean("ez_${e.id}")) { EzberUi.studied(e); refresh() }, chipLp())
            row.addView(chip("Ezberledim", false) { EzberUi.learned(e); refresh() }, chipLp())
            c.addView(row)
        }
        if (due.isNotEmpty()) {
            c.addView(a.label("Bugün tekrar · isme dokun, kendini sına", 13f, G).apply { setPadding(0, a.dp(if (learning.isEmpty()) 0 else 12), 0, a.dp(2)) })
            for (e in due) {
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(6), 0, a.dp(6)) }
                row.addView(nameCol(e), LinearLayout.LayoutParams(0, WRAP, 1f))
                row.addView(chip("Zorlandım", false) { EzberUi.review(e, false); refresh() }, chipLp())
                row.addView(chip("Tamam", false) { EzberUi.review(e, true); refresh() }, chipLp())
                c.addView(row)
            }
        }
        val done = all.count { it.learned }
        c.addView(a.label("Ezberde $done · tekrar bekleyen ${due.size} · Tümü  ›", 13f, G).apply {
            setPadding(0, a.dp(10), 0, 0)
            setOnClickListener { a.buzz(); a.startActivity(Intent(a, EzberActivity::class.java)) }
        })
        list.addView(c, lp(0))
    }

    /** "Kur'an s.N" içeren ezbere dokununca mushaf o sayfada açılır */
    private fun openKuranOnTap(v: android.widget.TextView, name: String) {
        Regex("Kur'an (\\d+):(\\d+)").find(name)?.let { m ->
            v.setOnClickListener {
                Db.setFlag("kuranPdf", false)
                if (Quran.ready) QuranText.jumpTo = Quran.g(m.groupValues[1].toInt(), m.groupValues[2].toInt())
                else Db.setFlagStr("qtPos", "${m.groupValues[1]}:${m.groupValues[2]}")
                Avlu.sayfa(a, MainActivity.P_KURAN)
            }
            return
        }
        val m = Regex("Kur'an s\\.(\\d+)").find(name) ?: return
        v.setOnClickListener { ReaderPage.jumpTo = m.groupValues[1].toInt() - 1; Avlu.sayfa(a, MainActivity.P_KURAN) }
    }

    private fun addEzber() = EzberUi.add(a) { refresh() }

    /** Günün hadisini ezbere al: adı ilk birkaç kelime, metni hadisin tamamı */
    private fun addHadisEzber(text: String, src: String) {
        val words = text.trim().split(Regex("\\s+"))
        val name = words.take(5).joinToString(" ").trimEnd(',', '.', ';', ':') + if (words.size > 5) "…" else ""
        a.ask("Ezber adı", name) { n ->
            if (n.isBlank()) return@ask
            EzberUi.askLearned(a, n) { learned ->
                EzberUi.save(Yol.Ezber(Goals.newId(), n.trim(), learned, 0, if (learned) Yol.dayKey() else "", "hadis", "$text\n— $src"))
                Yol.setFlag("ezber", true)
                a.toast("Ezbere eklendi · Ahiret Yolum › Ezber"); refresh()
            }
        }
    }

    private fun kitapBlock(o: org.json.JSONObject) {
        val n = o.optInt("kitap")
        if (!header("kitap", "Kitap", "$n/${Yol.kitapGoal} sayfa")) return
        val c = card()
        val title = Yol.text("kitapAd")
        c.addView(a.label(title.ifEmpty { "Okuduğun kitabı yaz  ›" }, 15f, if (title.isEmpty()) Look.dim else Look.gray).apply {
            setPadding(0, 0, 0, a.dp(6))
            setOnClickListener { a.ask("Okuduğun kitap", title) { Yol.setText("kitapAd", it.trim()); refresh() } }
        })
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(a.label("$n / ${Yol.kitapGoal} sayfa", 20f, if (n >= Yol.kitapGoal) G else Look.fg).apply {
            setOnClickListener { askNum("Bugün okunan sayfa", n) { v -> Yol.addKitap(v - n); refresh() } }
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(chip("+5", false) { Yol.addKitap(5); refresh() }, chipLp())
        row.addView(chip("+10", false) { Yol.addKitap(10); refresh() }, chipLp())
        c.addView(row)
        list.addView(c, lp(0))
    }

    private fun sporBlock(o: org.json.JSONObject) {
        val w = Yol.sporThisWeek()
        if (!header("spor", "Spor", "bu hafta $w/${Yol.sporGoal}")) return
        list.addView(card().apply {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(a.label("Bu hafta $w / ${Yol.sporGoal} gün", 17f, if (w >= Yol.sporGoal) G else Look.fg), LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(chip(if (o.optBoolean("spor")) "Bugün ✓" else "Bugün yaptım", o.optBoolean("spor")) { Yol.toggle("spor"); refresh() }, chipLp())
            addView(row)
            addView(a.label("Güçlü mümin, zayıf müminden daha hayırlıdır. — Müslim, Kader", 12f, Look.gray).apply { setPadding(0, a.dp(8), 0, 0) })
        }, lp(0))
    }

    private fun ilgiBlock() {
        val people = Yol.people()
        if (people.isEmpty()) { emptyRow("Hal hatır", "kardeş ekle") { Arama.editPerson(a, null) { refresh() } }; return }
        val dueN = people.count { Yol.due(it) }
        if (!header("ilgi", "Hal hatır", if (dueN > 0) "$dueN kişi bekliyor" else "", { Arama.editPerson(a, null) { refresh() } }, accent = dueN > 0)) return
        val c = card()
        Arama.halBlock(a, c) { refresh() }
        list.addView(c, lp(0))
    }

    /** Sabah: tek niyet (müşârata). Gün boyu görünür; seçilince tek satıra iner. */
    private fun niyetBlock(o: org.json.JSONObject) {
        val n = Yol.niyet(o)
        if (n.isNotEmpty()) {
            list.addView(a.label("Bugünün niyeti: $n", 15f, G).apply {
                setPadding(0, a.dp(14), 0, 0)
                setOnClickListener { a.ask("Bugünün niyeti", n) { t -> Yol.edit { it.put("niyet", t.trim()) }; refresh() } }
            })
            return
        }
        if (!header("niyet", "Bugünün niyeti", "tek bir şey", accent = true)) return
        val c = card()
        c.addView(a.label("Bugün için tek bir niyet seç. Akşam sadece onu soracağım.", 13f, Look.gray).apply { setPadding(0, 0, 0, a.dp(8)) })
        for (sug in Yol.niyetSuggestions(a)) {
            c.addView(a.label("○  $sug", 16f).apply {
                setPadding(0, a.dp(8), 0, a.dp(8))
                setOnClickListener { a.buzz(); Yol.edit { it.put("niyet", sug) }; refresh() }
            })
        }
        c.addView(a.label("+ kendim yazayım", 15f, Look.gray).apply {
            setPadding(0, a.dp(8), 0, a.dp(4))
            setOnClickListener { a.ask("Bugünün niyeti", "") { t -> if (t.isNotBlank()) { Yol.edit { it.put("niyet", t.trim()) }; refresh() } } }
        })
        list.addView(c, lp(0))
    }

    /** Akşam: en çok 4 dokunuş (muhâsebe). */
    private fun muhasebeBlock(o: org.json.JSONObject) {
        if (!header("muhasebe", "Gün sonu muhasebesi", "en çok 4 dokunuş", accent = true)) return
        val c = card()
        c.addView(a.label("Hesaba çekilmeden önce kendinizi hesaba çekin. — Hz. Ömer", 12f, Look.gray).apply { setPadding(0, 0, 0, a.dp(6)) })

        // 1. niyet
        val n = Yol.niyet(o)
        if (n.isNotEmpty()) {
            c.addView(a.label("Niyetin: $n", 15f).apply { setPadding(0, a.dp(10), 0, a.dp(6)) })
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            val v = o.optInt("niyetOk", -1)
            listOf(2 to "Tuttum", 1 to "Kısmen", 0 to "Tutmadım").forEach { (k, t) ->
                row.addView(chip(t, v == k) { Yol.edit { it.put("niyetOk", k) }; refresh() }, chipLp())
            }
            c.addView(row)
        }

        // 2. günün aynası: soru değil, veri
        val mirror = mutableListOf<String>()
        runCatching {
            if (Usage.granted(a)) {
                val dist = Auto.CATS.filter { it != Auto.AI }.sumOf { Stats.catTodayMs(a, it) } / 60_000
                mirror += "dikkat dağıtıcılar $dist dk"
            }
        }
        if (Yol.on("namaz")) mirror += "${(0..4).count { o.optBoolean("f$it") }}/5 vakit"
        Db.logDay(Db.today()).optInt("cancel").takeIf { it > 0 }?.let { mirror += "$it kez vazgeçtin" }
        if (mirror.isNotEmpty()) c.addView(a.label("Günün aynası: " + mirror.joinToString(" · "), 14f, Look.gray).apply { setPadding(0, a.dp(12), 0, 0) })

        // 3. haftanın tavsiyesi
        c.addView(a.label(Yol.focusQuestion(), 15f).apply { setPadding(0, a.dp(12), 0, a.dp(6)) })
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val tq = o.optInt("tq", -1)
        row.addView(chip("Evet", tq == 1) { Yol.edit { it.put("tq", 1) }; refresh() }, chipLp())
        row.addView(chip("Hayır", tq == 0) { Yol.edit { it.put("tq", 0) }; refresh() }, chipLp())
        c.addView(row)

        // 4. isteğe bağlı tek satır
        val note = o.optString("not")
        c.addView(a.label(if (note.isEmpty()) "+ Bir şükür ya da yarın düzelteceğim bir şey (isteğe bağlı)" else "“$note”", 14f,
            if (note.isEmpty()) Look.gray else Look.fg).apply {
            setPadding(0, a.dp(14), 0, 0)
            setOnClickListener { a.ask("Şükür ya da yarın için", note) { t -> Yol.edit { it.put("not", t.trim()) }; refresh() } }
        })
        c.addView(a.label("Yarın düzelteceğini yazarsan sabah niyet önerisi olarak karşına çıkar. Cevaplar yalnızca bu telefonda.", 11.5f, Look.dim).apply {
            setPadding(0, a.dp(8), 0, 0)
        })
        list.addView(c, lp(0))
    }

    private fun streakBlock() {
        val parts = Yol.STREAK_KEYS.filter { Yol.on(it) }.mapNotNull { k ->
            val s = Yol.streak(k)
            if (s <= 0) null else "${Yol.PILLARS.first { it.first == k }.second}: $s gün"
        }
        if (parts.isEmpty()) return
        if (!header("seri", "Seriler", "")) return
        list.addView(a.label(parts.joinToString("\n"), 14f, Look.gray).apply { setLineSpacing(0f, 1.3f) })
    }

    private fun showBenna() {
        val msg = Yol.BENNA.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n\n")
        Pencere(a)
            .setTitle("On Tavsiye — Hasan el-Bennâ")
            .setMessage(msg + "\n\n(Anlam olarak aktarılmıştır.)")
            .setPositiveButton("Tamam", null)
            .show()
    }

    // ---------------------------------------------------------------- yardımcılar

    private fun askNum(title: String, cur: Int, onOk: (Int) -> Unit) {
        val et = a.styleField(EditText(a)).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(cur.toString()); setSelection(text.length)
        }
        val box = LinearLayout(a).apply { setPadding(a.dp(20), a.dp(8), a.dp(20), 0); addView(et, LinearLayout.LayoutParams(MATCH, WRAP)) }
        Pencere(a).setTitle(title).setView(box)
            .setPositiveButton("Tamam") { _, _ -> et.text.toString().toIntOrNull()?.let { onOk(it.coerceIn(0, 100000)) } }
            .setNegativeButton("İptal", null).show()
    }

    /**
     * Açılır-kapanır bölüm başlığı. Kapalıyken yanında kısa özet görünür.
     * Döndürür: bölüm açık mı.
     */
    /** Bildirimden gelince: bölümü aç ve ekranın üstüne getir */
    override fun focus(key: String) {
        Yol.setCollapsed(key, false)
        if (key in setOf("namaz", "dua", "zikir")) Yol.setCollapsed("g_ibadet", false)
        refresh()
        val sv = view as ScrollView
        sv.post {
            val v = sv.findViewWithTag<View>("sec_$key") ?: return@post
            // bölüm bir grup kartının içinde olabilir: kaydırma kabına göre konumu topla
            var y = 0; var cur: View? = v
            while (cur != null && cur !== sv) { y += cur.top; cur = cur.parent as? View }
            sv.smoothScrollTo(0, (y - a.dp(8)).coerceAtLeast(0))
        }
    }

    private fun header(key: String, title: String, info: String, plus: (() -> Unit)? = null, accent: Boolean = false, closedByDefault: Boolean = false, gear: (() -> Unit)? = null): Boolean {
        val open = !Yol.collapsed(key, closedByDefault)
        val th = LinearLayout(a).apply {
            tag = "sec_$key"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(22), 0, a.dp(6))
            setOnClickListener { a.buzz(); Yol.setCollapsed(key, open); refresh() }
            if (key == "ilgi") setOnLongClickListener { a.buzz(); sortGroups("ilgi"); true }
        }
        th.addView(a.label((if (open) "▾ " else "▸ ") + title.uppercase(java.util.Locale("tr")), 12f, if (accent) G else Look.gray).apply {
            letterSpacing = 0.12f
        })
        th.addView(a.label(if (info.isNotEmpty()) "  $info" else "", 12f, Look.dim).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
            LinearLayout.LayoutParams(0, WRAP, 1f))
        if (plus != null) th.addView(a.label("+", 22f, Look.gray).apply {
            setPadding(a.dp(14), 0, a.dp(4), 0)
            setOnClickListener { a.buzz(); plus() }
        })
        if (gear != null) th.addView(a.label("⚙", 17f, Look.gray).apply {
            contentDescription = Dil.c("$title ayarları"); setPadding(a.dp(16), a.dp(4), a.dp(6), a.dp(4))
            setOnClickListener { a.buzz(); gear() }
        })
        list.addView(th)
        return open
    }

    /** Boş bölüm: tek satır, dokun → ekle */
    private fun emptyRow(title: String, hint: String, click: () -> Unit) {
        list.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(4), a.dp(16), 0, a.dp(4))
            addView(a.label("+ ", 18f, G))
            addView(a.label(title.uppercase(java.util.Locale("tr")), 12f, Look.gray).apply { letterSpacing = 0.12f })
            addView(a.label("  $hint", 12f, Look.dim))
            setOnClickListener { a.buzz(); click() }
        })
    }

    private fun section(t: String) {
        list.addView(a.label(t.uppercase(java.util.Locale("tr")), 12f, Look.gray).apply {
            letterSpacing = 0.15f
            setPadding(0, a.dp(26), 0, a.dp(6))
        })
    }

    /** Şu an çizilen bloğun Ahiret Yolum anahtarı: kartına uzun basınca "Bugüne ekle" */
    private var key = ""
    private fun card(): LinearLayout = PCard(a, "y", 18, null, area.let { ar -> { a.areaBg(ar, 18) } }).apply {
        setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
        val k = if (key == "namaz") "sabah" else key
        if (k.isNotEmpty() && Db.featYol && YolBugun.pickable(k)) setOnLongClickListener {
            a.choose(YolBugun.name(k), listOf("Bugüne ekle (Görevler › Bugün)") + if (key == "namaz") listOf("Beş vakti bugüne ekle") else emptyList()) { w ->
                YolBugun.pickFlow(a, if (w == 0) k else "namaz") { a.toast("Bugüne eklendi") }
            }
            true
        }
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(top) }
    private fun chipLp() = LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = a.dp(6) }

    private fun chip(text: String, on: Boolean, click: () -> Unit): TextView = a.label(text, 14f, if (on) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER
        minWidth = a.dp(56)
        setPadding(a.dp(12), a.dp(7), a.dp(12), a.dp(7))
        background = GradientDrawable().apply {
            cornerRadius = a.dp(16).toFloat()
            if (on) setColor(G) else { setColor(0); setStroke(a.dp(1), Look.dim) }
        }
        setOnClickListener {
            a.buzz()
            click()
        }
    }

    private fun bigChip(t: String, sub: String, click: () -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        background = greenBg(16)
        setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12))
        addView(a.label(t, 17f))
        addView(a.label(sub, 12f, Look.gray))
        setOnClickListener { click() }
    }

    private fun progress(f: Float): View = object : View(a) {
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: android.graphics.Canvas) {
            val h = height.toFloat(); val r = h / 2
            p.color = Look.dim
            c.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, p)
            p.color = G
            c.drawRoundRect(0f, 0f, (width * f.coerceIn(0f, 1f)).coerceAtLeast(h), h, r, r, p)
        }
    }.apply { layoutParams = LinearLayout.LayoutParams(MATCH, a.dp(4)).apply { topMargin = a.dp(6) } }
}
