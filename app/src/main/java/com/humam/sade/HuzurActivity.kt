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
        bahce = BahceView(this).apply { Avlu.donat(this); goster(v) }; govde = FrameLayout(this)
        setContentView(FrameLayout(this).apply { addView(bahce, FrameLayout.LayoutParams(-1, -1)); addView(govde, FrameLayout.LayoutParams(-1, -1)) })
        val m = intent.getStringExtra(M) ?: "otur"
        if (m == "yaz" || m == "defter") window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)     // son uygulamalar resminde görünmesin
        when (m) { "hal" -> hal(Huzur.hal(intent.getStringExtra(K) ?: "") ?: Huzur.HAL[0]); "dua" -> dua(); "dinle" -> dinle(); "dusun" -> dusun(0); "yaz" -> yaz(intent.getStringExtra(K) ?: ""); "defter" -> defter(); "niyet" -> niyet(); else -> otur() }
    }
    override fun onBack() { geri?.let { geri = null; it(); return }; finish() }
    override fun finish() { super.finish(); @Suppress("DEPRECATION") overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out) }
    override fun onDestroy() { sessizBit(); runCatching { cal?.release() }; cal = null; super.onDestroy() }
    private fun sessizBit() { if (susturdum) { susturdum = false; if (Db.silenceActive) Policy.endSilence() } }

    // ---- ortak parçalar
    private fun ekran(koyu: Float, kaydir: Boolean = false, geriAd: String = "‹ Geri", f: (LinearLayout) -> Unit) {
        handler.removeCallbacksAndMessages(null)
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

    // ---------------------------------------------------------------- hâl

    private fun hal(h: Huzur.Hal, i: Int = Calendar.getInstance().get(Calendar.DAY_OF_YEAR), j: Int = i): Unit = ekran(.62f, true) { c ->
        val x = h.ayet[i % h.ayet.size]; val (hm, hk) = h.hadis[j % h.hadis.size]
        c.addView(hz(h.ad, 30f, Hz.INK, true))
        c.addView(hzAr(x.ar, boyAr(x.ar, 28f)).apply { gravity = Gravity.RIGHT; setPadding(0, dp(14), 0, dp(6)) }, LinearLayout.LayoutParams(-1, -2))
        c.addView(hz(x.meal, 22f, Hz.INK, true)); c.addView(hz("${x.kaynak} · meâlen", 13.5f, Hz.SOFT).apply { setPadding(0, dp(4), 0, 0) })
        if (x.not.isNotEmpty()) c.addView(hz(x.not, 15f, Hz.SOFT).apply { setPadding(0, dp(8), 0, 0) })
        c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL
            fun k(s: String, f: () -> Unit) = addView(hz(s, 15f, Hz.ALTIN).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(46); setPadding(0, 0, dp(24), 0); setOnClickListener { buzz(); f() } })
            k("Başka ayet") { hal(h, i + 1, j + 1) }; k("Panoya koy") { Avlu.panoyaKoy(this@HuzurActivity, "${x.meal}\n(${x.kaynak})") } })
        c.addView(hz("“$hm”", 18f, Hz.INK, true).apply { setPadding(0, dp(12), 0, dp(3)) }); c.addView(hz(hk, 13.5f, Hz.SOFT))
        c.addView(hz("Şunlardan birini yap", 15f, Hz.ALTIN).apply { setPadding(0, dp(22), 0, dp(6)) })
        for (y in h.yap) c.satir(y.ad, "", y.iste.isNotEmpty()) { if (y.iste in setOf("otur", "dua", "yaz", "dusun", "dinle")) git(y.iste) else { Avlu.yap(this, y.iste); finish() } }
        if (Avlu.agirGecti()) { c.cizgi(); c.addView(hz("Birkaç gündür ağır geçiyor gibi. Bunu yalnız taşıma: güvendiğin biriyle konuş; geçmiyorsa bir uzmana gitmek de tedbirdir.", 16f, Hz.INK).apply { setPadding(0, dp(16), 0, dp(8)) }) }
    }

    // ---------------------------------------------------------------- otur: zikir ve dua, sayısız

    private var vakitDoldu = false
    private fun otur(): Unit = ekran(.78f) { c ->
        geri = null; c.bos(); c.orta("Ne kadar kalabilirsin?", 28f)
        c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(26), 0, dp(22))
            for (d in listOf(5, 10, 20)) addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = KartPage.round(context, 44, 0, Hz.KENAR); contentDescription = "$d dakika"
                addView(hz("$d", 25f, Hz.INK, true).apply { gravity = Gravity.CENTER }); addView(hz("dakika", 13f, Hz.SOFT).apply { gravity = Gravity.CENTER }); setOnClickListener { buzz(); basla(d) } }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { setMargins(dp(8), 0, dp(8), 0) }) })
        c.orta("Zikirler senin listenden. Sayı görünmez; hedefine varınca ve vaktin dolunca telefon hafifçe titrer.", 15f, Hz.SOFT, false)
        val sus = !Db.flag("oturSesli"); c.sessiz(if (sus) "Bildirimler sussun: evet" else "Bildirimler sussun: hayır") { Db.setFlag("oturSesli", sus); otur() }
        c.bos()
    }
    private fun basla(dk: Int) {
        if (!Db.flag("oturSesli") && !Db.silenceActive) runCatching { Policy.startSilence(dk + 2, false); susturdum = true }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); vakitDoldu = false
        bitis = System.currentTimeMillis() + dk * 60_000L; zikir(0)
    }
    private var bitis = 0L
    private fun zikir(i: Int) {
        val l = Yol.zikirItems()
        if (i >= l.size) { avuc("Şimdi kendi duan.", "Kendi dilinle. Ailen, dostların, sana dua et diyenler, ümmet. Ellerini aç.") { sessizBit(); son() }; return }
        val (ad, hedef) = l[i]; val z = DuaAr.zikirOf(ad)
        ekran(.8f, geriAd = "‹ Bitir") { c ->
            c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; for (k in 0..l.size) addView(View(context).apply { background = KartPage.round(context, 2, if (k <= i) Hz.ALTIN else Hz.CIZGI) }, LinearLayout.LayoutParams(0, dp(3), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) })
            val nefes = NefesView(this); val ip = hz("söyledikçe dokun", 14f, Hz.SOFT).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0) }
            c.addView(FrameLayout(this).apply { addView(nefes, FrameLayout.LayoutParams(-1, -1)); isClickable = true; contentDescription = "$ad, söyledikçe dokun"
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
    /** Boş, sessiz ekran: eller açık */
    private fun avuc(t: String, s: String, amin: () -> Unit) = ekran(.84f) { c ->
        c.addView(FrameLayout(this).apply { addView(NefesView(context), FrameLayout.LayoutParams(-1, -1)); addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; orta(t, 28f); orta(s, 16f, Hz.SOFT, false, 12) }, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        c.sessiz("Âmin") { Yol.edit { it.put("dua", true) }; amin() }
    }
    /** Bitince karanlık açılır: ışık yolda ufka yürür, bir çiçek açar */
    private fun son() { geri = null; val (h, k) = Huzur.SONRA[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % Huzur.SONRA.size]
        bahce.cicekler(Avlu.cicek(), true); bahce.yuru()
        ekran(.12f, geriAd = "") { c -> c.orta("Allah kabul etsin.", 29f, ust = 46); c.orta("“$h”", 17.5f, ust = 16); c.orta(k, 13.5f, Hz.SOFT, false, 5); c.bos(); c.tus("Bir sayfa Kur'an oku") { Avlu.yap(this, "kuran"); finish() }; c.sessiz("Telefonu bırak, ya da avluya dön") { finish() } } }

    // ---------------------------------------------------------------- dua

    private fun dua(): Unit = ekran(.66f, true) { c ->
        geri = null; c.addView(hz("Kalbini aç", 30f, Hz.INK, true)); c.addView(hz("Ne için geldin? Hangi dilde, nasıl söylersen söyle; O duyuyor.", 16f, Hz.SOFT).apply { setPadding(0, dp(6), 0, dp(12)) })
        for (k in Huzur.DUA) c.satir(k.ad, "") { konu(k) }
        c.satir("Dua defterim", "Kimin için, ne için yazdıkların") { startActivity(Intent(this, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "defter")) }
        c.satir("Bütün dualar", "Sabah, akşam, hâller; kaynaklarıyla") { startActivity(Intent(this, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")) }
    }
    private fun konu(k: Huzur.Konu) {
        val kisi = if (k.ad == "Dostlarım") Yol.people().let { l -> if (l.isEmpty()) null else l[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % l.size].name } else null
        ekran(.74f, true) { c ->
            c.addView(hz(k.ad, 16f, Hz.ALTIN)); c.addView(hz(if (kisi != null) "Yâ Rabbi, $kisi kardeşime…" else k.soz, 27f, Hz.INK, true).apply { setPadding(0, dp(10), 0, dp(22)) })
            c.cizgi(); if (k.okunus.isNotEmpty()) c.addView(hz(k.okunus, 19f, Hz.INK, true).apply { setPadding(0, dp(16), 0, dp(6)) })
            c.addView(hz(k.anlam, 16f, Hz.SOFT).apply { setPadding(0, dp(6), 0, 0) }); c.addView(hz(k.kaynak, 13.5f, Hz.SOFT).apply { setPadding(0, dp(4), 0, dp(10)) })
            if (k.okunus.isNotEmpty()) c.addView(hz("Panoya koy", 15f, Hz.ALTIN).apply { minHeight = dp(46); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); Avlu.panoyaKoy(this@HuzurActivity, "${k.okunus}\n\n${k.anlam}\n(${k.kaynak})") } })
            c.bos(); c.tus("Ellerini aç") { avuc("Söyle.", "Ekranda bir şey yok. Acele de yok.") { son() }; geri = { konu(k) } }; c.sessiz("Başka bir şey için") { dua() }
        }
        geri = { dua() }
    }

    // ---------------------------------------------------------------- dinle

    private fun dinle(): Unit = ekran(.7f, true) { c ->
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
        for (s in (Hedef.adimlar("hafta").map { it.second } + listOf("Beş vakti vaktinde kılmak", "Bir sayfa Kur'an okumak", "Telefonu yatak odasına almamak", "Annemi babamı aramak")).distinct().take(6)) c.satir(s, "") { sec(s) }
        c.satir("Kendim yazayım", "") { ask("Yarının niyeti", "") { if (it.isNotBlank()) sec(it.trim()) } }
    }

    // ---------------------------------------------------------------- düşün

    private fun dusun(n: Int): Unit = ekran(.76f) { c ->
        // ağır geçen günlerde ölümü soran sorular çıkmaz
        val l = if (Avlu.agirGecti()) Huzur.DUSUN.filterNot { it.contains("Kabre") || it.contains("ömrün") || it.contains("Yarın sorulsa") } else Huzur.DUSUN
        val s = l[(Calendar.getInstance().get(Calendar.DAY_OF_YEAR) + n) % l.size]
        c.bos(); c.orta(s, 31f); val ip = c.orta("Cevap yazma. Bir dakika yalnız dur.", 15.5f, Hz.SOFT, false, 16); c.bos()
        val son = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; alpha = 0f; visibility = View.INVISIBLE; tus("Yazmak istiyorum") { git("yaz", s) }; sessiz("Başka soru") { dusun(n + 1) } }
        c.addView(son); handler.postDelayed({ buzz(); Yol.edit { it.put("tefekkur", true) }; ip.text = ""; son.visibility = View.VISIBLE; son.animate().alpha(1f).setDuration(1200).start() }, 60_000L)
        ip.setOnClickListener { son.visibility = View.VISIBLE; son.alpha = 1f }
    }

    // ---------------------------------------------------------------- yaz

    private fun oku(): JSONArray = runCatching { JSONArray(Yol.text("avluDefter", "[]")) }.getOrDefault(JSONArray())
    private fun yaz(soru: String): Unit = ekran(.72f) { c ->
        c.addView(hz(soru.ifEmpty { "Rabbine yaz" }, if (soru.isEmpty()) 30f else 23f, Hz.INK, true)); val alt = hz("Yalnız bu telefonda durur. Yazıp silmek de olur.", 15f, Hz.SOFT).apply { setPadding(0, dp(6), 0, dp(12)) }; c.addView(alt); c.cizgi()
        val et = EditText(this).apply { background = null; hint = "Yâ Rabbi…"; setHintTextColor(Hz.KENAR); setTextColor(Hz.INK); typeface = Typeface.SERIF; textSize = 20f * Look.scale; gravity = Gravity.TOP or Gravity.START; setLineSpacing(0f, 1.25f); setPadding(0, dp(14), 0, dp(14))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; setText(Db.flagStr("avluTaslak")) }
        yazEt = et; c.addView(et, LinearLayout.LayoutParams(-1, 0, 1f))
        c.tus("Sakla") { val t = et.text.toString().trim(); if (t.isEmpty()) { toast("Önce bir cümle yaz"); return@tus }
            Yol.setText("avluDefter", oku().put(JSONObject().put("d", Yol.dayKey()).put("s", soru).put("t", t)).toString()); Yol.edit { it.put("yazdi", true) }; et.setText(""); Db.setFlagStr("avluTaslak", ""); yazEt = null; toast("Saklandı"); finish() }
        c.sessiz("Sil, içimden çıksın") { et.animate().alpha(0f).setDuration(1400).withEndAction { et.setText(""); et.alpha = 1f; Db.setFlagStr("avluTaslak", ""); alt.text = "Silindi. O zaten biliyor." }.start() }
    }
    private var yazEt: EditText? = null
    override fun onPause() { yazEt?.let { Db.setFlagStr("avluTaslak", it.text.toString()) }; super.onPause() }

    private fun defter(): Unit = ekran(.76f, true) { c ->
        val l = oku(); c.addView(hz("Yazdıklarım", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(10)) })
        if (l.length() == 0) c.addView(hz("Henüz bir şey saklamadın.", 16f, Hz.SOFT)) else for (i in l.length() - 1 downTo 0) { val o = l.getJSONObject(i)
            val g = runCatching { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("tr")).format(java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(o.optString("d"))!!) }.getOrDefault("")
            c.cizgi(); c.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, dp(14)); addView(hz(g, 13.5f, Hz.ALTIN)); o.optString("s").takeIf { it.isNotEmpty() }?.let { addView(hz(it, 14.5f, Hz.SOFT)) }; addView(hz(o.optString("t"), 18f, Hz.INK, true).apply { setPadding(0, dp(4), 0, 0) })
                setOnLongClickListener { buzz(); Pencere(context).setTitle("Bu yazı silinsin mi?").setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> val y = oku(); y.remove(i); Yol.setText("avluDefter", y.toString()); defter() }.show(); true } }) }
        c.addView(hz("Silmek için basılı tut.", 13f, Hz.SOFT).apply { setPadding(0, dp(8), 0, 0); if (l.length() == 0) visibility = View.GONE }); c.sessiz("Yeni yaz") { git("yaz") }
    }
}
