package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import kotlin.math.abs

/**
 * Eşit sütunlu ızgara. [onSira] verilirse içindekiler parmakla taşınır: basılı tutup sürükle, ötekiler kenara çekilir, bırakınca oturur.
 * Tek sütunda yükseklikler farklı olabilir (ana ekranın parçaları).
 */
@SuppressLint("ViewConstructor")
class Izgara(ctx: Context, private val cols: Int, private val gap: Int) : ViewGroup(ctx) {
    /** Yeni sıra: çocukların tag'leri */
    var onSira: ((List<String>) -> Unit)? = null

    private fun list() = (0 until childCount).map { getChildAt(it) }
    private fun cw(w: Int) = (w - gap * (cols - 1)) / cols

    /** Verilen sırada her birinin sol üst köşesi */
    private fun yerler(l: List<View>): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>(); var y = 0; val w = cw(width)
        for (row in l.chunked(cols)) { row.indices.forEach { out += it * (w + gap) to y }; y += row.maxOf { it.measuredHeight } + gap }
        return out
    }

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws); val c = MeasureSpec.makeMeasureSpec(cw(w), MeasureSpec.EXACTLY); var h = 0
        for (row in list().chunked(cols)) {
            row.forEach { it.measure(c, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)) }
            val m = row.maxOf { it.measuredHeight }
            row.forEach { if (it.measuredHeight != m) it.measure(c, MeasureSpec.makeMeasureSpec(m, MeasureSpec.EXACTLY)) }
            h += m + gap
        }
        setMeasuredDimension(w, (h - gap).coerceAtLeast(0))
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val v = list(); yerler(v).forEachIndexed { i, (x, y) -> v[i].layout(x, y, x + v[i].measuredWidth, y + v[i].measuredHeight) }
    }

    // ---- sürükleme
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var tut: View? = null; private var suruyor = false; private var oturuyor = false
    private var sx = 0f; private var sy = 0f; private var rx = 0f; private var ry = 0f; private var gx = 0f; private var gy = 0f
    private var sira: List<View> = emptyList()
    private val bas = Runnable { basla() }
    private fun scroller(): ScrollView? { var p = parent; while (p != null) { if (p is ScrollView) return p; p = p.parent }; return null }

    private fun altta(e: MotionEvent): View? {
        val x = e.x.toInt(); val y = e.y.toInt()
        val c = list().firstOrNull { x in it.left until it.right && y in it.top until it.bottom } ?: return null
        return if (icte(c, e.rawX, e.rawY)) null else c
    }
    /** Parmak içteki başka bir ızgaranın öğesindeyse taşınacak olan odur */
    private fun icte(v: View, x: Float, y: Float): Boolean {
        if (v is Izgara) return v.onSira != null && v.list().any { c -> val p = IntArray(2); c.getLocationOnScreen(p); x >= p[0] && x < p[0] + c.width && y >= p[1] && y < p[1] + c.height }
        return v is ViewGroup && (0 until v.childCount).any { icte(v.getChildAt(it), x, y) }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (onSira == null) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (oturuyor) return true
                tut = altta(e); suruyor = false; sx = e.rawX; sy = e.rawY; rx = sx; ry = sy
                if (tut != null) postDelayed(bas, 140)
            }
            MotionEvent.ACTION_MOVE -> { kipirda(e); return suruyor }
            else -> birak()
        }
        return false
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (onSira == null) return false
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> return tut != null && !oturuyor; MotionEvent.ACTION_MOVE -> kipirda(e); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> birak() }
        return true
    }

    private fun kipirda(e: MotionEvent) {
        rx = e.rawX; ry = e.rawY
        if (suruyor) { tasi(); return }
        if (tut == null || (abs(rx - sx) < slop && abs(ry - sy) < slop)) return
        // sayfa kayabiliyorsa hızlı hareket kaydırmadır; kayamıyorsa hemen taşınır
        val s = scroller(); removeCallbacks(bas)
        if (s != null && abs(ry - sy) > abs(rx - sx) && s.canScrollVertically(if (ry < sy) 1 else -1)) tut = null else basla()
    }

    private fun basla() {
        val v = tut ?: return
        if (suruyor) return
        suruyor = true; sira = list(); parent?.requestDisallowInterceptTouchEvent(true)
        val p = IntArray(2); v.getLocationOnScreen(p); gx = sx - p[0]; gy = sy - p[1]
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        v.translationZ = 20f; v.animate().scaleX(1.04f).scaleY(1.04f).setDuration(110).start()
        var ust: View? = this; while (ust is ViewGroup && ust !is ScrollView) { ust.clipChildren = false; ust = ust.parent as? View }
        postDelayed(kaydir, 16)
    }

    /** Parmak kenara gelince sayfa kendiliğinden kayar */
    private val kaydir = object : Runnable { override fun run() {
        if (!suruyor) return
        scroller()?.let { s -> val p = IntArray(2); s.getLocationOnScreen(p); val k = context.dp(56); val adim = context.dp(7)
            val d = if (ry < p[1] + k) -adim else if (ry > p[1] + s.height - k) adim else 0
            if (d != 0 && s.canScrollVertically(d)) { s.scrollBy(0, d); tasi() } }
        postDelayed(this, 16)
    } }

    private fun tasi() {
        val v = tut ?: return
        val p = IntArray(2); getLocationOnScreen(p)
        val x = if (cols == 1) 0f else rx - p[0] - gx; val y = ry - p[1] - gy
        v.translationX = x - v.left; v.translationY = y - v.top
        val oteki = sira - v
        val i = if (cols == 1) yerler(oteki).withIndex().count { (n, q) -> q.second + oteki[n].measuredHeight / 2 < y }
            else yerler(sira).withIndex().minByOrNull { (_, q) -> val dx = q.first - x; val dy = q.second - y; dx * dx + dy * dy }!!.index
        val yeni = oteki.toMutableList().apply { add(i.coerceIn(0, size), v) }
        if (yeni == sira) return
        sira = yeni; performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        yerler(sira).forEachIndexed { n, (a, b) -> val c = sira[n]; if (c !== v) c.animate().translationX((a - c.left).toFloat()).translationY((b - c.top).toFloat()).setDuration(150).start() }
    }

    private fun birak() {
        removeCallbacks(bas); val v = tut; tut = null
        if (!suruyor || v == null) return
        suruyor = false; oturuyor = true
        val (a, b) = yerler(sira)[sira.indexOf(v)]
        v.animate().translationX((a - v.left).toFloat()).translationY((b - v.top).toFloat()).scaleX(1f).scaleY(1f).setDuration(130).withEndAction { yerlestir(sira) }.start()
    }

    private fun yerlestir(l: List<View>) {
        val eski = list(); oturuyor = false
        l.forEach { it.animate().cancel(); it.translationX = 0f; it.translationY = 0f; it.translationZ = 0f; it.scaleX = 1f; it.scaleY = 1f }
        if (l == eski) return
        removeAllViews(); l.forEach { addView(it) }
        onSira?.invoke(l.map { it.tag as String })
    }
    /** Ekran okuyucu için: sürüklemeden taşır */
    fun kaydirBir(v: View, d: Int) { val l = list().toMutableList(); val i = l.indexOf(v); val j = i + d; if (i < 0 || j !in l.indices) return; l.removeAt(i); l.add(j, v); yerlestir(l) }
}

