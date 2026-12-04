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
        if (locked()) { unlockThen { buildPage() }; return }
        buildPage()
    }

    /** Ayar kilidi: PIN varsa ve kilit açıksa ayarlara girmek PIN ister (10 dk geçerli). */
    private fun locked(): Boolean =
        Db.pinOn && Db.flag("settingsLock") && System.currentTimeMillis() - unlockedAt > 10 * 60_000L

    private fun unlockThen(go: () -> Unit) {
        val et = EditText(this).apply {
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
        }
        android.app.AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle("Ayarlar kilitli")
            .setMessage("Sorumlunun PIN'ini gir.")
            .setView(et)
            .setCancelable(false)
            .setNegativeButton("Vazgeç") { _, _ -> finish() }
            .setPositiveButton("Aç") { _, _ ->
                if (Db.checkPin(et.text.toString())) { unlockedAt = System.currentTimeMillis(); go() }
                else { toast("PIN yanlış"); finish() }
            }
            .show()
    }

    private fun buildPage() {
        when (page) {
            "setup" -> setupPage()
            "features" -> featuresPage()
            "notif" -> notifPage()
            "cats" -> catsPage()
            "limits" -> limitsPage()
            "look" -> lookPage()
            "prayer" -> prayerPage()
            "content" -> contentPage()
            "privacy" -> privacyPage()
            "yol" -> yolPage()
            "backup" -> backupPage()
            "genc" -> gencPage()
            "koc" -> kocPage()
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
            }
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

    private fun hub() {
        title("Ayarlar")
        setupSub = navRow("Kurulum ve izinler", "", "setup")
        navRow("Akıllı bildirimler", "Çok kullanım, gece, namaz, gün sonu hatırlatmaları", "koc")
        navRow("Gençler için kurulum", "Yaşa göre hazır ayar, sorumlu PIN'i, ayar kilidi", "genc")
        navRow("Dava Yolum", "On Tavsiye: namaz, Kur'an, zikir, hal hatır, muhasebe, ezan", "yol")
        navRow("Özellikler", "Namaz modu, sayaç, oturum, muhasebe, niyet, görevler, PIN", "features")
        navRow("Kategoriler", "Sosyal medya, video, oyun: kural, günlük hak, bekleme", "cats")
        navRow("Bildirimler", "Öncelikli uygulamalar, bekletme kuralları", "notif")
        navRow("Modlar, takvim ve kısıtlar", "Hangi saatte hangi uygulama kapalı, bekleme süresi", "limits")
        navRow("Görünüm", "Tema, yazı tipi, boyut, gri ton, gizli uygulamalar", "look")
        navRow("Namaz vakti", "Konum ve temkin", "prayer")
        navRow("Ayet, hadis ve sözler", "Ana ekrandaki söz kartı", "content")
        navRow("Yedekleme", "Her gün telefona otomatik yedek, geri yükleme", "backup")
        navRow("Gizlilik", "Hangi veri ne için kullanılıyor", "privacy")
        note("\nİpucu: uygulama listesinde bir uygulamaya uzun basarak ona özel limit, engel, gri ton ve bildirim ayarı yapabilirsin.")
    }

    private fun navRow(t: String, sub: String, p: String): TextView {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { go(p) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(label(t, 19f), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(label("›", 20f, Look.gray))
        box.addView(head)
        val s = label(sub, 13f, Look.gray).apply { setPadding(0, dp(3), dp(24), 0) }
        box.addView(s)
        col.addView(box)
        return s
    }

    // ================================================================ kurulum

    private fun setupPage() {
        title("Kurulum")
        note("Mavi ● tamam, beyaz ○ eksik. Satıra dokununca ilgili ayar açılır. Zorunlu olanlar olmadan kısıtlar çalışmaz.")
        listBox = box()
        section("Sayaç ve servis testi")
        action("Sayacı test et  ›", 16f) {
            val err = FocusService.testOverlay()
            if (err == null) toast("Sağ üstte 4 sn \"Sayaç testi\" görünmeli. Görünmediyse Xiaomi açılır pencere iznini kontrol et.")
            else android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Sayaç çalışmıyor").setMessage(err).setPositiveButton("Tamam", null).show()
        }
        note("Sayaç; sosyal medya, video, oyun ve kısıtlı uygulamalarda görünür. Son hata: " + (FocusService.lastError ?: "yok"))

        section("Gri görünüyor ya da açılmıyorsa")
        note("Android 13 ve sonrasında mağaza dışından kurulan uygulamalarda Erişilebilirlik ve Bildirim okuma kilitli gelir. Uygulama bilgisi › sağ üstte ⋮ › \"Kısıtlanmış ayarlara izin ver\", sonra tekrar dene.")
        action("Uygulama bilgisini aç  ›", 16f) { Perms.openAppInfo(this) }
        section("Gezinme tuşları")
        note("Tuşları kaldırmak için Android'in hareketle gezinmesini aç: Ayarlar › Sistem › Hareketler › Sistem gezinmesi (Xiaomi: Ekran › Tam ekran › Hareketler). Kenardan içe kaydır = geri · alttan yukarı = ana ekran · alttan yukarı kaydırıp bekle = son uygulamalar.")
        action("Android ayarlarını aç  ›", 16f) { safeStart(Intent(Settings.ACTION_SETTINGS)) }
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

    private fun featuresPage() {
        title("Özellikler")
        note("Mavi = açık. Bir özelliği kapatmak beklemeli onay ister (PIN açıksa PIN).")

        section("Namaz")
        guardedToggle("Namaz vakti modu", Db.featPrayer) { Db.featPrayer = it; FocusService.poke() }
        prayerMinEt = field("Ezandan sonra kaç dakika", Db.prayerMinutes.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Vakit girince sosyal medya, video ve oyunlar kapanır, bildirimler bekler. Hangi uygulamalar: Modlar › Namaz.")

        section("Bekleme ekranında zikir")
        guardedToggle("Açmadan önce zikir", Db.featZikr) { Db.featZikr = it }
        zikrEt = field("Zikir", Db.zikrText)
        zikrCountEt = field("Kaç kez", Db.zikrCount.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Bekletmeli bir uygulamayı açmadan önce bu zikri her dokunuşta bir sayarak tamamlarsın.")

        section("Görev kilidi")
        guardedToggle("Bugünün işleri bitmeden sosyal medya kapalı", Db.featTaskGate) { Db.featTaskGate = it; FocusService.poke() }
        note("Görevler sayfasında \"Bugün\" olarak işaretlediğin işler bitmeden sosyal medya, video, oyun ve bekletmeli uygulamalar açılmaz. Bugüne iş eklemediysen kilit devreye girmez.")

        section("İş ve ders oturumları")
        workCapEt = field("Günlük iş/ders hakkı (dk, 0 = kapalı)", Db.workCap.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Bekleme ekranında niyet olarak \"Dernek / okul işi\" ya da \"Ders / sohbet\" seçersen 30 dk, 1 sa ya da 2 sa açabilirsin. Bu süre sosyal medya/video hakkından düşmez, bu ayrı haktan düşer. Uygulamadan çıkıp 10 dk içinde dönersen oturum sürer. Haftalık muhasebede ayrıca görünür.")

        section("Ayarlarda bekleme")
        toggle("Kısıt gevşetirken geri sayım", Db.slowSettings) { Db.slowSettings = it }
        note("Kapalıyken (varsayılan) takvim, mod ve kategori ayarları beklemeden değişir. Açarsan engel kaldırma, hak artırma gibi işlemler 15–30 sn bekletir. PIN açıksa her durumda PIN sorulur.")

        section("Kullanım sırasında")
        guardedToggle("Canlı sayaç", Db.featCounter) { Db.featCounter = it; FocusService.poke() }
        note("Sosyal medya, video, oyun ve kısıtlı uygulamalarda sağ üstte geçen süre ve bugünkü toplam.")
        guardedToggle("Uygulamadan çıkınca oturum biter", Db.endOnLeave) { Db.endOnLeave = it }
        note("1 dakikadan uzun çıkarsan tekrar girerken bekleme ekranı yeniden gelir.")
        guardedToggle("Niyet sorusu", Db.featIntent) { Db.featIntent = it }
        note("Bekleme ekranında \"Ne için açıyorsun?\" sorulur, cevaplar muhasebede görünür.")
        remindEt = field("Uygulama içi hatırlatma (dk, 0 = kapalı)", Db.reminderEvery.toString(), InputType.TYPE_CLASS_NUMBER)

        section("Akıllı uyarılar")
        breakEt = field("Mola uyarısı: aralıksız ekran süresi (dk, 0 = kapalı)", Db.breakEvery.toString(), InputType.TYPE_CLASS_NUMBER)
        sessWarnEt = field("Kısıtsız uygulamada tek oturum uyarısı (dk, 0 = kapalı)", Db.appSessionWarn.toString(), InputType.TYPE_CLASS_NUMBER)
        dailyWarnEt = field("Kısıtsız uygulamada günlük toplam uyarısı (dk, 0 = kapalı)", Db.appDailyWarn.toString(), InputType.TYPE_CLASS_NUMBER)
        toggle("Bugün sayfasında öneriler", Db.featAdvice) { Db.featAdvice = it }
        note("Kural konmamış uygulamalar için: engellemez, yalnızca üstte birkaç saniyelik uyarı gösterir ve Bugün sayfasında tek dokunuşla sınır önerir. Telefon, harita, kamera, saat ve ayarlar hariç. Ekran 2 dk'dan uzun kapalı kalırsa mola sayılır.")
        if (Db.adviceIgnored.isNotEmpty()) action("Yoksayılan önerileri geri getir (${Db.adviceIgnored.size})", 15f, Look.gray) {
            Db.adviceIgnored = emptySet(); toast("Öneriler sıfırlandı")
        }

        section("Raporlar ve görevler")
        guardedToggle("Haftalık muhasebe", Db.featWeekly) { Db.featWeekly = it }
        note("Pazar 18:00'den sonra ana ekranda hatırlatılır.")
        toggle("Görevler sayfası", Db.featTasks) { Db.featTasks = it }
        toggle("Tamamlanan işler ertesi gün arşive", Db.autoArchive) { Db.autoArchive = it }
        note("Ana ekranda sağa kaydır: gruplar, işler, hatırlatıcılar.")
        toggle("Aramada tek sonuç kalınca otomatik aç", Db.autoOpen) { Db.autoOpen = it }

        section("Kilit yetkisi")
        pinSwitch = toggle("PIN ile koru", Db.pinOn) { on -> onPinToggle(on) }
        note("Açıkken kısıtları gevşeten her işlem bekleme yerine PIN ister. PIN'i güvendiğin birine koydur. Android ayarlarından servisi kapatmayı engelleyemez.")
        toggle("Ayarlara girmek de PIN istesin", Db.flag("settingsLock")) { v ->
            if (!v && Db.pinOn) slowConfirm("Ayar kilidi kapatılsın mı?", "") { Db.setFlag("settingsLock", false) }
            else Db.setFlag("settingsLock", v)
        }
        note("Yalnızca PIN açıkken geçerli. Bir kez açınca 10 dakika boyunca tekrar sormaz.")
    }

    // ================================================================ koç

    private fun kocPage() {
        title("Akıllı bildirimler")
        note("Telefon kullanımına bakıp yerinde ve az bildirim gönderir. Yapay zekâ değil, telefonda çalışan kurallardır; hiçbir veri dışarı gitmez.")
        toggle("Akıllı bildirimler açık", Koc.enabled) { Db.setFlag("koc", it) }
        if (!Reminders.canNotify(this)) {
            action("Bildirim gönderme izni kapalı — aç  ›", 17f, Look.accent) {
                if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9)
                else startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
            }
            note("Bu izin olmadan akıllı bildirimler, ezan ve görev hatırlatmaları gelmez. Uygulama içindeki kısa uyarılar (sayacın altındaki yazılar) yine çalışır.")
        } else note("Bildirim gönderme izni açık ✓")
        action("Günde en çok: ${Koc.maxPerDay} bildirim  ›") {
            val opts = listOf(2, 3, 5, 8)
            choose("Günde en çok", opts.map { "$it bildirim" }) { Db.setFlagInt("kocMax", opts[it]); recreate() }
        }
        section("Ne zaman konuşur")
        note("• Son bir saatte dikkat dağıtan uygulamalara 8 kez ya da daha çok girdiysen\n• Bir kategoride günlük hakkının %80'ine geldiysen (hak yoksa 90 dk)\n• Gece 23:30'dan sonra sosyal medya, video ya da oyundaysan\n• Gün içinde 50'den çok kilit açtıysan\n• Sabah bir kez (günün tavsiyesi / niyet) ve akşam bir kez (gün özeti)\n• Dava Yolum açıksa: vakit girmeden 10 dk önce dikkat dağıtıcıdaysan, vakit girdikten 40 dk sonra namaz işaretlenmediyse \"Kıldın mı?\" (Kıldım düğmesiyle)")
        section("Ne zaman susar")
        note("• Ekran kapalıyken\n• Sessizlik ve Sohbet sırasında\n• İki bildirim arasında 30 dakikadan az varsa (namaz soruları hariç)\n• Günlük sınıra ulaşınca\n• Bildirimdeki \"Bugün sus\" düğmesine basınca")
        section("Ses")
        note(if (Db.featYol) "Dava Yolum açık: hatırlatmalar ayet, hadis ve On Tavsiye eksenli." else "Dava Yolum kapalı: sade, dijital denge dili. Dava Yolum'u açınca ses değişir.")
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
                append("Dava Yolum düşük hedeflerle açık.")
            })
        }
        section("Sorumlu")
        note("Uyguladıktan sonra sorumlu (veli, ağabey, hoca) bir PIN belirler. PIN olmadan kısıtlar gevşetilemez, istenirse ayarlara da girilemez. PIN'i gence verme.")
        action(if (Db.pinOn) "PIN belirlendi ✓" else "Sorumlu PIN'i belirle  ›", 18f, if (Db.pinOn) Look.accent else Look.fg) {
            if (Db.pinOn) { toast("PIN zaten açık. Değiştirmek için Özellikler › Kilit yetkisi."); return@action }
            askPin("Sorumlu PIN'i (en az 4 hane)") { p1 ->
                if (p1.length < 4) { toast("En az 4 hane"); return@askPin }
                askPin("PIN'i tekrar gir") { p2 ->
                    if (p1 != p2) { toast("PIN'ler eşleşmedi"); return@askPin }
                    Db.setPin(p1); Db.setFlag("settingsLock", true)
                    unlockedAt = System.currentTimeMillis()
                    toast("PIN ve ayar kilidi açık"); recreate()
                }
            }
        }
        note("Uyarı: Android, uygulamanın kaldırılmasını ya da erişilebilirlik servisinin kapatılmasını tam olarak engellemeye izin vermez. Bu ayarlar kararlı bir genci destekler; kandırmaya kararlı birini durduramaz. Asıl koruma güven ve konuşmadır.")
    }

    private fun applyPreset(p: Preset) {
        slowConfirm(p.name, "Kategori kuralları, uyku ve okul saatleri, görev kilidi ve Dava Yolum ayarları bu profile göre değişecek. Mevcut takvim silinip yerine bu profilin takvimi konacak.", 5, quick = false) {
            Db.setCatRule(Auto.SOCIAL, 1); Db.setCatLimit(Auto.SOCIAL, p.social); Db.setCatWait(Auto.SOCIAL, 30)
            Db.setCatRule(Auto.VIDEO, 1); Db.setCatLimit(Auto.VIDEO, p.video); Db.setCatWait(Auto.VIDEO, 30)
            Db.setCatRule(Auto.GAME, 1); Db.setCatLimit(Auto.GAME, p.game); Db.setCatWait(Auto.GAME, 30)
            Db.workCap = p.work
            Db.featTaskGate = p.taskGate
            Db.featZikr = true; Db.featIntent = true; Db.featPrayer = true; Db.featWeekly = true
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
            askPin("Yeni PIN (en az 4 hane)") { p1 ->
                if (p1.length < 4) { toast("En az 4 hane"); return@askPin }
                askPin("PIN'i tekrar gir") { p2 ->
                    if (p1 != p2) { toast("PIN'ler eşleşmedi"); return@askPin }
                    Db.setPin(p1); setSwitch(true); toast("Kilit yetkisi açık")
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
    private val ruleNames = listOf("Serbest", "Bekletmeli", "Engelli")

    private fun catsPage() {
        title("Kategoriler")
        note("Modlardan bağımsız, her zaman geçerli temel kurallar. Modlar (Odak, Namaz, Uyku…) bunların üstüne ek kısıt koyar. Bir uygulamanın kategorisini değiştirmek için uygulama listesinde ona uzun bas.")
        for (k in Auto.CATS) {
            section(Auto.kindName(k))
            val apps = Apps.cache.filter { !it.work && Auto.kindOf(it.pkg) == k }.distinctBy { it.pkg }
            note(if (apps.isEmpty()) "Bu kategoride uygulama yok." else apps.take(8).joinToString(", ") { it.label } + if (apps.size > 8) " +${apps.size - 8}" else "")
            lateinit var ruleTv: TextView
            ruleTv = action("Kural: ${ruleNames[Db.catRule(k)]}  ›") {
                choose("${Auto.kindName(k)} kuralı", listOf(
                    "Serbest — bekleme yok (modlar yine geçerli)",
                    "Bekletmeli — bekleme ekranı, zikir, niyet",
                    "Engelli — hiç açılmaz"
                )) { w ->
                    val doIt = { Db.setCatRule(k, w); ruleTv.text = "Kural: ${ruleNames[w]}  ›"; FocusService.poke() }
                    if (w < Db.catRule(k)) slowConfirm("${Auto.kindName(k)} gevşetilsin mi?", "Daha serbest bir kurala geçiyorsun.", quick = true) { doIt() }
                    else doIt()
                }
            }
            catLimitEts[k] = field("Günlük hak (dk, 0 = sınırsız)", Db.catLimit(k).toString(), InputType.TYPE_CLASS_NUMBER)
            catWaitEts[k] = field("Bekleme süresi (sn) — her açılışta +5 sn", Db.catWait(k).toString(), InputType.TYPE_CLASS_NUMBER)
        }
        section("Genel hedef")
        goalEt = field("Hiçbir kategoride hak yoksa seri için günlük hedef (dk)", Db.dailyGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        note("Seri: her kategori kendi günlük hakkı içinde kaldığında o gün seriye eklenir.")
    }

    private fun saveCats() {
        var reverted = false
        for (k in Auto.CATS) {
            catLimitEts[k]?.let { et ->
                val n = et.text.toString().toIntOrNull() ?: 0
                val old = Db.catLimit(k)
                val looser = (old > 0 && n == 0) || (old > 0 && n > old)
                if (looser && Db.pinOn) { et.setText(old.toString()); reverted = true } else Db.setCatLimit(k, n)
            }
            catWaitEts[k]?.let { et ->
                val n = et.text.toString().toIntOrNull() ?: 15
                if (n < Db.catWait(k) && Db.pinOn) { et.setText(Db.catWait(k).toString()); reverted = true } else Db.setCatWait(k, n)
            }
        }
        if (reverted) toast("PIN açıkken hak artırılamaz, bekleme kısaltılamaz")
    }

    // ================================================================ bildirimler

    private fun notifPage() {
        title("Bildirimler")
        action("Bildirim kuralları  ›") { startActivity(Intent(this, NotifRulesActivity::class.java)) }
        note("Uygulama başına: Öncelikli (hiç bekletilmez), Normal (moda göre), Her zaman beklet.")
        action("Bekleyen ve paneldeki bildirimler  ›") { startActivity(Intent(this, NotificationsActivity::class.java)) }
        note("Ana ekranda sola kaydırınca Bugün sayfasında da görünür.")
        note("Varsayılan telefon ve SMS uygulamasının bildirimleri hiçbir zaman bekletilmez. Bir modda bildirimlerin bekletilmesi: Modlar › mod › \"Bildirimleri beklet\".")
    }

    // ================================================================ kısıtlar

    private fun limitsPage() {
        title("Modlar ve kısıtlar")
        action("Modlar  ›") { startActivity(Intent(this, ModesActivity::class.java)) }
        note("Her modda hangi uygulamalar engelli ya da bekletmeli.")
        action("Haftalık takvim  ›") { startActivity(Intent(this, ScheduleActivity::class.java)) }
        note("Hangi gün ve saatte hangi mod.")
        action("Dikkat dağıtıcıları modlara yeniden ekle") {
            slowConfirm("Otomatik yerleştirme", "Sosyal medya, video ve oyun uygulamaları varsayılan modlara yeniden eklenecek. Modlardan elle çıkardıkların da geri gelir.", 5) {
                val n = Auto.reapplyAll(Apps.cache.ifEmpty { Apps.load(this) })
                FocusService.poke()
                toast("$n uygulama modlara eklendi")
            }
        }
        note("Yeni kurulan sosyal medya, video ve oyunlar zaten otomatik eklenir. WhatsApp, Telegram gibi iletişim uygulamalarına dokunulmaz.")
        waitEt = field("Bekleme süresi (sn) — gün içinde her açılışta +5 sn", Db.waitSeconds.toString(), InputType.TYPE_CLASS_NUMBER)
        action("Kullanım istatistiği  ›") { startActivity(Intent(this, UsageActivity::class.java)) }
        action("Haftalık muhasebe  ›") { startActivity(Intent(this, WeekActivity::class.java)) }
    }

    // ================================================================ görünüm

    private fun lookPage() {
        title("Görünüm")
        toggle("Titreşim (seçim, sayaç, zikir)", Db.haptic) { Db.haptic = it }
        val hm = arrayOf("Sistem dokunma", "Titreşim motoru", "Titreşim motoru (güçlü kanal)")
        action("Titreşim yolu: ${hm[Db.flagInt("hapticMode").coerceIn(0, 2)]}  ›") {
            val v = if (android.os.Build.VERSION.SDK_INT >= 31)
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator)
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(4)) }
            box.addView(label("Her birine bas; hangisinde telefon titredi ise onu seç.\nTitreşim motoru: ${if (v.hasVibrator()) "var" else "bulunamadı"}", 14f, Look.gray))
            val dlg = android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Titreşimi dene").setView(box)
                .setNegativeButton("Kapat", null).create()
            hm.forEachIndexed { i, n ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
                row.addView(label("${i + 1}. $n", 16f), LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(label("Dene", 15f, Look.accent).apply { setPadding(dp(14), dp(6), dp(14), dp(6)); setOnClickListener { buzz(true, i) } })
                row.addView(label("Seç", 15f).apply {
                    setPadding(dp(14), dp(6), 0, dp(6))
                    setOnClickListener { Db.setFlagInt("hapticMode", i); Db.haptic = true; dlg.dismiss(); recreate() }
                })
                box.addView(row)
            }
            dlg.show()
        }
        note("Bazı telefonlar (özellikle Xiaomi) uygulama titreşimlerini sistemin \"dokunma geri bildirimi\" ayarına bağlar. Hiçbiri titremiyorsa: Ayarlar › Ses ve titreşim › Dokunma geri bildirimi / Titreşim'in açık olduğuna bak.")
        action("Titreşim gücü: ${arrayOf("Orta", "Hafif", "Güçlü")[Db.flagInt("hapticLevel").coerceIn(0, 2)]}  ›") {
            choose("Titreşim gücü", listOf("Orta", "Hafif", "Güçlü")) { Db.setFlagInt("hapticLevel", it); buzz(true); recreate() }
        }
        action("Tema: ${Look.THEMES[Db.theme]}  ›") {
            choose("Tema", Look.THEMES.toList()) { Db.theme = it; Db.favStyleRaw = -1; recreate() }
        }
        action("Favoriler: ${Look.FAV_STYLES[Look.favStyle]}  ›") {
            choose("Ana ekranda favoriler", Look.FAV_STYLES.toList()) { Db.favStyleRaw = it; recreate() }
        }
        action("Aşağı kaydırınca: ${if (Db.swipeDown == 1) "Arama" else "Bildirim paneli"}  ›") {
            choose("Ana ekranda aşağı kaydırınca", listOf("Bildirim paneli", "Arama (Google)")) { Db.swipeDown = it; recreate() }
        }
        action("Yazı tipi: ${Look.FONTS[Db.font].first}  ›") {
            choose("Yazı tipi", Look.FONTS.map { it.first }) { Db.font = it; recreate() }
        }
        action("Yazı boyutu: ${Look.SIZES[Db.textSize]}  ›") {
            choose("Yazı boyutu", Look.SIZES.toList()) { Db.textSize = it; recreate() }
        }
        section("Gri ton")
        guardedToggle("Ekran her zaman gri ton", Db.grayAlways) {
            Db.grayAlways = it
            if (!SystemCtl.canGray(this)) toast("Gri ton izni yok: Kurulum › Gri ton")
            FocusService.poke()
        }
        note("Uygulamaya özel gri ton: uygulama listesinde uzun bas. Modlarda gri ton: Modlar › mod.")
        section("Gizli uygulamalar (dokun: geri getir)")
        hiddenBox = box()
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

    private fun prayerPage() {
        title("Namaz vakti")
        latEt = field("Enlem (ör. 41.0082)", fmt(Db.lat), DECIMAL)
        lonEt = field("Boylam (ör. 28.9784)", fmt(Db.lon), DECIMAL)
        action("Konumumu al") { fetchLocation() }
        offEt = field("Temkin dk: İmsak,Güneş,Öğle,İkindi,Akşam,Yatsı", Db.offsetsText)
        note("Varsayılan ${Db.DEFAULT_OFFSETS}. Birkaç gün Diyanet takvimiyle karşılaştır; fark varsa buradan düzelt.")
        previewTv = label("", 14f, Look.gray).apply { setPadding(0, dp(8), 0, 0) }
        col.addView(previewTv)
        action("Bugünkü vakitleri hesapla") { save(); updatePreview() }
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
        if (requestCode == 7 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) fetchLocation()
        if (requestCode == 9) { if (page == "koc") recreate() else renderSetup() }
    }

    // ================================================================ sözler

    private fun contentPage() {
        title("Sözler")
        note("Ana ekrandaki kart her gün bir söz gösterir; dokununca sonrakine geçer. Liste boşsa varsayılan seçki (ayetler, hadisler, büyüklerin sözleri ve telefonun bir araç olduğunu hatırlatan sözler) kullanılır. Kendi listeni yazarsan her sözü bir boş satırla ayır, kaynağı \"— \" ile son satıra yaz.")
        contentEt = EditText(this).apply {
            hint = "Boş = varsayılan liste"
            setHintTextColor(Look.dim)
            setTextColor(Look.fg)
            textSize = 14f
            minLines = 6
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(Db.customContent)
        }
        col.addView(contentEt)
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
        note("• Erişilebilirlik: yalnızca önde hangi uygulamanın olduğunu öğrenir; engelleme, bekleme ekranı, sayaç ve kilitleme için. Ekran içeriğini, yazdıklarını ve şifreleri okumaz.")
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
        title("Dava Yolum")
        note("Hasan el-Bennâ'nın On Tavsiyesi etrafında günlük takip. Ana ekranın en solundaki sayfa. Her parça ayrı açılıp kapanır; veriler yalnızca bu telefonda kalır.")
        toggle("Dava Yolum modu", Db.featYol) { Db.featYol = it; Yol.scheduleEzan(this) }

        section("Parçalar")
        for ((k, t, sub) in Yol.PILLARS) {
            toggle(t, Yol.on(k)) { Yol.setFlag(k, it) }
            note(sub)
        }

        section("Hedefler")
        note("Küçük başla; az ama devamlı olan amel daha sevimlidir. Hedefi tutturduğun günler seriye sayılır.")
        yolNums["kuranGoal"] = field("Kur'an: günlük sayfa", Yol.kuranGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolNums["kitapGoal"] = field("Kitap: günlük sayfa", Yol.kitapGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolNums["sporGoal"] = field("Spor: haftada kaç gün", Yol.sporGoal.toString(), InputType.TYPE_CLASS_NUMBER)
        yolZikrEt = field("Zikirler (her satır: isim = hedef, en çok 5)", Yol.text("zikir", Yol.zikirItems().joinToString("\n") { "${it.first} = ${it.second}" })).apply {
            isSingleLine = false; minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        note("Bekleme ekranındaki zikir (${Db.zikrText}) bu listede aynı adla varsa sayısı buraya da eklenir.")

        section("Gün sonu muhasebesi soruları")
        note("Hangileri sorulsun? Az ama samimi sorulan soru, çok ama geçiştirilen sorudan iyidir.")
        Yol.QUESTIONS.forEachIndexed { i, q -> toggle("${i + 1}. $q", Yol.flag("q$i", true)) { Yol.setFlag("q$i", it) } }

        section("Hatırlatmalar")
        toggle("Ezan vaktinde \"Namaza kalk\" bildirimi", Yol.flag("ezan", true)) { Yol.setFlag("ezan", it); Yol.scheduleEzan(this) }
        note("Tavsiye 1. Namaz vakti ayarlarındaki konum ve temkin kullanılır.")
        toggle("Bekleme ekranında ilgili tavsiye", Yol.flag("gateBenna", true)) { Yol.setFlag("gateBenna", it) }
        note("Sosyal medyada tartışma ve gıybet, videoda gülme ve şaka, oyunda vakit tavsiyesi gösterilir. \"Boş vakit\" seçilince önce Kur'an/zikir önerilir.")
    }

    private var backupInfo: TextView? = null

    private fun backupPage() {
        title("Yedekleme")
        note("Ayarlar, modlar, görevler, panolar (resimleriyle), Dava Yolum kayıtları ve muhasebeler tek bir .zip dosyasına yazılır. Yedekler telefondaki İndirilenler › ${Backup.FOLDER} klasöründe durur; uygulama silinse de kalır. Telefon değiştirirken bu dosyayı yeni telefona taşıman yeterli.")
        backupInfo = note(Backup.lastText())
        toggle("Her gün otomatik yedekle", Db.autoBackup) { Db.autoBackup = it }
        note("Günde bir kez, ana ekran açıldığında arka planda. Son 7 yedek tutulur.")
        section("Elle")
        action("Şimdi yedekle  ›") {
            Thread {
                val n = Backup.toDownloads(applicationContext)
                runOnUiThread {
                    backupInfo?.text = Backup.lastText()
                    if (n != null) toast("İndirilenler/${Backup.FOLDER}/$n") else saveAs()
                }
            }.start()
        }
        action("Başka bir yere kaydet (Drive, USB…)  ›") { saveAs() }
        action("Yedekten geri yükle  ›") {
            @Suppress("DEPRECATION")
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_RESTORE)
        }
        note("Geri yükleme şimdiki bütün verilerin yerine yedektekileri koyar ve uygulamayı yeniden başlatır.")
    }

    private fun saveAs() {
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, Backup.fileName()), REQ_SAVE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_SAVE -> Thread {
                val ok = runCatching { contentResolver.openOutputStream(uri)?.use { Backup.write(applicationContext, it) } != null }.getOrDefault(false)
                if (ok) Db.lastBackup = System.currentTimeMillis()
                runOnUiThread { backupInfo?.text = Backup.lastText(); toast(if (ok) "Yedek kaydedildi" else "Kaydedilemedi") }
            }.start()
            REQ_RESTORE -> slowConfirm("Geri yüklensin mi?", "Şimdiki veriler silinip yedektekiler yüklenecek. Uygulama yeniden başlayacak.", 5, quick = true) {
                Thread {
                    val ok = runCatching { contentResolver.openInputStream(uri)?.use { Backup.restore(applicationContext, it) } ?: false }.getOrDefault(false)
                    runOnUiThread {
                        if (!ok) { toast("Bu dosya geçerli bir Sadece Telefon yedeği değil"); return@runOnUiThread }
                        toast("Geri yüklendi, yeniden başlıyor…")
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        handler.postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 600)
                    }
                }.start()
            }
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
            if (n > Db.workCap && Db.pinOn) et.setText(Db.workCap.toString()) else Db.workCap = n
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
        private var unlockedAt = 0L
        const val PAGE = "page"
        private const val REQ_SAVE = 51
        private const val REQ_RESTORE = 52
        private const val WRAP = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        const val DECIMAL = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    }
}
