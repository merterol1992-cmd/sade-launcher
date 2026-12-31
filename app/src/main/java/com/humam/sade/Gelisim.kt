package com.humam.sade

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Gelişim haritası: son 4 haftanın ölçüsü köşelere yayılır, kesikli çizgi önceki 4 haftadır. Kişi yalnız kendisiyle kıyaslanır.
 * Puan ve yüzde yazılmaz; namaz ve zikir köşe değildir. Verisi olmayan köşe kendiliğinden görünmez, kişi istediğini gizler ya da gösterir.
 */
object Gelisim {
    const val PENCERE = 28
    /** [olcu] ve [once]: 0..1 köşenin uzaklığı, null ölçülemedi. [soz]: köşeye dokununca */
    class Kose(val k: String, val ad: String, val olcu: Float?, val once: Float?, val soz: String) {
        /** Önceki 4 haftaya göre; geçmiş yetersizse boş */
        val yon: String get() = if (olcu == null || once == null) "" else if (olcu > once + .04f) "Önceki 4 haftaya göre büyüdü" else if (olcu < once - .04f) "Önceki 4 haftaya göre küçüldü" else "Önceki 4 haftayla aynı yerde" }
    class Harita(val koseler: List<Kose>, val gun: Int, val onceVar: Boolean, val at: Long)

    val ADLAR = listOf("odak" to "Odak", "uyku" to "Uyku", "irade" to "İrade", "okuma" to "Okuma", "ogrenme" to "Öğrenme", "is" to "İş", "bag" to "Bağ", "spor" to "Spor")

    // ---- hangi köşeler görünür: "1" hep, "0" hiç, boş: verisi varsa
    private fun secim(k: String) = Db.flagStr("gelKose_$k")
    fun goster(k: String, v: Boolean) = Db.setFlagStr("gelKose_$k", if (v) "1" else "0")
    fun gorunen(h: Harita): List<Kose> = h.koseler.filter { when (secim(it.k)) { "1" -> true; "0" -> false; else -> it.olcu != null || it.once != null } }

    private class Pencere4(val gunler: List<Gunluk.Day>, val log: List<org.json.JSONObject>, val yol: List<org.json.JSONObject>, val anahtar: Set<String>, val yolAnahtar: Set<String>) {
        /** İlk kayıttan bu yana geçen gün: yeni başlayan eksik günleri yüzünden küçük görünmesin */
        val dolu: Int = (log.indices.lastOrNull { log[it].length() > 0 || yol[it].length() > 0 || gunler.any { g -> !g.empty && g.back % PENCERE == it } } ?: -1) + 1
        fun l(vararg f: String) = log.sumOf { o -> f.sumOf { o.optInt(it) } }
        fun y(vararg f: String) = yol.sumOf { o -> f.sumOf { o.optInt(it) } }
    }

    /** Arka planda çağrılır; [biten]: biten işlerin günleri (görev listesi ana iş parçacığında okunur) */
    fun hesapla(ctx: Context, biten: List<String>, gorusme: List<String>): Harita {
        fun pencere(n: Int): Pencere4 { val b = (n * PENCERE until (n + 1) * PENCERE).toList()
            return Pencere4(b.filter { it > 0 }.mapNotNull { Gunluk.stored(ctx, it) }.filter { !it.empty }, b.map { Db.logDay(Gunluk.keyOf(Gunluk.start(it))) }, b.map { Yol.day(Yol.dayKey(it)) },
                b.map { Gunluk.keyOf(Gunluk.start(it)) }.toSet(), b.map { Yol.dayKey(it) }.toSet()) }
        val p = pencere(0); val q = pencere(1); val onceVar = q.dolu >= PENCERE / 2
        val oyala = setOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME)
        /** Günlük ortalaması hedefe oranla; köşe başta hızlı, sona doğru yavaş uzar */
        fun oran(top: Int, w: Pencere4, gunluk: Float) = min(1f, top / maxOf(w.dolu, 7).toFloat() / gunluk).pow(.7f)
        fun kose(k: String, a: Float?, b: Float?, soz: String) = Kose(k, ADLAR.first { it.first == k }.second, a, if (onceVar) b else null, soz)
        fun sayi(k: String, x: Int, y: Int, gunluk: Float, soz: (Int) -> String) =
            kose(k, if (x > 0 || y > 0) oran(x, p, gunluk) else null, if (y > 0) oran(y, q, gunluk) else null, soz(x) + if (onceVar) "\n" + Dil.t("Önceki 4 haftada $y.") else "")

