package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** Kişinin eklediği sesler (kendi zikri, tilavet, sohbet): uygulamanın içinde durur, internet gerekmez */
object Sesler {
    fun dir(c: Context) = File(c.filesDir, "ses").apply { mkdirs() }
    fun list(c: Context): List<File> = dir(c).listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.sortedBy { it.name.lowercase() } ?: emptyList()
    fun ad(f: File) = f.name.substringBeforeLast('.')
    fun temiz(s: String) = s.replace(Regex("[\\\\/:*?\"<>|\\n]"), " ").trim().take(60).ifEmpty { "Ses" }
    /** Arka planda çağır */
    fun ekle(c: Context, u: Uri): File? = runCatching {
        val n = c.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null } ?: "Ses ${list(c).size + 1}.m4a"
        val uz = n.substringAfterLast('.', "m4a").take(5); var f = File(dir(c), "${temiz(n.substringBeforeLast('.'))}.$uz"); var i = 2
        while (f.exists()) f = File(dir(c), "${temiz(n.substringBeforeLast('.'))} ${i++}.$uz")
        val t = File(dir(c), "${f.name}.tmp"); c.contentResolver.openInputStream(u)!!.use { a -> t.outputStream().use { a.copyTo(it) } }
        if (t.length() == 0L) { t.delete(); null } else { t.renameTo(f); f }
    }.getOrNull()
}

