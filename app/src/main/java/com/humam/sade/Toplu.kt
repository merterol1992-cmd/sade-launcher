package com.humam.sade

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.StatusBarNotification
import android.widget.LinearLayout
import java.util.Calendar

/**
 * Bildirimleri raflara göre toplar: mesaj, banka, takvim hemen gelir; alışveriş, sosyal medya, video, oyun, haber ve e-posta namazlardan sonra
 * tek satırda birikmiş olarak haber verilir. Hiçbir şey silinmez; bekleyenler Bildirimler sayfasında raf raf durur.
 * Emin olunmayan her durumda bildirim geçer: tanınmayan uygulama, doğrulama kodu, kurye, kişiden gelen mesaj.
 */
object Toplu {
    const val HEMEN = 1; const val SONRA = 2; const val SUS = 3
    const val NO = 7720; private const val CH = "toplu"
    private const val VAKIT = "com.humam.sade.TOPLU"; private const val SUSTUR = "com.humam.sade.TOPLU_SUS"; private const val KALSIN = "com.humam.sade.TOPLU_KALSIN"
    /** "" henüz sorulmadı · "namaz" · "30" · "60" · "yok" */
    var kip: String get() = Db.flagStr("topluKip"); set(v) { Db.setFlagStr("topluKip", v); Db.setFlagStr("topluAt", ""); if (v != "yok" && Db.flagStr("topluBas").isEmpty()) Db.setFlagStr("topluBas", "${System.currentTimeMillis()}")
        NotifService.instance?.let { s -> if (acik && bekleyenler().isNotEmpty()) geldi(s) } }
    val acik: Boolean get() = kip.let { it == "namaz" || it == "30" || it == "60" }
    val KIP = listOf("namaz" to "Namazlardan sonra", "30" to "30 dakikada bir", "60" to "Saatte bir", "yok" to "Toplama, geldiği gibi gelsin")
    /** WhatsApp ve benzerlerinde grup mesajları da toplansın mı (başta kapalı) */
    var grup: Boolean get() = Db.flag("topluGrup"); set(v) { Db.setFlag("topluGrup", v) }

    // ---------------------------------------------------------------- raf ve kova

    private val POSTA = Regex("(^|\\.)(gm|email|mail)($|\\.)|outlook|ymail|yahoo\\.mobile\\.client\\.android\\.mail|protonmail|mailapp|yandex\\.mail|spark|bluemail")
    private val YEMEK = Regex("getir|yemeksepeti|migros|ubereats|ubercab\\.eats|glovo|deliveroo|doordash|trendyolgo|tiklagelsin")
    val VARSAYILAN = setOf("sosyal", "video", "alisveris", "oyun", "haber", "posta")
    fun rafAdi(id: String): String = when (id) { "posta" -> "E-posta"; "yemek" -> "Yemek ve kurye"; "grup" -> "Mesaj grupları"; else -> Raf.ad(id) }
    /** Uygulamanın bildirim rafı: arama ekranındaki raflarla aynı, e-posta ve yemek ayrı durur */
    fun raf(pkg: String): String { val p = pkg.lowercase()
        if (POSTA.containsMatchIn(p)) return "posta"; if (YEMEK.containsMatchIn(p)) return "yemek"
        val e = Apps.cache.firstOrNull { it.pkg == pkg } ?: return Raf.turu(pkg, "", -1)
        return Raf.yeri(e).let { if (it in Raf.AD) it else Raf.tur(e) } }
    fun rafKova(id: String): Int = Db.flagInt("tr_$id").takeIf { it > 0 } ?: if (id in VARSAYILAN) SONRA else HEMEN
    fun rafYaz(id: String, k: Int) { Db.setFlagInt("tr_$id", k); NotifService.birak() }
    fun kova(pkg: String): Int = when (Db.cfg(pkg).notif) { 1 -> HEMEN; 2 -> SUS; else -> Db.flagInt("tk_$pkg").takeIf { it > 0 } ?: rafKova(raf(pkg)) }
    val ADLAR: List<String> get() = listOf("Hemen gelsin", if (kip == "namaz" || !acik) "Namazlardan sonra gelsin" else "Toplu gelsin", "Sussun, yalnız listede dursun", "Öncelikli: hiçbir modda bekletme")
    fun adi(pkg: String): String = when (Db.cfg(pkg).notif) { 1 -> "öncelikli"; 2 -> "susturuldu"; else -> if (acik && kova(pkg) == SONRA) "toplu gelir" else if (acik && kova(pkg) == SUS) "susturuldu" else "hemen gelir" }
    /** [w]: ADLAR sırası */
    fun appYaz(pkg: String, w: Int) { Db.edit(pkg) { it.notif = when (w) { 2 -> 2; 3 -> 1; else -> 0 } }; Db.setFlagInt("tk_$pkg", if (w == 0) HEMEN else if (w == 1) SONRA else 0); NotifService.birak() }
    /** Tek uygulamanın bildirimi. Susturulanı açmak gevşetmedir, kısa bekletir */
    fun sor(a: Activity, pkg: String, ad: String, done: () -> Unit) { val l = ADLAR; val i = if (acik) listOf(0, 1, 2, 3) else listOf(0, 2, 3)
        a.choose("$ad\nBildirimleri nasıl gelsin?", i.map { l[it] }) { w -> val yaz = { appYaz(pkg, i[w]); done() }
            if (Db.cfg(pkg).notif == 2 && i[w] != 2) a.slowConfirm(ad, "Bildirimler yeniden panele düşecek.", 10) { yaz() } else yaz() } }

