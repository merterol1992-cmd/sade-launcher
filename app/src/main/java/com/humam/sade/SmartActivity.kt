package com.humam.sade

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Akıllı planlama ekranı.
 *  Kurulum: giriş → sorular → gerekli uygulamalar → analiz → değerlendirme → tedavi planı → başlat
 *  Plan varken: Planım (değerlendirme + takvim + haklar) · haftalık kontrol · soruları yeniden yanıtla · durdur
 */
class SmartActivity : BaseActivity() {

    private lateinit var root: LinearLayout
    private lateinit var progress: LinearLayout
    private lateinit var stepTv: TextView
    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private lateinit var backBtn: TextView
    private lateinit var nextBtn: TextView

    private var prof = Smart.Profile()
    private var analysis: Smart.Analysis? = null
    private var plan: JSONObject? = null
    private var weekly = false
    /** Planım'dan yalnızca görüntüleme */
    private var viewOnly = false

    private val pages = ArrayList<() -> Unit>()
    private var idx = 0
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val M = ViewGroup.LayoutParams.MATCH_PARENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Apps.load(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(14), dp(22), dp(14)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        progress = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(progress, LinearLayout.LayoutParams(M, dp(3)))
        stepTv = label("", 12f, Look.gray).apply { letterSpacing = 0.12f; setPadding(0, dp(10), 0, 0) }
        top.addView(stepTv)
        root.addView(top)
        scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(18), 0, dp(24)) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(M, 0, 1f))
        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        backBtn = button("Geri", false) { go(idx - 1) }
        nextBtn = button("İleri", true) { go(idx + 1) }
        foot.addView(backBtn, LinearLayout.LayoutParams(0, dp(54), 1f).apply { rightMargin = dp(10) })
        foot.addView(nextBtn, LinearLayout.LayoutParams(0, dp(54), 2f))
        root.addView(foot)
        setContentView(root)

        if (Smart.current != null) showHome() else {
            startSetup(fresh = true)
            // ilk kez: sorulardan önce ne işe yaradığını anlatan kareler (✕ ile geçilir)
            if (!Db.flag("planTanitim")) { Db.setFlag("planTanitim", true); AnlatimActivity.open(this, "plan") }
        }
    }

    override fun onBack() { if (pages.isNotEmpty() && idx > 0 && !homeMode) go(idx - 1) else finish() }

    // ================================================================ akışlar

    private var homeMode = false

    private fun startSetup(fresh: Boolean) {
        homeMode = false; viewOnly = false; weekly = false
        prof = if (Smart.hasProfile) Smart.profile else Smart.Profile()
        if (fresh && !Smart.hasProfile) prof.role = -1
        prof.days = IntArray(3) { Db.catDaysPending(Smart.DAY_CATS[it]) ?: Db.catDays(Smart.DAY_CATS[it]) }
        pages.clear()
        pages += { pIntro() }
        pages += { pRole() }
        pages += { pWork() }
        pages += { pDay() }
        pages += { pSocial() }
        pages += { pGoals() }
        pages += { pTempo() }
        pages += { pAI() }
        pages += { pTrigger() }
        pages += { pBed() }
        if (Auto.telegramInstalled().isNotEmpty()) pages += { pTelegram() }
        pages += { pNeeded() }
        pages += { pAnalyze() }
        pages += { pDiagnosis(plan!!) }
        pages += { pTreatment(plan!!) }
        pages += { pStart() }
        // uygulama listesi için ön analiz
        Thread { val a = runCatching { Smart.analyze(applicationContext, prof) }.getOrNull(); runOnUiThread { analysis = a; if (idx == 8) render() } }.start()
        go(0)
    }

    private fun startWeekly() {
        homeMode = false; viewOnly = false
        weekly = true
        prof = Smart.profile
        plan = Smart.pendingPlan
        pages.clear()
        // ilk haftanın sonunda kişiye sorulur; ölçüm tek başına karar vermez
        nasil = 1
        if (Plan.week <= 1) pages += { pNasil() }
        pages += { pChanges(plan!!) }
        pages += { pDiagnosis(plan!!) }
        pages += { pTreatment(plan!!) }
        pages += { pStart() }
        go(0)
    }

    private fun go(i: Int) {
        if (pages.isEmpty()) return
        if (i < 0) { if (homeMode) finish() else if (Smart.current != null) showHome() else finish(); return }
        // koşullu sayfa: iş/okul yoksa iş sayfasını atla
        var t = i
        if (!weekly && t == 2 && !prof.hasWork) t = if (i > idx) 3 else 1
        if (!weekly && t == 7 && Smart.aiApps().isEmpty()) t = if (i > idx) 8 else 6
        if (t >= pages.size) { finish(); return }
        idx = t
        render()
    }

    private fun render() {
        body.removeAllViews()
        body.alpha = 0f
        backBtn.visibility = View.VISIBLE
        nextBtn.visibility = View.VISIBLE
        nextBtn.text = "İleri"
        backBtn.text = "Geri"
        nextBtn.setOnClickListener { buzz(); go(idx + 1) }
        backBtn.setOnClickListener { buzz(); go(idx - 1) }
        setNext(true)
        pages[idx]()
        drawProgress()
        // aynı sayfada seçim yapınca başa kaymasın; yalnızca sayfa değişince başa
        if (idx != lastIdx || pages.size != lastSize) scroll.scrollTo(0, 0)
        lastIdx = idx; lastSize = pages.size
        body.animate().alpha(1f).setDuration(220).start()
    }

    private fun drawProgress() {
        progress.removeAllViews()
        if (homeMode) { stepTv.text = "AKILLI PLANLAMA"; return }
        for (i in pages.indices) {
            val v = View(this).apply { setBackgroundColor(if (i <= idx) Look.accent else Look.dim) }
            progress.addView(v, LinearLayout.LayoutParams(0, M, 1f).apply { if (i < pages.size - 1) rightMargin = dp(3) })
        }
    }

    private fun step(t: String) { stepTv.text = t.uppercase(java.util.Locale("tr")) }
    private fun setNext(enabled: Boolean) { nextBtn.isEnabled = enabled; nextBtn.alpha = if (enabled) 1f else 0.35f }

    // ================================================================ kurulum sayfaları

    private fun pIntro() {
        step("Akıllı planlama")
        backBtn.visibility = View.INVISIBLE
        nextBtn.text = "Başlayalım"
        h1("Önce seni tanıyalım.")
        body.addView(label("Akıllı plan ne işe yarar?  ›", 16f, Look.accent).apply { setPadding(0, dp(10), 0, 0); setOnClickListener { buzz(); AnlatimActivity.open(this@SmartActivity, "plan") } })
        p("Telefon alışkanlığı bir anda değil, anlaşılarak değişir. Bu yüzden önce birkaç soru, sonra kullanım verine bakış, sonra sana özel bir plan.")
        space(18)
        listOf(
            "1" to "Sorular|Günün nasıl geçiyor, telefonu ne zaman kullanmak istiyorsun.",
            "2" to "Analiz|Son 60 güne kadar hangi uygulama, hangi saatte, kaç kez, ne kadar.",
            "3" to "Değerlendirme|Alışkanlığın nerede: kontrol dürtüsü mü, takılma mı, gece mi.",
            "4" to "Tedavi planı|Sana özel modlar, haftalık takvim ve kademeli haklar. Her hafta yeniden ayarlanır."
        ).forEach { (n, t) -> numbered(n, t.substringBefore('|'), t.substringAfter('|')) }
        space(10)
        if (!Usage.granted(this)) note("Kullanım erişimi izni kapalı: analiz yapılamaz, plan yalnızca cevaplarına göre kurulur. İzin: Ayarlar › Kurulum ve izinler.", Look.accent)
        else note("Veriler telefonundan çıkmaz.", Look.gray)
    }

    private fun pRole() {
        step("Soru 1 · Günün")
        h1("Günlerin nasıl geçiyor?")
        setNext(prof.role >= 0)
        Smart.ROLES.forEachIndexed { i, r -> option(r, null, prof.role == i) { prof.role = i; render() } }
    }

    private fun pWork() {
        step("Soru 2 · ${prof.workName()}")
        h1("${prof.workName()} hangi günler, hangi saatler?")
        p("Bu saatlerde dikkat dağıtıcılar ilk hafta bekletmeli, sonra kapalı olur.")
        space(8)
        // çalışma düzeni: gece çalışan ve vardiyalı için uyku kuralları kişinin kendi uykusuna göre işler
        if (prof.role == 1 || prof.role == 2) {
            label2("Çalışma düzenin")
            val sr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Gündüz", "Gece", "Vardiyalı").forEachIndexed { i, t ->
                sr.addView(chip(t, prof.shift == i) {
                    if (prof.shift != i) {
                        prof.shift = i
                        if (i == 1 && prof.workStart < prof.workEnd) { prof.workStart = 22 * 60; prof.workEnd = 6 * 60; prof.sleep = 8 * 60; prof.wake = 15 * 60; prof.breaks.clear(); prof.brSet = true }
                        if (i == 0 && prof.workStart > prof.workEnd) { prof.workStart = 8 * 60 + 30; prof.workEnd = 17 * 60; prof.sleep = 23 * 60; prof.wake = 7 * 60 }
                        if (i == 2 && prof.shifts.isEmpty()) {
                            prof.shifts += intArrayOf(8 * 60, 16 * 60, 23 * 60, 6 * 60 + 30)
                            prof.shifts += intArrayOf(16 * 60, 0, 1 * 60, 9 * 60)
                            prof.shifts += intArrayOf(0, 8 * 60, 9 * 60 + 30, 16 * 60)
                        }
                    }
                    render()
                }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(4) })
            }
            body.addView(sr)
            if (prof.shift == 1) note("Gece çalışıyorsun: iş saati gece yarısını geçebilir, uykun gündüz olabilir. Uyku kuralları (Serbest yok, mesajlar sabaha) senin uyku saatine uygulanır.", Look.gray)
            space(14)
        }
        if (prof.shift == 2 && (prof.role == 1 || prof.role == 2)) { shiftEditor(); return }
        val days = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Slot.DAY_NAMES.forEachIndexed { i, n ->
            val on = (prof.workDays shr i) and 1 == 1
            days.addView(chip(n, on) { prof.workDays = prof.workDays xor (1 shl i); render() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(4) })
        }
        body.addView(days)
        space(14)
        rangeRow("Saatler", prof.workStart, prof.workEnd, { prof.workStart = it; render() }, { prof.workEnd = it; render() }, null)
        // molalar: öğle arası herkeste aynı saatte değil
        space(22)
        label2("Arada molan var mı?")
        note("Öğle arası, çay molası, teneffüs… Mola saatleri ${prof.workName().lowercase(java.util.Locale("tr"))} saatinden sayılmaz; istersen sosyal medya da o saatlerde serbest olur.", Look.gray)
        if (!prof.brSet && prof.breaks.isEmpty()) { prof.breaks += intArrayOf(12 * 60, 13 * 60); prof.brSet = true }
        prof.breaks.forEachIndexed { i, b ->
            rangeRow("${i + 1}. mola", b[0], b[1], { b[0] = it; render() }, { b[1] = it; render() }) { prof.breaks.removeAt(i); render() }
        }
        val br = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        if (prof.breaks.size < 3) br.addView(chip("+ Mola ekle", false) {
            val last = prof.breaks.lastOrNull()
            val st = if (last != null) minOf(last[1] + 120, prof.workEnd - 30) else 12 * 60
            prof.breaks += intArrayOf(st, st + 15); render()
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        br.addView(chip("Molam yok / belli değil", prof.breaks.isEmpty()) { prof.breaks.clear(); render() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        body.addView(br)
        if (prof.breaks.isNotEmpty()) {
            space(8)
            option("Molalarımda sosyal medya serbest olsun", "Günlük hak yine geçerli", prof.windows and 2 != 0, multi = true) { prof.windows = prof.windows xor 2; render() }
        }
        // gece yarısını geçen iş saatinde de doğru: mola iş saatinin içinde mi
        fun inWork(m: Int): Boolean { val s = prof.workStart; val e = prof.workEnd; return if (s <= e) m in s..e else (m >= s || m <= e) }
        val bad = prof.breaks.any { it[1] == it[0] || !inWork(it[0]) || !inWork(it[1]) || (prof.workStart <= prof.workEnd && it[1] < it[0]) }
        if (bad) note("Bir mola ${Smart.hh(prof.workStart)}–${Smart.hh(prof.workEnd)} arasında değil ya da bitişi başlangıcından önce. Kontrol et.", Look.amber)
        setNext(prof.workDays != 0 && !bad)
    }

    private fun pDay() {
        step("Soru 3 · Uyku")
        h1("Ne zaman kalkıp ne zaman yatıyorsun?")
        p("Yatma saatinden kalkışa kadar telefon kapalı; yatmadan önceki bir saat ve uyandıktan sonraki ilk saat ayrı ele alınır.")
        space(8)
        if (prof.shift == 2 && prof.hasWork) note("Vardiyalısın: buradaki saatler izin günlerin için. Çalıştığın günlerde her vardiyanın kendi uyku saati geçerli.", Look.accent)
        rangeRow("Uyku", prof.sleep, prof.wake, { prof.sleep = it; render() }, { prof.wake = it; render() }, null)
        // sınırlar: kişi istediği saati seçer ama plan anlamsız ya da zararlı bir düzen kurmaz
        val len = Smart.sleepLen(prof)
        val h = "${len / 60} sa" + if (len % 60 > 0) " ${len % 60} dk" else ""
        when {
            len < 4 * 60 -> note("Uyku $h görünüyor. Kalkış ve yatışı karıştırmış olabilirsin: kalkış sabah uyandığın, yatış gece yattığın saat. Bu düzenle plan kurulmaz.", Look.amber)
            len < 6 * 60 + 30 -> note("Uyku $h. Yetişkine 7–9 saat önerilir; düzenli kısa uyku dikkati ve iradeyi zayıflatır, telefona uzanmayı artırır. Teheccüd için erken kalkıyorsan öğle uykusuyla (kaylûle) tamamla. Plan bu saatlerle kurulur.", Look.amber)
            len > 11 * 60 -> note("Uyku $h görünüyor; saatleri kontrol et.", Look.amber)
            else -> note("Uyku $h. Yatmadan önceki 1 saat ve uyandıktan sonraki ilk 15 dk hiçbir zaman serbest saat olmaz.", Look.gray)
        }
        setNext(len >= 4 * 60)
        space(18)
        label2("Yeni gün ne zaman başlasın?")
        note("Günlük haklar, Bugün'ün işleri, Ahiret Yolu kayıtları ve kilitler bu saatte yenilenir. Geç yatıyorsan gece yarısında her şeyin sıfırlanıp yeni günün kilitlerinin başlaması gerekmez.", Look.gray)
        for ((v, t) in Gun.OPTIONS) option(t, null, Db.dayStart == v) { Db.dayStart = v; FocusService.poke(); render() }
        // yatış yeni günün başlangıcından sonraysa, gece kullanımı ertesi güne yazılır ve haklar yatmadan yenilenir
        val ds = if (Db.dayStart >= 0) Db.dayStart else Gun.startMin()
        if (prof.sleep < 12 * 60 && prof.sleep > ds)
            note("Yatışın (${Smart.hh(prof.sleep)}) yeni günün başlangıcından (${Smart.hh(ds)}) sonra: haklar sen daha yatmadan yenilenir. Gün başlangıcını yatışından sonraya al.", Look.amber)
    }

    /** İlk kurulumda kısa video payı: plan başlatılınca yazılır (yarıda bırakılırsa hiçbir şey değişmez) */
    private var kvSec: Int? = null

    private fun pSocial() {
        step("Soru 4 · Senin saatin")
        h1("Sosyal medyayı ne zaman kullanmak istersin?")
        p("Seçtiğin saatler serbest kalır (günlük hak yine geçerli). Hiç seçmezsen plan veriye göre karar verir. ${prof.workName().ifEmpty { "İş" }} saatini, yatmadan önceki 1 saati ve uyanınca ilk 15 dk'yı serbest yapamazsın; oraya taşan kısım kırpılır.")
        space(6)
        Smart.WINDOWS.forEachIndexed { i, w ->
            val on = prof.windows and (1 shl i) != 0
            val workDay = prof.hasWork
            val rs = prof.windowRanges(i, workDay)
            val sub = when {
                i == 1 && workDay && prof.breaks.isNotEmpty() -> "Molaların: " + rs.joinToString(", ") { "${Smart.hh(it[0])}–${Smart.hh(it[1])}" } + " (${prof.workName()} sayfasından)"
                i == 1 && workDay && rs.isEmpty() -> "${prof.workName()} günlerinde molan yok dedin; yalnız tatil günleri ${Smart.hh(12 * 60 + 15)}–${Smart.hh(13 * 60 + 30)}"
                i == 2 && workDay -> "${prof.workName()} bitince, ${Smart.hh(rs[0][0])}–${Smart.hh(rs[0][1])}"
                else -> rs.firstOrNull()?.let { "${Smart.hh(it[0])}–${Smart.hh(it[1])}" }
            }
            option(w, sub, on, multi = true) { prof.windows = prof.windows xor (1 shl i); render() }
            val cut = if (on) Smart.clipped(prof, i) else 0
            if (cut > 0) note("Bu saatin $cut dk'sı ${prof.workName().lowercase(java.util.Locale("tr")).ifEmpty { "plan" }} saatine, yatmadan önceki 1 saate ya da uykuya denk geliyor; o kısım serbest olmaz.", Look.amber)
            // seçiliyse saatini kişi belirler (moladan gelen öğle hariç)
            if (on && !(i == 1 && workDay && prof.brSet)) {
                val r = rs.firstOrNull() ?: intArrayOf(12 * 60, 13 * 60)
                rangeRow("Saat", r[0], r[1], { prof.winT[i * 2] = it; if (prof.winT[i * 2 + 1] < 0) prof.winT[i * 2 + 1] = r[1]; render() },
                    { prof.winT[i * 2 + 1] = it; if (prof.winT[i * 2] < 0) prof.winT[i * 2] = r[0]; render() }, null)
            }
        }
        space(18)
        label2("Günde en fazla ne kadar?")
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Smart.AMOUNTS.forEach { m ->
            row.addView(chip(if (m >= 60) "${m / 60} sa" + (if (m % 60 > 0) " ${m % 60}" else "") else "$m dk", prof.socialMin == m) { prof.socialMin = m; render() },
                LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(4) })
        }
        body.addView(row)
        note("Bu son hedefin. Plan buraya birden değil, haftalık adımlarla gider.", Look.gray)
        // kısa video: isteğe bağlı günlük sayı
        if (Apps.cache.any { it.pkg in Reels.PKGS }) {
            space(18)
            label2("Bunun ne kadarı kısa video olsun? (Reels, Shorts)")
            // ilk kurulumda yarısı seçili gelir; kişi değiştirebilir, plan başlayınca uygulanır
            if (kvSec == null && !KisaHak.on && Smart.current == null && !Db.pinOn) kvSec = KisaHak.YARISI
            val h = kvSec ?: KisaHak.hak
            val sec = listOf(KisaHak.YARISI to "Yarısı", KisaHak.UCTEBIR to "Üçte biri", 0 to "Sınırsız")
            val kr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((v, ad) in sec) kr.addView(chip(ad, h == v) { if (kvSec != null) { kvSec = v; render() } else KisaHak.kur(this, v) { render() } }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(4) })
            body.addView(kr)
            val o = KisaHak.olcum()
            note((if (h > 0) "Kısa video ${KisaHak.yazi(h, prof.socialMin)}. " + (if (h >= KisaHak.ORAN) "Sosyal medya süren azaldıkça bu da azalır. " else "") else "") + if (o.gun >= 3) KisaHak.olcumYazi(o) else "", Look.gray)
        }
        // medyacı: sosyal medya hakkından ayrı Reels hakkı
        if (Apps.cache.any { it.pkg in Reels.PKGS }) {
            space(18)
            option("Ben Medyacıyım", "İşim için Reels, Shorts izlemem gerekiyor", Medya.on, multi = true) {
                if (Medya.on) { Medya.on = false; render() } else if (Smart.current != null || Db.pinOn) Medya.sor(this) { render() } else { Medya.ac(20, Medya.ilk()); render() }
            }
            if (Medya.on) {
                space(8)
                label2("İşini hangisinde yapıyorsun?")
                if (Smart.current != null || Db.pinOn) option(Medya.adlar(), "Değiştir", true) { Medya.sor(this) { render() } }
                else Medya.adaylar().forEach { e ->
                    option(e.sysLabel, null, e.pkg in Medya.apps, multi = true) { val s = if (e.pkg in Medya.apps) Medya.apps - e.pkg else Medya.apps + e.pkg; if (s.isEmpty()) toast("En az bir uygulama seç") else { Medya.apps = s; render() } }
                }
                space(8)
                label2("İş için Reels'te günde ne kadar?")
                val mr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                Medya.SURE.forEach { m -> mr.addView(chip("$m dk", Medya.dk == m) { Medya.kur(this, m, Medya.apps) { render() } }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(4) }) }
                body.addView(mr)
                note("Seçtiklerin gerekli sayılır: beklemeden \"İş / Boş vakit\" sorar. İşte geçen süre yukarıdaki haktan düşmez; boş vakitte olağan hakkın geçerlidir. Uyku saatinde yalnız iş için: gecede en çok ${Gece.medyaDk} dk, Reels bunun en çok ${Gece.reelsDk} dakikası.", Look.gray)
                body.addView(label("Kaydırmadan nasıl bulurum?  ›", 15f, Look.accent).apply { setPadding(0, dp(10), 0, dp(4)); setOnClickListener { buzz(); Medya.yollar(this@SmartActivity) } })
            }
        }
        val has = Smart.DAY_CATS.map { k -> Apps.cache.any { Auto.kindOf(it.pkg) == k } }
        if (has[2]) {
            space(18)
            label2("Oyuna günde en fazla ne kadar?")
            val gr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val gm = if (prof.gameMin > 0) prof.gameMin else Plan.target(Auto.GAME)
            Smart.AMOUNTS.forEach { m ->
                gr.addView(chip(if (m >= 60) "${m / 60} sa" + (if (m % 60 > 0) " ${m % 60}" else "") else "$m dk", gm == m) { prof.gameMin = m; render() },
                    LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(4) })
            }
            body.addView(gr)
        }
        val d = prof.days
        if (d != null && has.any { it }) {
            space(18)
            label2("Hangi günler açık?")
            Smart.DAY_CATS.forEachIndexed { i, k ->
                if (!has[i]) return@forEachIndexed
                body.addView(label(Auto.kindName(k), 15f).apply { setPadding(0, dp(10), 0, 0) })
                body.addView(dayChips(d[i]) { d[i] = it })
            }
            note("Seçmediğin günde o tür hiç açılmaz; açık günlerde saatlerini plan, süresini yukarıdaki hedef belirler. Ör. oyun yalnız Cumartesi ve Pazar. Gün eklemek bir gevşetmedir: plan kuruluysa 24 saat sonra geçerli olur.", Look.gray)
        }
    }

    private fun pGoals() {
        step("Soru 5 · Neden")
        h1("Bu planla neyi geri kazanmak istiyorsun?")
        p("Birden fazla seçebilirsin. Haftalık kontrollerde sana bunu hatırlatırım.")
        space(6)
        Smart.GOALS.forEachIndexed { i, g -> option(g, null, prof.goals and (1 shl i) != 0, multi = true) { prof.goals = prof.goals xor (1 shl i); render() } }
        space(16)
        label2("Kendi cümlenle: bunu neden istiyorsun?")
        note("Zorlandığın anlarda bildirimlerde ve engel ekranında sana kendi sözünü hatırlatırım. Başkasının nasihatinden çok kendi sözün tutar.", Look.gray)
        body.addView(android.widget.EditText(this).apply {
            setText(Db.flagStr("myWhy")); hint = Dil.t("ör. Çocuklarıma daha çok vakit ayırmak istiyorum")
            styleField(this)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) { Db.setFlagStr("myWhy", e?.toString()?.take(140) ?: "") }
            })
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private var lastIdx = -1
    private var lastSize = -1

    private fun pTrigger() {
        step("Soru · Seni ne çekiyor")
        h1("Telefonu çoğu zaman neden açıyorsun?")
        p("Dürüst cevap, doğru çözümü getirir. Birden fazla seçebilirsin.")
        space(6)
        Smart.TRIGGERS.forEachIndexed { i, (t, d) ->
            val on = Db.flagInt("trig") and (1 shl i) != 0
            option(t, d, on, multi = true) { Db.setFlagInt("trig", Db.flagInt("trig") xor (1 shl i)); render() }
        }
    }

    private fun pBed() {
        step("Soru · Gece ve sabah")
        h1("Gece telefon nerede duruyor?")
        listOf("Yatağın yanında, elimin altında", "Odada ama uzakta", "Başka odada").forEachIndexed { i, t ->
            option(t, null, Db.flagInt("bed") == i + 1) { Db.setFlagInt("bed", i + 1); render() }
        }
        space(16)
        label2("Sabah uyanınca ilk iş telefona mı bakıyorsun?")
        listOf("Evet, çoğu zaman", "Bazen", "Hayır").forEachIndexed { i, t ->
            option(t, null, Db.flagInt("morn") == i + 1) { Db.setFlagInt("morn", i + 1); render() }
        }
    }

    private fun pTelegram() {
        step("Soru · Telegram")
        h1("Telegram'ı ne için kullanıyorsun?")
        p("Kimi için mesajlaşma, kimi için kanallar, gruplar ve videolarla geçen saatler. Ona göre davranırım.")
        space(6)
        Auto.TG_USES.forEachIndexed { i, (t, d) -> option(t, d, Auto.tgUse == i) { Auto.setTelegramUse(i); render() } }
    }

    private fun pTempo() {
        step("Soru 6 · Tempo")
        h1("Ne kadar hızlı ilerleyelim?")
        Smart.TEMPOS.forEachIndexed { i, t -> option(t, Smart.TEMPO_DESC[i], prof.tempo == i) { prof.tempo = i; render() } }
        if (Smart.hasProfile && Smart.current != null && prof.tempo < Smart.profile.tempo && Smart.profile.tempo == 2)
            note("Kararlı tempodan çıkmak planı gevşetir: 24 saat sonra, yeniden onaylarsan geçerli olur.", Look.amber)
        note("Zorlandığın hafta plan bir adım geri çekilir; tutturduğun hafta bir adım ilerler.", Look.gray)
    }

    private fun pAI() {
        step("Soru 7 · Yapay zekâ")
        val ai = Smart.aiApps()
        h1("Yapay zekâyı ne için kullanıyorsun?")
        p(ai.joinToString(", ") { Apps.labelOf(this, it) })
        space(6)
        val all = ai.isNotEmpty() && ai.all { it in prof.needed }
        val cur = Db.flagInt("smartAi")
        val opts = listOf(
            "İş / ders aracım" to "Kısıt yok; uykuda yalnızca bekleme. Kullanım ölçülür.",
            "Hem iş hem sohbet" to "Yoğun saatte bekleme, günlük hak kademeli. Hak dolunca bekleyip ek süre alabilirsin.",
            "Pek kullanmıyorum" to "Diğer dikkat dağıtıcılar gibi.")
        opts.forEachIndexed { i, (t, d) ->
            option(t, d, if (i == 0) all else cur == i && !all) {
                Db.setFlagInt("smartAi", i)
                if (i == 0) prof.needed.addAll(ai) else prof.needed.removeAll(ai.toSet())
                render()
            }
        }
    }

    private fun pNeeded() {
        step("Soru 8 · Gerekli olanlar")
        h1("Hangileri senin için gerekli?")
        p("Ders, iş ya da iletişim için gerçekten kullandıklarını işaretle: bunlar engellenmez. İletişim uygulamaları serbest kalır. Sosyal medya ve video gibi dikkat dağıtanlar ise serbest saat dışında bekleme ekranıyla açılır; orada \"iş/ders\" seçersen süre günlük haktan düşmez.")
        space(6)
        val a = analysis
        if (a == null) { p("Kullanım verilerin okunuyor…"); setNext(false); return }
        val list = if (a.apps.isNotEmpty()) a.apps.take(10).map { it.pkg to "günde ${Smart.dur(it.avg)}" }
                   else Apps.cache.filter { Auto.kindOf(it.pkg) in Plan.KINDS && !it.work }.take(12).map { it.pkg to Auto.kindName(Auto.kindOf(it.pkg)) }
        if (list.isEmpty()) p("Dikkat dağıtıcı uygulama bulunamadı.")
        for ((pkg, sub) in list) option(Apps.labelOf(this, pkg), sub, pkg in prof.needed, multi = true) {
            if (pkg in prof.needed) prof.needed.remove(pkg) else prof.needed.add(pkg); render()
        }
        // az kullanılsa da çoğu kişinin iş/ders için açtığı uygulamalar (tarayıcı, YouTube, mesajlaşma…)
        val shown = list.map { it.first }.toSet()
        val installed = Apps.cache.map { it.pkg }.toSet()
        // sitesini okuyamadığımız tarayıcılar da burada: işaretlenmezse kısıtlı saatte kapalı
        val common = (WORK_APPS + Oturum.browsers(this).filter { it !in WORK_APPS }).filter { it in installed && it !in shown }
        if (common.isNotEmpty()) {
            space(10)
            note("Genelde iş ve ders için kullanılanlar", Look.gray)
            for (pkg in common) option(Apps.labelOf(this, pkg), "iş / ders", pkg in prof.needed, multi = true) {
                if (pkg in prof.needed) prof.needed.remove(pkg) else prof.needed.add(pkg); render()
            }
        }
        // listede olmayan her uygulama: tümünden seçilebilir (Claude gibi az görünen iş araçları)
        val listed = shown + common
        val extra = prof.needed.filter { it !in listed && it in installed }
        if (extra.isNotEmpty()) {
            space(10)
            note("Senin eklediklerin", Look.gray)
            for (pkg in extra) option(Apps.labelOf(this, pkg), "gerekli", true, multi = true) { prof.needed.remove(pkg); render() }
        }
        space(8)
        body.addView(label("Tüm uygulamalardan seç  ›", 16f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener {
                buzz()
                val apps = Apps.cache.map { it.pkg }.distinct().filter { it != packageName && it !in listed }
                    .sortedBy { Apps.labelOf(this@SmartActivity, it).lowercase(java.util.Locale("tr")) }
                val names = apps.map { Apps.labelOf(this@SmartActivity, it) }.toTypedArray()
                val checked = apps.map { it in prof.needed }.toBooleanArray()
                Pencere(this@SmartActivity)
                    .setTitle("Gerekli uygulamalar")
                    .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
                    .setNegativeButton("Vazgeç", null)
                    .setPositiveButton("Tamam") { _, _ ->
                        apps.forEachIndexed { i, p -> if (checked[i]) prof.needed.add(p) else prof.needed.remove(p) }
                        render()
                    }.show()
            }
        })
        note("Gerekli seçtiklerin ve yapay zekâ uygulamaları kısıtlı saatte beklemeden açılır: \"İşim var\" (15 dk / 30 dk / 1 saat) ya da \"Bir bakıp çıkacağım\" (5 dk). Süre bitince bir kart sorar; karar senin.", Look.gray)
        // gerekli ama dikkat dağıtıcı ya da tarayıcı: ilk yoklamanın süresi (akıllı oturum)
        val risky = prof.needed.filter { Auto.kindOf(it) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) || it in Oturum.BROWSERS }
        if (risky.isNotEmpty()) {
            space(10)
            note("Bunlarda (${risky.take(3).joinToString { Apps.labelOf(this, it) }}${if (risky.size > 3) "…" else ""}) işin genelde ne kadar sürer? Açarken geri sayım yerine tek dokunuşla niyet sorarım; bu süre dolunca \"hâlâ işin için mi?\" diye yoklarım. Cevaplarına göre süre kendini ayarlar.", Look.gray)
            val cur = Db.flagInt("ntT").takeIf { it > 0 } ?: 30
            for (m in intArrayOf(10, 20, 30, 45)) option("$m dakika", null, cur == m) { Db.setFlagInt("ntT", m); render() }
        }
        // dikkat dağıtan gerekliler: her zaman mı, yalnız iş/ders saatinde mi
        val split = prof.needed.filter { Auto.kindOf(it) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }
        if (prof.hasWork && split.isNotEmpty()) {
            space(10)
            note("Bunlar ne zaman gerekli? İşaretlersen yalnız ${prof.workName().lowercase(java.util.Locale("tr"))} saatinde gerekli sayılır; akşam ve hafta sonu olağan kurala uyar.", Look.gray)
            for (pkg in split) option("${Apps.labelOf(this, pkg)} · yalnız ${prof.workName().lowercase(java.util.Locale("tr"))} saatinde", null, pkg in prof.needWork, multi = true) {
                if (pkg in prof.needWork) prof.needWork.remove(pkg) else prof.needWork.add(pkg); render()
            }
        }
        // gerekli ama kısa video içeren uygulamalar: üçüncü durum
        val guard = prof.needed.filter { it in Reels.PKGS }
        if (guard.isNotEmpty()) {
            space(10)
            note("Gerekli ama kısa videosu olanlar: işaretlersen serbest zaman dışında Reels/Shorts'a geçince uyarılır, sürerse kapanır.", Look.gray)
            for (pkg in guard) option("${Apps.labelOf(this, pkg)} · kısa videoya karşı koru", null, pkg in Reels.strict(), multi = true) {
                Reels.setStrict(pkg, pkg !in Reels.strict()); render()
            }
        }
    }

    private val WORK_APPS = listOf(
        "com.android.chrome", "org.mozilla.firefox", "com.microsoft.emmx", "com.brave.browser", "com.opera.browser", "com.sec.android.app.sbrowser",
        "com.google.android.youtube", "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.gm",
        "com.google.android.apps.docs", "com.google.android.apps.classroom", "us.zoom.videomeetings", "com.microsoft.teams",
        "com.google.android.apps.tachyon", "com.linkedin.android", "com.instagram.android", "com.facebook.katana")

    private fun pAnalyze() {
        step("Analiz")
        backBtn.visibility = View.INVISIBLE
        h1("İnceleniyor")
        setNext(false)
        val lines = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(lines)
        val p0 = prof
        Smart.profile = p0
        Thread {
            val a = runCatching { Smart.analyze(applicationContext, p0) }.getOrNull()
            val pl = a?.let { runCatching { Smart.build(applicationContext, it, p0, Smart.current, if (Smart.current == null) p0.tempo.coerceIn(0, 2) else Smart.stage) }.getOrNull() }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                analysis = a; plan = pl
                if (a == null || pl == null) { lines.addView(label("Analiz yapılamadı.", 16f, Look.accent)); return@runOnUiThread }
                val m = pl.getJSONObject("m")
                val steps = ArrayList<String>()
                steps += "Kayıtlar okundu · ${a.days} gün" + if (a.days < 5) " (yetersiz)" else ""
                if (a.days >= 5) {
                    steps += "${m.optInt("apps")} dikkat dağıtıcı uygulama · günde ${Smart.dur(m.optInt("total"))}"
                    steps += "Günde ~${m.optInt("opens")} açılış · ${m.optInt("unlocks")} kilit açma"
                    steps += "En yoğun saat ${Smart.hh(m.optInt("peak") * 60)}"
                    steps += "Engelden kaçış · ${m.optInt("esc")}"
                }
                steps += "Cevapların işlendi · ${prof.workName().ifEmpty { "serbest gün" }}, uyku ${Smart.hh(prof.wake)}–${Smart.hh(prof.sleep)}"
                steps += "${pl.getJSONArray("modes").length()} mod, ${pl.getJSONArray("slots").length()} takvim dilimi oluşturuldu"
                steps.forEachIndexed { i, s ->
                    handler.postDelayed({
                        lines.addView(label("—  $s", 17f).apply { setPadding(0, dp(12), 0, 0); alpha = 0f; animate().alpha(1f).setDuration(300).start() })
                        if (i == steps.size - 1) { setNext(true); nextBtn.text = "Değerlendirmeyi gör" }
                    }, 450L * (i + 1))
                }
            }
        }.start()
    }

    private fun pDiagnosis(pl: JSONObject) {
        step("Değerlendirme")
        h1("Alışkanlığın nerede?")
        val m = pl.optJSONObject("m") ?: JSONObject()
        val conf = arrayOf("düşük", "orta", "yüksek")[pl.optInt("conf").coerceIn(0, 2)]
        note("${pl.optInt("days")} günlük veri · güven $conf", Look.gray)
        space(10)
        if (pl.optInt("days") >= 5) {
            val grid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            grid.addView(metric(Smart.dur(m.optInt("total")), "günlük"), LinearLayout.LayoutParams(0, W, 1f).apply { rightMargin = dp(8) })
            grid.addView(metric("${m.optInt("opens")}", "açılış/gün"), LinearLayout.LayoutParams(0, W, 1f).apply { rightMargin = dp(8) })
            grid.addView(metric(Smart.hh(m.optInt("peak") * 60), "en yoğun"), LinearLayout.LayoutParams(0, W, 1f))
            body.addView(grid)
            space(12)
            m.optJSONArray("hourly")?.let { h -> body.addView(HourBars(this, h), LinearLayout.LayoutParams(M, dp(90))) }
            space(4)
        }
        val f = pl.optJSONArray("findings") ?: JSONArray()
        for (i in 0 until f.length()) {
            val o = f.getJSONObject(i)
            val col = when (o.optInt("l")) { 2 -> Color.rgb(230, 90, 80); 1 -> Color.rgb(230, 170, 60); else -> Color.rgb(90, 190, 120) }
            finding(o.getString("t"), o.getString("d"), col)
        }
        val top = pl.optJSONArray("top")
        if (top != null && top.length() > 0) {
            space(14); label2("Uygulama uygulama")
            for (i in 0 until top.length()) {
                val o = top.getJSONObject(i)
                val ex = if (o.optInt("e") > 0) " · ${o.optInt("e")} kaçış" else ""
                row2(Apps.labelOf(this, o.getString("p")), "günde ${Smart.dur(o.optInt("avg"))} · ${o.optInt("o")} açılış · ${Smart.hh(o.optInt("pf") * 60)}–${Smart.hh(o.optInt("pt") * 60)} %${o.optInt("ps")}$ex")
            }
        }
        note("Bu bir tıbbi teşhis değil; kullanım verine dayalı bir değerlendirme.", Look.dim)
        nextBtn.text = "Tedavi planı"
    }

    private fun pTreatment(pl: JSONObject) {
        step("Tedavi planı")
        h1("Sana özel hafta")
        p("Kademe ${pl.optInt("stage")} / 3. Her hafta sonucuna göre bir adım ilerler ya da geri çekilir.")
        space(10)
        val modes = pl.optJSONArray("modes") ?: JSONArray()
        val colors = HashMap<Int, Int>()
        for (i in 0 until modes.length()) modes.getJSONObject(i).let { colors[it.getInt("id")] = typeColor(it.getJSONArray("types").getInt(0)) }
        pl.optJSONArray("strip")?.let { body.addView(WeekStrip(this, it, colors), LinearLayout.LayoutParams(M, dp(7 * 22 + 26))) }
        space(6)
        for (i in 0 until modes.length()) {
            val o = modes.getJSONObject(i)
            val c = colors[o.getInt("id")] ?: Look.accent
            modeCard(o, c, pl)
        }
        val apps = pl.optJSONArray("apps") ?: JSONArray()
        if (apps.length() > 0) {
            space(16); label2("Günlük haklar")
            note("Her uygulama kendi ortalamasından kademeli iner; birden sıfıra inmez.", Look.gray)
            for (i in 0 until apps.length()) {
                val o = apps.getJSONObject(i)
                val ch = if (o.optInt("from") > 0) "${o.optInt("from")} → ${o.optInt("to")} dk" else "${o.optInt("to")} dk"
                row2("${Apps.labelOf(this, o.getString("p"))}  ·  $ch", "ortalama ${Smart.dur(o.optInt("avg"))} · ${o.optString("v")}")
            }
        }
        if (viewOnly) { nextBtn.text = "Kapat"; nextBtn.setOnClickListener { showHome() } }
        else nextBtn.text = "Devam"
    }

    /** İlk hafta: 0 sıkı, 1 tam, 2 gevşek */
    private var nasil = 1
    private fun pNasil() {
        step("İlk haftan")
        backBtn.visibility = View.INVISIBLE
        h1("Plan nasıl geldi?")
        p("Cevabın yeni haftaya yansır.")
        space(8)
        listOf("Sıkı geldi" to "Bir adım yumuşatırım", "Tam geldi" to "Kullanımına göre devam ederim", "Gevşek geldi" to "Bir adım ilerletirim")
            .forEachIndexed { i, (t, sub) -> option(t, sub, nasil == i) { nasil = i; render() } }
        nextBtn.text = "Devam"
        nextBtn.setOnClickListener {
            buzz()
            val pend = Smart.pendingPlan ?: return@setOnClickListener go(idx + 1)
            val cur = Smart.stage; val want = Smart.stageFor(nasil, cur, pend.optInt("stage"))
            Db.setFlagInt("planNasil", nasil + 1)
            // en alt kademede de sıkı geldiyse yumuşatacak yer tempodur
            prof = Smart.profile.also { if (nasil == 0 && cur == 0 && it.tempo > 0) it.tempo-- }
            if (want == pend.optInt("stage") && prof.tempo == Smart.profile.tempo) { plan = pend; go(idx + 1); return@setOnClickListener }
            setNext(false); nextBtn.text = "Hazırlanıyor…"
            Thread {
                val pl = runCatching { val ep = prof.copy(); Smart.build(applicationContext, Smart.analyze(applicationContext, ep), ep, Smart.current, want).put("weekly", true) }.getOrNull()
                runOnUiThread { if (!isFinishing) { plan = pl ?: pend; go(idx + 1) } }
            }.start()
        }
    }

    private fun pChanges(pl: JSONObject) {
        step("Haftalık kontrol")
        backBtn.visibility = View.INVISIBLE
        h1("Bu hafta ne değişti?")
        val goals = Smart.GOALS.indices.filter { prof.goals and (1 shl it) != 0 }.map { Smart.GOALS[it].lowercase(java.util.Locale("tr")) }
        if (goals.isNotEmpty()) p("Hatırla: ${goals.joinToString(", ")}.")
        space(8)
        val d = pl.optJSONArray("diff") ?: JSONArray()
        for (i in 0 until d.length()) bullet(d.getString(i))
        Kapi.weekLines().takeIf { it.isNotEmpty() }?.let { ls -> space(10); label2("Gevşetmeler"); ls.forEach { bullet(it) } }
        Kapi.suggestion(pl.optInt("stage") < Smart.stage)?.let { (t, why) ->
            space(12)
            note(why, Look.amber)
            option(if (prof.tempo == t) "✓ ${Kapi.NAMES[t]} tempoya geçilecek" else "${Kapi.NAMES[t]} tempoya geç", "Yeni haftayla birlikte geçerli", prof.tempo == t) {
                prof.tempo = if (prof.tempo == t) Kapi.tempo else t; render()
            }
        }
        nextBtn.text = "Değerlendirme"
    }

    private fun pStart() {
        step("Başlat")
        backBtn.visibility = View.VISIBLE
        h1(if (weekly) "Yeni haftayı başlatalım mı?" else "Planı başlatalım mı?")
        p("Takvimin tamamen bu planla değişir. " + "Saatlerini ve günlük haklarını artık plan belirler." +
            " Namaz ve Sessizlik değişmez.")
        space(10)
        plan?.let { pl -> runCatching { Smart.tomorrow(pl, prof) }.getOrDefault(emptyList()).takeIf { it.isNotEmpty() }?.let { l ->
            label2("Yarın şöyle geçecek")
            for (sg in l) body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(7), 0, dp(7))
                addView(label("${Smart.hh(sg.from)}–${Smart.hh(sg.to)}", 15f, Look.gray), LinearLayout.LayoutParams(dp(112), W))
                addView(LinearLayout(this@SmartActivity).apply { orientation = LinearLayout.VERTICAL; addView(label(sg.name, 16f)); addView(label(sg.what, 13f, Look.gray)) }, LinearLayout.LayoutParams(0, W, 1f))
            })
            space(12)
        } }
        bullet("Planım sayfası: Bugün › Akıllı plan kartı ya da Ayarlar › Planım")
        bullet("7 gün sonra haftalık kontrol hazırlanır; değişiklikler gerekçesiyle gösterilir.")
        bullet("Bekleme ekranında \"iş/ders\" seçtiğin oturumlar sayılmaz.")
        nextBtn.text = "Planı başlat"
        nextBtn.setOnClickListener {
            val pl = plan ?: return@setOnClickListener
            val loosen = weekly && (pl.optJSONArray("diff")?.toString()?.contains("bir adım geri") == true)
            // yeni hafta yalnızca ilk kurulumda ve haftalık kontrolde başlar; soruları yeniden yanıtlamak haftayı değiştirmez
            val first = Smart.current == null
            // soruları yeniden yanıtlamak bugünü gevşetmenin yolu olmasın: bugün eski saatlerle biter, yeni saatler yarından
            val doIt = {
                // soruları yeniden yanıtlamak bugünü gevşetmenin yolu olmasın: yeni saatler bugün ancak serbest süreyi artırmıyorsa hemen geçerli
                val reanswer = !weekly && !first
                val cal = java.util.Calendar.getInstance()
                val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
                val hadEdit = BugunPlan.edited()
                if (reanswer && !hadEdit) BugunPlan.saveRaw(BugunPlan.base(cal), cal)       // eski numaralarla; apply çevirir
                Smart.profile = prof; Smart.apply(this, pl, prof, newWeek = weekly || first); Smart.applyDays(prof); kvSec?.let { KisaHak.hak = it }; kvSec = null
                var msg = if (weekly || first) "Plan başladı" else "Plan güncellendi"
                if (reanswer) {
                    val old = BugunPlan.current(cal); val nb = BugunPlan.base(cal)
                    if (BugunPlan.canAdopt(old, nb, nowMin)) {
                        val m = BugunPlan.mergeFuture(old, nb, nowMin)
                        if (m.contentEquals(nb)) BugunPlan.clear() else BugunPlan.save(m)
                        Db.setFlagStr("bpFrozen", ""); msg = "Plan güncellendi; yeni saatler hemen geçerli"
                    } else {
                        BugunPlan.save(old); Db.setFlagStr("bpFrozen", Db.today())
                        msg = "Plan güncellendi. Yeni saatler bugün serbest süreyi artırdığı için yarından geçerli"
                    }
                }
                buzz(); toast(msg); showHome()
            }
            if (loosen) looseConfirm("Bazı kısıtlar gevşiyor", "Geçen haftaya göre bir adım geri çekiliyor.") { doIt() }
            else if (!weekly && !first && looserThanNow(pl)) {
                val why = looserWhy(pl)
                Kapi.permanent(this, "Yeni cevaplarla plan", "Yeni cevapların planı gevşetiyor: $why.", "profile", prof.toJson().toString()) { doIt() }
            } else doIt()
        }
    }

    /** Yeni cevaplar planı gevşetiyor mu: tempo düştü, serbest saat arttı ya da gerekli uygulama eklendi */
    private fun looserWhy(pl: JSONObject): String {
        val old = Smart.profile; val cur = Smart.current
        val out = ArrayList<String>()
        if (prof.tempo < old.tempo) out += "tempo ${Kapi.NAMES[old.tempo]} → ${Kapi.NAMES[prof.tempo]}"
        fun freeHours(p: JSONObject?): Int { val s = p?.optJSONArray("strip") ?: return 0; var n = 0
            for (d in 0 until s.length()) s.optJSONArray(d)?.let { a -> for (h in 0 until a.length()) if (a.optInt(h) < 0) n++ }; return n }
        val fo = freeHours(cur); val fn = freeHours(pl)
        if (cur != null && fn > fo) out += "haftada ${fn - fo} saat daha serbest"
        if (Smart.uykuAcilan(old, prof) > 0) out += if (old.shift == 2) "vardiyalarda uyku saati kısalıyor ya da kayıyor" else "uyku ${Smart.hh(old.sleep)}–${Smart.hh(old.wake)} → ${Smart.hh(prof.sleep)}–${Smart.hh(prof.wake)}"
        if ((old.needWork - prof.needWork).any { it in prof.needed }) out += "gerekli uygulama iş/ders saati dışında da gerekli oldu"
        if ((prof.needed - old.needed).isNotEmpty()) out += "${(prof.needed - old.needed).size} uygulama gerekli olarak eklendi"
        prof.days?.let { d -> Smart.DAY_CATS.forEachIndexed { i, k -> val add = d[i] and Db.catDays(k).inv()
            if (add != 0) out += "${Auto.kindName(k).lowercase(java.util.Locale("tr"))} ${Veli.daysText(add)} açılıyor" } }
        return out.joinToString(", ")
    }
    private fun looserThanNow(pl: JSONObject) = Smart.current != null && looserWhy(pl).isNotEmpty()

    // ================================================================ Planım

    private fun showHome() {
        homeMode = true; weekly = false; viewOnly = false
        pages.clear(); pages += { home() }; idx = 0
        render()
    }

    private fun home() {
        val cur = Smart.current ?: run { startSetup(true); return }
        backBtn.text = "Kapat"; backBtn.setOnClickListener { finish() }
        nextBtn.visibility = View.GONE
        body.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            addView(pageTitle("Planım"), LinearLayout.LayoutParams(0, -2, 1f)); addView(yardim("plan")) })
        p("${Plan.week}. hafta · kademe ${cur.optInt("stage")} / 3 · şu an: ${Policy.current().mode.name}")
        space(10)
        // sade gösterge: bugün hangi saatte ne oluyor
        label2("Bugün plan ne yapıyor?")
        runCatching { Smart.todayPlan() }.getOrDefault(emptyList()).forEach { sg ->
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                if (sg.now) background = cardBg(12)
                addView(label("${Smart.hh(sg.from)}–${Smart.hh(sg.to)}  ·  ${sg.name}" + if (sg.now) "  (şimdi)" else "", 16f, if (sg.now) Look.accent else Look.fg))
                addView(label(sg.what, 13f, Look.gray))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
        // kategori günleri (yalnız telefonda olan türler; her gün açık olanlar yazılmaz)
        Smart.DAY_CATS.filter { k -> Db.catDays(k) != 127 && Apps.cache.any { Auto.kindOf(it.pkg) == k } }.takeIf { it.isNotEmpty() }?.let { ks ->
            note("Açık günler: " + ks.joinToString(" · ") { k -> "${Auto.kindName(k).lowercase(java.util.Locale("tr"))} ${Veli.daysText(Db.catDays(k))}" + if (!Veli.open(k)) " (bugün kapalı)" else "" }, Look.fg)
        }
        // tempo, bekleyen istek (24 saat), acil durum hakkı
        note("Tempo: ${Kapi.NAMES[Kapi.tempo]} · bugün Serbest için ${Kapi.freeLeft()}/${Kapi.budget()} dk" + if (Kapi.strict) " · ${Kapi.countToday()}/${Kapi.CAP} gevşetme · bu ay ${Kapi.acilLeft()} acil durum hakkı" else "", Look.gray)
        Kapi.pending()?.let { pd ->
            if (pd.ready()) bigAction("Bekleyen istek: ${pd.label}", "24 saat doldu. Hâlâ istiyorsan onayla; istemiyorsan vazgeç.") { Kapi.confirmPending(this) { if (Smart.current == null) finish() else render() } }
            else {
                val left = ((pd.readyAt - System.currentTimeMillis()) / 3_600_000L).toInt().coerceAtLeast(0)
                bigAction("Bekleyen istek: ${pd.label}", "${left + 1} saat içinde onayına sunulacak. Vazgeçmek için dokun.") {
                    Pencere(this).setTitle("İstekten vazgeç?").setMessage(pd.label)
                        .setNegativeButton("Beklesin", null).setPositiveButton("Vazgeç") { _, _ -> Kapi.clearPending(); Db.logInc("kapiCancel"); render() }.show()
                }
            }
        }
        if (Kapi.strict && Kapi.acilLeft() > 0 && !Kapi.sleepNow() && !(Db.overrideMode == 0 && Db.overrideUntil > System.currentTimeMillis()))
            bigAction("Acil durum", "Bu ay ${Kapi.acilLeft()} hakkın var. Planı değiştirmez; seçtiğin süre için askıya alır") { Kapi.acil(this) { render() } }
        Kacan.durum(this).let { k -> if (k.dk > 0) bigAction(Kacan.ad(k), if (k.simdi > 0) "Bugün kullanmadın. Dokun, şimdi başlasın; yarına kalmaz" else k.neden) { Kacan.sor(this) { render() } } }
        val frozen = BugunPlan.edited() && Db.flagStr("bpFrozen") == Db.today()
        if (frozen) note("Bugün eski saatlerle; yeni cevapların yarından geçerli (bugün serbest süreyi artırıyordu).", Look.amber)
        bigAction(if (BugunPlan.edited()) "Bugün planım farklı · düzenlendi" else "Bugün planım farklı",
            "Yalnızca bugün: saatleri kaydır; serbest süre artmaz, yarın normale döner") { homeSub { pToday() } }
        Smart.myWhy().takeIf { it.isNotEmpty() }?.let { note("Kendi sözün: \u201c$it\u201d", Look.accent) }
        space(14)
        if (Smart.pendingPlan != null) {
            bigAction("Haftalık kontrol hazır", "Geçen haftanın sonucu ve yeni plan") { startWeekly() }
        } else {
            val left = 7 - ((System.currentTimeMillis() - Plan.since) / 86_400_000L).toInt()
            note("Haftalık kontrol ${left.coerceAtLeast(0)} gün sonra.", Look.gray)
        }
        space(8)
        if (Vicdan.acik) bigAction(Vicdan.ad(), Vicdan.durum()) { Vicdan.sor(this) { render() } }
        bigAction("Değerlendirme", "Alışkanlığın, bulgular, uygulama uygulama") { homeSub { pDiagnosis(cur) } }
        bigAction("Takvim ve modlar", "Hangi saatte ne kapalı, neden") { homeSub { pTreatment(cur) } }
        if (Smart.profile.shift == 2) bigAction("Vardiyam", "Önümüzdeki günler: hangi gün hangi vardiya") { homeSub { pShifts() } }
        bigAction("Soruları yeniden yanıtla", "Okul/iş, uyku, saatlerin değiştiyse") { startSetup(false) }
        val per = Smart.period
        if (per != null) {
            val left = ((per.end - System.currentTimeMillis()) / 86_400_000L + 1).toInt()
            bigAction("Dönem: ${per.name} · $left gün", "Uyku ${Smart.hh(per.sleep)}–${Smart.hh(per.wake)}. Bitirmek için dokun") {
                looseConfirm("${per.name} dönemi bitsin mi?", "Normal planına dönülür.", 15) {
                    Thread { runCatching { Smart.endPeriod(applicationContext) }; runOnUiThread { toast("Normal plana dönüldü"); render() } }.start()
                }
            }
        } else bigAction("Dönem başlat", "Ramazan, tatil ya da sınav: geçici saatler, sonra eski plana dönüş") { periodSetup() }
        space(20)
        if (!Vicdan.acik) textLink("Mola ver") { Vicdan.sor(this) { render() } }
        textLink("Planı durdur") {
            Kapi.permanent(this, "Planı durdur", "Plan kalkınca sosyal medya, video, oyun ve tarayıcı hep bekletmeli olur; serbest saat kalmaz. Ara vermek istiyorsan \"Mola ver\" yeter.", "stop") { Smart.stop(); finish() }
        }
    }

    private fun periodSetup() {
        // ayda birden fazla dönem: gevşetme gibi bekletir ve haftalık kontrolde görünür
        val recent = Smart.periodLog()
        if (recent.isNotEmpty()) {
            looseConfirm("Bu ay ${recent.size}. dönem", "Son 30 günde \"${recent.last().second}\" dönemi açtın. Sık açılan dönem planı boşa çıkarır; gerçekten gerekiyorsa devam et.") { periodPick() }
        } else periodPick()
    }

    private fun periodPick() {
        choose("Hangi dönem?", Smart.PERIODS.toList()) { w ->
            val name = Smart.PERIODS[w]
            val base = Smart.profile
            val defWake = if (w == 0) 3 * 60 + 30 else base.wake
            val defSleep = if (w == 0) 23 * 60 else base.sleep
            saatAralik("$name: uyku saatin", "Yatış", defSleep, if (w == 0) "Kalkış (sahur)" else "Kalkış", defWake) { sleep, wake ->
                run {
                    // sınav: en fazla bir hafta (sınav haftası); tatil ve Ramazan daha uzun olabilir
                    val opts = if (w == 2) intArrayOf(3, 5, 7) else intArrayOf(7, 14, 21, 30)
                    choose("Kaç gün?", opts.map { "$it gün" }) { di ->
                        val d = opts[di]
                        val arg = JSONObject().put("n", name).put("wk", wake).put("sl", sleep).put("wo", w == 1).put("d", d).toString()
                        Kapi.permanent(this, "$name dönemi ($d gün)", "Uyku ${Smart.hh(sleep)}–${Smart.hh(wake)}. Dönem bitince normal plana dönülür.", "period", arg) {
                            toast("Plan $name saatlerine göre kuruluyor…")
                            Thread {
                                runCatching { Smart.startPeriod(applicationContext, name, wake, sleep, workOff = w == 1, days = d) }
                                runOnUiThread { if (!isFinishing) { toast("$name dönemi başladı"); render() } }
                            }.start()
                        }
                    }
                }
            }
        }
    }

    /** Bugünlük plan düzenleme */
    private fun pToday() {
        h1("Bugün planım farklı")
        p("Yalnızca bugün için. Serbest saat artmaz, başka saate kayar; yatış en çok 1 saat ileri alınır; geçmiş saatler değişmez. Gevşeten değişiklik 30 sn bekletir. Yarın plan kendiliğinden normale döner.")
        space(8)
        val cal = java.util.Calendar.getInstance()
        val base = BugunPlan.base(cal); val cur = BugunPlan.current(cal)
        val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        val segs = BugunPlan.segs(cur).filter { it.to > nowMin }
        if (segs.isEmpty()) p("Bugün için değiştirilecek saat kalmadı.")
        for (sg in segs) {
            val changed = (sg.from / BugunPlan.CELL until sg.to / BugunPlan.CELL).any { cur[it] != base[it] }
            val what = if (sg.mode < 0) "serbest" else Db.mode(sg.mode)?.let { Smart.describe(it) } ?: ""
            val nm = runCatching { Smart.nameAt(cal, sg.from, sg.mode) }.getOrNull() ?: sg.name
            option("${Smart.hh(sg.from)}–${Smart.hh(sg.to)}  ·  $nm" + if (changed) "  (bugün değişti)" else "", what, changed) { segMenu(sg, cur, base, nowMin) }
        }
        if (BugunPlan.edited()) {
            space(10)
            textLink("Bugünü plana döndür") {
                val go = { BugunPlan.clear(); toast("Bugün yine plandaki gibi"); homeSub { pToday() } }
                if (BugunPlan.loosens(cur, base, nowMin)) Kapi.instant(this, "Plana dönülsün mü?", "Plandaki saatlere dönmek bugün bazı saatleri gevşetiyor.", kind = "bp") { go() } else go()
            }
        }
        BugunPlan.recurring().takeIf { it.isNotEmpty() }?.let { r ->
            space(10)
            note("Tekrar edenler: " + r.joinToString(" · ") { "${it.first} ${it.second} ${it.third}" } + ". Kalıcı olsun istersen Soruları yeniden yanıtla; yeni saatler yarından geçerli olur.", Look.gray)
        }
    }

    private fun segMenu(sg: BugunPlan.Seg, cur: IntArray, base: IntArray, nowMin: Int) {
        val ops = listOf(
            Triple("30 dk erkene al", "erkene aldın") { BugunPlan.shift(cur, sg, -30) },
            Triple("1 saat erkene al", "erkene aldın") { BugunPlan.shift(cur, sg, -60) },
            Triple("30 dk geç saate al", "geç saate aldın") { BugunPlan.shift(cur, sg, 30) },
            Triple("1 saat geç saate al", "geç saate aldın") { BugunPlan.shift(cur, sg, 60) },
            Triple("30 dk erken bitsin", "erken bitirdin") { BugunPlan.moveEnd(cur, sg, sg.to - 30) },
            Triple("1 saat erken bitsin", "erken bitirdin") { BugunPlan.moveEnd(cur, sg, sg.to - 60) },
            Triple("30 dk geç bitsin", "uzattın") { BugunPlan.moveEnd(cur, sg, sg.to + 30) },
            Triple("1 saat geç bitsin", "uzattın") { BugunPlan.moveEnd(cur, sg, sg.to + 60) })
        choose("${Smart.hh(sg.from)}–${Smart.hh(sg.to)} · ${sg.name}", ops.map { it.first }) { k ->
            val (_, op, f) = ops[k]
            val nw = f()
            if (nw == null) { toast("Bu değişiklik olmuyor"); return@choose }
            BugunPlan.check(cur, nw, base, nowMin)?.let { toast(it); return@choose }
            val loose = BugunPlan.loosens(cur, nw, nowMin)
            val go = { BugunPlan.save(nw); BugunPlan.log(sg, op, loose); toast("Bugünkü plan güncellendi"); homeSub { pToday() } }
            if (loose) Kapi.instant(this, "Bugünkü plan gevşesin mi?", "Bazı saatler bugün daha serbest olacak. Toplam serbest süre aynı kalır; haftalık kontrolde görünür.", kind = "bp") { go() } else go()
        }
    }

    private fun homeSub(page: () -> Unit) {
        viewOnly = true
        pages.clear(); pages += page; idx = 0
        render()
        backBtn.text = "Geri"; backBtn.setOnClickListener { showHome() }
        nextBtn.visibility = View.GONE
        progress.removeAllViews()
    }

    // ================================================================ görünüm parçaları

    private fun typeColor(t: Int): Int = when (t) {
        Smart.T_SLEEP -> Color.rgb(88, 86, 214)
        Smart.T_WORK -> Color.rgb(226, 85, 72)
        Smart.T_MORNING -> Color.rgb(240, 160, 50)
        Smart.T_BED -> Color.rgb(170, 100, 210)
        Smart.T_SOCIAL -> Color.rgb(70, 180, 110)
        else -> Look.accent
    }

    private fun button(t: String, primary: Boolean, onClick: () -> Unit) = MetinView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 16f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else Look.fg)
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); if (primary) setColor(Look.accent) else { setColor(Look.card); setStroke(dp(1), Look.cardStroke) } }
        setOnClickListener { buzz(); onClick() }
    }

    private fun h1(t: String) = body.addView(label(t, 30f).apply {
        typeface = Typeface.create(Look.font, Typeface.BOLD); setLineSpacing(0f, 1.05f); letterSpacing = -0.01f
    })
    private fun p(t: String) = body.addView(label(t, 16f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(10), 0, 0) })
    private fun label2(t: String) = body.addView(label(t, 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, dp(4), 0, dp(6)) })
    private fun note(t: String, c: Int) = body.addView(label(t, 13f, c).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(10), 0, 0) })
    private fun space(h: Int) = body.addView(View(this), LinearLayout.LayoutParams(1, dp(h)))
    private fun bullet(t: String) = body.addView(label("•  $t", 15f).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })

    private fun row2(a: String, b: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(4)) }
        box.addView(label(a, 16f)); box.addView(label(b, 13f, Look.gray))
        body.addView(box)
    }

    private fun numbered(n: String, t: String, d: String) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0) }
        r.addView(label(n, 26f, Look.accent).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) }, LinearLayout.LayoutParams(dp(36), W))
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(label(t, 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        c.addView(label(d, 14f, Look.gray).apply { setLineSpacing(0f, 1.25f) })
        r.addView(c, LinearLayout.LayoutParams(0, W, 1f))
        body.addView(r)
    }

    private fun option(t: String, sub: String?, selected: Boolean, multi: Boolean = false, onClick: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat(); setColor(Look.card)
                setStroke(dp(if (selected) 2 else 1), if (selected) Look.accent else Look.cardStroke)
            }
            setOnClickListener { buzz(); onClick() }
        }
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(label(t, 17f))
        if (sub != null) c.addView(label(sub, 13f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, dp(2), 0, 0) })
        box.addView(c, LinearLayout.LayoutParams(0, W, 1f))
        box.addView(label(if (selected) (if (multi) "✓" else "●") else (if (multi) "" else "○"), 18f, if (selected) Look.accent else Look.dim))
        body.addView(box, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
    }

    private fun chip(t: String, on: Boolean, onClick: () -> Unit) = MetinView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 13f * Look.scale; typeface = Look.font
        setTextColor(if (on) Color.WHITE else Look.fg)
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); if (on) setColor(Look.accent) else { setColor(Look.card); setStroke(dp(1), Look.cardStroke) } }
        setOnClickListener { buzz(); onClick() }
    }

    /** Vardiyalı: en çok 3 vardiya, her birinin iş ve uyku saati */
    private fun shiftEditor() {
        p("Vardiyalarını tanımla. Hangi gün hangi vardiyada olduğunu sonra Planım › Vardiyam'dan girersin; yalnız ileriki günleri değiştirebilirsin, bugünü değil.")
        var ok = prof.shifts.isNotEmpty()
        prof.shifts.forEachIndexed { i, s ->
            space(12)
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(label("${i + 1}. vardiya", 17f), LinearLayout.LayoutParams(0, W, 1f))
            if (prof.shifts.size > 1) head.addView(label("Sil", 14f, Look.gray).apply { setPadding(dp(10), dp(6), 0, dp(6)); setOnClickListener { buzz(); prof.shifts.removeAt(i); render() } })
            body.addView(head)
            rangeRow("İş", s[0], s[1], { s[0] = it; render() }, { s[1] = it; render() }, null)
            rangeRow("Uyku", s[2], s[3], { s[2] = it; render() }, { s[3] = it; render() }, null)
            val len = ((s[3] - s[2]) % 1440 + 1440) % 1440
            if (len < 4 * 60) { note("Bu vardiyada uyku ${len / 60} sa ${len % 60} dk görünüyor; yatış ve kalkışı kontrol et.", Look.amber); ok = false }
            else if (len < 6 * 60 + 30) note("Uyku ${len / 60} sa ${len % 60} dk: kısa. Mümkünse bir öğle uykusuyla tamamla.", Look.amber)
        }
        if (prof.shifts.size < 3) {
            space(10)
            body.addView(chip("+ Vardiya ekle", false) { prof.shifts += intArrayOf(8 * 60, 16 * 60, 23 * 60, 6 * 60 + 30); render() }, LinearLayout.LayoutParams(M, dp(44)))
        }
        note("İzin günlerinde uyku, bir sonraki sorudaki saatlerle olur.", Look.gray)
        prof.workDays = 0x7F
        setNext(ok)
    }

    /** Planım › Vardiyam: bugün sabit, ileriki 14 gün seçilir */
    private fun pShifts() {
        h1("Vardiyam")
        p("Hangi gün hangi vardiyadasın? Bugün değişmez; ileriki günleri değiştirebilirsin. Girmediğin günler geçen haftanın aynı günü gibi sayılır.")
        val p0 = Smart.profile
        fun name(i: Int) = if (i < 0 || i >= p0.shifts.size) "İzin" else "${i + 1}. vardiya · ${Smart.hh(p0.shifts[i][0])}–${Smart.hh(p0.shifts[i][1])}"
        val fmt = java.text.SimpleDateFormat("EEE d MMM", Dil.yerel)
        for (off in 0..14) {
            val c = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, off) }
            val i = Smart.shiftOn(off)
            val set = Smart.shiftSet(off) != null
            val title = (if (off == 0) "Bugün" else if (off == 1) "Yarın" else fmt.format(c.time)) + "  ·  " + name(i)
            option(title, if (off == 0) "bugün değişmez" else if (set) null else "geçen haftadan", false) {
                if (off == 0) { toast("Bugünün vardiyası değişmez; yarından itibaren seç"); return@option }
                withParent(title) { choose(title, (p0.shifts.indices.map { name(it) } + "İzin")) { w ->
                    Smart.setShift(off, if (w >= p0.shifts.size) -1 else w)
                    toast("Plan güncelleniyor…")
                    Thread { runCatching { Smart.shiftTick(applicationContext) }; runOnUiThread { if (!isFinishing) homeSub { pShifts() } } }.start()
                } }
            }
        }
    }

    /** Başlangıç–bitiş: iki dokunulabilir saat, isteğe bağlı sil */
    private fun rangeRow(t: String, a: Int, b: Int, onA: (Int) -> Unit, onB: (Int) -> Unit, onDel: (() -> Unit)?) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(10)); background = cardBg(14)
        }
        val uyku = t.startsWith("Uyku")
        fun pick(second: Boolean) = saatAralik(t, if (uyku) "Yatış" else "Başlangıç", a, if (uyku) "Kalkış" else "Bitiş", b, second) { x, y ->
            // yalnız değişen yazılır: kişi dokunmadığı saati kendisi seçmiş sayılmasın
            if (x != a) onA(x); if (y != b) onB(y)
        }
        r.addView(label(t, 15f, Look.gray), LinearLayout.LayoutParams(0, W, 1f))
        r.addView(label(Smart.hh(a), 22f, Look.accent).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(dp(8), dp(6), dp(4), dp(6)); setOnClickListener { buzz(); pick(false) } })
        r.addView(label("–", 20f, Look.gray))
        r.addView(label(Smart.hh(b), 22f, Look.accent).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(dp(4), dp(6), dp(8), dp(6)); setOnClickListener { buzz(); pick(true) } })
        if (onDel != null) r.addView(label("✕", 16f, Look.gray).apply { setPadding(dp(10), dp(6), dp(4), dp(6)); setOnClickListener { buzz(); onDel() } })
        body.addView(r, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
    }


    private fun metric(v: String, k: String): View {
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12)); background = cardBg(14) }
        c.addView(label(v, 20f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); maxLines = 1 })
        c.addView(label(k, 12f, Look.gray))
        return c
    }

    private fun finding(t: String, d: String, col: Int) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, 0) }
        r.addView(View(this).apply { background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(col) } }, LinearLayout.LayoutParams(dp(4), M).apply { rightMargin = dp(12) })
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(label(t, 17f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        c.addView(label(d, 14f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(3), 0, 0) })
        r.addView(c, LinearLayout.LayoutParams(0, W, 1f))
        body.addView(r)
    }

    private fun modeCard(o: JSONObject, col: Int, pl: JSONObject) {
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = cardBg(14) }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col) } }, LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(10) })
        head.addView(label(o.getString("name"), 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        c.addView(head)
        // saatleri
        val id = o.getInt("id")
        val slots = pl.optJSONArray("slots") ?: JSONArray()
        val times = (0 until slots.length()).map { slots.getJSONObject(it) }.filter { it.getInt("m") == id }
            .joinToString("\n") { "${Slot(it.getInt("d"), 0, 0, 0).daysText()}  ${Smart.hh(it.getInt("s"))}–${if (it.getInt("e") >= 1440) "24:00" else Smart.hh(it.getInt("e"))}" }
        c.addView(label(times, 13f, Look.gray).apply { setPadding(0, dp(6), 0, dp(4)) })
        val flags = listOfNotNull(if (o.optBoolean("mute")) "bildirimler bekletilir" else null, if (o.optBoolean("dnd")) "rahatsız etme" else null, if (o.optBoolean("gray")) "gri ekran" else null)
        if (flags.isNotEmpty()) c.addView(label(flags.joinToString(" · "), 13f, Look.gray))
        val rs = o.getJSONArray("rules")
        val word = arrayOf("serbest", "bekleme", "kapalı")
        val byR = (0 until rs.length()).map { rs.getJSONObject(it) }.groupBy { it.getInt("r") }
        for (r in intArrayOf(2, 1, 0)) {
            val l = byR[r] ?: continue
            if (r == 0 && l.size > 4) { c.addView(label("serbest: ${l.size} uygulama", 13f, Look.dim).apply { setPadding(0, dp(8), 0, 0) }); continue }
            c.addView(label(word[r].uppercase(java.util.Locale("tr")), 11f, if (r == 2) Color.rgb(230, 90, 80) else if (r == 1) Color.rgb(230, 170, 60) else Look.gray).apply { letterSpacing = 0.1f; setPadding(0, dp(10), 0, dp(2)) })
            // aynı gerekçeyi birleştir
            l.groupBy { it.optString("w") }.forEach { (why, items) ->
                c.addView(label(items.joinToString(", ") { Apps.labelOf(this, it.getString("p")) }, 15f).apply { setPadding(0, dp(2), 0, 0) })
                c.addView(label(why, 12f, Look.gray))
            }
        }
        body.addView(c, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
    }

    private fun bigAction(t: String, sub: String, onClick: () -> Unit) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16)); background = cardBg(14)
            setOnClickListener { buzz(); onClick() }
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label(t, 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        col.addView(label(sub, 13f, Look.gray))
        c.addView(col, LinearLayout.LayoutParams(0, W, 1f))
        c.addView(label("›", 22f, Look.accent))
        body.addView(c, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
    }

    private fun textLink(t: String, onClick: () -> Unit) = body.addView(label(t, 15f, Look.gray).apply {
        setPadding(0, dp(12), 0, dp(12)); setOnClickListener { onClick() }
    })

    /** 24 saatlik kullanım çubukları */
    private class HourBars(ctx: Context, val h: JSONArray) : View(ctx) {
        private val pb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.accent }
        private val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.gray; textSize = 9f * ctx.resources.displayMetrics.scaledDensity }
        override fun onDraw(c: Canvas) {
            val max = (0 until h.length()).maxOf { h.optInt(it) }.coerceAtLeast(1)
            val lh = pt.textSize + 6
            val bw = width / 24f
            for (i in 0..23) {
                val v = h.optInt(i)
                val bh = (height - lh) * v / max
                pb.alpha = if (v == max) 255 else 150
                c.drawRoundRect(i * bw + 2, height - lh - bh, (i + 1) * bw - 2, height - lh, 3f, 3f, pb)
                if (i % 6 == 0) c.drawText(String.format("%02d", i), i * bw, height.toFloat() - 2, pt)
            }
        }
    }

    /** Haftalık şerit: 7 gün × 24 saat, mod renkleri */
    private class WeekStrip(ctx: Context, val strip: JSONArray, val colors: Map<Int, Int>) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.gray; textSize = 10f * ctx.resources.displayMetrics.scaledDensity }
        override fun onDraw(c: Canvas) {
            val lw = pt.textSize * 2.6f
            val rowH = (height - pt.textSize - 8) / 7f
            val cw = (width - lw) / 24f
            for (d in 0 until minOf(7, strip.length())) {
                val r = strip.getJSONArray(d)
                c.drawText(Dil.t(Slot.DAY_NAMES[d]), 0f, d * rowH + rowH * 0.7f, pt)
                for (h in 0..23) {
                    val m = r.optInt(h, -1)
                    p.color = colors[m] ?: Look.card
                    c.drawRoundRect(lw + h * cw + 1, d * rowH + 2, lw + (h + 1) * cw - 1, (d + 1) * rowH - 2, 3f, 3f, p)
                }
            }
            for (h in intArrayOf(0, 6, 12, 18)) c.drawText(String.format("%02d", h), lw + h * cw, height.toFloat() - 2, pt)
        }
    }
}
