package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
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

    fun ac(a: Activity, m: String, k: String = "") { iceriden = true; a.startActivity(Intent(a, HuzurActivity::class.java).putExtra(HuzurActivity.M, m).putExtra(HuzurActivity.K, k)); @Suppress("DEPRECATION") a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out) }
    fun kayit(a: Activity, sec: String = "") { iceriden = true; a.startActivity(Intent(a, KayitActivity::class.java).putExtra(KayitActivity.SEC, sec)) }
    fun sayfa(a: Activity, p: Int) { iceriden = false; if (a is MainActivity) a.sayfayaGit(p) else a.startActivity(Intent(a, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, p).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
    /** "Şunu yap" satırındaki iş */
    fun yap(a: Activity, iste: String) {
        a.buzz()
        when (iste) {
            "" -> Unit
            "kuran" -> { Db.setFlag("kuranPdf", false); QuranText.openMode = 0; sayfa(a, MainActivity.P_KURAN) }
            "hedef" -> { iceriden = true; a.startActivity(Intent(a, HedefActivity::class.java)) }
            "kitap" -> sayfa(a, MainActivity.P_OKU)
            "kayit" -> kayit(a)
            "ara" -> if (Yol.people().isNotEmpty()) kayit(a, "ilgi") else a.safeStart(Intent(Intent.ACTION_DIAL))
            "istihare" -> { Db.setFlagInt("ic_dua2", 3); a.startActivity(Intent(a, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "dua")) }
            else -> ac(a, iste)
        }
    }

    /** Sayfanın kendi içinden bir yere gidildi: dönüşte ayet yeniden karşılamaz */
    var iceriden = false
    /** Hâl sorusu ne sıklıkla: 0 her girişte · 1 her vakit bir kez · 2 günde en çok üç · 3 günde bir · 4 hiç */
    val HAL_SOR = listOf("Sayfaya her girişte", "Her vakit bir kez", "Günde en çok üç kez", "Günde bir kez", "Hiç sorma")
    val halKip: Int get() = if (Db.flagStr("yvHal").isEmpty()) 1 else Db.flagInt("yvHalKip").coerceIn(0, 4)
    /** Karttaki soru: her girişte sıradaki */
    val SORU = listOf("Ne hâldeyim?", "Nasılsın?", "Kalbin nasıl?", "İçinden ne geçiyor?", "Bugün nasıl geçiyor?")
    fun halKipYaz(k: Int) { Db.setFlagStr("yvHal", "1"); Db.setFlagInt("yvHalKip", k) }
    /** Bugün hangi vakitlerde soruldu (gün imsakla döner) */
    private fun halSorulan(): List<Int> { val p = Db.flagStr("yvHalSor").split('|'); return if (p.size == 2 && p[0] == Yol.dayKey()) p[1].split(',').mapNotNull { it.toIntOrNull() } else emptyList() }
    fun halSorulsun(v: Int): Boolean { val l = halSorulan(); return when (halKip) { 0 -> true; 1 -> v !in l; 2 -> v !in l && l.size < 3; 3 -> l.isEmpty(); else -> false } }
    fun halSoruldu(v: Int) { val l = halSorulan(); if (v !in l) Db.setFlagStr("yvHalSor", "${Yol.dayKey()}|${(l + v).joinToString(",")}") }
    /** Karşılayan ayet: 0 her girişte · 1 günde bir · 2 kapalı */
    val kapiModu: Int get() = Db.flagInt("yvKapi").coerceIn(0, 2)
    val kaybolur: Boolean get() = Db.flag("yvKaybol", true)
    val ayetGecer: Boolean get() = Db.flag("yvAyet", true)
    val oneri: Boolean get() = Db.flag("yvOneri", true)
    /** Alttaki simgeler: en çok yedi seçilir. İlk üçü ve "Diğer" altta, kalanı üst sırada */
    val SIMGE = linkedMapOf("otur" to "Otur", "dua" to "Dua", "kuran" to "Kur'an", "dusun" to "Düşün", "yaz" to "Yaz", "dinle" to "Dinle", "bugun" to "Bugün", "hedef" to "Hedefim", "gece" to "Gece", "kitap" to "Kitap", "diger" to "Diğer")
    /** "Bugün" gelmeden önce kendi simgelerini seçmiş olan: "Hedefim"in yerine geçer, yoksa boş yer varsa eklenir. Bir kez */
    private fun simgeTasi() { if (Db.flag("yvSimgeB")) return; Db.setFlag("yvSimgeB", true); val s = Db.flagStr("yvSimge"); if (s.isEmpty() || "bugun" in s) return
        val l = s.split(',').filter { it in SIMGE }; if ("hedef" in l) simgeYaz(l.map { if (it == "hedef") "bugun" else it }) else if (l.size < 7) simgeYaz(l + "bugun") }
    fun simgeler(): List<String> = Db.flagStr("yvSimge").also { simgeTasi() }.let { Db.flagStr("yvSimge") }.ifEmpty { "otur,dua,kuran,dusun,yaz,dinle,bugun" }.split(',').filter { it in SIMGE && it != "diger" }.take(7)
    fun simgeYaz(l: List<String>) = Db.setFlagStr("yvSimge", l.joinToString(",").ifEmpty { "-" })
    fun cizim(k: String) = when (k) { "dusun" -> "fikir"; "yaz" -> "pen"; "hedef" -> "yol"; "bugun" -> "gorev"; else -> k }
    /** İçinde bulunulan farz vakti (0 sabah … 4 yatsı); güneşle öğle arasında yok */
    fun vakitNo(): Int? { val t = Vakit.saatler() ?: return intArrayOf(4, 0, 1, 2, 3)[Vakit.simdi()]
        val c = Calendar.getInstance(); return vakitNo(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), t) }
    fun vakitNo(m: Int, t: IntArray): Int? = when { m < t[0] || m >= t[5] -> 4; m < t[1] -> 0; m < t[2] -> null; m < t[3] -> 1; m < t[4] -> 2; else -> 3 }

    /** O gün yapılanlar; sayı olarak hiçbir yerde yazmaz */
    fun cicek(o: org.json.JSONObject = Yol.day()): Int = Bitki.AD.indices.count { Bitki.yapti(it, o) }
    /** 0 büyüyen bahçe · 1 sakin manzara · 2 yalnız gök. Eski "Günün çiçekleri" kapalıysa sakin */
    var bahceKip: Int get() = Db.flagInt("bhKip").let { if (it == 0) (if (Db.flag("yvCicek", true)) 0 else 1) else (it - 1).coerceIn(0, 2) }; set(v) = Db.setFlagInt("bhKip", v + 1)
    val gunesli: Boolean get() = Db.flag("bhGunes", true)
    /** Bahçeyi kişinin seçtiği gibi hazırlar. Gizlenen parça kayıtta büyümeye devam eder */
    fun donat(b: BahceView, canlandir: Boolean = false) { val k = bahceKip; val g = if (k == 2) 0 else 4 or (if (Db.flag("bhDere", true)) 1 else 0) or (if (Db.flag("bhKosk", true)) 2 else 0)
        b.canliGok = Db.flag("bhCanli", true); b.azHareket = Db.flag("bhAz"); b.hal = (if (k == 0) Bahce.hal() else BahceHal.SAKIN).copy(gor = g); b.bitkiler(if (k == 0 && Db.flag("bhCicek", true)) Bitki.liste() else emptyList(), canlandir) }
    private val AGIR = setOf("daralmis", "huzursuz", "uzgun", "kaygili", "yalniz", "pisman")
    fun halYaz(k: String) { Yol.edit { it.put("hal", k) } }
    /** Son yedi günün en az dördü ağır geçtiyse yalnız ayet göstermek yetmez: birine açılması da önerilir */
    fun agirGecti(): Boolean = (0..6).count { Yol.day(Yol.dayKey(it)).optString("hal") in AGIR } >= 4

    /** Bugün ağır bir hâl seçilmiş ya da son günler ağır geçmiş: uyaran değil, yatıştıran ayetler */
    fun agirGun(): Boolean = Yol.day(Yol.dayKey()).optString("hal") in AGIR || agirGecti()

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

/**
 * Yeni Ahiret Yolum, tek ekran: girince bir ayet karşılar; sonra bir soru, dikey hâl çarkı, bu vaktin namazı ve birkaç simge.
 * Dokunulmayınca yazılar çekilir, bahçe kalır, üstünden yatıştıran ayetler geçer. Kayıtlar eski sayfayla ortaktır.
 */
class AvluPage(private val a: Activity) : YolSayfa {
    private val bahce = BahceView(a)
    private val icerik = FrameLayout(a)
    private val gecen = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(26), a.dp(58), a.dp(26), a.dp(20)); alpha = 0f }
    private val kok = object : FrameLayout(a) {
        // her dokunuş bekleme süresini baştan başlatır
        override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked != MotionEvent.ACTION_MOVE) { bahce.uyan(); zamanla() }; return super.dispatchTouchEvent(e) }
        override fun onDetachedFromWindow() { birak(); super.onDetachedFromWindow() }
    }.apply { addView(bahce, FrameLayout.LayoutParams(-1, -1)); addView(gecen, FrameLayout.LayoutParams(-1, -1)); addView(icerik, FrameLayout.LayoutParams(-1, -1)) }
    override val view: View = kok
    private var vakit = -1
    private var cark: Cark? = null
    private var kapi: View? = null
    private var ort: View? = null
    private var gorundu = false
    private var kapiAt = 0L
    /** Hâl sorusu bu girişte ekrana geldi: (vakit, ne zaman). Cevaplanınca ya da sayfadan çıkılınca sorulmuş sayılır */
    private var soruV = -1; private var soruAt = 0L; private var elleSor = false

    override fun holdsTouch(rawX: Float, rawY: Float) = false
    init { cicekDokun(); bahce.yazi(true, 0) }
    /** Çiçeğe dokununca hangi amelin olduğu söylenir */
    @android.annotation.SuppressLint("ClickableViewAccessibility") private fun cicekDokun() { bahce.setOnTouchListener { _, e -> val i = bahce.bul(e.x, e.y)
        if (e.actionMasked == MotionEvent.ACTION_UP && i != null && e.eventTime - e.downTime < 400) { a.buzz(); Bitki.liste().getOrNull(i)?.let { a.toast(Bitki.soz(i, it)) } }; i != null } }
    override fun focus(key: String) { if (key == "zikir") Avlu.ac(a, "otur") else Avlu.kayit(a, key) }

    override fun refresh() {
        Yol.init(a); val v = Vakit.simdi(); if (v != vakit) { vakit = v; cark = null }
        val once = bahce.cicek; Avlu.donat(bahce, gorundu); bahce.simdi(v); if (gorundu && bahce.cicek > once) bahce.yuru(); gorundu = true; bahce.uyan()
        if (ort != null) yaziGel(false)
        val iceriden = Avlu.iceriden; Avlu.iceriden = false; val ilk = Db.flagStr("kapiGun") != Db.today(); val now = System.currentTimeMillis()
        if (!iceriden && soruV >= 0 && now - soruAt > 4_000L) { Avlu.halSoruldu(soruV); soruV = -1 }
        if (!iceriden) { elleSor = false; if (now - soruDegis > 8_000L) { soruDegis = now; Db.setFlagInt("yvSoruNo", (Db.flagInt("yvSoruNo") + 1) % 1000); Db.setFlagInt("yvIsNo", (Db.flagInt("yvIsNo") + 1) % 10_000); isAcildi = false } }
        ciz(); zamanla()
        // içeriden dönüşte değil, sayfaya her girişte bir ayet karşılar
        if (kapi == null && Avlu.kapiModu != 2 && (ilk || (Avlu.kapiModu == 0 && !iceriden && now - kapiAt > 8_000L))) kapiAc(ilk)
    }

    private fun ciz() {
        icerik.removeAllViews(); isYer = null
        val c = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(8), a.dp(22), a.dp(8)); contentDescription = Dil.c("Bahçeyi gör"); setOnClickListener { yaziGit() }
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x260B1916, 0x330B1916, 0x590B1916, 0xD90B1916.toInt())) }
        icerik.addView(c, FrameLayout.LayoutParams(-1, -1))
        c.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL
            addView(a.hz(listOfNotNull(Vakit.AD[vakit], if (Yol.on("namaz")) Vakit.siradaki() else null).joinToString("  ·  "), 14.5f, Hz.SOFT), LinearLayout.LayoutParams(0, -2, 1f))
            addView(a.yardim("bahce").apply { setTextColor(Hz.SOFT) })
            addView(a.hz("⚙", 21f, Hz.SOFT).apply { contentDescription = Dil.c("Ahiret Yolum ayarı"); gravity = Gravity.CENTER; minWidth = a.dp(48); minHeight = a.dp(44); setOnClickListener { a.buzz(); ayar() } }) })
        if (!elleSor && !Avlu.halSorulsun(vakit)) { cark = null; soruV = -1; val g = neGelsin(); sakin(c); if (g == "is") isKarti() else serit(c, g); namaz(c); simgeler(c); return }
        if (soruV < 0) { soruV = vakit; soruAt = System.currentTimeMillis() }
        val l = Huzur.SORU[vakit]; val gun = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        c.addView(a.hz(l[gun % l.size], 26f, Hz.INK, true).apply { gravity = Gravity.CENTER; setPadding(a.dp(10), a.dp(12), a.dp(10), 0) }, LinearLayout.LayoutParams(-1, -2))
        val hl = Huzur.haller(vakit); val eski = cark?.sira ?: Huzur.ORTA
        val ck = Cark(a, hl.map { it.ad }, eski) { i -> a.buzz(); Avlu.halSoruldu(vakit); soruV = -1; elleSor = false; Avlu.halYaz(hl[i].k); Avlu.ac(a, "hal", hl[i].k) }; cark = ck
        // küçük ekranda da sığsın: çark kalan yerin içinde, en çok 250 dp
        c.addView(FrameLayout(a).apply { addView(ck, FrameLayout.LayoutParams(a.dp(270), a.dp(250), Gravity.CENTER)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        neGelsin().let { g -> if (g == "is") isSatiri(c) else serit(c, g) }; namaz(c); simgeler(c)
    }
    // ---------------------------------------------------------------- günün işi: aynı anda tek hatırlatma

    /** Hatırlatmadan bir iş açıldı: dönüşte hemen sıradaki sorulmaz, bir sonraki girişi bekler */
    private var isAcildi = false
    private var isYer: LinearLayout? = null
    private fun namazBekler(): Boolean { if (!Yol.on("namaz")) return false; val i = Avlu.vakitNo() ?: return false; val o = Yol.day(); return Ahiret.vakitOn(i) && !o.optBoolean("m$i") && !o.optBoolean("f$i") }
    /** Sıra: tanıtım, vaktin namazı (kendi satırında), günün işi; dört girişte bir de planın haftalık önerisi */
    private fun neGelsin(): String {
        if (!Db.flag("bahceTanit") && !Db.flag("yI_bahce")) return "tanit"
        val nz = namazBekler(); val no = Db.flagInt("yvIsNo"); val i = if (isAcildi) null else Isler.hatirla(vakit)
        if (Hedef.bekleyen() != null && (nz || i == null || no % 2 == 1)) return "plan"
        if (nz) return ""
        if (GunSonu.bekler()) return "gunsonu"
        return if (i != null && !(no % 4 == 3 && oneri() != null)) "is" else if (isAcildi) "" else "oneri"
    }
    private fun isAc(k: String) { isAcildi = true; Isler.ac(a, k) }
    /** Hâl kartının altındaki kart: ya soru ya işin kendisi */
    private fun isKarti(ayni: Boolean = false) {
        val yer = isYer ?: return; val (k, soru0) = Isler.hatirla(vakit) ?: return; val soru = soru0 && !ayni; val x = if (soru) null else Isler.kendisi(k)
        yer.removeAllViews()
        yer.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(12), a.dp(8), a.dp(2)); contentDescription = Dil.c("Günün işi: ${Isler.AD[k]}")
            background = GradientDrawable().apply { cornerRadius = a.dp(20).toFloat(); setColor(android.graphics.Color.argb(120, 10, 22, 30)); setStroke(a.dp(1), Hz.KENAR) }
            if (x != null) { if (x.first.isNotEmpty()) addView(a.hzAr(x.first, boyAr(x.first, 25f)).apply { gravity = Gravity.RIGHT; setPadding(0, 0, a.dp(12), a.dp(2)) }, LinearLayout.LayoutParams(-1, -2))
                addView(a.hz(x.second, 17f, Hz.INK, true).apply { setPadding(0, 0, a.dp(12), 0) }); addView(a.hz(x.third, 14f, Hz.SOFT).apply { setPadding(0, a.dp(3), a.dp(12), 0) }) }
            else addView(a.hz(Isler.soru(k), 18.5f, Hz.INK, true).apply { setPadding(0, 0, a.dp(12), 0) })
            val kart = this
            fun dugme(ad: String, on: Boolean, f: () -> Unit) = a.hz(ad, if (on) 15.5f else 14.5f, if (on) Hz.ALTIN else Hz.SOFT).apply { gravity = Gravity.CENTER; minHeight = a.dp(48); setPadding(a.dp(10), 0, a.dp(10), 0); if (on) typeface = Typeface.create(Look.font, Typeface.BOLD); setOnClickListener { a.buzz(); f() } }
            val baska = x != null && (k == "hadis" || k == "arapca")
            addView(LinearLayout(a).apply { gravity = Gravity.RIGHT
                addView(dugme("Bugün değil", false) { Isler.sustur(k); isAcildi = true; gitsin(kart) })
                if (baska) addView(dugme(if (k == "hadis") "Başka hadis" else "Biliyorum", false) { Yol.degistir(k, k == "arapca"); isKarti(ayni = true) })
                // kartta okunan hadis buradan işaretlenir; ayrıca sayfasını açmak gerekmez
                if (baska && k == "hadis") addView(dugme("Okudum", true) { if (!Yol.isOn("hadis")) Yol.toggle("hadis"); isAcildi = true; Avlu.donat(bahce, true); a.toast("Allah kabul etsin"); gitsin(kart) })
                else addView(dugme("Hazırım  ›", true) { isAc(k) }) }, LinearLayout.LayoutParams(-1, -2))
            setOnClickListener { a.buzz(); isAc(k) }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    /** Çark ekrandayken yer dar: tek satır */
    private fun isSatiri(c: LinearLayout) { val k = Isler.hatirla(vakit)?.first ?: return; lateinit var v: LinearLayout
        v = satirli(c, Isler.kisaSoru(k), { isAc(k) }, "Hazırım" to { isAc(k) }, "Bugün değil" to { Isler.sustur(k); isAcildi = true; gitsin(v) })
        v.setPadding(a.dp(14), a.dp(4), a.dp(4), a.dp(4)); v.background = GradientDrawable().apply { cornerRadius = a.dp(18).toFloat(); setColor(android.graphics.Color.argb(150, 10, 22, 30)) } }

    private var soruDegis = 0L
    /** Sorulmayan zamanlarda bulutların hizasında küçük bir kart durur; soru her girişte değişir, dokununca çark gelir */
    private fun sakin(c: LinearLayout) = c.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.TOP or Gravity.LEFT
        if (Avlu.halKip != 4) addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = a.dp(58); setPadding(a.dp(20), a.dp(8), a.dp(16), a.dp(8)); contentDescription = Dil.c("Hâlini seç")
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(20).toFloat(); setColor(android.graphics.Color.argb(120, 10, 22, 30)); setStroke(a.dp(1), Hz.KENAR) }
            addView(a.hz(Avlu.SORU[Db.flagInt("yvSoruNo").mod(Avlu.SORU.size)], 23f, Hz.INK, true)); addView(a.hz("›", 23f, Hz.ALTIN).apply { setPadding(a.dp(12), 0, 0, 0) })
            setOnClickListener { a.buzz(); elleSor = true; ciz(); belir(icerik, 500) }
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = a.dp(120) })
        addView(LinearLayout(a).apply { isYer = this }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(if (Avlu.halKip != 4) 12 else 120) })
    }, LinearLayout.LayoutParams(-1, 0, 1f))
    private fun belir(v: View, sure: Long = 700) { v.alpha = 0f; v.animate().alpha(1f).setDuration(sure).start() }

    // ---------------------------------------------------------------- yazıların çekilmesi ve geçen ayetler

    /** Sayfa gerçekten önde mi: yandaki sayfaya geçilmişse ya da uygulama arkadaysa değil */
    private fun gorunur(): Boolean { val r = android.graphics.Rect(); return kok.isShown && kok.windowVisibility == View.VISIBLE && kok.getGlobalVisibleRect(r) && r.width() > kok.width / 2 }
    private fun okuyucu() = (a.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true
    private val cekil = Runnable { if (kapi == null && ort == null && kok.hasWindowFocus() && gorunur() && Avlu.kaybolur && !okuyucu()) yaziGit() }
    private fun birak() { kok.removeCallbacks(cekil); kok.removeCallbacks(sonraki); kok.removeCallbacks(ayetKoy) }
    private fun zamanla() { kok.removeCallbacks(cekil); if (ort == null && kapi == null) kok.postDelayed(cekil, 8_000L) }

    private fun yaziGit() {
        if (ort != null || kapi != null) return
        bahce.uyan(); kok.removeCallbacks(cekil); icerik.animate().cancel()
        icerik.animate().alpha(0f).setDuration(900).withEndAction { if (ort != null) icerik.visibility = View.INVISIBLE }.start()
        ort = View(a).apply { contentDescription = Dil.c("Yazıları geri getir"); setOnClickListener { a.buzz(); yaziGel(true) } }.also { kok.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        gecenNo = (System.currentTimeMillis() / 60_000L % 100_000L).toInt(); gecenBas = System.currentTimeMillis()
        // önce bahçe kendi aydınlığında görünür; ayet gelirken gök yeniden koyulaşır
        bahce.yazi(false, 1_000); if (Avlu.ayetGecer) kok.postDelayed(sonraki, 1_800L)
    }
    private fun yaziGel(yavas: Boolean) {
        bahce.yazi(true, if (yavas) 700 else 0)
        ort?.let { kok.removeView(it) }; ort = null; kok.removeCallbacks(sonraki); kok.removeCallbacks(ayetKoy); gecen.animate().cancel(); gecen.animate().alpha(0f).setDuration(300).start()
        icerik.animate().cancel(); icerik.visibility = View.VISIBLE; if (yavas) belir(icerik, 500) else icerik.alpha = 1f; zamanla()
    }
    private var gecenNo = 0; private var gecenBas = 0L
    /** Sıradaki ayet önce sıraya girer, sonra gösterilir: animasyon yarıda kesilse de zincir kopmaz */
    private val sonraki: Runnable = object : Runnable {
        override fun run() {
            kok.removeCallbacks(this); kok.removeCallbacks(ayetKoy); if (ort == null) return
            val doldu = System.currentTimeMillis() - gecenBas > 180_000L
            // sayfa görünmüyor: kısa kısa bakar; uzarsa yazılar geri gelir, dönüşte boş bahçe kalmaz (pil)
            if (!gorunur()) { if (doldu) yaziGel(false) else kok.postDelayed(this, 2_000L); return }
            // üç dakika geçtiyse döngü durur, son ayet ekranda kalır
            if (doldu && gecen.childCount > 0) { gecen.animate().cancel(); gecen.alpha = 1f; return }
            val eskiVar = gecen.alpha > .02f; gecen.animate().cancel(); if (eskiVar) gecen.animate().alpha(0f).setDuration(1_200).start() else gecen.alpha = 0f
            gelen = Huzur.gecen(gecenNo++, Avlu.agirGun()); kok.postDelayed(ayetKoy, if (eskiVar) 1_250L else 0L)
            kok.postDelayed(this, (if (eskiVar) 1_250L else 0L) + if (gelen!!.meal.length > 90) 13_500L else 10_500L)
        }
    }
    private var gelen: Huzur.Ayet? = null
    private val ayetKoy = Runnable { val x = gelen ?: return@Runnable; if (ort == null) return@Runnable
        gecen.animate().cancel(); gecen.alpha = 0f; gecen.removeAllViews(); bahce.yazi(true, 1_200)
        gecen.addView(golge(a.hzAr(x.ar, boyAr(x.ar, 29f))).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
        gecen.addView(golge(a.hz(x.meal, 21f, Hz.INK, true)).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(8), 0, a.dp(5)) }, LinearLayout.LayoutParams(-1, -2))
        gecen.addView(golge(a.hz("${x.kaynak} · meâlen", 13f, Hz.INK)).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
        gecen.animate().alpha(1f).setDuration(1_300).start() }
    private fun golge(t: TextView) = t.apply { setShadowLayer(a.dp(6).toFloat(), 0f, 0f, 0xCC07110F.toInt()) }

    // ---------------------------------------------------------------- alt kısım

    private fun satirli(c: LinearLayout, t: String, dokun: (() -> Unit)?, vararg tus: Pair<String, () -> Unit>): LinearLayout = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = a.dp(50)
        addView(a.hz(t, 16f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; if (dokun != null) setOnClickListener { a.buzz(); dokun() } }, LinearLayout.LayoutParams(0, -2, 1f))
        tus.forEachIndexed { i, (s, f) -> addView(a.hz(s, 16f, if (i == 0) Hz.ALTIN else Hz.SOFT).apply { gravity = Gravity.CENTER; minHeight = a.dp(48); setPadding(a.dp(11), 0, a.dp(11), 0); if (i == 0) typeface = Typeface.create(Look.font, Typeface.BOLD); setOnClickListener { a.buzz(); f() } }) } }.also { c.addView(it, LinearLayout.LayoutParams(-1, -2)) }
    private fun gitsin(v: View) { v.animate().alpha(0f).setDuration(500).withEndAction { v.visibility = View.INVISIBLE }.start() }

    /** En çok bir satır: yarım kalan plan, yoksa Ahiret Yolum planının haftalık önerisi */
    private fun serit(c: LinearLayout, ne: String) {
        // bir kez: güncelleyene yenilik, yeni kurana ilk tanışma. Anlatım kendiliğinden açılmaz
        if (ne == "tanit") { lateinit var k: LinearLayout; val eski = Backup.gunSay(a) > 1
            c.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; contentDescription = Dil.c("Tanıtım kartı"); setPadding(a.dp(16), a.dp(12), a.dp(8), a.dp(2)); k = this
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(20).toFloat(); setColor(android.graphics.Color.argb(120, 10, 22, 30)); setStroke(a.dp(1), Hz.KENAR) }
                addView(a.hz(if (eski) "Bu sayfa yenilendi. Kısaca göstereyim mi?" else "Burası Ahiret Yolum. Kısaca göstereyim mi?", 16f))
                satirli(this, "", null, "Göster" to { Db.setFlag("bahceTanit", true); gitsin(k); Avlu.iceriden = true; AnlatimActivity.open(a, "bahce") }, "Gerek yok" to { Db.setFlag("bahceTanit", true); gitsin(k) }) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = a.dp(6) }); return }
        if (ne == "plan") { satirli(c, "Planın yarım kaldı", null, "Devam et" to { Avlu.iceriden = true; PlanYazActivity.open(a) }); return }
        if (ne == "gunsonu") { satirli(c, "Bugün bahçende neler açtı?", { Avlu.ac(a, "gunsonu") }, "Bakayım" to { Avlu.ac(a, "gunsonu") }); return }
        if (ne != "oneri") return
        val s = oneri() ?: return
        lateinit var v: LinearLayout
        val evet = { val ok = { Ahiret.accept(s); a.toast("Planın güncellendi"); gitsin(v) }; if (s.up) ok() else a.withParent("Plan hafiflesin mi?") { ok() } }
        v = satirli(c, s.title, { Pencere(a).setTitle(s.title).setMessage("${s.body}\n\n“${s.soz.first}”\n(${s.soz.second})").setNegativeButton("Şimdi değil") { _, _ -> Ahiret.reject(s.id); gitsin(v) }.setPositiveButton("Evet") { _, _ -> evet() }.show(); Unit },
            "Evet" to evet, "Şimdi değil" to { Ahiret.reject(s.id); gitsin(v) })
    }

    private fun oneri(): Ahiret.Sug? { if (!Avlu.oneri) return null
        val s = runCatching { Ahiret.suggestion() }.getOrNull() ?: return null
        return if (!Yol.on("namaz") && (s.id.startsWith("lvl") || s.id.drop(1) in setOf("sunnet", "tesbihat", "nafile") || s.id.drop(3) in setOf("sunnet", "tesbihat", "nafile"))) null else s }

    /** Yalnız içinde bulunulan vakit sorulur; cevap yerinde değişir, sayfa kaymaz */
    private fun namaz(c: LinearLayout) {
        if (!Yol.on("namaz")) return
        val i = Avlu.vakitNo() ?: return; val o = Yol.day()
        if (!Ahiret.vakitOn(i) || o.optBoolean("m$i") || o.optBoolean("f$i")) return
        val yer = FrameLayout(a).apply { setPadding(a.dp(16), 0, a.dp(5), 0); background = GradientDrawable().apply { cornerRadius = a.dp(20).toFloat(); setColor(0xA60A161E.toInt()); setStroke(a.dp(1), Hz.KENAR) } }; c.addView(yer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(6); bottomMargin = a.dp(6) })
        fun soru() { yer.removeAllViews(); val k = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; yer.addView(k)
            satirli(k, "${listOf("Sabahı", "Öğleyi", "İkindiyi", "Akşamı", "Yatsıyı")[i]} kıldın mı?", null, "Kıldım" to {
                val d = Yol.day(); if (d.optBoolean("q$i")) Yol.unKaza(Yol.dayKey(), i) else if (!d.optBoolean("f$i")) Yol.toggle("f$i"); Koc.markPrayed()
                Avlu.donat(bahce, true); bahce.yuru(); isYer?.let { if (neGelsin() == "is") { isKarti(); belir(it, 1200) } }; yer.removeAllViews(); val m = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; yer.addView(m)
                satirli(m, "Allah kabul etsin.", null, "Geri al" to { if (Yol.day().optBoolean("f$i")) Yol.toggle("f$i"); Avlu.donat(bahce); isYer?.removeAllViews(); soru() }); belir(m) }) }
        soru()
    }

    private fun simgeler(c: LinearLayout) { val l = Avlu.simgeler(); for (sira in listOf(l.drop(3), l.take(3) + "diger")) if (sira.isNotEmpty()) c.addView(LinearLayout(a).apply {
        for (k in sira) addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; minimumHeight = a.dp(60); val ad = Avlu.SIMGE[k] ?: k; contentDescription = Dil.c(ad)
            addView(android.widget.ImageView(a).apply { setImageDrawable(ToolIcon(a, Avlu.cizim(k)).apply { color = Hz.INK }) }, LinearLayout.LayoutParams(a.dp(25), a.dp(25)))
            addView(a.hz(ad, 13.5f, Hz.SOFT).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, a.dp(4), 0, 0) }); setOnClickListener { Avlu.yap(a, k) } }, LinearLayout.LayoutParams(0, -2, 1f))
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(2) }) }

    // ---------------------------------------------------------------- kapı: girerken karşılayan ayet

    private fun kapiAc(ilk: Boolean) {
        val no = Db.flagInt("kapiNo"); Db.setFlagInt("kapiNo", (no + 1) % 100_000)
        // ağır geçen günlerde uyaran değil, yatıştıran ayet karşılar
        val l = if (Avlu.agirGun()) Huzur.GECEN else Huzur.KAPI
        val ay = l[no % l.size]; var i = 0; val adim = 1
        val ic = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(26), a.dp(58), a.dp(26), a.dp(20)) }
        fun ciz(n: Int) {
            ic.removeAllViews(); val x = ay
            if (n < 2) ic.addView(golge(a.hzAr(x.ar, boyAr(x.ar, 36f))).apply { gravity = Gravity.CENTER })
            ic.addView(golge(a.hz(if (n < 2) x.meal else Hedef.cumle.ifEmpty { "${Hedef.yil()} senesinde nasıl bir kul olmak istiyorsun?" }, 26f, Hz.INK, true)).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(8), 0, a.dp(8)) })
            ic.addView(golge(a.hz(if (n < 2) x.kaynak + " · meâlen" else if (Hedef.cumle.isEmpty()) "\"Bu yılki hedefim\" sayfasında yazabilirsin" else "Kendi sözün", 14f, Hz.INK)).apply { gravity = Gravity.CENTER })
        }
        val o = FrameLayout(a).apply { isClickable = true; addView(ic, FrameLayout.LayoutParams(-1, -1)); contentDescription = Dil.c("Kapı") }
        if (ort != null) yaziGel(false); kok.removeCallbacks(cekil)
        ciz(0); icerik.animate().cancel(); icerik.alpha = 1f; icerik.visibility = View.INVISIBLE
        kok.addView(o, FrameLayout.LayoutParams(-1, -1)); kapi = o; ic.alpha = 0f; ic.animate().alpha(1f).setDuration(if (ilk) 1600 else 1000).start()
        lateinit var ilerle: Runnable
        ilerle = Runnable {
            if (kapi !== o) return@Runnable
            kok.removeCallbacks(ilerle); bahce.uyan(); Db.setFlagStr("kapiGun", Db.today()); i++
            if (i < adim) { ic.animate().alpha(0f).setDuration(600).withEndAction { ciz(i); ic.animate().alpha(1f).setDuration(1100).start() }.start(); if (!okuyucu()) kok.postDelayed(ilerle, 7_500L) }
            else { kapi = null; kapiAt = System.currentTimeMillis(); o.isClickable = false; ic.animate().cancel(); ic.animate().alpha(0f).setDuration(500).withEndAction { kok.removeView(o) }.start(); icerik.visibility = View.VISIBLE; belir(icerik, 900); zamanla() }
        }
        o.setOnClickListener { a.buzz(); ilerle.run() }
        // dokunmaya gerek yok: okunacak kadar durur, kendiliğinden açılır (ekran okuyucuda bekler)
        if (!okuyucu()) kok.postDelayed(ilerle, if (ilk) 7_500L else 5_000L)
    }

    private fun ayar() = listOfNotNull<Pair<String, () -> Unit>>(
        if (Kisayol.gorunur(a, "yol")) "Ana ekrana ekle" to { Kisayol.bolum(a, "yol"); Unit } else null,
        "Bahçemi paylaş" to { Paylas.bahcem(a) },
        "Bahçe ayarları" to { Avlu.ac(a, "bahceAyar") },
        "Sayfayı düzenle" to { Avlu.ac(a, "duzen") },
        "Bildirimler (günde en çok üç)" to { a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "bildirim")) },
        "Bölümler ve hedefler" to { a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "yol")) },
        "Klasik sayfaya geç (eski görünüm)" to { Db.setFlag("yolKlasik", true); a.toast("Eski sayfa açık. Geri dönmek için: ⋯ menüsü"); a.recreate() }).let { l -> a.choose("Ahiret Yolum", l.map { it.first }) { l[it].second() } }
}

