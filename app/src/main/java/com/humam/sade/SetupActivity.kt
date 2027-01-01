package com.humam.sade

import android.app.Activity
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Adım adım kurulum: her ekranda tek izin, sade dil, ne yapılacağı madde madde.
 * İzin verilince ekran kendiliğinden ✓ olur ve sonraki adıma geçer; ayarlardan geri dönmeyi
 * unutan kullanıcı için servisler bağlanınca bu ekran öne getirilir.
 */
class SetupActivity : BaseActivity() {

    private class Step(
        val id: String,
        val title: String,
        val why: String,
        val todo: List<String>,
        val button: String,
        val done: (Context) -> Boolean?,          // null: telefon söyleyemiyor (kullanıcı "Yaptım" der)
        val open: (Activity) -> Unit,
        val extra: ((SetupActivity) -> Unit)? = null
    )

    private lateinit var body: LinearLayout
    private lateinit var progress: LinearLayout
    private lateinit var stepTv: TextView
    private lateinit var mainBtn: TextView
    private lateinit var skipBtn: TextView
    private var steps = listOf<Step>()
    private val LATER = setOf("recents", "loc", "plan", "yol", "amac", "bildirim", "yedek", "notif")
    private var idx = 0
    private var advancing = false
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val M = ViewGroup.LayoutParams.MATCH_PARENT

