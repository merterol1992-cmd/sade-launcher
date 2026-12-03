package com.humam.sade

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

class SettingsActivity : PageActivity() {

    private lateinit var latEt: EditText
    private lateinit var lonEt: EditText
    private lateinit var offEt: EditText
    private lateinit var waitEt: EditText
    private lateinit var remindEt: EditText
    private lateinit var contentEt: EditText
    private lateinit var previewTv: TextView
    private lateinit var permBox: LinearLayout
    private lateinit var hiddenBox: LinearLayout
    private lateinit var lookTv: TextView
    private lateinit var prayerMinEt: EditText
    private lateinit var pinSwitch: android.widget.Switch
    private var pinInternal = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Ayarlar")

        section("İzinler")
        permBox = box()
        note("Android 13+ için Erişilebilirlik ve Bildirim erişimi gri görünürse: Uygulama bilgisi › sağ üst ⋮ › \"Kısıtlanmış ayarlara izin ver\", sonra tekrar dene.")
        action("Uygulama bilgisi (kısıtlanmış ayarlar için)", 15f, Look.gray) {
            safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
        }

        section("Özellikler")
        note("Mavi = açık. Bir özelliği kapatmak beklemeli onay ister (PIN açıksa PIN).")
        guardedToggle("Namaz vakti modu", Db.featPrayer) { Db.featPrayer = it; FocusService.poke() }
        prayerMinEt = field("Ezandan sonra kaç dakika (Namaz modu)", Db.prayerMinutes.toString(), InputType.TYPE_CLASS_NUMBER)
        note("İmsak, öğle, ikindi, akşam ve yatsı vakti girince Namaz modu açılır: sosyal medya, video ve oyunlar kapanır, bildirimler bekler. Konum girilmiş olmalı. Hangi uygulamaların kapanacağı: Modlar › Namaz.")
        guardedToggle("Haftalık muhasebe", Db.featWeekly) { Db.featWeekly = it }
        note("Pazar 18:00'den sonra ana ekranda hatırlatılır. Her zaman: ekran süresi satırı › Haftalık muhasebe.")
        guardedToggle("Niyet sorusu (bekleme ekranında)", Db.featIntent) { Db.featIntent = it }
        note("Bekletmeli bir uygulamayı açarken \"Ne için açıyorsun?\" sorulur, cevaplar haftalık muhasebede görünür.")
        guardedToggle("Uygulamadan çıkınca oturum biter", Db.endOnLeave) { Db.endOnLeave = it }
        note("Bekletmeli bir uygulamada 15 dk seçip çıkarsan, 1 dakikadan uzun ayrı kaldığında tekrar girerken bekleme ekranı yeniden gelir. Kapalıysa seçtiğin süre dolana kadar serbestçe girip çıkarsın.")
        guardedToggle("Canlı sayaç (sosyal medya, video, oyun)", Db.featCounter) { Db.featCounter = it; FocusService.poke() }
        note("Bu uygulamalardayken sağ üstte küçük bir sayaç bu oturumun süresini ve bugünkü toplamı gösterir. Odak servisi gerekir.")
        toggle("Görevler sayfası (ana ekranda sağa kaydır)", Db.featTasks) { Db.featTasks = it }
        note("Hedef grupları (Dernek, Okul, Kişisel…), işler ve hatırlatıcılar. Hatırlatıcı bildirimi için Android 13+ bildirim izni istenir.")
        pinSwitch = toggle("Kilit yetkisi (PIN)", Db.pinOn) { on -> onPinToggle(on) }
        note("Açıkken kısıtları gevşeten her işlem (engel kaldırma, limit artırma, mod/takvim gevşetme, özellik kapatma) bekleme yerine PIN ister. PIN'i güvendiğin birine koydur. Not: Erişilebilirlik servisini sistem ayarlarından kapatmayı engelleyemez.")

        section("Bildirimler")
        action("Bildirim kuralları  ›") { startActivity(Intent(this, NotifRulesActivity::class.java)) }
        note("Hangi uygulamanın bildirimi öncelikli (hiç bekletilmez), hangisi her zaman beklesin: buradan seçilir.")