        fun odakMs(w: Pencere4) = if (w.gunler.size < 3) null else w.gunler.sumOf { g -> g.kindHours.filterKeys { it in oyala }.values.sumOf { it.sum() } } / w.gunler.size
        fun odak(ms: Long?): Float? = ms?.let { val x = it / 60_000f / Db.dailyGoal; (if (x <= 1f) 1f - .2f * ((x - .5f) / .5f).coerceIn(0f, 1f) else .8f - .2f * (x - 1f)).coerceIn(.06f, 1f) }
        val o1 = odakMs(p); val o2 = odakMs(q)
        val odakSoz = if (o1 == null) "Birkaç günlük kullanımla ölçülür." else Dil.t("Sosyal medya, video ve oyun günde ortalama ${Usage.fmt(o1)}.") + (if (onceVar && o2 != null) "\n" + Dil.t("Önceki 4 haftada ${Usage.fmt(o2)}.") else "") +
            "\n" + Dil.t("Günde ${p.gunler.sumOf { it.unlocks } / p.gunler.size} kez kilit açtın, 4 haftada ${p.l("reels")} kısa video izledin, planını ${p.l("loosen", "planLoose", "acil", "kapiAcil", "ltDevam", "nightDevam")} kez esnettin.")

        val s = if (Smart.current != null) runCatching { Smart.profile }.getOrNull() else null; val saat = if (s != null) generateSequence((s.sleep + 59) / 60 % 24) { (it + 1) % 24 }.takeWhile { it != s.wake / 60 % 24 }.take(12).toList() else listOf(0, 1, 2, 3, 4)
        fun sakinGece(w: Pencere4) = w.gunler.count { g -> g.kindHours.filterKeys { it in oyala }.values.sumOf { h -> saat.sumOf { h[it] } } < 5 * 60_000L }
        fun uyku(w: Pencere4) = if (w.gunler.size < 3) null else (sakinGece(w) / w.gunler.size.toFloat()).coerceAtLeast(.06f)

        fun vaz(w: Pencere4) = w.l("cancel", "kapiCancel")
        fun irade(w: Pencere4): Float? { val c = vaz(w); val t = c + w.l("open"); return if (t < 8) null else min(1f, c / t.toFloat() / .5f).pow(.8f).coerceAtLeast(.06f) }