/** Avlunun kapıları: hâl, otur, dua, dinle, düşün, yaz. Hepsi aynı karartılmış manzaranın önünde açılır. */
class HuzurActivity : BaseActivity() {
    companion object { const val M = "m"; const val K = "k"; private const val SES = 71; private const val KAYIT = 72 }
    private lateinit var bahce: BahceView
    private lateinit var govde: FrameLayout
    private var geri: (() -> Unit)? = null
    private var susturdum = false
    private var cal: MediaPlayer? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val v = Vakit.simdi(); sahneZemin(v)
        bahce = BahceView(this).apply { Avlu.donat(this); simdi(v) }; govde = FrameLayout(this)
        setContentView(FrameLayout(this).apply { addView(bahce, FrameLayout.LayoutParams(-1, -1)); addView(govde, FrameLayout.LayoutParams(-1, -1)) })
        val m = intent.getStringExtra(M) ?: "otur"
        if (m == "yaz" || m == "defter") window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)     // son uygulamalar resminde görünmesin
        when (m) { "hal" -> hal(Huzur.hal(intent.getStringExtra(K) ?: "") ?: Huzur.HAL[0]); "dua" -> dua(); "dinle" -> dinle(); "dusun" -> dusun(); "yaz" -> yaz(intent.getStringExtra(K) ?: ""); "defter" -> defter(); "niyet" -> niyet(); "diger" -> diger(); "duzen" -> duzen(); "bahceAyar" -> bahceAyar(); "gece" -> gece(); "zikirler" -> zikirler(); "bugun" -> bugun(); "gunsonu" -> gunSonu(); "is" -> isAc(intent.getStringExtra(K) ?: "") { finish() }; else -> otur() }
    }
    override fun onBack() { geri?.let { geri = null; it(); return }; finish() }
    override fun finish() { super.finish(); @Suppress("DEPRECATION") overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out) }
    override fun onDestroy() { sessizBit(); runCatching { cal?.release() }; cal = null; super.onDestroy() }
    private fun sessizBit() { if (susturdum) { susturdum = false; if (Db.silenceActive) Policy.endSilence() } }

    // ---- ortak parçalar
    private fun ekran(koyu: Float, kaydir: Boolean = false, geriAd: String = "‹ Geri", yer: String = "", f: (LinearLayout) -> Unit) {
        handler.removeCallbacksAndMessages(null); bahce.yer(yer)
        android.animation.ValueAnimator.ofFloat(bahce.derin, koyu).apply { duration = 1200; addUpdateListener { bahce.derin = it.animatedValue as Float }; start() }
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(6), dp(24), dp(20)) }
        if (geriAd.isNotEmpty()) c.addView(hz(geriAd, 15f, Hz.SOFT).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(46); minWidth = dp(72); setOnClickListener { buzz(); onBack() } }, LinearLayout.LayoutParams(-2, -2))
        f(c); govde.removeAllViews()
        govde.addView(if (kaydir) ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(c) } else c, FrameLayout.LayoutParams(-1, -1))
        c.alpha = 0f; c.animate().alpha(1f).setDuration(900).start()
    }
    private fun LinearLayout.bos(w: Float = 1f) = addView(View(context), LinearLayout.LayoutParams(1, 0, w))
    private fun LinearLayout.orta(s: String, size: Float, renk: Int = Hz.INK, serif: Boolean = true, ust: Int = 0) = hz(s, size, renk, serif).apply { gravity = Gravity.CENTER; setPadding(dp(6), dp(ust), dp(6), 0) }.also { addView(it, LinearLayout.LayoutParams(-1, -2)) }
    private fun LinearLayout.cizgi() = addView(View(context).apply { setBackgroundColor(Hz.CIZGI) }, LinearLayout.LayoutParams(-1, dp(1)))
    private fun LinearLayout.sessiz(s: String, f: () -> Unit) = hz(s, 15.5f, Hz.SOFT).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(16), 0, dp(16), 0); setOnClickListener { buzz(); f() } }.also { addView(it, LinearLayout.LayoutParams(-1, -2)) }
    private fun LinearLayout.tus(s: String, f: () -> Unit) = hz(s, 17f, android.graphics.Color.rgb(33, 23, 10)).apply { gravity = Gravity.CENTER; typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(dp(24), dp(14), dp(24), dp(14)); background = KartPage.round(context, 28, Hz.ALTIN); setOnClickListener { buzz(); f() } }.also { addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }) }
    private fun LinearLayout.satir(t: String, s: String, git: Boolean = true, f: () -> Unit) { cizgi(); addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(13), 0, dp(13)); addView(hz(t + if (git) "  ›" else "", 19f, Hz.INK, true)); if (s.isNotEmpty()) addView(hz(s, 14f, Hz.SOFT).apply { setPadding(0, dp(2), 0, 0) }); if (git) setOnClickListener { buzz(); f() } }) }
    private fun git(m: String, k: String = "") { Avlu.ac(this, m, k); finish() }
    /** Bildirimleri susturur; söylediğini yapabildiyse söyler. Kendi başlatmadığı sessizliğe dokunmaz */
    private fun sus(dk: Int): String {
        if (Db.flag("oturSesli")) return ""
        if (!Db.silenceActive) runCatching { Policy.startSilence(dk, false); susturdum = true }
        return if (SystemCtl.canDnd(this)) "Bildirimler sustu. Şimdi kimse seni rahatsız edemez." else ""
    }
    /** Zikre başlarken bir kez sorulur, cevabı hatırlanır; Otur sayfasından değişir */
    private fun susKur(c: LinearLayout) { if (Db.flag("susSor")) { sus(20); return }
        c.addView(LinearLayout(this).apply { gravity = Gravity.CENTER; val k = this; addView(hz("Bildirimler sussun mu?", 15f, Hz.SOFT))
            for (e in listOf(true, false)) addView(hz(if (e) "Evet" else "Hayır", 15.5f, Hz.ALTIN).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(16), 0, dp(8), 0); setOnClickListener { buzz(); Db.setFlag("susSor", true); Db.setFlag("oturSesli", !e); if (e) sus(20); k.animate().alpha(0f).setDuration(600).withEndAction { k.visibility = View.GONE }.start() } }) }, LinearLayout.LayoutParams(-1, -2)) }
    /** Seçenekler huzurla: ortada dönen çark, altında seçilenin bir cümlesi. İsteyen hepsini bir arada görür; tercihi hatırlanır */
    private fun LinearLayout.secki(baslik: String, ad: List<String>, ilk: Int, alt: (Int) -> String, yeniden: () -> Unit, alttaki: LinearLayout.() -> Unit = {}, sec: (Int) -> Unit) { val hepsi = Db.flag("hzHepsi")
        bos(); orta(baslik, 28f)
        if (hepsi) addView(Sar(context, dp(10), true).apply { ad.forEachIndexed { i, s -> addView(hz(s, 17f, Hz.INK, true).apply { gravity = Gravity.CENTER; minHeight = dp(46); setPadding(dp(17), dp(6), dp(17), dp(7)); background = KartPage.round(context, 24, 0x4D0C1A22, Hz.KENAR); setOnClickListener { buzz(); sec(i) } }) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(26) })
        else { val a = hz("", 15.5f, Hz.SOFT).apply { gravity = Gravity.CENTER; minLines = 3; maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(14), dp(6), dp(14), 0) }; fun yaz(i: Int) { a.text = Dil.t(alt(i)) }; yaz(ilk)
            addView(Cark(this@HuzurActivity, ad, ilk, "Seçenek", true, { yaz(it) }) { i -> buzz(); sec(i) }, LinearLayout.LayoutParams(-1, dp(270)).apply { topMargin = dp(12) }); addView(a, LinearLayout.LayoutParams(-1, -2)) }
        bos(); alttaki(); sessiz(if (hepsi) "Çarkta göster" else "Hepsini bir arada göster") { Db.setFlag("hzHepsi", !hepsi); yeniden() } }
    private fun LinearLayout.baglar(vararg l: Pair<String, () -> Unit>) = addView(Sar(context, 0).apply { for ((s, f) in l) addView(hz(s, 15f, Hz.ALTIN).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(46); setPadding(0, 0, dp(22), 0); setOnClickListener { buzz(); f() } }) })

    // ---------------------------------------------------------------- hâl

    /** Yalnız bu parça değişir: sayfanın geri kalanı yerinde durur, kaydırma bozulmaz */
    private fun yenile(v: LinearLayout, f: () -> Unit) { v.minimumHeight = v.height; v.animate().cancel(); v.animate().alpha(0f).setDuration(220).withEndAction { v.removeAllViews(); f(); v.animate().alpha(1f).setDuration(450).start() }.start() }
    private fun parca() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    /** Hâl sayfasının o girişteki sırası: ayet, hadis ve dualar her girişte karışık gelir; bir işe gidip dönünce kaldığı yerden sürer */
    private class Dur(val h: Huzur.Hal) { val dl = Huzur.dualar(Huzur.HAL_DUA[h.k] ?: emptyList())
        private val a = Huzur.karisik(h.k, "a", h.ayet.size).map { "a" to it }; private val b = Huzur.karisik(h.k, "h", h.hadis.size).map { "h" to it }; private val d = Huzur.karisik(h.k, "d", dl.size).map { "d" to it }
        /** Sayfalar; sonuncusu çark. İyi hâlde ayetler bitince aynı sayfada hadise geçer */
        val sayfa: List<List<Pair<String, Int>>> = (if (h.iyi) listOf(a + b) else listOf(a, b, d)) + listOf(emptyList()); val yer = IntArray(sayfa.size); var cark = 0
        fun su(n: Int): Pair<String, Int> = sayfa[n][yer[n]]
        fun goruldu(n: Int) { val (t, i) = su(n); Huzur.goruldu(h.k, t, i, when (t) { "a" -> h.ayet.size; "h" -> h.hadis.size; else -> dl.size }) } }

    /** Her ekranda tek şey. Dokununca sıradaki ayet, ayetler bitince hadis, dua, en sonda yapılacaklar çarkı; yana kaydırınca doğrudan sıradaki sayfa. Not ve pano ⋯ içinde */
    private fun hal(h: Huzur.Hal, u: Dur = Dur(h), s0: Int = 0): Unit = ekran(.62f) { c ->
        geri = null; val sonu = u.sayfa.size - 1; val isler = h.yap + listOfNotNull(Huzur.HAL_ZIKIR[h.k]?.let { Zikirler.bul(it) }?.let { Huzur.Yap("Bu hâlin zikri", "zikir") }); lateinit var yana: Yana
        fun yaz(n: Int, k: LinearLayout) { if (n == sonu) {
                if (h.iyi) k.orta(h.soru, 27f) else k.orta("Şimdi ne yapmak istersin?", 21f, Hz.SOFT)
                val alt = hz("", 15.5f, Hz.SOFT).apply { gravity = Gravity.CENTER; minLines = 2 }; fun acikla(i: Int) { alt.text = Dil.t(isler[i].let { x -> if (x.iste == "zikir") Huzur.HAL_ZIKIR[h.k] ?: "" else if (x.ad == x.kisa) "" else x.ad }) }
                acikla(u.cark); k.addView(Cark(this, isler.map { it.kisa }, u.cark, "Seçenek", true, { i -> u.cark = i; acikla(i) }) { i -> buzz(); u.cark = i; isYap(isler[i], u, n) }, LinearLayout.LayoutParams(-1, dp(if (isler.size < 5) 190 else 270)).apply { topMargin = dp(10) }); k.addView(alt, LinearLayout.LayoutParams(-1, -2))
                if (Avlu.agirGecti() && !h.iyi) k.orta("Birkaç gündür ağır geçiyor gibi. Bunu yalnız taşıma: güvendiğin biriyle konuş; geçmiyorsa bir uzmana gitmek de tedbirdir.", 15.5f, Hz.INK, false, 14); return }
            val (t, i) = u.su(n); u.goruldu(n)
            when (t) { "a" -> { val x = h.ayet[i]; k.addView(hzAr(x.ar, boyAr(x.ar, 30f)).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(14)) }, LinearLayout.LayoutParams(-1, -2)); k.orta(x.meal, 23f); k.orta("${x.kaynak} · meâlen", 13.5f, Hz.SOFT, false, 10) }
                "h" -> { val (m, kay) = h.hadis[i]; k.orta("“$m”", 24f); k.orta(kay, 13.5f, Hz.SOFT, false, 12) }
                else -> { val d = u.dl[i]; val ar = DuaAr.of(d.title); if (ar.isNotEmpty()) k.addView(hzAr(ar, boyAr(ar, 28f)).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(12)) }, LinearLayout.LayoutParams(-1, -2)); if (d.okunus.isNotEmpty()) k.orta(d.okunus, 18f); k.orta(d.anlam, 15.5f, Hz.SOFT, false, 10); k.orta(d.kaynak, 13f, Hz.SOFT, false, 8)
                    k.sessiz("Ellerini aç") { avuc("Söyle.", "Acele yok.") { son() }; geri = { sessizBit(); hal(h, u, n) } } } }
            // ilk birkaç girişte nasıl ilerleneceği yazar, sonra kaybolur
            if (n == 0 && u.yer[0] == 0 && Db.flagInt("halIpucu") < 4) { Db.setFlagInt("halIpucu", Db.flagInt("halIpucu") + 1); k.orta("Dokun: sıradaki gelsin", 13.5f, Hz.ALTIN, false, 26) } }
        fun sirada() { val n = yana.sira; if (n == sonu) return; if (u.yer[n] < u.sayfa[n].size - 1) { buzz(); u.yer[n]++; yana.yenile() } else yana.git(n + 1) }
        fun daha() { val n = yana.sira; val m = ArrayList<Pair<String, () -> Unit>>()
            fun pano(y: String, k: String) { m += "Panoya koy" to { Avlu.panoyaKoy(this, "$y\n($k)") } }
            if (n != sonu) { val (t, i) = u.su(n); when (t) { "a" -> { val x = h.ayet[i]; if (x.not.isNotEmpty()) m += "Bu ayet hakkında" to { Pencere(this).setTitle(x.kaynak).setMessage(x.not).setPositiveButton("Tamam", null).show() }; pano(x.meal, x.kaynak) }
                "h" -> pano(h.hadis[i].first, h.hadis[i].second); else -> u.dl[i].let { pano("${it.okunus}\n\n${it.anlam}", it.kaynak) } } }
            if (h.iyi) m += "Bu hâlin duası" to { duaGoster(h.ad, u.dl, 0) { hal(h, u, n) } }
            if (n != 0) m += "Baştaki ayete dön" to { yana.git(0) }
            choose(h.ad, m.map { it.first }) { m[it].second() } }
        c.addView(FrameLayout(this).apply { addView(hz(h.ad, 17f, Hz.SOFT, true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, dp(48)))
            addView(hz("⋯", 24f, Hz.SOFT).apply { gravity = Gravity.CENTER; contentDescription = Dil.c("Daha fazlası"); setOnClickListener { buzz(); daha() } }, FrameLayout.LayoutParams(dp(56), dp(48), Gravity.RIGHT)) }, LinearLayout.LayoutParams(-1, -2))
        yana = Yana(this, sonu + 1, s0.coerceIn(0, sonu), { buzz(); daha() }, { sirada() }) { n, k -> yaz(n, k) }; c.addView(yana, LinearLayout.LayoutParams(-1, 0, 1f)) }

    /** Önerilen iş: telefonda açılan yer, bugün için niyet ya da telefonu bıraktıran sakin ekran */
    private fun isYap(y: Huzur.Yap, u: Dur, n: Int) { val h = u.h; when (y.iste) {
        "dua" -> { avuc("Söyle.", "Acele yok.") { son() }; geri = { sessizBit(); hal(h, u, n) } }
        "" -> birak(y) { hal(h, u, n) }
        "niyet" -> { ekran(.84f) { c -> c.bos(); c.orta(y.ad, 27f); c.orta("“${y.soz}”", 18f, Hz.SOFT, ust = 22); c.orta(y.kaynak, 13.5f, Hz.SOFT, false, 6); c.bos(); c.tus("Niyet ettim") { toast("Allah kolaylaştırsın."); finish() } }; geri = { hal(h, u, n) } }
        "zikir" -> Huzur.HAL_ZIKIR[h.k]?.let { Zikirler.bul(it) }?.let { z -> zikirTek(z) { hal(h, u, n) } }
        "dualar" -> duaGoster(h.ad, u.dl, 0) { hal(h, u, n) }
        "otur", "yaz", "dusun", "dinle", "gece" -> git(y.iste)
        else -> { Avlu.yap(this, y.iste); finish() } } }
    /** Telefonu bıraktıran ekran: kararır, tek cümle kalır; süre ve sayaç yok, bildirimler susar */
    private fun birak(y: Huzur.Yap, don: () -> Unit) { val r = sus(20)
        ekran(.93f) { c -> c.bos(); c.orta("“${y.soz}”", 25f); c.orta(y.kaynak, 13.5f, Hz.SOFT, false, 10); c.bos(.6f); c.orta(y.ad, 18f, Hz.ALTIN); c.orta("Telefonu bırak; burası bekler.", 15.5f, Hz.SOFT, false, 10); if (r.isNotEmpty()) c.orta(r, 13.5f, Hz.SOFT, false, 8); c.bos(); c.sessiz("Döndüm") { sessizBit(); son() } }
        geri = { sessizBit(); don() } }
    /** Kaynaklı dualar, tek tek; yalnız dua değişir */
    private fun duaGoster(baslik: String, l: List<Icerik.Item>, i0: Int, don: () -> Unit) {
        sessizBit(); var i = i0
        ekran(.74f, true, yer = "gok") { c -> c.addView(hz(baslik, 15f, Hz.ALTIN)); val ust = parca(); c.addView(ust, LinearLayout.LayoutParams(-1, -2))
            fun yaz() { val d = l[i % l.size]; ust.addView(hz(d.title, 26f, Hz.INK, true).apply { setPadding(0, dp(6), 0, dp(8)) }); duaMetni(ust, DuaAr.of(d.title), d.okunus, d.anlam, d.kaynak) }
            yaz(); val pano = "Panoya koy" to { val d = l[i % l.size]; Avlu.panoyaKoy(this, "${d.okunus}\n\n${d.anlam}\n(${d.kaynak})") }
            if (l.size > 1) c.baglar("Başka dua" to { i++; yenile(ust) { yaz() } }, pano) else c.baglar(pano)
            c.bos(); c.tus("Ellerini aç") { avuc("Söyle.", "Acele yok.") { son() }; geri = { duaGoster(baslik, l, i, don) } } }
        geri = { don() }
    }
    private fun duaMetni(c: LinearLayout, ar: String, okunus: String, anlam: String, kaynak: String) {
        if (ar.isNotEmpty()) c.addView(hzAr(ar, boyAr(ar, 28f)).apply { gravity = Gravity.RIGHT; setPadding(0, dp(8), 0, dp(8)) }, LinearLayout.LayoutParams(-1, -2))
        if (okunus.isNotEmpty()) c.addView(hz(okunus, 18.5f, Hz.INK, true).apply { setPadding(0, dp(8), 0, dp(4)) })
        c.addView(hz(anlam, 16f, Hz.SOFT).apply { setPadding(0, dp(4), 0, 0) }); c.addView(hz(kaynak, 13.5f, Hz.SOFT).apply { setPadding(0, dp(4), 0, dp(6)) })
    }
    /** Tek zikir: listede varsa sayısı da işler */
    private fun zikirTek(z: Zikirler.Z, don: () -> Unit): Unit { ekran(.88f, yer = "kosk") { c ->
        val nefes = NefesView(this)
        c.addView(FrameLayout(this).apply { addView(nefes, FrameLayout.LayoutParams(-1, -1)); contentDescription = Dil.c("${z.ad}, söyledikçe dokun")
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; addView(hzAr(z.ar, boyAr(z.ar, 33f)).apply { gravity = Gravity.CENTER }); orta(DuaAr.soyle(z.ad), 21f, ust = 8); orta(z.anlam, 15.5f, Hz.SOFT, false, 6); orta(z.kaynak, 13f, Hz.SOFT, false, 10); orta("söyledikçe dokun", 14f, Hz.SOFT, false, 18) }, FrameLayout.LayoutParams(-1, -1))
            setOnClickListener { buzz(); nefes.parla(); Zikirler.yeri(z.ad).let { if (it >= 0) Yol.addZikir(it, 1) } } }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (Zikirler.yeri(z.ad) < 0 || !Yol.on("zikir")) c.tus("Günlük zikrime ekle (${z.hedef})") { Zikirler.ekle(z.ad, z.hedef); if (!Yol.on("zikir")) Ahiret.ekle("zikir"); toast("Eklendi: Otur dediğinde sırası gelir"); zikirTek(z, don) } else c.sessiz("Günlük zikrinde · zikirlerimi düzenle") { git("zikirler") }; susKur(c) }
        geri = { sessizBit(); don() } }

    // ---------------------------------------------------------------- zikirlerim: ekle, çıkar, hedef

    private fun zikirler(): Unit = ekran(.76f, true) { c ->
        geri = null; c.addView(hz("Zikirlerim", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
        val l = Yol.zikirItems()
        l.forEachIndexed { i, (ad, n) -> c.satir(ad, "Günde $n") { choose(ad, listOf("Günlük sayıyı değiştir", "Listeden çıkar")) { w ->
            if (w == 0) choose("Günde kaç?", listOf("3", "10", "33", "100", "Kendim yazayım")) { k -> if (k < 4) { Zikirler.hedefKoy(i, listOf(3, 10, 33, 100)[k]); zikirler() } else ask("Günde kaç?", "$n") { t -> t.trim().toIntOrNull()?.let { Zikirler.hedefKoy(i, it) }; zikirler() } }
            else if (Zikirler.cikar(i)) zikirler() else toast("En az bir zikir kalsın") } } }
        c.cizgi(); c.bos(); c.tus("Zikir ekle") { zikirEkle() }
    }
    private fun zikirEkle(): Unit = ekran(.76f, true) { c -> geri = { zikirler() }
        c.addView(hz("Hangisini ekleyelim?", 28f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
        for (z in Zikirler.LIST) if (Zikirler.yeri(z.ad) < 0) c.satir(z.ad, "${z.anlam}\n${z.kaynak}") { Zikirler.ekle(z.ad, z.hedef); toast("Eklendi: günde ${z.hedef}"); zikirler() }
        c.satir("Kendi zikrimi yazayım", "") { ask("Zikir", "") { t -> if (t.isNotBlank()) { if (Zikirler.ekle(t, 33)) toast("Eklendi: günde 33") else toast("Bu zaten listende"); zikirler() } } }
        c.addView(hz("Sayı hadiste geçiyorsa oradan gelir; geçmiyorsa yalnız öneridir, değiştirebilirsin.", 13.5f, Hz.SOFT).apply { setPadding(0, dp(12), 0, 0) })
    }

    // ---------------------------------------------------------------- bugün: günün işleri, her biri tek dokunuş

    private var bugunde = false
    override fun onRestart() { super.onRestart(); if (bugunde) bugun() }
    private fun bugun(): Unit = ekran(.72f, true) { c ->
        geri = null; bugunde = true; c.addView(hz("Bugün", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
        c.satir("Bu yılki hedefim", Hedef.cumle.ifEmpty { "Yılı aya, haftaya, güne böl" }) { Avlu.yap(this, "hedef") }
        val niyet = Yol.niyet(); if (niyet.isNotEmpty()) c.satir("Bugünkü niyetin", niyet, false) {}
        val (biten, kalan) = Isler.liste().partition { Isler.bitti(it) }
        if (kalan.isEmpty()) { c.cizgi(); c.addView(hz(if (biten.isEmpty()) "Listende günlük bir iş yok. Aşağıdan ekleyebilirsin." else "Bugünkülerin hepsi tamam. Allah kabul etsin.", 18f, Hz.INK, true).apply { setPadding(0, dp(18), 0, dp(18)) }) }
        for (k in kalan) c.satir(Isler.AD[k] ?: k, Isler.durum(k)) { ac(k) }
        for (k in biten) { c.satir("${Isler.AD[k]}  ✓", "") { ac(k) }; c.getChildAt(c.childCount - 1).alpha = .5f }
        c.cizgi(); c.baglar("Listemi düzenle" to { startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "yol")) }, "Zikirlerim" to { git("zikirler") })
    }
    private fun ac(k: String) { if (k in setOf("kuran", "meal", "ezber")) { if (Isler.ac(this, k)) finish() } else isAc(k) { bugun() } }
    private fun isAc(k: String, don: () -> Unit) { bugunde = false; when (k) { "hadis" -> hadisIs(don); "arapca" -> arapcaIs(don); "kitap" -> kitapIs(don); else -> zikirIs(Isler.zikirSira(), don) }; geri = { sessizBit(); don() } }

    private fun hadisIs(don: () -> Unit): Unit = ekran(.74f, true) { c -> val h = Yol.hadisToday() ?: return@ekran
        c.addView(hz("Günün hadisi", 15f, Hz.ALTIN)); c.bos(); c.addView(hz(h.first, if (h.first.length > 260) 20f else 24f, Hz.INK, true).apply { setPadding(0, dp(14), 0, dp(10)) }); c.addView(hz(h.second, 14f, Hz.SOFT)); c.bos()
        c.baglar("Başka hadis" to { Yol.degistir("hadis"); isAc("hadis", don) }, "Panoya koy" to { Avlu.panoyaKoy(this, "${h.first}\n(${h.second})") }, "Paylaş" to { safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t("${h.first}\n— ${h.second}")), Dil.t("Paylaş"))) })
        isaret(c, "hadis", "Okudum", don) }
    private fun arapcaIs(don: () -> Unit): Unit = ekran(.74f, true) { c -> val (x, w) = Yol.arabicTodayFull()
        c.addView(hz("Günün Arapçası", 15f, Hz.ALTIN)); c.bos()
        c.addView(hzAr(x.ar, boyAr(x.ar, 36f)).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(8)) }, LinearLayout.LayoutParams(-1, -2)); c.orta(x.okunus, 21f); c.orta(x.anlam, 17f, Hz.SOFT, false, 8)
        if (x.ne.isNotEmpty()) c.orta("Ne zaman: ${x.ne}", 15.5f, Hz.ALTIN, false, 12); c.orta(x.yer, 13.5f, Hz.SOFT, false, 8)
        if (w.size > 1) { c.addView(View(this), LinearLayout.LayoutParams(1, dp(18))); for ((ar, tr) in w) { c.cizgi(); c.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5)); addView(hz(tr.ifEmpty { "—" }, 16f), LinearLayout.LayoutParams(0, -2, 1f)); addView(hzAr(ar, 23f)) }) } }
        c.bos(); val bil = Yol.bildiklerim()
        c.baglar(*listOfNotNull<Pair<String, () -> Unit>>("Bunu biliyorum" to { Yol.degistir("arapca", true); toast("Bir daha gelmez, yenisi geldi"); isAc("arapca", don) }, "Başka ifade" to { Yol.degistir("arapca"); isAc("arapca", don) },
            if (bil.isEmpty()) null else "Bildiklerim (${bil.size})" to { choose("Bildiklerim\nDokunduğun yeniden gelebilir.", bil.map { "${it.okunus} · ${it.anlam}" }) { Yol.bilmiyorum(bil[it]); isAc("arapca", don) } }).toTypedArray())
        isaret(c, "arapca", "Kullandım", don) }
    private fun isaret(c: LinearLayout, k: String, t: String, don: () -> Unit) {
        if (Yol.isOn(k)) c.sessiz("$t ✓ · geri al") { Yol.toggle(k); isAc(k, don) }
        else { c.tus(t) { Yol.toggle(k); toast("Allah kabul etsin"); don() }; if (k == "arapca") c.sessiz("Gün içinde kullanacağım") { Isler.sustur(k); don() } } }
    private fun kitapIs(don: () -> Unit): Unit = ekran(.74f, true) { c -> val ad = Yol.text("kitapAd"); val n = Yol.day().optInt("kitap")
        c.addView(hz("Kitap", 15f, Hz.ALTIN)); c.bos(); c.orta(ad.ifEmpty { "Hangi kitabı okuyorsun?" }, 27f); c.orta("Bugün $n / ${Yol.kitapGoal} sayfa", 16f, Hz.SOFT, false, 10); c.bos()
        c.baglar("+1 sayfa" to { Yol.addKitap(1); isAc("kitap", don) }, "+5" to { Yol.addKitap(5); isAc("kitap", don) }, "+10" to { Yol.addKitap(10); isAc("kitap", don) }, "Sayıyı yaz" to { ask("Bugün kaç sayfa okudun?", "$n") { t -> t.trim().toIntOrNull()?.let { Yol.addKitap(it - n) }; isAc("kitap", don) } }, "Kitabın adı" to { ask("Okuduğun kitap", ad) { Yol.setText("kitapAd", it.trim()); isAc("kitap", don) } })
        c.tus("Telefondaki kitaplarımı aç") { Avlu.yap(this, "kitap"); finish() } }
    /** Günlük zikir: dokundukça sayar, hedef dolunca titrer; kaldığı yerden sürer */
    private fun zikirIs(i: Int, don: () -> Unit) { val l = Yol.zikirItems(); val (ad, hedef) = l.getOrNull(i) ?: return don(); val z = DuaAr.zikirOf(ad)
        ekran(.88f, yer = "kosk") { c -> val nefes = NefesView(this); val say = hz("${Yol.day().optInt("z$i")} / $hedef", 17f, Hz.ALTIN).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0) }
            c.addView(FrameLayout(this).apply { addView(nefes, FrameLayout.LayoutParams(-1, -1)); contentDescription = Dil.c("$ad, söyledikçe dokun")
                addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; if (z != null) addView(hzAr(z.ar, boyAr(z.ar, 35f)).apply { gravity = Gravity.CENTER }); orta(DuaAr.soyle(ad), 23f, ust = 8); if (z != null) orta(z.anlam, 15.5f, Hz.SOFT, false, 4); addView(say); orta("söyledikçe dokun", 14f, Hz.SOFT, false, 6) }, FrameLayout.LayoutParams(-1, -1))
                setOnClickListener { buzz(); nefes.parla(); Yol.addZikir(i, 1); val n = Yol.day().optInt("z$i"); say.text = "$n / $hedef"; if (n == hedef) { handler.postDelayed({ buzz() }, 160); handler.postDelayed({ buzz() }, 340) } } }, LinearLayout.LayoutParams(-1, 0, 1f))
            if (l.size > 1) c.sessiz("Sıradaki: ${l[(i + 1) % l.size].first}") { zikirIs((i + 1) % l.size, don) }; susKur(c) }
        geri = { sessizBit(); don() } }

    // ---------------------------------------------------------------- gün sonu: bugün açan çiçekler

    /** Eksik söylenmez, puan yoktur; en çok bir nazik öneri */
    private fun gunSonu() { GunSonu.goruldu(); Avlu.donat(bahce, true); bahce.yuru(); val n = Avlu.cicek()
        ekran(.34f, true) { c ->
            geri = null; c.orta(GunSonu.bahceYazi(n), 29f, ust = 30)
            if (n > 0) c.orta(GunSonu.acanlar().joinToString("\n"), 18f, ust = 16) else c.orta("Kapı açık. Yatmadan bir “estağfirullah” da bir çiçektir.", 17f, Hz.SOFT, false, 14)
            c.bos()
            GunSonu.yolOneri()?.let { x -> c.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(10), dp(4))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(android.graphics.Color.argb(150, 10, 22, 30)); setStroke(dp(1), Hz.KENAR) }
                addView(hz(x.soru, 18f, Hz.INK, true).apply { setPadding(0, 0, dp(10), 0) }); val kart = this
                fun bitti(t: String) { kart.removeAllViews(); kart.addView(hz(t, 16f, Hz.SOFT).apply { setPadding(0, 0, 0, dp(12)) }) }
                addView(LinearLayout(context).apply { gravity = Gravity.RIGHT
                    addView(hz("Şimdi değil", 15f, Hz.SOFT).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(12), 0, dp(12), 0); setOnClickListener { buzz(); GunSonu.sustur(x.k); bitti("Peki.") } })
                    addView(hz(x.evet, 15.5f, Hz.ALTIN).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(12), 0, dp(12), 0); typeface = Typeface.create(Look.font, Typeface.BOLD); setOnClickListener { buzz(); x.yap(this@HuzurActivity); GunSonu.sustur(x.k, 5); bitti("Allah kolaylaştırsın.") } }) }, LinearLayout.LayoutParams(-1, -2))
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) }) }
            c.orta("Kabul Allah'tandır; bu yalnız sana bir hatırlatma.", 13.5f, Hz.SOFT, false)
            c.addView(View(this), LinearLayout.LayoutParams(1, dp(14))); c.tus("Elhamdülillah") { finish() }; c.sessiz("Bugünün işleri") { git("bugun") } } }

    // ---------------------------------------------------------------- diğer kapılar ve sayfayı düzenle

    private fun diger(): Unit = ekran(.7f, true) { c ->
        geri = null; c.addView(hz("Nereye?", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
        val alt = Avlu.simgeler()
        if ("bugun" !in alt) c.satir("Bugün", "Günün işleri: zikir, hadis, Arapça, Kur'an") { git("bugun") }
        if (Avlu.vakitNo() == 4) c.satir("Bahçem bugün", "Bugün açan çiçekler") { git("gunsonu") }
        c.satir("Bu yılki hedefim", Hedef.cumle) { Avlu.yap(this, "hedef"); finish() }
        for ((k, ad) in listOf("otur" to "Otur, zikret", "dua" to "Dua et", "kuran" to "Kur'an oku", "gece" to "Gece namazı", "dinle" to "Dinle", "dusun" to "Düşün", "yaz" to "Rabbine yaz", "kitap" to "Kitap oku")) if (k !in alt) c.satir(ad, "") { if (k == "kuran" || k == "kitap") { Avlu.yap(this, k); finish() } else git(k) }
        if (Avlu.halKip == 4) c.satir("Hâlime göre bir ayet", "") { val hl = Huzur.haller(Vakit.simdi()); choose("Kalbin nasıl?", hl.map { it.ad }) { Avlu.halYaz(hl[it].k); git("hal", hl[it].k) } }
        c.satir("Zikirlerim", "") { git("zikirler") }
        c.satir("Yazdıklarım", "") { git("defter") }
        c.satir("Dua defterim", "") { startActivity(Intent(this, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "defter")) }
        c.satir("Planım ve raporlarım", "") { planim() }
        c.satir("Sayfayı düzenle", "") { git("duzen") }; c.cizgi()
    }
    private fun planim(): Unit = ekran(.7f, true) { c -> geri = { diger() }
        c.addView(hz("Planım ve raporlarım", 28f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
        c.satir("Günün özeti", "Klasik sayfanın tamamı: namaz, kaza, ezber, oruç, haftanın önerisi") { Avlu.kayit(this); finish() }
        c.satir("Raporum", "Seriler, eksikler, tavsiyeler") { startActivity(Intent(this, RaporActivity::class.java)) }
        c.satir("Haftanın özeti", "") { startActivity(Intent(this, WeekActivity::class.java)) }
        if (Ahiret.done) c.satir("Planımı değiştir", "") { startActivity(Intent(this, AhiretActivity::class.java)); finish() }
        if (!Ahiret.done) c.satir("Ahiret Yolum'u bana göre kur", "Birkaç soru; ağır ağır artan bir plan") { startActivity(Intent(this, AhiretActivity::class.java)); finish() }; c.cizgi()
    }

    private fun LinearLayout.anahtar(t: String, s: String, on: Boolean, f: () -> Unit) { cizgi(); addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, dp(12)); contentDescription = Dil.c("$t, ${if (on) "açık" else "kapalı"}")
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(hz(t, 18.5f, Hz.INK, true)); if (s.isNotEmpty()) addView(hz(s, 14f, Hz.SOFT).apply { setPadding(0, dp(2), dp(8), 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(hz(if (on) "Açık" else "Kapalı", 15.5f, if (on) Hz.ALTIN else Hz.SOFT)); setOnClickListener { buzz(); f() } }) }
    /** Bahçenin bütün ayarları tek yerde. Gizlenen parça silinmez, kayıtta büyümeye devam eder */
    private var bahceAyarAcik = false
    private fun bahceAyar() { val sv = govde.getChildAt(0) as? ScrollView; val y = if (bahceAyarAcik) sv?.scrollY ?: 0 else 0
        Avlu.donat(bahce); bahce.simdi()
        ekran(.62f, true) { c ->
            geri = null; val kip = Avlu.bahceKip; c.addView(hz("Bahçe ayarları", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
            fun bayrak(t: String, s: String, k: String, d: Boolean = true) = c.anahtar(t, s, Db.flag(k, d)) { Db.setFlag(k, !Db.flag(k, d)); bahceAyar() }
            val ad = listOf("Yaptıkça büyüyen bahçe", "Sakin manzara", "Yalnız gök")
            c.satir("Görünüm", ad[kip]) { choose("Görünüm", ad) { Avlu.bahceKip = it; bahceAyar() } }
            bayrak("Güneş saate göre yürüsün", if (Db.hasLocation) "Güneş vaktinde doğar, akşam batar; gece ay çıkar" else "Konumun girilmemiş: doğuş ve batış yaklaşık saatle", "bhGunes")
            if (kip == 0) bayrak("Çiçekler", "Her amelin kendi çiçeği", "bhCicek")
            if (kip < 2) bayrak("Dere ve köprü", "", "bhDere")
            if (kip == 0) bayrak("Köşk", "", "bhKosk")
            bayrak("Kuşlar ve bulutlar", "", "bhCanli")
            bayrak("Geçen ayetler", "Yazılar çekilince bahçenin üstünden", "yvAyet")
            bayrak("Az hareket", "Su, ağaç, bulut ve kuşlar durur; pili korur", "bhAz", false)
            if (kip == 0) c.addView(hz("Gizlediğin parça silinmez; arkada büyümeye devam eder.", 13.5f, Hz.SOFT).apply { setPadding(0, dp(12), 0, dp(14)) })
            if (Bahce.geriAlinir) c.satir("Bahçemi geri getir", "Baştan başlamadan önceki hâli; bir gün içinde") { if (Bahce.geriAl()) toast("Bahçen geri geldi"); bahceAyar() }
            else c.satir("Baştan başla", "Yalnız bahçe sıfırlanır; kayıtların kalır") { Bahce.sor(this) { bahceAyar() } }
        }
        if (bahceAyarAcik) (govde.getChildAt(0) as? ScrollView)?.let { it.getChildAt(0).run { animate().cancel(); alpha = 1f }; it.post { it.scrollTo(0, y) } }; bahceAyarAcik = true
    }
    private fun duzen(): Unit = ekran(.76f, true) { c ->
        geri = null; c.addView(hz("Sayfayı düzenle", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(8)) })
        fun bayrak(t: String, s: String, k: String) = c.anahtar(t, s, Db.flag(k, true)) { Db.setFlag(k, !Db.flag(k, true)); duzen() }
        val nz = Yol.on("namaz")
        c.anahtar("Namaz", if (nz) "Vaktin sorusu, kalan süre, kaza ve namaz önerileri" else "Sorulmaz, kaza yazılmaz, namazla ilgili öneri çıkmaz", nz) {
            if (nz) Pencere(this).setTitle("Namaz takibi kapansın mı?").setMessage("Bu sayfada sorulmaz, süre ve namaz önerisi görünmez, kendiliğinden kaza yazılmaz. Kayıtların silinmez; istediğin zaman açarsın.\n\nEzan ve vakit bildirimleri kendi ayarında kalır.").setNegativeButton("Vazgeç", null).setPositiveButton("Kapat") { _, _ -> withParent("Namaz takibi kapansın mı?") { Yol.setFlag("namaz", false); duzen() } }.show()
            else { Yol.setFlag("namaz", true); Db.setFlagStr("kazaAutoFrom", Yol.dayKey(-1)); duzen() } }
        if (nz) c.satir("Kaza ve namaz ayarları", if (Yol.kazaMode != 2) "Kaza kendiliğinden yazılıyor" else "Kaza kendiliğinden yazılmıyor") { NamazAyar.menu(this) { duzen() } }
        c.satir("Karşılayan ayet", listOf("Sayfaya her girişte", "Günde bir kez", "Kapalı")[Avlu.kapiModu]) { choose("Karşılayan ayet", listOf("Sayfaya her girişte", "Günde bir kez", "Kapalı")) { Db.setFlagInt("yvKapi", it); duzen() } }
        c.satir("Hâlimi sor", Avlu.HAL_SOR[Avlu.halKip]) { choose("Kalbin nasıl, diye ne sıklıkla sorayım?\nSormadığım zaman ortada bir ayet durur.", Avlu.HAL_SOR) { Avlu.halKipYaz(it); duzen() } }
        c.anahtar("Ana sayfam bu olsun", "Ana ekran tuşu önce buraya getirir; bir daha basınca uygulamalarının olduğu ekran gelir", Gestures.action(Gestures.HOME) == Gestures.PAGE + MainActivity.P_YOL) { if (Gestures.action(Gestures.HOME) == Gestures.PAGE + MainActivity.P_YOL) { Gestures.set(Gestures.HOME, Gestures.NONE); Db.setFlag("ilkYol", false); duzen() } else Gestures.homeSec(this, Gestures.PAGE + MainActivity.P_YOL) { duzen() } }
        bayrak("Yazılar kendiliğinden çekilsin", "Sekiz saniye dokunmayınca. Boş yere dokunmak da çeker", "yvKaybol")
        bayrak("Geçen ayetler", "Yazılar çekilince bahçenin üstünden", "yvAyet")
        bayrak("Günün işini hatırlat", "Girişte tek iş: hadisin, Arapça ifaden, zikrin… Vaktin namazı bekliyorsa önce o sorulur", "yvIs")
        bayrak("Haftalık öneri", "Planına sırası gelince tek adım", "yvOneri")
        bayrak("Gün sonu", "Yatsıdan sonra bahçende bugün açanlar", "gsBahce")
        c.satir("Bahçe ayarları", "Görünüm, güneş, dere, köşk, çiçekler, baştan başla") { git("bahceAyar") }
        c.cizgi(); c.addView(hz("Alttaki simgeler (en çok yedi)", 15.5f, Hz.ALTIN).apply { setPadding(0, dp(24), 0, dp(6)) })
        val sec = Avlu.simgeler()
        for ((k, ad) in Avlu.SIMGE) if (k != "diger") c.anahtar(ad, "", k in sec) { if (k in sec) Avlu.simgeYaz(sec - k) else if (sec.size >= 7) { toast("En çok yedi. Önce birini kapat"); return@anahtar } else Avlu.simgeYaz(Avlu.SIMGE.keys.filter { it in sec || it == k }); duzen() }
        c.addView(hz("Kapattıkların \"Diğer\" içinde durur.", 13.5f, Hz.SOFT).apply { setPadding(0, dp(12), 0, 0) })
    }

    // ---------------------------------------------------------------- gece namazı

    private fun gece(): Unit = ekran(.74f, true, yer = "gok") { c ->
        geri = null; val x = Huzur.GECE[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % Huzur.GECE.size]
        c.addView(hz("Gece namazı", 30f, Hz.INK, true)); c.addView(hzAr(x.ar, boyAr(x.ar, 28f)).apply { gravity = Gravity.RIGHT; setPadding(0, dp(12), 0, dp(6)) }, LinearLayout.LayoutParams(-1, -2))
        c.addView(hz(x.meal, 21f, Hz.INK, true)); c.addView(hz("${x.kaynak} · meâlen", 13.5f, Hz.SOFT).apply { setPadding(0, dp(4), 0, dp(14)) })
        Vakit.saatler()?.let { t -> val son = t[0] - (t[0] + 1440 - t[4]) / 3; c.addView(hz("Gecenin son üçte biri ${String.format(java.util.Locale.US, "%02d:%02d", Math.floorMod(son, 1440) / 60, Math.floorMod(son, 1440) % 60)}'de başlar.", 16.5f)) }
        c.addView(hz("İki rekât yeter. Vitri henüz kılmadıysan en sona bırak. (Buhârî, Vitir 4)", 15f, Hz.SOFT).apply { setPadding(0, dp(6), 0, 0) })
        c.bos(); c.tus("Namaza duruyorum") { kiyam() }; c.sessiz("Önce biraz oturayım") { otur() }
    }
    private fun kiyam() { val r = sus(45); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ekran(.92f, yer = "gok") { c -> c.bos(); c.orta("Şimdi yalnız sen ve Rabbin.", 27f); if (r.isNotEmpty()) c.orta(r, 15.5f, Hz.SOFT, false, 14); c.bos()
            c.sessiz("Selam verdim") { Yol.edit { it.put("geceN", true); if (Yol.on("nafile") && Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 9) it.put("teheccud", true) }; avuc("Şimdi iste.", "Yok mu isteyen, vereyim; yok mu bağışlanma dileyen, bağışlayayım. (Buhârî, Teheccüd 14)") { son() } } }
        geri = { sessizBit(); gece() } }

    // ---------------------------------------------------------------- otur: zikir ve dua, sayısız

    private var vakitDoldu = false
    private fun otur(): Unit = ekran(.7f, yer = "kosk") { c ->
        geri = null; c.bos(); c.orta("Ne kadar kalabilirsin?", 28f)
        c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(26), 0, dp(22))
            for (d in listOf(5, 10, 20)) addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = KartPage.round(context, 44, 0, Hz.KENAR); contentDescription = Dil.c("$d dakika")
                addView(hz("$d", 25f, Hz.INK, true).apply { gravity = Gravity.CENTER }); addView(hz("dakika", 13f, Hz.SOFT).apply { gravity = Gravity.CENTER }); setOnClickListener { buzz(); basla(d) } }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { setMargins(dp(8), 0, dp(8), 0) }) })
        c.orta("Hedefine varınca ve vaktin dolunca telefon hafifçe titrer.", 15f, Hz.SOFT, false)
        if (Vakit.simdi() == 0) c.sessiz("Gece namazı kılacağım") { gece() }; c.sessiz("Zikirlerimi düzenle") { git("zikirler") }
        val sus = !Db.flag("oturSesli"); c.sessiz(if (sus) "Bildirimler sussun: evet" else "Bildirimler sussun: hayır") { Db.setFlag("susSor", true); Db.setFlag("oturSesli", sus); otur() }
        c.bos()
    }
    private fun basla(dk: Int) {
        rahat = sus(dk + 2)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); vakitDoldu = false
        bitis = System.currentTimeMillis() + dk * 60_000L; zikir(0)
    }
    private var bitis = 0L; private var rahat = ""
    private fun zikir(i: Int) {
        val l = Yol.zikirItems()
        if (i >= l.size) { avuc("Şimdi kendi duan.", "Kendi dilinle. Ailen, dostların, sana dua et diyenler, ümmet. Ellerini aç.") { son() }; return }
        val (ad, hedef) = l[i]; val z = DuaAr.zikirOf(ad)
        ekran(.88f, geriAd = "‹ Bitir", yer = "kosk") { c ->
            c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; for (k in 0..l.size) addView(View(context).apply { background = KartPage.round(context, 2, if (k <= i) Hz.ALTIN else Hz.CIZGI) }, LinearLayout.LayoutParams(0, dp(3), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) })
            val nefes = NefesView(this); val ip = hz("söyledikçe dokun", 14f, Hz.SOFT).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0) }
            c.addView(FrameLayout(this).apply { addView(nefes, FrameLayout.LayoutParams(-1, -1)); isClickable = true; contentDescription = Dil.c("$ad, söyledikçe dokun")
                if (i == 0 && rahat.isNotEmpty()) addView(hz(rahat, 14.5f, Hz.SOFT).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0); animate().alpha(0f).setStartDelay(9_000L).setDuration(1500).start() }, FrameLayout.LayoutParams(-1, -2))
                addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    if (z != null) addView(hzAr(z.ar, boyAr(z.ar, 35f)).apply { gravity = Gravity.CENTER })
                    addView(hz(DuaAr.soyle(ad), 23f, Hz.INK, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(4)) })
                    if (z != null) addView(hz(z.anlam, 15.5f, Hz.SOFT).apply { gravity = Gravity.CENTER }); addView(ip) }, FrameLayout.LayoutParams(-1, -1))
                setOnClickListener { buzz(); nefes.parla(); Yol.addZikir(i, 1); if (Yol.day().optInt("z$i") == hedef) { handler.postDelayed({ buzz() }, 160); handler.postDelayed({ buzz() }, 340); ip.text = "hedefine vardın; istersen devam et" } } }, LinearLayout.LayoutParams(-1, 0, 1f))
            val alt = c.sessiz(if (i < l.size - 1) "Sonrakine geç" else "Duaya geç") { zikir(i + 1) }
            if (!vakitDoldu) handler.postDelayed({ vakitDoldu = true; buzz(); alt.text = "Vaktin doldu · istersen kal, istersen geç" }, (bitis - System.currentTimeMillis()).coerceAtLeast(0L)) else alt.text = "Vaktin doldu · istersen kal, istersen geç"
        }
        geri = { sessizBit(); finish() }
    }
    /** Boş, sessiz ekran: eller açık, bildirimler susmuş */
    private fun avuc(t: String, s: String, amin: () -> Unit) { val r = sus(20); ekran(.76f, yer = "gok") { c ->
        c.addView(FrameLayout(this).apply { addView(NefesView(context), FrameLayout.LayoutParams(-1, -1)); addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; orta(t, 28f); orta(s, 16f, Hz.SOFT, false, 12); if (r.isNotEmpty()) orta(r, 14.5f, Hz.SOFT, false, 22) }, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        c.sessiz("Âmin") { Yol.edit { it.put("dua", true) }; sessizBit(); amin() }
    } }
    /** Bitince karanlık açılır: ışık yolda ufka yürür, bir çiçek açar */
    private fun son() { geri = null; val (h, k) = Huzur.SONRA[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % Huzur.SONRA.size]
        Avlu.donat(bahce, true); bahce.yuru()
        ekran(.12f, geriAd = "") { c -> c.orta("Allah kabul etsin.", 29f, ust = 46); c.orta("“$h”", 17.5f, ust = 16); c.orta(k, 13.5f, Hz.SOFT, false, 5); c.bos(); c.tus("Bir sayfa Kur'an oku") { Avlu.yap(this, "kuran"); finish() }; c.sessiz("Telefonu bırak, ya da avluya dön") { finish() } } }

    // ---------------------------------------------------------------- dua

    private var duaYer = 0
    private fun dua(): Unit = ekran(.66f, yer = "gok") { c -> geri = null
        c.secki("Ne için geldin?", Huzur.DUA.map { it.ad }, duaYer, { Huzur.DUA[it].soz }, { dua() }, {
        sessiz("Dua defterim") { startActivity(Intent(this@HuzurActivity, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "defter")) }
        sessiz("Bütün dualar") { startActivity(Intent(this@HuzurActivity, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")) }
        }) { duaYer = it; konu(Huzur.DUA[it]) } }
    private fun konu(k: Huzur.Konu) {
        sessizBit(); val ek = Huzur.dualar(Huzur.KONU_DUA[k.ad] ?: emptyList())
        val kisi = if (k.ad == "Dostlarım") Yol.people().let { l -> if (l.isEmpty()) null else l[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % l.size].name } else null
        ekran(.74f, true, yer = "gok") { c ->
            c.addView(hz(k.ad, 16f, Hz.ALTIN)); c.addView(hz(if (kisi != null) "Yâ Rabbi, $kisi kardeşime…" else k.soz, 27f, Hz.INK, true).apply { setPadding(0, dp(10), 0, dp(22)) })
            c.cizgi(); if (k.okunus.isNotEmpty()) c.addView(hz(k.okunus, 19f, Hz.INK, true).apply { setPadding(0, dp(16), 0, dp(6)) })
            c.addView(hz(k.anlam, 16f, Hz.SOFT).apply { setPadding(0, dp(6), 0, 0) }); c.addView(hz(k.kaynak, 13.5f, Hz.SOFT).apply { setPadding(0, dp(4), 0, dp(10)) })
            if (k.okunus.isNotEmpty()) c.baglar(*listOfNotNull(if (ek.isNotEmpty()) "Başka dualar (${ek.size})" to { duaGoster(k.ad, ek, 0) { konu(k) } } else null, "Panoya koy" to { Avlu.panoyaKoy(this, "${k.okunus}\n\n${k.anlam}\n(${k.kaynak})") }).toTypedArray())
            c.bos(); c.tus("Ellerini aç") { avuc("Söyle.", "Hangi dilde, nasıl söylersen söyle; O duyuyor.") { son() }; geri = { konu(k) } }; c.sessiz("Başka bir şey için") { dua() }
        }
        geri = { dua() }
    }

    // ---------------------------------------------------------------- dinle

    private fun dinle(): Unit = ekran(.72f, true, yer = "agac") { c ->
        geri = null; val l = Sesler.list(this)
        c.addView(hz("Dinle", 30f, Hz.INK, true)); c.addView(hz(if (l.isEmpty()) "Burası senin seslerin için: kendi zikrin, sevdiğin bir tilavet, bir sohbet. Dosya telefonda durur, internet gerekmez." else "Telefonu yüzüstü bırak, gözünü kapat.", 16f, Hz.SOFT).apply { setPadding(0, dp(6), 0, dp(14)) })
        for (f in l) { c.satir(Sesler.ad(f), "") { oynat(f) }; c.getChildAt(c.childCount - 1).setOnLongClickListener { buzz(); menu(f); true } }
        c.satir("Kendi sesini kaydet", "Telefonunun ses kaydedicisi açılır") {
            @Suppress("DEPRECATION") runCatching { startActivityForResult(Intent(android.provider.MediaStore.Audio.Media.RECORD_SOUND_ACTION), KAYIT) }.onFailure { toast("Bu telefonda ses kaydedici açılamadı. Kaydı başka uygulamada yapıp \"Ses dosyası ekle\" ile al") } }
        c.satir("Ses dosyası ekle", "MP3, M4A, OGG…") { @Suppress("DEPRECATION") runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), SES) }.onFailure { toast("Dosya seçici açılamadı") } }
        if (l.isNotEmpty()) c.addView(hz("Ad değiştirmek ya da silmek için basılı tut. Sesler kitaplarla birlikte yedeklenir.", 13f, Hz.SOFT).apply { setPadding(0, dp(12), 0, 0) })
    }
    private fun menu(f: File) = choose(Sesler.ad(f), listOf("Adını değiştir", "Sil")) { w ->
        if (w == 0) ask("Sesin adı", Sesler.ad(f)) { n -> if (n.isNotBlank()) { val y = File(f.parentFile, "${Sesler.temiz(n)}.${f.extension}"); if (y.exists() && y != f) toast("Bu adda bir ses var") else f.renameTo(y); dinle() } }
        else Pencere(this).setTitle("${Sesler.ad(f)} silinsin mi?").setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> f.delete(); dinle() }.show()
    }
    private fun oynat(f: File) {
        runCatching { cal?.release() }
        val m = runCatching { MediaPlayer().apply { setDataSource(f.path); prepare(); start() } }.getOrNull(); if (m == null) { toast("Bu ses açılamadı"); return }
        cal = m; val kapat = { runCatching { m.release() }; cal = null; dinle() }
        ekran(.84f) { c ->
            c.addView(FrameLayout(this).apply { addView(NefesView(context), FrameLayout.LayoutParams(-1, -1)); addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; orta(Sesler.ad(f), 27f) }, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f))
            lateinit var d: android.widget.TextView; d = c.sessiz("Duraklat") { runCatching { if (m.isPlaying) { m.pause(); d.text = "Devam et" } else { m.start(); d.text = "Duraklat" } } }
            c.sessiz(if (m.isLooping) "Tekrar: açık" else "Tekrar et") { m.isLooping = !m.isLooping; toast(if (m.isLooping) "Bitince baştan başlar" else "Bir kez çalar") }
        }
        geri = kapat; m.setOnCompletionListener { if (!isFinishing) { geri = null; kapat() } }
    }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rq: Int, rc: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(rq, rc, data)
        if (rq == Ozel.ISTEK) { if (rc == Activity.RESULT_OK) { Ozel.acildi(); defter() }; return }
        val u = data?.data ?: return; if (rc != Activity.RESULT_OK || (rq != SES && rq != KAYIT)) return
        val app = applicationContext
        Thread { val f = Sesler.ekle(app, u); runOnUiThread { if (!isFinishing) { toast(if (f == null) "Ses eklenemedi" else "Eklendi: ${Sesler.ad(f)}"); dinle(); if (f != null && rq == KAYIT) menu(f) } } }.start()
    }

    // ---------------------------------------------------------------- yatsıdan sonra: yarının niyeti

    private fun niyet(): Unit = ekran(.7f, true) { c ->
        val x = Huzur.KAPI.first { it.sure == 59 }; c.addView(hzAr(x.ar, 30f).apply { gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(6)) }, LinearLayout.LayoutParams(-1, -2)); c.orta(x.meal, 24f); c.orta("${x.kaynak} · meâlen", 13.5f, Hz.SOFT, false, 4)
        val b = Yol.niyet(Yol.day()); if (b.isNotEmpty()) c.orta("Bugünkü niyetin: $b", 16f, Hz.SOFT, false, 18)
        c.addView(hz("Yarın için tek bir şey", 15f, Hz.ALTIN).apply { setPadding(0, dp(26), 0, dp(6)) })
        fun sec(s: String) { Yol.edit(Yol.dayKey(-1)) { it.put("niyet", s); it.remove("niyetOk") }; Db.setFlagStr("niyetYarin", Gun.key(-1) + "|" + s.replace("|", " ")); toast("Yarın sabah karşına çıkacak. Hayırlı geceler"); finish() }
        for (s in (Hedef.adimlar("hafta").map { it.second } + (if (Yol.on("namaz")) listOf("Beş vakti vaktinde kılmak") else emptyList()) + listOf("Bir sayfa Kur'an okumak", "Telefonu yatak odasına almamak", "Annemi babamı aramak")).distinct().take(6)) c.satir(s, "") { sec(s) }
        c.satir("Kendim yazayım", "") { ask("Yarının niyeti", "") { if (it.isNotBlank()) sec(it.trim()) } }
    }

    // ---------------------------------------------------------------- düşün: konu seç, sorular tek tek gelir

    private var dusunYer = 0
    private fun dusun(): Unit = ekran(.66f, yer = "dere") { c ->
        geri = null; val agir = Avlu.agirGecti(); val gun = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val gunluk = run { val l = if (agir) Huzur.DUSUN.filterNot { it.contains("Kabre") || it.contains("ömrün") || it.contains("Yarın sorulsa") } else Huzur.DUSUN
            Huzur.Tefekkur("gun", "Günün sorusu", l, null) }
        // ağır geçen günlerde ölüm konusu öne çıkmaz
        val l = listOf(gunluk) + Huzur.TEFEKKUR.filter { !agir || it.k != "olum" }; fun sira(t: Huzur.Tefekkur) = if (t.k == "gun") gun else Db.flagInt("dus_${t.k}")
        c.secki("Ne düşünelim?", l.map { it.ad }, dusunYer.coerceIn(l.indices), { l[it].let { t -> t.soru[sira(t) % t.soru.size].substringBefore("\n(") } }, { dusun() }) { dusunYer = it; konuDusun(l[it], sira(l[it])) }
    }
    private fun konuDusun(t: Huzur.Tefekkur, bas: Int) {
        var i = bas
        ekran(.78f, true, yer = "dere") { c ->
            c.addView(hz(t.ad, 15.5f, Hz.ALTIN))
            t.ayet?.let { x -> c.addView(hzAr(x.ar, boyAr(x.ar, 26f)).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(4)) }, LinearLayout.LayoutParams(-1, -2)); c.orta(x.meal, 17f, Hz.SOFT); c.orta("${x.kaynak} · meâlen", 13f, Hz.SOFT, false, 4) }
            t.hadis?.let { (m, k) -> c.orta("“$m”", 17f, Hz.SOFT, ust = 12); c.orta(k, 13f, Hz.SOFT, false, 4) }
            c.bos(); val orta = parca(); c.addView(orta, LinearLayout.LayoutParams(-1, -2))
            fun yaz() { val s = t.soru[i % t.soru.size]; orta.orta(s.substringBefore("\n("), if (s.length > 120) 23f else 28f); if (s.contains("\n(")) orta.orta(s.substringAfter("\n(").removeSuffix(")"), 13f, Hz.SOFT, false, 8) }
            yaz(); c.bos()
            c.tus("Başka soru") { i++; if (t.k != "gun") Db.setFlagInt("dus_${t.k}", (i) % t.soru.size); yenile(orta) { yaz() } }
            c.sessiz("Yazmak istiyorum") { git("yaz", t.soru[i % t.soru.size].substringBefore("\n(")) }
            // yarım dakika kalan tefekkür etmiş sayılır; kimse saymaz, bahçede bir çiçek açar
            handler.postDelayed({ Yol.edit { it.put("tefekkur", true) } }, 30_000L)
        }
        geri = { dusun() }
    }

    // ---------------------------------------------------------------- yaz

    private fun oku(): JSONArray = runCatching { JSONArray(Yol.text("avluDefter", "[]")) }.getOrDefault(JSONArray())
    private fun yaz(soru: String): Unit = ekran(.72f, yer = "agac") { c ->
        c.addView(hz(soru.ifEmpty { "Rabbine yaz" }, if (soru.isEmpty()) 30f else 23f, Hz.INK, true)); val alt = hz("Yalnız bu telefonda ve kendi yedeğinde durur. Yazıp silmek de olur.", 15f, Hz.SOFT).apply { setPadding(0, dp(6), 0, dp(12)) }; c.addView(alt); c.cizgi()
        val et = EditText(this).apply { background = null; hint = Dil.c("Yâ Rabbi…"); setHintTextColor(Hz.KENAR); setTextColor(Hz.INK); typeface = Typeface.SERIF; textSize = 20f * Look.scale; gravity = Gravity.TOP or Gravity.START; setLineSpacing(0f, 1.25f); setPadding(0, dp(14), 0, dp(14))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; setText(Db.flagStr("avluTaslak")) }
        yazEt = et; c.addView(et, LinearLayout.LayoutParams(-1, 0, 1f))
        c.tus("Sakla") { val t = et.text.toString().trim(); if (t.isEmpty()) { toast("Önce bir cümle yaz"); return@tus }
            Yol.setText("avluDefter", oku().put(JSONObject().put("d", Yol.dayKey()).put("s", soru).put("t", t)).toString()); Yol.edit { it.put("yazdi", true) }; et.setText(""); Db.setFlagStr("avluTaslak", ""); yazEt = null; toast("Saklandı"); finish() }
        c.sessiz("Sil, içimden çıksın") { et.animate().alpha(0f).setDuration(1400).withEndAction { et.setText(""); et.alpha = 1f; Db.setFlagStr("avluTaslak", ""); alt.text = "Silindi. O zaten biliyor." }.start() }
    }
    private var yazEt: EditText? = null
    override fun onPause() { yazEt?.let { Db.setFlagStr("avluTaslak", it.text.toString()) }; super.onPause() }

    private fun defter(): Unit = ekran(.78f, true, yer = "agac") { c ->
        if (Ozel.kilitli(this)) { c.addView(hz("Yazdıklarım", 30f, Hz.INK, true)); c.bos(); c.orta("Kilitli.", 22f, Hz.SOFT); c.bos(); c.tus("Kilidi aç") { Ozel.kilitAc(this) }; return@ekran }
        val l = oku(); c.addView(hz("Yazdıklarım", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(10)) })
        if (l.length() == 0) c.addView(hz("Henüz bir şey saklamadın.", 16f, Hz.SOFT)) else for (i in l.length() - 1 downTo 0) { val o = l.getJSONObject(i)
            val g = runCatching { java.text.SimpleDateFormat("d MMMM yyyy", Dil.yerel).format(java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(o.optString("d"))!!) }.getOrDefault("")
            c.cizgi(); c.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, dp(14)); addView(hz(g, 13.5f, Hz.ALTIN)); o.optString("s").takeIf { it.isNotEmpty() }?.let { addView(hz(it, 14.5f, Hz.SOFT)) }; addView(hz(o.optString("t"), 18f, Hz.INK, true).apply { setPadding(0, dp(4), 0, 0) })
                setOnLongClickListener { buzz(); Pencere(context).setTitle("Bu yazı silinsin mi?").setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> val y = oku(); y.remove(i); Yol.setText("avluDefter", y.toString()); defter() }.show(); true } }) }
        c.addView(hz("Silmek için basılı tut.", 13f, Hz.SOFT).apply { setPadding(0, dp(8), 0, 0); if (l.length() == 0) visibility = View.GONE }); c.sessiz("Yeni yaz") { git("yaz") }
    }
}
