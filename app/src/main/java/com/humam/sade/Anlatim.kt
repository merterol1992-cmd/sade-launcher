package com.humam.sade

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Hareketli anlatım kareleri. Ekran görüntüsü değil: her kareyi uygulama çizer, bu yüzden temaya uyar,
 * arayüz değişince eskimez ve yer kaplamaz. Kare 100 × 100 birimlik bir alandır; t 0'dan 1'e döner.
 * Her karenin son hâli (t = 1) hareketsizken de konuyu anlatmalı: animasyonu kapalı telefonda o görünür.
 */
class Sahne(private val ctx: android.content.Context, private val c: Canvas, val t: Float) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val fg get() = Look.fg; val gri get() = Look.gray; val mavi get() = Look.accent
    val yesil get() = if (Look.light) Color.rgb(46, 139, 87) else Color.rgb(104, 196, 146); val mor get() = Color.rgb(142, 122, 204); val kirmizi get() = Look.red

    /** Panonun gerçek araç simgesi: harf değil çizim, her telefonda aynı */
    fun simge(tur: String, x: Float, y: Float, boy: Float, renk: Int, a: Float = 1f) {
        ToolIcon(ctx, tur).apply { color = al(renk, a); setBounds(0, 0, 24, 24); c.save(); c.translate(x - boy / 2, y - boy / 2); c.scale(boy / 24f, boy / 24f); draw(c); c.restore() }
    }
    /** t'nin a..b arasındaki payı, yumuşatılmış 0..1 */
    fun ara(a: Float, b: Float): Float { val x = ((t - a) / (b - a)).coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
    fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
    /** Gelişim haritası: altı köşe; [v] dolu alan, [once] kesikli çizgi */
    fun harita(v: List<Float>, once: List<Float>?, sec: Int = -1) { val ad = listOf("Odak", "Uyku", "Okuma", "Spor", "İş", "Bağ"); val cx = 50f; val cy = 42f; val r = 26f
        fun n(i: Int, k: Float): Pair<Float, Float> { val a = -Math.PI / 2 + 2 * Math.PI * i / 6; return (cx + r * k * Math.cos(a).toFloat()) to (cy + r * k * Math.sin(a).toFloat()) }
        fun sekil(k: (Int) -> Float) = FloatArray(12) { j -> n(j / 2, k(j / 2)).let { if (j % 2 == 0) it.first else it.second } }
        cizgi(sekil { 1f }, Look.cardStroke, .6f, kapali = true); cizgi(sekil { .5f }, Look.cardStroke, .5f, kapali = true)
        doldur(sekil { v[it] }, Look.accent, .28f)
        if (once != null) { p.pathEffect = DashPathEffect(floatArrayOf(2f, 1.8f), 0f); cizgi(sekil { once[it] }, Look.gray, .8f, kapali = true); p.pathEffect = null }
        cizgi(sekil { v[it] }, Look.accent, 1.3f, kapali = true); for (i in 0..5) { val p = n(i, v[i]); daire(p.first, p.second, if (i == sec) 2.2f else 1.2f, Look.accent)
            val e = n(i, 1.17f); yazi(ad[i], e.first + (if (i in 1..2) 5f else if (i in 4..5) -4f else 0f), e.second + 1.6f, 4.4f, if (i == sec) Look.accent else Look.fg, orta = true) } }
    private fun al(col: Int, a: Float) = Color.argb((Color.alpha(col) * a.coerceIn(0f, 1f)).toInt(), Color.red(col), Color.green(col), Color.blue(col))

    fun kutu(x: Float, y: Float, w: Float, h: Float, r: Float = 3f, dolu: Int = Look.card, cizgi: Int = Look.cardStroke, a: Float = 1f) {
        val q = RectF(x, y, x + w, y + h)
        if (dolu != 0) { p.style = Paint.Style.FILL; p.color = al(dolu, a); c.drawRoundRect(q, r, r, p) }
        if (cizgi != 0) { p.style = Paint.Style.STROKE; p.strokeWidth = 0.5f; p.color = al(cizgi, a); c.drawRoundRect(q, r, r, p) }
    }
    fun yazi(s0: String, x: Float, y: Float, boy: Float = 4.6f, renk: Int = Look.fg, orta: Boolean = false, kalin: Boolean = false, a: Float = 1f, en: Float = 0f) {
        val s = Dil.t(s0); p.style = Paint.Style.FILL; p.color = al(renk, a); p.textSize = boy; p.typeface = if (kalin) Typeface.create(Look.font, Typeface.BOLD) else Look.font
        p.textAlign = if (orta) Paint.Align.CENTER else Paint.Align.LEFT
        // sığmayan yazı taşmaz, küçülür
        // çok küçük puntoda harf aralığı bozulur: büyük ölçüp küçülterek çiz
        p.textSize = boy * 20f
        if (en > 0f) (p.measureText(s) / 20f).let { if (it > en) p.textSize = boy * 20f * en / it }
        c.save(); c.translate(x, y); c.scale(0.05f, 0.05f); c.drawText(s, 0f, 0f, p); c.restore(); p.textAlign = Paint.Align.LEFT
    }
    fun dugme(s: String, x: Float, y: Float, w: Float, h: Float = 9f, secili: Boolean = false, renk: Int = Look.accent, a: Float = 1f) {
        kutu(x, y, w, h, h / 2.6f, if (secili) renk else Look.card, if (secili) 0 else Look.cardStroke, a)
        yazi(s, x + w / 2, y + h / 2 + 1.6f, 4.4f, if (secili) Look.bg else Look.fg, orta = true, a = a, en = w - 4f)
    }
    fun cizgi(pts: FloatArray, renk: Int, kalin: Float = 1f, k: Float = 1f, kapali: Boolean = false): FloatArray {
        val path = Path().apply { moveTo(pts[0], pts[1]); var i = 2; while (i + 1 < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }; if (kapali) close() }
        return ciz(path, renk, kalin, k)
    }
    /** Yolu k kadarına dek çizer; ucun yerini döner (parmak oraya konur) */
    fun ciz(path: Path, renk: Int, kalin: Float = 1f, k: Float = 1f): FloatArray {
        val m = PathMeasure(path, false); val out = Path(); val end = floatArrayOf(0f, 0f)
        m.getSegment(0f, m.length * k, out, true); m.getPosTan(m.length * k, end, null)
        p.style = Paint.Style.STROKE; p.strokeWidth = kalin; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = renk
        if (k > 0f) c.drawPath(out, p); return end
    }
    fun doldur(pts: FloatArray, renk: Int, a: Float) {
        p.style = Paint.Style.FILL; p.color = al(renk, a)
        c.drawPath(Path().apply { moveTo(pts[0], pts[1]); var i = 2; while (i + 1 < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }; close() }, p)
    }
    fun daire(x: Float, y: Float, r: Float, renk: Int, a: Float = 1f, kalin: Float = 0f) {
        p.style = if (kalin > 0) Paint.Style.STROKE else Paint.Style.FILL; p.strokeWidth = kalin; p.color = al(renk, a); c.drawCircle(x, y, r, p)
    }
    fun yay(x: Float, y: Float, r: Float, renk: Int, k: Float, kalin: Float = 2f) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = kalin; p.color = al(renk, 0.2f); c.drawCircle(x, y, r, p)
        p.color = renk; if (k > 0) c.drawArc(RectF(x - r, y - r, x + r, y + r), -90f, 360f * k, false, p)
    }
    fun kesik(x: Float, y: Float, w: Float, h: Float, renk: Int, a: Float = 1f) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.7f; p.color = al(renk, a); p.pathEffect = DashPathEffect(floatArrayOf(2f, 1.6f), 0f)
        c.drawRoundRect(RectF(x, y, x + w, y + h), 2f, 2f, p); p.pathEffect = null
    }
    fun tik(x: Float, y: Float, renk: Int, k: Float) { if (k > 0f) cizgi(floatArrayOf(x - 2f, y, x - 0.5f, y + 1.6f, x + 2.4f, y - 2f), renk, 0.9f, k) }
    /** Parmak: basınca halka büyür */
    fun parmak(x: Float, y: Float, bas: Float = 0f, a0: Float = 1f) {
        val a = a0 * (1f - ara(0.86f, 0.96f))   // sonunda çekilir: altındaki yazı okunur
        if (a <= 0f) return
        daire(x, y, 3.6f + bas * 0.8f, Look.fg, 0.28f * a); daire(x, y, 2f, Look.fg, 0.75f * a)
        if (bas > 0f) daire(x, y, 4f + bas * 3.5f, Look.accent, (1f - bas * 0.6f) * a, 0.7f)
    }
    /** a anında kısa bir dokunuş (0..1..0) */
    fun dokun(an: Float, sure: Float = 0.1f): Float { val x = (t - an) / sure; return if (x < 0f || x > 1f) 0f else Math.sin(Math.PI * x).toFloat() }
    // ---- Ahiret Yolum'un gerçek manzarası (bir kez çizilir)
    companion object { private var mz: android.graphics.Bitmap? = null }
    fun manzara(isik: Float = 1f) {
        val m = mz ?: BahceView(ctx.applicationContext).resim(400, 860, 4, 1f).also { mz = it }
        c.save(); c.clipPath(Path().apply { addRoundRect(RectF(2f, 2f, 98f, 98f), 6f, 6f, Path.Direction.CW) }); p.style = Paint.Style.FILL; p.color = Color.BLACK; p.isFilterBitmap = true
        c.drawBitmap(m, android.graphics.Rect(0, 270, 400, 670), RectF(2f, 2f, 98f, 98f), p); p.color = Color.argb((mix(.62f, .16f, isik) * 255).toInt(), 7, 17, 15); c.drawRect(2f, 2f, 98f, 98f, p); c.restore()
    }
    fun hap(s: String, x: Float, y: Float, a: Float) { if (a <= 0f) return; kutu(x - 27f, y - 8f, 54f, 16f, 8f, Color.argb(90, 12, 26, 34), Hz.KENAR, a); if (s.isNotEmpty()) yazi(s, x, y + 2.8f, 9f, Hz.INK, orta = true, a = a) }
    fun kapilar(a: Float, secili: Int = -1) { if (a <= 0f) return; listOf("dusun" to "Düşün", "yaz" to "Yaz", "dinle" to "Dinle", "bugun" to "Bugün", "otur" to "Otur", "dua" to "Dua", "kuran" to "Kur'an", "diger" to "Diğer").forEachIndexed { i, (k, ad) -> val x = 17f + (i % 4) * 22f; val y = 71f + (i / 4) * 14f; val r = if (i == secili) Hz.ALTIN else Hz.INK; simge(Avlu.cizim(k), x, y, 6f, r, a); yazi(ad, x, y + 7f, 3.6f, r, orta = true, a = a) } }
    fun cicek(x: Float, y: Float, k: Float, i: Int) { if (k <= 0f) return; val r = intArrayOf(Color.rgb(255, 244, 222), Color.rgb(244, 190, 160), Hz.ALTIN, Color.rgb(222, 205, 240))[i % 4]; daire(x, y, 5f * k, r, .16f); for (n in 0 until 5) { val q = n * 1.2566f - 1.57f; daire(x + kotlin.math.cos(q) * 1.7f * k, y + kotlin.math.sin(q) * 1.7f * k, 1.25f * k, r) }; daire(x, y, .9f * k, Color.rgb(196, 120, 60)) }
    fun kaydir(dx: Float, dy: Float, f: () -> Unit) { c.save(); c.translate(dx, dy); f(); c.restore() }
    fun kirp(x: Float, y: Float, w: Float, h: Float, f: () -> Unit) { c.save(); c.clipRect(x, y, x + w, y + h); f(); c.restore() }
}