        val sayfa = (listOf("kuran" to Yol.kuranGoal, "meal" to Yol.mealGoal, "kitap" to Yol.kitapGoal).filter { Yol.on(it.first) }.sumOf { it.second }).coerceIn(3, 40).toFloat()
        return Harita(listOf(
            kose("odak", odak(o1), odak(o2), odakSoz),
            kose("uyku", uyku(p), uyku(q), if (p.gunler.size < 3) "Birkaç günlük kullanımla ölçülür." else Dil.t("${p.gunler.size} gecenin ${sakinGece(p)} tanesinde uyku saatinde oyalanmadın.") + if (onceVar && q.gunler.size >= 3) "\n" + Dil.t("Önceki 4 haftada ${q.gunler.size} gecenin ${sakinGece(q)} tanesi.") else ""),
            kose("irade", irade(p), irade(q), Dil.t("Bekleme ekranında ${vaz(p)} kez vazgeçtin, ${p.l("open")} kez girdin.") + if (onceVar) "\n" + Dil.t("Önceki 4 haftada ${vaz(q)} kez vazgeçtin.") else ""),
            sayi("okuma", p.y("kuran", "meal", "kitap"), q.y("kuran", "meal", "kitap"), sayfa) { Dil.t("$it sayfa okudun.") },
            sayi("ogrenme", p.l("kart", "kartSerbest"), q.l("kart", "kartSerbest"), 15f) { Dil.t("$it kart tekrar ettin.") + p.l("kartYeni").let { y -> if (y > 0) " " + Dil.t("$y yeni kart öğrendin.") else "" } },
            sayi("is", biten.count { it in p.anahtar }, biten.count { it in q.anahtar }, 1f) { Dil.t("$it iş bitirdin.") },
            sayi("bag", maxOf(p.l("bag"), gorusme.count { it in p.yolAnahtar }), maxOf(q.l("bag"), gorusme.count { it in q.yolAnahtar }), 8f / PENCERE) { Dil.t("$it kişiyle görüştün.") },
            sayi("spor", p.yol.count { it.optBoolean("spor") }, q.yol.count { it.optBoolean("spor") }, Yol.sporGoal.coerceAtLeast(1) / 7f) { Dil.t("$it gün spor yaptın.") }
        ), p.dolu, onceVar, System.currentTimeMillis())
    }

    private var son: Harita? = null; private var yukleniyor = false
    fun unut() { son = null }
    private fun getir(a: Activity, hazir: () -> Unit): Harita? { val h = son
        if ((h == null || System.currentTimeMillis() - h.at > 60_000) && !yukleniyor) { yukleniyor = true; Goals.load(a); Yol.init(a)
            val biten = Yapilan.hepsi().map { it.gun }; val gorusme = Yol.people().map { it.last }; val app = a.applicationContext
            Thread { val n = runCatching { hesapla(app, biten, gorusme) }.getOrNull(); android.os.Handler(android.os.Looper.getMainLooper()).post { yukleniyor = false; if (n != null) { son = n; hazir() } } }.start() }
        return h }

    /** Önceki 4 haftaya göre en çok büyüyen köşenin adı; belirgin büyüyen yoksa hiç çağrılmaz */
    fun enCok(h: Harita): Kose? = if (!h.onceVar) null else gorunen(h).filter { it.olcu != null && it.once != null && it.olcu > it.once + .04f }.maxByOrNull { it.olcu!! - it.once!! }
    fun buyuyen(a: Activity, soyle: (String) -> Unit) { fun de(h: Harita?) { h?.let { enCok(it) }?.let { soyle(Dil.t(it.ad)) } }
        de(getir(a) { de(son) }) }

    private var secili = ""; private var buyudu = ""
    fun ciz(a: Activity, c: LinearLayout, reload: () -> Unit) { val yer = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; c.addView(yer, LinearLayout.LayoutParams(-1, -2))
        fun yaz(h: Harita?) { yer.removeAllViews()
            if (h == null) { yer.addView(a.label("Hesaplanıyor…", 14f, Look.dim)); return }
            val l = gorunen(h)
            if (l.size < 3) yer.addView(a.label("Harita kullandıkça şekillenir. En az üç köşe ölçülünce burada görünür.", 15f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, a.dp(4), 0, a.dp(6)) })
            else { val x = l.firstOrNull { it.k == secili }
                yer.addView(HaritaView(a, l.map { Dil.t(it.ad) }, l.map { it.olcu ?: 0f }, if (h.onceVar) l.map { it.once ?: 0f } else null, l.indexOf(x), buyudu != Db.today()) { i -> a.buzz(); secili = if (secili == l[i].k) "" else l[i].k; yaz(son) }
                    .apply { contentDescription = Dil.t("Gelişim haritası") + ": " + l.joinToString { Dil.t(it.ad) + ", " + Dil.t(it.soz) } }, LinearLayout.LayoutParams(-1, a.dp(280))); buyudu = Db.today()
                if (x != null) { yer.addView(a.label(x.ad, 17f).apply { setPadding(0, a.dp(6), 0, 0) }); if (x.yon.isNotEmpty()) yer.addView(a.label(x.yon, 15f, Look.accent).apply { setPadding(0, a.dp(3), 0, 0) }); yer.addView(a.label(x.soz, 15f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(3), 0, 0) })
                    yer.addView(a.label("Bu köşeyi gösterme", 14f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(46); setOnClickListener { a.buzz(); goster(x.k, false); secili = ""; a.toast("Gizlendi · Köşeleri seç'ten geri açılır"); yaz(son) } }) }
                else yer.addView(a.label(if (h.onceVar) "Dolu alan son 4 haftan, kesikli çizgi ondan önceki 4 haftan. Dolu alan çizginin dışına taştıysa gelişmişsin." else "Son 4 haftana göre. Yaptıkça köşeler uzar; geçmiş biriktikçe önceki hâlin kesikli çizgiyle görünür.", 13f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, a.dp(4), 0, 0) }) }
            yer.addView(LinearLayout(a).apply { for ((ad, is_) in listOf<Pair<String, () -> Unit>>("Nasıl okunur?  ›" to { AnlatimActivity.open(a, "gelisim") }, "Köşeleri seç  ›" to { sec(a, h) { yaz(son) } }))
                addView(a.label(ad, 14f, Look.gray).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(46); setPadding(0, 0, a.dp(26), 0); setOnClickListener { a.buzz(); is_() } }) }) }
        yaz(getir(a) { if (!a.isFinishing && yer.isAttachedToWindow) yaz(son) }) }

    private fun sec(a: Activity, h: Harita, bitti: () -> Unit) { val acik = gorunen(h).map { it.k }.toSet(); val v = BooleanArray(h.koseler.size) { h.koseler[it].k in acik }
        Pencere(a).setTitle("Haritada hangi köşeler olsun?").setMultiChoiceItems(h.koseler.map { Dil.t(it.ad) + if (it.olcu == null) " · " + Dil.t("henüz veri yok") else "" }.toTypedArray(), v) { _, i, s -> v[i] = s }
            .setNegativeButton("Vazgeç", null).setPositiveButton("Tamam") { _, _ -> h.koseler.forEachIndexed { i, k -> if (v[i] != (k.k in acik)) goster(k.k, v[i]) }; secili = ""; bitti() }.show() }
}

