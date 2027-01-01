package com.humam.sade

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Kendi ana ekranını kullananların kutuları. Kutudan iş bitmez, namaz işaretlenmez: dokununca o bölüm açılır.
 * Her kutu bulunduğu boya göre çizilir: küçükken özet, sayfa boyundayken tamamı. Her birinin bir de "tam sayfa" girişi vardır.
 */
abstract class Kutu(private val w0: Int, private val h0: Int) : AppWidgetProvider() {
    /** w, h: kutunun boyu (dp) */
    abstract fun ciz(ctx: Context, w: Int = w0, h: Int = h0): RemoteViews
    /** Ağır okuma yapan arka planda çizilir; görev ve panolar ana iş parçacığında durur */
    open val agir = false
    fun guncelle(ctx: Context, m: AppWidgetManager, ids: IntArray, bitti: () -> Unit = {}) { val c = ctx.applicationContext
        val is_ = { for (id in ids) runCatching { val (w, h) = boy(m.getAppWidgetOptions(id)); m.updateAppWidget(id, ciz(c, w, h)) }; bitti() }
        runCatching { Db.init(c); Yol.init(c) }; if (agir) Thread(is_).start() else is_() }
    private fun boy(o: Bundle?): Pair<Int, Int> = (o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0).let { if (it > 0) it else w0 } to (o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0).let { if (it > 0) it else h0 }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { val b = if (agir) goAsync() else null; guncelle(ctx, m, ids) { b?.finish() } }
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: Bundle?) { val b = if (agir) goAsync() else null; guncelle(ctx, m, intArrayOf(id)) { b?.finish() } }

    companion object {
        /** Bu boydan uzun kutu "büyük" sayılır, ayrıntı gelir */
        const val BUYUK = 230
        fun git(ctx: Context, kod: Int, sayfa: Int, sec: String? = null): PendingIntent = PendingIntent.getActivity(ctx, kod, Kisayol.niyet(ctx, sayfa).apply { if (sec != null) putExtra(MainActivity.EXTRA_SEC, sec) }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun ad(k: String) = if (Ramazan.icinde && k == PrayerTimes.NAMES[4]) "İftar" else if (Ramazan.icinde && k == PrayerTimes.NAMES[0]) "Sahur sonu" else k
        /** "İkindi 15:24"; Ramazan'da iftar ve sahur adıyla */
        fun vakit(): String? = if (!Db.hasLocation) null else PrayerTimes.next(Db.lat, Db.lon, Db.offsets).let { Dil.t("${ad(it.name)} ${PrayerTimes.hhmm(it.minuteOfDay)}") }
        /** Günün altı vakti: ad, saat, sıradaki mi */
        fun vakitler(): List<Triple<String, String, Boolean>> { if (!Db.hasLocation) return emptyList(); val t = PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets); val n = PrayerTimes.next(Db.lat, Db.lon, Db.offsets).name
            return PrayerTimes.NAMES.mapIndexed { i, k -> Triple(Dil.t(ad(k)), PrayerTimes.hhmm(t[i]), k == n) } }
        fun satir(ctx: Context, sol: String, sag: String = "", renk: Int = 0xFFFFFFFF.toInt(), baslik: Boolean = false) = RemoteViews(ctx.packageName, if (baslik) R.layout.w_baslik else R.layout.w_satir).apply {
            setTextViewText(R.id.w_sol, sol); setTextColor(R.id.w_sol, renk); if (!baslik) { setTextViewText(R.id.w_sag, sag); setTextColor(R.id.w_sag, renk) } }
        fun liste(r: RemoteViews, l: List<RemoteViews>) { r.removeAllViews(R.id.w_liste); l.forEach { r.addView(R.id.w_liste, it) }; r.setViewVisibility(R.id.w_liste, if (l.isEmpty()) View.GONE else View.VISIBLE) }
        fun yuvarla(b: Bitmap, r: Float): Bitmap { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
            Canvas(o).drawRoundRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP) }); return o }
        /** dp → resim pikseli; büyük kutuda sistemin resim sınırına takılmasın */
        fun olcek(ctx: Context, w: Int, h: Int): Float = minOf(ctx.resources.displayMetrics.density, 1000f / w, 1900f / h)
        const val GRI = 0xFFA7AFB7.toInt()
    }
}

