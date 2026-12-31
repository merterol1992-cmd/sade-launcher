package com.humam.sade

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Muhasebe: ekran süresi ayrıntıları, haftalık muhasebe, konuşma ve öneriler.
 * Gün / Hafta / Ay; ‹ › ile geriye gidilir. Kıyas, elde ne kadar veri varsa ona göre seçilir.
 * Kutucuklar (göstergeler) kişinin: sağ üstte Düzenle ya da kutucuğa basılı tut.
 */
class MuhasebeActivity : PageActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        val MODES = listOf("Gün", "Hafta", "Ay")
        private val LEN = intArrayOf(1, 7, 30)
        private const val ORD = "muhOrd2"
        const val EXTRA_OFF = "off"
        const val EXTRA_KUTU = "kutu"
        /** Hepsi açık; kalabalık olmasın diye dört sekmeye bölünür. En çarpıcılar Özet'te */
        val SEKMELER = listOf("Özet" to listOf("gelisim", "oneriler", "ozet", "carpici"),
            "Telefon" to listOf("kilit", "gunler", "saat", "gece", "reels"),
            "Uygulamalar" to listOf("dikkat", "encok", "kategori", "uygulama"),
            "Kendim" to listOf("bekleme", "esnetme", "niyet", "takas", "ogrenme", "yol"))
        fun sekmeOf(id: String) = SEKMELER.indexOfFirst { id in it.second }.coerceAtLeast(0)
        /** Sekmelerden önce kendiliğinden kapalı duranlar: bir kez açılır, kişinin kendi kapattığı kapalı kalır */
        private val ESKI_KAPALI = setOf("takas", "bekleme", "esnetme", "niyet", "yol", "ogrenme", "uygulama", "encok", "saat")
        fun hepsiniAc() { if (Db.flag("muhSekme")) return; Db.setFlag("muhSekme", true); if (Db.flag("${ORD}Hs")) Gosterge.setHidden(ORD, Gosterge.hidden(ORD) - ESKI_KAPALI) }
        val NATIVES get() = Gosterge.TIPS.filter { it.id != "kartlar" }.map { it.id to it.name }
        private val DEF_ORDER = SEKMELER.flatMap { it.second }
        fun defHidden() = emptySet<String>()
    }

    private lateinit var head: LinearLayout
    private lateinit var body: LinearLayout
    private var mode = 0
    private var off = 0
    private var sekme = 0
    private var job = 0
    private var data: Gosterge.Data? = null
    /** Konuşma açık mı: şartlar oluşunca kendiliğinden, ya da "Bir sorun mu var?" ile */
    private var talk = false
    private val tr get() = Dil.yerel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getIntExtra(EXTRA_MODE, -1).takeIf { it in 0..2 } ?: Db.flagInt("muhMode").coerceIn(0, 2)
        off = intent.getIntExtra(EXTRA_OFF, 0).coerceIn(0, 60); intent.getStringExtra(EXTRA_KUTU)?.let { sekme = sekmeOf(it) }; hepsiniAc()
        if (mode == 1) Db.weeklySeen = WeekActivity.weekKey()
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("Muhasebe", 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(yardim("muhasebe"))
        top.addView(Gosterge.editButton(this, "Muhasebe kutucukları", ORD, null, natives(), defHidden()) { header(); render() })
        col.addView(top)
        head = box(); body = box()
        Gunluk.ensure(this)
        load()
    }

    private fun natives(): List<Pair<String, String>> {
        val n = NATIVES
        return DEF_ORDER.mapNotNull { id -> n.firstOrNull { it.first == id } } + n.filter { it.first !in DEF_ORDER }
    }

    override fun onResume() { super.onResume(); if (data != null) load() }

    private fun header() {
        head.removeAllViews()
        // sekmeler: altı çizgili yazı (dönem düğmelerinden ayrı dursun); içi boş kalan sekme görünmez
        head.addView(Sar(this, dp(22)).apply { val ac = acik(); SEKMELER.forEachIndexed { i, (ad, l) -> if (i != 0 && l.none { it in ac }) return@forEachIndexed
            val on = i == sekme
            addView(label(ad, 15.5f, if (on) Look.fg else Look.gray).apply { gravity = Gravity.CENTER; minHeight = dp(46); isSelected = on; contentDescription = Dil.t(ad)
                if (on) background = android.graphics.drawable.LayerDrawable(arrayOf(android.graphics.drawable.ColorDrawable(Look.accent))).apply { setLayerGravity(0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL); setLayerHeight(0, dp(2)) }
                setOnClickListener { buzz(); sec(i) } }) } }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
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

    private fun sec(i: Int) { if (sekme != i) { sekme = i; header(); render() } }
    /** Görünen kutucuklar, kişinin sırasıyla */
    private fun acik() = Gosterge.visible(ORD, "_muh", natives().map { it.first }, defHidden()).filter { it != "yol" || Db.featYol }

    private fun periodName(): String {
        val len = LEN[mode]; val from = off * len; val to = from + len - 1
        val f = SimpleDateFormat("d MMM", tr)
        return when {
            mode == 0 && off == 0 -> "Bugün"
            mode == 0 && off == 1 -> "Dün"
            mode == 0 -> SimpleDateFormat("d MMMM EEEE", tr).format(Gunluk.start(off))
            off == 0 -> "Son $len gün"
            else -> "${f.format(Gunluk.start(to))} – ${f.format(Gunluk.start(from))}"
        }
    }

    private fun load() {
        header()
        if (data == null) { body.removeAllViews(); body.addView(label("Hesaplanıyor…", 15f, Look.dim).apply { setPadding(0, dp(20), 0, 0) }) }
        val my = ++job; val len = LEN[mode]; val o = off; val ctx = applicationContext
        Thread {
            val d = Gosterge.compute(ctx, len, o)
            runOnUiThread { if (!isFinishing && my == job) { data = d; render() } }
        }.start()
    }

    private fun render() {
        val d = data ?: return
        body.removeAllViews()
        if (!Usage.granted(this)) body.addView(label("Ekran süresi için Kullanım erişimi izni gerekli (Ayarlar › Kurulum). Ahiret Yolum ve bekleme ekranı kutucukları yine çalışır.", 13f, Look.dim))
        // ara sürüyorsa en üstte: planı tek yerden başlat
        if (Vicdan.acik) body.addView(label("${Vicdan.kisa()}\n${Vicdan.BASLAT}  ›", 16f, Look.accent).apply {
            setLineSpacing(0f, 1.2f); setPadding(dp(14), dp(12), dp(14), dp(12)); background = KartPage.round(this@MuhasebeActivity, 14, KartPage.soft(Look.accent, 28), Look.accent)
            setOnClickListener { buzz(); Vicdan.geriAc(this@MuhasebeActivity) { render() } }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        // konuşma: şartlar oluşunca en başta soru ve seçenekler
        val reason = Konusma.dueReason(this)
        if (intent.getBooleanExtra("silesim", false)) { intent.removeExtra("silesim"); talk = true; Konusma.step = 3 }
        if (reason != null && !talk) { talk = true; Konusma.step = 0 }
        if (talk && sekme == 0) {
            val c = Gosterge.frame(this, body, "Muhasebe konuşması", null, 8)
            Konusma.draw(this, c, d, reason, { render() }) { talk = false; render() }
        }
        if (sekme == 0) Konusma.hedefNote()?.let { body.addView(label(it, 15f, Look.accent).apply { setPadding(0, dp(14), 0, 0) }) }
        val nat = natives(); val names = nat.toMap()
        val goster = acik().filter { sekmeOf(it) == sekme }
        if (goster.isEmpty()) body.addView(label("Bu sekmenin kutucukları kapalı. Düzenle'den açılır.", 15f, Look.gray).apply { setPadding(0, dp(18), 0, 0) })
        for (id in goster) {
            val c = Gosterge.frame(this, body, names[id] ?: id, {
                Gosterge.pressMenu(this, names[id] ?: id, ORD, null, id, nat, defHidden(),
                    { Gosterge.editor(this, "Muhasebe kutucukları", ORD, null, nat, defHidden(), id) { header(); render() } }) { header(); render() }
            })
            runCatching { Gosterge.full(this, c, id, d, { m, o -> mode = m; off = o; Db.setFlagInt("muhMode", m); load() }) { Gosterge.invalidate(); load() } }
        }
        if (!talk && sekme == 0) body.addView(label("Bir sorun mu var?  ›", 16f, Look.accent).apply {
            setPadding(0, dp(26), 0, dp(4))
            setOnClickListener { buzz(); talk = true; Konusma.step = 0; render(); scroller.post { scroller.smoothScrollTo(0, 0) } }
        })
        if (sekme == 0) body.addView(label("Haftamı paylaş  ›", 16f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setOnClickListener { buzz(); Paylas.ac(this@MuhasebeActivity) } })
        val kap = Gosterge.hidden(ORD, defHidden()).size
        body.addView(label(if (kap == 0) "Düzenle: sağ üstte ya da bir kutucuğa basılı tut." else "Düzenle: sağ üstte ya da bir kutucuğa basılı tut. $kap kutucuk daha kapalı.", 12.5f, Look.dim).apply { setPadding(0, dp(22), 0, 0) })
        body.addView(label("Hesaba çekilmeden önce kendinizi hesaba çekin. — Hz. Ömer", 13f, Look.dim).apply { setPadding(0, dp(14), 0, dp(10)) })
    }
}