/** Köşeleri kişiye göre değişen harita: dolu alan şimdiki, kesikli çizgi önceki hâli */
class HaritaView(ctx: Context, private val ad: List<String>, private val v: List<Float>, private val once: List<Float>?, private val secili: Int, buyu: Boolean, private val sec: (Int) -> Unit) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val cizgi = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeWidth = d }
    private val dolu = Paint(Paint.ANTI_ALIAS_FLAG)
    private val yazi = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13.5f * resources.displayMetrics.scaledDensity }
    private val yol = Path(); private var u = 1f
    init { if (buyu && ValueAnimator.areAnimatorsEnabled()) { u = 0f; ValueAnimator.ofFloat(0f, 1f).apply { duration = 900; interpolator = android.view.animation.DecelerateInterpolator(); addUpdateListener { u = it.animatedValue as Float; invalidate() }; start() } } }

    /** Harita, en uzun köşe adı sığdığı kadar büyür */
    private var r = 0f
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { r = height / 2f - 32 * d
        for (i in ad.indices) { val cs = Math.abs(cos(aci(i))).toFloat(); if (cs > .2f) r = min(r, (w / 2f - min(yazi.measureText(ad[i]), 74 * d) - 11 * d) / cs) } }
    private fun aci(i: Int) = -PI / 2 + 2 * PI * i / ad.size
    private fun x(i: Int, k: Float) = width / 2f + (r * k * cos(aci(i))).toFloat()
    private fun y(i: Int, k: Float) = height / 2f + (r * k * sin(aci(i))).toFloat()
    private fun sekil(k: (Int) -> Float) { yol.rewind(); for (i in ad.indices) { val a = k(i); if (i == 0) yol.moveTo(x(i, a), y(i, a)) else yol.lineTo(x(i, a), y(i, a)) }; yol.close() }

    override fun onDraw(c: Canvas) { if (r <= 0) return
        cizgi.pathEffect = null; cizgi.strokeWidth = d; cizgi.color = Look.cardStroke
        for (h in 1..4) { sekil { h / 4f }; c.drawPath(yol, cizgi) }
        for (i in ad.indices) c.drawLine(width / 2f, height / 2f, x(i, 1f), y(i, 1f), cizgi)
        if (once != null) { cizgi.color = Look.gray; cizgi.strokeWidth = 1.4f * d; cizgi.pathEffect = DashPathEffect(floatArrayOf(5 * d, 4 * d), 0f); sekil { maxOf(once[it], .06f) }; c.drawPath(yol, cizgi); cizgi.pathEffect = null }
        val renk = Look.accent; sekil { (maxOf(v[it], .06f)) * u }
        dolu.color = Color.argb(70, Color.red(renk), Color.green(renk), Color.blue(renk)); c.drawPath(yol, dolu)
        cizgi.color = renk; cizgi.strokeWidth = 2.2f * d; c.drawPath(yol, cizgi)
        dolu.color = renk; for (i in ad.indices) { val k = maxOf(v[i], .06f) * u; c.drawCircle(x(i, k), y(i, k), (if (i == secili) 5.5f else 3f) * d, dolu) }
        for (i in ad.indices) { val cs = cos(aci(i)); yazi.color = if (i == secili) renk else Look.fg; yazi.textAlign = if (cs > .2) Paint.Align.LEFT else if (cs < -.2) Paint.Align.RIGHT else Paint.Align.CENTER
            val tx = x(i, 1f) + (cs * 10 * d).toFloat(); val ty = y(i, 1f) + (sin(aci(i)) * 16 * d).toFloat() + yazi.textSize * .35f
            c.drawText(android.text.TextUtils.ellipsize(ad[i], android.text.TextPaint(yazi), 74 * d, android.text.TextUtils.TruncateAt.END).toString(), tx, ty, yazi) } }

    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) { val dx = e.x - width / 2f; val dy = e.y - height / 2f
            if (dx * dx + dy * dy > (18 * d) * (18 * d)) { val a = Math.atan2(dy.toDouble(), dx.toDouble()); val i = ad.indices.minByOrNull { k -> val f = Math.abs(a - aci(k)) % (2 * PI); min(f, 2 * PI - f) }!!; performClick(); sec(i) } }
        return true }
    override fun performClick(): Boolean { super.performClick(); return true }
}