        section("Kısıtlar")
        action("Modlar  ›") { startActivity(Intent(this, ModesActivity::class.java)) }
        note("Her modda hangi uygulamaların engelli ya da bekletmeli olacağını, bildirimlerin bekletilip bekletilmeyeceğini seçersin.")
        action("Dikkat dağıtıcıları modlara yeniden ekle") {
            slowConfirm("Otomatik yerleştirme", "Sosyal medya, video ve oyun uygulamaları varsayılan modlara yeniden eklenecek. Modlardan elle çıkardıkların da geri gelir.", 5) {
                val n = Auto.reapplyAll(Apps.cache.ifEmpty { Apps.load(this) })
                FocusService.poke()
                toast("$n uygulama modlara eklendi")
            }
        }
        note("Yeni kurduğun sosyal medya, video ve oyun uygulamaları zaten otomatik eklenir: Sosyal medya engelli ve Uyku'da engelli, Odak'ta engelli (video bekletmeli), Sınırlı kullanım'da bekletmeli. WhatsApp, Telegram gibi iletişim uygulamalarına dokunulmaz.")
        action("Haftalık takvim  ›") { startActivity(Intent(this, ScheduleActivity::class.java)) }
        action("Kullanım istatistiği  ›") { startActivity(Intent(this, UsageActivity::class.java)) }
        waitEt = field("Bekleme süresi (sn) — gün içinde her açılışta +5 sn", Db.waitSeconds.toString(), InputType.TYPE_CLASS_NUMBER)
        remindEt = field("Uygulama içi hatırlatma (dk, 0 = kapalı)", Db.reminderEvery.toString(), InputType.TYPE_CLASS_NUMBER)
        toggle("Aramada tek sonuç kalınca otomatik aç", Db.autoOpen) { Db.autoOpen = it }
        note("Uygulama başına limit, engel, gri ton ve bildirim ayarı: uygulama listesinde uygulamaya uzun bas.")

        section("Görünüm")
        lookTv = action("") { lookMenu() }
        guardedToggle("Ekran her zaman gri ton", Db.grayAlways) {
            Db.grayAlways = it
            if (!SystemCtl.canGray(this)) toast("Gri ton izni yok, aşağıdaki adımı yap")
            FocusService.poke()
        }
        note("Gri ton için tek seferlik izin (bilgisayardan, USB hata ayıklama açıkken):\nadb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS\nİzin yoksa: Ayarlar › Erişilebilirlik › Renk düzeltme › Gri tonlama kısayolunu kullan.")
        section("Gizli uygulamalar (dokun: geri getir)")
        hiddenBox = box()

        section("Gezinme")
        action("Gezinme tuşlarını kaldır") { safeStart(Intent(Settings.ACTION_SETTINGS)) }
        note("Ayarlar › Sistem › Hareketler › Sistem gezinmesi › Hareketle gezinme (Samsung: Ekran › Gezinme çubuğu › Kaydırma hareketleri).\nKenardan içe kaydır = geri · alttan yukarı = ana ekran · alttan yukarı kaydırıp bekle = son uygulamalar.")

        section("Namaz vakti")
        latEt = field("Enlem (ör. 41.0082)", fmt(Db.lat), DECIMAL)
        lonEt = field("Boylam (ör. 28.9784)", fmt(Db.lon), DECIMAL)
        action("Konumumu al") { fetchLocation() }
        offEt = field("Temkin dk: İmsak,Güneş,Öğle,İkindi,Akşam,Yatsı", Db.offsetsText)
        note("Varsayılan ${Db.DEFAULT_OFFSETS}. Birkaç gün Diyanet takvimiyle karşılaştır; fark varsa buradan düzelt.")
        previewTv = label("", 14f, Look.gray).apply { setPadding(0, dp(8), 0, 0) }
        col.addView(previewTv)
        action("Bugünkü vakitleri hesapla") { save(); updatePreview() }