open class YolWidget @JvmOverloads constructor(w: Int = 200, h: Int = 110) : Kutu(w, h) {
    override fun ciz(ctx: Context, w: Int, h: Int) = RemoteViews(ctx.packageName, R.layout.yol_widget).apply { Yol.init(ctx)
        setTextViewText(R.id.w_ad, Dil.t("Ahiret Yolum")); setTextViewText(R.id.w_vakit, vakit() ?: Dil.t("Dokun, aç"))
        liste(this, if (h < BUYUK) emptyList() else vakitler().map { (ad, s, sira) -> satir(ctx, ad, s, if (sira) 0xFFF0C987.toInt() else 0xFFF3EBDD.toInt()) })
        runCatching { setImageViewBitmap(R.id.w_resim, resim(ctx, w, h)) }; setOnClickPendingIntent(R.id.w_kok, git(ctx, 7841, MainActivity.P_YOL)) }
    companion object { private var iz = ""; private var son: Bitmap? = null
        /** Vaktin manzarası, kutunun biçiminde; vakit ya da boy değişince yeniden çizilir */
        fun resim(c: Context, w: Int, h: Int): Bitmap { val v = Vakit.simdi(); val k = "$v/$w/$h"; son?.let { if (iz == k) return it }
            val o = olcek(c, w, h); val en = maxOf(w * o, h * o / 2.15f).toInt(); val t = BahceView(c).resim(en, (en * 2.15f).toInt(), v, 1f)
            val bw = (w * o).toInt().coerceAtMost(t.width); val bh = (h * o).toInt().coerceAtMost(t.height)
            val b = Bitmap.createBitmap(t, (t.width - bw) / 2, (t.height - bh) / 2, bw, bh).copy(Bitmap.Config.ARGB_8888, true); val y0 = bh * if (h < BUYUK) .4f else .3f
            Canvas(b).drawRect(0f, y0, bw.toFloat(), bh.toFloat(), Paint().apply { shader = android.graphics.LinearGradient(0f, y0, 0f, bh.toFloat(), 0, 0xC8000000.toInt(), android.graphics.Shader.TileMode.CLAMP) })
            return yuvarla(b, 22 * o).also { son = it; iz = k } } }
}

open class GorevWidget @JvmOverloads constructor(w: Int = 200, h: Int = 190) : Kutu(w, h) {
    override fun ciz(ctx: Context, w: Int, h: Int) = RemoteViews(ctx.packageName, R.layout.gorev_widget).apply { Goals.load(ctx)
        val l = Goals.today().filter { !it.done }; setTextViewText(R.id.w_ad, Dil.t("Bugün") + if (l.isEmpty()) "" else "  ${l.size}"); setTextViewText(R.id.w_ekle, Dil.t("+  Ekle"))
        val yer = ((h - 78) / 34).coerceIn(1, 24); val s = ArrayList<RemoteViews>(); var is_ = 0; var toplam = l.size
        if (l.isEmpty()) s += satir(ctx, Dil.t("Bugün için iş yok"), renk = GRI) else for (t in l) { s += satir(ctx, t.text); is_++ }
        // büyük kutuda bütün gruplar
        if (h >= 300) for (g in Goals.groups) { val x = g.tasks.filter { !it.done && !it.archived && !it.isToday && !it.bekliyor }; if (x.isEmpty()) continue; toplam += x.size; if (s.size + 2 > yer) continue
            s += satir(ctx, g.name, renk = GRI, baslik = true); for (t in x) { s += satir(ctx, t.text); is_++ } }
        if (s.size > yer) { val sigan = s.take(yer - 1); liste(this, sigan + satir(ctx, Dil.t("Devamı uygulamada"), renk = GRI)) } else liste(this, s)
        setOnClickPendingIntent(R.id.w_kok, git(ctx, 7842, MainActivity.P_TASKS)); setOnClickPendingIntent(R.id.w_ekle, git(ctx, 7843, MainActivity.P_TASKS, "ekle")) }
}

open class PanoWidget @JvmOverloads constructor(w: Int = 150, h: Int = 150) : Kutu(w, h) {
    override fun ciz(ctx: Context, w: Int, h: Int) = RemoteViews(ctx.packageName, R.layout.pano_widget).apply { Boards.load(ctx)
        val b = Boards.list.firstOrNull { "${it.id}" == Db.flagStr("panoSon") } ?: Boards.list.firstOrNull()
        setTextViewText(R.id.w_ad, b?.name?.ifBlank { null } ?: Dil.t("Pano"))
        setViewVisibility(R.id.w_ad, if (h < BUYUK || b == null) View.VISIBLE else View.GONE)   // büyükte ad panonun köşesini örtmesin
        if (b != null) runCatching { setImageViewBitmap(R.id.w_resim, resim(ctx, b, w, h)) }
        setOnClickPendingIntent(R.id.w_kok, git(ctx, 7844, MainActivity.P_PANO, b?.let { "pano:${it.id}" })) }
    companion object {
        /** Panonun tamamı kutuya sığar: hiçbir kenarı kesilmez, kalan yer panonun kendi zeminidir */
        fun alan(b: Board, w: Int, h: Int): RectF { val a = Boards.exportArea(b); val oran = h / w.toFloat(); val en = maxOf(a.width(), a.height() / oran); val bos = (en - a.width()) / 2
            return RectF(a.left - bos, a.top, a.left - bos + en, a.top + en * oran) }
        fun resim(ctx: Context, b: Board, w: Int, h: Int): Bitmap { val o = olcek(ctx, w, h); return yuvarla(Boards.render(ctx, b, alan(b, w, h), (maxOf(w, h) * o).toInt()), 22 * o) } }
}

