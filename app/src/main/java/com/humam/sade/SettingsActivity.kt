package com.humam.sade

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ScrollView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

/**
 * Ayarlar: ana sayfada kategoriler, her kategori kendi sayfasında.
 * Sayfa intent ile seçilir: page = setup | features | notif | limits | look | prayer | content | privacy
 */
class SettingsActivity : PageActivity() {

    private var page = ""
    private var latEt: EditText? = null
    private var lonEt: EditText? = null
    private var offEt: EditText? = null
    private var waitEt: EditText? = null
    private var remindEt: EditText? = null
    private var contentEt: EditText? = null
    private var prayerMinEt: EditText? = null
    private var previewTv: TextView? = null
    private var listBox: LinearLayout? = null
    private var hiddenBox: LinearLayout? = null
    private var setupSub: TextView? = null
    private var pinSwitch: android.widget.Switch? = null
    private var zikrEt: EditText? = null
    private var zikrCountEt: EditText? = null
    private var goalEt: EditText? = null
    private var workCapEt: EditText? = null
    private var breakEt: EditText? = null
    private var sessWarnEt: EditText? = null
    private var dailyWarnEt: EditText? = null
    private var pinInternal = false
    private val yolNums = mutableMapOf<String, EditText>()
    private var yolZikrEt: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = intent.getStringExtra(PAGE) ?: ""
        if (locked()) { unlockThen { buildPage(); findLater(); kitapSec() }; return }
        buildPage()
        findLater()
        kitapSec()
    }
    /** Kitap yedeği istendi: dosya seçici hemen açılır */
    private fun kitapSec() { if (intent.getBooleanExtra(KITAP, false)) { intent.removeExtra(KITAP); @Suppress("DEPRECATION") runCatching { startActivityForResult(Backup.pickIntent(), REQ_KITAP) } } }

    // ================================================================ arama

    private val PAGE_TITLES = listOf(
        "sorun" to "Düzgün çalışmıyor mu?", "setup" to "Kurulum ve izinler", "gate" to "Bekleme ekranı", "bildirim" to "Bildirimler", "limits" to "Modlar ve yeni gün",
        "cats" to "Kategoriler", "prayer" to "Namaz", "yol" to "Ahiret Yolum",
        "look" to "Tema ve ana ekran", "content" to "Ayet, hadis ve sözler", "genc" to "Gençler için kurulum",
        "security" to "PIN ve kilit", "backup" to "Yedekleme", "privacy" to "Gizlilik", "ogren" to "Okuma ve öğrenme")

    private class Hit(val text: String, val page: String, val pageTitle: String)
    private var index: List<Hit>? = null
    private var indexing = false

    private fun norm(s: String) = s.lowercase(java.util.Locale("tr")).replace('ı', 'i').replace('ş', 's').replace('ğ', 'g')
        .replace('ü', 'u').replace('ö', 'o').replace('ç', 'c').replace('â', 'a').replace('î', 'i').replace('û', 'u')

    /** Her sayfayı görünmeden kurup içindeki yazıları toplar (bir kez) */
    private fun buildIndex(): List<Hit> {
        index?.let { return it }
        val out = ArrayList<Hit>()
        val saved = col; val savedPage = page; indexing = true
        for ((p, t) in PAGE_TITLES) {
            val tmp = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col = tmp; page = p
            runCatching { buildPageFor(p) }
            fun walk(v: View) {
                if (v is TextView && v !is EditText) v.text?.toString()?.trim()?.let { if (it.length in 2..160 && !it.startsWith("›")) out += Hit(it, p, t) }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(tmp)
        }
        col = saved; page = savedPage; indexing = false
        // görünmeden kurulan sayfaların alanları kaydedilmesin
        latEt = null; lonEt = null; offEt = null; waitEt = null; remindEt = null; contentEt = null; prayerMinEt = null; previewTv = null
        listBox = null; hiddenBox = null; pinSwitch = null; zikrEt = null; zikrCountEt = null; goalEt = null; workCapEt = null
        breakEt = null; sessWarnEt = null; dailyWarnEt = null; yolNums.clear(); yolZikrEt = null; catLimitEts.clear(); catWaitEts.clear(); catDaysSel.clear()
        pagesBox = null; backupInfo = null
        runCatching { Perms.items(this).forEach { out += Hit(it.title, "setup", "Kurulum ve izinler"); out += Hit(it.why, "setup", "Kurulum ve izinler") } }
        out += Hit("Akıllı planlama: sorular, kullanım analizi, haftalık kontrol, gerekli uygulamalar", "plan", "Akıllı planlama")
        // ana sayfadaki eylem satırları; ikinci satır yalnız aramada eşleşir
        out += Hit("Ben Medyacıyım\nişim sosyal medya medyacı reels hakkı içerik üretici reels shorts kısa video iş akış", "medya", "Modlar ve yeni gün")
        out += Hit("Günlük kısa video sınırı\nreels shorts tiktok kaç video hak kaydırma sayı limit", "gate", "Bekleme ekranı")
        out += Hit("Tarayıcım\ntarayıcı chrome firefox opera brave edge internet bilinmeyen", "tarayici", "Kurallar")
        out += Hit("Ana ekranı düzenle\nana ekran kısayol araç pano kitap kart tarih hicri miladi görev kartı parça sıra", "ev", "Tema ve ana ekran")
        out += Hit("Yenilikler ve kısa anket\ngüncelleme notu sürüm soru test deneme görüş", "yeni", "Yardım")
        out += Hit("Mola ver\nkuralları kapat engelleri kapat durdur ara ver zorluyor silesim geliyor tatil", "mola", "Kurallar")
        out += Hit("Planı durdur\nplanı kapat akıllı planlama bitir", "plan", "Planım · en altta")
        return out.distinctBy { it.page + "|" + it.text }.also { index = it }
    }

    private fun searchBox() {
        // yazı alanı renklendirilmez: Bahar'da kırmızı/pembe tonda yazı okunmuyordu
        val et = styleField(EditText(this)).apply {
            hint = Dil.t("Ayarlarda ara (ör. kısa video, PIN, tema)")
            textSize = 16f * Look.scale; isSingleLine = true
        }
        col.addView(et, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(8); bottomMargin = dp(4) })
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(results)
        val start = col.childCount
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) {
                val q = norm(e?.toString()?.trim() ?: "")
                for (i in start until col.childCount) col.getChildAt(i).visibility = if (q.length < 2) View.VISIBLE else View.GONE
                results.removeAllViews()
                if (q.length < 2) return
                val words = q.split(' ').filter { it.isNotEmpty() }
                val hits = buildIndex().filter { h -> val n = norm(Dil.t(h.text) + " " + Dil.t(h.pageTitle)); words.all { n.contains(it) } }
                    .sortedBy { if (norm(it.text).startsWith(words[0])) 0 else 1 }.take(40)
                if (hits.isEmpty()) { results.addView(label("Bulunamadı.", 15f, Look.gray).apply { setPadding(0, dp(14), 0, 0) }); return }
                for (h in hits) results.addView(LinearLayout(this@SettingsActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(12), 0, dp(10))
                    addView(label(h.text.lineSequence().first(), 17f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
                    addView(label("${h.pageTitle}  ›", 13f, Look.accent))
                    setOnClickListener {
                        buzz()
                        if (h.page == "medya") Medya.sor(this@SettingsActivity) { recreate() }
                        else if (h.page == "tarayici") Tarayici.sor(this@SettingsActivity) { recreate() }
                        else if (h.page == "ev") startActivity(Intent(this@SettingsActivity, MainActivity::class.java).putExtra(MainActivity.EXTRA_EV, true))
                        else if (h.page == "yeni") startActivity(Intent(this@SettingsActivity, YeniActivity::class.java))
                        else if (h.page == "mola") Vicdan.sor(this@SettingsActivity) { recreate() }
                        else if (h.page == "plan") go("plan")
                        else startActivity(Intent(this@SettingsActivity, SettingsActivity::class.java).putExtra(PAGE, h.page).putExtra(FIND, h.text))
                    }
                })
            }
        })
    }

    /** Aramadan gelindiyse: aranan satıra kaydır ve kısa süre vurgula */
    private fun findLater() {
        val f = intent.getStringExtra(FIND) ?: return
        col.postDelayed({
            fun find(v: View): TextView? {
                if (v is TextView && v !is EditText && v.text?.toString()?.trim() == f) return v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
                return null
            }
            val tv = find(col) ?: return@postDelayed
            var y = 0; var v: View = tv
            while (v !== col) { y += v.top; v = (v.parent as? View) ?: break }
            (col.parent as? ScrollView)?.smoothScrollTo(0, (y - dp(80)).coerceAtLeast(0))
            val bg = tv.background
            tv.setBackgroundColor(android.graphics.Color.argb(70, android.graphics.Color.red(Look.accent), android.graphics.Color.green(Look.accent), android.graphics.Color.blue(Look.accent)))
            tv.postDelayed({ tv.background = bg }, 1800)
        }, 350)
    }

    /** Ayar kilidi: PIN varsa ve kilit açıksa ayarlara girmek PIN ister (ana ekrana dönene kadar, en çok 10 dk). */
    private fun locked(): Boolean =
        Db.pinOn && Db.flag("settingsLock") && page != "look" && !Veli.parentNow()

    private fun unlockThen(go: () -> Unit) {
        val et = styleField(EditText(this)).apply {
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = Dil.t("PIN")
        }
        Pencere(this)
            .setTitle("Ayarlar kilitli")
            .setMessage("Sorumlunun PIN'ini gir.")
            .setView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(fieldBox(et))
                addView(label("PIN'i unuttum  ›", 14f, Look.gray).apply {
                    setPadding(dp(24), dp(12), dp(24), dp(4))
                    setOnClickListener { forgotPin { recreate() } }
                })
            })
            .setCancelable(false)
            .setNegativeButton("Vazgeç") { _, _ -> finish() }
            .setNeutralButton("Yalnız görünüm") { _, _ -> startActivity(Intent(this, SettingsActivity::class.java).putExtra(PAGE, "look")); finish() }
            .setPositiveButton("Aç") { _, _ ->
                if (pinOk(et.text.toString())) go()
                else { toast("PIN yanlış"); finish() }
            }
            .show()
    }

    private fun buildPage() = buildPageFor(page)

    private fun buildPageFor(p: String) {
        when (p) {
            "setup" -> setupPage()
            "sorun" -> sorunPage()
            "features", "gate" -> gatePage()
            "security" -> securityPage()
            "cats" -> catsPage()
            "limits" -> limitsPage()
            "look" -> lookPage()
            "prayer" -> prayerPage()
            "content" -> contentPage()
            "privacy" -> privacyPage()
            "yol" -> yolPage()
            "backup" -> backupPage()
            "genc" -> gencPage()
            "plan" -> planPage()
            "bildirim", "koc", "notif" -> bildirimPage()   // eski adlar: önceki sürümün bildirimlerindeki bağlantılar
            "apps" -> appsPage()
            "ogren" -> learnPage()
            else -> hub()
        }
    }

    override fun onResume() {
        super.onResume()
        when (page) {
            "" -> {
                val (ok, total) = Perms.summary(this)
                setupSub?.text = if (ok == total) "Hepsi tamam" else "$ok / $total tamam — eksikleri tamamla"
                setupSub?.setTextColor(if (ok == total) Look.accent else Look.fg)
                sorunSub?.text = Sorun.ozet(this)
            }
            "sorun" -> { NotifService.ensureBound(this); sorunCiz() }
            "setup" -> {
                NotifService.ensureBound(this)
                renderSetup()
                handler.postDelayed({ if (!isFinishing) renderSetup() }, 1500)
            }
            "look" -> refreshHidden()
            "prayer" -> updatePreview()
        }
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    private fun go(p: String) = startActivity(Intent(this, SettingsActivity::class.java).putExtra(PAGE, p))

    // ================================================================ ana sayfa

    /** Okuma ve öğrenme: basit anahtarlar; ayrıntılar Gelişmiş'te */
    private fun learnPage() {
        title("Okuma ve öğrenme", "kart")
        note("Telefonu boş boş çevirmek yerine okumak, ezberlemek, tekrar etmek. Hepsi telefonda kalır; İnternet kullanılmaz.")
        toggle("Okuma sayfası (PDF ve EPUB kitaplar)", !Tips.pageOff(MainActivity.P_OKU)) { if (it) Tips.enablePage(MainActivity.P_OKU) else Pages.setHidden(MainActivity.P_OKU, true) }
        toggle("Kartlar sayfası (tekrar kartları)", !Tips.pageOff(MainActivity.P_KART)) { if (it) Tips.enablePage(MainActivity.P_KART) else { Db.setFlag("featKart", false) } }
        note("Ezber, kelime, terim: kart yap, uygulama tekrar gününü kendisi seçer. Okuma sayfasının yanında ayrı sayfa olarak durur.")
        toggle("Bekleme ekranında “Yerine” önerileri", Db.flag("gateBridge", true)) { Db.setFlag("gateBridge", it) }
        note("Bir uygulamayı açmak istediğinde “Kart tekrarı · Kitaba devam · 1 sayfa Kur'an” çıkar; seçmek vazgeçmek sayılır.")
        navRowAction("Kartlarım", "Desteler ve bugünkü tekrar") { startActivity(Intent(this, KartActivity::class.java)) }
        navRowAction("Favoriler", "Kitaplardan seçtiklerin, ayet, hadis, notlar; kategorileri düzenle") { startActivity(Intent(this, FavActivity::class.java)) }
        section("Listeler · ekle, içe aktar, yapay zekâ")
        for (k in Liste.ALL) navRowAction(Liste.title(k), "${Liste.builtin(k).size} hazır · ${Liste.items(k).size} eklenen") {
            startActivity(Intent(this, ListeActivity::class.java).putExtra(ListeActivity.EXTRA_KIND, k))
        }
        val adv = Db.flag("advLearn")
        col.addView(label((if (adv) "▾  " else "▸  ") + "GELİŞMİŞ", 12f, Look.accent).apply {
            letterSpacing = 0.15f; setPadding(0, dp(30), 0, dp(4))
            setOnClickListener { buzz(); Db.setFlag("advLearn", !adv); recreate() }
        })
        if (adv) {
            navRowAction("Günde en çok yeni kart", "${Kart.newPerDay}") {
                stepper("Günde en çok yeni kart", "Az başlamak devamı kolaylaştırır", Kart.newPerDay, 1, 100, "Kaydet") { v -> Db.setFlagInt("kartNew", v); recreate() }
            }
            navRowAction("EPUB yazı boyu", "%${Db.flagInt("epubFont").takeIf { it in 70..220 } ?: 110}") {
                stepper("EPUB yazı boyu (%)", "Okurken Aa ile de değişir", Db.flagInt("epubFont").takeIf { it in 70..220 } ?: 110, 70, 220, "Kaydet") { v -> Db.setFlagInt("epubFont", v); recreate() }
            }
            navRowAction("EPUB zemini", EpubActivity.THEMES[Db.flagInt("epubTheme").coerceIn(0, 2)]) {
                choose("EPUB zemini", EpubActivity.THEMES.toList()) { k -> Db.setFlagInt("epubTheme", k); recreate() }
            }
            note("PDF'e kalemle yazdığın notlar her sayfaya ayrı kaydedilir; kitabı listeden kaldırsan da notlar kalır, aynı dosyayı yeniden eklersen geri gelir.")
        }
    }

    private fun hub() {
        title("Ayarlar")
        // hitap: bir bakışta görünür, dokununca değişir (kurulumdan sonra eklendiği için çoğu kişi görmedi)
        action(if (Hitap.chosen()) "Merhaba, ${Hitap.label().lowercase(java.util.Locale("tr")).let { if (Db.flagStr("hitap") == "ad") Hitap.word() else it }}  ›" else "Merhaba · sana nasıl seslenelim?  ›", 16f, Look.accent) {
            choose("Sana nasıl seslenelim?\nBekleme ekranı, hatırlatmalar ve hikâye bu hitapla konuşur.", Hitap.OPTIONS.map { it.second }) { i ->
                val k = Hitap.OPTIONS[i].first
                if (k == "ad") ask("Adın", Db.flagStr("userName")) { v -> if (v.isNotBlank()) { Hitap.set("ad", v); recreate() } }
                else { Hitap.set(k); recreate() }
            }
        }
        // hep en üstte: çalışmayan bir şey varsa ilk bakılacak yer
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; val e = Sorun.eksik(this@SettingsActivity).any { it.required }
            background = KartPage.round(this@SettingsActivity, 14, if (e) KartPage.soft(Look.amber, 34) else Look.card, if (e) Look.amber else Look.cardStroke); setPadding(dp(18), dp(12), dp(18), dp(12))
            addView(label("Düzgün çalışmıyor mu?  ›", 17f)); addView(label(Sorun.ozet(this@SettingsActivity), 13.5f, Look.gray).apply { setPadding(0, dp(3), 0, 0) }.also { sorunSub = it })
            setOnClickListener { buzz(); go("sorun") }
        }, LinearLayout.LayoutParams(-1, WRAP).apply { topMargin = dp(12) })
        searchBox()

        val planned = Smart.current != null
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = cardBg(14)
            setPadding(dp(18), dp(14), dp(8), dp(14))
            addView(LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(if (planned) "Planım" else "Akıllı planlama", 19f))
                val pend = Plan.pending() != null
                addView(label(if (Vicdan.acik) Vicdan.kisa() else if (!planned) (if (Plansiz.aktif) "Planın yok, 10 saniye bekletiyorum · plan kur  ›" else "Birkaç soruyla sana özel takvim  ›") else "${Plan.week}. hafta · kademe ${Smart.stage}/3 · şu an: ${Policy.current().mode.name}" +
                    if (pend) "\nHaftalık kontrol hazır  ›" else "  ›", 14f, if (pend && planned) Look.accent else Look.gray))
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(yardim("plan"))
            setOnClickListener { go("plan") }
        }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(18) })

        // mola herkesin gözünün önünde: çoğu kişi böyle bir şey olduğunu bilmeden siliyordu
        if (Koruma.acik) navRowAction(Vicdan.ad(), if (Vicdan.acik) Vicdan.durum() else "Zorlanırsan silme: 1 ya da 7 gün haklar 2 katı") { Vicdan.sor(this) { recreate() } }
        navRowAction("Koruma ve ana ekran", Koruma.durum()) { Koruma.ayar(this) { recreate() } }

        // dört grup; başlığa dokununca açılır. Açık bırakılanlar hatırlanır.
        hubGroup("gun", "Günlük", "Namaz, Ahiret Yolum, okuma, bildirimler") {
            navRow("Namaz", "Vakitler, hatırlatma, kaza", "prayer")
            navRow("Ahiret Yolum", "Bölümler ve hedefler", "yol")
            navRow("Okuma ve öğrenme", "Kitaplar, kartlar, bekleme ekranında öneriler", "ogren")
            navRow("Bildirimler", "Hatırlatmalar ve gelen mesajlar", "bildirim")
            navRowAction(if (Db.silenceActive) "${Policy.current().mode.name} açık" else "Sessizlik",
                if (Db.silenceActive) "${Policy.untilText(Db.silenceUntil)} · dokun: bitir" else "Bir süre her şey sussun") {
                if (Db.silenceActive) looseConfirm("Bitsin mi?", "Takvimdeki moda dönülecek.", 10) { Policy.endSilence(); recreate() }
                else choose("Ne kadar?", listOf("Sessizlik 30 dk", "Sessizlik 1 saat", "Sessizlik 2 saat", "Sohbet 1 saat", "Sohbet 2 saat")) { w ->
                    val (m, sohbet) = listOf(30 to false, 60 to false, 120 to false, 60 to true, 120 to true)[w]
                    Policy.startSilence(m, sohbet)
                    if (sohbet) startActivity(Intent(this, SohbetActivity::class.java))
                    recreate()
                }
            }
            navRowAction("Favoriler", "Kaydettiğin ayet, hadis, söz") { startActivity(Intent(this, FavActivity::class.java)) }
            navRowAction("Hikâyem", "Günün kısa özeti") { startActivity(Intent(this, StoryActivity::class.java)) }
        }
        hubGroup("kural", "Kurallar", "Hangi uygulama ne zaman, bekleme ekranı, PIN") {
            navRow("Uygulamalarım", "Hangisi serbest, hangisi bekler", "apps")
            navRow("Bekleme ekranı", "Zikir, niyet, sayaç, görev kilidi", "gate")
            navRow("Kategoriler", "Sosyal, video, oyun: kural ve hak", "cats")
            navRow("Modlar ve yeni gün", "Elle başlattığın modlar, Ben Medyacıyım, gün başlangıcı", "limits")
            navRowAction("Tarayıcım", Tarayici.durum()) { Tarayici.sor(this) { recreate() } }
            navRow("PIN ve kilit", if (Db.pinOn) "PIN açık" else "Gevşetmeyi PIN'e bağla", "security")
            navRow("Gençler için kurulum", "Yaşa göre hazır ayar", "genc")
        }
        hubGroup("gorunum", "Görünüm", "Tema, yazı, ana ekran, söz kartı") {
            navRow("Tema ve ana ekran", "Renkler, arka plan, yazı, sayfalar", "look")
            navRowAction("Dil · Language", Dil.ad()) { choose("Dil · Language", Dil.DILLER.map { it.ad }) { w -> Dil.secim = Dil.DILLER[w].kod; recreate() } }
            navRow("Ayet, hadis ve sözler", "Ana ekrandaki söz kartı", "content")
            navRowAction("Söz kartında", Content.SRC_NAMES[Db.flagInt("quoteSrc").coerceIn(0, 2)]) {
                choose("Ana ekrandaki kartta", Content.SRC_NAMES) { k -> Db.setFlagInt("quoteSrc", k); recreate() }
            }
            toggle("Ana ekranda söz kartı", Db.flag("quoteCard", true)) { Db.setFlag("quoteCard", it) }
            toggle("Ana ekranda günün ipucu", Db.flag("tips", true)) { Db.setFlag("tips", it); if (it) Tips.sifirla() }
        }
        hubGroup("yardim", "Yardım", "Nasıl kullanılır, hata bildir, yedekleme") {
            navRowAction("Ana ekranı öğren", "Uygulamalar, bildirimler, sayfalar: adım adım dene") { IlkDers.bastan(); startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
            navRowAction("Nasıl kullanılır?", "Hareketli kısa anlatımlar: ana ekran, pano, kartlar, bekleme ekranı…") { AnlatimActivity.open(this, null) }
            navRowAction("Sayfalardaki ? işareti", Yardim.KIP[Yardim.kip]) {
                choose("Sayfalardaki ? işareti", listOf("Kendiliğinden kapansın (izleyince ya da o sayfayı 7 gün kullanınca)", "Hep görünsün", "Kapalı")) { k -> Yardim.sec(k); recreate() }
            }
            navRowAction("Bekleme ekranını dene", "Nasıl çalıştığını yarım dakikada gör") { DeneActivity.open(this) }
            navRowAction("Yenilikler ve kısa anket", if (Db.flag("anketGitti")) "Cevabın gitti, teşekkürler" else "Son güncellemede ne değişti, beş kısa soru") { startActivity(Intent(this, YeniActivity::class.java)) }
            navRowAction("Puan ver", "Play Store sayfası; bir dakikan yeter") { Puan.sayfa(this) }
            navRowAction("Widget ekle", "Kendi ana ekranına kutu: Ahiret Yolum, Görevler, Pano, Kur'an, süre") { Widgetler.ekle(this) }
            navRowAction("Kısayol ekle", "Ahiret Yolum, Kur'an, Görevler, Pano ya da kartlar ayrı simge olsun") { Kisayol.ekle(this) }
            navRowAction("Hata bildir · öneri", "E-posta ya da WhatsApp") { Feedback.send(this) }
            navRow("Yedekleme", Backup.lastText(), "backup")
            setupSub = navRow("Kurulum ve izinler", "", "setup")
            navRow("Gizlilik", "Hangi veri ne için", "privacy")
        }
        val ver = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""
        note("\nSadece Telefon $ver · İDADER Teknoloji Merkezi")
    }

    // ================================================================ uygulamalarım

    /** Bütün uygulamalar tek listede: şu anki durumu, türü, limiti. Dokun: ayarla. */
    private fun appsPage() {
        title("Uygulamalarım", "ana")
        note("Dokun: tür, günlük süre, bekleme, engel, bildirim.")
        val all = Apps.load(this).distinctBy { it.pkg }.sortedBy { it.label.lowercase(java.util.Locale("tr")) }
        val groups = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.NONE)
        for (k in groups) {
            val l = all.filter { Auto.kindOf(it.pkg).let { x -> if (x in groups) x else Auto.NONE } == k }
            if (l.isEmpty()) continue
            section(if (k == Auto.NONE) "Diğer" else Auto.kindName(k))
            for (e in l) {
                val c = Db.cfg(e.pkg)
                val st = runCatching { Policy.decide(this, e.pkg) }.getOrNull()
                val now = when { c.block -> "engelli"; st is Policy.Decision.Block -> "şu an kapalı"; st is Policy.Decision.Friction -> "bekletmeli"; else -> Db.sessionText(e.pkg)?.let { "şimdilik açık: $it" } ?: "serbest" }
                val bits = listOfNotNull(now, if (c.limit > 0) "${c.limit} dk/gün" else null, if (c.friction && !c.block) "her açılışta bekleme" else null,
                    if (c.hidden) "gizli" else null, if (c.notif == 1) "bildirim öncelikli" else if (c.notif == 2) "bildirim hep bekler" else null)
                col.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(10))
                    addView(label(e.label, 17f))
                    addView(label(bits.joinToString(" · "), 13f, if (now == "serbest") Look.gray else Look.accent))
                    setOnClickListener { buzz(); appMenu(e) }
                })
            }
        }
    }

    private fun appMenu(e: AppEntry) {
        val c = Db.cfg(e.pkg)
        val acts = ArrayList<Pair<String, () -> Unit>>()
        acts += "Tür: ${Auto.kindName(Auto.reportKind(e.pkg))}" to {
            val opts = listOf(-1 to "Otomatik", Auto.SOCIAL to "Sosyal medya", Auto.VIDEO to "Video",
                Auto.GAME to "Oyun", Auto.AI to "Yapay zekâ", Auto.COMM to "İletişim", Auto.NONE to "Diğer")
            choose("Tür", opts.map { it.second }) { w ->
                val v = opts[w].first
                val doIt = { Db.edit(e.pkg) { it.cat = v }; Auto.placeManual(e.pkg, v); FocusService.poke(); recreate() }
                if (Db.pinOn) withParent("${e.label} türü değişsin mi?") { doIt() }
                else if (Auto.kindOf(e.pkg) in 1..3 && v in listOf(Auto.AI, Auto.COMM, Auto.NONE)) looseConfirm(e.label, "Kategori kurallarının dışına çıkarıyorsun.") { doIt() } else if (v in 1..3) Auto.muzikSor(this, e.pkg, e.label) { doIt() } else doIt()
            }
        }
        acts += "Günlük süre: ${if (c.limit > 0) "${c.limit} dk" else "yok"}" to {
            val opts = intArrayOf(0, 10, 15, 30, 45, 60, 90, 120)
            choose("Günlük süre" + (if (c.limit > 0) "\nAzaltmak hemen olur; artırmak yarın ya da bugünlük." else ""), opts.map { if (it == 0) "Yok" else "$it dk" }) { w ->
                Bekleyen.appSureSor(this, e.pkg, e.label, opts[w]) { recreate() }
            }
        }
        acts += Bekleyen.kuralAdi("appFr", e.pkg, "Her açılışta bekleme: açık", "Her açılışta bekleme: kapalı") to { Bekleyen.kuralSor(this, "appFr", e.pkg, e.label) { recreate() } }
        acts += Bekleyen.kuralAdi("appBl", e.pkg, "Engelli: kaldır", "Tamamen engelle") to { Bekleyen.kuralSor(this, "appBl", e.pkg, e.label) { recreate() } }
        acts += "Bildirim: ${Toplu.adi(e.pkg)}" to { Toplu.sor(this, e.pkg, e.label) { recreate() } }
        acts += (if (c.hidden) "Listede göster" else "Listeden gizle") to {
            Db.edit(e.pkg) { it.hidden = !c.hidden }
            if (!c.hidden) Db.favorites = Db.favorites - e.key
            recreate()
        }
        acts += "Durumu: neden açık / kapalı?" to {
            val st = runCatching { Policy.decide(this, e.pkg) }.getOrNull()
            val why = when (st) { is Policy.Decision.Block -> st.reason; is Policy.Decision.Friction -> st.reason ?: "Açılışta bekleme ekranı gelir."; else -> "Şu an serbest." }
            Pencere(this).setTitle(e.label).setMessage(why).setPositiveButton("Tamam", null).show()
        }
        choose(e.label, acts.map { it.first }) { acts[it].second() }
    }

    private fun navRowAction(t: String, sub: String, onClick: () -> Unit) {
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            addView(LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(label(t, 18f), LinearLayout.LayoutParams(0, WRAP, 1f)); addView(label("›", 20f, Look.gray)) })
            addView(label(sub, 13f, Look.gray).apply { setPadding(0, dp(2), dp(24), 0) })
            setOnClickListener { buzz(); onClick() }
        })
    }

    /** Ayarlar'ın ana sayfasındaki dört gruptan biri: kart, başlığına dokununca açılır */
    private fun hubGroup(id: String, t: String, sub: String, build: () -> Unit) {
        val k = "hub_$id"; val open = Db.flag(k)
        lateinit var box: LinearLayout; lateinit var ok: TextView; lateinit var st: TextView
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = cardBg(18); setPadding(dp(18), dp(4), dp(18), dp(4)) }
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(14), 0, dp(14))
            addView(LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(t, 20f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
                st = label(sub, 13f, Look.gray).apply { setPadding(0, dp(2), 0, 0); visibility = if (open) View.GONE else View.VISIBLE }; addView(st)
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            ok = label(if (open) "−" else "+", 24f, Look.accent); addView(ok)
            setOnClickListener { buzz(); val o = box.visibility == View.VISIBLE; Db.setFlag(k, !o)
                box.visibility = if (o) View.GONE else View.VISIBLE; st.visibility = if (o) View.VISIBLE else View.GONE; ok.text = if (o) "+" else "−" }
        })
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = if (open) View.VISIBLE else View.GONE; setPadding(0, 0, 0, dp(6)) }
        val outer = col; col = box; build(); col = outer
        card.addView(box)
        col.addView(card, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(12) })
    }

    private fun group(t: String) {
        col.addView(label(t.uppercase(java.util.Locale("tr")), 12f, Look.accent).apply {
            letterSpacing = 0.15f
            setPadding(0, dp(26), 0, dp(2))
        })
    }

    private fun navRow(t: String, sub: String, p: String): TextView {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { go(p) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(label(t, 18f), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(label("›", 20f, Look.gray))
        box.addView(head)
        val s = label(sub, 13f, Look.gray).apply { setPadding(0, dp(3), dp(24), 0) }
        box.addView(s)
        col.addView(box)
        return s
    }

    // ================================================================ kurulum

    private var sorunSub: android.widget.TextView? = null
    private var sorunKutu: LinearLayout? = null

    /** Düzgün çalışmıyor mu?: gördüğüm eksikler, göremediğim üretici ayarları, hata raporu */
    private fun sorunPage() { title("Düzgün çalışmıyor mu?"); sorunKutu = box(); sorunCiz() }
    private fun sorunCiz() {
        val b = sorunKutu ?: return; b.removeAllViews()
        fun bas(t: String) = b.addView(label(t.uppercase(java.util.Locale("tr")), 12f, Look.accent).apply { letterSpacing = 0.15f; setPadding(0, dp(24), 0, dp(4)) })
        fun not(t: String) = b.addView(label(t, 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(4), 0, dp(4)) })
        fun kart(ad: String, alt: String, renk: Int, vararg dugme: Pair<String, () -> Unit>) = b.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = KartPage.round(this@SettingsActivity, 14, Look.card, renk); setPadding(dp(16), dp(12), dp(16), dp(6))
            addView(label(ad, 17f)); addView(label(alt, 14f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(4), 0, 0) })
            addView(LinearLayout(this@SettingsActivity).apply { for ((t, f) in dugme) addView(label(t, 15f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(46); setPadding(0, 0, dp(26), 0); setOnClickListener { buzz(); f() } }) })
        }, LinearLayout.LayoutParams(-1, WRAP).apply { topMargin = dp(10) })

        bas("Benim baktıklarım")
        val eksik = Sorun.eksik(this); val bilinen = Perms.items(this).count { it.state(this) == Perms.State.OK }
        if (bilinen > 0) not("✓ $bilinen ayar açık")
        for (i in eksik) kart((if (i.required) "✕  " else "○  ") + i.title, i.why, if (i.required) Look.amber else Look.cardStroke, "Ayarı aç  ›" to { i.open(this) })
        val (tel, hata) = Sorun.kapanma(this)
        if (tel > 2) not("Son üç günde uygulama $tel kez kapandı. Bunu çoğu zaman telefonun pil ya da bellek temizliği yapar; aşağıdaki ayarlar bunun içindir.")
        if (hata > 0) not("Son üç günde uygulama $hata kez hata verdi. Raporu gönderirsen sebebini bulabilirim.")

        bas("Benim göremediklerim · sen bak")
        not("Telefonun bu ayarları bana bildirmiyor. Tek tek aç, doğruysa “Yaptım” de. Adları telefonuna göre biraz değişebilir.")
        for (e in Sorun.elle()) { val d = Sorun.durum(this, e)
            kart((if (d == true) "✓  " else if (d == false) "✕  " else "?  ") + e.ad, (if (d == false) "Kapalı görünüyor. " else "") + e.nasil, if (d == true) Look.cardStroke else Look.amber,
                "Ayarı aç  ›" to { e.ac(this) }, if (Sorun.yapti(e)) "Yeniden sor" to { Sorun.yaptiYaz(e, false); sorunCiz() } else if (d == true) "" to { } else "Yaptım" to { Sorun.yaptiYaz(e, true); sorunCiz() }) }

        bas("Hâlâ sorun mu var?")
        not("Ayarları değiştirdiysen telefonu bir kez yeniden başlat. Düzelmezse raporu gönder; ne olduğunu oradan görürüm.")
        kart("Hata raporu gönder", "E-posta ya da WhatsApp. Göndermeden önce içini görebilirsin.", Look.accent, "Başla  ›" to { Sorun.bildir(this) })
    }

    private fun setupPage() {
        title("Kurulum")
        action("Adım adım kurulum  ›", 18f, Look.accent) { startActivity(Intent(this, SetupActivity::class.java)) }
        note("Her ekranda tek izin, ne yapacağın madde madde. Aşağıda bütün izinlerin listesi var.")
        note("● tamam, ○ eksik. Satıra dokununca ilgili ayar açılır. Zorunlu olanlar olmadan kısıtlar çalışmaz.")
        listBox = box()

        section("Gri görünüyor ya da açılmıyorsa")
        note("Android 13 ve sonrasında mağaza dışından kurulan uygulamalarda Erişilebilirlik ve Bildirim okuma kilitli gelir. Uygulama bilgisi › sağ üstte ⋮ › \"Kısıtlanmış ayarlara izin ver\", sonra tekrar dene.")
        action("Uygulama bilgisini aç  ›", 16f) { Perms.openAppInfo(this) }
        section("Gezinme tuşları")
        note("Tuşları kaldırmak için Android'in hareketle gezinmesini aç: Ayarlar › Sistem › Hareketler › Sistem gezinmesi (Xiaomi: Ekran › Tam ekran › Hareketler). Kenardan içe kaydır = geri · alttan yukarı = ana ekran · alttan yukarı kaydırıp bekle = son uygulamalar.")
        action("Android ayarlarını aç  ›", 16f) { safeStart(Intent(Settings.ACTION_SETTINGS)) }
        section("Sorun giderme")
        action("Pencere kaydı  ›", 16f) {
            val l = synchronized(FocusService.winLog) { FocusService.winLog.toList() }
            Pencere(this).setTitle("Son pencere geçişleri")
                .setMessage(if (l.isEmpty()) "Kayıt yok. Odak servisi açıkken uygulamalar arasında geçince dolar." else l.joinToString("\n"))
                .setPositiveButton("Tamam", null).show()
        }
        action("Servis yükü  ›", 16f) {
            Pencere(this).setTitle("Odak servisinin yükü (dakika dakika)")
                .setMessage(Yuk.summary() + "\n\nYüzde, o dakikanın ne kadarında servisin çalıştığını gösterir. %1'in altı normaldir. Telefon kastığında bunun ekran görüntüsünü gönder.")
                .setPositiveButton("Tamam", null).show()
        }
        note("Bir uygulama fark edilmediyse hemen buraya bak: \"atlandı\" yazan satır, telefonun o geçişi nasıl bildirdiğini gösterir. Ekran görüntüsünü hata bildirimine ekle.")
        action("Hata bildir · öneri  ›", 16f, Look.accent) { Feedback.send(this) }
    }

    private fun renderSetup() {
        val box = listBox ?: return
        box.removeAllViews()
        var lastRequired: Boolean? = null
        for (p in Perms.items(this).sortedBy { x -> if (x.required) 0 else 1 }) {
            if (lastRequired != p.required) {
                box.addView(label(if (p.required) "ZORUNLU" else "İSTEĞE BAĞLI", 12f, Look.gray).apply {
                    letterSpacing = 0.15f
                    setPadding(0, dp(22), 0, dp(4))
                })
                lastRequired = p.required
            }
            val st = p.state(this)
            val (mark, color, tail) = when (st) {
                Perms.State.OK -> Triple("●", Look.accent, "tamam")
                Perms.State.PARTIAL -> Triple("◐", Look.fg, "izin var, bağlanmadı — dokun")
                Perms.State.MISSING -> Triple("○", Look.fg, "aç  ›")
                Perms.State.UNKNOWN -> Triple("◇", Look.fg, "kontrol et  ›")
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { _ -> p.open(this@SettingsActivity) }
            }
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(label("$mark  ${p.title}", 17f, color), LinearLayout.LayoutParams(0, WRAP, 1f))
            head.addView(label(tail, 13f, if (st == Perms.State.OK) Look.accent else Look.gray))
            row.addView(head)
            row.addView(label(p.why, 12.5f, Look.dim).apply { setPadding(dp(22), dp(2), 0, 0) })
            box.addView(row)
        }
    }

    // ================================================================ özellikler

    private fun gatePage() {
        title("Bekleme ekranı", "bekleme")
        note("Bekletmeli bir uygulamayı açınca önce bu ekran gelir. Süresi kategoriye göre: Kategoriler sayfası.")

        section("Zikir")
        guardedToggle("Açmadan önce zikir", Db.featZikr) { Db.featZikr = it }
        zikrEt = field("Zikir", Db.zikrText)
        zikrCountEt = field("Kaç kez", Db.zikrCount.toString(), InputType.TYPE_CLASS_NUMBER)

        section("Niyet")
        guardedToggle("\"Ne için açıyorsun?\" sorusu", Db.featIntent) { Db.featIntent = it }
        workCapEt = field("İş ve ders için günlük süre (dk, 0 = kapalı)", Db.workCap.toString(), InputType.TYPE_CLASS_NUMBER)
        Bekleyen.deger("workCap", "")?.let { note("Yarından itibaren: $it dk.") }
        note("\"Dernek / okul işi\" ya da \"Ders / sohbet\" seçilince 30, 60 ya da 120 dk açılır; bu süre sosyal medya hakkından düşmez.")

        section("Açıkken")
        guardedToggle("Canlı sayaç", Db.featCounter) { Db.featCounter = it; FocusService.poke() }
        note("Bugün ${Reels.toplam()} kısa video izledin. İzlerken üstte kaçıncı videoda olduğun kısa süre görünür.")
        action("Günlük kısa video sınırı  ›\n${KisaHak.durum()}", 18f, Look.accent) { KisaHak.ayar(this) { recreate() } }
        if (Medya.on) note("Medyacı olduğun için sayım hep açık.") else if (KisaHak.on) note("Günlük sınırın olduğu için sayım hep açık.") else guardedToggle("Kısa video uyarısı (Reels, Shorts)", Db.featReels) { Db.featReels = it; FocusService.poke() }
        note("Her zaman sayar; sayı sayaçta görünür. Odak saatinde ya da iş/ders oturumunda kısa videoya geçince uyarır, sürerse uygulamayı kapatıp bekleme ekranı açar. Ekranda yalnızca kaydırılan bölümün adı okunur; hiçbir şey kaydedilmez, cihazdan çıkmaz.")
        guardedToggle("Çıkıp dönünce yeniden beklet", Db.endOnLeave) { Db.endOnLeave = it }
        note("Uygulamadan çıkıp 30 saniyeden sonra dönersen bekleme ekranı yeniden gelir.")
        remindEt = field("Açıkken hatırlatma aralığı (dk, 0 = kapalı)", Db.reminderEvery.toString(), InputType.TYPE_CLASS_NUMBER)

        section("Görev kilidi")
        guardedToggle("Bugünün bütün işleri kilitlesin", Db.featTaskGate) { Db.featTaskGate = it; FocusService.poke() }
        note("Açarsan Bugün'deki işlerin hepsi bitmeden sosyal medya, video ve oyun açılmaz. Kapalıyken yalnız senin kilitlediğin iş kapatır: işe basılı tut, “Bu bitmeden açılmasın” de.")
    }

    private fun veliSayfasi() = startActivity(Intent(this, VeliActivity::class.java))

    private fun securityPage() {
        title("PIN ve kilit", "pin")
        note("PIN açıkken kısıtları gevşetmek (mod gevşetme, hak artırma, engel kaldırma) PIN ister. PIN'i güvendiğin birine koydur.")
        pinSwitch = toggle("PIN ile koru", Db.pinOn) { on -> onPinToggle(on) }
        toggle("Ayarlara girmek de PIN istesin", Db.flag("settingsLock")) { v ->
            if (!v && Db.pinOn) slowConfirm("Ayar kilidi kapatılsın mı?", "") { Db.setFlag("settingsLock", false) }
            else Db.setFlag("settingsLock", v)
        }
        note("Yalnızca PIN açıkken geçerli; PIN'le girince ana ekrana dönene ya da ekran kapanana kadar (en çok 10 dakika) sormaz. Bekleme ekranında verilen PIN yalnız o iş içindir. Görünüm (tema, yazı) her zaman serbest.")
        if (Db.pinOn) {
            section("Veli")
            action("Veli sayfası: kuralları düzenle  ›") { withParent("Veli sayfası") { veliSayfasi() } }
            note("PIN açıkken: kapalı günde ve dolan hakta yalnız \"Veli onayı\" açar; PIN konduktan sonra yüklenen ve türü bilinmeyen uygulamalar sen türünü seçene kadar kapalı; ilk kez açılan oyun, sosyal medya ya da video için günleri ve süreyi sen seçersin. Uygulama kaldırma ve Ahiret Yolum ayarları da PIN ister.")
            action("Yeni kurtarma kodu  ›") { withParent("Yeni kurtarma kodu") { showRecovery() } }
            note("Eski kod geçersiz olur.")
            val lg = Db.veliLog
            section("Veli kaydı")
            note(if (lg.isEmpty()) "Henüz kayıt yok." else lg.take(20).joinToString("\n"))
        }
        section("PIN yokken")
        toggle("Kısıt gevşetirken geri sayım", Db.slowSettings) { Db.slowSettings = it }
        note("Açarsan engel kaldırma, hak artırma gibi işlemler 15–30 sn bekletir. Kapalıyken tek onay yeterli. Ana ekrandan daha serbest moda geçmek her durumda 30 sn bekletir.")
        note("Android, uygulamanın kaldırılmasını ya da erişilebilirlik servisinin kapatılmasını tam engellemeye izin vermez.")
    }

    // ================================================================ kademeli plan


    private fun planPage() {
        startActivity(android.content.Intent(this, SmartActivity::class.java)); finish()
    }

    /** Kapalı duran bölüm (dokununca açılır); arama dizini kurulurken ve aramadan gelince hepsi açık */
    private fun fold(id: String, title: String, sub: String, build: () -> Unit) {
        val all = indexing || intent.getStringExtra(FIND) != null
        val open = all || id in foldOpen
        lateinit var head: TextView; lateinit var box: LinearLayout
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, dp(12))
            head = label((if (open) "▾  " else "▸  ") + title, 18f); addView(head)
            if (sub.isNotEmpty()) addView(label(sub, 13f, Look.gray).apply { setPadding(dp(22), dp(2), 0, 0) })
            setOnClickListener { buzz(); val o = box.visibility == View.VISIBLE
                box.visibility = if (o) View.GONE else View.VISIBLE; if (o) foldOpen -= id else foldOpen += id
                head.text = (if (o) "▸  " else "▾  ") + title }
        })
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), 0, 0, dp(8)); visibility = if (open) View.VISIBLE else View.GONE }
        val outer = col; col = box; build(); col = outer
        col.addView(box)
    }

    private fun askNotifPerm() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Db.flag("notifDenied")) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9)
        else startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
    }

    /**
     * Bildirimlerin tek sayfası: ne kadar gelsin (düzey), gelen mesajlar, türler, gelişmiş.
     * Her ayar yalnız bir yerde durur; ayrıntılar kapalı bölümlerde.
     */
    private fun bildirimPage() {
        title("Bildirimler", "bildirim")
        if (!Reminders.canNotify(this)) action("Bildirim izni kapalı · aç  ›", 16f, Look.red) { askNotifPerm() }

        section("Hatırlatmalar")
        val lv = Koc.level(); val off = !Koc.enabled
        action("Ne kadar gelsin: ${if (off) "Kapalı" else if (lv < 0) "Özel" else Koc.PRESETS[lv].substringBefore(":")}  ›") {
            choose("Ne kadar hatırlatma gelsin?\nNamaz hatırlatmaları her düzeyde gelir. Seçim, türleri de buna göre ayarlar.", Koc.PRESETS + "Kapalı: yalnız namaz") { w ->
                if (w == 3) Db.setFlag("koc", false) else Koc.preset(w)
                recreate()
            }
        }
        val total = Koc.TYPES.sumOf { Koc.sentCount(it.first) } + Koc.sentCount("ezan")
        note(if (total > 0) "Son 7 günde $total bildirim geldi, günde yaklaşık ${(total + 6) / 7}." else "Son 7 günde bildirim gelmedi.")

        val names = Koc.TYPES.toMap()
        fun types(id: String, t: String, keys: List<String>, ezan: Boolean = false) {
            val on = keys.count { Koc.typeOn(it) } + if (ezan && Yol.flag("ezan", true)) 1 else 0
            val n = keys.sumOf { Koc.sentCount(it) } + if (ezan) Koc.sentCount("ezan") else 0
            fold(id, t, "$on / ${keys.size + if (ezan) 1 else 0} tür açık" + if (n > 0) " · bu hafta $n" else "") {
                if (ezan) toggle("Ezan vakti" + Koc.sentCount("ezan").let { if (it > 0) "  ·  $it" else "" }, Yol.flag("ezan", true)) { Yol.setFlag("ezan", it); Yol.scheduleEzan(this) }
                for (k in keys) { val c = Koc.sentCount(k); toggle((names[k] ?: k) + if (c > 0) "  ·  $c" else "", Koc.typeOn(k)) { Db.setFlag("kocT_$k", it) } }
            }
        }
        types("namaz", "Namaz", listOf("soon", "kildin", "tesbih", "cuma"), ezan = true)
        if (Db.featYol) types("yol", if (Avlu.acik) "Ahiret Yolum · günde en çok üç" else "Ahiret Yolum", Koc.yolTurleri())
        types("kullanim", "Telefon kullanımı", listOf("burst", "cat", "night", "unlock", "reels", "risk", "held", "serbest", "uyku"))
        types("tesvik", "Özet ve teşvik", listOf("hikaye", "good", "basari"))

        section("Gelen mesajlar")
        val pp = Db.flagStr("priorityPeople")
        action("Hiç bekletilmeyenler: " + (if (pp.isBlank()) "yok" else pp) + "  ›") {
            ask("Kişi ve gruplar (virgülle)", pp) { Db.setFlagStr("priorityPeople", it); recreate() }
        }
        note("Rehberdeki adıyla ya da grubun adıyla yaz: Annem, Dernek Yönetim. Mesajları hiçbir modda bekletilmez.")
        val bt = Db.flagInt("notifBatch")
        action("Odakta mesajlar: " + (if (bt <= 0) "mod bitince" else "her $bt dakikada toplu") + "  ›") {
            choose("Odakta mesajlar ne sıklıkla gelsin?", listOf("Mod bitince", "Her 30 dakikada bir", "Her saat başı")) { w -> Db.setFlagInt("notifBatch", listOf(0, 30, 60)[w]); recreate() }
        }
        note("Uyku ve namaz vaktinde uygulanmaz. Telefon ve SMS bildirimleri hiçbir zaman bekletilmez.")
        section("Diğer uygulamalar")
        note("Alışveriş, sosyal medya, video, oyun, haber ve e-posta bildirimleri: ${(Toplu.KIP.firstOrNull { it.first == Toplu.kip } ?: Toplu.KIP[3]).second.lowercase(java.util.Locale("tr"))}.")
        action("Bildirim düzeni  ›") { startActivity(Intent(this, NotifRulesActivity::class.java)) }
        action("Bildirimlere bak  ›") { startActivity(Intent(this, NotificationsActivity::class.java)) }

        section("Daha fazlası")
        fold("sinir", "Günlük üst sınır", "Namaz ve ezan bu sınıra takılmaz") {
            val lim = { n: Int -> if (n >= Koc.SINIRSIZ) "sınırsız" else "$n" }
            val opts = listOf(3, 5, 8, 10, 15, Koc.SINIRSIZ); val on = opts.map { if (it >= Koc.SINIRSIZ) "Sınırsız" else "$it bildirim" }
            if (Db.featYol) action("Ahiret Yolum: ${lim(Koc.maxYol)}  ›") { choose("Ahiret Yolum bildirimleri", on) { Db.setFlagInt("kocMaxY", opts[it]); recreate() } }
            action("Telefon kullanımı: ${lim(Koc.maxPerDay)}  ›") { choose("Telefon kullanımı uyarıları", on) { Db.setFlagInt("kocMax", opts[it]); recreate() } }
        }
        fold("uyari", "Uygulama içi kısa uyarılar", "Bildirim değil; açık uygulamanın üstünde birkaç saniye görünür") {
            breakEt = field("Mola: aralıksız ekran süresi (dk, 0 = kapalı)", Db.breakEvery.toString(), InputType.TYPE_CLASS_NUMBER)
            sessWarnEt = field("Tek oturum uyarısı (dk, 0 = kapalı)", Db.appSessionWarn.toString(), InputType.TYPE_CLASS_NUMBER)
            dailyWarnEt = field("Günlük toplam uyarısı (dk, 0 = kapalı)", Db.appDailyWarn.toString(), InputType.TYPE_CLASS_NUMBER)
        }
        fold("rapor", "Öneriler ve muhasebe", "Bugün sayfasında ve ana ekranda") {
            toggle("Bugün sayfasında sınır önerileri", Db.featAdvice) { Db.featAdvice = it }
            if (Db.adviceIgnored.isNotEmpty()) action("Yoksayılan önerileri geri getir (${Db.adviceIgnored.size})", 15f, Look.gray) { Db.adviceIgnored = emptySet(); toast("Öneriler sıfırlandı") }
            guardedToggle("Pazar akşamı muhasebe hatırlatması", Db.featWeekly) { Db.featWeekly = it }
        }
        fold("nasil", "Ne zaman gelir, ne zaman susar", "") {
            col.addView(label("Gelir:\n• Son bir saatte dikkat dağıtan uygulamalara 8 kez girdiysen\n• Bir kategoride günlük hakkının %80'ine geldiysen (hak yoksa 90 dk)\n• Gece 23:30'dan sonra sosyal medya, video ya da oyundaysan\n• Vakte 10 dk kala dikkat dağıtıcıdaysan; vakitten 40 dk sonra namaz işaretlenmediyse\n\n" +
                "Susar:\n• Ekran kapalıyken, Sessizlik ve Sohbet sırasında\n• Aynı gruptan son bildirimin üstünden 20-30 dk geçmediyse\n• Günlük sınır dolunca ya da \"Bugün sus\"a basınca\n\n" +
                "Görev hatırlatmaları görevin kendisinden açılıp kapanır. Hepsi telefonda çalışan kurallardır; hiçbir veri dışarı gitmez.", 14f, Look.gray).apply { setLineSpacing(0f, 1.3f) })
        }
    }

    // ================================================================ gençler için kurulum

    private class Preset(
        val name: String, val social: Int, val video: Int, val game: Int, val work: Int,
        val sleepStart: Int, val sleepEnd: Int, val school: Boolean, val taskGate: Boolean
    )

    private val presets = listOf(
        Preset("Ortaokul (11–14)", 30, 45, 30, 60, 22 * 60, 7 * 60, true, true),
        Preset("Lise (15–18)", 45, 60, 30, 90, 23 * 60, 7 * 60, true, true),
        Preset("Üniversite / genç yetişkin", 60, 60, 45, 180, 23 * 60 + 30, 6 * 60 + 30, false, false)
    )

    private fun gencPage() {
        title("Gençler için kurulum")
        note("Bir gencin telefonunu kurarken tek dokunuşla makul bir başlangıç ayarı uygular. Sonra her şeyi tek tek değiştirebilirsin. En iyisi bunu gençle birlikte, konuşarak yapmak: kısıtı anlayan, kısıta direnmez.")
        for (p in presets) {
            val h = { m: Int -> PrayerTimes.hhmm(m) }
            action("${p.name}  ›") { applyPreset(p) }
            note(buildString {
                append("Sosyal medya ${p.social} dk, video ${p.video} dk, oyun ${p.game} dk / gün; açmadan önce bekleme ve zikir. ")
                append("Uyku ${h(p.sleepStart)}–${h(p.sleepEnd)}. ")
                if (p.school) append("Hafta içi 08:30–15:30 okul saatinde sosyal medya kapalı. ")
                if (p.taskGate) append("Günün işleri bitmeden sosyal medya, video ve oyun açılmaz. ")
                append("Ahiret Yolum düşük hedeflerle açık.")
            })
        }
        section("Sorumlu")
        note("Uyguladıktan sonra sorumlu (veli, ağabey, hoca) bir PIN belirler. PIN olmadan kısıtlar gevşetilemez, istenirse ayarlara da girilemez. PIN'i gence verme.")
        action(if (Db.pinOn) "PIN belirlendi ✓" else "Sorumlu PIN'i belirle  ›", 18f, if (Db.pinOn) Look.accent else Look.fg) {
            if (Db.pinOn) { toast("PIN zaten açık. Değiştirmek için Ayarlar › PIN ve kilit."); return@action }
            askPin("Sorumlu PIN'i (en az 4 hane)", forgot = false) { p1 ->
                if (p1.length < 4) { toast("En az 4 hane"); return@askPin }
                askPin("PIN'i tekrar gir", forgot = false) { p2 ->
                    if (p1 != p2) { toast("PIN'ler eşleşmedi"); return@askPin }
                    Db.setPin(p1); Db.setFlag("settingsLock", true)
                    Veli.ac()
                    toast("PIN ve ayar kilidi açık"); showRecovery { veliSayfasi() }
                }
            }
        }
        note("Uyarı: Android, uygulamanın kaldırılmasını ya da erişilebilirlik servisinin kapatılmasını tam olarak engellemeye izin vermez. Bu ayarlar kararlı bir genci destekler; kandırmaya kararlı birini durduramaz. Asıl koruma güven ve konuşmadır.")
    }

    private fun applyPreset(p: Preset) {
        slowConfirm(p.name, "Kategori kuralları, uyku ve okul saatleri, görev kilidi ve Ahiret Yolum ayarları bu profile göre değişecek. Mevcut takvim silinip yerine bu profilin takvimi konacak.", 5, quick = false) {
            Db.setCatRule(Auto.SOCIAL, 1); Db.setCatLimit(Auto.SOCIAL, p.social); Db.setCatWait(Auto.SOCIAL, 30)
            Db.setCatRule(Auto.VIDEO, 1); Db.setCatLimit(Auto.VIDEO, p.video); Db.setCatWait(Auto.VIDEO, 30)
            Db.setCatRule(Auto.GAME, 1); Db.setCatLimit(Auto.GAME, p.game); Db.setCatWait(Auto.GAME, 30)
            Db.workCap = p.work
            Db.featTaskGate = p.taskGate
            Db.featZikr = true; Db.featIntent = true; Db.featPrayer = true; Db.featWeekly = true
            Db.setFlag("elTakvim", true)
            Db.schedule.clear()
            Db.schedule += Slot(127, p.sleepStart, p.sleepEnd, 4)
            if (p.school) Db.schedule += Slot(31, 8 * 60 + 30, 15 * 60 + 30, 1)
            Db.saveSchedule()
            runCatching { if (Apps.cache.isNotEmpty()) Auto.reapplyAll(Apps.cache) }
            Db.featYol = true
            Yol.setNum("kuranGoal", 1); Yol.setNum("kitapGoal", 10); Yol.setNum("sporGoal", 3)
            Yol.setText("zikir", "Estağfirullah = 33\nSübhanallah = 33\nSalavat = 33")
            Yol.setFlag("nafile", false)
            FocusService.poke()
            toast("${p.name} ayarları uygulandı")
            if (!Db.pinOn) toast("Şimdi sorumlu PIN'ini belirle")
        }
    }

    private fun onPinToggle(on: Boolean) {
        if (pinInternal) return
        val sw = pinSwitch ?: return
        fun setSwitch(v: Boolean) { pinInternal = true; sw.isChecked = v; pinInternal = false }
        if (on) {
            setSwitch(false)
            askPin("Yeni PIN (en az 4 hane)", forgot = false) { p1 ->
                if (p1.length < 4) { toast("En az 4 hane"); return@askPin }
                askPin("PIN'i tekrar gir", forgot = false) { p2 ->
                    if (p1 != p2) { toast("PIN'ler eşleşmedi"); return@askPin }
                    Db.setPin(p1); setSwitch(true); Veli.ac(); toast("Kilit yetkisi açık"); showRecovery { veliSayfasi() }
                }
            }
        } else {
            setSwitch(true)
            slowConfirm("Kilit yetkisi kapatılsın mı?", "") {
                Db.setPin(null); setSwitch(false); toast("Kilit yetkisi kapatıldı")
            }
        }
    }

    // ================================================================ kategoriler

    private val catLimitEts = HashMap<Int, EditText>()
    private val catWaitEts = HashMap<Int, EditText>()
    private val catDaysSel = HashMap<Int, Int>()
    private val ruleNames = listOf("Serbest", "Bekletmeli", "Engelli")

    private fun catsPage() {
        title("Kategoriler", "bekleme")
        if (Auto.telegramInstalled().isNotEmpty()) {
            lateinit var tg: TextView
            tg = action("Telegram: ${Auto.TG_USES.getOrNull(Auto.tgUse)?.first ?: "seçilmedi (mesajlaşma)"}  ›") {
                choose("Telegram'ı ne için kullanıyorsun?", Auto.TG_USES.map { "${it.first} · ${it.second}" }) { i ->
                    val doIt = { Auto.setTelegramUse(i); tg.text = "Telegram: ${Auto.TG_USES[i].first}  ›" }
                    if (i < Auto.tgUse || (Auto.tgUse == 1 && i != 1)) looseConfirm("Telegram gevşetilsin mi?", "Kısıtı azaltıyorsun.") { doIt() } else doIt()
                }
            }
        }
        note("Modlardan bağımsız, her zaman geçerli temel kurallar. Modlar (Odak, Namaz, Uyku…) bunların üstüne ek kısıt koyar. Bir uygulamanın kategorisini değiştirmek için uygulama listesinde ona uzun bas.")
        for (k in Auto.CATS) {
            section(Auto.kindName(k))
            val apps = Apps.cache.filter { !it.work && Auto.kindOf(it.pkg) == k }.distinctBy { it.pkg }
            note(if (apps.isEmpty()) "Bu kategoride uygulama yok." else apps.take(8).joinToString(", ") { it.label } + if (apps.size > 8) " +${apps.size - 8}" else "")
            lateinit var ruleTv: TextView
            ruleTv = action("Kural: ${ruleNames[Db.catRule(k)]}  ›") {
                val ilk = if (k == Auto.AI || Db.pinOn || Smart.planVar) 0 else 1       // sosyal medya, video, oyun: serbestlik plandan gelir
                choose("${Auto.kindName(k)} kuralı", listOf(
                    "Serbest — bekleme yok (modlar yine geçerli)",
                    "Bekletmeli — bekleme ekranı, zikir, niyet",
                    "Engelli — hiç açılmaz"
                ).drop(ilk)) { w0 ->
                    val w = w0 + ilk
                    val doIt = { Db.setCatRule(k, w); ruleTv.text = "Kural: ${ruleNames[w]}  ›"; FocusService.poke() }
                    if (w < Db.catRule(k)) looseConfirm("${Auto.kindName(k)} gevşetilsin mi?", "Daha serbest bir kurala geçiyorsun.") { doIt() }
                    else doIt()
                }
            }
            val dSel = Db.catDaysPending(k) ?: Db.catDays(k)
            catDaysSel[k] = dSel
            col.addView(label("Açık günler", 14f, Look.gray).apply { setPadding(0, dp(12), 0, 0) })
            col.addView(dayChips(dSel) { catDaysSel[k] = it })
            Db.catDaysPending(k)?.let { note("Yarından itibaren: ${Veli.daysText(it)}.") }
            catLimitEts[k] = field("Günlük hak (dk, 0 = sınırsız)", Db.catLimit(k).toString(), InputType.TYPE_CLASS_NUMBER)
            Db.catLimitPending(k)?.let { note("Yarından itibaren: ${if (it == 0) "sınırsız" else "$it dk"}.") }
            catWaitEts[k] = field("Bekleme süresi (sn) — her açılışta +5 sn", Db.catWait(k).toString(), InputType.TYPE_CLASS_NUMBER)
        }
        section("Genel hedef")
        goalEt = field("Hiçbir kategoride hak yoksa seri için günlük hedef (dk)", Db.dailyGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Seri: her kategori kendi günlük hakkı içinde kaldığında o gün seriye eklenir.")
    }

    private fun saveCats() {
        var reverted = false
        val parent = Veli.parentNow()
        for (k in Auto.CATS) {
            catDaysSel[k]?.let { nd ->
                val old = Db.catDays(k)
                val pend = Db.catDaysPending(k)
                if (nd != old || (pend != null && pend != nd)) {
                    val looser = (nd and old.inv()) != 0
                    when {
                        !looser || parent -> Db.setCatDays(k, nd)
                        Db.pinOn -> reverted = true
                        pend != nd -> { Db.logInc("loosen"); Db.setCatDaysTomorrow(k, nd); reverted = true }
                    }
                    Veli.setAsked(k)
                }
            }
            catLimitEts[k]?.let { et ->
                val n = et.text.toString().toIntOrNull() ?: 0
                val old = Db.catLimit(k)
                val looser = (old > 0 && n == 0) || (old > 0 && n > old)
                if (looser && parent) { Db.setCatLimit(k, n); Db.clearCatLimitPending(k) }
                else if (looser && Db.pinOn) { et.setText(old.toString()); reverted = true }
                else if (looser) {
                    if (Db.catLimitPending(k) != n) { Db.logInc("loosen"); Db.setCatLimitTomorrow(k, n); reverted = true }
                    et.setText(old.toString())
                } else if (n != old) { Db.setCatLimit(k, n); Db.clearCatLimitPending(k) }
            }
            catWaitEts[k]?.let { et ->
                val n = et.text.toString().toIntOrNull() ?: 15
                if (n < Db.catWait(k) && Db.pinOn && !parent) { et.setText(Db.catWait(k).toString()); reverted = true } else Db.setCatWait(k, n)
            }
        }
        if (reverted) toast(if (Db.pinOn) "Gevşetmek için Ayarlar'a PIN ile gir" else "Gün eklemek ve hakkı artırmak yarın geçerli olacak")
    }

    // ================================================================ kısıtlar

    private fun limitsPage() {
        title("Modlar ve yeni gün", "plan")
        lateinit var dayRow: TextView
        dayRow = action("Yeni gün: ${Gun.label()}  ›") {
            choose("Yeni gün ne zaman başlasın?", Gun.OPTIONS.map { it.second }) { i ->
                val v = Gun.OPTIONS[i].first
                if (v == Db.dayStart) return@choose
                // gün sınırını değiştirmek o anki günlük hakkı yenileyebilir: gevşetme kapısı gibi bekletir
                looseConfirm("Gün başlangıcı değişsin mi?", "Günlük haklar, Bugün'ün işleri, Ahiret Yolum kayıtları ve kilitler ${Gun.label(v).lowercase(Locale("tr"))} yenilenecek.") {
                    Db.dayStart = v; FocusService.poke(); dayRow.text = "Yeni gün: ${Gun.label()}  ›"
                }
            }
        }
        note("Günlük haklar, görevler, Ahiret Yolum ve kilitler bu saatte yenilenir. Geç yatanlar için gece 03:00 ya da imsak uygun olur.")
        action("Modlar  ›") { startActivity(Intent(this, ModesActivity::class.java)) }
        note("Her modda hangi uygulamalar engelli ya da bekletmeli. Bunları ana ekrandan elle başlatırsın; günün saatlerini akıllı plan belirler.")
        navRowAction("Ben Medyacıyım", Medya.durum()) { Medya.sor(this) { recreate() } }
        if (Policy.elTakvim) {
            action("Haftalık takvim  ›") { startActivity(Intent(this, ScheduleActivity::class.java)) }
            note("Velinin takvimi: hangi gün ve saatte hangi mod.")
        }
        action("Dikkat dağıtıcıları modlara yeniden ekle") {
            slowConfirm("Otomatik yerleştirme", "Sosyal medya, video ve oyun uygulamaları varsayılan modlara yeniden eklenecek. Modlardan elle çıkardıkların da geri gelir.", 5) {
                val n = Auto.reapplyAll(Apps.cache.ifEmpty { Apps.load(this) })
                FocusService.poke()
                toast("$n uygulama modlara eklendi")
            }
        }
        note("Yeni kurulan sosyal medya, video ve oyunlar zaten otomatik eklenir. İletişim uygulamalarına, elle kategori vermediysen dokunulmaz.")
        section("Diğer")
        waitEt = field("Kategorisiz bekletmeli uygulamalarda bekleme (sn)", Db.waitSeconds.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Sosyal medya, video ve oyunun bekleme süresi Kategoriler sayfasında.")
        action("Muhasebe (kullanım istatistiği)  ›", 16f) { startActivity(Intent(this, MuhasebeActivity::class.java)) }
    }

    // ================================================================ görünüm

    /** Canlı tema: arka plan seçimi (hazır geçişler ya da kendi fotoğrafın), karartma, bulanıklık */
    private fun wallPicker() {
        section("Arka plan")
        val cols = 4
        val items = (0 until Wall.PRESETS.size).toList() + listOf(-1)
        var row: LinearLayout? = null
        items.forEachIndexed { n, p ->
            if (n % cols == 0) { row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(4)) }; col.addView(row) }
            val sel = Wall.preset == p && (p >= 0 || Wall.hasPhoto(this))
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setOnClickListener {
                    buzz()
                    if (p < 0) {
                        if (Wall.hasPhoto(this@SettingsActivity) && Wall.preset != -1) { Wall.preset = -1; recreate() }
                        else runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQ_WALL) }
                            .onFailure { toast("Galeri açılamadı") }
                    } else if (Wall.preset != p) { Wall.preset = p; recreate() }
                }
            }
            val thumb = android.view.View(this).apply {
                val frame = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat(); setColor(0)
                    setStroke(dp(if (sel) 3 else 1), if (sel) Look.fg else Look.cardStroke)
                }
                background = if (p >= 0 || Wall.hasPhoto(this@SettingsActivity))
                    android.graphics.drawable.LayerDrawable(arrayOf(roundWall(Wall.preview(this@SettingsActivity, p), dp(14).toFloat()), frame))
                else android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Look.card); setStroke(dp(1), Look.cardStroke) }
            }
            val fl = android.widget.FrameLayout(this)
            fl.addView(thumb, android.widget.FrameLayout.LayoutParams(-1, -1))
            if (p < 0) fl.addView(label(if (Wall.hasPhoto(this)) "" else "+", 26f, Look.fg).apply { gravity = Gravity.CENTER }, android.widget.FrameLayout.LayoutParams(-1, -1))
            cell.addView(fl, LinearLayout.LayoutParams(-1, dp(96)))
            cell.addView(label(if (p < 0) "Fotoğrafın" else Wall.PRESETS[p].name, 12f, if (sel) Look.fg else Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
            row!!.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).apply { if (n % cols != cols - 1) rightMargin = dp(8) })
        }
        if (Wall.hasPhoto(this)) {
            action("Başka fotoğraf seç  ›", 16f) {
                runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQ_WALL) }
            }
            toggle("Fotoğrafı yumuşat (bulanık)", Wall.blur) { Wall.blur = it; recreate() }
            action("Fotoğrafı kaldır  ›", 16f) { Wall.clearPhoto(this); recreate() }
        }
        col.addView(label("Karartma: %${Wall.dim}", 15f).apply { setPadding(0, dp(14), 0, 0) })
        col.addView(android.widget.SeekBar(this).apply {
            max = 80; progress = Wall.dim
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar?, v: Int, u: Boolean) {}
                override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar?) { Wall.dim = progress; recreate() }
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        note("Yazılar zor okunuyorsa karartmayı artır. Fotoğraf yalnız bu telefonda kalır; yedeğe girmez.")
    }

    private fun lookPage() {
        title("Tema ve ana ekran", "ana")
        toggle("Sade görünüm (Ahiret Yolum ve Bugün'de yalnız temel bölümler)", Db.simpleUi) { Db.setFlag("simpleUi", it) }

        action("Sana nasıl seslensin: ${Hitap.label()}  ›", 17f) {
            choose("Hitap", Hitap.OPTIONS.map { it.second }) { i ->
                val k = Hitap.OPTIONS[i].first
                if (k == "ad") ask("Adın", Db.flagStr("userName")) { v -> if (v.isNotBlank()) { Hitap.set("ad", v); recreate() } }
                else { Hitap.set(k); recreate() }
            }
        }
        note("Bekleme ekranı, hatırlatmalar ve günün hikâyesi bu hitapla konuşur.")

        section("Tema")
        note("Yalnız renkleri ve arka planı değiştirir. Dizilişin, simgelerin, yazı tipin ve ana ekran düzenin olduğu gibi kalır.")
        themePicker()
        if (Look.bahce) {
            section("Bahçe")
            col.addView(label("Ana ekranda loşluk: %${BahceZemin.los}", 15f))
            col.addView(android.widget.SeekBar(this).apply { max = 80; progress = BahceZemin.los
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: android.widget.SeekBar?, v: Int, u: Boolean) {}
                    override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(s: android.widget.SeekBar?) { BahceZemin.los = progress; recreate() } }) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            note("Yazılar zor okunuyorsa artır. Öteki sayfalar zaten daha koyudur.")
        } else if (Look.wall) wallPicker()

        section("Uygulamaların görünüşü")
        note("Bunlar temadan bağımsızdır; tema değiştirince değişmez.")
        action("Diziliş: ${Look.FAV_STYLES[Look.favStyle]}  ›", 17f) {
            choose("Ana ekrandaki uygulamalar", Look.FAV_STYLES.toList()) { Db.favStyleRaw = it; recreate() }
        }
        action("Uygulama simgeleri: ${if (Look.icons) "görünüyor" else "gizli"}  ›", 17f) {
            choose("Uygulama simgeleri", listOf("Göster", "Gizle (yalnız ad ya da baş harf)")) { Db.setFlagInt("iconMode", it + 1); recreate() }
        }
        action("Baş harf kutusu: ${Look.HARF[Look.harf]}  ›", 17f) {
            choose("Baş harf kutusu\nSimgeler gizliyken ızgarada ve klasörlerde çıkar.", listOf("Temaya göre", "Siyah kutu, beyaz harf", "Beyaz kutu, siyah harf")) { Db.setFlagInt("harfKutu", it); recreate() }
        }

        section("Ana ekran")
        action("Ana ekranı düzenle  ›", 17f) { startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_EV, true)) }
        note("Ana ekranda boş yere basılı tutunca da açılır: sürükle, çıkar, ekle.")
        toggle("Görevler sayfası", Db.featTasks) { Db.featTasks = it }
        toggle("Biten işler gün sonunda Yapılanlar'a geçsin", Db.autoArchive) { Db.autoArchive = it }
        toggle("Aramada tek sonuç kalınca otomatik aç", Db.autoOpen) { Db.autoOpen = it }
        toggle("Aramada kişileri de göster", Db.flag("kisiAra", true)) { Db.setFlag("kisiAra", it); if (it) { Db.setFlag("kisiRed", false); if (!Kisiler.granted(this)) Kisiler.ask(this) } }

        section("Sayfalar")
        note("Ana ekrandan sağa sola kaydırınca sırayla bu sayfalar gelir. Oklarla sırayı değiştir, anahtarla gizle. Ana ekran hep açık.")
        pagesBox = box()
        renderPages()

        section("Hareketler (ana ekranda)")
        action("Ana ekran tuşuna basınca: ${Gestures.label(this, Gestures.HOME)}  ›", 17f) { val o = Gestures.homeOptions(); choose("Ana ekran tuşu önce nereye getirsin?\nOradayken bir daha basınca uygulamalarının olduğu ekran gelir.", o.map { it.second }) { Gestures.homeSec(this, o[it].first) { recreate() } } }
        for ((g, n) in Gestures.GESTURE_NAMES) {
            action("$n: ${Gestures.label(this, g)}  ›", 17f) { pickGesture(g, n) }
        }
        note("Sağa ve sola kaydırma her zaman sayfa değiştirir. Hareketle sosyal medya, video ya da oyun açılamaz.")

        section("Yazı")
        action("Yazı tipi: ${Look.FONTS[Db.font].first}  ›", 17f) {
            choose("Yazı tipi", Look.FONTS.map { it.first }) { Db.font = it; recreate() }
        }
        action("Yazı boyutu: ${Look.SIZES[Db.textSize]}  ›", 17f) {
            choose("Yazı boyutu", Look.SIZES.toList()) { Db.textSize = it; recreate() }
        }

        section("Titreşim")
        toggle("Dokununca titreşim", Db.haptic) { Db.haptic = it }
        val hm = arrayOf("Sistem dokunma", "Titreşim motoru", "Güçlü kanal")
        action("Yol: ${hm[Db.flagInt("hapticMode").coerceIn(0, 2)]} · Güç: ${arrayOf("Orta", "Hafif", "Güçlü")[Db.flagInt("hapticLevel").coerceIn(0, 2)]}  ›", 17f) {
            hapticDialog(hm)
        }

        section("Gizli uygulamalar (dokun: geri getir)")
        hiddenBox = box()
    }

    private var pagesBox: LinearLayout? = null

    private fun renderPages() {
        val box = pagesBox ?: return
        box.removeAllViews()
        val order = Pages.order()
        box.addView(label("Sürükleyerek sırala  ›", 15f, Look.accent).apply {
            setPadding(0, dp(4), 0, dp(10))
            setOnClickListener {
                buzz()
                Sirala.sheet(this@SettingsActivity, "Sayfaları sırala", Pages.order().map { it.toString() to (Pages.NAMES[it] ?: "?") }) { res ->
                    Pages.setOrder(res.mapNotNull { it.toIntOrNull() }); renderPages()
                }
            }
        })
        order.forEachIndexed { i, k ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(4)) }
            val off = when (k) {
                MainActivity.P_YOL -> !Db.featYol
                MainActivity.P_TASKS -> !Db.featTasks
                else -> false
            }
            row.addView(label((Pages.NAMES[k] ?: "?") + if (off) "  (özellik kapalı)" else "", 17f,
                if (Pages.hidden(k) || off) Look.dim else Look.fg), LinearLayout.LayoutParams(0, WRAP, 1f))
            fun arrow(t: String, enabled: Boolean, move: Int) = label(t, 20f, if (enabled) Look.fg else Look.dim).apply {
                setPadding(dp(12), dp(6), dp(12), dp(6))
                if (enabled) setOnClickListener {
                    buzz()
                    val o = Pages.order(); val j = i + move
                    o[i] = o[j].also { o[j] = o[i] }
                    Pages.setOrder(o); renderPages()
                }
            }
            row.addView(arrow("↑", i > 0, -1))
            row.addView(arrow("↓", i < order.size - 1, 1))
            if (k != MainActivity.P_HOME) row.addView(android.widget.Switch(this).apply {
                isChecked = !Pages.hidden(k)
                setOnCheckedChangeListener { _, c -> buzz(); Pages.setHidden(k, !c); renderPages() }
            }) else row.addView(android.view.View(this), LinearLayout.LayoutParams(dp(52), 1))
            box.addView(row)
        }
    }

    private fun pickGesture(g: String, name: String) {
        val opts = Gestures.options()
        choose(name, opts.map { it.second }) { w ->
            val act = opts[w].first
            if (act == Gestures.APP) {
                val apps = Gestures.allowedApps()
                if (apps.isEmpty()) { toast("Uygulama listesi henüz yüklenmedi"); return@choose }
                choose("Hangi uygulama?", apps.map { it.label }) { i -> Gestures.set(g, act, apps[i].pkg); recreate() }
            } else { Gestures.set(g, act); recreate() }
        }
    }

    /** Temaların küçük önizlemesi; dokununca seçilir. */
    private fun themePicker() {
        val grid = themeGrid { i -> if (Db.theme != i) {
            temaSec(i)
            // Bahçe ilk seçildiğinde bir kez: ana ekran tuşu da oraya getirsin mi
            if (i == Look.BAHCE && Db.featYol && !Db.flag("bahceSor") && Gestures.action(Gestures.HOME) == Gestures.NONE) { Db.setFlag("bahceSor", true)
                Pencere(this).setTitle("Ana ekran tuşu da önce Ahiret Yolum'a getirsin mi?").setMessage("Oradayken bir daha basınca uygulamalarının olduğu ekran gelir. Sonra Hareketler bölümünden değiştirebilirsin.")
                    .setNegativeButton("Hayır, eskisi gibi") { _, _ -> recreate() }.setPositiveButton("Evet") { _, _ -> Gestures.homeSec(this, Gestures.PAGE + MainActivity.P_YOL) { recreate() } }.setOnCancelListener { recreate() }.show()
            } else recreate() } }
        col.addView(grid)
        oncekiTema()?.let { (t, _) -> action("Önceki temaya dön: ${Look.THEMES[t]}  ›") { temaSec(t); recreate() } }
        note("Bahçe: Ahiret Yolum'un manzarası her yerde, vakte göre değişir; ana ekranda loş, okuma sayfalarında sade zemin. Siyah ve Beyaz: en sade. Renkli: kategori renkleri. Bahar: her alanın kartı kendi açık tonunda (namaz yeşil, Kur'an mavi, dua mor…). Çerçeve: kartların içi koyu kalır, yalnızca çerçevesi alanın renginde.")
        if (Look.colored) {
            section("Özel tasarım")
            action("Özel tasarımı başlat  ›") {
                Db.setFlag("designMode", true)
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            }
            note("Ana ekrana, Ahiret Yolum'a ve Görevler'e dönersin; her karta dokundukça rengi değişir (yeşil, mavi, mor, pembe… sonra varsayılan). Bu sırada dokunmak yalnızca renk değiştirir. Bitince üstteki \"Bitir\"e bas; renkler kaydedilir ve yedeğe girer.")
            action("Kart renklerini sıfırla  ›") {
                slowConfirm("Kart renkleri sıfırlansın mı?", "Bütün kartlar temanın varsayılan rengine döner.", 0) {
                    val sp = getSharedPreferences("sade", MODE_PRIVATE)
                    val ed = sp.edit(); sp.all.keys.filter { it.startsWith("fi_cc_") || it.startsWith("fi_dc_") }.forEach { k -> ed.remove(k) }; ed.apply()
                    toast("Sıfırlandı")
                }
            }
        }
        if (Look.pastel) {
            section("Alan renkleri")
            for ((k, name) in Look.AREAS) {
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = areaBg(k, 14) }
                r.addView(android.view.View(this).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Look.SWATCH[Look.areaIndex(k)].second) } },
                    LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(12) })
                r.addView(label(name, 16f), LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                r.addView(label(Look.SWATCH[Look.areaIndex(k)].first + "  ›", 14f, Look.areaColor(k)))
                r.setOnClickListener { choose(name, Look.SWATCH.map { it.first }) { c -> Db.setFlagInt("pc_$k", c + 1); recreate() } }
                col.addView(r, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            action("Varsayılan renklere dön  ›") { for ((k, _) in Look.AREAS) Db.setFlagInt("pc_$k", 0); recreate() }
        }
    }

    private fun hapticDialog(hm: Array<String>) {
        val v = if (android.os.Build.VERSION.SDK_INT >= 31)
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(4)) }
        box.addView(label("Her yola \"Dene\" de; telefonun titrediğini \"Seç\". Xiaomi'de genelde güçlü kanal çalışır (sessiz modda da titrer)." +
            if (!v.hasVibrator()) "\nBu telefonda titreşim motoru bulunamadı." else "", 14f, Look.gray))
        val dlg = Pencere(this).setTitle("Titreşim").setView(box)
            .setNegativeButton("Kapat", null).create()
        hm.forEachIndexed { i, n ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
            r.addView(label(n, 16f), LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(label("Dene", 15f, Look.accent).apply { setPadding(dp(14), dp(6), dp(14), dp(6)); setOnClickListener { buzz(true, i) } })
            r.addView(label("Seç", 15f).apply {
                setPadding(dp(14), dp(6), 0, dp(6))
                setOnClickListener { Db.setFlagInt("hapticMode", i); Db.haptic = true; dlg.dismiss(); recreate() }
            })
            box.addView(r)
        }
        val levels = listOf("Orta", "Hafif", "Güçlü")
        box.addView(label("Güç", 13f, Look.gray).apply { setPadding(0, dp(14), 0, dp(4)) })
        val lr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        levels.forEachIndexed { i, n ->
            lr.addView(label(if (Db.flagInt("hapticLevel") == i) "● $n" else n, 15f, if (Db.flagInt("hapticLevel") == i) Look.accent else Look.fg).apply {
                setPadding(0, dp(6), dp(22), dp(6))
                setOnClickListener { Db.setFlagInt("hapticLevel", i); buzz(true); dlg.dismiss(); recreate() }
            })
        }
        box.addView(lr)
        dlg.show()
    }

    private fun refreshHidden() {
        val box = hiddenBox ?: return
        box.removeAllViews()
        val hidden = Db.apps.filterValues { it.hidden }.keys
        if (hidden.isEmpty()) box.addView(label("—", 15f, Look.dim))
        for (pkg in hidden) {
            box.addView(label(Apps.labelOf(this, pkg), 16f, Look.gray).apply {
                setPadding(0, dp(7), 0, dp(7))
                setOnClickListener { Db.edit(pkg) { it.hidden = false }; refreshHidden() }
            })
        }
    }

    // ================================================================ namaz vakti

    /** Açık soru penceresi varken sayfa yeniden kurulmaz; yalnız satırın yazısı tazelenir */
    private var kazaTv: TextView? = null
    private fun refreshPrayer() { kazaTv?.text = "Kendiliğinden kaza: ${Yol.KAZA_MODES[Yol.kazaMode]}  ›" }

    private fun prayerPage() {
        title("Namaz")
        section("Hatırlatıcılar")
        toggle("Vakit girince \"Namaza kalk\" bildirimi", Yol.flag("ezan", true)) { Yol.setFlag("ezan", it); Yol.scheduleEzan(this) }
        toggle("Sıradaki vakit kilit ekranında dursun", VakitBildirim.acik) { on ->
            if (on && !Db.hasLocation) { toast("Önce aşağıdan konumunu al"); recreate(); return@toggle }
            VakitBildirim.acik = on; VakitBildirim.kur(this, true)
            if (on && !Reminders.canNotify(this)) { if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9) }; recreate() }
        note("Vakit ve kalan süre, bildirimlerde sessizce durur; duvar kâğıdına dokunmaz. Silersen sonraki vakitte yeniden gelir.")
        if (VakitBildirim.acik) action("Kilit ekranında görünmüyor mu?  ›", 15f, Look.gray) { Pencere(this).setTitle("Kilit ekranında görünmüyorsa").setMessage("Açılan sayfada \"Sıradaki vakit\" bildiriminin kilit ekranında gösterilmesine izin ver. Telefonunun genel ayarında kilit ekranı bildirimleri de açık olmalı.").setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sayfayı aç") { _, _ -> safeStart(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, VakitBildirim.CH)) }.show() }
        toggle("Kılmadıysan sor (vakitten 40 dk sonra)", Db.flag("namazAsk", true)) { Db.setFlag("namazAsk", it) }
        run {
            // hatırlatmaların durumu: neden gelmediğini görmek için
            val nm = getSystemService(android.app.NotificationManager::class.java)
            val chOff = nm.getNotificationChannel(Yol.CH)?.importance == android.app.NotificationManager.IMPORTANCE_NONE
            val dndOn = nm.currentInterruptionFilter != android.app.NotificationManager.INTERRUPTION_FILTER_ALL
            val at = Yol.nextEzanAt()
            val lines = listOf(
                (if (Db.hasLocation) "✓ Konum var" else "✕ Konum yok: önce aşağıdan konumu al"),
                (if (Reminders.canNotify(this)) "✓ Bildirim izni açık" else "✕ Bildirim izni kapalı"),
                (if (chOff) "✕ \"Ezan vakti\" bildirim kanalı kapalı" else "✓ Ezan kanalı açık"),
                (if (Yol.flag("ezan", true) && at > System.currentTimeMillis()) "✓ Sonraki: " + java.text.SimpleDateFormat("EEE HH:mm", Dil.yerel).format(java.util.Date(at)) else "✕ Sonraki ezan kurulu değil"),
                (if (Koc.enabled) "✓ Akıllı bildirimler açık" else "◐ Akıllı bildirimler kapalı (\"Kıldın mı?\" yine gelir)"),
                (if (FocusService.instance != null) "✓ Odak servisi çalışıyor" else "✕ Odak servisi kapalı: \"Kıldın mı?\" ve vakit uyarıları gelmez"),
                (if (dndOn) "◐ Rahatsız Etmeyin şu an açık: namaz bildirimleri yine de geçer" else "✓ Rahatsız Etmeyin kapalı"))
            note(lines.joinToString("\n"))
            action("Deneme bildirimi gönder  ›", 15f, Look.accent) {
                if (!Reminders.canNotify(this)) { if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9); return@action }
                if (chOff) { startActivity(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, Yol.CH)); return@action }
                Yol.showEzan(this); Yol.scheduleEzan(this); toast("Gönderildi. Gelmediyse telefonun bildirim ayarlarına bak.")
            }
        }
        note("Bildirimdeki \"Kıldım\" düğmesi namazı Ahiret Yolum'a işler; \"20 dk sonra sor\" erteler. Yalnızca ekran açıkken sorar. Bildirim gönderme izni gerekir.")
        toggle("Vakte 10 dk kala uyar (dikkat dağıtıcıdaysan)", Db.flag("namazSoon", true)) { Db.setFlag("namazSoon", it) }
        section("Kaza")
        kazaTv = action("Kendiliğinden kaza: ${Yol.KAZA_MODES[Yol.kazaMode]}  ›", 16f) {
            choose("İşaretlenmeyen vakit", Yol.KAZA_MODES) { w ->
                if (w == 2 && Yol.kazaMode != 2) NamazAyar.kapat(this) { refreshPrayer() } else if (Yol.kazaMode == 2 && w != 2) { NamazAyar.ac(w); recreate() } else { Db.setFlagInt("kazaMode", w); recreate() } }
        }
        note("Sor, sonra yaz: vakit çıkmadan 20 dk önce \"Kıldın mı?\" diye sorar; işaretlenmezse kazaya yazar ve \"Kılmıştım, düzelt\" düğmesiyle haber verir. Sormadan yaz: eskisi gibi sessizce yazar. Kapalı: kazayı yalnız sen işaretlersin.")

        toggle("Kaza sayacı görünsün", Yol.flag("kazaGoster", true)) { Yol.setFlag("kazaGoster", it) }
        action("Mazeretli gün  ›", 16f) { NamazAyar.mazeret(this) { } }
        note("Bu ayarların kısası Ahiret Yolum'da Namaz başlığının yanındaki ⚙ içinde.")

        section("Namaz modu")
        guardedToggle("Vakit girince namaz modu", Db.featPrayer) { Db.featPrayer = it; FocusService.poke() }
        prayerMinEt = field("Kaç dakika sürsün", Db.prayerMinutes.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Sosyal medya, video ve oyun kapanır, bildirimler bekler. Hangi uygulamalar: Modlar ve yeni gün › Modlar › Namaz.")

        section("Konum ve vakitler")
        latEt = field("Enlem (ör. 41.0082)", fmt(Db.lat), DECIMAL)
        lonEt = field("Boylam (ör. 28.9784)", fmt(Db.lon), DECIMAL)
        action("Konumumu al") { fetchLocation() }
        offEt = field("Temkin dk: İmsak,Güneş,Öğle,İkindi,Akşam,Yatsı", Db.offsetsText)
        if (Db.hasLocation) action("Diyanet vaktine göre düzelt  ›", 15f, Look.accent) {
            ask("Bugünün Diyanet vakitleri (İmsak Güneş Öğle İkindi Akşam Yatsı)", "") { txt ->
                val parts = Regex("(\\d{1,2})[:.](\\d{2})").findAll(txt).map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }.toList()
                if (parts.size != 6) { toast("6 vakit yazmalısın, ör. 06:12 07:41 12:58 15:31 17:59 19:23"); return@ask }
                val raw = PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, IntArray(6))
                Db.offsetsText = (0..5).joinToString(",") { (parts[it] - raw[it]).toString() }
                toast("Vakitler Diyanet'e göre düzeltildi"); recreate()
            }
        }
        note("diyanet.gov.tr'den şehrinin bugünkü vakitlerini yaz; fark kaydedilir ve her gün uygulanır.")
        toggle("Cuma modu: cuma namazından 45 dk önce ve sonra namaz modu", Db.flag("cumaMode")) { Db.setFlag("cumaMode", it) }
        if (Db.hasLocation) action("Ev konumu: şu anki konum" + (if (Db.flag("seferi")) " (şu an seferi, ~${Db.flagInt("seferKm")} km)" else "") + "  ›", 15f, Look.gray) {
            Db.setFlagStr("homeLat", Db.lat.toString()); Db.setFlagStr("homeLon", Db.lon.toString()); Db.setFlag("seferi", false); toast("Ev konumu kaydedildi"); recreate()
        }
        note("Evden 90 km'den uzaktaysan Ahiret Yolum'da seferîlik notu çıkar.")
        note("Varsayılan ${Db.DEFAULT_OFFSETS}. Birkaç gün Diyanet takvimiyle karşılaştır; fark varsa buradan düzelt.")
        previewTv = label("", 14f, Look.gray).apply { setPadding(0, dp(8), 0, 0) }
        col.addView(previewTv)
        action("Bugünkü vakitleri hesapla") { save(); updatePreview(); Yol.scheduleEzan(this) }
    }

    private fun updatePreview() {
        val tv = previewTv ?: return
        if (!Db.hasLocation) { tv.text = "Konum girilmedi."; return }
        val t = PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets)
        tv.text = PrayerTimes.NAMES.indices.joinToString("   ") { "${PrayerTimes.NAMES[it]} ${PrayerTimes.hhmm(t[it])}" }
    }

    private fun fetchLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 7)
            return
        }
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in lm.getProviders(true)) {
            try {
                val l = lm.getLastKnownLocation(p) ?: continue
                val b = best
                if (b == null || l.time > b.time) best = l
            } catch (_: SecurityException) {
            }
        }
        val b = best
        if (b == null) {
            toast("Konum bulunamadı. Haritalar'ı bir kez açıp tekrar dene ya da elle gir.")
            return
        }
        latEt?.setText(String.format(Locale.US, "%.4f", b.latitude))
        lonEt?.setText(String.format(Locale.US, "%.4f", b.longitude))
        save()
        updatePreview()
        toast("Konum alındı")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && !Kisiler.granted(this)) Kisiler.denied(this)
        if (requestCode == 7 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) fetchLocation()
        if (requestCode == 9) { if (grantResults.firstOrNull() == PackageManager.PERMISSION_DENIED) Db.setFlag("notifDenied", true); if (page != "setup") recreate() else renderSetup() }
    }

    // ================================================================ sözler

    private fun contentPage() {
        title("Sözler")
        note("Ana ekrandaki kart her gün bir söz gösterir; dokununca sonrakine geçer. Liste boşsa varsayılan seçki (ayetler, hadisler, büyüklerin sözleri ve telefonun bir araç olduğunu hatırlatan sözler) kullanılır. Kendi listeni yazarsan her sözü bir boş satırla ayır, kaynağı \"— \" ile son satıra yaz.")
        contentEt = EditText(this).apply {
            hint = Dil.t("Boş = varsayılan liste")
            setHintTextColor(Look.dimYazi)
            setTextColor(Look.fg)
            textSize = 14f
            minLines = 6
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(Db.customContent)
        }
        col.addView(contentEt)
        navRowAction("Söz ekle · içe aktar · yapay zekâ", "${Liste.items(Liste.SOZ).size} eklenen söz; yukarıdaki listeye katılır") {
            startActivity(Intent(this, ListeActivity::class.java).putExtra(ListeActivity.EXTRA_KIND, Liste.SOZ))
        }
        action("Varsayılan listeyi buraya kopyala (düzenlemek için)") {
            contentEt?.setText((Content.DEFAULT + Content.TOOL).joinToString("\n\n"))
        }
        action("Listeyi boşalt (varsayılana dön)", 16f, Look.gray) { contentEt?.setText("") }
    }

    // ================================================================ gizlilik

    private fun privacyPage() {
        title("Gizlilik")
        section("Kısaca")
        note("Sadece Telefon'un internet izni yoktur. Hiçbir veri toplanmaz, hiçbir sunucuya gönderilmez, reklam veya analiz aracı yoktur. Her şey yalnızca bu telefonda işlenir ve uygulamayı silince silinir.")
        section("İzinler ne için")
        note("• Erişilebilirlik: önde hangi uygulamanın olduğunu öğrenir; engelleme, bekleme ekranı, sayaç ve kilitleme için. Kısa video uyarısı açıksa Instagram, YouTube gibi uygulamalarda kaydırılan bölümün ekrandaki iç adını ve sırasını okur (Reels/Shorts'ta mısın diye); yazdıklarını, mesajlarını ve şifreleri okumaz, hiçbirini kaydetmez.")
        note("• Kullanım erişimi: hangi uygulamada ne kadar süre geçtiği; ekran süresi, limitler ve raporlar için.")
        note("• Bildirim okuma: bildirimleri bekletmek ve Bugün sayfasında göstermek için. İçerikler kaydedilmez, telefon yeniden başlayınca silinir.")
        note("• Konum (yaklaşık): yalnızca namaz vakti hesabı için, \"Konumumu al\" dediğinde bir kez okunur.")
        note("• Rahatsız Etmeyin, alarm, bildirim gönderme: modlarda sessize alma ve görev hatırlatıcıları için.")
        note("• Uygulama listesi: ana ekranda uygulamalarını gösterebilmek için (bir ana ekran uygulamasının temel işlevi).")
        section("Saklanan veriler (yalnızca telefonda)")
        note("Ayarların, modların, takvimin, görevlerin, uygulama başına kuralların ve bekleme ekranındaki seçimlerinin sayısı (muhasebe için).")
    }

    // ================================================================ kaydet

    private fun yolPage() {
        title("Ahiret Yolum", if (Avlu.acik) "bahce" else "yol")
        note("Namaz, Kur'an ve günlük amellerin takibi: sana göre kurulan ve onayınla yavaş yavaş artan plan. Her parça ayrı açılıp kapanır; veriler yalnızca bu telefonda kalır.")
        toggle("Ahiret Yolum modu", Db.featYol) { Db.featYol = it; Yol.scheduleEzan(this) }
        navRowAction("Sayfa görünümü: " + if (Avlu.acik) "Yol ve bahçe" else "Klasik", "Kayıtların ikisinde de aynı; istediğin zaman değiştir") { choose("Sayfa görünümü", listOf("Yol ve bahçe", "Klasik (liste)")) { w -> Db.setFlag("yolKlasik", w == 1); recreate() } }
        navRowAction(if (Ahiret.done) "Planı yeniden kur" else "Planı kur", if (Ahiret.done) "Birkaç soruyla sana göre plan" else "Henüz kurulmadı: birkaç soruyla başla") { startActivity(Intent(this, AhiretActivity::class.java)) }

        section("Bahçe")
        note("Ahiret Yolum'da yaptığın her amel bahçeyi büyütür. Bir iki gün ara verince yalnız çiçekler kapanır; ara uzarsa bahçe yavaşça geri çekilir, dönünce toparlanır.")
        if (Bahce.geriAlinir) navRowAction("Bahçemi geri getir", "Baştan başlamadan önceki hâli; bir gün içinde") { if (Bahce.geriAl()) toast("Bahçen geri geldi"); recreate() }
        else navRowAction("Baştan başla", "Yalnız bahçe sıfırlanır; kayıtların kalır") { Bahce.sor(this) { recreate() } }
        navRowAction("Bahçe ayarları", "Görünüm, güneş, dere, köşk, çiçekler") { Avlu.ac(this, "bahceAyar") }

        section("Parçalar")
        for ((k, t, sub) in Yol.PILLARS) {
            toggle(t, Yol.on(k)) { Yol.setFlag(k, it) }
            note(sub)
        }

        section("Hedefler")
        note("Küçük başla; az ama devamlı olan amel daha sevimlidir. Hedefi tutturduğun günler seriye sayılır.")
        yolNums["kuranGoal"] = field("Kur'an: günlük sayfa", Yol.kuranGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolNums["mealGoal"] = field("Kur'an meali: günlük sayfa", Yol.mealGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolNums["kitapGoal"] = field("Kitap: günlük sayfa", Yol.kitapGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolNums["sporGoal"] = field("Spor: haftada kaç gün", Yol.sporGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolZikrEt = field("Zikirler (her satır: isim = hedef)", Yol.text("zikir", Yol.zikirItems().joinToString("\n") { "${it.first} = ${it.second}" })).apply {
            isSingleLine = false; minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        note("Bekleme ekranındaki zikir (${Db.zikrText}) bu listede aynı adla varsa sayısı buraya da eklenir.")

        section("Niyet ve muhasebe")
        note("Sabah tek bir niyet seçilir; yatsıdan sonra en çok 4 dokunuş: niyeti tuttun mu, günün aynası (veri), haftanın tavsiyesiyle ilgili tek soru ve isteğe bağlı bir satır. Her hafta On Tavsiye'den biri üzerinde durulur; Ahiret Yolum'daki karta dokunarak değiştirilir.")

        section("Hatırlatmalar")
        note("Ezan bildirimi ve \"kıldın mı\" sorusu: Ayarlar › Namaz.")
        toggle("Bekleme ekranında ilgili tavsiye", Yol.flag("gateBenna", true)) { Yol.setFlag("gateBenna", it) }
        note("Sosyal medyada tartışma ve gıybet, videoda gülme ve şaka, oyunda vakit tavsiyesi gösterilir. \"Boş vakit\" seçilince önce Kur'an/zikir önerilir.")
    }

    private var backupInfo: TextView? = null

    /** Klasör seçilince sürecek iş (temizlik ya da liste) */
    private var klasorSonra: (() -> Unit)? = null
    private fun klasorSec(sonra: () -> Unit) { klasorSonra = sonra
        Pencere(this).setTitle("Yedek klasörünü göster").setMessage("Açılan ekranda İndirilenler › ${Backup.FOLDER} klasöründeyken \"Bu klasörü kullan\"a bas. Yalnız adı \"SadeceTelefon-yedek\" ve \"SadeceTelefon-kitaplar\" ile başlayan dosyalara dokunurum.")
            .setNegativeButton("Vazgeç", null).setPositiveButton("Klasörü aç") { _, _ -> @Suppress("DEPRECATION") runCatching { startActivityForResult(Backup.klasorIntent(), REQ_KLASOR) }.onFailure { toast("Klasör seçici açılamadı") } }.show() }
    private fun klasorGeldi(uri: android.net.Uri) { runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        Thread { val n = runCatching { Backup.klasordekiler(applicationContext, uri.toString()).size }.getOrDefault(0)
            runOnUiThread { if (isFinishing) return@runOnUiThread
                if (n == 0) { Pencere(this).setTitle("Bu klasörde yedek yok").setMessage("Yedekler İndirilenler › ${Backup.FOLDER} klasöründe durur. Onu seçip dene.").setPositiveButton("Yeniden seç") { _, _ -> klasorSec(klasorSonra ?: {}) }.setNegativeButton("Vazgeç", null).show(); return@runOnUiThread }
                Db.setFlagStr("yedekKlasor", uri.toString()); (klasorSonra ?: { eskiYedek() })() } }.start() }

    /** Klasör bir kez seçilir; silinecekler sayısıyla sorulur */
    private fun eskiYedek() {
        if (Db.flagStr("yedekKlasor").isEmpty()) { klasorSec { eskiYedek() }; return }
        toast("Yedeklere bakıyorum…")
        Thread { val h = runCatching { Backup.klasordekiler(applicationContext) }.getOrNull(); val l = h?.let { Backup.fazla(it, Backup.kac) }
            runOnUiThread { if (isFinishing) return@runOnUiThread
                if (l == null) { Db.setFlagStr("yedekKlasor", ""); toast("Klasöre ulaşılamadı, yeniden seç"); klasorSec { eskiYedek() }; return@runOnUiThread }
                if (l.isEmpty()) { Pencere(this).setTitle("Fazla yedek yok").setMessage("Klasörde ${h.size} dosya var ve hepsi gerekli: son ${Backup.kac} günün yedeği, önceki kurulumların sonuncusu ve kitaplar.").setPositiveButton("Tamam", null).show(); return@runOnUiThread }
                Pencere(this).setTitle("${l.size} eski yedek silinsin mi?").setMessage("Toplam ${(l.sumOf { it.boy } / 1_000_000).coerceAtLeast(1)} MB yer açılır. Kalacaklar: son ${Backup.kac} günün yedeği, önceki kurulumların her birinden sonuncusu ve en dolu olanı.").setNegativeButton("Vazgeç", null)
                    .setPositiveButton("Sil") { _, _ -> Thread { val n = Backup.sil(applicationContext, l); runOnUiThread { if (!isFinishing) Pencere(this).setTitle("$n yedek silindi").setMessage(if (n < l.size) "${l.size - n} dosya silinemedi. Telefonunun Dosyalar uygulamasından silebilirsin." else "${h.size - n} dosya kaldı.").setPositiveButton("Tamam", null).show() } }.start() }.show() } }.start()
    }

    /** Telefondaki yedekler: tarihi ve ne kadar dolu olduğuyla; dokununca geri yükle, gönder ya da sil */
    private fun yedekListesi() { toast("Yedeklere bakıyorum…")
        Thread { val l = Backup.hepsi(applicationContext)
            runOnUiThread { if (isFinishing) return@runOnUiThread; val ek = Db.flagStr("yedekKlasor").isEmpty()
                val ad = l.map { Backup.satir(it) } + (if (ek) listOf("Önceki kurulumların yedeklerini de göster…") else emptyList()) + "Başka bir dosya seç (Drive, WhatsApp…)"
                choose("Telefondaki yedekler" + (if (l.isEmpty()) "\nBu kurulumun yazdığı yedek yok." else ""), ad) { i ->
                    if (i == ad.size - 1) withParent("Yedekten geri yükle") { @Suppress("DEPRECATION") startActivityForResult(Backup.pickIntent(), REQ_RESTORE) } else if (i >= l.size) klasorSec { yedekListesi() } else { val e = l[i]; choose(Backup.satir(e) + "\n${e.ad} · ${e.boy / 1024} KB", listOf("Geri yükle", "Sil")) { w ->
                        if (w == 0) withParent("Yedekten geri yükle") { restoreBackup(e.uri) }
                        else Pencere(this).setTitle("Bu yedek silinsin mi?").setMessage(Backup.satir(e)).setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> Thread { val n = Backup.sil(applicationContext, listOf(e)); runOnUiThread { toast(if (n == 1) "Silindi" else "Silinemedi"); yedekListesi() } }.start() }.show() } } } } }.start() }

    private fun ozelBolum() {
        section("Özel yazıların")
        note("Yazdıkların, dua defterin ve hedeflerin (\"Nefsim\" dahil). Telefonda başka uygulamalar bunları okuyamaz; ama yedek dosyasını eline geçiren, parola yoksa okuyabilir.")
        if (Ozel.bekleyen(this)) action("Geri yüklenen yedekte kilitli yazıların var: aç  ›", 17f, Look.amber) { ozelParolaSor { recreate() } }
        action("Yedekte parolayla kilitle: ${if (Ozel.parolali) "açık" else "kapalı"}  ›") {
            if (Ozel.parolali) choose("Yedekteki özel yazılar kilitli", listOf("Parolayı değiştir", "Kilidi kaldır (yeni yedekler için)")) { w -> if (w == 0) ozelParola() else { Ozel.parolaKoy(""); recreate() } } else ozelParola() }
        toggle("Defterleri açarken telefon kilidini sor", Ozel.kilitSor) { on ->
            if (on && !(getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure) { toast("Önce telefonuna ekran kilidi (PIN, desen, parmak izi) kur"); recreate() }
            else if (on) { Ozel.kilitSor = true; Ozel.kapat() } else { Ozel.kapat(); if (Ozel.kilitli(this)) { Ozel.kilitAc(this) } else Ozel.kilitSor = false } }
    }
    private fun ozelParola() = ask("Parola belirle (en az 6 harf ya da rakam)\nUnutursan yedekteki bu yazılar açılamaz; ben de açamam. Geri kalan her şey yine yüklenir.", "") { p ->
        if (p.length < 6) toast("En az 6 karakter olsun") else ask("Aynı parolayı bir daha yaz", "") { q -> if (p != q) toast("İkisi aynı değil") else Thread { Ozel.parolaKoy(p); runOnUiThread { toast("Bundan sonraki yedeklerde kilitli"); recreate() } }.start() } }

    private fun backupPage() {
        title("Yedekleme", "yedek")
        note("Yedek tek bir .zip dosyasıdır: ayarlar, tema ve renkler, modlar ve takvim, görevler, panolar, favoriler, Ahiret Yolum kayıtları, kaza, muhasebeler, akıllı plan ve 60 günlük kullanım ritmi. Geri yükleyince her şey kaldığı yerden devam eder.")
        backupInfo = note(Backup.lastText())

        action("Telefondaki yedekler  ›") { yedekListesi() }

        section("Yedeği nereye alayım?")
        action("Telefona kaydet  ›") {
            Thread {
                val n = Backup.toDownloads(applicationContext, withDocs = true)
                runOnUiThread {
                    backupInfo?.text = Backup.lastText()
                    val k = Backup.docCount(applicationContext)
                    if (n != null) toast("İndirilenler/${Backup.FOLDER}/$n" + if (k > 0) " · $k kitap dahil" else "") else saveAs()
                }
            }.start()
        }
        note("İndirilenler › ${Backup.FOLDER} klasörüne. Uygulama silinse de kalır; ama telefon sıfırlanırsa gider.")
        action("Google Drive'a kaydet  ›") { saveAs() }
        note("Açılan pencerede soldaki menüden Drive'ı seç. Dosyayı Drive uygulaması yükler; Sadece Telefon internete çıkmaz. USB bellek ya da başka bir klasör de seçebilirsin.")
        Backup.eksik(this).size.let { n -> if (n > 0) action("$n kitap bu telefonda yok. Tam yedeği seç  ›") { kitapYedegiSec() } }
        action("Gönder (WhatsApp, e-posta…)  ›") { shareBackup() }
        note("Telefonu sıfırlayacaksan en kolayı: yedeği kendine WhatsApp'tan ya da e-postayla gönder, sonra yeni telefonda o dosyayı geri yükle.")

        section("Otomatik")
        toggle("Her gün telefona yedekle", Db.autoBackup) { Db.autoBackup = it }
        lateinit var kac: TextView
        kac = action("Saklanacak yedek: son ${Backup.kac}  ›") { choose("Kaç yedek saklansın?\nYenisi yazılınca eskisi silinir.", listOf("Yalnız son günün", "Son 3 günün", "Son 7 günün")) { w -> Backup.kac = intArrayOf(1, 3, 7)[w]; kac.text = "Saklanacak yedek: son ${Backup.kac}  ›"; Thread { runCatching { Backup.temizle(applicationContext) } }.start() } }
        action("Birikmiş eski yedekleri temizle  ›") { eskiYedek() }
        note("Uygulamayı silip yeniden kurduysan Android eski yedekleri bize göstermez, bu yüzden birikir. Klasörü bir kez gösterirsen fazlası silinir. Her kurulumun son yedeği ve en dolu olanı hep kalır.")
        note("Günde bir kez, ana ekran açıldığında, İndirilenler'e. Okuma yerlerin (Kur'an, meal, kitaplar) her yedekte var.")
        note("Kitap PDF'lerin ve \"Dinle\" bölümüne eklediğin sesler haftada bir, kitap ekleyip çıkarınca da sıradaki yedekte aynı dosyanın içine girer. O dosyanın adı \"-tam\" ile biter; onu seçince her şey tek seferde döner. Günlük yedeği seçersen kitaplar telefondaki son tam yedekten kendiliğinden alınır." + (Backup.booksText()?.let { "\n$it" } ?: ""))
        action("Google hesabı yedeği  ›") {
            runCatching { startActivity(Intent("android.settings.BACKUP_AND_RESET_SETTINGS")) }
                .recoverCatching { startActivity(Intent(android.provider.Settings.ACTION_PRIVACY_SETTINGS)) }
                .onFailure { safeStart(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        }
        note("Android'in kendi yedeği. Telefonunda Google yedeklemesi açıksa Sadece Telefon'un verileri de Google hesabına yedeklenir ve yeni telefonda aynı hesapla girince kendiliğinden geri gelir. Bu yedeği Android ve Google yapar; kitap PDF'leri boyut sınırı yüzünden dahil edilmez.")

        ozelBolum()

        section("Geri yükle")
        action("Yedekten geri yükle  ›") { yedekListesi() }
        note("Listeden tarihine göre seç ya da başka bir dosya göster: İndirilenler, Drive, WhatsApp (WhatsApp'ta önce telefona kaydetmek gerekebilir). Zip'i çıkarman gerekmez. Geri yükleme şimdiki bütün verilerin yerine yedektekileri koyar ve uygulamayı yeniden başlatır.")
    }

    private fun shareBackup() {
        val hasDocs = Backup.kitapVar(this)
        val go = { withDocs: Boolean ->
            toast("Yedek hazırlanıyor…")
            Thread {
                val f = Backup.toShare(applicationContext, withDocs)
                runOnUiThread {
                    backupInfo?.text = Backup.lastText()
                    if (f == null) { toast("Yedek hazırlanamadı"); return@runOnUiThread }
                    val send = Intent(Intent.ACTION_SEND).setType("application/zip")
                        .putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(f))
                        .putExtra(Intent.EXTRA_SUBJECT, "Sadece Telefon yedeği")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    safeStart(Intent.createChooser(send, Dil.t("Yedeği gönder")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }.start()
        }
        if (!hasDocs) go(false)
        else choose("Kitaplar da girsin mi?", listOf("Kitaplar ve sesler hariç (küçük dosya)", "Kitaplar ve sesler dahil (tam yedek)")) { go(it == 1) }
    }

    private fun saveAs() {
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, Backup.fileName(Backup.kitapVar(this))), REQ_SAVE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == Ozel.ISTEK) { @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data); if (resultCode == RESULT_OK) Ozel.kilitSor = false; recreate(); return }
        if (requestCode == REQ_WALL) {
            super.onActivityResult(requestCode, resultCode, data)
            val uri = data?.data ?: return
            if (resultCode != RESULT_OK) return
            toast("Arka plan hazırlanıyor…")
            Thread {
                val ok = Wall.savePhoto(applicationContext, uri)
                runOnUiThread { if (ok) recreate() else toast("Fotoğraf açılamadı") }
            }.start()
            return
        }
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_SAVE -> Thread {
                val ok = runCatching { contentResolver.openOutputStream(uri)?.use { Backup.write(applicationContext, it, withDocs = true) } != null }.getOrDefault(false)
                if (ok) Db.lastBackup = System.currentTimeMillis()
                runOnUiThread { backupInfo?.text = Backup.lastText(); toast(if (ok) "Yedek kaydedildi" else "Kaydedilemedi") }
            }.start()
            REQ_RESTORE -> restoreBackup(uri)
            REQ_KITAP -> restoreBackup(uri, kitap = true)
            REQ_KLASOR -> klasorGeldi(uri)
        }
    }

    private fun saveYol() {
        for ((k, et) in yolNums) et.text.toString().toIntOrNull()?.let { Yol.setNum(k, it.coerceIn(0, 1000)) }
        yolZikrEt?.let { Yol.setText("zikir", it.text.toString()) }
    }

    private fun save() {
        if (page == "yol") saveYol()
        latEt?.let { Db.lat = it.text.toString().replace(',', '.').toDoubleOrNull() ?: Double.NaN }
        lonEt?.let { Db.lon = it.text.toString().replace(',', '.').toDoubleOrNull() ?: Double.NaN }
        offEt?.let { Db.offsetsText = it.text.toString().trim().ifEmpty { Db.DEFAULT_OFFSETS } }
        waitEt?.let { Db.waitSeconds = it.text.toString().toIntOrNull() ?: 15 }
        remindEt?.let { Db.reminderEvery = it.text.toString().toIntOrNull() ?: 10 }
        prayerMinEt?.let { et ->
            val pm = et.text.toString().toIntOrNull() ?: 20
            if (pm < Db.prayerMinutes && Db.pinOn) et.setText(Db.prayerMinutes.toString()) // PIN varken kısaltılamaz
            else Db.prayerMinutes = pm
        }
        contentEt?.let { Db.customContent = it.text.toString() }
        if (page == "cats") saveCats()
        breakEt?.let { Db.breakEvery = it.text.toString().toIntOrNull() ?: 30 }
        sessWarnEt?.let { Db.appSessionWarn = it.text.toString().toIntOrNull() ?: 20 }
        dailyWarnEt?.let { Db.appDailyWarn = it.text.toString().toIntOrNull() ?: 60 }
        workCapEt?.let { et ->
            val n = et.text.toString().toIntOrNull() ?: 180
            if (n > Db.workCap && Db.pinOn && !Veli.parentNow()) et.setText(Db.workCap.toString())
            else if (Bekleyen.isSure(n, Veli.parentNow())) { et.setText(Db.workCap.toString()); toast("İş ve ders süresini artırmak yarın geçerli olacak") }
        }
        zikrEt?.let { Db.zikrText = it.text.toString().trim() }
        zikrCountEt?.let { et ->
            val n = et.text.toString().toIntOrNull() ?: 10
            if (n < Db.zikrCount && Db.pinOn) et.setText(Db.zikrCount.toString()) else Db.zikrCount = n
        }
        goalEt?.let { et ->
            val n = et.text.toString().toIntOrNull() ?: 60
            if (n > Db.dailyGoal && Db.pinOn) et.setText(Db.dailyGoal.toString()) else Db.dailyGoal = n
        }
    }

    private fun fmt(d: Double): String = if (d.isNaN()) "" else String.format(Locale.US, "%.4f", d)

    companion object {
        /** Ayar kilidi açıldıktan sonraki 10 dk (süreç içinde) */
        /** Bildirimler sayfasında açık bırakılan bölümler (süreç içinde) */
        private val foldOpen = HashSet<String>()
        const val PAGE = "page"; const val KITAP = "kitap"
        const val FIND = "find"
        private const val REQ_SAVE = 51; private const val REQ_KITAP = 58
        private const val REQ_RESTORE = 52
        private const val REQ_KLASOR = 53
        private const val REQ_WALL = 54
        private const val WRAP = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        const val DECIMAL = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    }
}
