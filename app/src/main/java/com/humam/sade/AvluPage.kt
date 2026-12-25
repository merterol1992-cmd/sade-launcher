package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

/** Ahiret Yolum sayfasının iki görünümünün ortak yüzü */
interface YolSayfa {
    val view: View
    fun refresh()
    fun focus(key: String)
    fun holdsTouch(rawX: Float, rawY: Float): Boolean
}

object Avlu {
    /** Yol ve bahçe görünümü (standart); kapalıysa eski liste sayfası */
    val acik: Boolean get() = !Db.flag("yolKlasik")

    fun ac(a: Activity, m: String, k: String = "") { a.startActivity(Intent(a, HuzurActivity::class.java).putExtra(HuzurActivity.M, m).putExtra(HuzurActivity.K, k)); @Suppress("DEPRECATION") a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out) }
    fun kayit(a: Activity, sec: String = "") = a.startActivity(Intent(a, KayitActivity::class.java).putExtra(KayitActivity.SEC, sec))
    fun sayfa(a: Activity, p: Int) = if (a is MainActivity) a.sayfayaGit(p) else a.startActivity(Intent(a, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, p).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
    /** "Şunu yap" satırındaki iş */
    fun yap(a: Activity, iste: String) {
        a.buzz()
        when (iste) {
            "" -> Unit
            "kuran" -> { Db.setFlag("kuranPdf", false); QuranText.openMode = 0; sayfa(a, MainActivity.P_KURAN) }
            "hedef" -> a.startActivity(Intent(a, HedefActivity::class.java))
            "ara" -> if (Yol.people().isNotEmpty()) kayit(a, "ilgi") else a.safeStart(Intent(Intent.ACTION_DIAL))
            "istihare" -> { Db.setFlagInt("ic_dua2", 3); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")) }
            else -> ac(a, iste)
        }
    }

    /** Bahçeyi besleyen günler: O'nu andığın her gün. Günde bir hesaplanır, hiç azalmaz; beş günde bir fidan */
    fun bahceGun(): Int {
        val v = Db.flagStr("fidan").split('|'); if (v.size == 2 && v[0] == Db.today()) return v[1].toIntOrNull() ?: 0
        val eski = v.getOrNull(1)?.toIntOrNull()
        // ilk kez: son iki ay sayılır; sonra her yeni güne girişte, en son sayılandan beri dolu geçen günler eklenir
        val m = if (eski == null) (1..59).count { cicek(Yol.day(Yol.dayKey(it))) > 0 }
            else { var n = eski; for (i in 1..59) { if (Yol.dayKey(i) < v[0].replace("-", "")) break; if (cicek(Yol.day(Yol.dayKey(i))) > 0) n++ }; n }
        Db.setFlagStr("fidan", "${Db.today()}|$m"); return m
    }
    /** O gün açan çiçekler: beş vakit, Kur'an, zikir, dua, tefekkür, hadis, yazı; sayı olarak hiçbir yerde yazmaz */
    fun cicek(o: org.json.JSONObject = Yol.day()): Int = (0..4).count { o.optBoolean("f$it") } + listOf(o.optInt("kuran") > 0 || o.optInt("meal") > 0, (0..4).any { o.optInt("z$it") > 0 }, o.optBoolean("dua"), o.optBoolean("tefekkur"), o.optBoolean("hadis"), o.optBoolean("yazdi"), o.optInt("kitap") > 0).count { it }
    fun donat(b: BahceView) { val g = bahceGun(); b.gun = g; b.fidan = g / 5; b.cicekler(cicek()) }
    private val AGIR = setOf("daralmis", "huzursuz", "uzgun", "kaygili", "yalniz", "pisman")
    fun halYaz(k: String) { Yol.edit { it.put("hal", k) } }
    /** Son yedi günün en az dördü ağır geçtiyse yalnız ayet göstermek yetmez: birine açılması da önerilir */
    fun agirGecti(): Boolean = (0..6).count { Yol.day(Yol.dayKey(it)).optString("hal") in AGIR } >= 4

    /** Bugünün niyeti için öneriler: önce kişinin kendi haftalık adımları */
    fun niyetSor(a: Activity, done: () -> Unit) {
        val l = Hedef.adimlar("hafta").map { it.second } + Yol.niyetSuggestions(a).take(4)
        a.choose("Bugün için tek niyet", l.distinct() + "Kendim yazayım") { w ->
            if (w < l.distinct().size) { Yol.edit { it.put("niyet", l.distinct()[w]) }; done() }
            else a.ask("Bugünün niyeti", "") { t -> if (t.isNotBlank()) { Yol.edit { it.put("niyet", t.trim()) }; done() } }
        }
    }

    /** Ayet, hadis ya da duayı bir panoya not olarak koyar */
    fun panoyaKoy(a: Activity, metin: String) {
        Boards.load(a); if (Boards.list.isEmpty()) { a.toast("Henüz pano yok"); return }
        val koy = { i: Int ->
            val b = Boards.list[i]; val y = (b.items.maxOfOrNull { it.y + it.h } ?: 0f) + 0.04f
            b.items += BItem(Goals.newId(), "note", 0.1f, y, 0.8f, 0.2f, metin, 0, "", 0, Boards.notBoyu).also { Boards.fitNote(a, it) }; Boards.save(); a.toast("${b.name} panosuna kondu")
        }
        if (Boards.list.size == 1) koy(0) else a.choose("Hangi pano?", Boards.list.map { it.name }) { koy(it) }
    }
}

/** Yeni Ahiret Yolum: günde bir kapı, sonra avlu (hâl sorusu ve kapılar) ve yolum (yıldan güne hedefler). Kayıtlar eski sayfayla ortaktır. */
class AvluPage(private val a: Activity) : YolSayfa {
    private val bahce = BahceView(a)
    private val icerik = FrameLayout(a)
    private val altSira = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Hz.KOYU) }
    private val kok = FrameLayout(a).apply {
        addView(bahce, FrameLayout.LayoutParams(-1, -1))
        addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(icerik, LinearLayout.LayoutParams(-1, 0, 1f)); addView(altSira, LinearLayout.LayoutParams(-1, a.dp(52))) }, FrameLayout.LayoutParams(-1, -1))
    }
    override val view: View = kok
    /** 0 avlu · 1 yolum */
    private var sekme = 0
    private var hepsi = false
    private var vakit = -1
    private var kapi: View? = null
    private var gorundu = false

    override fun holdsTouch(rawX: Float, rawY: Float) = false
    override fun focus(key: String) { if (key == "zikir") Avlu.ac(a, "otur") else Avlu.kayit(a, key) }

    override fun refresh() {
        Yol.init(a); val v = Vakit.simdi(); if (v != vakit) { vakit = v; hepsi = false }
        val once = bahce.cicek; Avlu.donat(bahce); bahce.goster(v); if (gorundu && bahce.cicek > once) { bahce.cicekler(bahce.cicek, true); bahce.yuru() }; gorundu = true; bahce.uyan(); ciz()
        if (kapi == null && Db.flagStr("kapiGun") != Db.today()) kapiAc()
    }

    private fun ciz() {
        val y = (icerik.getChildAt(0) as? ScrollView)?.scrollY ?: 0
        icerik.removeAllViews()
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(24), a.dp(14), a.dp(24), a.dp(12)) }
        val sv = ScrollView(a).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(col) }
        icerik.addView(sv, FrameLayout.LayoutParams(-1, -1))
        if (sekme == 0) avlu(col) else yolum(col)
        sv.background = if (sekme == 1) GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x330F211C, 0xE60F211C.toInt(), 0xFF0F211C.toInt())) else GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0, 0, 0xB30B1916.toInt(), 0xD90B1916.toInt()))
        sv.post { sv.scrollTo(0, y) }
        altSira.removeAllViews()
        listOf("Avlu", "Yolum").forEachIndexed { i, t -> altSira.addView(a.hz(t, 16f, if (i == sekme) Hz.ALTIN else Hz.SOFT).apply { gravity = Gravity.CENTER; if (i == sekme) typeface = Typeface.create(Look.font, Typeface.BOLD)
            setOnClickListener { if (sekme != i) { a.buzz(); sekme = i; ciz(); belir(icerik); bahce.uyan() } } }, LinearLayout.LayoutParams(0, -1, 1f)) }
    }
    private fun belir(v: View) { v.alpha = 0f; v.animate().alpha(1f).setDuration(700).start() }

    private fun bas(c: LinearLayout, t: String) = c.addView(LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(a.hz(t, 15f, Hz.SOFT), LinearLayout.LayoutParams(0, -2, 1f))
        addView(a.hz("⚙", 21f, Hz.SOFT).apply { contentDescription = "Ahiret Yolum ayarı"; gravity = Gravity.CENTER; minWidth = a.dp(48); minHeight = a.dp(44); setOnClickListener { a.buzz(); ayar() } })
    })

    // ---------------------------------------------------------------- avlu

    private fun avlu(c: LinearLayout) {
        bas(c, listOfNotNull(Vakit.AD[vakit], Vakit.siradaki()).joinToString("  ·  "))
        val l = Huzur.SORU[vakit]; val gun = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        c.addView(a.hz(l[gun % l.size], 31f, Hz.INK, true).apply { setPadding(0, a.dp(18), 0, a.dp(14)) })
        val sar = Sar(a, a.dp(9)); val hl = Huzur.haller(vakit)
        for (h in if (hepsi) hl else hl.take(5)) sar.addView(hap(h.ad) { Avlu.halYaz(h.k); Avlu.ac(a, "hal", h.k) })
        if (!hepsi) sar.addView(hap("Başka…") { hepsi = true; ciz() })
        c.addView(sar, LinearLayout.LayoutParams(-1, -2))
        // manzaraya dokununca yazılar çekilir, bahçe tek başına kalır
        c.addView(View(a).apply { contentDescription = "Bahçeyi gör"; setOnClickListener { a.buzz(); bahceGor() } }, LinearLayout.LayoutParams(-1, a.dp(150), 1f))
        val kitap = Yol.text("kitapAd").ifEmpty { "kaldığın yerden" }
        val k = listOf(Triple("Otur", "zikir, dua, sessizlik", "otur"), Triple("Dua et", "kalbini O'na aç", "dua"), Triple("Kur'an oku", "kaldığın yerden", "kuran"), Triple("Dinle", "gözünü kapat", "dinle"),
            Triple("Düşün", "tek soru, bir dakika", "dusun"), Triple("Yaz", "kimse görmez", "yaz"), Triple("Kitap oku", kitap, "kitap"), Triple("Yılım", "${Hedef.yil()} hedeflerim", "hedef"))
        for (i in k.indices step 2) c.addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL
            for (j in 0..1) { val (t, s, m) = k[i + j]; addView(kapiSatir(t, s) { if (m == "kitap") { a.buzz(); Avlu.sayfa(a, MainActivity.P_OKU) } else Avlu.yap(a, m) }, LinearLayout.LayoutParams(0, -1, 1f).apply { if (j == 0) marginEnd = a.dp(20) }) } })
        namaz(c)
    }
    private fun bahceGor() {
        bahce.uyan(); val ort = View(a).apply { contentDescription = "Yazıları geri getir" }
        for (v in listOf(icerik, altSira)) v.animate().alpha(0f).setDuration(800).withEndAction { v.visibility = View.INVISIBLE }.start()
        kok.addView(ort, FrameLayout.LayoutParams(-1, -1)); bahce.yuru()
        ort.setOnClickListener { kok.removeView(ort); for (v in listOf(icerik, altSira)) { v.animate().cancel(); v.visibility = View.VISIBLE; belir(v) } }
    }
    private fun hap(t: String, f: () -> Unit) = a.hz(t, 16f).apply { gravity = Gravity.CENTER; setPadding(a.dp(17), a.dp(11), a.dp(17), a.dp(11)); background = KartPage.round(a, 24, 0x550C1A22, Hz.KENAR); setOnClickListener { a.buzz(); f() } }
    private fun kapiSatir(t: String, s: String, f: () -> Unit) = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
        addView(cizgi()); addView(a.hz(t, 21f, Hz.INK, true).apply { setPadding(0, a.dp(9), 0, 0) }); addView(a.hz(s, 13.5f, Hz.SOFT).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, a.dp(1), 0, a.dp(9)) }); setOnClickListener { f() } }
    private fun cizgi() = View(a).apply { setBackgroundColor(Hz.CIZGI); layoutParams = LinearLayout.LayoutParams(-1, a.dp(1)) }

    /** Beş vakit: dokununca kılındı sayılır (eski sayfayla aynı kayıt). Sayı yazmaz */
    private fun namaz(c: LinearLayout) {
        if (!Yol.on("namaz")) return
        val o = Yol.day(); if (Mazeret.count(o) == 5) return
        c.addView(cizgi())
        c.addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL
            listOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı").forEachIndexed { i, ad ->
                val ok = o.optBoolean("f$i"); val maz = o.optBoolean("m$i")
                addView(a.hz(if (maz) "–" else ad, 14.5f, if (ok) Hz.ALTIN else Hz.SOFT).apply { gravity = Gravity.CENTER; minHeight = a.dp(46); contentDescription = "$ad namazı" + if (ok) ", kılındı" else ""
                    if (ok) typeface = Typeface.create(Look.font, Typeface.BOLD)
                    if (!maz) setOnClickListener { a.buzz()
                        if (!ok && o.optBoolean("q$i")) { Yol.unKaza(Yol.dayKey(), i); Koc.markPrayed() } else { Yol.toggle("f$i"); if (!ok) Koc.markPrayed() }
                        bahce.cicekler(Avlu.cicek(), !ok); if (!ok) bahce.yuru(); ciz() } }, LinearLayout.LayoutParams(0, -2, 1f))
            }
        })
    }

    // ---------------------------------------------------------------- yolum

    private fun yolum(c: LinearLayout) {
        bas(c, "Yıl aya, ay haftaya, hafta bugüne iner")
        c.addView(a.hz("Yolum", 31f, Hz.INK, true).apply { setPadding(0, a.dp(10), 0, a.dp(12)) })
        val hedefe = { a.buzz(); a.startActivity(Intent(a, HedefActivity::class.java)) }
        durak(c, "${Hedef.yil()} · kim olmak istiyorum", Hedef.cumle.ifEmpty { "Bir cümle yaz" }, Hedef.cumle.isEmpty(), hedefe)
        fun adim(kat: String, bos: String) = Hedef.adimlar(kat).joinToString("\n") { it.second }.ifEmpty { bos }
        durak(c, "Bu ay · ${Hedef.ayAd()}", adim("ay", if (Hedef.ayBekleyen().isNotEmpty()) "Yeni ay: küçük bir adım seç" else "Henüz yok"), Hedef.adimlar("ay").isEmpty(), hedefe)
        durak(c, "Bu hafta", adim("hafta", "Henüz yok"), Hedef.adimlar("hafta").isEmpty(), hedefe)
        val n = Yol.niyet(Yol.day())
        durak(c, "Bugün", n.ifEmpty { "Tek bir niyet seç" }, n.isEmpty()) { a.buzz(); Avlu.niyetSor(a) { ciz() } }
        c.addView(View(a), LinearLayout.LayoutParams(-1, a.dp(10)))
        for ((t, s, f) in listOf<Triple<String, String, () -> Unit>>(
            Triple("${Hedef.yil()} hedeflerim", "Kulluğun dalları: yaz, böl, güne indir", hedefe),
            Triple("Namaz, zikir ve kayıtlarım", "Günlük işaretler, kaza, ezber, rapor") { a.buzz(); Avlu.kayit(a) },
            Triple("Yazdıklarım", "Rabbine yazdığın satırlar") { a.buzz(); Avlu.ac(a, "defter") },
            Triple("Dua defterim", "Kimin için, ne için; kabul olanlar") { a.buzz(); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "defter")) }))
            c.addView(kapiSatir(t, s, f))
        if (!Ahiret.done) c.addView(kapiSatir("Ahiret Yolum'u bana göre kur", "Birkaç soru; ağır ağır artan bir plan") { a.buzz(); a.startActivity(Intent(a, AhiretActivity::class.java)) })
    }
    private fun durak(c: LinearLayout, ust: String, metin: String, bos: Boolean, f: () -> Unit) = c.addView(LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; setOnClickListener { f() }
        addView(object : View(a) {
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(cv: android.graphics.Canvas) { val x = a.dp(7).toFloat(); p.color = Hz.ALTIN; p.alpha = 90; p.strokeWidth = a.dp(2).toFloat(); cv.drawLine(x, a.dp(11).toFloat(), x, height.toFloat() + a.dp(11), p); p.alpha = 255; if (bos) { p.style = android.graphics.Paint.Style.FILL; p.color = Hz.ZEMIN; cv.drawCircle(x, a.dp(11).toFloat(), a.dp(6).toFloat(), p); p.color = Hz.ALTIN; p.style = android.graphics.Paint.Style.STROKE; cv.drawCircle(x, a.dp(11).toFloat(), a.dp(5).toFloat(), p); p.style = android.graphics.Paint.Style.FILL } else cv.drawCircle(x, a.dp(11).toFloat(), a.dp(6).toFloat(), p) }
        }, LinearLayout.LayoutParams(a.dp(30), -1))
        addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, a.dp(18)); addView(a.hz(ust, 14f, Hz.ALTIN)); addView(a.hz(metin, 19f, if (bos) Hz.SOFT else Hz.INK, true).apply { setPadding(0, a.dp(2), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
    })

    // ---------------------------------------------------------------- kapı: günün ilk açılışı

    private fun kapiAc() {
        val gun = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) + Calendar.getInstance().get(Calendar.YEAR)
        val ay = Huzur.KAPI[gun % Huzur.KAPI.size]; val don = Huzur.KAPI[1]; var i = 0
        val ic = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(24), a.dp(64), a.dp(24), a.dp(30)) }
        fun ciz(n: Int) {
            ic.removeAllViews(); val x = if (n == 0) ay else don
            if (n < 2) ic.addView(a.hzAr(x.ar, boyAr(x.ar, 36f)).apply { gravity = Gravity.CENTER })
            ic.addView(a.hz(if (n < 2) x.meal else Hedef.cumle.ifEmpty { "${Hedef.yil()} senesinde nasıl bir kul olmak istiyorsun?" }, 26f, Hz.INK, true).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(14), 0, a.dp(12)) })
            ic.addView(a.hz(if (n < 2) x.kaynak + " · meâlen" else if (Hedef.cumle.isEmpty()) "Yolum sayfasında yazabilirsin" else "Kendi sözün", 14f, Hz.SOFT).apply { gravity = Gravity.CENTER })
            ic.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f)); ic.addView(a.hz(if (n < 2) "dokun" else "içeri gir", 15f, Hz.SOFT).apply { gravity = Gravity.CENTER })
        }
        val ort = FrameLayout(a).apply { isClickable = true; addView(ic, FrameLayout.LayoutParams(-1, -1)); contentDescription = "Kapı" }
        ciz(0); icerik.visibility = View.INVISIBLE; altSira.visibility = View.INVISIBLE
        kok.addView(ort, FrameLayout.LayoutParams(-1, -1)); kapi = ort; ic.alpha = 0f; ic.animate().alpha(1f).setDuration(1600).start()
        ort.setOnClickListener {
            a.buzz(); bahce.uyan(); Db.setFlagStr("kapiGun", Db.today()); i++
            if (i == 1 && ay === don) i++
            if (i < 3) ic.animate().alpha(0f).setDuration(600).withEndAction { ciz(i); ic.animate().alpha(1f).setDuration(1100).start() }.start()
            else { kok.removeView(ort); kapi = null; icerik.visibility = View.VISIBLE; altSira.visibility = View.VISIBLE; belir(icerik); belir(altSira) }
        }
    }

    private fun ayar() = listOf<Pair<String, () -> Unit>>(
        "Klasik sayfaya geç (eski görünüm)" to { Db.setFlag("yolKlasik", true); a.toast("Eski sayfa açık. Geri dönmek için: ⋯ menüsü"); a.recreate() },
        "Namaz, zikir ve kayıtlarım" to { Avlu.kayit(a) },
        "Bildirimler (günde en çok üç)" to { a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "bildirim")) },
        "Karşılama ayetini yeniden göster" to { if (kapi == null) kapiAc() },
        "Bölümler ve hedefler" to { a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "yol")) }).let { l -> a.choose("Ahiret Yolum", l.map { it.first }) { l[it].second() } }
}

/** Eski ayrıntılı sayfa, yeni görünümden açılan "kayıtlarım": aynı veriler */
class KayitActivity : BaseActivity() {
    companion object { const val SEC = "sec" }
    private lateinit var sayfa: YolPage
    override fun onCreate(savedInstanceState: android.os.Bundle?) { super.onCreate(savedInstanceState); sayfa = YolPage(this); setContentView(FrameLayout(this).apply { rootBg(); addView(sayfa.view) }) }
    override fun onResume() { super.onResume(); val s = intent.getStringExtra(SEC) ?: ""; if (s.isEmpty()) sayfa.refresh() else { intent.removeExtra(SEC); sayfa.focus(s) } }
}