open class KuranWidget @JvmOverloads constructor(w: Int = 150, h: Int = 80) : Kutu(w, h) {
    override val agir = true
    override fun ciz(ctx: Context, w: Int, h: Int) = RemoteViews(ctx.packageName, R.layout.kuran_widget).apply { Yol.init(ctx)
        // Kur'an hatmi başlamamış, meal okunuyorsa kaldığı yer mealdedir
        val meal = Yol.num("hatimPage", 0) == 0 && Yol.num("hatimMPage", 0) > 0; val s = (Yol.num(if (meal) "hatimMPage" else "hatimPage", 0) + 1).coerceIn(1, 604)
        val sure = runCatching { val g = ctx.assets.open("quran/page.txt").bufferedReader().useLines { it.drop(s - 1).first().trim().toInt() }; Quran.sureOf(g).ad }.getOrDefault("Kur'an")
        setTextViewText(R.id.w_ad, Dil.t(if (meal) "Meal · kaldığın yer" else "Kur'an · kaldığın yer")); setTextViewText(R.id.w_vakit, Dil.t("$s. sayfa")); setTextViewText(R.id.w_sure, sure)
        val r = if (h >= BUYUK && w >= 180) runCatching { resim(ctx, s, meal, sure, w, h) }.getOrNull() else null
        setViewVisibility(R.id.w_resim, if (r == null) View.GONE else View.VISIBLE); setViewVisibility(R.id.w_yazi, if (r == null) View.VISIBLE else View.GONE)
        if (r != null) { setImageViewBitmap(R.id.w_resim, r); setContentDescription(R.id.w_resim, "$sure, ${Dil.t("$s. sayfa")}") }
        setOnClickPendingIntent(R.id.w_kok, git(ctx, if (meal) 7846 else 7845, MainActivity.P_KURAN, if (meal) "meal" else null)) }
    companion object {
        /** Sayfanın metni: ayetler uygulamadaki mushaf metninden, harfiyen; sure başında adı ve besmele */
        fun metin(s: Int, meal: Boolean): CharSequence { val sb = SpannableStringBuilder(); val acc = 0xFFD0A257.toInt()
            fun orta(t: String, renk: Boolean) { if (sb.isNotEmpty() && sb.last() != '\n') sb.append("\n"); val a = sb.length; sb.append(t).append("\n"); sb.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), a, sb.length, 0); if (renk) sb.setSpan(ForegroundColorSpan(acc), a, sb.length, 0) }
            for (g in Quran.pageFirst(s)..Quran.pageLast(s)) { val u = Quran.sureOf(g); val n = g - u.start + 1
                if (n == 1) { orta(if (meal) u.ad else "سُورَةُ " + u.arName, true); if (!meal && u.no != 1 && u.no != 9) orta(QuranText.BESMELE, false) }
                if (meal) { val a = sb.length; sb.append("$n "); sb.setSpan(ForegroundColorSpan(acc), a, sb.length, 0); sb.append(Quran.tr[g]).append(" ") }
                else { sb.append(Quran.ar[g]).append(" "); val a = sb.length; sb.append("﴿${Quran.arDigits(n)}﴾"); sb.setSpan(ForegroundColorSpan(acc), a, sb.length, 0); sb.append(" ") } }
            return sb }
        /** Sayfanın tamamı sığana kadar yazı küçülür; kesilmez */
        fun resim(ctx: Context, s: Int, meal: Boolean, sure: String, w: Int, h: Int): Bitmap { Quran.load(ctx); val o = olcek(ctx, w, h); val bw = (w * o).toInt(); val bh = (h * o).toInt(); val k = 16 * o; val ust = 40 * o
            val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawRoundRect(0f, 0f, bw.toFloat(), bh.toFloat(), 22 * o, 22 * o, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF141618.toInt() })
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GRI; textSize = 12.5f * o }; c.drawText(sure, k, 27 * o, bp); bp.textAlign = Paint.Align.RIGHT; c.drawText(Dil.t("$s. sayfa"), bw - k, 27 * o, bp)
            val m = metin(s, meal); val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1EEE6.toInt(); if (!meal) Quran.font?.let { typeface = it } }
            var boy = if (meal) 19f else 27f; var l: StaticLayout
            while (true) { p.textSize = boy * o
                l = StaticLayout.Builder.obtain(m, 0, m.length, p, (bw - 2 * k).toInt()).setTextDirection(if (meal) android.text.TextDirectionHeuristics.LTR else android.text.TextDirectionHeuristics.RTL).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, if (meal) 1.2f else 1f).setIncludePad(!meal).apply { if (!meal) setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD) }.build()
                if (l.height <= bh - ust - k * .6f || boy <= 5f) break; boy -= .5f }
            c.translate(k, ust + ((bh - ust - k * .6f - l.height) / 2).coerceAtLeast(0f)); l.draw(c); return b } }
}

