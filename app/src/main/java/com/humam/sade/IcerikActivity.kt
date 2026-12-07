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
        setContentView(ScrollView(this).apply { setBackgroundColor(Look.bg); isVerticalScrollBarEnabled = false; addView(col) })
        col.addView(label("Yükleniyor…", 15f, Look.gray))
        Thread { Quran.load(this); runOnUiThread { draw() } }.start()
    }

    /** Sekme kısa adları */
    private val SHORT = mapOf("Sabah ve akşam" to "Sabah-akşam", "Peygamberimizin duaları" to "Peygamberimizin duaları", "Günlük dualar" to "Günlük",
        "Dua etmenin usulü" to "Dua usulü", "Duanın kabul vakitleri" to "Kabul vakitleri", "Namazın farzları" to "Farzlar",
        "Vakitler ve rekâtlar" to "Rekâtlar", "İki rekâtlı namaz nasıl kılınır" to "Kılınışı", "Üç ve dört rekâtlı namazlar" to "3-4 rekât",
        "Namazda okunanlar" to "Okunanlar", "Kısa sûreler" to "Sûreler", "Namazı bozanlar" to "Bozanlar")

    private fun draw() {
        col.removeAllViews()
        col.addView(label("‹ Ahiret Yolum", 15f, Look.gray).apply { setPadding(0, 0, 0, dp(10)); setOnClickListener { finish() } })
        when (val topic = intent.getStringExtra(TOPIC)) {
            "dua" -> {
                h1("Dualar ve zikirler")
                // sabah-akşam önce; usul ve vakitler sonra; defter en sonda
                val order = listOf("Sabah ve akşam", "Peygamberimizin duaları", "Günlük dualar", "Dua etmenin usulü", "Duanın kabul vakitleri")
                val secs = order.mapNotNull { t -> Icerik.DUA.firstOrNull { it.title == t } }
                tabs("dua", secs.map { SHORT[it.title] ?: it.title } + "Defterim") { i ->
                    if (i < secs.size) { if (secs[i].title == "Sabah ve akşam") zikirMarks(); section(secs[i]) } else defter()
                }
            }
            "zaman" -> zamanlar()
            else -> {
                h1("Namaz nasıl kılınır"); p("Hanefî mezhebine göre. Sorun olursa bir hocaya danış.")
                tabs(topic ?: "namaz", Icerik.NAMAZ.map { SHORT[it.title] ?: it.title }) { i -> section(Icerik.NAMAZ[i]) }
            }
        }
    }

    /** Yatay kaydırılan sekmeler; seçili sekme hatırlanır */
    private fun tabs(key: String, names: List<String>, show: (Int) -> Unit) {
        val sel = Db.flagInt("ic_$key").coerceIn(0, names.size - 1)
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, dp(4)) }
        names.forEachIndexed { i, n ->
            val on = i == sel
            bar.addView(label(n, 14f, if (on) Look.bg else Look.fg).apply {
                gravity = Gravity.CENTER; setPadding(dp(14), dp(8), dp(14), dp(8))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(16).toFloat(); if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } }
                setOnClickListener { buzz(); Db.setFlagInt("ic_$key", i); draw() }
            }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(6) })
        }
        val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(bar) }
        col.addView(hs)
        // seçili sekme görünür olsun
        hs.post { bar.getChildAt(sel)?.let { hs.scrollTo((it.left - dp(20)).coerceAtLeast(0), 0) } }
        show(sel)
        col.addView(label(Icerik.OKUNUS_NOTU, 12f, Look.dim).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(20), 0, 0) })
    }

    private fun section(s: Icerik.Section) {
        if (s.intro.isNotEmpty()) p(s.intro)
        for (it in s.items) col.addView(item(it), lp(10))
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
        p("Kendi dualarını yaz, kabul olunca işaretle. Sadece bu telefonda kalır.")
        if (!Yol.flag("duaDefter", false)) {
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(14), dp(18), dp(14))
                addView(label("Kendi dualarını yaz: anne baban için, bir işin için, ümmet için. Kabul olunca işaretle; zamanla Rabbinin cevaplarını görürsün. Sadece bu telefonda kalır.", 14f, Look.gray).apply { setLineSpacing(0f, 1.3f) })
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
                d.optString("o").takeIf { it.isNotEmpty() }?.let { addView(label(it, 14f, Look.accent).apply { setTypeface(typeface, Typeface.ITALIC); setLineSpacing(0f, 1.25f); setPadding(dp(16), dp(4), 0, 0) }) }
                d.optString("a").takeIf { it.isNotEmpty() }?.let { addView(label(it, 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(dp(16), dp(4), 0, 0) }) }
                setOnClickListener { duaMenu(d) }
                setOnLongClickListener { duaMenu(d); true }
            })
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

    private fun duas(): MutableList<org.json.JSONObject> = runCatching {
        val a = org.json.JSONArray(Yol.text("duaDefter", "[]")); (0 until a.length()).map { a.getJSONObject(it) }.toMutableList()
    }.getOrDefault(mutableListOf())
    private fun saveDuas(l: List<org.json.JSONObject>) { val a = org.json.JSONArray(); l.forEach { a.put(it) }; Yol.setText("duaDefter", a.toString()) }

    private fun duaMenu(d: org.json.JSONObject) {
        choose(d.optString("t"), listOf("Kabul oldu, elhamdülillah", "Düzenle", "Sil", "Paylaş")) { w ->
            val l = duas(); val i = l.indexOfFirst { it.optLong("id") == d.optLong("id") }
            if (i < 0) return@choose
            when (w) {
                0 -> { l[i].put("ok", true).put("okAt", Yol.dayKey()); saveDuas(l); toast("Elhamdülillah"); draw() }
                1 -> ask("Düzenle", d.optString("t")) { t -> if (t.isNotBlank()) { l[i].put("t", t.take(200)); saveDuas(l); draw() } }
                2 -> { l.removeAt(i); saveDuas(l); draw() }
                else -> {
                    val full = listOf(d.optString("t"), d.optString("o"), d.optString("a"), d.optString("k").let { if (it.isNotEmpty()) "— $it" else "" }).filter { it.isNotEmpty() }.joinToString("\n\n")
                    safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, full), "Paylaş"))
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

    private fun item(i: Icerik.Item): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(14), dp(18), dp(14))
        addView(label(i.title, 17f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        i.maddeler.forEachIndexed { n, m -> addView(label((if (i.title.contains("nasıl") || i.title.contains("Bozan")) "• " else "${n + 1}. ") + m, 15f).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(5), 0, 0) }) }
        // Kur'an metni (sûre ya da ayet)
        val gs: List<Int> = when {
            i.sure > 0 -> Quran.sures[i.sure - 1].let { s -> (s.start until s.start + s.count).toList() }
            i.ayet.isNotEmpty() -> listOfNotNull(Quran.parseRef(i.ayet))
            else -> emptyList()
        }
        if (gs.isNotEmpty()) addView(TextView(this@IcerikActivity).apply {
            text = gs.joinToString(" ") { g -> Quran.ar[g] + " ﴿" + Quran.arDigits(g - Quran.sureOf(g).start + 1) + "﴾" }
            textSize = 24f; setTextColor(Look.fg); gravity = Gravity.RIGHT; textDirection = View.TEXT_DIRECTION_RTL
            Quran.font?.let { typeface = it }; setLineSpacing(0f, 1.2f); setPadding(0, dp(10), 0, 0)
        })
        if (i.okunus.isNotEmpty()) addView(label(i.okunus, 15f, Look.accent).apply { setTypeface(typeface, Typeface.ITALIC); setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })
        val anlam = i.anlam.ifEmpty { if (gs.isNotEmpty()) gs.joinToString(" ") { Quran.tr[it] } else "" }
        if (anlam.isNotEmpty()) addView(label(anlam, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })
        if (i.kaynak.isNotEmpty()) addView(label("— ${i.kaynak}", 12f, Look.gray).apply { setPadding(0, dp(8), 0, 0) })
        setOnLongClickListener {
            val full = listOf(i.title, i.okunus, anlam, if (i.kaynak.isNotEmpty()) "— ${i.kaynak}" else "").filter { it.isNotEmpty() }.joinToString("\n\n")
            val isDua = intent.getStringExtra(TOPIC) == "dua" && i.okunus.isNotEmpty()
            choose(i.title, listOf("Paylaş", "Kopyala", "Favorilere ekle") + if (isDua) listOf("Dua defterime ekle") else emptyList()) { w ->
                when (w) {
                    3 -> addToDefter(i)
                    0 -> safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, full), "Paylaş"))
                    1 -> { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("dua", full)); toast("Kopyalandı") }
                    else -> { Favs.addText(if (i.kaynak.contains(":") && !i.kaynak.contains(",")) "ayet" else "hadis", listOf(i.okunus, anlam).filter { it.isNotEmpty() }.joinToString("\n\n"), i.kaynak.ifEmpty { i.title }); toast("Favorilere eklendi") }
                }
            }
            true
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
}