object Anlatim {
    class Kare(val baslik: String, val metin: String, val ciz: Sahne.() -> Unit)
    class Konu(val id: String, val ad: String, val alt: String, val kareler: List<Kare>)

    fun konu(id: String) = KONULAR.firstOrNull { it.id == id }

    // panoda çizilen ev: gövde, çatı, baca
    private val GOVDE = floatArrayOf(28f, 62f, 28f, 38f, 50f, 22f, 72f, 38f, 72f, 62f)

    private val ARACLAR = listOf("pen", "marker", "erase", "shape", "fill", "plus")
    private fun Sahne.arac(y: Float, secili: Int, a: Float = 1f) {
        kutu(10f, y, 80f, 12f, 5f, a = a)
        ARACLAR.forEachIndexed { i, s ->
            if (i == secili) kutu(16f + i * 12.5f, y + 1.8f, 8.6f, 8.6f, 2.5f, mavi, 0, a)
            simge(s, 20.3f + i * 12.5f, y + 6.1f, 6.4f, if (i == secili) Look.bg else fg, a)
        }
    }
    private fun Sahne.satir(y: Float, l: String, r: String = "", x: Float = 10f, w: Float = 80f, renk: Int = Look.gray, cizgi: Int = Look.cardStroke) {
        kutu(x, y, w, 12f, cizgi = cizgi); yazi(l, x + 5, y + 7.7f, en = if (r.isEmpty()) w - 10 else w * 0.6f); if (r.isNotEmpty()) yazi(r, x + w - 14f, y + 7.7f, 4.2f, renk, orta = true, en = 24f)
    }

