package com.humam.sade

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Öğretici içerik ekranı: "namaz", "dua" ya da "zaman" */
class IcerikActivity : BaseActivity() {
    companion object { const val TOPIC = "topic" }
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(30), dp(22), dp(40)) }
        setContentView(ScrollView(this).apply { rootBg(); isVerticalScrollBarEnabled = false; addView(col) })
        col.addView(label("Yükleniyor…", 15f, Look.gray))
        Thread { Quran.load(this); runOnUiThread { ready = true; draw() } }.start()
    }
    private var ready = false
    @Deprecated("Deprecated in Java") @Suppress("DEPRECATION")
    override fun onActivityResult(rq: Int, rc: Int, d: android.content.Intent?) { super.onActivityResult(rq, rc, d); if (rq == Ozel.ISTEK && rc == RESULT_OK) { Ozel.acildi(); draw() } }
    /** Dua yazma sayfasından dönüş */
    override fun onResume() { super.onResume(); if (ready && intent.getStringExtra(TOPIC) == "defter") draw() }

    private fun draw() {
        col.removeAllViews()
        col.addView(label("‹ Ahiret Yolum", 15f, Look.gray).apply { setPadding(0, 0, 0, dp(10)); setOnClickListener { finish() } })
        when (intent.getStringExtra(TOPIC)) {
            "dua" -> {
                // başlık ve sağda defter
                col.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    addView(label("Dualar", 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) }, LinearLayout.LayoutParams(0, -2, 1f))
                    addView(label("Defterim ›", 15f, Look.accent).apply { setPadding(dp(10), dp(8), 0, dp(8)); setOnClickListener { buzz(); startActivity(Intent(this@IcerikActivity, IcerikActivity::class.java).putExtra(TOPIC, "defter")) } })
                })
                // günün saatlerine göre; hâller ve Peygamberimizin duaları ayrı; usul en sonda
                val tabs = listOf("Sabah" to listOf("Sabah ve akşam"), "Gün içi" to listOf("Gün içinde"), "Gece" to listOf("Akşam ve gece"),
                    "Hâller" to listOf("Sıkıntı ve hâller"), "Nebevî" to listOf("Peygamberimizin duaları"), "Usul" to listOf("Dua etmenin usulü", "Duanın kabul vakitleri"))
                val sel = Db.flagInt("ic_dua2").coerceIn(0, tabs.size - 1)
                segmented(tabs.map { if (it.first == "Sabah") Dil.b("Sabah", "gün") else it.first }, sel) { Db.setFlagInt("ic_dua2", it); draw() }
                showModeRow()
                for (t in tabs[sel].second) {
                    val sec = Icerik.DUA.firstOrNull { it.title == t } ?: continue
                    col.addView(label(sec.title, 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, dp(16), 0, 0) })
                    if (sel == 0) zikirMarks()
                    section(sec, collapsed = sel < 5)
                }
            }
            "sunnet" -> sunnetHarita()
            "defter" -> {
                col.addView(label("Dua defterim", 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
                defter()
            }
            "zaman" -> zamanlar()
            "benna" -> benna()
            else -> {
                col.addView(label("Namaz nasıl kılınır", 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
                p("Hanefî mezhebine göre. Başlığa dokun, açılsın.")
                showModeRow()
                // akordeon: bir anda tek bölüm açık
                val open = Db.flagInt("ic_namaz")
                Icerik.NAMAZ.forEachIndexed { i, sec ->
                    val on = open == i + 1
                    col.addView(LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(16), 0, dp(14))
                        addView(label(sec.title, 17f, if (on) Look.accent else Look.fg), LinearLayout.LayoutParams(0, -2, 1f))
                        addView(label(if (on) "−" else "+", 20f, Look.gray))
                        setOnClickListener { buzz(); Db.setFlagInt("ic_namaz", if (on) 0 else i + 1); draw() }
                    })
                    if (on) section(sec, collapsed = false)
                    col.addView(View(this).apply { setBackgroundColor(Look.dim) }, LinearLayout.LayoutParams(-1, 1))
                }
                col.addView(label(Icerik.OKUNUS_NOTU, 12f, Look.dim).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(20), 0, 0) })
            }
        }
    }

    /** Arapça / okunuş seçimi: dokun, sıradakine geç (bütün dualarda geçerli) */
    private fun showModeRow() {
        col.addView(label("Göster: ${DuaAr.MODES[DuaAr.mode]}  ›", 14f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(2))
            setOnClickListener { buzz(); Db.setFlagInt("duaShow", (DuaAr.mode + 1) % 3); draw() }
        })
    }

    /** Eşit genişlikte, kaydırma gerektirmeyen sekmeler */
    private fun segmented(names: List<String>, sel: Int, pick: (Int) -> Unit) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(dp(3), dp(3), dp(3), dp(3))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Look.card) }
        }
        names.forEachIndexed { i, n ->
            val on = i == sel
            bar.addView(label(n, if (names.size > 5) 13f else 14f, if (on) Look.bg else Look.fg).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(9), 0, dp(9)); maxLines = 1
                if (on) background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(11).toFloat(); setColor(Look.accent) }
                setOnClickListener { buzz(); pick(i) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        col.addView(bar, lp(14))
    }

    private fun section(s: Icerik.Section, collapsed: Boolean) {
        if (s.intro.isNotEmpty()) p(s.intro)
        for (it in s.items) col.addView(item(it, collapsed), lp(10))
    }

    private fun h1(t: String) = col.addView(label(t, 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    private fun p(t: String) = col.addView(label(t, 14f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })
    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    /** Sabah ve akşam zikirlerini bugün okudum işareti */
    private fun zikirMarks() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, 0) }
        for ((k, t) in listOf("zs" to "Sabah zikirleri", "za" to "Akşam zikirleri")) {
            val on = Yol.day().optBoolean(k)
            row.addView(label((if (on) "✓ " else "") + t, 14f, if (on) Look.bg else Look.fg).apply {
                gravity = Gravity.CENTER; setPadding(dp(14), dp(8), dp(14), dp(8))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(16).toFloat(); if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } }
                setOnClickListener { buzz(); Yol.toggle(k); draw() }
            }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        }
        col.addView(row)
    }

    /** Dua defteri: isteğe bağlı; yalnızca bu telefonda kalır */
    private fun defter() {
        if (Ozel.kilitli(this)) { col.addView(label("Defterin kilitli · aç  ›", 17f, Look.accent).apply { setPadding(0, dp(18), 0, dp(18)); setOnClickListener { buzz(); Ozel.kilitAc(this@IcerikActivity) } }); return }
        p("Kendi dualarını yaz, kabul olunca işaretle. Yalnız bu telefonda ve kendi yedeğinde durur.")
        if (!Yol.flag("duaDefter", false)) {
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(14), dp(18), dp(14))
                addView(label("Kendi dualarını yaz: anne baban için, bir işin için, ümmet için. Kabul olunca işaretle; zamanla Rabbinin cevaplarını görürsün. Yalnız bu telefonda ve kendi yedeğinde durur.", 14f, Look.gray).apply { setLineSpacing(0f, 1.3f) })
                addView(label("Dua defterini başlat  ›", 15f, Look.accent).apply { setPadding(0, dp(10), 0, 0) })
                setOnClickListener { buzz(); Yol.setFlag("duaDefter", true); draw() }
            }, lp(6))
            return
        }
        val l = duas()
        val open = l.filter { !it.optBoolean("ok") }
        val ok = l.filter { it.optBoolean("ok") }
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(12), dp(18), dp(12))
            if (open.isEmpty()) addView(label("Henüz dua yok. Kendin yazabilir ya da diğer sekmelerdeki bir duaya uzun basıp \"Dua defterime ekle\" diyebilirsin.", 14f, Look.gray).apply { setLineSpacing(0f, 1.25f) })
            for (d in open) addView(LinearLayout(this@IcerikActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, dp(7), 0, dp(7))
                addView(label("•  " + d.optString("t"), 16f).apply { setLineSpacing(0f, 1.25f) })
                d.optString("m").takeIf { it.isNotEmpty() }?.let { addView(label(it, 14f, Look.gray).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.25f); setPadding(dp(16), dp(4), 0, 0) }) }
                d.optString("o").takeIf { it.isNotEmpty() }?.let { addView(label(it, 14f, Look.accent).apply { setTypeface(typeface, Typeface.ITALIC); setLineSpacing(0f, 1.25f); setPadding(dp(16), dp(4), 0, 0) }) }
                d.optString("a").takeIf { it.isNotEmpty() }?.let { addView(label(it, 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(dp(16), dp(4), 0, 0) }) }
                setOnClickListener { duaMenu(d) }
                setOnLongClickListener { duaMenu(d); true }
            })
            val yarim = Dua.taslak()
            addView(label(if (yarim != null) "Yarım kalan duana dön  ›" else "✦ Yapay zekâ ile dua yaz  ›", 15f, Look.accent).apply { setPadding(0, dp(12), 0, dp(6)); setOnClickListener { buzz(); DuaYazActivity.open(this@IcerikActivity) } })
            addView(label("+ Dua ekle", 15f, Look.accent).apply { setPadding(0, dp(10), 0, dp(4)); setOnClickListener { buzz(); ask("Duan (kısa yaz)", "") { t -> if (t.isNotBlank()) { val a = duas(); a.add(org.json.JSONObject().put("id", System.currentTimeMillis()).put("t", t.take(200)).put("at", Yol.dayKey())); saveDuas(a); draw() } } } })
            if (ok.isNotEmpty()) addView(label("Kabul olanlar: ${ok.size}  ›", 14f, Look.gray).apply {
                setPadding(0, dp(6), 0, 0)
                setOnClickListener { choose("Elhamdülillah", ok.map { "✓ " + it.optString("t") }) { } }
            })
        }, lp(6))
    }

    /** Hazır duayı deftere ekler (defter kapalıysa açar) */
    private fun addToDefter(i: Icerik.Item) {
        Yol.setFlag("duaDefter", true)
        val l = duas()
        if (l.any { it.optString("t") == i.title && !it.optBoolean("ok") }) { toast("Zaten defterinde"); return }
        l.add(org.json.JSONObject().put("id", System.currentTimeMillis()).put("t", i.title).put("o", i.okunus).put("a", i.anlam).put("k", i.kaynak).put("at", Yol.dayKey()))
        saveDuas(l)
        toast("Dua defterine eklendi")
    }

    private fun duas() = Dua.list()
    private fun saveDuas(l: List<org.json.JSONObject>) = Dua.save(l)

    private fun duaMenu(d: org.json.JSONObject) {
        // uzun dua: dokununca okuma penceresi açılır, işlemler oradan
        val m = d.optString("m")
        if (m.isNotEmpty()) {
            Pencere(this).setTitle(d.optString("t")).setMessage(m).setPositiveButton("Kapat", null).setNeutralButton("Diğer…") { _, _ -> duaIslem(d) }.show(); return
        }
        duaIslem(d)
    }

    private fun duaIslem(d: org.json.JSONObject) {
        choose(d.optString("t"), listOf("Kabul oldu, elhamdülillah", "Düzenle", "Sil", "Paylaş")) { w ->
            val l = duas(); val i = l.indexOfFirst { it.optLong("id") == d.optLong("id") }
            if (i < 0) return@choose
            when (w) {
                0 -> { l[i].put("ok", true).put("okAt", Yol.dayKey()); saveDuas(l); toast("Elhamdülillah"); draw() }
                1 -> if (d.optString("m").isNotEmpty()) DuaYazActivity.open(this, d.optLong("id")) else ask("Düzenle", d.optString("t")) { t -> if (t.isNotBlank()) { l[i].put("t", t.take(200)); saveDuas(l); draw() } }
                2 -> { l.removeAt(i); saveDuas(l); draw() }
                else -> {
                    val full = listOf(d.optString("t"), d.optString("m"), d.optString("o"), d.optString("a"), d.optString("k").let { if (it.isNotEmpty()) "— $it" else "" }).filter { it.isNotEmpty() }.joinToString("\n\n")
                    safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(full)), Dil.t("Paylaş")))
                }
            }
        }
    }

    private fun sections(list: List<Icerik.Section>) {
        for (s in list) {
            col.addView(label(s.title.uppercase(java.util.Locale("tr")), 12f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, dp(26), 0, dp(4)) })
            if (s.intro.isNotEmpty()) p(s.intro)
            for (it in s.items) col.addView(item(it), lp(10))
        }
        col.addView(label(Icerik.OKUNUS_NOTU, 12f, Look.dim).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(20), 0, 0) })
    }

    private fun item(i: Icerik.Item, collapsed: Boolean = false): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(14), dp(18), dp(14))
        addView(label(i.title, 17f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        if (collapsed) {
            // kısa görünüm: okunuşun ilk satırı; dokununca tamamı
            val short = label(i.okunus.ifEmpty { i.anlam }, 14f, Look.gray).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(4), 0, 0) }
            addView(short)
            val full = LinearLayout(this@IcerikActivity).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
            fillItem(full, i)
            addView(full)
            setOnClickListener { buzz(); val o = full.visibility == View.VISIBLE; full.visibility = if (o) View.GONE else View.VISIBLE; short.visibility = if (o) View.VISIBLE else View.GONE }
            setOnLongClickListener { itemMenu(i); true }
            return@apply
        }
        fillItem(this, i)
        setOnLongClickListener { itemMenu(i); true }
    }

    private fun fillItem(host: LinearLayout, i: Icerik.Item) = host.apply {
        i.maddeler.forEachIndexed { n, m -> addView(label((if (i.title.contains("nasıl") || i.title.contains("Bozan")) "• " else "${n + 1}. ") + m, 15f).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(5), 0, 0) }) }
        // Kur'an metni (sûre ya da ayet)
        val gs: List<Int> = when {
            i.sure > 0 -> Quran.sures[i.sure - 1].let { s -> (s.start until s.start + s.count).toList() }
            i.ayet.isNotEmpty() -> ayetler(i.ayet)
            else -> emptyList()
        }
        if (gs.isNotEmpty()) addView(MetinView(this@IcerikActivity).apply {
            text = gs.joinToString(" ") { g -> Quran.ar[g] + " ﴿" + Quran.arDigits(g - Quran.sureOf(g).start + 1) + "﴾" }
            textSize = 24f; setTextColor(Look.fg); gravity = Gravity.RIGHT; textDirection = View.TEXT_DIRECTION_RTL
            Quran.font?.let { typeface = it }; setLineSpacing(0f, 1.2f); setPadding(0, dp(10), 0, 0)
        })
        // duanın Arapçası (ayet olmayanlar): seçime göre Arapça, okunuş ya da ikisi; Arapçaya dokununca okunuşa geçer
        val ar = if (gs.isEmpty()) DuaAr.of(i.title) else ""
        val showAr = ar.isNotEmpty() && DuaAr.mode != 2
        val showOk = i.okunus.isNotEmpty() && (DuaAr.mode != 1 || ar.isEmpty())
        if (showAr) addView(MetinView(this@IcerikActivity).apply {
            text = ar; textSize = 23f; setTextColor(Look.fg); gravity = Gravity.RIGHT; textDirection = View.TEXT_DIRECTION_RTL
            Quran.font?.let { typeface = it }; setLineSpacing(0f, 1.25f); setPadding(0, dp(10), 0, 0)
        })
        if (showOk) addView(label(i.okunus, 15f, Look.accent).apply { setTypeface(typeface, Typeface.ITALIC); setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })
        val anlam = i.anlam.ifEmpty { if (gs.isNotEmpty()) gs.joinToString(" ") { Quran.tr[it] } else "" }
        if (anlam.isNotEmpty()) addView(label(anlam, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })
        if (i.kaynak.isNotEmpty()) addView(label("— ${i.kaynak}", 12f, Look.gray).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun itemMenu(i: Icerik.Item) {
        val gs: List<Int> = when {
            i.sure > 0 -> Quran.sures[i.sure - 1].let { s -> (s.start until s.start + s.count).toList() }
            i.ayet.isNotEmpty() -> ayetler(i.ayet)
            else -> emptyList()
        }
        val anlam = i.anlam.ifEmpty { if (gs.isNotEmpty()) gs.joinToString(" ") { Quran.tr[it] } else "" }
            // Arapçası da kopyalanır ve paylaşılır (ayetse Kur'an metni, duaysa duanın Arapçası)
            val ar = if (gs.isNotEmpty()) gs.joinToString(" ") { g -> Quran.ar[g] + " ﴿" + Quran.arDigits(g - Quran.sureOf(g).start + 1) + "﴾" } else DuaAr.of(i.title)
            val full = listOf(i.title, ar, i.okunus, anlam, if (i.kaynak.isNotEmpty()) "— ${i.kaynak}" else "").filter { it.isNotEmpty() }.joinToString("\n\n")
            val isDua = intent.getStringExtra(TOPIC) == "dua" && i.okunus.isNotEmpty()
            val opts = listOf("Paylaş", "Kopyala") + (if (ar.isNotEmpty()) listOf("Yalnız Arapçasını kopyala") else emptyList()) + "Favorilere ekle" + (if (isDua) listOf("Dua defterime ekle") else emptyList())
            fun clip(t: String) { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("dua", Dil.t(t))); toast("Kopyalandı") }
            choose(i.title, opts) { w ->
                when (opts[w]) {
                    "Dua defterime ekle" -> addToDefter(i)
                    "Paylaş" -> safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(full)), Dil.t("Paylaş")))
                    "Kopyala" -> clip(full)
                    "Yalnız Arapçasını kopyala" -> clip(ar)
                    else -> { Favs.addText(if (i.kaynak.contains(":") && !i.kaynak.contains(",")) "ayet" else "hadis", listOf(i.okunus, anlam).filter { it.isNotEmpty() }.joinToString("\n\n"), i.kaynak.ifEmpty { i.title }); toast("Favorilere eklendi") }
                }
            }
    }

    /** "2:255" ya da "2:285-286" */
    private fun ayetler(ref: String): List<Int> {
        val m = Regex("^(\\d+):(\\d+)(?:-(\\d+))?$").find(ref.trim()) ?: return listOfNotNull(Quran.parseRef(ref))
        val s = m.groupValues[1].toInt(); val a0 = m.groupValues[2].toInt(); val a1 = m.groupValues[3].toIntOrNull() ?: a0
        return (a0..a1).mapNotNull { runCatching { Quran.g(s, it) }.getOrNull() }
    }

    /** Sünnet haritası: günün akışına göre; "hayatımda var" işareti; dokun: ayrıntı ve "bu hafta bunu" */
    private fun sunnetHarita() {
        col.addView(label("Sünnet haritam", 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        val has = Sunnetler.has()
        val total = Sunnetler.LIST.size
        col.addView(label("${has.size} / $total sünnet hayatında", 18f, Look.accent).apply { setPadding(0, dp(8), 0, 0) })
        col.addView(object : View(this) {
            val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: android.graphics.Canvas) {
                val h = height.toFloat(); pt.color = Look.dim; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, pt)
                pt.color = Look.accent; c.drawRoundRect(0f, 0f, (width * has.size / total.toFloat()).coerceAtLeast(h), h, h / 2, h / 2, pt)
            }
        }, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(8) })
        p("Zaten yaptıklarını işaretle (○ → ●). Haftanın sünneti işaretlemediklerinin arasından seçilir. Dokun: hadisi ve \"bu hafta bunu ihya et\".")
        p("“${Sunnetler.IHYA.first}” — ${Sunnetler.IHYA.second}")
        val open = Db.flagInt("ic_sun")
        val cur = Sunnetler.current()[0]
        Sunnetler.KATEGORI.forEachIndexed { ci, kat ->
            val items = Sunnetler.LIST.filter { it[4] == ci.toString() }
            val n = items.count { it[0] in has }
            val on = open == ci + 1
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(16), 0, dp(14))
                addView(label(kat, 17f, if (on) Look.accent else Look.fg), LinearLayout.LayoutParams(0, -2, 1f))
                addView(label("$n/${items.size}  " + if (on) "−" else "+", 15f, Look.gray))
                setOnClickListener { buzz(); Db.setFlagInt("ic_sun", if (on) 0 else ci + 1); draw() }
            })
            if (on) for (it in items) {
                val got = it[0] in has
                val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                top.addView(label(if (got) "●" else "○", 20f, if (got) Look.accent else Look.gray).apply {
                    setPadding(0, dp(4), dp(12), dp(4))
                    setOnClickListener { _ -> buzz(); Sunnetler.setHas(it[0], !got); draw() }
                })
                top.addView(label(it[0] + if (it[0] == cur) "  · bu hafta" else "", 16f, if (got) Look.gray else Look.fg), LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(top)
                val det = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(dp(32), dp(4), 0, dp(6)) }
                det.addView(label(it[1], 14f).apply { setLineSpacing(0f, 1.25f) })
                det.addView(label("“${it[2]}”", 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(6), 0, 0) })
                det.addView(label("— ${it[3]}", 12f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
                if (!got) det.addView(label("Bu hafta bunu ihya et  ›", 14f, Look.accent).apply {
                    setPadding(0, dp(8), 0, 0); setOnClickListener { _ -> buzz(); Sunnetler.setCurrent(it[0]); toast("Haftanın sünneti: ${it[0]}"); draw() }
                })
                row.addView(det)
                row.setOnClickListener { buzz(); det.visibility = if (det.visibility == View.GONE) View.VISIBLE else View.GONE }
                col.addView(row)
            }
            col.addView(View(this).apply { setBackgroundColor(Look.dim) }, LinearLayout.LayoutParams(-1, 1))
        }
    }

    private fun zamanlar() {
        h1("Mübarek zamanlar")
        val (d, m, y) = Yol.hijri()
        p("Bugün ${Yol.hijriText()}. Hicri tarih hesaplamadır; Diyanet takviminden bir gün farklı olabilir (Ahiret Yolum › Oruç kartından düzeltilir).")
        // yıl içindeki sırayla, bugünden sonrakiler önce
        val sorted = Icerik.ZAMAN.sortedBy { z -> val k = z.ay * 31 + z.gun; val t = m * 31 + d; if (k >= t) k - t else k - t + 400 }
        for (z in sorted) col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(14), dp(18), dp(14))
            addView(label(z.ad, 17f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
            addView(label("${z.gun} ${Yol.HIJRI_MONTHS[z.ay]}" + if (z.gece) " (önceki akşamdan itibaren gece)" else "", 13f, Look.accent).apply { setPadding(0, dp(2), 0, 0) })
            addView(label(z.not, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })
            if (z.kaynak.isNotEmpty()) addView(label("— ${z.kaynak}", 12f, Look.gray).apply { setPadding(0, dp(6), 0, 0) })
            if (z.ne.isNotEmpty() || z.yap.isNotEmpty()) {
                val det = LinearLayout(this@IcerikActivity).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
                fun head(t: String) = det.addView(label(t.uppercase(java.util.Locale("tr")), 11f, Look.gray).apply { letterSpacing = 0.12f; setPadding(0, dp(14), 0, dp(2)) })
                if (z.ne.isNotEmpty()) { head("Peygamberimiz ne yapardı"); det.addView(label(z.ne, 15f).apply { setLineSpacing(0f, 1.3f) }); if (z.neKaynak.isNotEmpty()) det.addView(label("— ${z.neKaynak}", 12f, Look.gray).apply { setPadding(0, dp(4), 0, 0) }) }
                if (z.yap.isNotEmpty()) { head("Bu günlerde"); z.yap.forEach { det.addView(label("• $it", 15f).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(3), 0, 0) }) } }
                if (z.dua.isNotEmpty()) { head("Dua"); det.addView(label(z.dua, 15f, Look.accent).apply { setLineSpacing(0f, 1.3f) }); if (z.duaKaynak.isNotEmpty()) det.addView(label("— ${z.duaKaynak}", 12f, Look.gray).apply { setPadding(0, dp(4), 0, 0) }) }
                if (z.dikkat.isNotEmpty()) { head("Dikkat"); det.addView(label(z.dikkat, 14f, Look.amber).apply { setLineSpacing(0f, 1.3f) }) }
                if (z.plan.isNotEmpty()) det.addView(label("+ Plana ekle: ${z.planAd}", 15f, Look.accent).apply {
                    setPadding(0, dp(14), 0, dp(4))
                    setOnClickListener { buzz(); val msg = Ahiret.planAdd(z.plan); if (msg.isNotEmpty()) toast(msg); text = "✓ Plana eklendi" }
                })
                addView(det)
                val more = label("Ayrıntı  ›", 14f, Look.accent).apply { setPadding(0, dp(10), 0, 0) }
                addView(more)
                setOnClickListener { buzz(); det.visibility = if (det.visibility == View.GONE) View.VISIBLE else View.GONE; more.text = if (det.visibility == View.VISIBLE) "Kapat" else "Ayrıntı  ›" }
            }
        }, lp(10))
        if (y > 0) col.addView(label("Kandil geceleri hicri günden önceki akşam başlar.", 12f, Look.dim).apply { setPadding(0, dp(16), 0, 0) })
    }

    // ---------------------------------------------------------------- On Tavsiye

    private val BENNA_NOTE = arrayOf(
        "Ezan bir davettir; işini bırakıp kalkmak, önceliğinin ne olduğunu gösterir. Telefonda: ezan okununca elindekini bırak, ekranı kapat.",
        "\"İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit.\" (Buhârî, Rikâk 1). Boş kalan her dakika ya Kur'an'a, ya zikre, ya faydalı bir işe gitsin.",
        "Arapça Kur'an'ın dilidir. Her gün birkaç kelime öğrenmek, namazda okuduğunu anlamanın yoludur.",
        "\"Haklı olduğu hâlde tartışmayı bırakana cennetin kenarında bir köşk garantisi veriyorum.\" (Ebû Dâvûd, Edeb 7). Fikrini bir kez güzelce söyle, sonra bırak.",
        "\"Çok gülmeyin; çok gülmek kalbi öldürür.\" (Tirmizî, Zühd 2). Tebessüm sünnettir; ölçüsüzlük kalbi gafil eder.",
        "Peygamberimiz (s.a.v.) şaka yapardı ama yalnızca doğruyu söylerdi (Tirmizî, Birr 57). Tavsiye şakayı yasaklamaz; âdet hâline getirmeyi yasaklar.",
        "\"Sesini alçalt; seslerin en çirkini eşeklerin sesidir.\" (Lokmân 31:19). Evde, sınıfta, toplantıda: duyulacak kadar konuş.",
        "\"Biriniz diğerinin gıybetini yapmasın.\" (Hucurât 49:12). Bir kişiyi ya da bir cemaati kötülemek yerine ya hayır söyle ya sus.",
        "\"Sizi tanışasınız diye kavimlere ve kabilelere ayırdık.\" (Hucurât 49:13). Selamı yay, adını sor, hâlini sor; kardeşlik tanışmakla başlar.",
        "\"Kişinin Müslümanlığının güzelliği, kendisini ilgilendirmeyeni bırakmasıdır.\" (Tirmizî, Zühd 11). İşini kısa yoldan bitir, başkasının vaktini de koru.")

    private fun benna() {
        h1("On Tavsiye")
        p("Hasan el-Bennâ'nın kardeşlerine bıraktığı on kısa tavsiye. Anlam olarak aktarılmıştır; altındaki açıklama ve deliller bize aittir. Başlığa dokun, açılsın.")
        val wk = "bn_" + Yol.weekKey()
        val marks = Db.flagInt(wk)
        val focus = Yol.focus()
        col.addView(label("Bu hafta uyguladıklarım: ${Integer.bitCount(marks)}/10", 13f, Look.gray).apply { setPadding(0, dp(12), 0, 0) })
        val open = Db.flagInt("ic_benna")
        Yol.BENNA.forEachIndexed { i, t ->
            val on = open == i + 1
            val done = marks and (1 shl i) != 0
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(14), 0, dp(12))
                addView(label("${i + 1}", 15f, if (i == focus) Look.accent else Look.gray).apply { setPadding(0, 0, dp(12), 0); typeface = Typeface.create(Look.font, Typeface.BOLD) })
                addView(label(t, 16f, if (on) Look.accent else Look.fg).apply { setLineSpacing(0f, 1.25f) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(label(if (done) "✓" else if (on) "−" else "+", 18f, if (done) Look.accent else Look.gray).apply { setPadding(dp(10), 0, 0, 0) })
                setOnClickListener { buzz(); Db.setFlagInt("ic_benna", if (on) 0 else i + 1); draw() }
            })
            if (on) {
                if (i == focus) col.addView(label("Bu haftanın tavsiyesi", 12f, Look.accent).apply { letterSpacing = 0.1f })
                col.addView(label(BENNA_NOTE[i], 14f, Look.gray).apply { setLineSpacing(0f, 1.35f); setPadding(0, dp(4), 0, 0) })
                col.addView(label("Akşam sorusu: " + Yol.focusQuestion(i), 13f, Look.dim).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(8), 0, 0) })
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, dp(12)) }
                fun chip(txt: String, sel: Boolean, act: () -> Unit) = row.addView(label(txt, 13f, if (sel) Look.bg else Look.fg).apply {
                    gravity = Gravity.CENTER; setPadding(dp(12), dp(7), dp(12), dp(7))
                    background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(15).toFloat(); if (sel) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } }
                    setOnClickListener { buzz(); act() }
                }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
                chip(if (done) "Uyguladım ✓" else "Bu hafta uyguladım", done) { Db.setFlagInt(wk, marks xor (1 shl i)); draw() }
                if (i != focus) chip("Bu hafta bunu yaşa", false) { Yol.setFocus(i); android.widget.Toast.makeText(this, Dil.t("Bu haftanın tavsiyesi: ${i + 1}"), android.widget.Toast.LENGTH_SHORT).show(); draw() }
                chip("Paylaş", false) {
                    val txt = "${i + 1}. $t\n\n— ${Yol.BENNA_SRC}"
                    runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(txt)), Dil.t("Paylaş"))) }
                }
                col.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
            }
            col.addView(View(this).apply { setBackgroundColor(Look.dim) }, LinearLayout.LayoutParams(-1, 1))
        }
        col.addView(label("Tümünü paylaş", 14f, Look.accent).apply {
            setPadding(0, dp(18), 0, 0)
            setOnClickListener {
                val txt = "On Tavsiye — Hasan el-Bennâ\n\n" + Yol.BENNA.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n\n") + "\n\n(Anlam olarak aktarılmıştır.)"
                runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(txt)), Dil.t("Paylaş"))) }
            }
        })
    }
}
