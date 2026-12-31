package com.humam.sade

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Kendi ana ekranını kullananlar için küçük kutu: bugünkü süre ve sıradaki namaz. Dokununca uygulama açılır. Yarım saatte bir yenilenir. */
class AnaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { val b = goAsync(); val c = ctx.applicationContext
        Thread { runCatching { Db.init(c); m.updateAppWidget(ids, ciz(c)) }; b?.finish() }.start() }

    companion object {
        /** İki satır: süre ve vakit */
        fun yazi(ctx: Context): Pair<String, String> {
            val s = if (Usage.granted(ctx)) Usage.fmt(Usage.today(ctx).total) else "Sadece Telefon"
            val v = if (Db.hasLocation) PrayerTimes.next(Db.lat, Db.lon, Db.offsets).let { "${it.name} ${PrayerTimes.hhmm(it.minuteOfDay)}" } else "Dokun, aç"
            return Dil.t(s) to Dil.t(v) }
        fun ciz(ctx: Context) = RemoteViews(ctx.packageName, R.layout.ana_widget).apply { val (s, v) = yazi(ctx)
            setTextViewText(R.id.w_sure, s); setTextViewText(R.id.w_vakit, v); setTextViewText(R.id.w_ad, Dil.t(if (Usage.granted(ctx)) "Bugün telefonda" else "Bugün"))
            setOnClickPendingIntent(R.id.w_kok, PendingIntent.getActivity(ctx, 7840, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) }
        fun yenile(ctx: Context) { val c = ctx.applicationContext; runCatching { val m = AppWidgetManager.getInstance(c) ?: return; val k = ComponentName(c, AnaWidget::class.java); if (m.getAppWidgetIds(k).isEmpty()) return
            Thread { runCatching { m.updateAppWidget(k, ciz(c)) } }.start() } }
        /** Ana ekrana koymayı telefon sorar */
        fun ekle(a: android.app.Activity) { val m = AppWidgetManager.getInstance(a)
            if (m == null || !m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(ComponentName(a, AnaWidget::class.java), null, null)) a.toast("Ana ekranında boş yere basılı tut › Widget › Sadece Telefon") }
    }
}