    val KONULAR = listOf(
        Konu("ana", "Ana ekran", "Uygulamalar nerede, bildirimler nerede", listOf(
            Kare("Yukarı çek: uygulamaların", "Ana ekranda parmağını yukarı çek; telefondaki bütün uygulamalar açılır. Kapatmak için listeyi aşağı çek ya da geri dön.") {
                val k = ara(0.15f, 0.5f); yazi("09:24", 50f, 26f, 13f, orta = true, a = 1f - k)
                kaydir(0f, mix(80f, 0f, k)) { kutu(8f, 14f, 84f, 78f, 6f); yazi("Uygulamalar", 14f, 26f, 7f, kalin = true); listOf("Ayarlar", "Bankam", "Haritalar", "Kamera").forEachIndexed { i, s -> yazi(s, 14f, 40f + i * 13f, 5.6f) } }
                parmak(70f, mix(84f, 34f, k), 0f, 1f - ara(0.6f, 0.75f)) },
            Kare("Klasörler", "Listenin üstünde klasörler var: İletişim, Banka, Alışveriş… Uygulamalar kendiliğinden ayrılır. Birine dokun ya da yana kaydır. Klasöre basılı tutunca adını ve yerini değiştirirsin.") {
                val k = ara(0.45f, 0.6f); val ad = listOf("Tümü", "İletişim", "Banka"); ad.forEachIndexed { i, s -> dugme(s, 8f + i * 29f, 14f, 26f, 11f, if (k < .5f) i == 0 else i == 1) }
                listOf("Ayarlar", "Bankam", "Kamera", "WhatsApp").forEachIndexed { i, s -> yazi(s, 12f, 42f + i * 14f, 6.4f, a = 1f - k) }; listOf("Telefon", "Mesajlar", "WhatsApp").forEachIndexed { i, s -> yazi(s, 12f, 42f + i * 14f, 6.4f, a = k) }
                parmak(mix(70f, 50f, ara(0.1f, 0.38f)), mix(80f, 20f, ara(0.1f, 0.38f)), dokun(0.4f, 0.16f), 1f - ara(0.6f, 0.75f)) },
            Kare("Yaz: uygulama, kişi, Google", "Kutuya birkaç harf yaz. Uygulamalar da rehberindeki kişiler de çıkar; kişiye dokununca ara, mesaj at ya da WhatsApp'tan yaz. Üstteki büyüteç de burayı açar.") {
                kutu(8f, 12f, 84f, 14f, 5f, cizgi = mavi); val n = (ara(0.1f, 0.35f) * 3.99f).toInt(); yazi("ahm".take(n), 14f, 21f, 6.4f); val k = ara(0.38f, 0.52f)
                yazi("KİŞİLER", 10f, 38f, 4f, gri, a = k); yazi("Ahmet Yılmaz", 10f, 48f, 6.6f, a = k); val m = ara(0.68f, 0.8f); listOf("Ara", "Mesaj", "WhatsApp").forEachIndexed { i, s -> dugme(s, 8f + i * 29f, 58f, 26f, 11f, i == 0, a = m) }; yazi("Google'da ara", 10f, 86f, 5.4f, mavi, a = k)
                parmak(mix(74f, 40f, ara(0.45f, 0.6f)), mix(80f, 46f, ara(0.45f, 0.6f)), dokun(0.6f, 0.14f), ara(0.42f, 0.5f) * (1f - ara(0.74f, 0.84f))) },
            Kare("Aşağı çek: bildirimlerin", "Ana ekranda parmağını aşağı çekince telefonun bildirim paneli iner. Açılmazsa ekranın en üst kenarından çek.") {
                val k = ara(0.2f, 0.55f); yazi("09:24", 50f, 62f, 13f, orta = true, a = 1f - k * .7f); kirp(0f, 6f, 100f, 90f) { kaydir(0f, -70f * (1f - k)) { kutu(8f, 8f, 84f, 58f, 6f); listOf("WhatsApp · 2 mesaj", "Akşama 36 dk", "Kargon yola çıktı").forEachIndexed { i, s -> yazi(s, 15f, 23f + i * 16f, 5.4f, en = 70f) } } }
                parmak(74f, mix(20f, 74f, k), 0f, 1f - ara(0.62f, 0.76f)) },
            Kare("Yana kaydır: öteki sayfalar", "Ahiret Yolum, Görevler, Bugün, Pano, Kur'an ve Kartlar yan yana sayfalardır. Alttaki noktalar nerede olduğunu gösterir. Ana ekran tuşu seni geri getirir.") {
                val k = ara(0.2f, 0.6f); kirp(8f, 8f, 84f, 74f) {
                    kaydir(-84f * k, 0f) { yazi("09:24", 50f, 34f, 15f, orta = true); yazi("Telefon", 50f, 52f, 6f, orta = true); yazi("Mesajlar", 50f, 62f, 6f, orta = true)
                        yazi("Görevler", 98f, 20f, 8f, kalin = true); for (i in 0..2) { satir(28f + i * 15f, listOf("Kermes afişi", "Veli toplantısı", "Kitap iadesi")[i], x = 98f, w = 76f) } } }
                daire(46f, 90f, 1.4f, if (k < 0.5f) fg else gri); daire(54f, 90f, 1.4f, if (k < 0.5f) gri else fg)
                parmak(mix(78f, 26f, k), 72f, 0f, 1f - ara(0.65f, 0.8f)) },
            Kare("Uygulamaya basılı tut", "Favorilere eklemek, günlük süresi, bildirimi, klasörü ve neden açık ya da kapalı olduğu burada. Favoriler ana ekranda durur.") {
                listOf("Telefon", "Instagram", "Takvim").forEachIndexed { i, s -> yazi(s, 14f, 22f + i * 13f, 7f, if (i == 1) fg else gri) }
                val k = ara(0.4f, 0.6f); parmak(38f, 33f, ara(0.12f, 0.4f) * (1f - ara(0.55f, 0.65f)), 1f - k)
                kaydir(0f, 50f * (1f - k)) { kutu(8f, 50f, 84f, 44f, 6f, a = k); listOf("Favorilere ekle", "Günlük limit: 30 dk", "Neden açık / kapalı?").forEachIndexed { i, s -> yazi(s, 15f, 63f + i * 11f, 5.2f, a = k) } } },
            Kare("Boş yere basılı tut: düzenle", "Ana ekranı sen kurarsın: uygulama, kitap, Kur'an, pano ya da kart ekle, sürükleyip yerleştir, istemediğini “−” ile çıkar. Sonunda “Bitti” de.") {
                val k = ara(0.38f, 0.5f); val s = ara(0.6f, 0.82f); yazi("Bitti", 80f, 14f, 5f, mavi, orta = true, a = k); val ad = listOf("Kitap", "Kur'an", "Pano"); for (i in 0..2) { val x = when (i) { 0 -> mix(14f, 66f, s); 1 -> mix(40f, 14f, s); else -> mix(66f, 40f, s) }
                    kutu(x, 40f, 20f, 20f, 5f, cizgi = if (i == 0 && k > .5f) mavi else Look.cardStroke); yazi(ad[i], x + 10f, 51.6f, 4.6f, orta = true); if (k > 0f) { daire(x + 19f, 41f, 3f, fg, k); yazi("−", x + 19f, 42.8f, 5f, Look.bg, orta = true, a = k) } }
                parmak(if (s > 0f) mix(24f, 76f, s) else 50f, if (s > 0f) 52f else 78f, ara(0.1f, 0.36f) * (1f - ara(0.4f, 0.5f)), 1f - ara(0.88f, 0.95f)) })),

        Konu("bekleme", "Bekleme ekranı", "Dur, niyet et, süre seç", listOf(
            Kare("Önce dur", "Bekletmeli bir uygulamayı açınca bu ekran gelir. Halka nefesine eşlik eder; dokundukça zikir sayılır.") {
                yazi("Instagram", 50f, 14f, 7f, orta = true); val n = (t * 10).toInt().coerceIn(0, 10)
                daire(50f, 48f, 17f + 5f * Math.sin(t * 6.28 * 1.5).toFloat(), yesil, 0.35f, 0.8f); daire(50f, 48f, 14f, yesil, 0.16f); yazi("${(8 - t * 8).toInt()}", 50f, 51f, 11f, orta = true)
                for (i in 0 until 10) daire(28f + i * 4.9f, 78f, 1.4f, if (i < n) yesil else gri, 1f, if (i < n) 0f else 0.5f); yazi("Estağfirullah", 50f, 89f, 5f, orta = true); parmak(60f, 56f, dokun((t * 10).toInt() / 10f, 0.08f)) },
            Kare("Vazgeçmek en büyük düğme", "Çoğu açış alışkanlıktır. “Vazgeç” dediğinde bu sayılır ve kazandığın vakte eklenir. Üstündeki “Yerine” önerileri de vazgeçmek sayılır.") {
                yazi("Yerine", 50f, 28f, 4.4f, gri, orta = true); dugme("Kart tekrarı", 8f, 32f, 26f); dugme("Kitaba devam", 37f, 32f, 26f); dugme("1 sayfa Kur'an", 66f, 32f, 26f)
                dugme("Vazgeç", 8f, 52f, 84f, 14f, true);
                parmak(mix(80f, 56f, ara(0.1f, 0.45f)), mix(92f, 60f, ara(0.1f, 0.45f)), dokun(0.5f, 0.2f), 1f - ara(0.7f, 0.8f)); val k = ara(0.7f, 0.85f)
                if (k > 0f) { kutu(5f, 5f, 90f, 90f, 0f, Look.bg, 0, k); yazi("✓", 50f, 48f, 20f, yesil, orta = true, a = k); yazi("Bugün 3. vazgeçişin", 50f, 66f, 6f, orta = true, a = k) } },
            Kare("Devam edeceksen daireye dokun", "Süre dolunca nefes durur, dairede “Devam etmek istiyor musun?” yazar. Dokunursan niyet sayfası gelir.") {
                yazi("Instagram", 50f, 14f, 7f, orta = true); val k = ara(0.3f, 0.45f); daire(50f, 46f, 25f, yesil, 0.35f, 0.6f); daire(50f, 46f, mix(17f, 23f, k), yesil, mix(0.16f, 0.32f, k)); daire(50f, 46f, mix(17f, 23f, k), yesil, 1f, 1f)
                if (k < 0.5f) yazi("${(3 - t * 10).toInt().coerceAtLeast(0)}", 50f, 50f, 11f, orta = true) else { yazi("Devam etmek", 50f, 45f, 5f, orta = true, kalin = true); yazi("istiyor musun?", 50f, 52f, 5f, orta = true, kalin = true) }
                dugme("Vazgeç", 8f, 82f, 84f, 13f, true); parmak(mix(82f, 56f, ara(0.45f, 0.65f)), mix(76f, 56f, ara(0.45f, 0.65f)), dokun(0.68f, 0.16f), ara(0.42f, 0.5f)) },
            Kare("Niyetini söyle", "İş ve ders için uzun süre verilir, günlük boş vakit hakkından düşmez.") {
                yazi("Ne için açıyorsun?", 50f, 26f, 7f, orta = true); val s = t > 0.55f
                dugme("Mesaj / paylaşım", 8f, 38f, 41f, 14f); dugme("Dernek / okul işi", 51f, 38f, 41f, 14f, s); dugme("Ders / sohbet", 8f, 56f, 41f, 14f); dugme("Boş vakit", 51f, 56f, 41f, 14f)
                parmak(mix(50f, 71f, ara(0.15f, 0.5f)), mix(90f, 46f, ara(0.15f, 0.5f)), dokun(0.52f, 0.2f)) },
            Kare("Süreyi sen seç", "Süre bitince haber verir. Yanlış niyet seçtiysen geri tuşu niyete döner.") {
                yazi("Ne kadar?", 50f, 22f, 7f, orta = true); listOf("2 dk", "5 dk", "15 dk").forEachIndexed { i, s -> dugme(s, 14f, 30f + i * 17f, 72f, 14f, i == 1 && t > 0.5f) }
                parmak(mix(80f, 60f, ara(0.1f, 0.45f)), mix(92f, 55f, ara(0.1f, 0.45f)), dokun(0.48f, 0.2f)) })),

        Konu("plan", "Akıllı planlama", "Ne işe yarar, nasıl kurulur", listOf(
            Kare("Ne işe yarar?", "Telefonu tamamen kapatmaz. Dikkat dağıtan uygulamaları dersinde, işinde ve uykunda kapatır; kendi seçtiğin saatte serbest bırakır.") {
                yazi("Plansız", 10f, 16f, 5.4f, gri); yazi("Planla", 10f, 58f, 5.4f, mavi, a = ara(0.35f, 0.5f))
                kutu(10f, 22f, 80f, 16f, 3f); for ((i, x) in listOf(13f, 21f, 30f, 36f, 45f, 53f, 58f, 66f, 73f, 82f).withIndex()) kutu(x, 24f, 3f + i % 3 * 1.6f, 12f, 1f, kirmizi, 0, ara(i * 0.03f, 0.1f + i * 0.03f) * 0.8f)
                yazi("gün boyu Instagram, YouTube", 50f, 46f, 4.4f, gri, orta = true)
                val k = ara(0.4f, 0.8f); kirp(10f, 60f, 80f * k, 30f) { kutu(10f, 64f, 16f, 16f, 3f, KartPage.soft(mor, 110), 0); kutu(27f, 64f, 34f, 16f, 3f, KartPage.soft(mavi, 110), 0); kutu(62f, 64f, 15f, 16f, 3f, KartPage.soft(yesil, 130), 0); kutu(78f, 64f, 12f, 16f, 3f, KartPage.soft(mor, 110), 0)
                    yazi("uyku", 18f, 73.6f, 4f, orta = true); yazi("ders · kapalı", 44f, 73.6f, 4.4f, orta = true); yazi("serbest", 69.5f, 73.6f, 4f, orta = true); yazi("uyku", 84f, 73.6f, 4f, orta = true) } },
            Kare("Dört soru yeter", "Günün, uykun, süren, hızın. Gerisi kendiliğinden dolar; beğenmediğine dokunup değiştirirsin. Kullanım geçmişine de bakar, hepsi telefonda kalır.") {
                yazi("Günün nasıl geçiyor?", 10f, 18f, 7f, kalin = true); listOf("Öğrenciyim", "Çalışıyorum", "Vardiyalı").forEachIndexed { i, s -> val on = i == 1 && t > 0.5f
                    kutu(10f, 28f + i * 17f, 80f, 13f, cizgi = if (on) mavi else Look.cardStroke); yazi(s, 16f, 36.4f + i * 17f, 5.4f); if (on) tik(82f, 51.5f, mavi, ara(0.5f, 0.7f)) }
                parmak(mix(80f, 60f, ara(0.1f, 0.45f)), mix(90f, 52f, ara(0.1f, 0.45f)), dokun(0.45f, 0.2f)) },
            Kare("Takvimin çıkar", "Telefon saatine göre kendiliğinden değişir: odak, serbest, uyku. Neyin neden kapalı olduğunu uygulamaya basılı tutunca görürsün.") {
                yazi("Bugün", 10f, 18f, 7f, kalin = true); val bl = listOf(Triple("Uyku", 7f, mor), Triple("Odak", 9f, mavi), Triple("Serbest", 5f, yesil), Triple("Uyku", 3f, mor)); var y = 26f; var i = 0
                for ((n, h, col) in bl) { val k = ara(0.08f + i * 0.16f, 0.3f + i * 0.16f); val hh = h * 2.7f; kutu(10f, y, 80f * k, hh - 1.4f, 2f, KartPage.soft(col, 90), 0); yazi(n, 15f, y + hh / 2 + 1f, 5f, a = k); y += hh; i++ } },
            Kare("Gerekli uygulamalar", "Derste YouTube gerekiyorsa “gerekli” de. Yalnız iş ya da ders saatinde gerekli olduğunu da seçebilirsin; akşam olağan kurala döner.") {
                satir(20f, "YouTube", if (t > 0.35f) "gerekli" else "", renk = yesil); kutu(10f, 38f, 80f, 14f, cizgi = if (t > 0.7f) mavi else Look.cardStroke); yazi("Yalnız ders saatinde", 16f, 46.8f, 5.2f); if (t > 0.7f) tik(82f, 45f, mavi, ara(0.7f, 0.85f))
                yazi("08–15  açık", 16f, 68f, 5.4f, yesil, a = ara(0.8f, 0.95f)); yazi("20–23  bekletmeli", 16f, 78f, 5.4f, gri, a = ara(0.8f, 0.95f))
                parmak(mix(78f, 70f, ara(0.35f, 0.6f)), mix(26f, 46f, ara(0.35f, 0.6f)), dokun(0.22f, 0.14f) + dokun(0.64f, 0.14f), 1f - ara(0.8f, 0.9f)) },
            Kare("Haftada bir bakarız", "Hafta tuttuysa bir adım ileri, zorlandıysan bir adım geri önerir. Onaylamadan hiçbir şey değişmez.") {
                yazi("Haftalık kontrol", 10f, 18f, 7f, kalin = true); val v = listOf(0.9f, 0.8f, 0.85f, 0.6f, 0.5f, 0.55f, 0.4f)
                v.forEachIndexed { i, h -> val k = ara(0.05f + i * 0.06f, 0.25f + i * 0.06f); val hh = 34f * h * k; kutu(12f + i * 11.4f, 62f - hh, 7f, hh, 1.5f, if (i == 6) mavi else gri, 0) }
                dugme("Onayla", 10f, 74f, 38f, 12f, t > 0.7f); dugme("Böyle kalsın", 52f, 74f, 38f, 12f); parmak(32f, mix(95f, 80f, ara(0.45f, 0.65f)), dokun(0.68f, 0.16f), ara(0.4f, 0.5f)) })),

        Konu("bahce", "Ahiret Yolum", "Bahçe, hâlin, hedefin", listOf(
            Kare("Önce bir ayet karşılar", "Sayfaya her girişte bir ayet gelir, birkaç saniye sonra bahçe açılır. Beklemek istemezsen dokun.") {
                manzara(); val k = ara(0.05f, 0.2f) * (1f - ara(0.55f, 0.7f)); yazi("O hâlde Allah'a koşun.", 50f, 26f, 7f, Hz.INK, orta = true, a = k); yazi("Zâriyât 50", 50f, 34f, 4.2f, Hz.INK, orta = true, a = k)
                val b = ara(0.7f, 0.9f); yazi("Kalbin nasıl?", 50f, 22f, 7f, Hz.INK, orta = true, a = b); hap("Yorgun", 50f, 48f, b); kapilar(b) },
            Kare("Hâlini seç", "Çarkı yukarı aşağı kaydır, ortadakine dokun. O hâle uygun bir ayet, dua, zikir ve yapabileceğin küçük bir iş gelir.") {
                val g = ara(0.55f, 0.68f); manzara(1f - g * .55f); val l = listOf("Şükür dolu", "Yorgun", "Daralmış", "Huzursuz"); val k = ara(0.12f, 0.42f)
                if (g < 1f) { for (i in l.indices) { val y = 48f + (i - 1 - k) * 15f; val u = kotlin.math.abs(y - 48f) / 15f; if (u < 1.8f) yazi(l[i], 50f, y + 2.4f, mix(9f, 5.4f, u.coerceAtMost(1f)), Hz.INK, orta = true, a = (1f - u * .55f).coerceAtLeast(0f) * (1f - g)) }; hap("", 50f, 48f, 1f - g) }
                yazi("Daralmış", 12f, 20f, 8f, Hz.INK, a = g); yazi("Şüphesiz ki zorlukla beraber", 12f, 38f, 5.6f, Hz.INK, a = g); yazi("bir kolaylık vardır.", 12f, 46f, 5.6f, Hz.INK, a = g); listOf("Bu hâlin duası  ›", "Bu hâlin zikri  ›", "Beş dakika otur  ›").forEachIndexed { i, s -> yazi(s, 12f, 62f + i * 11f, 5f, Hz.ALTIN, a = ara(0.66f + i * .06f, 0.76f + i * .06f)) }
                parmak(64f, mix(70f, 50f, k), dokun(0.48f, 0.12f), 1f - ara(0.58f, 0.66f)) },
            Kare("Yazılar çekilir, bahçe kalır", "Dokunmadan durursan ya da boş yere dokunursan yazılar kaybolur. Sonra ayetler yavaş yavaş geçer. Bir daha dokununca yazılar geri gelir.") {
                manzara(); val k = 1f - ara(0.22f, 0.4f); yazi("Kalbin nasıl?", 50f, 22f, 7f, Hz.INK, orta = true, a = k); hap("Yorgun", 50f, 48f, k); kapilar(k); val y = ara(0.55f, 0.75f)
                yazi("Nerede olursanız olun,", 50f, 28f, 6.4f, Hz.INK, orta = true, a = y); yazi("O sizinle beraberdir.", 50f, 36f, 6.4f, Hz.INK, orta = true, a = y); yazi("Hadîd 4", 50f, 43f, 4f, Hz.INK, orta = true, a = y); parmak(76f, 34f, dokun(0.14f, 0.12f), 1f - ara(0.3f, 0.4f)) },
            Kare("Sekiz kapı", "Otur ve zikret, dua et, düşün, yaz, dinle. Otururken ve dua ederken bildirimler susar. Kayıtların, raporun ve klasik sayfa “Diğer”in içinde.") {
                val g = ara(0.55f, 0.7f); manzara(1f - g * .6f); kapilar(1f - g, if (t in 0.35f..0.6f) 0 else -1); parmak(mix(60f, 18f, ara(0.1f, 0.36f)), mix(50f, 72f, ara(0.1f, 0.36f)), dokun(0.38f, 0.14f), 1f - ara(0.5f, 0.6f))
                yazi("Sahabe", 50f, 26f, 5f, Hz.ALTIN, orta = true, a = g); yazi("Mahşerde hangisinin", 50f, 46f, 7f, Hz.INK, orta = true, a = g); yazi("yanında durmak isterdin?", 50f, 56f, 7f, Hz.INK, orta = true, a = g) },
            Kare("Günün işleri tek yerde", "Girişte tek bir iş hatırlatılır; dokununca doğrudan o açılır. “Bugün değil” dersen o gün bir daha sorulmaz. Hepsi “Bugün” simgesinde.") {
                val g = ara(0.5f, 0.64f); manzara(g * .5f); kutu(8f, 24f, 84f, 34f, 5f, android.graphics.Color.argb(120, 10, 22, 30), Hz.KENAR, 1f - g); yazi("Bugünün hadisini okumaya", 14f, 35f, 5.4f, Hz.INK, a = 1f - g); yazi("hazır mısın?", 14f, 42f, 5.4f, Hz.INK, a = 1f - g); yazi("Hazırım ›", 68f, 53f, 5f, Hz.ALTIN, a = 1f - g)
                parmak(76f, mix(76f, 52f, ara(0.1f, 0.34f)), dokun(0.38f, 0.12f), 1f - ara(0.48f, 0.56f)); yazi("Bugün", 12f, 18f, 8f, Hz.INK, a = g); listOf("Zikir", "Günün hadisi", "Günün Arapçası", "Kur'an").forEachIndexed { i, s -> val k = ara(0.62f + i * .06f, 0.72f + i * .06f); yazi("$s  ›", 12f, 34f + i * 14f, 6f, Hz.INK, a = k) } },
            Kare("Bu yılki hedefin güne insin", "“Bugün” sayfasının en üstündeki “Bu yılki hedefim”den hazır bir hedef seç ya da kendin yaz. “Planımı kur” dersen yapay zekâ onu aya, haftaya ve güne böler; sen görmeden hiçbir şey değişmez.") {
                manzara(.35f); listOf("Yıl" to "Kur'an'ı mealiyle bitirmek", "Ay" to "Her gün iki sayfa meal", "Hafta" to "Beş gün iki sayfa", "Bugün" to "Akşamdan sonra iki sayfa").forEachIndexed { i, (u, s) -> val k = ara(0.05f + i * .2f, 0.22f + i * .2f); val y = 18f + i * 21f
                    if (i > 0) cizgi(floatArrayOf(14f, y - 18f, 14f, y - 3f), Hz.ALTIN, .6f, k); daire(14f, y, 1.8f, Hz.ALTIN, k); yazi(u, 21f, y - 1.6f, 4.2f, Hz.ALTIN, a = k); yazi(s, 21f, y + 5.4f, 5.8f, Hz.INK, a = k, en = 72f) } },
            Kare("Bahçen senin", "Her amelin kendi çiçeği var; devam ettikçe büyür. Ara verirsen o çiçek kapanır, bir kez yapınca eski boyuyla yeniden açar. Ara uzarsa bahçe de yavaşça geri çekilir; dönünce toparlanır. Çiçeğe dokununca hangisi olduğunu söyler. Ne görüneceğini, ne sıklıkla sorulacağını ⚙ › Sayfayı düzenle'den seçersin.") {
                manzara(); for ((i, p) in listOf(46f to 82f, 78f to 84f, 34f to 74f, 66f to 70f, 26f to 88f, 88f to 74f).withIndex()) cicek(p.first, p.second, ara(0.08f + i * .12f, 0.24f + i * .12f), i); yazi("Yatsıyı kıldın mı?", 10f, 14f, 5f, Hz.INK, a = 1f - ara(0.3f, 0.4f)); yazi("Allah kabul etsin.", 10f, 14f, 5f, Hz.ALTIN, a = ara(0.4f, 0.5f)); yazi("Kıldım", 78f, 14f, 5f, Hz.ALTIN, a = 1f - ara(0.3f, 0.4f)); parmak(84f, 13f, dokun(0.22f, 0.12f), 1f - ara(0.32f, 0.42f)) })),

        Konu("yol", "Ahiret Yolum · klasik", "Namaz, zikir, hedefler", listOf(
            Kare("Günün tek halkada", "Seçtiğin ameller tamamlandıkça halka dolar. Üstteki ⋯ menüsünde rapor, Hikâyem, bölümleri düzenleme ve ayarlar var.") {
                val k = ara(0.1f, 0.8f); yay(50f, 44f, 22f, yesil, k * 0.78f, 4f); yazi("${(k * 7).toInt()}/9", 50f, 48f, 11f, orta = true); yazi("Akşama 36 dk", 50f, 84f, 5.4f, gri, orta = true) },
            Kare("Namazı işaretle", "Kıldığın vaktin “Farz” düğmesine dokun. İşaretlenmeyen vakit kazaya yazılır; istemezsen Namaz başlığının yanındaki ⚙ ile kapatırsın.") {
                listOf("Sabah", "Öğle", "İkindi", "Akşam").forEachIndexed { i, s -> val on = i < 2 || i == 2 && t > 0.5f; val y = 12f + i * 19f; yazi(s, 10f, y + 9f, 6f); dugme("Sünnet", 40f, y, 24f, 12f, i == 0, yesil); dugme("Farz", 67f, y, 23f, 12f, on, yesil) }
                parmak(mix(60f, 78f, ara(0.1f, 0.45f)), mix(94f, 57f, ara(0.1f, 0.45f)), dokun(0.45f, 0.2f)) },
            Kare("Azla başla, sırayla artır", "2–3 küçük hedefle başlarsın. Biri oturunca sıradaki önerilir, zorlanırsan hafifletilir. Karar hep senin.") {
                listOf("Beş vakit namaz", "Günde 1 sayfa Kur'an", "Sabah zikirleri").forEachIndexed { i, s -> val k = ara(0.05f + i * 0.3f, 0.3f + i * 0.3f); kaydir(0f, 6f * (1 - k)) { kutu(10f + i * 5f, 66f - i * 22f, 80f - i * 5f, 16f, a = k, cizgi = if (i == 2) mavi else Look.cardStroke); yazi(s, 16f + i * 5f, 76f - i * 22f, 5.4f, a = k); if (i < 2) tik(83f, 74f - i * 22f, yesil, k) else yazi("sıradaki", 76f, 32f, 4f, mavi, orta = true, a = k) } } },
            Kare("Bölümleri aç, kapat, sırala", "İbadet, Kur'an, İlim ve Hayat başlığına dokununca açılır. Basılı tutunca sırasını değiştirir ya da gizlersin.") {
                val k = ara(0.3f, 0.6f); kutu(10f, 12f, 80f, 13f); yazi("Kur'an", 16f, 20.5f, 5.6f, yesil, kalin = true); yazi(if (k > 0.5f) "−" else "+", 82f, 21f, 7f, yesil, orta = true)
                if (k > 0f) { kutu(10f, 28f, 80f, 30f * k, a = k); yazi("1 / 2 sayfa", 16f, 39f, 5.2f, a = k); dugme("+1 sayfa", 58f, 34f, 27f, 9f, false, a = k); yazi("Seri: 6 gün", 16f, 51f, 4.8f, gri, a = k) }
                val y = 30f + 32f * k; kutu(10f, y, 80f, 13f); yazi("İlim", 16f, y + 8.5f, 5.6f, yesil, kalin = true); yazi("+", 82f, y + 9f, 7f, yesil, orta = true); parmak(60f, 19f, dokun(0.2f, 0.2f), 1f - ara(0.6f, 0.75f)) })),

        Konu("pano", "Pano", "Çiz, boya, resme yazı ekle", listOf(
            Kare("İki kez dokun, düzenleme açılsın", "Pano kazayla çizilmesin diye kilitli durur. İki kez dokununca araçlar gelir, “Bitti” deyince yeniden kilitlenir.") {
                kutu(8f, 8f, 84f, 84f, 6f); val k = ara(0.5f, 0.75f); kaydir(0f, 18f * (1 - k)) { arac(76f, -1, k) }; yazi("Bitti", 82f, 18f, 5f, mavi, orta = true, a = k)
                parmak(50f, 45f, dokun(0.2f, 0.1f) + dokun(0.33f, 0.1f), 1f - ara(0.55f, 0.7f)) },
            Kare("Kalemi seç, çiz", "Kaleme yeniden dokununca kalınlık ve renk açılır. Silgiye basılı tutunca tür seçersin: yalnız dokunduğunu ya da bütün çizgiyi siler.") {
                kutu(8f, 8f, 84f, 84f, 6f); arac(76f, 0); val k = ara(0.1f, 0.85f)
                val e = cizgi(GOVDE + floatArrayOf(28f, 62f), kirmizi, 1.3f, k); parmak(e[0], e[1], 0f, 1f - ara(0.88f, 0.98f)) },
            Kare("Kapalı alanı boya", "Boya kovasını seç, alanın içine dokun. Çizgiler tam birleşmese de küçük boşlukları kapatır.") {
                kutu(8f, 8f, 84f, 84f, 6f); arac(76f, 4); doldur(GOVDE, Look.SWATCH[6].second, ara(0.5f, 0.65f) * 0.85f); cizgi(GOVDE, kirmizi, 1.3f, 1f, true)
                parmak(mix(74f, 50f, ara(0.1f, 0.42f)), mix(82f, 46f, ara(0.1f, 0.42f)), dokun(0.42f, 0.18f), 1f - ara(0.7f, 0.85f)) },
            Kare("Büyük yaz, küçük yerleşsin", "Yazma alanı alttaki geniş kutudur. Parmakla rahatça yazarsın, yazdığın panoya küçülerek yerleşir.") {
                kutu(8f, 8f, 84f, 40f, 5f); kesik(16f, 18f, 24f, 11f, mavi); kutu(8f, 52f, 84f, 40f, 5f, cizgi = mavi)
                fun y(x: Float, yy: Float, s: Float) = Path().apply { moveTo(x, yy); cubicTo(x + 8 * s, yy - 22 * s, x + 14 * s, yy - 20 * s, x + 12 * s, yy - 4 * s); cubicTo(x + 12 * s, yy + 8 * s, x + 26 * s, yy - 2 * s, x + 30 * s, yy - 12 * s); cubicTo(x + 33 * s, yy + 4 * s, x + 42 * s, yy + 4 * s, x + 54 * s, yy - 8 * s) }
                val k = ara(0.08f, 0.85f); ciz(y(18f, 27f, 0.32f), fg, 0.7f, k); val e = ciz(y(20f, 78f, 1f), fg, 1.8f, k); parmak(e[0], e[1], 0f, 1f - ara(0.9f, 1f)) },
            Kare("Resmin üstüne yazı ekle", "Araçlardaki “T”ye dokun, sonra yazının geleceği yere. Renk, kalınlık ve zemin seçersin; köşesindeki yuvarlaktan büyütürsün.") {
                kutu(8f, 8f, 84f, 84f, 6f); kutu(16f, 16f, 68f, 54f, 3f, KartPage.soft(mavi, 60), 0); daire(68f, 28f, 5f, Look.SWATCH[6].second, 0.8f); doldur(floatArrayOf(16f, 70f, 36f, 40f, 52f, 60f, 64f, 48f, 84f, 70f), yesil, 0.45f)
                val s = "Uludağ".take((ara(0.3f, 0.6f) * 6.99f).toInt()); val b = mix(8f, 13f, ara(0.7f, 0.85f)); if (s.isNotEmpty()) yazi(s, 24f, 40f, b, Color.WHITE, kalin = true)
                if (t > 0.65f) { val w = b * 3.1f; kesik(22f, 41f - b, w, b * 1.25f, mavi); daire(22f + w, 41f + b * 0.25f, 1.8f, mavi) }
                parmak(if (t < 0.65f) 28f else 22f + b * 3.1f, if (t < 0.65f) 36f else 41f + b * 0.25f, dokun(0.12f, 0.14f), if (t in 0.3f..0.65f) 0f else 1f); dugme("T", 44f, 76f, 12f, 11f, true) },
            Kare("Araç çubuğunu taşı", "Noktalı tutamaçtan sürükle. Kenara yaklaşıp kısa beklersen oraya yaslanır, ortada bırakırsan yüzer. Tutamaca dokununca küçülür.") {
                kutu(8f, 8f, 84f, 84f, 6f); val k = ara(0.2f, 0.6f); val d = t > 0.68f
                if (!d) { val x = mix(14f, 10f, k); val y = mix(78f, 34f, k); kutu(x, y, 64f, 11f, 5f, cizgi = mavi); (listOf("grip") + ARACLAR.take(5)).forEachIndexed { i, s -> simge(s, x + 6f + i * 10.4f, y + 5.5f, 6.4f, fg) }; parmak(x + 6, y + 6); if (k > 0.9f) kutu(8f, 8f, 3f, 84f, 1f, mavi, 0, 0.6f) }
                else { kutu(11f, 14f, 12f, 72f, 5f, cizgi = mavi); (listOf("grip") + ARACLAR.take(5)).forEachIndexed { i, s -> simge(s, 17f, 22f + i * 11.4f, 6.4f, fg) } } },
            Kare("Satıra dokun, yaz", "⋯ › Kâğıt'tan çizgili zemin seç, sonra bir satıra dokun: klavye açılır, yazı çizginin üstüne oturur. Kalın, başlık, renk ve madde işareti klavyenin üstünde.") {
                kutu(8f, 8f, 84f, 84f, 6f, dolu = Boards.PAPER); for (i in 1..5) cizgi(floatArrayOf(12f, 14f + i * 11f, 88f, 14f + i * 11f), Color.rgb(170, 195, 225), .5f, 1f); val m = Color.rgb(25, 25, 28)
                val bir = "Günün hadisi"; val ikinci = "Ameller niyetlere göredir."; val n = (ara(0.28f, 0.5f) * bir.length).toInt(); val k = (ara(0.55f, 0.88f) * ikinci.length).toInt(); yazi(bir.take(n), 14f, 23.6f, 7f, m, kalin = true); yazi(ikinci.take(k), 14f, 34.6f, 6f, m)
                parmak(30f, 22f, dokun(0.14f, 0.12f), 1f - ara(0.26f, 0.34f)); val c = ara(0.2f, 0.3f); kutu(12f, 76f, 76f, 12f, 4f, a = c); yazi("K", 20f, 84f, 5.4f, kalin = true, a = c); yazi("E", 30f, 84f, 5.4f, a = c); yazi("Başlık", 38f, 84f, 5f, mavi, a = c); daire(60f, 82f, 2.4f, kirmizi, c); yazi("Bitti", 74f, 84f, 5f, mavi, a = c) },
            Kare("Seç, sonra değiştir", "Çevresini çiz ya da köşeden köşeye çek. Seçilen taşınır, köşesinden büyür; üstteki çubuktan rengini ve kalınlığını değiştirirsin.") {
                kutu(8f, 8f, 84f, 84f, 6f); val s = ara(0.08f, 0.4f); val sec = t > 0.44f; val b = mix(1f, 1.45f, ara(0.7f, 0.9f)); val o = Path().apply { addOval(RectF(24f, 32f, 60f, 62f), Path.Direction.CW) }
                yazi("Elif", 32f, 50f, 9f * b, if (t > 0.6f) mavi else fg, kalin = true); if (!sec) { val e = ciz(o, mavi, 0.8f, s); parmak(e[0], e[1], 0f) }
                else { kesik(28f, 38f, 26f * b, 17f * b, mavi); daire(28f + 26f * b, 38f + 17f * b, 2.4f, mavi); dugme("Renk", 14f, 13f, 20f, secili = t in 0.52f..0.62f); dugme("Kalınlık", 36f, 13f, 26f); dugme("Bitti", 66f, 13f, 20f); parmak(mix(24f, 28f + 26f * b, ara(0.62f, 0.7f)), mix(18f, 38f + 17f * b, ara(0.62f, 0.7f)), dokun(0.54f, 0.1f)) } },
            Kare("Ezber bandı", "Bant aracıyla yazının üstünden çek: kapanır. Söyle, sonra banda dokun: açılır. Pano kilitliyken de çalışır.") {
                kutu(8f, 8f, 84f, 84f, 6f); val k = ara(0.1f, 0.38f); val ac = t in 0.6f..0.86f; yazi("kitap", 20f, 40f, 8f, fg); yazi("كِتَابٌ", 58f, 40f, 9f, fg); yazi("kalem", 20f, 64f, 8f, fg); yazi("قَلَمٌ", 58f, 64f, 9f, fg)
                kutu(54f, 30f, 28f * k, 14f, 2f, if (ac) KartPage.soft(Look.SWATCH[3].second, 50) else Look.SWATCH[3].second, 0); parmak(mix(54f, 82f, k), 37f, dokun(0.56f, 0.1f) + dokun(0.84f, 0.1f)) })),

        Konu("kart", "Kartlar", "Tekrar, ekleme, desteler", listOf(
            Kare("Önce kendin hatırla", "Soruya bak, cevabı içinden söyle, sonra “Cevabı göster”e dokun.") {
                val k = ara(0.5f, 0.75f); kutu(16f, 10f, 68f, 56f, 7f, cizgi = if (k > 0.5f) mavi else Look.cardStroke); yazi("شُكْرًا", 50f, if (k > 0f) 34f else 42f, 12f, orta = true)
                yazi("Teşekkür ederim", 50f, 52f, 6f, orta = true, a = k); dugme(if (k > 0.5f) "" else "Cevabı göster", 16f, 74f, 68f, 13f, k < 0.5f, a = 1f - k); parmak(mix(74f, 56f, ara(0.1f, 0.4f)), mix(94f, 81f, ara(0.1f, 0.4f)), dokun(0.4f, 0.16f), 1f - ara(0.6f, 0.75f)) },
            Kare("Nasıl geçti?", "“Bildim” dersen kart daha geç, “Bilemedim” dersen yarın yine gelir. Günü uygulama seçer; sana birkaç dakika ayırmak kalır.") {
                kutu(16f, 8f, 68f, 38f, 7f); yazi("Teşekkür ederim", 50f, 29f, 6f, orta = true); dugme("Bilemedim", 8f, 54f, 41f, 14f, false); dugme("Bildim", 51f, 54f, 41f, 14f, t > 0.45f, yesil)
                val k = ara(0.55f, 0.75f); yazi("bugün → 3 gün → 8 gün → 20 gün", 50f, 84f, 5f, yesil, orta = true, a = k, en = 84f); parmak(mix(60f, 71f, ara(0.1f, 0.4f)), mix(92f, 61f, ara(0.1f, 0.4f)), dokun(0.42f, 0.18f), 1f - ara(0.7f, 0.85f)) },
            Kare("Kartları yapay zekâya hazırlat", "Desteye gir, “Kart ekle”ye dokun ve konuyu yaz. Uygulama komutu hazırlar; yapay zekâdan aldığın cevabı kopyalayıp dönünce yapıştırırsın.") {
                satir(12f, "Konu: Kalbin yapısı"); yazi("↓", 50f, 34f, 7f, gri, orta = true, a = ara(0.15f, 0.3f)); kutu(10f, 38f, 80f, 14f, cizgi = mavi, a = ara(0.2f, 0.4f)); yazi("Yapay zekâ cevabı", 50f, 47f, 5.2f, mavi, orta = true, a = ara(0.2f, 0.4f))
                yazi("↓", 50f, 61f, 7f, gri, orta = true, a = ara(0.45f, 0.6f)); for (i in 0..3) { val k = ara(0.55f + i * 0.08f, 0.7f + i * 0.08f); kaydir(0f, 8f * (1 - k)) { kutu(12f + i * 19.5f, 68f, 17f, 22f, 3f, a = k); yazi("?", 20.5f + i * 19.5f, 82f, 8f, gri, orta = true, a = k) } } },
            Kare("Desteye basılı tut", "İçine girmeden kart ekle, adını değiştir, arşivle ya da sil. Arşivlenen destenin tekrar günleri donar.") {
                satir(14f, "Biyoloji 9", "42 kart"); satir(30f, "Günlük Arapça", "61 kart"); val k = ara(0.4f, 0.6f); parmak(40f, 20f, ara(0.1f, 0.38f) * (1 - k), 1f - k)
                kaydir(0f, 40f * (1 - k)) { kutu(8f, 50f, 84f, 42f, 6f, a = k); listOf("Kart ekle", "Adını değiştir", "Arşivle").forEachIndexed { i, s -> yazi(s, 15f, 63f + i * 11f, 5.4f, a = k) } } })),

        Konu("gorev", "Görevler", "Bugünün işleri, gruplar, hatırlatma", listOf(
            Kare("Özet ve sekmeler", "Özet'te bütün işlerin bir arada durur. Üstteki sekmeye dokununca yalnız o grubu görürsün: okul, ev, arayacakların. “+” yeni grup açar.") {
                val k = ara(0.45f, 0.6f); listOf("Özet", "Okul", "Ev", "+").forEachIndexed { i, s -> dugme(s, 8f + i * 22f, 12f, if (i == 3) 12f else 20f, 11f, if (k < .5f) i == 0 else i == 1) }
                listOf("Koli listesi", "Afişi bas", "Musluk tamiri").forEachIndexed { i, s -> satir(32f + i * 17f, s, listOf("Okul", "Dernek", "Ev")[i]); if (k > 0f) kutu(8f, 30f + i * 17f, 84f, 16f, 0f, Look.bg, 0, k) }
                listOf("Koli listesi", "Depoyu düzenle").forEachIndexed { i, s -> if (k > .5f) satir(32f + i * 17f, s) }
                parmak(mix(70f, 40f, ara(0.1f, 0.38f)), mix(84f, 19f, ara(0.1f, 0.38f)), dokun(0.4f, 0.16f), 1f - ara(0.6f, 0.75f)) },
            Kare("Bugüne ekle", "“+ Ekle”ye dokun, işi yaz. İstersen Ahiret Yolum'dan bir maddeyi de bugünün işi yaparsın. Bir iş bitmeden sosyal medya açılmasın istersen işe basılı tut, “Bu bitmeden açılmasın” de.") {
                yazi("BUGÜN", 10f, 16f, 4.6f, mavi); val k = ara(0.45f, 0.65f); satir(22f, "Kur'an 2 sayfa", renk = mavi); kaydir(0f, -6f * (1 - k)) { if (k > 0f) { kutu(10f, 37f, 80f, 12f, a = k); yazi("Veli toplantısı", 15f, 44.7f, a = k) } }
                val y = mix(46f, 60f, k); yazi("+  Ekle", 12f, y, 5.2f, mavi); parmak(mix(60f, 20f, ara(0.05f, 0.3f)), mix(84f, 45f, ara(0.05f, 0.3f)), dokun(0.32f, 0.14f), 1f - ara(0.5f, 0.65f)) },
            Kare("Daireye dokun: bitti", "Soldaki daire üç saniyede dolar, sonra iş biter. Yanlış dokunduysan dolmadan yeniden dokun. Biten iş gün sonunda “Yapılanlar”a geçer. Yazıya dokunmak menüyü açar.") {
                satir(24f, "Kermes afişi"); satir(40f, "Kitap iadesi"); val k = ara(0.45f, 0.65f); cizgi(floatArrayOf(14f, 30f, 40f, 30f), gri, 0.8f, k); tik(80f, 30f, yesil, k); daire(12f, 30f, 2.2f, gri, kalin = .6f); parmak(mix(60f, 13f, ara(0.1f, 0.4f)), mix(80f, 31f, ara(0.1f, 0.4f)), dokun(0.4f, 0.16f), 1f - ara(0.7f, 0.85f)) },
            Kare("Aradın, haber bekliyorsun", "İşe basılı tut, “Durum yaz” de. Ne olduğunu yaz, ne zaman dönüleceğini seç. Yanında küçük bir işaret kalır; dokununca durumu açılır. Günü gelince iş kendisi geri gelir.") {
                satir(20f, "Belediyeyi ara"); val k = ara(0.45f, 0.65f); daire(83f, 26f, 3.4f, mavi, kalin = 0.7f); cizgi(floatArrayOf(83f, 26f, 83f, 24f), mavi, 0.7f); cizgi(floatArrayOf(83f, 26f, 84.6f, 26.8f), mavi, 0.7f); parmak(mix(60f, 83f, ara(0.1f, 0.38f)), mix(70f, 27f, ara(0.1f, 0.38f)), dokun(0.4f, 0.16f), 1f - ara(0.6f, 0.75f))
                yazi("Bekliyor · Pazartesi", 15f, 42f, 5f, mavi, a = k); yazi("Aradım, evrak hazırlanıyor", 15f, 52f, 5f, a = k) },
            Kare("Basılı tut: saat ve taşıma", "Saat verip kaç dakika önce haber geleceğini seçersin. Başka gruba taşımak, arşivlemek ve silmek de bu menüde. Aranacak kişiye de saat verilir; vakti gelince “Ara” düğmesiyle hatırlatır.") {
                satir(14f, "Dernek toplantısı", if (t > 0.9f) "18:00" else "", renk = mavi); val k = ara(0.4f, 0.6f); parmak(40f, 20f, ara(0.1f, 0.38f) * (1 - k), 1f - k)
                kaydir(0f, 40f * (1 - k)) { kutu(8f, 44f, 84f, 48f, 6f, a = k); listOf("Bugüne ekle", "Saat ve hatırlatma", "Başka gruba taşı").forEachIndexed { i, s -> yazi(s, 15f, 58f + i * 12f, 5.4f, if (i == 1 && t > 0.8f) mavi else fg, a = k) } } })),

        Konu("bugun", "Bugün", "Bekleyen bildirimler, kullanımın", listOf(
            Kare("Bekletilen bildirimler", "Odak saatinde öncelikli olmayan bildirimler burada birikir. Dokununca açılır, × ile silinir.") {
                yazi("BİLDİRİMLER", 10f, 16f, 4.6f, gri); listOf("Okul grubu · 12", "Alışveriş · 3", "Haberler · 7").forEachIndexed { i, s -> val k = ara(0.05f + i * 0.2f, 0.3f + i * 0.2f); kaydir(0f, -8f * (1 - k)) { kutu(10f, 22f + i * 17f, 80f, 14f, a = k); yazi(s, 16f, 31f + i * 17f, 5.2f, a = k); yazi("×", 83f, 31.3f + i * 17f, 6f, gri, orta = true, a = k) } } },
            Kare("Muhasebe kartı", "Bugün telefonda ne kadar kaldığını ve kaç kez kilit açtığını yazar. Dokununca ayrıntısı açılır.") {
                kutu(10f, 24f, 80f, 26f, 5f, cizgi = if (t > .5f) mavi else Look.cardStroke); yazi("Muhasebe  ›", 16f, 35f, 6f); yazi("Bugün 2 sa 10 dk", 16f, 44f, 5f, gri); val k = ara(0.55f, 0.75f)
                if (k > 0f) { val v = listOf(.5f, .8f, .4f, .9f, .6f); v.forEachIndexed { i, h -> kutu(18f + i * 14f, 90f - 28f * h * k, 9f, 28f * h * k, 1.5f, if (i == 4) mavi else gri, 0) } }
                parmak(mix(80f, 60f, ara(0.1f, 0.42f)), mix(84f, 38f, ara(0.1f, 0.42f)), dokun(0.44f, 0.16f), 1f - ara(0.6f, 0.75f)) },
            Kare("Sayfayı kendine göre düzenle", "Sağ üstteki “Düzenle” ile bölümleri gizle, sırala ya da yeni gösterge ekle. Bölüme basılı tutmak da aynı menüyü açar.") {
                yazi("Düzenle", 80f, 14f, 5f, mavi, orta = true); val k = ara(0.3f, 0.7f); satir(mix(22f, 38f, k), "☑  Muhasebe", "≡"); satir(54f, "☐  Seri", "≡"); satir(mix(38f, 22f, k), "☑  Bildirimler", "≡", cizgi = mavi); parmak(76f, mix(44f, 28f, k), 0f, 1f - ara(0.75f, 0.9f)) })),

        Konu("muhasebe", "Muhasebe", "Vaktin nereye gitti, ne değişti", listOf(
            Kare("Dört sekme", "Özet: harita, öneriler, toplam süren. Telefon: saatler ve günler. Uygulamalar: en çok neyi açtığın. Kendim: vazgeçtiklerin, öğrendiklerin. Üstten gün, hafta ya da ay seç.") {
                val n = (t * 4.4f).toInt().coerceAtMost(3); listOf("Özet", "Telefon", "Uygulama", "Kendim").forEachIndexed { i, s -> yazi(s, 18f + i * 21.5f, 18f, 4.8f, if (i == n) fg else gri, orta = true); if (i == n) kutu(9f + i * 21.5f, 21f, 18f, .9f, .4f, mavi, 0) }
                listOf("Gün", "Hafta", "Ay").forEachIndexed { i, s -> dugme(s, 10f + i * 22f, 28f, 20f, 9f, i == 0) }
                kutu(10f, 44f, 80f, 44f, 5f); when (n) { 0 -> { yazi("2 sa 10 dk", 16f, 60f, 10f); yazi("Dünden 25 dk az", 16f, 72f, 5f, gri) }; 1 -> listOf(.3f, .6f, .9f, .5f, .7f).forEachIndexed { i, h -> kutu(18f + i * 14f, 84f - 32f * h, 8f, 32f * h, 1.5f, gri, 0) }
                    2 -> listOf("WhatsApp" to "48 dk", "YouTube" to "31 dk", "Chrome" to "12 dk").forEachIndexed { i, (x, y) -> yazi(x, 16f, 57f + i * 11f, 5.2f); yazi(y, 80f, 57f + i * 11f, 4.6f, gri, orta = true) }; else -> { yazi("5 kez vazgeçtin", 16f, 60f, 6.4f); yazi("20 kart, 6 sayfa", 16f, 73f, 6.4f) } } },
            Kare("Vaktin nereye gitti", "Telefon sekmesindeki çubuklardan birine dokununca o gün açılır; önceki döneme göre azaldı mı, arttı mı yazar.") {
                val v = listOf(95, 210, 60, 130, 180, 240, 75); v.forEachIndexed { i, m -> val k = ara(0.03f + i * 0.05f, 0.25f + i * 0.05f); val h = 46f * m / 240 * k; val on = i == 5 && t > 0.7f
                    kutu(10f + i * 11.7f, 72f - h, 8f, h, 1.5f, if (on) mavi else gri, 0); yazi("${m / 60}:${"%02d".format(m % 60)}", 14f + i * 11.7f, 70f - h, 3.4f, if (on) mavi else gri, orta = true, a = k); yazi(listOf("P", "S", "Ç", "P", "C", "C", "P")[i], 14f + i * 11.7f, 78f, 3.8f, gri, orta = true) }
                yazi("Cumartesi · 4 sa", 50f, 90f, 5.4f, orta = true, a = ara(0.72f, 0.85f)); parmak(72f, mix(92f, 52f, ara(0.4f, 0.64f)), dokun(0.65f, 0.14f), ara(0.38f, 0.45f) * (1f - ara(0.85f, 0.95f))) },
            Kare("Akşam raporu", "Akşam “Günün nasıl geçti?” bildirimi gelir: bir sayı, birkaç cümle, en çok bir öneri. “Muhasebeye bak” o günün ayrıntısını açar.") {
                yazi("BUGÜN TELEFONDA", 12f, 18f, 4.2f, mavi); yazi("2 sa 10 dk", 12f, 34f, 12f); val k = ara(0.2f, 0.35f); yazi("Dün bu saate göre 25 dk az.", 12f, 47f, 5.4f, a = k); yazi("En çok WhatsApp: 48 dk.", 12f, 56f, 5.4f, a = ara(0.3f, 0.45f)); yazi("Muhasebeye bak  ›", 12f, 76f, 5.8f, mavi, a = ara(0.4f, 0.55f))
                parmak(mix(80f, 34f, ara(0.5f, 0.68f)), mix(92f, 75f, ara(0.5f, 0.68f)), dokun(0.7f, 0.14f), ara(0.48f, 0.55f)) })),

        Konu("gelisim", "Gelişim haritası", "Köşeler neden uzar, nasıl okunur", listOf(
            Kare("Yaptıkça köşe uzar", "Uygulama son 4 haftana bakar. Hedefin günde 5 sayfaysa ve hiç okumadıysan Okuma köşesi ortadadır; okudukça dışarı uzar, hedefini tutturunca en dışa varır.") {
                val k = ara(0.2f, 0.7f); harita(listOf(.6f, .5f, mix(.08f, 1f, k), .4f, .5f, .35f), null, 2); yazi("Günde ${mix(0f, 5f, k).toInt()} sayfa", 50f, 90f, 5.6f, mavi, orta = true) },
            Kare("Geliştin mi, buradan anla", "Dolu alan son 4 haftan, kesikli çizgi ondan önceki 4 haftan. Dolu alan çizginin dışına taştıysa o konuda gelişmişsin. Yalnız kendi önceki hâlinle kıyaslanırsın.") {
                val k = ara(0.25f, 0.75f); val o = listOf(.45f, .6f, .4f, .35f, .5f, .3f); val y = listOf(.8f, .65f, .85f, .5f, .7f, .55f); harita(o.indices.map { mix(o[it], y[it], k) }, o); yazi("Önceki hâlin", 27f, 90f, 4.8f, gri, orta = true); yazi("Şimdi", 74f, 90f, 4.8f, mavi, orta = true) },
            Kare("Köşeye dokun, sebebini gör", "Büyüdü mü, küçüldü mü, neden: hepsi yazar. İstemediğin köşeyi “Bu köşeyi gösterme” ile kaldırırsın.") {
                val k = ara(0.45f, 0.6f); harita(listOf(.8f, .65f, .85f, .5f, .7f, .55f), listOf(.45f, .6f, .4f, .35f, .5f, .3f), if (k > .5f) 2 else -1); yazi("84 sayfa okudun, önce 60", 50f, 90f, 5f, a = k, orta = true); parmak(mix(88f, 71f, ara(0.1f, 0.38f)), mix(82f, 55f, ara(0.1f, 0.38f)), dokun(0.4f, 0.16f), 1f - ara(0.65f, 0.8f)) })),

        Konu("kuran", "Kur'an ve Okuma", "Kaldığın yer, ayraç, karta çevirme", listOf(
            Kare("Kaldığın yerden devam", "Mushaf, meal ya da kendi PDF ve EPUB kitapların: açınca son sayfan gelir.") {
                kutu(10f, 14f, 80f, 24f, 5f, cizgi = yesil); yazi("Kaldığın yerden devam et", 16f, 25f, 5.4f, yesil); yazi("Bakara · s. 21", 16f, 33f, 4.6f, gri); val k = ara(0.5f, 0.7f)
                if (k > 0f) { kutu(16f, 12f, 68f, 80f, 4f, a = k); for (i in 0..7) kutu(24f, 24f + i * 8f, 52f - (i % 3) * 5f, 1.6f, 0.8f, gri, 0, k * 0.7f); yazi("21", 50f, 88f, 4f, gri, orta = true, a = k) }; parmak(mix(70f, 50f, ara(0.1f, 0.4f)), mix(80f, 28f, ara(0.1f, 0.4f)), dokun(0.4f, 0.16f), 1f - k) },
            Kare("Tam ekran oku, kaldığın yere dön", "Kitapta sayfanın ortasına dokununca tam ekran olur, sayfayı parmağınla çevirirsin; yeniden dokununca arama ve ayraç gelir; Kur'an'da üstteki ⛶ aynı işi yapar. Yarıda çıkarsan ana ekranda “Devam et” satırı çıkar.") {
                val k = ara(0.3f, 0.45f); val z = ara(0.62f, 0.75f)
                if (z < 1f) { kutu(14f, 6f, 72f, 88f, 5f); for (i in 0..7) kutu(22f, 24f + i * 7f, 56f - (i % 3) * 6f, 1.6f, 0.8f, gri, 0, 0.7f); yazi("‹ Kitaplar", 20f, 15f, 4.4f, gri, a = 1f - k); yazi("sonraki ›", 62f, 89f, 4.4f, gri, a = 1f - k); yazi("42 / 310 · 21:15", 50f, 90f, 3.6f, gri, orta = true, a = k) }
                if (z > 0f) { kutu(5f, 5f, 90f, 90f, 0f, Look.bg, 0, z); yazi("21:16", 14f, 34f, 15f, a = z); kutu(12f, 46f, 76f, 14f, 4f, a = z); yazi("Devam et: Kitap · s. 42", 17f, 54.8f, 5f, mavi, a = z); yazi("×", 81f, 55f, 6f, gri, orta = true, a = z) }
                parmak(50f, 50f, dokun(0.2f, 0.16f), 1f - ara(0.4f, 0.5f)) },
            Kare("Okudukça ayracı ilerlet", "Çevirdiğin sayfa kendiliğinden sayılmaz. Mushafta alttaki “Ayraç”a dokunup buraya koy; kaç sayfa okuduğunu sorar ve Ahiret Yolum'a ekler. Kitapta aynı iş menüdeki “Okudum”da.") {
                kutu(16f, 8f, 68f, 56f, 4f); for (i in 0..4) kutu(24f, 17f + i * 8f, 52f - (i % 3) * 5f, 1.6f, 0.8f, gri, 0, 0.7f); yazi("23", 50f, 61f, 4f, gri, orta = true); val k = ara(0.5f, 0.65f)
                if (k > 0f) kutu(74f, 8f, 4f, 15f * k, 1f, yesil, 0); dugme("Ayraç", 36f, 68f, 28f, 10f, t > 0.42f && t < 0.6f); yazi("Bugün 2 / 2 sayfa ✓", 50f, 91f, 5.6f, yesil, orta = true, a = ara(0.65f, 0.8f))
                parmak(mix(74f, 50f, ara(0.1f, 0.4f)), mix(92f, 73f, ara(0.1f, 0.4f)), dokun(0.4f, 0.16f), 1f - ara(0.6f, 0.75f)) },
            Kare("Yazıya basılı tut", "Kitapta bir cümleyi seç: favorilere ekle, kopyala ya da karta çevir; kart “Kitaplardan” destesinde seni bekler.") {
                for (i in 0..5) { if (i == 2) kutu(12f, 34f, 76f * ara(0.35f, 0.65f), 7f, 1f, KartPage.soft(mavi, 90), 0); kutu(14f, 17f + i * 10f, 72f - (i % 3) * 7f, 1.8f, 0.9f, gri, 0, 0.8f) }
                val k = ara(0.7f, 0.85f); dugme("Favorilere ekle", 8f, 78f, 31f, 11f, a = k); dugme("Kopyala", 41f, 78f, 22f, 11f, a = k); dugme("Karta çevir", 65f, 78f, 27f, 11f, a = k); parmak(mix(14f, 84f, ara(0.35f, 0.65f)), 40f, dokun(0.1f, 0.25f), 1f - k) })),

        Konu("bildirim", "Bildirimler", "Hangisi hemen, hangisi sonra", listOf(
            Kare("Acil olan hemen gelir", "Arama, SMS, kişilerden gelen mesaj, banka, kargo ve doğrulama kodu hiç bekletilmez.") {
                listOf("Annem arıyor", "Doğrulama kodu", "Kargon yola çıktı").forEachIndexed { i, s -> val k = ara(0.08f + i * .22f, 0.24f + i * .22f); kaydir(0f, -8f * (1 - k)) { kutu(10f, 18f + i * 22f, 80f, 16f, 5f, cizgi = yesil, a = k); yazi(s, 16f, 28f + i * 22f, 5.6f, a = k); tik(82f, 26f + i * 22f, yesil, k) } } },
            Kare("Acelesi olmayan toplanır", "Toplamayı açarsan alışveriş, sosyal medya, video, oyun, haber ve e-posta birikir, namazlardan sonra tek satırda gelir. Hiçbiri silinmez. Ayarlar › Bildirimler › Bildirim düzeni'nden açılır, zamanı oradan seçilir.") {
                val k = ara(0.45f, 0.7f); listOf("Alışveriş", "Sosyal medya", "Haber").forEachIndexed { i, s -> val y = mix(14f + i * 17f, 62f, k); kutu(10f, y, 80f, 13f, a = 1f - k); yazi(s, 16f, y + 8.4f, 5.4f, a = 1f - k) }
                if (k > .5f) { kutu(10f, 40f, 80f, 24f, 5f, cizgi = mavi, a = k); yazi("Öğleden sonra", 16f, 50f, 4.6f, gri, a = k); yazi("Alışveriş 5 · Sosyal medya 9", 16f, 59f, 5.2f, a = k, en = 70f) } },
            Kare("Uygulamayı ayır", "Bildirim düzeni'nde bir gruba ya da tek bir uygulamaya dokun: hemen gelsin, toplansın ya da sussun. Grubun kendisi değişmez, yalnız o uygulama ayrılır.") {
                satir(14f, "Alışveriş", "toplanır"); val k = ara(0.42f, 0.58f); listOf("Hemen gelsin", "Toplansın", "Sussun").forEachIndexed { i, s -> dugme(s, 14f, 38f + i * 17f, 72f, 14f, i == 0 && t > .74f, a = k) }
                parmak(mix(70f, 50f, ara(0.05f, 0.3f)), mix(if (t < .5f) 70f else 20f, if (t < .5f) 20f else 45f, if (t < .5f) ara(0.05f, 0.3f) else ara(0.55f, 0.7f)), dokun(0.33f, 0.14f) + dokun(0.72f, 0.12f)) })),

        Konu("pin", "PIN ve veli sayfası", "Kuralı gevşetmek kime bağlı", listOf(
            Kare("PIN gevşetmeyi korur", "PIN açıkken engeli kaldırmak ya da süreyi artırmak PIN ister. Kuralı sıkılaştırmak istemez. PIN'i güvendiğin birine koydurursan kendin de kolayca vazgeçemezsin.") {
                yazi("Engeli kaldır", 50f, 22f, 6.4f, orta = true); for (i in 0..3) { val on = t > .15f + i * .14f; daire(32f + i * 12f, 48f, 3.4f, if (on) mavi else gri, 1f, if (on) 0f else .7f) }; yazi("PIN", 50f, 66f, 5f, gri, orta = true); tik(50f, 82f, yesil, ara(0.75f, 0.9f)) },
            Kare("Kurtarma kodu", "PIN koyunca bir kurtarma kodu verilir. Bir yere yaz: PIN unutulursa kapıyı o açar.") {
                kutu(14f, 30f, 72f, 26f, 5f, cizgi = mavi); yazi("K7F2 · 9QXM", 50f, 46f, 8f, orta = true, a = ara(0.1f, 0.4f)); yazi("Bir kâğıda yaz", 50f, 74f, 5.6f, gri, orta = true, a = ara(0.5f, 0.7f)) },
            Kare("Veli sayfası", "Çocuğun telefonunda kuralları tek yerden değiştirirsin: hangi günler açık, hangi uygulama kapalı, günde kaç dakika. “Kaydet” deyince hemen geçerli olur.") {
                yazi("Oyun", 10f, 20f, 6f); listOf("P", "S", "Ç", "P", "C", "C", "P").forEachIndexed { i, s -> val on = i >= 5 || t < .15f + i * .07f; kutu(10f + i * 11.6f, 26f, 10f, 11f, 2.5f, if (on) mavi else Look.card, if (on) 0 else Look.cardStroke); yazi(s, 15f + i * 11.6f, 33.4f, 4.6f, if (on) Look.bg else gri, orta = true) }
                satir(46f, "YouTube", if (t > .62f) "30 dk" else "", renk = mavi); dugme("Kaydet", 10f, 74f, 80f, 13f, true); parmak(50f, mix(96f, 80f, ara(0.68f, 0.8f)), dokun(0.82f, 0.12f), ara(0.66f, 0.72f)) })),

        Konu("yedek", "Yedekleme", "Telefon değişince ne olur", listOf(
            Kare("Her gün kendiliğinden", "Uygulama her gün İndirilenler › SadeceTelefon klasörüne yedek alır: ayarların, planın, görevlerin, kayıtların. Uygulamayı silsen de o dosya kalır.") {
                for (i in 0..2) { val k = ara(0.1f + i * .22f, 0.28f + i * .22f); kaydir(0f, -10f * (1 - k)) { kutu(18f, 60f - i * 20f, 64f, 15f, 3f, cizgi = if (i == 2) mavi else Look.cardStroke, a = k); yazi(listOf("29 Aralık", "30 Aralık", "31 Aralık")[i], 25f, 69.4f - i * 20f, 5.4f, a = k); tik(74f, 67f - i * 20f, yesil, k) } } },
            Kare("Telefonu sıfırlamadan önce", "Sıfırlayınca telefondaki dosyalar da gider. Önce “Gönder” ile yedeği kendine WhatsApp'tan ya da e-postayla at.") {
                kutu(10f, 34f, 26f, 40f, 5f); kutu(64f, 34f, 26f, 40f, 5f, cizgi = yesil); yazi("eski", 23f, 84f, 4.6f, gri, orta = true); yazi("yeni", 77f, 84f, 4.6f, gri, orta = true); val k = ara(0.2f, 0.7f); val x = mix(23f, 77f, k); val y = 54f - 24f * Math.sin(Math.PI * k).toFloat(); kutu(x - 6f, y - 5f, 12f, 10f, 2f, mavi, 0); yazi("zip", x, y + 1.6f, 4f, Look.bg, orta = true) },
            Kare("Geri yükle", "Yeni telefonda uygulamayı kur, Ayarlar › Yedekleme › Yedekten geri yükle de ve dosyayı seç. Her şey kaldığı yerden sürer; yalnız izinleri yeniden vermen gerekir.") {
                satir(18f, "31 Aralık", if (t > .4f) "seçili" else "", cizgi = if (t > .4f) mavi else Look.cardStroke, renk = mavi); satir(35f, "30 Aralık"); val k = ara(0.5f, 0.85f); kutu(10f, 66f, 80f, 5f, 2.5f); kutu(10f, 66f, 80f * k, 5f, 2.5f, yesil, 0); yazi("Hepsi geri geldi", 50f, 86f, 5.6f, yesil, orta = true, a = ara(0.85f, 0.95f)); parmak(mix(70f, 40f, ara(0.05f, 0.3f)), mix(80f, 24f, ara(0.05f, 0.3f)), dokun(0.34f, 0.14f), 1f - ara(0.5f, 0.6f)) })))
}
