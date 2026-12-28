package com.humam.sade

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews

/** Kilit ekranında ve bildirimlerde hep duran sessiz satır: sıradaki vakit ve ona kalan. Geri sayımı Android yapar; biz yalnız vakit değişince yenileriz */
object VakitBildirim {
    const val CH = "vakit"; const val NO = 7710; const val IS = "com.humam.sade.VAKIT"
    var acik: Boolean get() = Db.flag("vakitBildirim"); set(v) { Db.setFlag("vakitBildirim", v) }

    /** Sıradaki vaktin adı, saati ve anı; ana ekrandaki vakit satırıyla aynı hesap */
    fun sirada(now: Long = System.currentTimeMillis()): Triple<String, String, Long>? = if (!Db.hasLocation) null else runCatching {
        val n = PrayerTimes.next(Db.lat, Db.lon, Db.offsets); Triple(n.name, PrayerTimes.hhmm(n.minuteOfDay), now - now % 60_000L + n.minutesLeft * 60_000L) }.getOrNull()

    /** Bildirimi ve bir sonraki yenilemeyi kurar. Elle silinen bildirim o vakit için geri getirilmez. [yeniden]: telefon açıldı ya da ayar değişti */
    fun kur(ctx: Context, yeniden: Boolean = false) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(ctx, 79, Intent(ctx, EzanReceiver::class.java).setAction(IS), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val s = if (acik) sirada() else null
        if (s == null) { am.cancel(pi); if (Db.flagStr("vakitAt").isNotEmpty()) { nm.cancel(NO); Db.setFlagStr("vakitAt", "") }; return }
        try { if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.third, pi) else am.setWindow(AlarmManager.RTC_WAKEUP, s.third, 60_000L, pi) }
        catch (_: SecurityException) { am.setWindow(AlarmManager.RTC_WAKEUP, s.third, 60_000L, pi) }
        val iz = "${s.first}${s.third}${Dil.kod}"; if (!yeniden && Db.flagStr("vakitAt") == iz) return
        if (!Reminders.canNotify(ctx)) return
        try { nm.notify(NO, yap(ctx, nm, s)); Db.setFlagStr("vakitAt", iz) } catch (_: SecurityException) { }
    }

    private fun yap(ctx: Context, nm: NotificationManager, s: Triple<String, String, Long>): Notification {
        // öncelik orta, ses yok: "sessiz" sayılan bildirimleri çoğu telefon kilit ekranında gizler
        nm.createNotificationChannel(NotificationChannel(CH, Dil.t("Sıradaki vakit"), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false); enableLights(false); setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        val ad = "${Dil.t(s.first)} ${s.second}"; val v = RemoteViews(ctx.packageName, R.layout.vakit_bildirim)
        v.setTextViewText(R.id.vakit_ad, ad)
        v.setChronometerCountDown(R.id.vakit_kalan, true); v.setChronometer(R.id.vakit_kalan, SystemClock.elapsedRealtime() + (s.third - System.currentTimeMillis()), Dil.t("%s kaldı"), true)
        val resim = runCatching { resim(ctx) }.getOrNull(); if (resim != null) v.setImageViewBitmap(R.id.vakit_resim, resim) else v.setViewVisibility(R.id.vakit_resim, View.GONE)
        return Notification.Builder(ctx, CH).setSmallIcon(R.drawable.ic_bell).setContentTitle(ad).setCustomContentView(v).setStyle(Notification.DecoratedCustomViewStyle())
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STATUS).setGroup(CH).setColor(Hz.ALTIN)
            // yenileme gecikirse eksiye saymasın
            .setTimeoutAfter(s.third - System.currentTimeMillis() + 10 * 60_000L)
            .setContentIntent(PendingIntent.getActivity(ctx, 80, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
    }

    /** Ahiret Yolum'un o vakitteki göğünden küçük bir parça */
    fun resim(ctx: Context): Bitmap { val n = (38 * ctx.resources.displayMetrics.density).toInt().coerceIn(38, 160); val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.clipPath(Path().apply { addRoundRect(0f, 0f, n.toFloat(), n.toFloat(), n * .26f, n * .26f, Path.Direction.CW) }); val k = n / 230f; c.scale(k, k); c.translate(-90f, -270f)
        Manzara(An.simdi()).arka(c, BahceHal(120, 30, gor = 0)); return b }
}