/** Bugünkü süre ve sıradaki namaz; büyüyünce en çok kullanılanlar. Yarım saatte bir yenilenir. */
open class AnaWidget @JvmOverloads constructor(w: Int = 150, h: Int = 100) : Kutu(w, h) {
    override val agir = true
    override fun ciz(ctx: Context, w: Int, h: Int) = RemoteViews(ctx.packageName, R.layout.ana_widget).apply { val izin = Usage.granted(ctx); val t = if (izin) Usage.today(ctx) else null
        setTextViewText(R.id.w_sure, Dil.t(t?.let { Usage.fmt(it.total) } ?: "Sadece Telefon")); setTextViewText(R.id.w_vakit, vakit() ?: Dil.t("Dokun, aç")); setTextViewText(R.id.w_ad, Dil.t(if (izin) "Bugün telefonda" else "Bugün"))
        liste(this, if (h < BUYUK || t == null) emptyList() else t.perApp.entries.filter { it.value >= 60_000 && it.key != ctx.packageName }.sortedByDescending { it.value }.take(((h - 130) / 34).coerceIn(1, 12)).map { satir(ctx, Apps.labelOf(ctx, it.key), Dil.t(Usage.fmt(it.value))) })
        setOnClickPendingIntent(R.id.w_kok, PendingIntent.getActivity(ctx, 7840, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) }
}

// telefonun widget listesinde hazır "tam sayfa" girişleri
class YolTam : YolWidget(330, 560)
class GorevTam : GorevWidget(330, 560)
class PanoTam : PanoWidget(330, 560)
class KuranTam : KuranWidget(330, 560)
class AnaTam : AnaWidget(330, 560)

object Widgetler {
    class W(val ad: String, val kucuk: Class<out Kutu>, val sayfa: Class<out Kutu>)
    val LISTE = listOf(W("Ahiret Yolum · bahçe ve namaz vakti", YolWidget::class.java, YolTam::class.java), W("Görevler · bugünün işleri", GorevWidget::class.java, GorevTam::class.java), W("Pano · son panon", PanoWidget::class.java, PanoTam::class.java),
        W("Kur'an · kaldığın yer", KuranWidget::class.java, KuranTam::class.java), W("Süre · bugün telefonda", AnaWidget::class.java, AnaTam::class.java))
    /** Ana ekranda duranlar tazelenir (uygulamadan çıkarken) */
    fun yenile(ctx: Context) { val c = ctx.applicationContext
        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { val m = AppWidgetManager.getInstance(c) ?: return@runCatching
            for (k in LISTE.flatMap { listOf(it.kucuk, it.sayfa) }) { val ids = m.getAppWidgetIds(ComponentName(c, k)); if (ids.isNotEmpty()) k.getDeclaredConstructor().newInstance().guncelle(c, m, ids) } } } }
    fun ekle(a: android.app.Activity) = a.choose("Hangi kutu?", LISTE.map { it.ad }) { i -> a.choose("Ne boyda?\nEkledikten sonra basılı tutup kenarından çekerek de büyütebilirsin.", listOf("Küçük", "Tam sayfa")) { b -> val m = AppWidgetManager.getInstance(a)
        val k = ComponentName(a, if (b == 0) LISTE[i].kucuk else LISTE[i].sayfa); val once = runCatching { m.getAppWidgetIds(k).size }.getOrDefault(0)
        if (m == null || !m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(k, null, null)) a.toast("Ana ekranında boş yere basılı tut › Widget › Sadece Telefon") else Kisayol.oldu(a) { m.getAppWidgetIds(k).size > once } } }
}
