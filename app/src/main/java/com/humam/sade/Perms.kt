package com.humam.sade

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Kurulum kontrol listesi: her izin için durum, neden gerektiği ve tek dokunuşla açma.
 * Hassas izinlerden (Erişilebilirlik, Kullanım erişimi, Bildirim okuma) önce
 * Google Play'in istediği "açık bilgilendirme ve onay" penceresi gösterilir.
 */
object Perms {

    enum class State { OK, PARTIAL, MISSING, UNKNOWN }

    class Item(
        val id: String,
        val title: String,
        val why: String,
        val required: Boolean,
        val state: (Context) -> State,
        val open: (Activity) -> Unit
    )

    fun items(ctx: Context): List<Item> {
        val list = mutableListOf(
            Item("home", "Varsayılan ana ekran", "Sadece Telefon'u ana ekranın yapar.", Koruma.ev,
                { if (isDefaultHome(it)) State.OK else State.MISSING }, { openHome(it) }),
            Item("a11y", "Odak servisi", "Engelleme, bekleme ekranı, sayaç, oturum süresi, kısa video sayımı, çift dokunla kilit.", Koruma.acik,
                { if (FocusService.instance != null) State.OK else State.MISSING },
                { a -> disclose(a, "a11y", ACCESSIBILITY_TEXT) { openAccessibilityDirect(a) } }),
            Item("usage", "Kullanım erişimi", "Ekran süresi, günlük limitler, raporlar, son kullanılanlar.", Koruma.acik,
                { if (Usage.granted(it)) State.OK else State.MISSING },
                { a -> disclose(a, "usage", USAGE_TEXT) { a.safeStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }),
            Item("notif", "Bildirim okuma", "Bildirim bekletme, öncelikli uygulamalar, Bugün sayfasındaki bildirimler.", Koruma.acik,
                { c ->
                    when {
                        NotifService.connected -> State.OK
                        NotifService.granted(c) -> State.PARTIAL
                        else -> State.MISSING
                    }
                },
                { a ->
                    if (NotifService.granted(a) && !NotifService.connected) {
                        NotifService.ensureBound(a, force = true); a.toast("Yeniden bağlanıyor…")
                    } else disclose(a, "notif", NOTIF_TEXT) { openNotifAccess(a) }
                }),
            Item("battery", "Pil kısıtlaması yok", "Android ve üretici, servisleri arka planda durdurmasın.", Koruma.acik,
                { if (ignoringBattery(it)) State.OK else State.MISSING }, { openBattery(it) })
        )
        if (Build.VERSION.SDK_INT >= 33) {
            list += Item("post", "Bildirim gönderme", "Görev hatırlatıcılarının bildirim olarak gelmesi.", false,
                { if (Reminders.canNotify(it)) State.OK else State.MISSING },
                { a -> a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9) })
        }
        if (Build.VERSION.SDK_INT >= 31) {
            list += Item("alarm", "Tam zamanlı hatırlatıcılar", "Hatırlatıcılar dakikası dakikasına çalsın (yoksa birkaç dk sapabilir).", false,
                { c -> if ((c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()) State.OK else State.MISSING },
                { a ->
                    try {
                        a.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${a.packageName}")))
                    } catch (_: Exception) { openAppInfo(a) }
                })
        }
        if (Build.VERSION.SDK_INT >= 34) {
            list += Item("fullscreen", "Tam ekran bildirim", "Kapalıysa görev alarmları kilit ekranında açılmaz, yalnızca bildirim olarak gelir; alarm düzgün çalışmaz. Play Store bu izni kendiliğinden vermez, buradan açman gerekir.", false,
                { c -> if (TaskAlarm.canFullScreen(c)) State.OK else State.MISSING },
                { a ->
                    try {
                        a.startActivity(Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:${a.packageName}")))
                    } catch (_: Exception) { openAppInfo(a) }
                })
        }
        list += Item("dnd", "Rahatsız Etmeyin erişimi", "Uyku ve Namaz modunda telefonu sessize alma.", false,
            { if (SystemCtl.canDnd(it)) State.OK else State.MISSING },
            { a -> a.safeStart(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) })
        list += Item("recents", "Son uygulamalarda kilitle", "\"Tümünü temizle\" ana ekranı kapatmasın: kilit kartını aç, son uygulamalarda kilitle.", false,
            { if (Db.flag("recentLock")) State.OK else State.UNKNOWN }, { a -> LockActivity.open(a) })
        if (isXiaomi()) {
            list += Item("mi_auto", "Xiaomi: Otomatik başlatma", "Kapalıysa Xiaomi servisleri arka planda durdurur.", Koruma.acik,
                { miDurum(it, 10008, "mi_auto") }, { openAutostart(it) })
            list += Item("mi_popup", "Xiaomi: Arka planda açılır pencereler", "Diğer izinler içinde. Bekleme ekranının açılabilmesi için gerekli.", Koruma.acik,
                { if (Db.flag(FocusService.KAPI_YOK)) State.MISSING else miDurum(it, 10021, "mi_popup") }, { openMiuiPerms(it) })
            list += Item("mi_gesture", "Xiaomi: hareketle gezinme", "Xiaomi, başka ana ekranlarla hareketleri kapatır. Bir kerelik izinle açılabilir.", false,
                { c -> if (Settings.Global.getInt(c.contentResolver, "force_fsg_nav_bar", 0) == 1) State.OK else State.MISSING },
                { a -> xiaomiGestures(a) })
            list += Item("mi_battery", "Xiaomi: Pil tasarrufu \"Kısıtlama yok\"", "Xiaomi'nin kendi pil ayarı (Android'inkinden ayrı).", Koruma.acik,
                { State.UNKNOWN }, { openMiuiBattery(it) })
        }
        return list
    }

    /** Ana ekran uyarısı: kurulumda verilmeyen (ya da sonradan kapanan) izinler; değer, eksikken ne çalışmadığı. Odak servisinin kendi kırmızı uyarısı var */
    private val EKSIK = linkedMapOf("mi_popup" to "bekleme ekranı açılamıyor, uygulama uyarısız kapanıyor", "usage" to "günlük haklar ve raporlar çalışmıyor", "notif" to "bildirimler bekletilmiyor",
        "battery" to "telefon kuralları arka planda durdurabilir", "mi_auto" to "telefon kuralları arka planda durdurabilir", "home" to "ana ekran tuşu başka yere gidiyor")
    private val KISA = mapOf("mi_popup" to "Arka planda pencere açma", "mi_auto" to "Otomatik başlatma", "usage" to "Kullanım erişimi", "notif" to "Bildirim okuma", "battery" to "Pil izni", "home" to "Ana ekran")
    /** Kişinin seçtiği kullanıma göre: ana ekranı ya da korumayı istemeyene onların izni sorulmaz */
    fun istenir(id: String) = if (id == "home") Koruma.ev else Koruma.acik
    fun eksik(ctx: Context): List<Item> {
        if (!Db.flag("setupDone")) return emptyList()
        val sus = Db.flagStr("izinSus").split(',')
        return items(ctx).filter { it.id in EKSIK && istenir(it.id) && !(it.id == "notif" && IlkHafta.active() && "notif" !in vardi()) && it.id !in sus && runCatching { it.state(ctx) }.getOrDefault(State.UNKNOWN) == State.MISSING }.sortedBy { EKSIK.keys.indexOf(it.id) } }
    /** Xiaomi izni: okunabiliyorsa gerçek durumu; kişi "Yaptım" dediyse kapalı sayılmaz */
    private fun miDurum(c: Context, op: Int, id: String): State = when (Sorun.miIzin(c, op)) { true -> State.OK; false -> if (Db.flag("elle_$id")) State.UNKNOWN else State.MISSING; else -> State.UNKNOWN }
    fun kapiNeden() = if (isXiaomi()) "Telefonunda \"Arka planda çalışırken yeni pencereler açın\" izni kapalı." else "Telefonun arka planda pencere açmama izin vermiyor olabilir."
    fun kapiAc(ctx: Context): Intent = (if (isXiaomi()) Intent(ctx, SetupActivity::class.java).putExtra(SetupActivity.ONE, "xiaomi") else Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "sorun")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    fun kapiBildir(ctx: Context, t: String) { if (!Reminders.canNotify(ctx)) return
        val n = android.app.Notification.Builder(ctx, Reminders.kanal(ctx)).setSmallIcon(R.drawable.ic_bell).setContentTitle(Dil.t("Bekleme ekranı açılamadı")).setContentText(Dil.t("$t Dokun, aç.")).setStyle(android.app.Notification.BigTextStyle().bigText(Dil.t("$t Dokun, aç.")))
            .setContentIntent(android.app.PendingIntent.getActivity(ctx, 7850, kapiAc(ctx), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)).setAutoCancel(true).build()
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).notify(7850, n) }
    fun eksikYazi(l: List<Item>): String = if (l.size == 1) "Bir izin eksik\n${KISA[l[0].id]}: ${EKSIK[l[0].id]}  ›" else "${l.size} izin eksik  ›\n${l.joinToString(", ") { KISA[it.id] ?: it.title }}"
    /** Ne çalışmıyor, tamamla ya da bilerek kapalı bırak */
    fun eksikSor(a: Activity) { val l = eksik(a); if (l.isEmpty()) return
        Pencere(a).setTitle(if (l.size == 1) "Bir izin eksik" else "${l.size} izin eksik")
            .setMessage(l.joinToString("\n") { "• ${KISA[it.id]}: ${EKSIK[it.id]}" } + "\n\nBilerek vermediysen “Böyle kalsın” de; bunlar bir daha hatırlatılmaz.")
            .setPositiveButton("Tamamla") { _, _ -> a.startActivity(Intent(a, SetupActivity::class.java).putExtra(SetupActivity.ONE, if (l[0].id.startsWith("mi_")) "xiaomi" else l[0].id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
            .setNeutralButton("Böyle kalsın") { _, _ -> Db.setFlagStr("izinSus", (Db.flagStr("izinSus").split(',').filter { it.isNotEmpty() } + l.map { it.id }).distinct().joinToString(",")); (a as? MainActivity)?.izinYenile() }
            .setNegativeButton("Sonra", null).show() }

    // ---- verilmiş izni telefon kapattı (ultra güç tasarrufu, temizlik, güncelleme): ayarlar durur, yalnız o izinler yeniden açılır
    private val IZLENEN = linkedMapOf<String, (Context) -> Boolean>("home" to { c -> isDefaultHome(c) }, "a11y" to { c -> focusEnabledInSettings(c) }, "usage" to { c -> Usage.granted(c) },
        "notif" to { c -> NotifService.granted(c) }, "battery" to { c -> ignoringBattery(c) })
    private fun acikMi(ctx: Context, id: String) = runCatching { IZLENEN.getValue(id)(ctx) }.getOrDefault(true)
    /** Sade ekran bir zaman ana ekrandı (sonra telefonun ayarından değiştirilmiş) */
    fun evVardi() = "home" in vardi()
    private fun vardi() = Db.flagStr("izinVardi").split(',').filter { it.isNotEmpty() }.toSet()
    /** Açık olanlar hatırlanır: hiç verilmemiş izinle sonradan kapanan karışmasın */
    fun izle(ctx: Context) { val v = vardi(); val y = v + IZLENEN.keys.filter { acikMi(ctx, it) }; if (y != v) Db.setFlagStr("izinVardi", y.joinToString(",")) }
    fun kapanan(ctx: Context): List<String> = if (!Db.flag("setupDone")) emptyList() else vardi().let { v -> IZLENEN.keys.filter { it in v && istenir(it) && !acikMi(ctx, it) } }
    private fun kapananAd(id: String) = Dil.t(if (id == "a11y") "Odak servisi" else KISA[id] ?: id)
    fun ac(ctx: Context, ids: List<String>): Intent = Intent(ctx, SetupActivity::class.java).putExtra(SetupActivity.IDS, ids.toTypedArray()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    fun kapananSor(a: Activity, ids: List<String>) {
        Pencere(a).setTitle("Ayarların duruyor").setMessage(Dil.t("Yeniden kurulum gerekmiyor. Telefon şunları kapatmış; ultra güç tasarrufu ya da temizlik bunu yapabilir:") + "\n\n" + ids.joinToString("\n") { "• " + kapananAd(it) })
            .setPositiveButton("Yeniden aç") { _, _ -> a.startActivity(ac(a, ids)) }
            .setNeutralButton("Böyle kalsın") { _, _ -> Db.setFlagStr("izinVardi", (vardi() - ids.toSet()).joinToString(",")); Db.setFlagStr("izinSus", (Db.flagStr("izinSus").split(',').filter { it.isNotEmpty() } + ids).distinct().joinToString(",")); (a as? MainActivity)?.izinYenile() }
            .setNegativeButton("Sonra", null).show() }
    /** Ana ekran başka uygulamaya geçtiyse kişi uyarıyı göremez: günde bir kez bildirim */
    fun kapananBildir(ctx: Context): Boolean { val l = kapanan(ctx); if ("home" !in l && "a11y" !in l) return false
        if (Db.flagStr("izinHaberGun") != Db.today()) { Db.setFlagStr("izinHaberGun", Db.today()); Reminders.izinKapandi(ctx, l) }; return true }

    /** Telefon yeni açıldı ya da uygulama yeni başladı: Android servisi birkaç saniye sonra bağlar, o arada "kapalı" denmez */
    fun baglaniyor(ctx: Context): Boolean = FocusService.instance == null && android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() < 45_000L && focusEnabledInSettings(ctx)

    /** Ana ayar ekranındaki özet için: zorunlu ve durumu bilinenler. */
    fun summary(ctx: Context): Pair<Int, Int> {
        val req = items(ctx).filter { it.required && it.state(ctx) != State.UNKNOWN }
        return req.count { it.state(ctx) == State.OK } to req.size
    }

    // ---------------------------------------------------------------- açık bilgilendirme

    private const val ACCESSIBILITY_TEXT =
        "Sadece Telefon, Android'in Erişilebilirlik hizmetini yalnızca şunlar için kullanır:\n\n" +
            "• O an hangi uygulamanın önde olduğunu öğrenmek\n" +
            "• Sınır koyduğun uygulamada bekleme ekranını göstermek ya da seni ana ekrana döndürmek\n" +
            "• Sayaç ve ilerleme çubuğunu ekranın üstünde göstermek\n" +
            "• Ana ekrana çift dokununca telefonu kilitlemek\n" +
            "• Kısa video bölümlerinde (Reels, Shorts gibi) izlediğin videoları saymak\n" +
            "• Tarayıcıda odak saatinde dikkat dağıtıcı bir siteye (youtube.com, instagram.com gibi) girildiğini anlamak\n" +
            "• Gerekli uygulamalarda süre dolunca \"hâlâ işin için mi?\" diye sormak\n" +
            "• Kendi belirlediğin uyku saatinde mesajlaşma uygulamalarını bekletmek\n\n" +
            "Bunun için yalnızca öndeki uygulamanın adını, sınır koyduğun uygulamalarda ekrandaki bölümlerin teknik iç adlarını ve tarayıcıda adres çubuğundaki site adını okur. " +
            "Yazdıklarını, mesajlarını, şifrelerini ve ekrandaki yazıları okumaz, kaydetmez.\n\n" +
            "Telefonda yalnızca günlük sayaçlar tutulur. Hiçbir veri telefondan çıkmaz; uygulamanın internet izni yoktur.\n\n" +
            "Kabul edersen Android ayarları açılır; \"Sadece Telefon · Odak\" hizmetini açman gerekir."

    private const val USAGE_TEXT =
        "Sadece Telefon, Android'in kullanım kayıtlarını (hangi uygulamada ne kadar süre geçtiği) yalnızca ekran süreni, günlük limitlerini ve haftalık raporunu göstermek için okur.\n\n" +
            "Bu bilgiler yalnızca telefonunda işlenir; hiçbir yere gönderilmez, uygulamanın internet izni yoktur.\n\n" +
            "Devam edersen Android ayarları açılır; listeden Sadece Telefon'u bulup izni aç."

    private const val NOTIF_TEXT =
        "Sadece Telefon, bildirimlerini yalnızca şunlar için okur:\n\n" +
            "• Seçtiğin modlarda (Odak, Namaz, Uyku) bildirimleri bekletmek\n" +
            "• Öncelikli uygulamaların bildirimlerini her zaman geçirmek\n" +
            "• Bildirimleri Bugün sayfasında toplu göstermek\n\n" +
            "Bildirim içerikleri yalnızca telefonun belleğinde tutulur, kaydedilmez ve hiçbir yere gönderilmez; uygulamanın internet izni yoktur.\n\n" +
            "Devam edersen Android ayarları açılır; anahtarı aç."

    fun disclose(a: Activity, key: String, text: String, onAccept: () -> Unit) {
        Pencere(a)
            .setTitle("Bu izin ne için?")
            .setMessage(text)
            .setNegativeButton("Şimdi değil", null)
            .setPositiveButton("Kabul ediyorum") { _, _ ->
                Db.setFlag("disclosed_$key", true)
                onAccept()
            }
            .show()
    }

    // ---------------------------------------------------------------- durum / açıcılar

    fun isXiaomi(): Boolean = Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") }

    fun isDefaultHome(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            c.getSystemService(RoleManager::class.java)?.let { return it.isRoleHeld(RoleManager.ROLE_HOME) }
        }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return c.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName == c.packageName
    }

    private fun openHome(a: Activity) {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = a.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                try { a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 11); return } catch (_: Exception) { }
            }
        }
        a.safeStart(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    fun ignoringBattery(c: Context): Boolean =
        (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

    /** Doğrudan "kısıtlama yok" penceresi; olmazsa liste. */
    private fun openBattery(a: Activity) {
        try {
            a.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${a.packageName}")))
            return
        } catch (_: Exception) { }
        a.safeStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    /**
     * Google Play'in istediği belirgin açıklama: erişilebilirlik izni istenmeden önce, ayrı bir ekranda,
     * neden gerektiği ve ne yapıldığı. Kabul edilmeden ayarlar açılmaz.
     */
    /** Açıklama başka yerde gösterilip kabul edildiyse (kurulum adımı, izin listesi) */
    fun openAccessibilityDirect(a: Activity) { Db.setFlag("a11yConsent", true); openAccessibilityNow(a) }

    fun openAccessibility(a: Activity) {
        if (Db.flag("a11yConsent") || Db.flag("disclosed_a11y")) { openAccessibilityNow(a); return }
        Pencere(a)
            .setTitle("Erişilebilirlik izni")
            .setMessage("Sadece Telefon, erişilebilirlik iznini (AccessibilityService API) şunlar için kullanır:\n\n" +
                "• Hangi uygulamanın açıldığını görüp senin kurduğun engel, bekleme ekranı ve sürelerini uygulamak\n" +
                "• Açık uygulamanın üstünde süre sayacını ve uyarıları göstermek\n" +
                "• Instagram, YouTube gibi uygulamalarda kısa video (Reels, Shorts) bölümüne geçildiğini, kaydırılan bölümün adından anlamak\n" +
                "• Engellenen uygulamadan ana ekrana dönmek ve ekranı kilitlemek\n\n" +
                "Ekrandaki yazılar, mesajlar ya da şifreler okunmaz ve kaydedilmez. Uygulamanın internet izni yoktur; hiçbir bilgi cihazdan çıkmaz.\n\n" +
                "İzni vermezsen engelleme ve sayaç çalışmaz; uygulamanın geri kalanı kullanılabilir.")
            .setNegativeButton("Kabul etmiyorum", null)
            .setPositiveButton("Kabul ediyorum") { _, _ -> Db.setFlag("a11yConsent", true); openAccessibilityNow(a) }
            .show()
    }

    private fun openAccessibilityNow(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                a.startActivity(Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(a, FocusService::class.java).flattenToString()))
                return
            } catch (_: Exception) { }
        }
        a.safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openNotifAccess(a: Activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                a.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(a, NotifService::class.java).flattenToString()))
                return
            } catch (_: Exception) { }
        }
        a.safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openAppInfo(a: Activity) =
        a.safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))

    private fun tryStart(a: Activity, vararg intents: Intent): Boolean {
        for (i in intents) {
            try { a.startActivity(i); return true } catch (_: Exception) { }
        }
        return false
    }

    private fun openAutostart(a: Activity) {
        // otomatik başlatma listesi (anahtarlar orada); uygulama bilgisi sayfasında bu anahtar her sürümde yok
        val ok = tryStart(a,
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.appmanager.ApplicationsDetailsActivity"))
                .putExtra("package_name", a.packageName).putExtra("package_label", a.getString(R.string.app_name))
        )
        if (ok) a.toast("Listede \"Sadece Telefon\"u bul, anahtarını aç")
        else openAppInfo(a)
    }

    fun kisayolIzni(a: Activity) = if (isXiaomi()) openMiuiPerms(a) else openAppInfo(a)

    private fun openMiuiPerms(a: Activity) {
        val ok = tryStart(a,
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                .putExtra("extra_pkgname", a.packageName),
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
                .putExtra("extra_pkgname", a.packageName)
        )
        if (!ok) openAppInfo(a)
    }

    private fun openMiuiBattery(a: Activity) {
        val ok = tryStart(a,
            Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                .putExtra("package_name", a.packageName)
                .putExtra("package_label", a.getString(R.string.app_name))
        )
        if (!ok) openBattery(a)
    }

    /** MIUI/HyperOS: üçüncü taraf ana ekranla tam ekran hareketleri zorla açar. */
    private fun xiaomiGestures(a: Activity) {
        if (SystemCtl.canGray(a)) {
            try {
                Settings.Global.putInt(a.contentResolver, "force_fsg_nav_bar", 1)
                Pencere(a)
                    .setTitle("Hareketler açıldı")
                    .setMessage("Çalışmazsa: Ayarlar › Ek ayarlar › Tam ekran › Sistem navigasyonu › Hareketler'i seç. \"Başlatıcıyı değiştir\" uyarısı çıkarsa İptal de.\n\nGeri almak için bu satıra tekrar dokunabilirsin.")
                    .setPositiveButton("Tamam", null)
                    .setNeutralButton("Geri al") { _, _ ->
                        try { Settings.Global.putInt(a.contentResolver, "force_fsg_nav_bar", 0) } catch (_: Exception) { }
                    }
                    .show()
                return
            } catch (_: Exception) { }
        }
        Pencere(a)
            .setTitle("Xiaomi'de hareketler")
            .setMessage(
                "Xiaomi bu ayarı yalnızca bilgisayardan açmaya izin veriyor. USB hata ayıklama açıkken bir kez şu satırı çalıştır:\n\n" +
                    "adb shell settings put global force_fsg_nav_bar 1\n\n" +
                    "Sonra Sistem navigasyonu › Hareketler. \"Başlatıcıyı değiştir\" uyarısında İptal de. " +
                    "HyperOS'un bazı sürümlerinde çalışmayabilir; çalışmazsa tuşlarla devam."
            )
            .setPositiveButton("Tamam", null)
            .show()
    }


    /** Erişilebilirlik ayarında Odak servisi açık mı (çalışıyor olmasa da) */
    fun focusEnabledInSettings(ctx: android.content.Context): Boolean = runCatching {
        val v = android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        v.split(':').any { it.startsWith(ctx.packageName + "/") }
    }.getOrDefault(false)
}
