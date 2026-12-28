package com.humam.sade

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * İlk kurulumun son iki adımı (kurulum › tanıtım › akıllı planlama'dan sonra, ana ekran sırayla açar):
 * "yol": Ahiret Yolum açılsın mı (evetse Ahiret Yolum kurulumu), "notif": bildirim izni, hatırlatma düzeyi, iş mesajları.
 */
class OnbActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private val M = LinearLayout.LayoutParams.MATCH_PARENT
    private val W = LinearLayout.LayoutParams.WRAP_CONTENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(36), dp(24), dp(28)) }
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(body) })
        render()
    }

    private val phase get() = intent.getStringExtra(PHASE) ?: "notif"

    private fun render() {
        body.removeAllViews()
        if (phase == "yol") yol() else notif()
    }

    // ---------------------------------------------------------------- Ahiret Yolum

    private fun yol() {
        small("SON İKİ ADIM")
        h1("Ahiret Yolum açılsın mı?")
        p("Namaz vakitleri ve hatırlatmaları, Kur'an, günlük amel, dua ve kaza takibi. Telefonu daha az kullandıkça yerine konacak şeyler burada.\n\nAçarsan birkaç soruyla sana göre kuralım. İstediğin zaman Ayarlar'dan açıp kapatabilirsin.")
        space(28)
        btn("Evet, kuralım", true) {
            Db.featYol = true; Tips.enablePage(MainActivity.P_YOL)
            startActivity(Intent(this, AhiretActivity::class.java)); finish()
        }
        space(10)
        btn("Şimdilik hayır", false) { Db.featYol = false; Pages.setHidden(MainActivity.P_YOL, true); finish() }
    }

    // ---------------------------------------------------------------- bildirimler

    private var level = 0 // gösterim sırası: dengeli · az · sınırsız · hiç
    private val LEVELS = listOf("Dengeli (önerilen)", "Az: yalnızca namaz ve sabah", "Sınırsız: hepsi gelsin", "Hiç istemiyorum")
    private var batch = -1; private var topla = Toplu.kip != "yok"

    private fun notif() {
        small(if (Db.flag("onb4")) "BUGÜNÜN ADIMI" else "SON ADIM")
        h1("Bildirimler")
        // 1 · ne kadar
        head("Ne kadar hatırlatma gelsin?")
        p("Ezan, namaz, zikir, dua ve telefon kullanımı hatırlatmaları. Namaz hatırlatmaları \"Hiç\" dışında her seçimde gelir.")
        space(6)
        LEVELS.forEachIndexed { i, t -> body.addView(choice(t, level == i) { level = i; render() }, lp(8)) }

        // 2 · izin (hatırlatma istemiyorsa sorulmaz)
        if (level != 3 && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(this)) {
            space(18)
            p("Hatırlatmaların gelebilmesi için Android izni gerekiyor.")
            space(8)
            btn("Bildirim izni ver", true) { requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9) }
        } else if (level != 3) body.addView(label("✓  Bildirim izni tamam", 14f, Look.accent).apply { setPadding(0, dp(10), 0, 0) })

        // 3 · öteki uygulamalar
        space(26)
        head("Diğer uygulamalar toplansın mı?")
        p("Hemen gelir: ${Toplu.hemenYazi(this)}"); p("Namazlardan sonra tek satırda gelir: ${Toplu.sonraYazi(this)}")
        space(6)
        listOf("Evet, topla (önerilen)", "Hayır, geldiği gibi gelsin").forEachIndexed { i, t -> body.addView(choice(t, topla == (i == 0)) { topla = i == 0; render() }, lp(8)) }

        // 4 · iş mesajları
        space(26)
        head("İşin mesajla mı yürüyor?")
        p("Müşteri, sipariş, ekip… Odak saatlerinde mesajlar bekletilir; iş mesajın varsa iki çözüm var:")
        space(6)
        val opts = listOf("Hayır, mod bitince gelsin", "Evet: her 30 dakikada bir toplu gelsin", "Evet: saat başı toplu gelsin")
        if (batch < 0) batch = listOf(0, 30, 60).indexOf(Db.flagInt("notifBatch")).coerceAtLeast(0)
        opts.forEachIndexed { i, t -> body.addView(choice(t, batch == i) { batch = i; render() }, lp(8)) }
        space(14)
        body.addView(label("Hiç bekletilmeyecek kişi ve gruplar (isteğe bağlı)", 14f, Look.fg).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        val et = EditText(this).apply {
            setText(Db.flagStr("priorityPeople")); hint = Dil.t("Annem, Patron, Müşteriler grubu…")
            textSize = 15f * Look.scale; setTextColor(Look.fg); setHintTextColor(Look.gray); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        body.addView(et, lp(4))
        body.addView(label("Virgülle ayır. Rehberdeki adıyla ya da WhatsApp grubunun adıyla yaz.", 12.5f, Look.gray))

        space(30)
        btn(if (Db.flag("onb4")) "Kaydet" else "Bitti, başlayalım", true) {
            if (level == 3) remindersOff(this) else { Koc.preset(listOf(1, 0, 2)[level]); Db.setFlag("remindersOff", false) }
            Db.setFlagInt("notifBatch", listOf(0, 30, 60)[batch.coerceIn(0, 2)])
            Db.setFlagStr("priorityPeople", et.text.toString().trim())
            if (!topla) Toplu.kip = "yok" else if (!Toplu.acik) Toplu.kip = "namaz"
            Db.setFlag("onbNotif", true); Db.setFlag("onbNotifDone", true)
            toast(if (Db.flag("onb4")) "Kaydedildi" else "Bismillah")
            finish()
        }
        body.addView(label("Hepsi sonra Ayarlar › Bildirimler'den değişir.", 13f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // reddetti: bilinçli seçim sayılır, bir daha hatırlatılmaz
        if (grantResults.isNotEmpty() && grantResults[0] != android.content.pm.PackageManager.PERMISSION_GRANTED) Db.setFlag("notifDenied", true)
        render()
    }

    // ---------------------------------------------------------------- parçalar

    private fun lp(top: Int) = LinearLayout.LayoutParams(M, W).apply { topMargin = dp(top) }
    private fun space(h: Int) = body.addView(android.view.View(this), LinearLayout.LayoutParams(M, dp(h)))
    private fun small(t: String) = body.addView(label(t, 12f, Look.accent).apply { letterSpacing = 0.15f; setPadding(0, 0, 0, dp(8)) })
    private fun h1(t: String) = body.addView(label(t, 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    private fun head(t: String) = body.addView(label(t, 18f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    private fun p(t: String) = body.addView(label(t, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(6), 0, 0) })

    private fun btn(t: String, primary: Boolean, onClick: () -> Unit) = body.addView(MetinView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 17f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else Look.fg)
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (primary) Look.accent else Look.card) }
        setOnClickListener { buzz(); onClick() }
    }, LinearLayout.LayoutParams(M, dp(56)))

    private fun choice(t: String, on: Boolean, onClick: () -> Unit) = label((if (on) "●  " else "○  ") + t, 16f).apply {
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (on) Look.card else 0); setStroke(dp(1), if (on) Look.accent else Look.dim) }
        setOnClickListener { buzz(); onClick() }
    }

    companion object {
        const val PHASE = "phase"

        /** "Hiç istemiyorum": bütün hatırlatmalar kapanır (ezan, namaz sorusu dahil); Ayarlar › Bildirimler'den geri açılır */
        fun remindersOff(ctx: Context) {
            Yol.init(ctx)
            Db.setFlag("remindersOff", true)
            Db.setFlag("koc", false); Db.setFlag("namazAsk", false); Db.setFlag("namazSoon", false)
            Yol.setFlag("ezan", false); Yol.scheduleEzan(ctx)
        }

        /** Bugün kartı: hatırlatma izni yok, kişi bilinçli kapatmadı ve daha önce cevaplamadı */
        fun reminderCardDue(ctx: Context): Boolean =
            Build.VERSION.SDK_INT >= 33 && Db.flag("onbNotif") && !Reminders.canNotify(ctx) &&
                !Db.flag("remindersOff") && !Db.flag("notifDenied") && !Db.flag("notifCardDone")

        /**
         * Yeni kurulumda sıradaki adım (ana ekran her dönüşte sorar): kurulum › tanıtım › akıllı planlama ›
         * Ahiret Yolum sorusu › bildirimler. Güncelleyenlerde (onb2 yok) hiçbiri açılmaz.
         */
        fun next(ctx: Context): Intent? {
            if (!Db.flag("onb2") || Db.flag("onb3") || !Db.flag("setupDone") || !Db.flag("tourSeen")) return null
            if (!Db.flag("smartOffered")) {
                Db.setFlag("smartOffered", true)
                if (Smart.current == null) return Intent(ctx, SmartActivity::class.java)
            }
            if (!Db.flag("yolAsked")) { Db.setFlag("yolAsked", true); return Intent(ctx, OnbActivity::class.java).putExtra(PHASE, "yol") }
            if (!Db.flag("onbNotif")) { Db.setFlag("onbNotif", true); return Intent(ctx, OnbActivity::class.java).putExtra(PHASE, "notif") }
            return null
        }
    }
}
