package com.humam.sade

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews

/** Kendi ana ekranını kullananların kutuları. Kutudan iş bitmez, namaz işaretlenmez: dokununca o bölüm açılır. */
abstract class Kutu : AppWidgetProvider() {
    abstract fun ciz(ctx: Context): RemoteViews
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { val c = ctx.applicationContext; runCatching { Db.init(c); m.updateAppWidget(ids, ciz(c)) } }
    companion object {
        fun git(ctx: Context, kod: Int, sayfa: Int, sec: String? = null): PendingIntent = PendingIntent.getActivity(ctx, kod, Kisayol.niyet(ctx, sayfa).apply { if (sec != null) putExtra(MainActivity.EXTRA_SEC, sec) }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        /** "İkindi 15:24"; Ramazan'da iftar ve sahur adıyla */
        fun vakit(): String? = if (!Db.hasLocation) null else PrayerTimes.next(Db.lat, Db.lon, Db.offsets).let { n -> val ram = Ramazan.icinde
            Dil.t((if (ram && n.name == PrayerTimes.NAMES[4]) "İftar" else if (ram && n.name == PrayerTimes.NAMES[0]) "Sahur sonu" else n.name) + " " + PrayerTimes.hhmm(n.minuteOfDay)) }
    }
}

class YolWidget : Kutu() {
    override fun ciz(ctx: Context) = RemoteViews(ctx.packageName, R.layout.yol_widget).apply { Yol.init(ctx)
        setTextViewText(R.id.w_ad, Dil.t("Ahiret Yolum")); setTextViewText(R.id.w_vakit, vakit() ?: Dil.t("Dokun, aç"))
        runCatching { setImageViewBitmap(R.id.w_resim, resim(ctx)) }; setOnClickPendingIntent(R.id.w_kok, git(ctx, 7841, MainActivity.P_YOL)) }
    companion object { private var iz = -1; private var son: Bitmap? = null; private var k: Bitmap? = null
        /** Vaktin manzarası; vakit değişince yeniden çizilir */
        fun resim(c: Context): Bitmap { val v = Vakit.simdi(); son?.let { if (iz == v) return it }
            val t = BahceView(c).resim(600, 1290, v, 1f); val b = Bitmap.createBitmap(t, 0, 440, 600, 400); android.graphics.Canvas(b.copy(Bitmap.Config.ARGB_8888, true).also { k = it }).drawRect(0f, 180f, 600f, 400f, android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 180f, 0f, 400f, 0, 0xB0000000.toInt(), android.graphics.Shader.TileMode.CLAMP) }); return yuvarla(k!!, 48f).also { son = it; iz = v } }
        fun yuvarla(b: Bitmap, r: Float): Bitmap { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(o).drawRoundRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), r, r, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP) }); return o } }
}

class GorevWidget : Kutu() {
    override fun ciz(ctx: Context) = RemoteViews(ctx.packageName, R.layout.gorev_widget).apply { Goals.load(ctx)
        val l = Goals.today().filter { !it.done }; val yer = intArrayOf(R.id.w_is1, R.id.w_is2, R.id.w_is3, R.id.w_is4, R.id.w_is5)
        setTextViewText(R.id.w_ad, Dil.t("Bugün") + if (l.isEmpty()) "" else "  ${l.size}"); setTextViewText(R.id.w_ekle, Dil.t("+  Ekle"))
        yer.forEachIndexed { i, id -> val s = if (l.isEmpty() && i == 0) Dil.t("Bugün için iş yok") else if (i == 4 && l.size > 5) Dil.t("+${l.size - 4} iş daha") else l.getOrNull(i)?.text
            setViewVisibility(id, if (s == null) View.GONE else View.VISIBLE); setTextViewText(id, s ?: "") }
        setOnClickPendingIntent(R.id.w_kok, git(ctx, 7842, MainActivity.P_TASKS)); setOnClickPendingIntent(R.id.w_ekle, git(ctx, 7843, MainActivity.P_TASKS, "ekle")) }
}

class PanoWidget : Kutu() {
    override fun ciz(ctx: Context) = RemoteViews(ctx.packageName, R.layout.pano_widget).apply { Boards.load(ctx)
        val b = Boards.list.firstOrNull { "${it.id}" == Db.flagStr("panoSon") } ?: Boards.list.firstOrNull()
        setTextViewText(R.id.w_ad, b?.name?.ifBlank { null } ?: Dil.t("Pano"))
        if (b != null) runCatching { setImageViewBitmap(R.id.w_resim, YolWidget.yuvarla(Boards.thumbnail(ctx, b, 480, 480), 48f)) }
        setOnClickPendingIntent(R.id.w_kok, git(ctx, 7844, MainActivity.P_PANO, b?.let { "pano:${it.id}" })) }
}

class KuranWidget : Kutu() {
    override fun ciz(ctx: Context) = RemoteViews(ctx.packageName, R.layout.kuran_widget).apply { Yol.init(ctx); val s = (Yol.num("hatimPage", 0) + 1).coerceIn(1, 604)
        setTextViewText(R.id.w_ad, Dil.t("Kur'an · kaldığın yer")); setTextViewText(R.id.w_vakit, Dil.t("$s. sayfa"))
        setTextViewText(R.id.w_sure, runCatching { val g = ctx.assets.open("quran/page.txt").bufferedReader().useLines { it.drop(s - 1).first().trim().toInt() }; Quran.sureOf(g).ad }.getOrDefault("Kur'an"))
        setOnClickPendingIntent(R.id.w_kok, git(ctx, 7845, MainActivity.P_KURAN)) }
}

object Widgetler {
    val LISTE = listOf("Ahiret Yolum · bahçe ve namaz vakti" to YolWidget::class.java, "Görevler · bugünün işleri" to GorevWidget::class.java, "Pano · son panon" to PanoWidget::class.java,
        "Kur'an · kaldığın yer" to KuranWidget::class.java, "Süre · bugün telefonda" to AnaWidget::class.java)
    /** Ana ekranda duranlar tazelenir (uygulamadan çıkarken) */
    fun yenile(ctx: Context) { val c = ctx.applicationContext; AnaWidget.yenile(c)
        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { val m = AppWidgetManager.getInstance(c) ?: return@runCatching
            for (k in listOf(YolWidget(), GorevWidget(), PanoWidget(), KuranWidget())) { val n = ComponentName(c, k.javaClass); if (m.getAppWidgetIds(n).isNotEmpty()) runCatching { m.updateAppWidget(n, k.ciz(c)) } } } } }
    fun ekle(a: android.app.Activity) = a.choose("Hangi kutu?", LISTE.map { it.first }) { i -> val m = AppWidgetManager.getInstance(a)
        if (m == null || !m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(ComponentName(a, LISTE[i].second), null, null)) a.toast("Ana ekranında boş yere basılı tut › Widget › Sadece Telefon") }
}