/** Ana ekranın düzenleme kipi: ana ekranın aynısı, parçalar parmakla taşınır. Her değişiklik o anda yazılır; geri basınca öyle kalır. */
@SuppressLint("ViewConstructor")
class Duzen(private val a: Activity, private val k: Kaynak) : ScrollView(a) {
    interface Kaynak {
        fun yazi(id: String): String
        fun uygulamalar(): List<Pair<View, String>>
        fun uygulamaIzgara(): Izgara
        fun araclar(): List<Pair<View, String>>
        fun aracIzgara(): Izgara
        fun liste(): List<AppEntry>
        fun bitti()
    }
    private val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(12), a.dp(20), a.dp(40)) }
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT; private val MP = ViewGroup.LayoutParams.MATCH_PARENT

    init { isFillViewport = true; isVerticalScrollBarEnabled = false; isClickable = true; addView(col); ciz() }

    private fun hap(t: String, dolu: Boolean = false, f: () -> Unit) = a.label(t, 14f, if (dolu) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8)); minHeight = a.dp(38)
        background = if (dolu) KartPage.round(a, 19, if (Look.colored) Look.accent else Look.fg) else KartPage.round(a, 19, 0, Look.cardStroke)
        setOnClickListener { a.buzz(); f() }
    }
    private fun satir(vararg v: View) = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(8), 0, 0); v.forEach { addView(it, LinearLayout.LayoutParams(W, W).apply { rightMargin = a.dp(8) }) } }
    private fun sustur(v: View) { v.setOnClickListener(null); v.isClickable = false; v.setOnLongClickListener(null); v.isLongClickable = false; if (v is ViewGroup) for (i in 0 until v.childCount) sustur(v.getChildAt(i)) }

    /** Taşınabilir öğe: köşesinde "−" */
    private fun kutu(ic: View, id: String, ad: String, cerceve: Boolean, sil: () -> Unit): FrameLayout = FrameLayout(a).apply {
        tag = id; contentDescription = Dil.c(ad)
        val b = a.dp(if (cerceve) 12 else 0)
        if (cerceve) background = GradientDrawable().apply { cornerRadius = a.dp(18).toFloat(); setColor(0); setStroke(a.dp(1), Look.dim, a.dp(5).toFloat(), a.dp(4).toFloat()) }
        addView(ic, FrameLayout.LayoutParams(MP, W).apply { setMargins(b, b, if (cerceve && id != "uygulama" && id != "arac") a.dp(40) else b, b) })
        addView(FrameLayout(a).apply {
            contentDescription = Dil.c("$ad: kaldır")
            addView(a.label("−", 17f, Look.bg).apply { gravity = Gravity.CENTER; includeFontPadding = false; background = KartPage.round(a, 11, Look.fg) }, FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.TOP or Gravity.END).apply { setMargins(0, a.dp(if (cerceve) 9 else 1), a.dp(if (cerceve) 9 else 1), 0) })
            setOnClickListener { a.buzz(); sil() }
        }, FrameLayout.LayoutParams(a.dp(40), a.dp(40), Gravity.TOP or Gravity.END))
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(h: View, n: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(h, n)
                n.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.duzen_once, Dil.t("Öne taşı"))); n.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.duzen_sonra, Dil.t("Sona taşı"))) }
            override fun performAccessibilityAction(h: View, x: Int, b: android.os.Bundle?): Boolean { val d = when (x) { R.id.duzen_once -> -1; R.id.duzen_sonra -> 1; else -> return super.performAccessibilityAction(h, x, b) }
                (h.parent as? Izgara)?.kaydirBir(h, d); return true }
        }
    }

    private fun parca(id: String): View {
        val ad = Ev.ADLAR[id]!!
        val ic: View = when (id) {
            "uygulama", "arac" -> LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; val uyg = id == "uygulama"
                addView(a.label(ad, 13f, Look.gray).apply { setPadding(0, 0, 0, a.dp(8)) })
                val l = if (uyg) k.uygulamalar() else k.araclar()
                if (l.isNotEmpty()) addView((if (uyg) k.uygulamaIzgara() else k.aracIzgara()).apply {
                    l.forEach { (v, n) -> val key = v.tag as String; sustur(v)
                        addView(kutu(v, key, n, false) { if (uyg) Ev.uygulamaYaz(Ev.uygulamalar() - key) else Ev.aracYaz(Ev.secili() - key); ciz() }) }
                    onSira = { s -> if (uyg) Ev.uygulamaYaz(s + (Ev.uygulamalar() - s.toSet())) else Ev.aracYaz(s) }
                }, LinearLayout.LayoutParams(MP, W))
                addView(if (uyg) satir(hap("+ Uygulama") { uygulamaSec() }, hap("Görünüm: " + listOf("Kart", "Izgara", "Liste")[Look.favStyle.coerceIn(0, 2)]) { Db.favStyleRaw = (Look.favStyle + 1) % Look.FAV_STYLES.size; Look.load(); ciz() }.apply { contentDescription = Dil.c("Görünümü değiştir: $text") })
                    else satir(hap("+ Araç") { aracSec() }, hap("Görünüm: " + Ev.STIL[Ev.stil]) { Ev.stil = 1 - Ev.stil; ciz() }))
            }
            "vakit" -> a.label(k.yazi(id), 14f)
            "durum" -> a.label(k.yazi(id), 13f, Look.gray).apply { maxLines = 2 }
            "soz" -> a.label(k.yazi(id), 15f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.2f) }
            else -> a.label(k.yazi(id), 15f, if (id == "devam") Look.accent else Look.fg).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        }
        return kutu(ic, id, ad, true) { Ev.setAcik(id, false); ciz() }
    }

    fun ciz() {
        val y = scrollY; col.removeAllViews()
        col.addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(a.label("Sürükleyerek yerleştir", 15f, Look.gray), LinearLayout.LayoutParams(0, W, 1f)); addView(hap("Bitti", true) { k.bitti() }) })
        col.addView(TextClock(a).apply { format24Hour = "HH:mm"; format12Hour = "HH:mm"; textSize = 52f * Look.scale; setTextColor(Look.fg); typeface = Look.thin; includeFontPadding = false; setPadding(0, a.dp(10), 0, 0) }, LinearLayout.LayoutParams(W, W))
        val gun = java.text.SimpleDateFormat("d MMMM EEEE", Dil.yerel).format(java.util.Date())
        col.addView(hap(when (Ev.tarih) { 0 -> "$gun  ·  ${Ev.hicri()}"; 1 -> gun; else -> Ev.hicri() } + "   ⇄") { Ev.tarih = (Ev.tarih + 1) % 3; ciz() }.apply { contentDescription = Dil.c("Tarih: ${Ev.TARIH[Ev.tarih]}. Değiştirmek için dokun") },
            LinearLayout.LayoutParams(W, W).apply { topMargin = a.dp(8); bottomMargin = a.dp(14) })
        col.addView(Izgara(a, 1, a.dp(10)).apply {
            Ev.sira().filter { Ev.acik(it) }.forEach { addView(parca(it)) }
            onSira = { s -> Ev.siraYaz(s + Ev.sira().filter { it !in s }) }
        }, LinearLayout.LayoutParams(MP, W))
        val gizli = Ev.sira().filter { !Ev.acik(it) }
        if (gizli.isNotEmpty()) {
            col.addView(a.label("Ekle", 13f, Look.gray).apply { setPadding(0, a.dp(20), 0, 0) })
            gizli.chunked(2).forEach { r -> col.addView(satir(*r.map { id -> hap("+ " + Ev.ADLAR[id]) { Ev.setAcik(id, true); ciz() } }.toTypedArray())) }
        }
        post { scrollTo(0, y) }
    }

    private fun uygulamaSec() {
        val l = k.liste().distinctBy { it.key }.sortedWith(compareBy(java.text.Collator.getInstance(Dil.yerel)) { it.label }); if (l.isEmpty()) return
        val var_ = Ev.uygulamalar(); val s = BooleanArray(l.size) { l[it].key in var_ }
        Pencere(a).setTitle("Ana ekrandaki uygulamalar").setMultiChoiceItems(l.map { it.label }.toTypedArray(), s) { _, i, c -> s[i] = c }
            .setNegativeButton("Vazgeç", null).setPositiveButton("Tamam") { _, _ ->
                val sec = l.indices.filter { s[it] }.map { l[it].key }; val bilinen = l.map { it.key }.toSet()
                Ev.uygulamaYaz(var_.filter { it !in bilinen || it in sec } + sec.filter { it !in var_ }); ciz() }.show()
    }
    private fun aracSec() {
        val l = Ev.araclar(a); val var_ = Ev.secili(); val s = BooleanArray(l.size) { l[it].first in var_ }
        Pencere(a).setTitle("Araçlar\nEn çok ${Ev.EN_COK_ARAC} tane").setMultiChoiceItems(l.map { it.second }.toTypedArray(), s) { d, i, c ->
            s[i] = c; if (c && s.count { it } > Ev.EN_COK_ARAC) { s[i] = false; (d as AlertDialog).listView.setItemChecked(i, false); a.toast("En çok ${Ev.EN_COK_ARAC} araç; önce birini çıkar") } }
            .setNegativeButton("Vazgeç", null).setPositiveButton("Tamam") { _, _ -> val sec = l.indices.filter { s[it] }.map { l[it].first }; Ev.aracYaz(var_.filter { it in sec } + sec.filter { it !in var_ }); ciz() }.show()
    }
}