/** Dikey hâl çarkı: ortadaki seçilir, üstündekiler ve altındakiler silik. Döner; başı sonu yoktur */
/** [dogrudan]: ortada olmayana dokununca da seçilir. [degisti]: ortadaki değişince */
class Cark(ctx: Activity, private val ad: List<String>, ilk: Int, private val onek: String = "Hâlin", private val dogrudan: Boolean = false, private val degisti: ((Int) -> Unit)? = null, private val sec: (Int) -> Unit) : View(ctx) {
    private var pos = ilk.toFloat()
    val sira: Int get() = Math.floorMod(Math.round(pos), ad.size)
    private val ara = ctx.dp(52).toFloat(); private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Hz.INK; textAlign = android.graphics.Paint.Align.CENTER; typeface = Typeface.SERIF }
    private val kutu = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val yd = resources.displayMetrics.density; private val buyuk = 35f * yd * Look.scale.coerceAtMost(1.15f); private val kucuk = 20f * yd * Look.scale.coerceAtMost(1.15f)
    private var y0 = 0f; private var x0 = 0f; private var p0 = 0f; private var surukle = false; private var anim: android.animation.ValueAnimator? = null; private var hiz: android.view.VelocityTracker? = null
    init { isClickable = true; isFocusable = true; anlat() }
    private fun anlat() { contentDescription = Dil.c("${Dil.t(onek)}: ${Dil.t(ad[sira])}. Seçmek için dokun, değiştirmek için yukarı aşağı kaydır") }

    override fun onDraw(c: Canvas) {
        val ox = width / 2f; val oy = height / 2f; val m = Math.round(pos)
        kutu.style = android.graphics.Paint.Style.FILL; kutu.color = 0x4D0C1A22; val r = android.graphics.RectF(ox - width * .47f, oy - ara * .62f, ox + width * .47f, oy + ara * .62f); c.drawRoundRect(r, ara, ara, kutu)
        kutu.style = android.graphics.Paint.Style.STROKE; kutu.strokeWidth = yd; kutu.color = Hz.KENAR; c.drawRoundRect(r, ara, ara, kutu)
        val uc = if (ad.size < 5) 1 else 2 // az seçenekte aynısı iki kez görünmesin
        for (i in m - uc..m + uc) { val d = i - pos; val u = kotlin.math.abs(d); if (u > uc + .3f) continue
            val t = (1f - u).coerceIn(0f, 1f); p.textSize = kucuk + (buyuk - kucuk) * t * t * (3 - 2 * t); p.alpha = (255 * (if (u <= 1f) 1f - .5f * u else (.5f - .4f * (u - 1f)).coerceAtLeast(0f))).toInt()
            val s = Dil.t(ad[Math.floorMod(i, ad.size)]); val en = p.measureText(s); if (en > width * .9f) p.textSize *= width * .9f / en
            c.drawText(s, ox, oy + d * ara * (1f + .12f * t) - (p.ascent() + p.descent()) / 2, p) }
    }
    private fun koy(v: Float) { val once = Math.round(pos); pos = v; if (Math.round(v) != once) { performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); anlat(); degisti?.invoke(sira) }; invalidate() }
    private fun otur(h: Float) { anim?.cancel(); anim = android.animation.ValueAnimator.ofFloat(pos, h).apply { duration = 320; interpolator = android.view.animation.DecelerateInterpolator(1.6f); addUpdateListener { koy(it.animatedValue as Float) }; start() } }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { anim?.cancel(); y0 = e.y; x0 = e.x; p0 = pos; surukle = false; hiz = android.view.VelocityTracker.obtain().apply { addMovement(e) } }
            MotionEvent.ACTION_MOVE -> { hiz?.addMovement(e); val dy = e.y - y0
                // dikey hareket çarkın, yatay hareket sayfanındır
                if (!surukle && kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > kotlin.math.abs(e.x - x0)) { surukle = true; y0 = e.y; parent?.requestDisallowInterceptTouchEvent(true) }
                if (surukle) koy(p0 - (e.y - y0) / ara) }
            MotionEvent.ACTION_UP -> { val v = hiz?.run { addMovement(e); computeCurrentVelocity(1000); yVelocity } ?: 0f
                if (surukle) otur(Math.round(pos - (v * .10f / ara).coerceIn(-3f, 3f)).toFloat())
                else if (kotlin.math.abs(e.x - x0) <= slop) { val d = Math.round((e.y - height / 2f) / ara); if (d == 0) performClick() else { val en = if (ad.size < 5) 1 else 2; otur(Math.round(pos) + d.coerceIn(-en, en).toFloat()); if (dogrudan) postDelayed({ if (isAttachedToWindow && !surukle) performClick() }, 380) } }
                else otur(Math.round(pos).toFloat()); birak() }
            MotionEvent.ACTION_CANCEL -> { otur(Math.round(pos).toFloat()); birak() }
        }
        return true
    }
    private fun birak() { hiz?.recycle(); hiz = null; surukle = false }
    override fun performClick(): Boolean { super.performClick(); sec(sira); return true }
    override fun onInitializeAccessibilityNodeInfo(n: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(n); n.isScrollable = true
        n.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD); n.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD) }
    override fun performAccessibilityAction(k: Int, b: android.os.Bundle?): Boolean {
        val d = when (k) { android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 1; android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -1; else -> return super.performAccessibilityAction(k, b) }
        anim?.cancel(); koy(Math.round(pos) + d.toFloat()); return true }
}

/** Eski ayrıntılı sayfa, yeni görünümden açılan "kayıtlarım": aynı veriler */
class KayitActivity : BaseActivity() {
    companion object { const val SEC = "sec" }
    private lateinit var sayfa: YolPage
    override fun onCreate(savedInstanceState: android.os.Bundle?) { super.onCreate(savedInstanceState); sayfa = YolPage(this); setContentView(FrameLayout(this).apply { rootBg(); addView(sayfa.view) }) }
    override fun onResume() { super.onResume(); val s = intent.getStringExtra(SEC) ?: ""; if (s.isEmpty()) sayfa.refresh() else { intent.removeExtra(SEC); sayfa.focus(s) } }
}
