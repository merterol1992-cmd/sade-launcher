package com.humam.sade

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Uygulamanın üç kapısı: "koruma" (bekleme ekranı, süreler, plan) ve "sade ana ekran" birbirinden ayrı seçilir.
 * İkisi birden önerilir; biri eksikse haftada bir, o haftanın kendi sayılarıyla nazikçe sorulur (kapatılabilir).
 * Korumayı açmak hemen, kapatmak ertesi gün geçerli olur. Veli PIN'i varken koruma hep açıktır.
 * Eski kullanıcıda iki bayrak da boştur: ikisi de açık sayılır, hiçbir şey değişmez.
 */
object Koruma {
    private const val YOK = "korumaYok"; private const val EV = "evYok"
    private const val GUN = 86_400_000L; const val HAFTA = 7
    val acik: Boolean get() = Db.pinOn || !Db.flag(YOK)
    val kapali: Boolean get() = !acik
    /** Kişi sade ana ekranı istiyor mu (telefonun ayarı değil, kendi seçimi) */
    var ev: Boolean get() = !Db.flag(EV); set(v) = Db.setFlag(EV, !v)
    private const val BAS = "korBas"; const val DENEME = 3
    /** İlk üç gün (kurulumdan ya da koruma yeniden açıldıktan sonra) denemedir: koruma yarını beklemeden kapanır */
    fun deneme(ctx: Context, now: Long = System.currentTimeMillis()): Boolean { val k = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime }.getOrDefault(0L)
        return !Db.pinOn && now - maxOf(k, Db.flagStr(BAS).toLongOrNull() ?: 0L) in 0 until DENEME * GUN }
    fun yaz(v: Boolean) { if (v && Db.flag(YOK)) Db.setFlagStr(BAS, "${System.currentTimeMillis()}"); Db.setFlag(YOK, !v); if (v) Bekleyen.sil("koruma", ""); runCatching { FocusService.poke() } }

    class Kapi(val ad: String, val alt: String, val koruma: Boolean, val ev: Boolean)
    val KAPILAR = listOf(
        Kapi("İkisi birden (önerilen)", "Telefon simgesiz, sakin bir ekranla açılır. Instagram, YouTube ve oyunlar açılmadan önce bekletir. Uygulama asıl böyle çalışır.", true, true),
        Kapi("Yalnız koruma", "Kendi ana ekranın ve simgelerin aynen kalır. Instagram, YouTube ve oyunlar açılmadan önce bekletir.", true, false),
        Kapi("Yalnız sade ana ekran", "Telefon simgesiz, sakin bir ekranla açılır. Instagram, YouTube ve oyunlar bekletmeden açılır.", false, true),
        Kapi("İkisi de olmasın", "Ana ekranın aynen kalır, hiçbir uygulama bekletmez. Yalnız Ahiret Yolum, Kur'an, pano ve görevleri kullanırsın.", false, false))
    fun secili(): Int = KAPILAR.indexOfFirst { it.koruma == acik && it.ev == ev }
    fun sec(k: Kapi) { yaz(k.koruma); ev = k.ev }
    fun durum(): String = KAPILAR[secili()].ad.removeSuffix(" (önerilen)") + if (Bekleyen.deger("koruma", "") != null) " · koruma yarın kapanacak" else ""

    /** Korumasız seçimde: ne olacağını açıkça söyler; devam düğmesi 10 saniye sonra açılır */
    fun uyar(a: Activity, k: Kapi, oneri: () -> Unit, devam: () -> Unit) = bekle(a, "Emin misin?",
        (if (k.ev) "Instagram, YouTube ve oyunlar eskisi gibi hemen açılır. Uygulama seni durdurmaz, yalnız ekranın sadeleşir." else "Telefon kullanımın değişmez, hiçbir şey seni durdurmaz. Yalnız Ahiret Yolum, Kur'an, pano ve görevler çalışır.") +
            "\n\nBu uygulama sade ekran ve korumayla birlikte çalışsın diye yapıldı. Asıl fayda ikisi birlikteyken olur. Sonra Ayarlar'dan değiştirebilirsin.", "Önerileni kullan", "Yine de devam", oneri, devam)
    private fun bekle(a: Activity, bas: String, soz: String, hayir: String, evet: String, vaz: () -> Unit, tamam: () -> Unit) { val h = android.os.Handler(android.os.Looper.getMainLooper()); var n = 10
        val d = Pencere(a).setTitle(bas).setMessage(soz).setNegativeButton(hayir) { _, _ -> vaz() }.setPositiveButton(evet, null).setOnDismissListener { h.removeCallbacksAndMessages(null) }.create()
        d.show(); val b = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE) ?: return
        val tik = object : Runnable { override fun run() { b.isEnabled = n <= 0; b.alpha = if (n <= 0) 1f else .45f; b.text = Dil.t(evet) + if (n <= 0) "" else " ($n)"; if (n-- > 0) h.postDelayed(this, 1000) } }; tik.run()
        b.setOnClickListener { if (n < 0) { d.dismiss(); tamam() } } }

    // ---------------------------------------------------------------- haftalık öneri

    var oner: Boolean get() = Db.flag("kapiOner", true); set(v) = Db.setFlag("kapiOner", v)
    private fun son() = Db.flagStr("kapiSon").toLongOrNull() ?: 0L
    fun eksik(): List<String> = if (!Db.flag("setupDone")) emptyList() else listOfNotNull("koruma".takeIf { kapali }, "ev".takeIf { !ev })
    /** Şimdi sorulacak şey; ikisi de eksikse haftadan haftaya sırayla */
    fun sirada(now: Long = System.currentTimeMillis()): String? {
        val e = eksik(); if (!oner || e.isEmpty()) return null
        if (son() == 0L) { Db.setFlagStr("kapiSon", "$now"); return null }      // ilk soru seçimden 7 gün sonra
        if (now - son() < HAFTA * GUN) return null
        return e.firstOrNull { it != Db.flagStr("kapiNe") } ?: e.first()
    }
    private fun soruldu(k: String) { Db.setFlagStr("kapiSon", "${System.currentTimeMillis()}"); Db.setFlagStr("kapiNe", k) }

    /** Bekleme ve "Ne için açıyorsun?" ekranının altındaki satır: günde bir kez, "gösterme" denince hiç */
    fun satirSirasi(a: Activity): Boolean = !Db.pinOn && Db.flag("setupDone") && !Db.flag("evSatirYok") && !Perms.isDefaultHome(a) && Db.flagStr("evSatir") != Db.today()
    fun evSatiri(a: Activity): android.view.View { Db.setFlagStr("evSatir", Db.today())
        return android.widget.LinearLayout(a).apply { gravity = android.view.Gravity.CENTER
            addView(a.label("Ana ekranın Sadece Telefon olsun  ›", 14f, Look.accent).apply { gravity = android.view.Gravity.CENTER_VERTICAL; minHeight = a.dp(44); setPadding(a.dp(6), 0, a.dp(10), 0); setOnClickListener { a.buzz(); ac(a, "ev"); a.finish() } })
            addView(a.label("gösterme", 13f, Look.gray).apply { gravity = android.view.Gravity.CENTER_VERTICAL; minHeight = a.dp(44); setPadding(a.dp(10), 0, a.dp(6), 0); setOnClickListener { a.buzz(); Db.setFlag("evSatirYok", true); (parent as android.view.View).visibility = android.view.View.GONE } }) } }

    fun baslik(k: String) = if (k == "koruma") "Korumayı deneyelim mi?" else "Sade bir ekran ister misin?"
    /** O haftanın kendi sayısı; izin yoksa sayısız */
    fun soz(ctx: Context, k: String): String {
        val now = System.currentTimeMillis(); val u = if (Usage.granted(ctx)) runCatching { Usage.range(ctx, now - 7 * GUN, now) }.getOrNull() else null
        if (k == "koruma") {
            val dk = (u?.perApp?.filter { Auto.kindOf(it.key) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }?.values?.sum() ?: 0L) / 60_000
            return (if (dk >= 60) "Son 7 günde sosyal medya, video ve oyunda ${Usage.fmt(dk * 60_000)} geçti. " else "") + "Bu uygulamalar açılmadan önce birkaç saniye bekletelim. İstemeden açtıklarını fark edersin."
        }
        val n = (u?.unlocks ?: 0) / 7
        return (if (n >= 20) "Son 7 günde telefonu günde ortalama $n kez açtın. " else "") + "İkonsuz, sade bir ekran telefona daha az baktırır. Eski ekranına istediğin an dönebilirsin."
    }
    fun ac(a: Activity, k: String) {
        val l = if (k == "koruma") { yaz(true); listOf("a11y", "usage", "notif", "battery") } else { IlkDers.bastan(false); listOf("home") }      // ana ekran gerçekten verilince [ev] kendiliğinden açılır
        a.startActivity(Intent(a, SetupActivity::class.java).putExtra(SetupActivity.IDS, l.toTypedArray()).putExtra(SetupActivity.YENI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
    /** Uygulama açılınca: sırası geldiyse sorar */
    fun sor(a: Activity): Boolean { val k = sirada() ?: return false; soruldu(k); kur(a)
        Pencere(a).setTitle(baslik(k)).setMessage(soz(a, k)).setPositiveButton("Deneyelim") { _, _ -> ac(a, k) }.setNegativeButton("Sonra", null)
            .setNeutralButton("Bir daha sorma") { _, _ -> oner = false; kur(a); a.toast("Sormam. Ayarlar'dan her zaman açabilirsin") }.show(); return true }

    /** Ayarlar'daki sayfa */
    fun ayar(a: Activity, done: () -> Unit) {
        val bekler = Bekleyen.deger("koruma", "") != null
        a.choose("Ne kullanıyorsun?\n${durum()}", KAPILAR.map { it.ad } + (if (bekler) listOf("Koruma kapanmasın, vazgeçtim") else emptyList()) + (if (oner) "Haftalık öneri: açık" else "Haftalık öneri: kapalı")) { i ->
            if (i == KAPILAR.size && bekler) { Bekleyen.sil("koruma", ""); done(); return@choose }
            if (i >= KAPILAR.size) { oner = !oner; kur(a); done(); return@choose }
            val y = KAPILAR[i]
            if (!y.koruma && acik && deneme(a)) { uyar(a, y, { if (secili() != 0) uygula(a, KAPILAR[0], done) else done() }) { yaz(false); uygula(a, y, done) }; return@choose }
            if (ev && !y.ev) evSor(a, done) { uygula(a, y, done) } else uygula(a, y, done)
        }
    }
    private fun uygula(a: Activity, y: Kapi, done: () -> Unit) {
            val evde = ev; if (!y.ev || Perms.isDefaultHome(a)) ev = y.ev
            if (evde && !y.ev && Perms.isDefaultHome(a)) { a.toast("Açılan sayfada eski ana ekranını seç"); a.safeStart(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }
            Db.setFlagStr("kapiSon", "${System.currentTimeMillis()}"); kur(a)
            when {
                y.koruma && kapali -> { ac(a, "koruma"); return }
                y.koruma -> Bekleyen.sil("koruma", "")
                !y.koruma && acik -> { kapat(a, done); return }
            }
            if (!evde && y.ev) { ac(a, "ev"); return }
            done()
    }
    /** Sade ekrandan çıkmadan: 10 saniye düşün, sonra düğme açılır */
    private fun evSor(a: Activity, vaz: () -> Unit, tamam: () -> Unit) = bekle(a, "Sade ekrandan çıkılsın mı?", "Emin misin? Sade ekran telefona daha az baktırır. Zorlanıyorsan önce mola verebilirsin; ekranın aynı kalır.", "Kalsın", "Değiştir", vaz, tamam)
    private fun kapat(a: Activity, done: () -> Unit) {
        if (Db.pinOn) { a.toast("Veli PIN'i açıkken koruma kapatılamaz"); done(); return }
        Pencere(a).setTitle("Koruma kapansın mı?").setMessage("Bekleme ekranı, süreler ve plan durur; hiçbiri silinmez. Yarın kapanır. O zamana kadar vazgeçebilirsin.\n\nZorlanıyorsan önce mola ver: hakların 2 katına çıkar, koruma sürer.")
            .setNegativeButton("Vazgeç") { _, _ -> done() }.setNeutralButton("Mola ver") { _, _ -> Vicdan.sor(a, done) }
            .setPositiveButton("Yarın kapansın") { _, _ -> Db.logInc("loosen"); Bekleyen.add(Bekleyen.Item("koruma", "", 0, Db.today(), "Koruma kapanır")); a.toast("Koruma yarın kapanacak"); done() }.show()
    }

    // ---------------------------------------------------------------- uygulamayı açmayana bildirim

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, 7830, Intent(ctx, KorumaReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    /** Bir sonraki sorunun günü, akşam 20.30; eksik yoksa kaldırılır */
    fun kur(ctx: Context) { runCatching { val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager; am.cancel(pi(ctx)); if (!oner || eksik().isEmpty()) return
        val c = java.util.Calendar.getInstance().apply { timeInMillis = (if (son() == 0L) System.currentTimeMillis() else son()) + HAFTA * GUN; set(java.util.Calendar.HOUR_OF_DAY, 20); set(java.util.Calendar.MINUTE, 30); set(java.util.Calendar.SECOND, 0)
            while (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1) }
        am.set(AlarmManager.RTC, c.timeInMillis, pi(ctx)) } }
    fun bildir(ctx: Context): Boolean { val k = sirada() ?: return false; if (!Reminders.canNotify(ctx)) return false
        // sayaç ilerlemez: bildirime dokununca pencere açılır, soru orada sorulur
        val open = PendingIntent.getActivity(ctx, 7831, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val t = Dil.t(soz(ctx, k)); val n = Notification.Builder(ctx, Reminders.kanal(ctx)).setSmallIcon(R.drawable.ic_bell).setContentTitle(Dil.t(baslik(k))).setContentText(t).setStyle(Notification.BigTextStyle().bigText(t)).setContentIntent(open).setAutoCancel(true).build()
        return runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).notify(7830, n) }.isSuccess }
}

class KorumaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { runCatching { Db.init(ctx); Bekleyen.apply()
        // uygulama hiç açılmazsa bir hafta sonra bir kez daha; her akşam değil
        if (Koruma.bildir(ctx)) { val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.set(AlarmManager.RTC, System.currentTimeMillis() + Koruma.HAFTA * 86_400_000L, PendingIntent.getBroadcast(ctx, 7830, Intent(ctx, KorumaReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) } else Koruma.kur(ctx) } }
}