    // ---------------------------------------------------------------- hangi bildirim bekler

    private val KOD = Regex("dogrulama|onay kod|guvenlik kod|sifre|tek kullanim|giris kod|yeni giris|oturum ac|verification|security|passcode|one-time|sign-in|log ?in code")
    private val SAYI = Regex("\\b(code|kod\\w*)\\b.{0,20}\\b\\d{4,8}\\b|\\b\\d{4,8}\\b.{0,20}\\b(code|kod\\w*)\\b")
    private val REKLAM = Regex("(indirim|kampanya|kupon|firsat|bedava|ucretsiz|hediye|%|discount|sale|coupon|offer|free)")
    private val KURYE = Regex("(kargo|kurye|teslim|yola cikti|dagitim|adresin|kapida|siparisin|delivery|courier|shipped|arriving)")
    /** Bekletilirse zarar verebilecek bildirim: çağrı, çalar, kod, kurye, kişiden gelen mesaj */
    fun acil(raf: String, kat: String?, mesaj: Boolean, calar: Boolean, yazi: String): Boolean {
        if (calar || kat in setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_EVENT)) return true
        if (raf == "sosyal" && (mesaj || kat == Notification.CATEGORY_MESSAGE)) return true
        val y = normalize(yazi); if (KOD.containsMatchIn(y)) return true
        return !REKLAM.containsMatchIn(y) && (SAYI.containsMatchIn(y) || (raf == "alisveris" && KURYE.containsMatchIn(y))) }
    private fun acil(s: StatusBarNotification, raf: String): Boolean { val ex = s.notification.extras
        return acil(raf, s.notification.category, ex.containsKey(Notification.EXTRA_MESSAGES), ex.containsKey(Notification.EXTRA_MEDIA_SESSION), "${ex.getCharSequence(Notification.EXTRA_TITLE) ?: ""} ${ex.getCharSequence(Notification.EXTRA_TEXT) ?: ""}") }

    /** Toplanacaksa rafı, değilse "". Haber veremeyeceksek (bildirim iznimiz yoksa) hiçbir şeyi bekletmeyiz */
    fun bekler(ctx: Context, s: StatusBarNotification): String { val pkg = s.packageName
        if (Db.cfg(pkg).notif == 2) return raf(pkg)
        if (!acik || pkg == ctx.packageName || !Reminders.canNotify(ctx) || pkg in Policy.temel(ctx)) return ""
        if (Db.cfg(pkg).notif == 1) return ""
        if (grup && Kapi.isMsg(pkg) && raf(pkg) == "iletisim" && s.notification.extras.getBoolean("android.isGroupConversation")) return "grup"
        val r = raf(pkg); return when (kova(pkg)) { SONRA -> if (acil(s, r)) "" else r; SUS -> r; else -> "" } }

    // ---------------------------------------------------------------- teslim

    /** Bir sonraki haber anı: vakitlerden 40 dakika sonra; konum yoksa sabit saatler */
    fun sonraki(now: Long): Long { when (kip) { "30" -> return NotifService.nextBatch(now, 30); "60" -> return NotifService.nextBatch(now, 60) }
        for (g in 0..1) { val c = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_MONTH, g); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val l = (if (Db.hasLocation) runCatching { PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets).let { t -> listOf(t[0], t[2], t[3], t[4], t[5]).map { it + 40 } } }.getOrNull() else null) ?: listOf(540, 800, 1020, 1170, 1290)
            for (m in l) { c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); val at = c.timeInMillis + m * 60_000L; if (at > now) return at } }
        return now + 3 * 3_600_000L }

    val sonTeslim: Long get() = Db.flagStr("topluSon").toLongOrNull() ?: 0L
    private fun kurAt(ctx: Context, at: Long) { val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager; Db.setFlagStr("topluAt", "$at"); runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, VAKIT, 91)) } }
    private fun pi(ctx: Context, is_: String, no: Int, pkg: String? = null) = PendingIntent.getBroadcast(ctx, no, Intent(ctx, EzanReceiver::class.java).setAction(is_).putExtra("pkg", pkg), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    /** Yeni bir bildirim beklemeye alındı: haber saati kurulu değilse kur */
    fun geldi(ctx: Context) { val now = System.currentTimeMillis(); if ((Db.flagStr("topluAt").toLongOrNull() ?: 0L) !in now..now + 26 * 3_600_000L) kurAt(ctx, sonraki(now)) }

    fun bekleyenler(): List<NotifService.Held> = NotifService.tutulan().filter { it.raf.isNotEmpty() && (it.raf == "grup" || kova(it.pkg) == SONRA) }
    /** "Alışveriş 5 · Sosyal medya 9": çoktan aza */
    fun ozet(l: List<NotifService.Held>): String = l.groupingBy { it.raf }.eachCount().entries.sortedByDescending { it.value }.joinToString(" · ") { "${Dil.t(rafAdi(it.key))} ${it.value}" }

    private fun teslim(ctx: Context) { val now = System.currentTimeMillis(); Db.setFlagStr("topluAt", "")
        if (!acik) return
        if (NotifService.instance == null) { NotifService.ensureBound(ctx); kurAt(ctx, now + 10 * 60_000L); return }
        // uykuda, odakta ve namazda haber de bekler
        val m = Policy.current(); if (m.mode.mute || Policy.isSleep(m.mode)) { kurAt(ctx, (m.until ?: (now + 30 * 60_000L)).coerceIn(now + 60_000L, now + 12 * 3_600_000L) + 60_000L); return }
        val l = bekleyenler(); if (l.none { it.time > sonTeslim }) return
        Db.setFlagStr("topluSon", "$now"); if (haber(ctx, l, now)) NotifService.onChange?.invoke() }

    private fun haber(ctx: Context, l: List<NotifService.Held>, now: Long): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH, Dil.t("Biriken bildirimler"), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val o = ozet(l); val b = Notification.Builder(ctx, CH).setSmallIcon(R.drawable.ic_bell).setContentTitle(Dil.t("${l.size} bildirim birikti")).setContentText(o).setAutoCancel(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 92, Intent(ctx, NotificationsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        // haftada en çok bir soru: hiç açılmayan uygulama susturulsun mu?
        val hafta = 7 * 86_400_000L; val bas = Db.flagStr("topluBas").toLongOrNull() ?: now; val son = Db.flagStr("topluSoru").toLongOrNull() ?: 0L
        val x = if (now - bas > hafta && now - son > hafta) runCatching { BildirimOneri.list(ctx).firstOrNull() }.getOrNull() else null
        if (x != null) { Db.setFlagStr("topluSoru", "$now"); val ad = Apps.labelOf(ctx, x.pkg)
            b.setStyle(Notification.BigTextStyle().bigText(o + "\n\n" + Dil.t("$ad: ${x.n} bildirim geldi, hiçbirini açmadın. Susturayım mı?")))
            b.addAction(Notification.Action.Builder(null, Dil.t("Sustur"), pi(ctx, SUSTUR, 93, x.pkg)).build()); b.addAction(Notification.Action.Builder(null, Dil.t("Kalsın"), pi(ctx, KALSIN, 94, x.pkg)).build()) }
        else b.setStyle(Notification.BigTextStyle().bigText(o))
        return runCatching { nm.notify(NO, b.build()) }.isSuccess }

    /** Bekleyen kalmadıysa paneldeki satır da kalkar */
    fun tazele(ctx: Context) { if (bekleyenler().isEmpty()) runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NO) } }

    /** Alarm ve bildirim düğmeleri; bizimse true */
    fun islem(ctx: Context, i: Intent): Boolean { val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; val pkg = i.getStringExtra("pkg")
        when (i.action) { VAKIT -> runCatching { teslim(ctx) }
            SUSTUR -> { if (pkg != null) { appYaz(pkg, 2); Db.setFlag("nbIgn_$pkg", true) }; nm.cancel(NO) }
            KALSIN -> { if (pkg != null) Db.setFlag("nbIgn_$pkg", true); nm.cancel(NO) }
            else -> return false }
        return true }

    // ---------------------------------------------------------------- soru kartı

    private fun adlar(ctx: Context, k: Int): String { val l = Apps.cache.filter { !it.work }.distinctBy { it.pkg }.filter { rafKova(raf(it.pkg)) == k && (k == SONRA || raf(it.pkg) in setOf("iletisim", "banka")) }
        val s = listOf("youtube", "instagram", "trendyol", "tiktok", "hepsiburada", "facebook", "twitter", ".gm", "whatsapp", "telegram"); val o = l.sortedBy { e -> s.indexOfFirst { it in e.pkg.lowercase() }.let { if (it < 0) 99 else it } }
        return o.take(6).joinToString(", ") { it.label } + if (o.size > 6) "…" else "" }
    fun hemenYazi(ctx: Context) = "Arama, SMS, mesajlar, banka, takvim" + adlar(ctx, HEMEN).let { if (it.isEmpty()) "" else " ($it)" }
    fun sonraYazi(ctx: Context) = adlar(ctx, SONRA).ifEmpty { "Sosyal medya, video, alışveriş, oyun, haber, e-posta" }
    /** Bir kez sorulur; cevaplanınca görünmez */
    val sorulsun: Boolean get() = kip.isEmpty() && Db.flag("setupDone")
    fun ac(a: Activity) { kip = "namaz"
        if (!NotifService.granted(a)) Perms.openNotifAccess(a) else if (!Reminders.canNotify(a) && Build.VERSION.SDK_INT >= 33) a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9) }
    fun kart(a: Activity, done: () -> Unit) = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.cardBg(16); setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(8))
        addView(a.label("Bildirimlerini toplayalım mı?", 19f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
        fun satir(b: String, t: String) { addView(a.label(b, 13f, Look.accent).apply { setPadding(0, a.dp(12), 0, a.dp(2)) }); addView(a.label(t, 15f).apply { setLineSpacing(0f, 1.2f) }) }
        satir("Hemen gelir", hemenYazi(a)); satir("Namazlardan sonra tek satırda gelir", sonraYazi(a))
        addView(a.label("Hiçbiri silinmez. Kargo, kurye ve doğrulama kodları beklemez.", 13f, Look.gray).apply { setPadding(0, a.dp(12), 0, 0) })
        addView(LinearLayout(a).apply { fun d(t: String, c: Int, f: () -> Unit) = addView(a.label(t, 16f, c).apply { gravity = android.view.Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setPadding(0, 0, a.dp(28), 0); setOnClickListener { a.buzz(); f(); done() } })
            d("Tamam, topla", Look.accent) { ac(a) }; d("Böyle kalsın", Look.gray) { kip = "yok" } }) }
}