    companion object {
        /** Yalnız bir adım (ilk haftanın önerisi): bitince kapanır, kurulumun kaldığı yere dokunmaz */
        const val ONE = "one"
        /** Telefonun sonradan kapattığı izinler: yalnız bunlar açılır, kurulum baştan başlamaz */
        const val IDS = "ids"
        /** Haftalık öneriden ya da Ayarlar'dan: bir izin kapanmadı, yeni bir şey açılıyor */
        const val YENI = "yeni"

        /** Kurulum sürüyor: servis bağlanınca bu ekran öne getirilir */
        var active = false
        /** ekranda mı (ana ekran kurulumu öne getirirken bakar) */
        var visible = false

        /** Kurulum bitmedi ve kapatılmadı: ana ekran her açılışta kurulumu (kaldığı yerden, kendi görevinde) öne getirir */
        fun resume(ctx: Context) {
            if (!Db.flag("setupRunning") || visible) return
            runCatching { ctx.startActivity(Intent(ctx, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        fun bringBack(ctx: Context) {
            if (!active) return
            runCatching {
                ctx.startActivity(Intent(ctx, SetupActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
        }

        /** Zorunlu izinlerden eksik var mı */
        fun needed(ctx: Context): Boolean =
            (Koruma.ev && !Perms.isDefaultHome(ctx)) || (Koruma.acik && (FocusService.instance == null || !Usage.granted(ctx) || !NotifService.granted(ctx)))

        /** Mağaza dışından kurulan uygulamada Erişilebilirlik kilitli mi (Android 13+) */
        fun restricted(ctx: Context): Boolean = restrictedState(ctx) == true

        /** true kilitli · false açık · null telefon söylemiyor */
        fun restrictedState(ctx: Context): Boolean? {
            if (Build.VERSION.SDK_INT < 33) return false
            return runCatching {
                val ao = ctx.getSystemService(AppOpsManager::class.java)
                val m = ao.unsafeCheckOpNoThrow("android:access_restricted_settings", ctx.applicationInfo.uid, ctx.packageName)
                m != AppOpsManager.MODE_ALLOWED
            }.getOrNull()
        }

        /** Play Store dışından mı kuruldu */
        fun sideloaded(ctx: Context): Boolean = runCatching {
            val src = if (Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
                      else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
            src != "com.android.vending"
        }.getOrDefault(true)
    }

    private val ids by lazy { intent.getStringArrayExtra(IDS)?.toList() }
    private val one by lazy { intent.getStringExtra(ONE) ?: ids?.firstOrNull() }

    /** Kısa kurulum: yalnız çalışmak için gerekenler; gerisi ilk hafta günde bir (IlkHafta) */
    private fun startShort() {
        Db.setFlag("onb4", true)
        Koc.preset(1)
        for (p in listOf(MainActivity.P_OKU, MainActivity.P_KART, MainActivity.P_PANO, MainActivity.P_KURAN)) Pages.setHidden(p, true)
    }

    private val KORUMA_ADIM = setOf("dene", "restrict", "a11y", "usage", "notif", "battery", "xiaomi", "recents", "plan")
    /** Seçilen kullanıma göre: korumayı istemeyene izinler, sade ekranı istemeyene ana ekran sorulmaz */
    private fun adimlar(): List<Step> = buildSteps().let { l ->
        if (one != null) return l.filter { it.id in (ids ?: listOf(one)) }
        l.filter { (Koruma.acik || (it.id !in KORUMA_ADIM && !it.id.startsWith("elle_"))) && (Koruma.ev || it.id !in setOf("home", "evgor", "favs") || one != null) && !(Db.flag("onb4") && it.id in LATER) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // yeni kurulum: kurulumdan sonra tanıtım › akıllı planlama › Ahiret Yolum › bildirimler sırayla gelir
        if (!Db.flag("setupDone")) {
            Db.setFlag("onb2", true)
            // yeni sıra: konum, ana ekran, plan, Ahiret Yolum ve bildirimler kurulumun içinde; kurulum bitene kadar ana ekran buraya döndürür
            if (!Db.flag("setupRunning") && Db.flagStr("setupStep").isEmpty()) { if (!Db.flag("onb3")) startShort(); Db.setFlag("onb3", true) }
            Db.setFlag("setupRunning", true)
        }
        steps = adimlar()
        if (one != null && steps.isEmpty()) { finish(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(14), dp(24), dp(16)) }
        progress = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(progress, LinearLayout.LayoutParams(M, dp(3)))
        stepTv = label("", 12f, Look.gray).apply { letterSpacing = 0.12f; setPadding(0, dp(10), 0, 0) }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(stepTv, LinearLayout.LayoutParams(0, W, 1f))
            // kurulumu bilerek kapatmak (kapatılmadıkça ana ekran her açılışta buraya döndürür)
            if (one != null || Db.flag("setupRunning")) addView(label("Kapat ✕", 13f, Look.gray).apply { setPadding(dp(12), dp(10), 0, 0); setOnClickListener { buzz(); if (one != null) finish() else askClose() } })
        })
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(18), 0, dp(24)) }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(M, 0, 1f))
        mainBtn = button("", true) {}
        root.addView(mainBtn, LinearLayout.LayoutParams(M, dp(58)))
        skipBtn = label("", 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(4)) }
        root.addView(skipBtn, LinearLayout.LayoutParams(M, W))
        setContentView(root)
        // ilk eksik adımdan başla
        // ilk eksik adımdan başla (kurulum daha önce bitirildiyse doğrudan eksik izne gider)
        val saved = Db.flagStr("setupStep")
        idx = if (one != null) 0 else intent.getIntExtra("start", -1).takeIf { it >= 0 }
            ?: (if (Db.flag("setupRunning") && saved.isNotEmpty()) (if (saved == "finish") steps.size else steps.indexOfFirst { it.id == saved }.takeIf { it >= 0 }) else null)
            ?: if (Db.flag("setupDone")) steps.indexOfFirst { it.done(this) == false }.coerceAtLeast(0) else 0
        render()
    }

    override fun onResume() {
        super.onResume()
        active = true; visible = true
        if (::body.isInitialized) checkAndAdvance()
    }

    // Kullanım erişimi bağlanınca haber veren bir servis yok: ayarlardayken saniyede bir bak
    private var polls = 0
    private val poll = object : Runnable {
        override fun run() {
            if (isFinishing || idx >= steps.size || steps[idx].id != "usage") return
            if (Usage.granted(this@SetupActivity)) { bringBack(this@SetupActivity); return }
            if (++polls < 180) body.postDelayed(this, 1000)
        }
    }

    override fun onPause() {
        super.onPause()
        visible = false
        if (::body.isInitialized && idx < steps.size && steps[idx].id == "usage") { polls = 0; body.removeCallbacks(poll); body.postDelayed(poll, 1000) }
    }

    override fun onDestroy() {
        if (isFinishing) active = false
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK && resultCode == RESULT_OK) data?.data?.let { restoreBackup(it) }
    }
    private val REQ_PICK = 61

    override fun onBack() { if (one != null) finish() else if (idx > 0) { idx--; render() } else if (Db.flag("setupRunning")) askClose() else finish() }

    private fun askClose() {
        Pencere(this)
            .setTitle("Kurulum kapansın mı?")
            .setMessage("Kaldığın yer saklanır. Devam etmek için: Ayarlar › Kurulum ve izinler.")
            .setNegativeButton("Devam et", null)
            .setPositiveButton("Kapat") { _, _ -> Db.setFlag("setupRunning", false); finish() }
            .show()
    }

    // ================================================================ adımlar

    private fun buildSteps(): List<Step> {
        val xi = Perms.isXiaomi()
        val samsung = Build.MANUFACTURER.lowercase().contains("samsung")
        val list = mutableListOf<Step>()
        val ilk = !Db.flag("setupDone") || Db.flag("setupRunning")      // son sayfadan geri dönülünce de ilk iki adım yerinde durur
        // ilk kurulum: önce hoş geldin ve görünüm seçimi (sonra Ayarlar › Görünüm'den değişir)
        if (ilk) list += Step("theme", "Hoş geldin",
            "Telefonunu bırakmana yardım eder. Ücretsiz, reklamsız, internetsiz.",
            listOf(), "Bismillah, devam", { null }, { },
            extra = { s -> s.themeChooser() })
        if (ilk) list += Step("kapi", "Nasıl kullanmak istersin?",
            "Sonra Ayarlar'dan değiştirebilirsin.", listOf(), "Devam", { null }, { }, extra = { s -> s.kapiChooser() })
        // ana ekranı seçen, temadan sonra görünüşünü ve uygulamalarını da seçer: ilk gün karışık bir ekranla karşılaşmasın
        if (ilk) list += Step("evgor", "Ekranın nasıl görünsün?",
            "Dokun, örnek değişsin. Sonra Ayarlar'dan da değişir.", listOf(), "Devam", { null }, { }, extra = { s -> s.evgorChooser() })
        if (ilk) list += Step("favs", "Hangi uygulamalar ana ekranda dursun?",
            "Her gün lazım olan 4-6 tanesini seç. Gerisi silinmez; yukarı çekince hepsi gelir.", listOf(), "Devam", { null }, { }, extra = { s -> s.favsChooser() })
        list += Step("dene", "Önce bir dene",
            "Oyalayan bir uygulamayı açınca karşına bir bekleme ekranı gelir. Ne olduğunu şimdi gör; izin gerekmez.",
            listOf(), "Dene", { Db.flag("denendi") }, { a -> DeneActivity.open(a) })
        list += Step("home", "Ana ekranın olsun",
            "Telefonu açınca ilk Sadece Telefon karşılasın. İstediğin zaman eski ana ekranına dönebilirsin.",
            listOf("Aşağıdaki düğmeye bas.", "Çıkan listede \"Sadece Telefon\"u seç.", if (samsung || xi) "\"Varsayılan olarak ayarla\" ya da \"Her zaman\"a bas." else "\"Varsayılan olarak ayarla\"ya bas."),
            "Ana ekran yap", { Perms.isDefaultHome(it) }, { a -> Perms.items(a).first { it.id == "home" }.open(a) })
        // Android 13+: mağaza dışı kurulumda Erişilebilirlik ve Bildirim okuma kilitli gelir; önce bu kilit açılır
        if (Build.VERSION.SDK_INT >= 33 && sideloaded(this)) list += Step("restrict", "Önce kilidi aç",
            "Android, Play Store dışından kurulan uygulamalarda bazı izinleri kilitli getirir. Bu kilit bir kez açılır; sonraki adımlar normal çalışır.",
            listOfNotNull(
                "\"1. Dene\"ye bas; açılan sayfada \"Sadece Telefon · Odak\" anahtarına dokun.",
                "\"Kısıtlanmış ayar\" uyarısı çıkacak: \"Tamam\" de ve buraya dön.",
                "\"2. Kilidi aç\"a bas; açılan uygulama bilgisinde sağ üstteki ⋮ (üç nokta) › \"Kısıtlanmış ayarlara izin ver\".",
                if (xi) "Xiaomi'de ⋮ yoksa: aynı sayfada aşağı kaydır, \"Kısıtlanmış ayarlara izin ver\" satırını ara." else null,
                "Telefon şifreni gir, buraya dön."
            ),
            "2. Kilidi aç",
            { c -> if (FocusService.instance != null) true else restrictedState(c)?.not() },
            { a -> Perms.openAppInfo(a) },
            extra = { s -> s.tryButton() })
        list += Step("a11y", "Odak servisini aç",
            "Erişilebilirlik iznini (AccessibilityService) şunlar için kullanır: hangi uygulamanın açık olduğunu görüp bekleme ekranını, sayacı ve engelleri çalıştırmak; Instagram, YouTube gibi uygulamalarda kısa video (Reels, Shorts) bölümüne geçildiğini o bölümün ekrandaki iç adından anlayıp saymak. Bu olmadan kurallar işlemez.\n\n" +
                "Yazdıklarını, mesajlarını, şifrelerini okumaz, kaydetmez. Uygulamanın internet izni yoktur; hiçbir veri telefondan çıkmaz.",
            listOfNotNull(
                "Aşağıdaki düğmeye bas.",
                if (Build.VERSION.SDK_INT >= 33) "Açılan sayfada \"Sadece Telefon · Odak\" anahtarını aç." else
                    (if (samsung) "\"Yüklü uygulamalar\"a gir, \"Sadece Telefon · Odak\"ı seç, anahtarı aç." else "Listede \"Sadece Telefon · Odak\"ı bul, gir, anahtarı aç."),
                if (xi) "Xiaomi 10 saniyelik bir uyarı gösterir: süre bitince \"Tamam\"a bas." else null,
                "\"İzin ver\"e bas. Bu ekran kendiliğinden geri gelir."
            ),
            "Kabul ediyorum, aç", { FocusService.instance != null },
            { a -> Perms.openAccessibilityDirect(a) },
            extra = { s -> s.restrictedHelp() })
        list += Step("usage", "Kullanım süresini görsün",
            "Hangi uygulamada ne kadar kaldığını sayar: günlük haklar, raporlar ve Akıllı planlama bununla çalışır. Bilgiler telefonda kalır.",
            listOf("Aşağıdaki düğmeye bas.", "Listeden \"Sadece Telefon\"u bul ve dokun.", "\"Kullanım erişimine izin ver\" anahtarını aç.", "Bu ekran kendiliğinden geri gelir; gelmezse geri tuşuna bas."),
            "Kabul ediyorum, aç", { Usage.granted(it) },
            { a -> a.safeStart(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
        list += Step("notif", "Bildirimleri bekletebilsin",
            "Odak, namaz ve uyku saatlerinde bildirimleri sessizce bekletir; sonra Bugün sayfasında toplu gösterir. Öncelikli kişiler her zaman geçer.\n\nBildirim içerikleri kaydedilmez, hiçbir yere gönderilmez.",
            listOf("Aşağıdaki düğmeye bas.", "\"Sadece Telefon\" anahtarını aç.", "\"İzin ver\"e bas. Bu ekran kendiliğinden geri gelir."),
            "Kabul ediyorum, aç", { NotifService.granted(it) },
            { a -> Perms.openNotifAccess(a) },
            extra = { s -> s.restrictedHelp() })
        list += Step("battery", "Arka planda kapanmasın",
            "Telefon pil için uygulamaları kapatabilir; kapanırsa kurallar durur. Sadece Telefon çok az pil kullanır.",
            listOf("Aşağıdaki düğmeye bas.", "Çıkan pencerede \"İzin ver\"e bas."),
            "Kısıtlamayı kaldır", { Perms.ignoringBattery(it) }, { a -> Perms.items(a).first { it.id == "battery" }.open(a) })
        if (xi) list += Step("xiaomi", "Xiaomi ayarları",
            "Xiaomi, Android'in ayarlarından ayrı olarak uygulamaları kendisi kapatır. Üç kısa ayar; her birine dokun, açılan sayfada söyleneni yap, geri dön.",
            listOf("Otomatik başlatma: açılan listede aşağı kaydır, \"Sadece Telefon\"u bul, anahtarını aç.",
                "Pil tasarrufu: \"Kısıtlama yok\"u seç.",
                "Diğer izinler: yalnız \"Arka planda çalışırken yeni pencereler açın\" ve \"Kilit ekranında görüntüle\" › \"Her zaman izin ver\". \"Ana ekran kısayolları\" gerekmez."),
            "Hepsini yaptım", { null }, { },
            extra = { s -> s.xiaomiButtons() })
        // öteki üreticiler de kendi pil ayarıyla kapatır: aynı liste Ayarlar › Düzgün çalışmıyor mu?'da durur
        // tanınmayan markada pil izni yeterli sayılır; ayrıntısı Düzgün çalışmıyor mu?'da
        if (!xi) for (e in Sorun.elle().filter { it.id != "recents" && it.id != "pil_sinirsiz" }) list += Step("elle_" + e.id, e.ad,
            "Telefonunun kendi ayarı; açık olup olmadığını uygulama göremiyor. Yanlışsa kurallar arka planda durur.",
            listOf("Aşağıdaki düğmeye bas.", e.nasil, "Buraya dön, \"Yaptım\"a bas."), "Ayarı aç", { if (Sorun.yapti(e)) true else null }, { a -> e.ac(a) })
        list += Step("recents", "Son uygulamalarda kilitle",
            "Son uygulamalar ekranında \"Tümünü temizle\"ye basınca telefon Sadece Telefon'u da kapatıyor; ana ekran kapanıp yeniden açılıyor ve kurallar bir süre duruyor. Kartı kilitlersen temizlemede kapanmaz.",
            if (xi) listOf("Aşağıdaki düğmeye bas: \"Sadece Telefon · kilit\" kartı açılır.", "Son uygulamalar tuşuna bas (kare tuş ya da alttan yukarı kaydırıp bekle).",
                "\"Sadece Telefon\" kartını basılı tut (ya da aşağı çek) ve kilit simgesine dokun.", "Buraya dön, \"Yaptım\"a bas.")
            else listOf("Aşağıdaki düğmeye bas: \"Sadece Telefon · kilit\" kartı açılır.", "Son uygulamalar tuşuna bas.",
                "\"Sadece Telefon\" kartının simgesine ya da kartın kendisine basılı tut; \"Kilitle\" ya da \"Açık tut\" seçeneğini seç (telefonunda varsa).", "Buraya dön, \"Yaptım\"a bas."),
            "Kilit kartını aç", { if (Db.flag("recentLock")) true else null }, { a -> LockActivity.open(a) })
        if (Db.flag("onb3")) {
            list += Step("loc", "Namaz vakitleri",
                "Vakitler bulunduğun yere göre hesaplanır. Yaklaşık konumun bir kez alınır; başka hiçbir şey için kullanılmaz.",
                listOf("Aşağıdaki düğmeye bas.", "Konum izninde \"Uygulamayı kullanırken\" ya da \"Yalnız bu sefer\"i seç."),
                "Konumumu al", { Db.hasLocation }, { a -> (a as SetupActivity).getLocation() })
            if (!ilk) list += Step("favs", "Ana ekranda neler olsun?",
                "En çok lazım olanlar ana ekranda dursun; gerisi yukarı kaydırınca. Sonra da değiştirebilirsin (uygulamaya basılı tut).",
                listOf(), "Devam", { null }, { }, extra = { s -> s.favsChooser() })
            list += Step("plan", "Akıllı planlama",
                "Birkaç soruyla günün planlanır: uyku, iş ve serbest saatler. Plan olmadan uygulama sana göre çalışmaz.",
                listOf("\"Gerekli uygulamalar\" adımında işin için lazım olanları seç (WhatsApp, banka, harita…). Seçtiklerin beklemeye takılmaz."),
                "Planımı kur", { Smart.current != null }, { a -> a.startActivity(Intent(a, SmartActivity::class.java)) })
            list += Step("yol", "Ahiret Yolum açılsın mı?",
                "Namaz takibi, Kur'an, zikir, dua ve ezber; telefonu bıraktığın vakit yerine konacak şeyler. Açarsan kendi sayfasında birkaç soruyla sana göre kurulur, acele yok.",
                listOf(), "Açılsın", { if (Db.flag("yolAsked")) true else false },
                { a -> Db.featYol = true; Tips.enablePage(MainActivity.P_YOL); Db.setFlag("yolAsked", true); (a as SetupActivity).checkAndAdvance() })
            list += Step("amac", "Telefonun sana ne kazandırsın?",
                "Boş kalan vakitler nereye gitsin: seçtiklerin açılır, bekleme ekranında “Yerine” olarak önerilir. Sonra Ayarlar › Okuma ve öğrenme'den değişir.",
                listOf(), "Devam", { null }, { }, extra = { s -> s.amacChooser() })
            list += Step("bildirim", "Bildirimler",
                "Ne kadar hatırlatma gelsin, iş mesajların nasıl gelsin: tek sayfada.",
                listOf(), "Ayarla", { Db.flag("onbNotifDone") },
                { a -> a.startActivity(Intent(a, OnbActivity::class.java).putExtra(OnbActivity.PHASE, "notif")) })
        }
        if (Build.VERSION.SDK_INT >= 29 && !Db.flag("setupDone")) list += Step("yedek", "Yedek alınsın mı?",
            "Ayarların, kayıtların ve notların her gün telefonundaki İndirilenler klasörüne yedeklenir. Uygulama silinse de kalır. Eskiler birikmesin diye yenisi yazılınca en eskisi silinir.",
            listOf(), "Devam", { null }, { }, extra = { s -> s.yedekChooser() })
        // yeni kurulumda bildirim izni en sonda, bildirim tercihleriyle birlikte sorulur
        if (Build.VERSION.SDK_INT >= 33 && !Db.flag("onb3") && !(Db.flag("onb2") && !Db.flag("onbNotif"))) list += Step("post", "Hatırlatmalar gelebilsin",
            "Ezan, görev ve akıllı hatırlatmalar bildirim olarak gelsin.",
            listOf("Aşağıdaki düğmeye bas.", "\"İzin ver\"e bas."),
            "İzin ver", { Reminders.canNotify(it) },
            { a -> a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9) })
        return list
    }

    private fun yedekChooser(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0)
        val l = listOf("Her gün, son 3 yedek kalsın" to 3, "Her gün, yalnız sonuncusu kalsın" to 1, "Her gün, son 7 yedek kalsın" to 7, "Yedek alma" to 0)
        fun ciz() { removeAllViews(); val cur = if (!Db.autoBackup) 0 else Backup.kac
            for ((t, n) in l) addView(label((if (n == cur) "✓  " else "    ") + t, 16f).apply { setPadding(dp(14), dp(13), dp(14), dp(13)); background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (n == cur) Look.card else 0); setStroke(dp(1), if (n == cur) Look.accent else Look.dim) }
                setOnClickListener { buzz(); Db.autoBackup = n > 0; if (n > 0) Backup.kac = n; ciz() } }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) }) }
        ciz()
    }

    // ================================================================ çizim

    private fun render() {
        advancing = false
        if (one != null && idx >= steps.size) { finish(); return }
        body.removeAllViews()
        body.alpha = 0f
        progress.removeAllViews()
        val total = steps.size
        val pos = idx
        if (one == null) for (i in 0 until total) progress.addView(View(this).apply { setBackgroundColor(if (i <= pos) Look.accent else Look.dim) },
            LinearLayout.LayoutParams(0, M, 1f).apply { if (i < total - 1) rightMargin = dp(3) })

        if (idx >= steps.size) { Db.setFlagStr("setupStep", "finish"); finishPage(); return }
        val s = steps[idx]
        if (one == null) Db.setFlagStr("setupStep", s.id)
        val ok = s.done(this)
        val yeni = intent.getBooleanExtra(YENI, false)
        stepTv.text = if (one != null && ids == null) "BUGÜNÜN ADIMI" else "ADIM ${idx + 1} / ${steps.size}"
        if (s.id == "theme") body.addView(MetinView(this).apply {
            text = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيمِ"; textSize = 28f; setTextColor(Look.accent); gravity = Gravity.CENTER
            textDirection = View.TEXT_DIRECTION_RTL; setPadding(0, dp(6), 0, dp(14))
            runCatching { if (!Quran.ready) Thread { Quran.load(this@SetupActivity); runOnUiThread { Quran.font?.let { typeface = it } } }.start() else Quran.font?.let { typeface = it } }
        }, LinearLayout.LayoutParams(M, W))
        if (ids != null && !yeni) body.addView(label("Ayarların, planın ve kayıtların duruyor.", 14.5f, Look.accent).apply { setPadding(0, 0, 0, dp(10)) })
        h1(s.title)
        // açık rıza metinleri (erişilebilirlik, kullanım, bildirim okuma) tam görünür; diğerlerinde ilk cümle, gerisi "Devamı ›"
        if (s.id in setOf("a11y", "usage", "notif")) p(s.why)
        else body.addView(label("", 16f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(10), 0, 0); collapsible(s.why, 90) })
        space(18)
        if (ok == true) {
            body.addView(label("✓  Tamam", 22f, Look.accent).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        } else {
            // adımlar: kısa (1–2 madde) olanlar açık; uzunlar "Nasıl yapılır ›" altında
            if (s.todo.size <= 2 || s.id == "restrict") {
                if (s.todo.isNotEmpty()) label2("Ne yapacaksın")
                s.todo.forEachIndexed { i, t -> numbered("${i + 1}", t) }
            } else {
                val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
                body.addView(label("Nasıl yapılır  ›", 15f, Look.accent).apply {
                    setPadding(0, dp(4), 0, dp(4))
                    setOnClickListener { buzz(); holder.visibility = if (holder.visibility == View.GONE) View.VISIBLE else View.GONE }
                })
                body.addView(holder)
                val keep = body
                s.todo.forEachIndexed { i, t ->
                    val before = keep.childCount
                    numbered("${i + 1}", t)
                    // numbered body'ye ekler: holder'a taşı
                    val v = keep.getChildAt(before); keep.removeViewAt(before); holder.addView(v)
                }
            }
            s.extra?.invoke(this)
        }
        mainBtn.text = if (ok == true) "Devam" else s.button
        mainBtn.setOnClickListener {
            buzz()
            if (s.id == "amac") Db.setFlag("amacAsked", true)
            if (s.id == "favs") Db.setFlag("favsAsked", true)
            if (s.id == "kapi" && Koruma.kapali) Koruma.uyar(this, Koruma.KAPILAR[Koruma.secili()], { Koruma.sec(Koruma.KAPILAR[0]); next() }) { next() }
            else if (s.done(this) == true || s.done(this) == null && (s.id == "xiaomi" || s.id == "theme" || s.id == "kapi" || s.id == "favs" || s.id == "evgor" || s.id == "amac")) next()
            else { Db.setFlag("disclosed_${s.id}", true); s.open(this) }
        }
        skipBtn.text = when {
            s.id == "yol" && ok != true -> "Şimdilik kapalı kalsın"
            ok == true -> ""
            ok == null && s.id == "restrict" -> "Yaptım, devam"
            s.id == "theme" || s.id == "kapi" || s.id == "favs" || s.id == "amac" -> ""
            s.id.startsWith("elle_") && Db.flag("disclosed_${s.id}") -> "Yaptım"
            one != null -> if (ok == null) "Yaptım" else "Sonra"
            else -> "Bu adımı şimdilik atla"
        }
        skipBtn.setOnClickListener {
            if (s.id.startsWith("elle_") && Db.flag("disclosed_${s.id}")) Db.setFlag(s.id, true)
            if (s.id == "yol") { Db.featYol = false; Pages.setHidden(MainActivity.P_YOL, true); Db.setFlag("yolAsked", true) }
            next()
        }
        body.animate().alpha(1f).setDuration(200).start()
    }

    private fun next() {
        // seçilen kullanım adımları belirler
        if (steps.getOrNull(idx)?.id == "kapi") { steps = adimlar(); idx = steps.indexOfFirst { it.id == "kapi" } }
        idx++; render()
    }

    private fun kapiChooser() { val kutu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; body.addView(kutu)
        fun ciz() { kutu.removeAllViews(); val cur = Koruma.secili()
            Koruma.KAPILAR.forEachIndexed { i, k -> val on = i == cur; kutu.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14))
                background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(if (on) Look.card else 0); setStroke(dp(if (on) 2 else 1), if (on) Look.accent else Look.dim) }
                addView(label((if (on) "✓  " else "") + k.ad, 18f)); addView(label(k.alt, 14f, Look.gray).apply { setPadding(0, dp(4), 0, 0); setLineSpacing(0f, 1.2f) })
                isSelected = on; setOnClickListener { buzz(); Koruma.sec(k); ciz() } }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) }) } }
        ciz() }

    fun checkAndAdvance() {
        if (one != null && idx >= steps.size) { finish(); return }
        if (idx >= steps.size || advancing) { if (idx >= steps.size) render(); return }
        val s = steps[idx]
        if (s.done(this) == true) {
            advancing = true
            render()
            buzz()
            body.postDelayed({ if (!isFinishing && idx < steps.size && steps[idx] === s) next() }, 900)
        } else render()
    }

    private fun finishPage() {
        stepTv.text = "HAZIR"
        val missing = steps.filter { it.done(this) == false }
        h1(if (missing.isEmpty()) "Kurulum tamam." else "Neredeyse tamam.")
        if (missing.isNotEmpty()) {
            p("Atlanan adımlar: " + missing.joinToString(", ") { it.title.lowercase(java.util.Locale("tr")) } +
                ". Ana ekranda kırmızı satıra dokunarak ya da Ayarlar › Kurulum ve izinler'den tamamlayabilirsin." +
                if (Db.flag("onb4")) "\n\nGerisi acele değil: ilk hafta ana ekranda her gün bir küçük adım göreceksin." else "")
        } else if (Db.flag("onb4")) p("Telefonun artık seninle çalışıyor. Allah hayırlı ve kolay eylesin.\n\nGerisi acele değil: ilk hafta ana ekranda her gün bir küçük adım göreceksin.")
        else p(if (Db.flag("onb3")) "Telefonun artık seninle çalışıyor. Allah hayırlı ve kolay eylesin." else "Telefonun artık seninle çalışıyor. Şimdi birkaç soruyla sana özel planı kuralım: hangi saatte neyin kapalı olacağına birlikte karar verelim.")
        if (Koruma.acik) body.addView(label("Zorlanırsan silme: Ayarlar'dan mola ver. Planın durur, hakların 2 katına çıkar.", 15f, Look.accent).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(14), 0, 0) })
        Db.setFlag("setupDone", true); Db.setFlag("tourSeen", true)
        Db.setFlagStr("kapiSon", "${System.currentTimeMillis()}"); Koruma.kur(this)
        // ana ekranın sayfaları: kurulumda seçilir, sonra "+" ile değiştirilebilir
        space(16)
        val kisa = Db.flag("onb4")
        if (kisa) seedFavs()
        body.addView(label(if (kisa) "Başka ne olsun?" else "Hangi sayfalar olsun?", 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        body.addView(label(if (kisa) "Yana kaydırınca açılan sayfalar. Dokun: aç ya da kapat." else "Ana ekranın yanında kaydırarak açılır. Sonra da değiştirebilirsin.", 14f, Look.gray).apply { setPadding(0, dp(4), 0, dp(8)) })
        val newFlow = Db.flag("onb2") && !Db.flag("yolAsked") && !Db.flag("onb3")
        val flow3 = Db.flag("onb3")
        for ((k, t) in if (kisa) listOfNotNull(MainActivity.P_YOL to "Ahiret Yolum: namaz, Kur'an, günlük amel", MainActivity.P_KURAN to "Kur'an: mushaf ve meal", (MainActivity.P_PANO to "Pano: not ve çizim").takeIf { Koruma.kapali && !Koruma.ev }) else listOfNotNull((MainActivity.P_YOL to "Ahiret Yolum: namaz, Kur'an, günlük amel").takeIf { !newFlow && !flow3 }, MainActivity.P_KURAN to "Kur'an: mushaf ve meal",
                MainActivity.P_OKU to "Okuma: PDF ve EPUB kitapların", MainActivity.P_KART to "Kartlar: ezber ve kelime tekrarı", MainActivity.P_PANO to "Pano: not ve çizim")) {
            fun on() = !Tips.pageOff(k)
            val v = label("", 16f).apply { setPadding(dp(14), dp(13), dp(14), dp(13)) }
            fun paint() { v.text = (if (on()) "✓  " else "    ") + t
                v.background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (on()) Look.card else 0); setStroke(dp(1), if (on()) Look.accent else Look.dim) } }
            paint()
            v.setOnClickListener { buzz(); if (on()) { Pages.setHidden(k, true); if (k == MainActivity.P_YOL) Db.featYol = false } else Tips.enablePage(k); paint() }
            body.addView(v, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
        }
        mainBtn.text = if (flow3) "Bismillah, başlayalım" else if (newFlow) "Devam" else if (Smart.current == null) "Akıllı planlamaya geç" else "Ana ekrana dön"
        mainBtn.setOnClickListener {
            buzz()
            if (kisa) Db.setFlag("yolAsked", true)
            if (flow3) { Db.setFlag("setupRunning", false); finish(); return@setOnClickListener }
            if (newFlow) {
                // sıra: tanıtım › akıllı planlama › Ahiret Yolum › bildirimler (ana ekran her dönüşte sıradakini açar)
                OnbActivity.next(this)?.let { startActivity(it) }
                finish(); return@setOnClickListener
            }
            if (Smart.current == null) startActivity(Intent(this, SmartActivity::class.java))
            finish()
        }
        skipBtn.text = if (kisa && Koruma.kapali) "" else if (kisa && Smart.current == null) "Vaktim var, planımı da kurayım" else if (flow3 || Smart.current != null) "" else "Sonra"
        if (kisa) skipBtn.setOnClickListener { buzz(); Db.setFlag("yolAsked", true); Db.setFlag("setupRunning", false); startActivity(Intent(this, SmartActivity::class.java)); finish() }
        else skipBtn.setOnClickListener { finish() }
        body.animate().alpha(1f).setDuration(200).start()
    }

    /** İlk adım: tema önizlemeleri; seçince ekran o temayla yeniden çizilir */
    // ================================================================ konum ve ana ekran

    /** Yaklaşık konum: önce son bilinen, yoksa tek seferlik ağ konumu (en çok ~15 sn) */
    fun getLocation() {
        if (checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION), 71); return
        }
        val lm = getSystemService(LOCATION_SERVICE) as android.location.LocationManager
        fun use(l: android.location.Location) {
            Db.lat = Math.round(l.latitude * 10000) / 10000.0
            Db.lon = Math.round(l.longitude * 10000) / 10000.0
            runCatching { Yol.init(this); Yol.scheduleEzan(this) }
            toast("Konum alındı"); checkAndAdvance()
        }
        var best: android.location.Location? = null
        for (p in runCatching { lm.getProviders(true) }.getOrDefault(emptyList())) {
            val l = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || l.time > best!!.time) best = l
        }
        best?.let { use(it); return }
        toast("Konum bulunuyor…")
        val prov = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (prov == null) { toast("Konum kapalı: telefonun konumunu aç ya da Ayarlar › Namaz'dan şehrini elle gir"); return }
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(prov, null, mainExecutor) { l -> if (l != null) use(l) else toast("Konum bulunamadı; Ayarlar › Namaz'dan elle girebilirsin") }
            else @Suppress("DEPRECATION") lm.requestSingleUpdate(prov, { l -> use(l) }, mainLooper)
        }.onFailure { toast("Konum alınamadı") }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 71 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) getLocation()
        else if (::body.isInitialized) checkAndAdvance()
    }

    /** Ana ekrana konacak uygulamalar: sık kullanılanlar önceden seçili (ilk açılışta), dokununca ekle/çıkar */
    /** Kullanım amaçları: okuma, kartlar, hatim, pano. Seçilen özellik açılır; seçilmeyen kapanmaz, yalnızca öne çıkmaz. */
    private fun amacChooser() {
        data class A(val t: String, val sub: String, val on: () -> Boolean, val set: (Boolean) -> Unit)
        val items = listOf(
            A("Kitap ve makale okumak", "PDF ve EPUB kitaplığı; PDF'e kalemle not", { !Tips.pageOff(MainActivity.P_OKU) }) { v -> if (v) Tips.enablePage(MainActivity.P_OKU) else Pages.setHidden(MainActivity.P_OKU, true) },
            A("Ezber ve kelime tekrarı", "Tekrar kartları: ayet, hadis, Arapça, kendi kartların", { Db.flag("featKart", true) && Db.flag("amacKart") }) { v ->
                Db.setFlag("featKart", true); Db.setFlag("amacKart", v)
                if (v) { Tips.enablePage(MainActivity.P_KART); Kart.init(this); if (Kart.decks.isEmpty()) Kart.addReady("arapca") }
            },
            A("Kur'an hatmi", "Kur'an sayfası ve hatim planı", { !Tips.pageOff(MainActivity.P_KURAN) && Db.flag("amacHatim") }) { v ->
                Db.setFlag("amacHatim", v)
                if (v) { Tips.enablePage(MainActivity.P_KURAN); if (Db.featYol && Yol.hatimDaysLeft() == null) Yol.setHatimPlan(120) }
            },
            A("Not ve çizim", "Pano: yazma alanı, şekil, PDF olarak kaydet", { !Tips.pageOff(MainActivity.P_PANO) }) { v -> if (v) Tips.enablePage(MainActivity.P_PANO) else Pages.setHidden(MainActivity.P_PANO, true) }
        )
        for (it in items) {
            val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)) }
            val t = label("", 16f); val s = label(it.sub, 13f, Look.gray)
            v.addView(t); v.addView(s)
            fun paint() { val on = it.on()
                t.text = (if (on) "✓  " else "    ") + it.t
                v.background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (on) Look.card else 0); setStroke(dp(1), if (on) Look.accent else Look.dim) } }
            paint()
            v.setOnClickListener { _ -> buzz(); it.set(!it.on()); Db.setFlag("gateBridge", true); paint() }
            body.addView(v, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
        }
    }

    /** İlk açılışta ana ekran boş kalmasın: sık kullanılanlar bir kez kendiliğinden konur */
    private fun seedFavs(): Pair<List<AppEntry>, List<String>> {
        val apps = runCatching { Apps.load(this) }.getOrDefault(emptyList()).distinctBy { it.pkg }
        val sms = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        val suggest = listOfNotNull("com.whatsapp", sms, "com.google.android.apps.maps", "com.miui.gallery", "com.google.android.apps.photos", "com.android.chrome")
        if (!Db.flag("favsSeeded")) {
            Db.setFlag("favsSeeded", true)
            if (Db.favorites.isEmpty()) Db.favorites = suggest.mapNotNull { p -> apps.firstOrNull { it.pkg == p }?.key }.take(6)
        }
        return apps to suggest
    }

    private fun evgorChooser() { EvGorunum.basla(); val (apps, _) = seedFavs(); val f = Db.favorites
        body.addView(EvGorunum.sayfa(this, f.mapNotNull { k -> apps.firstOrNull { it.key == k } }), LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) }) }

    private fun favsChooser() {
        val (apps, suggest) = seedFavs()
        val sayi = label("", 14f, Look.accent).apply { setPadding(0, dp(8), 0, dp(4)) }; body.addView(sayi)
        fun say() { val n = Ev.uygulamalar().size; sayi.text = if (n == 0) "Hiçbiri seçili değil" else if (n <= 8) "$n uygulama seçili" else "$n uygulama seçili. Azı daha sakin durur" }
        say()
        val sorted = apps.sortedWith(compareBy({ it.key !in Db.favorites }, { it.pkg !in suggest }, { it.label.lowercase(java.util.Locale("tr")) }))
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun row(e: AppEntry): View {
            val v = label("", 16f).apply { setPadding(dp(14), dp(12), dp(14), dp(12)) }
            fun paint() { val on = e.key in Db.favorites
                v.text = (if (on) "✓  " else "    ") + e.label
                v.background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(if (on) Look.card else 0); setStroke(dp(1), if (on) Look.accent else Look.dim) } }
            paint()
            v.setOnClickListener { buzz(); val f = Db.favorites; Db.favorites = if (e.key in f) f - e.key else f + e.key; paint(); say() }
            return v
        }
        var shown = 0
        fun more(n: Int) { sorted.drop(shown).take(n).forEach { holder.addView(row(it), LinearLayout.LayoutParams(M, W).apply { topMargin = dp(6) }) }; shown = minOf(sorted.size, shown + n) }
        more(10)
        body.addView(holder)
        if (sorted.size > shown) body.addView(label("Tüm uygulamalar  ›", 15f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener { buzz(); more(sorted.size); visibility = View.GONE }
        })
    }

    private fun themeChooser() {
        label2("Görünümünü seç")
        body.addView(themeGrid { i ->
            if (Db.theme != i) {
                temaSec(i, ilk = !Db.flag("setupDone") && !EvGorunum.secildi)
                intent.putExtra("start", idx)
                recreate()
            }
        })
        // daha önce kullandıysa: telefonda bu kurulumun yedeği varsa doğrudan, yoksa dosya seçici İndirilenler/SadeceTelefon'da açılır
        body.addView(label("Daha önce kullandın mı? Yedeğimi yükle  ›", 15f, Look.accent).apply { setPadding(0, dp(20), 0, dp(12))
            setOnClickListener { buzz(); val u = Backup.latest(this@SetupActivity)?.takeIf { (Backup.kunye(this@SetupActivity, it)?.gun ?: 0) != 0 }; if (u != null) restoreBackup(u) else runCatching { startActivityForResult(Backup.pickIntent(), REQ_PICK) }.onFailure { toast("Dosya seçici açılamadı") } } })
    }

    /** Android 13+: mağaza dışı kurulumda anahtar gri ve "Kısıtlanmış ayar" uyarısı çıkar */
    private fun restrictedHelp() {
        if (Build.VERSION.SDK_INT < 33) return
        val r = restricted(this)
        space(16)
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Look.card); setStroke(dp(1), if (r) Look.amber else Look.cardStroke) }
        }
        c.addView(label(if (r) "Önce bir kilit açılmalı" else "Anahtar gri mi, \"Kısıtlanmış ayar\" mı diyor?", 16f, if (r) Look.amber else Look.fg).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        c.addView(label("Mağaza dışından kurulan uygulamalarda Android bu izni kilitler. Bir kere açman yeter:\n\n" +
            "1. Yukarıdaki düğmeyle anahtara dokun; uyarı çıkarsa \"Tamam\" de.\n" +
            "2. Aşağıdaki \"Uygulama bilgisi\"ne bas.\n" +
            "3. Sağ üstteki ⋮ (üç nokta) › \"Kısıtlanmış ayarlara izin ver\" › telefon şifren.\n" +
            "4. Buraya dön ve yukarıdaki düğmeye tekrar bas.", 14f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, dp(10)) })
        c.addView(label("Uygulama bilgisi  ›", 16f, Look.accent).apply {
            setPadding(0, dp(6), 0, dp(4))
            setOnClickListener { buzz(); Perms.openAppInfo(this@SetupActivity) }
        })
        body.addView(c)
    }

    /** Kilit menüsü ancak bir kez denendikten sonra çıkar: önce anahtara dokundur */
    private fun tryButton() {
        space(12)
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16)); background = cardBg(14)
            addView(label("1. Dene", 17f), LinearLayout.LayoutParams(0, W, 1f))
            addView(label(if (Db.flag("setupTried")) "✓" else "›", 20f, Look.accent))
            setOnClickListener { buzz(); Db.setFlag("setupTried", true); Perms.openAccessibility(this@SetupActivity) }
        }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
    }

    private fun xiaomiButtons() {
        space(12)
        val items = Perms.items(this).filter { it.id in setOf("mi_auto", "mi_battery", "mi_popup") }
        val names = mapOf("mi_auto" to "1. Otomatik başlatma", "mi_battery" to "2. Pil tasarrufu", "mi_popup" to "3. Diğer izinler")
        for (it in items) {
            val tapped = Db.flag("setupTap_${it.id}")
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16)); background = cardBg(14)
                addView(label(names[it.id] ?: it.title, 17f), LinearLayout.LayoutParams(0, W, 1f))
                addView(label(if (tapped) "✓" else "›", 20f, Look.accent))
                setOnClickListener { _ -> buzz(); Db.setFlag("setupTap_${it.id}", true); it.open(this@SetupActivity) }
            }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
        }
    }

    // ================================================================ parçalar

    private fun button(t: String, primary: Boolean, onClick: () -> Unit) = MetinView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 17f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else Look.fg)
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (primary) Look.accent else Look.card) }
        setOnClickListener { onClick() }
    }

    private fun h1(t: String) = body.addView(label(t, 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    private fun p(t: String) = body.addView(label(t, 16f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(10), 0, 0) })
    private fun label2(t: String) = body.addView(label(t.uppercase(java.util.Locale("tr")), 12f, Look.accent).apply { letterSpacing = 0.12f; setPadding(0, 0, 0, dp(4)) })
    private fun space(h: Int) = body.addView(View(this), LinearLayout.LayoutParams(1, dp(h)))
    private fun numbered(n: String, t: String) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        r.addView(label(n, 20f, Look.accent).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) }, LinearLayout.LayoutParams(dp(30), W))
        r.addView(label(t, 17f).apply { setLineSpacing(0f, 1.25f) }, LinearLayout.LayoutParams(0, W, 1f))
        body.addView(r)
    }
}