        section("Ayet / hadis")
        contentEt = EditText(this).apply {
            hint = "Boş = varsayılan liste. Her öğeyi bir boş satırla ayır."
            setHintTextColor(Look.dim)
            setTextColor(Look.fg)
            textSize = 14f
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(Db.customContent)
        }
        col.addView(contentEt)
        action("Varsayılan listeyi buraya kopyala") { contentEt.setText(Content.DEFAULT.joinToString("\n\n")) }
    }

    override fun onResume() {
        super.onResume()
        NotifService.ensureBound(this, force = true)
        handler.postDelayed({ if (!isFinishing) refreshPerms() }, 1500)
        refreshPerms()
        refreshHidden()
        updatePreview()
        lookTv.text = "Tema: ${Look.THEMES[Db.theme]} · Yazı: ${Look.FONTS[Db.font].first} · Boyut: ${Look.SIZES[Db.textSize]}"
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    private fun save() {
        Db.lat = latEt.text.toString().replace(',', '.').toDoubleOrNull() ?: Double.NaN
        Db.lon = lonEt.text.toString().replace(',', '.').toDoubleOrNull() ?: Double.NaN
        Db.offsetsText = offEt.text.toString().trim().ifEmpty { Db.DEFAULT_OFFSETS }
        Db.waitSeconds = waitEt.text.toString().toIntOrNull() ?: 15
        Db.reminderEvery = remindEt.text.toString().toIntOrNull() ?: 10
        val pm = prayerMinEt.text.toString().toIntOrNull() ?: 20
        if (pm < Db.prayerMinutes && Db.pinOn) {
            prayerMinEt.setText(Db.prayerMinutes.toString()) // PIN varken süre kısaltılamaz
        } else Db.prayerMinutes = pm
        Db.customContent = contentEt.text.toString()
    }

    // ------------------------------------------------------------ PIN

    private fun onPinToggle(on: Boolean) {
        if (pinInternal) return
        fun setSwitch(v: Boolean) { pinInternal = true; pinSwitch.isChecked = v; pinInternal = false }
        if (on) {
            setSwitch(false)
            askPin("Yeni PIN (en az 4 hane)") { p1 ->
                if (p1.length < 4) { toast("En az 4 hane"); return@askPin }
                askPin("PIN'i tekrar gir") { p2 ->
                    if (p1 != p2) { toast("PIN'ler eşleşmedi"); return@askPin }
                    Db.setPin(p1)
                    setSwitch(true)
                    toast("Kilit yetkisi açık")
                }
            }
        } else {
            setSwitch(true)
            slowConfirm("Kilit yetkisi kapatılsın mı?", "") {
                Db.setPin(null)
                setSwitch(false)
                toast("Kilit yetkisi kapatıldı")
            }
        }
    }

    // ------------------------------------------------------------ izinler

    private fun refreshPerms() {
        permBox.removeAllViews()
        fun row(ok: Boolean, name: String, why: String, go: () -> Unit) {
            permBox.addView(label((if (ok) "●  " else "○  ") + name + (if (ok) "  ·  açık" else "  ·  kapalı"), 17f, if (ok) Look.accent else Look.fg).apply {
                setPadding(0, dp(10), 0, 0)
                setOnClickListener { go() }
            })
            permBox.addView(label(why, 12f, Look.dim))
        }
        row(isDefaultHome(), "Varsayılan ana ekran", "Sadece Telefon'u ana ekran yapar") {
            safeStart(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        row(FocusService.instance != null, "Odak servisi (Erişilebilirlik)",
            "Engelleme, sayaç, süre, ilerleme çubuğu, gri ton, kilit. Ekran içeriğini okumaz.") {
            openAccessibility()
        }
        row(Usage.granted(this), "Kullanım erişimi", "Ekran süresi, günlük limitler") {
            safeStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        val nGranted = notifAccess()
        val nBound = NotifService.connected
        permBox.addView(label(
            when {
                nGranted && nBound -> "●  Bildirim okuma erişimi  ·  açık"
                nGranted -> "◐  Bildirim okuma erişimi  ·  izin var, bağlanmadı"
                else -> "○  Bildirim okuma erişimi  ·  kapalı"
            }, 17f,
            if (nGranted && nBound) Look.accent else Look.fg
        ).apply {
            setPadding(0, dp(10), 0, 0)
            setOnClickListener {
                if (nGranted && !nBound) { NotifService.ensureBound(this@SettingsActivity, force = true); toast("Yeniden bağlanıyor…"); handler.postDelayed({ refreshPerms() }, 2000) }
                else openNotifAccess()
            }
        })
        permBox.addView(label("Bildirimleri okuma, bekletme ve Bugün sayfasında gösterme", 12f, Look.dim))
        if (isXiaomi()) {
            permBox.addView(label("XIAOMI İÇİN", 12f, Look.gray).apply {
                letterSpacing = 0.15f
                setPadding(0, dp(18), 0, dp(2))
            })
            permBox.addView(label("Otomatik başlatmayı aç  ›", 16f, Look.fg).apply {
                setPadding(0, dp(8), 0, dp(4))
                setOnClickListener { openAutostart() }
            })
            permBox.addView(label("Diğer izinler › \"Arka planda açılır pencereleri göster\"  ›", 16f, Look.fg).apply {
                setPadding(0, dp(8), 0, dp(4))
                setOnClickListener { openMiuiPerms() }
            })
            permBox.addView(label("Bunlar kapalıysa Xiaomi; Odak servisini, sayacı ve bekleme ekranını arka planda durdurur. Pil tasarrufunu da \"Kısıtlama yok\" yap.", 12f, Look.dim))
        }
        row(SystemCtl.canDnd(this), "Rahatsız Etmeyin erişimi", "Modlarda sessize alma (isteğe bağlı)") {
            safeStart(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        row(SystemCtl.canGray(this), "Gri ton izni", "Sadece adb ile verilir (aşağıda)") {
            toast("Görünüm bölümündeki adb komutunu kullan")
        }
    }

    /** Android 11+: doğrudan bu uygulamanın bildirim okuma anahtarını açar. */
    private fun openNotifAccess() {
        val cn = ComponentName(this, NotifService::class.java)
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()))
                return
            } catch (_: Exception) { }
        }
        safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun isXiaomi(): Boolean = Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") }

    /** MIUI/HyperOS otomatik başlatma yönetimi; yoksa uygulama bilgisi. */
    private fun openAutostart() {
        val tries = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.miui.securitycenter", "com.miui.appmanager.ApplicationsDetailsActivity")
        )
        for (cn in tries) {
            try {
                startActivity(Intent().setComponent(cn).putExtra("package_name", packageName).putExtra("extra_pkgname", packageName))
                return
            } catch (_: Exception) { }
        }
        safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
    }

    private fun openMiuiPerms() {
        try {
            startActivity(Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                .putExtra("extra_pkgname", packageName))
            return
        } catch (_: Exception) { }
        safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
    }

    private fun openAccessibility() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                startActivity(Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(this, FocusService::class.java).flattenToString()))
                return
            } catch (_: Exception) { }
        }
        safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun isDefaultHome(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null) return rm.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(i, 0)?.activityInfo?.packageName == packageName
    }

    private fun notifAccess(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, NotifService::class.java).flattenToString()
        return flat.split(":").any { it == me }
    }

    // ------------------------------------------------------------ görünüm

    private fun lookMenu() {
        choose("Görünüm", listOf("Tema", "Yazı tipi", "Yazı boyutu")) { w ->
            when (w) {
                0 -> choose("Tema", Look.THEMES.toList()) { Db.theme = it; recreate() }
                1 -> choose("Yazı tipi", Look.FONTS.map { it.first }) { Db.font = it; recreate() }
                2 -> choose("Yazı boyutu", Look.SIZES.toList()) { Db.textSize = it; recreate() }
            }
        }
    }

    private fun refreshHidden() {
        hiddenBox.removeAllViews()
        val hidden = Db.apps.filterValues { it.hidden }.keys
        if (hidden.isEmpty()) hiddenBox.addView(label("—", 15f, Look.dim))
        for (pkg in hidden) {
            hiddenBox.addView(label(Apps.labelOf(this, pkg), 16f, Look.gray).apply {
                setPadding(0, dp(7), 0, dp(7))
                setOnClickListener { Db.edit(pkg) { it.hidden = false }; refreshHidden() }
            })
        }
    }

    // ------------------------------------------------------------ konum

    private fun updatePreview() {
        if (!Db.hasLocation) { previewTv.text = "Konum girilmedi."; return }
        val t = PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets)
        previewTv.text = PrayerTimes.NAMES.indices.joinToString("   ") { "${PrayerTimes.NAMES[it]} ${PrayerTimes.hhmm(t[it])}" }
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
        latEt.setText(String.format(Locale.US, "%.4f", b.latitude))
        lonEt.setText(String.format(Locale.US, "%.4f", b.longitude))
        save()
        updatePreview()
        toast("Konum alındı")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) fetchLocation()
    }

    private fun fmt(d: Double): String = if (d.isNaN()) "" else String.format(Locale.US, "%.4f", d)

    companion object {
        const val DECIMAL = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    }
}
