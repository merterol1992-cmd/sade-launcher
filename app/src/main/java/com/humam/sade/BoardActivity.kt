package com.humam.sade

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.text.InputType
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pano düzenleyici (gömülebilir): resim ve notları sürükle, iki parmakla büyüt/küçült,
 * kalem / fosforlu kalem / şekiller, silgi, geri al / ileri al.
 * Hem ana ekrandaki pano sayfalarında hem tam ekran BoardActivity'de kullanılır.
 */
class BoardEditor(
    private val a: android.app.Activity,
    val board: Board,
    private val embedded: Boolean,
    private val onBack: () -> Unit = {},
    private val onBoardsChanged: () -> Unit = {}
) {
    lateinit var canvasView: BoardView
        private set
    /** Ana ekrandaki pano: düzenleme kapalıyken resim gibi durur, sayfa her yerinden kaydırılır; basılı tutunca açılır. */
    var editing = !embedded
        private set
    private val editViews = mutableListOf<View>()
    private var hintTv: TextView? = null
    private var doneTv: TextView? = null

    fun setEditing(on: Boolean) {
        if (!on) { dismissPopups(); satirBitir() }
        if (!embedded || editing == on) return
        editing = on
        // başka panoda araç çubuğunun yeri değiştiyse buna da uygula
        if (on && ::toolsBox.isInitialized && toolPos != Db.flagInt("toolPos")) placeTools(Db.flagInt("toolPos"))
        if (!on) { pad?.close(); if (canvasView.mode == BoardView.GROUP) setMode(BoardView.MOVE); canvasView.flushGroup() }
        editViews.forEach { it.visibility = if (on) View.VISIBLE else View.GONE }
        if (::dock.isInitialized) padBody()
        doneTv?.visibility = if (on) View.VISIBLE else View.GONE
        canvasView.locked = !on
        // düzenlerken ipucu satırı kalkar: yazı alanı büyüsün
        hintTv?.visibility = if (on) View.GONE else View.VISIBLE
        ipucu()
        if (on) { a.buzz(); stage.post { positionFloat() }
            if (!Db.flag("toolIconTip")) { Db.setFlag("toolIconTip", true); a.toast("Simgeye basılı tutunca adı çıkar · noktalı tutamaçtan çubuğu taşı") } }
    }
    /** Kilitliyken alttaki satır; panoda ezber bandı varsa hepsini tek dokunuşla kapatır */
    private fun ipucu() { val t = hintTv ?: return; val b = Bant.varMi(board)
        t.text = if (b) "Banda dokun: açılır, kapanır  ·  hepsini kapat ›" else "Çizmek ve yazmak için panoya iki kez dokun · sağa kaydır: yeni pano"
        t.setTextColor(if (b) Look.accent else Look.dim); if (b) t.setOnClickListener { a.buzz(); Bant.hepsi(board, false); Boards.save(); canvasView.invalidate() } else { t.setOnClickListener(null); t.isClickable = false } }
    private val aracAd get() = Db.flag("aracAd", true)
    private val aracAdlari = ArrayList<View>()
    private val toolBtns = ArrayList<Pair<android.widget.ImageView, () -> Boolean>>()
    private lateinit var toolsBox: LinearLayout
    private lateinit var middle: LinearLayout
    private var toolsScroll: View? = null
    /** Araç çubuğunun yeri: 0 altta, 1 üstte, 2 solda, 3 sağda, 4 serbest */
    private var toolPos = 0
    val TOOL_POS = arrayOf("Altta", "Üstte", "Solda", "Sağda", "Serbest")

    // ---------------------------------------------------------------- taşınabilir araç çubuğu
    //
    // Çubuk, panonun üstünde duran bir katmandır (yer değiştirince yeniden kurulmaz, sürükleme kesilmez).
    // Kenara yaslıyken pano o kadar daralır; ortada serbestken panonun üstünde yüzer.
    // noktalı tutamaçtan sürüklenir; bir kenara yaklaşıp kısa bekleyince o kenar yanar, bırakınca oraya oturur.
    // Tutamaca dokunmak (sürüklemeden) çubuğu daraltır/açar.

    private lateinit var stage: android.widget.FrameLayout
    private lateinit var dock: LinearLayout
    private lateinit var grip: android.widget.ImageView
    private val edgeHint by lazy { View(a).apply { visibility = View.GONE; setBackgroundColor(Look.accent); alpha = 0.35f } }
    private var fx = 0.05f; private var fy = 0.75f
    private var collapsed = false

    private fun buildDock() {
        dock = LinearLayout(a).apply { gravity = Gravity.CENTER }
        grip = android.widget.ImageView(a).apply { scaleType = android.widget.ImageView.ScaleType.CENTER; setImageDrawable(ToolIcon(a, "grip").apply { color = Look.gray }); contentDescription = Dil.t("Araç çubuğunu taşı") }
        dock.addView(grip, LinearLayout.LayoutParams(dp(38), dp(42)))
        Db.flagStr("toolXY").split(",").takeIf { it.size == 2 }?.let { p -> p[0].toFloatOrNull()?.let { fx = it }; p[1].toFloatOrNull()?.let { fy = it } }
        stage.addView(edgeHint, android.widget.FrameLayout.LayoutParams(0, 0))
        stage.addView(dock)
        editViews += dock
        dock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> padBody(); if (!gripDrag) clampFloat() }
        // sahne boyutu belli olunca ya da değişince (sayfa yeni kuruldu, ekran döndü, klavye) serbest çubuk yeniden ölçülür
        stage.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) stage.post { positionFloat() } }
        grip.setOnTouchListener(GripTouch())
    }

    /** Kenara yaslıyken pano çubuğun kapladığı kadar içeri çekilir */
    private fun padBody() {
        katCubuk?.let { c -> if (middle.paddingBottom != c.height || middle.paddingTop != 0 || middle.paddingLeft != 0 || middle.paddingRight != 0) middle.post { if (katCubuk === c) middle.setPadding(0, 0, 0, c.height) }; return }
        val w = if (dock.visibility == View.VISIBLE) dock.width else 0
        val h = if (dock.visibility == View.VISIBLE) dock.height else 0
        val (l, t, r, b) = when (toolPos) { 0 -> listOf(0, 0, 0, h); 1 -> listOf(0, h, 0, 0); 2 -> listOf(w, 0, 0, 0); 3 -> listOf(0, 0, w, 0); else -> listOf(0, 0, 0, 0) }
        if (middle.paddingLeft != l || middle.paddingTop != t || middle.paddingRight != r || middle.paddingBottom != b) middle.post { middle.setPadding(l, t, r, b) }
    }

    /** 0 altta, 1 üstte, 2 solda, 3 sağda, 4 serbest (fx, fy: sahnedeki yeri, oran) */
    private fun placeTools(pos: Int) {
        toolPos = pos.coerceIn(0, 4)
        val vertical = toolPos == 2 || toolPos == 3
        dock.orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        // kaydırıcı yön değişince yenilenir (tutamaç yerinde kalır)
        toolsScroll?.let { dock.removeView(it) }
        (toolsBox.parent as? ViewGroup)?.removeView(toolsBox)
        toolsBox.orientation = dock.orientation
        dock.gravity = if (vertical) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.START or Gravity.CENTER_VERTICAL
        toolsBox.gravity = if (vertical) Gravity.CENTER_HORIZONTAL else Gravity.CENTER_VERTICAL
        if (vertical) toolsBox.setPadding(dp(3), 0, dp(3), dp(6)) else toolsBox.setPadding(0, dp(3), dp(8), dp(3))
        val sc: ViewGroup = if (vertical) android.widget.ScrollView(a).apply { isVerticalScrollBarEnabled = false }
            else HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false }
        // devamı olduğu kenarın solmasından anlaşılır
        if (vertical) sc.isVerticalFadingEdgeEnabled = true else sc.isHorizontalFadingEdgeEnabled = true
        sc.setFadingEdgeLength(dp(28))
        sc.addView(toolsBox)
        sc.visibility = if (collapsed) View.GONE else View.VISIBLE
        dock.addView(sc, LinearLayout.LayoutParams(if (vertical) ViewGroup.LayoutParams.WRAP_CONTENT else 0, if (vertical) 0 else ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (toolPos == 4) { width = floatW(); weight = 0f; marginEnd = dp(12) }
        })
        toolsScroll = sc
        val M = ViewGroup.LayoutParams.MATCH_PARENT; val W = ViewGroup.LayoutParams.WRAP_CONTENT
        val lp = when (toolPos) {
            0 -> android.widget.FrameLayout.LayoutParams(M, W, Gravity.BOTTOM)
            1 -> android.widget.FrameLayout.LayoutParams(M, W, Gravity.TOP)
            2 -> android.widget.FrameLayout.LayoutParams(W, M, Gravity.START)
            3 -> android.widget.FrameLayout.LayoutParams(W, M, Gravity.END)
            else -> android.widget.FrameLayout.LayoutParams(W, W, Gravity.TOP or Gravity.START)
        }
        dock.layoutParams = lp
        if (toolPos == 4) {
            dock.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Look.card); setStroke(dp(1), Look.cardStroke) }
            dock.elevation = dp(8).toFloat()
            stage.post { positionFloat() }
        } else {
            // zeminden ayrılan ince bir yüzey: çubuğun nerede bittiği belli olsun
            dock.background = KartPage.round(a, 18, Look.card, Look.cardStroke)
            dock.elevation = 0f; dock.translationX = 0f; dock.translationY = 0f
        }
        padBody()
    }

    /**
     * Serbest çubukta araçların genişliği: sığıyorsa tamamı, sığmıyorsa ekranda kalan kadar (gerisi kaydırılır).
     * Sahne henüz ölçülmediyse telefon genişliği esas alınır. Eskiden burada eksi genişlik çıkıyor, çubuk ekrandan
     * geniş açılıyordu: tutamaç solda ekran dışında kalıyor, araçlar da kaymıyordu.
     */
    private fun floatW(): Int {
        val sw = stage.width.takeIf { it > 0 } ?: a.resources.displayMetrics.widthPixels
        toolsBox.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        return minOf(toolsBox.measuredWidth, sw - dp(38) - dp(12) - dp(24)).coerceAtLeast(dp(84))
    }

    private fun positionFloat() {
        if (toolPos != 4 || stage.width <= 0) return
        (toolsScroll?.layoutParams as? LinearLayout.LayoutParams)?.let { p -> val w = floatW(); if (p.width != w) { p.width = w; toolsScroll?.layoutParams = p } }
        clampFloat()
    }

    /** Serbest çubuk her zaman bütünüyle ekranın içinde */
    private fun clampFloat() {
        if (toolPos != 4 || stage.width <= 0 || dock.width <= 0) return
        val x = (fx * stage.width).coerceIn(0f, (stage.width - dock.width).coerceAtLeast(0).toFloat())
        val y = (fy * stage.height).coerceIn(0f, (stage.height - dock.height).coerceAtLeast(0).toFloat())
        if (dock.translationX != x) dock.translationX = x
        if (dock.translationY != y) dock.translationY = y
    }

    /** Testler için: tutamaç ve araçlar sahnenin içinde mi */
    internal fun dockFits(): Boolean { val x = dock.left + dock.translationX; return x >= -0.5f && x + dock.width <= stage.width + 0.5f && grip.left >= 0 && grip.right <= dock.width && (toolsScroll?.right ?: 0) <= dock.width }
    internal fun toolsCanScroll(): Boolean = toolsScroll?.let { it.canScrollHorizontally(1) || it.canScrollVertically(1) } ?: false

    private var gripDrag = false

    private inner class GripTouch : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f
        private var offX = 0f; private var offY = 0f
        private var dragging = false
        private var zone = -1; private var armed = -1
        private val arm = Runnable { armed = zone; showEdge(zone) }

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val sl = IntArray(2); stage.getLocationOnScreen(sl)
            val x = e.rawX - sl[0]; val y = e.rawY - sl[1]
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; dragging = false; v.parent?.requestDisallowInterceptTouchEvent(true) }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && Math.hypot((e.rawX - downX).toDouble(), (e.rawY - downY).toDouble()) > dp(8)) {
                        dragging = true; gripDrag = true; a.buzz()
                        if (toolPos != 4) {
                            // kenardan kopar: tutamaç parmağın altında kalacak şekilde serbest çubuk olur
                            fx = (x - dp(20)) / stage.width.coerceAtLeast(1); fy = (y - dp(20)) / stage.height.coerceAtLeast(1)
                            placeTools(4)
                        }
                        val gl = IntArray(2); grip.getLocationOnScreen(gl)
                        offX = (e.rawX - gl[0]) + grip.left; offY = (e.rawY - gl[1]) + grip.top
                    }
                    if (!dragging) return true
                    dock.translationX = (x - offX).coerceIn(0f, (stage.width - dock.width).coerceAtLeast(0).toFloat())
                    dock.translationY = (y - offY).coerceIn(0f, (stage.height - dock.height).coerceAtLeast(0).toFloat())
                    // kenara yakınlık: kısa bekleyince o kenar yanar
                    val m = dp(44)
                    val z = when { x < m -> 2; x > stage.width - m -> 3; y < m -> 1; y > stage.height - m -> 0; else -> -1 }
                    if (z != zone) {
                        zone = z; armed = -1; showEdge(-1); grip.removeCallbacks(arm)
                        if (z >= 0) grip.postDelayed(arm, 280)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    grip.removeCallbacks(arm); showEdge(-1); gripDrag = false
                    if (!dragging) {
                        if (e.actionMasked == MotionEvent.ACTION_UP) { a.buzz(); collapsed = !collapsed; toolsScroll?.visibility = if (collapsed) View.GONE else View.VISIBLE; if (toolPos == 4) stage.post { positionFloat() } }
                        return true
                    }
                    dragging = false
                    val target = if (armed >= 0) armed else 4
                    zone = -1; armed = -1
                    if (target == 4) {
                        fx = dock.translationX / stage.width.coerceAtLeast(1); fy = dock.translationY / stage.height.coerceAtLeast(1)
                        Db.setFlagStr("toolXY", "$fx,$fy")
                    }
                    Db.setFlagInt("toolPos", target)
                    placeTools(target)
                }
            }
            return true
        }
    }

    /** Sürüklerken yaklaşılan kenarı vurgular */
    private fun showEdge(z: Int) {
        if (z < 0) { edgeHint.visibility = View.GONE; return }
        val t = dp(10); val M = ViewGroup.LayoutParams.MATCH_PARENT
        edgeHint.layoutParams = when (z) {
            0 -> android.widget.FrameLayout.LayoutParams(M, t, Gravity.BOTTOM)
            1 -> android.widget.FrameLayout.LayoutParams(M, t, Gravity.TOP)
            2 -> android.widget.FrameLayout.LayoutParams(t, M, Gravity.START)
            else -> android.widget.FrameLayout.LayoutParams(t, M, Gravity.END)
        }
        edgeHint.visibility = View.VISIBLE
    }
    private var lastShape = Db.flagInt("lastShape").takeIf { it in BoardView.SHAPES } ?: BoardView.RECT
    private lateinit var palette: LinearLayout
    private val dots = ArrayList<View>()
    private var pad: WritePad? = null
    private lateinit var root: LinearLayout

    fun pickColor(i: Int) {
        a.buzz(); canvasView.penColor = i; Db.setFlagInt("penColor", i)
        if (i == 5 && !board.paper) a.toast("Siyah, koyu zeminde görünmez. İlk renk zemine göre kendisi değişir.")
        if (pad == null && (canvasView.mode == BoardView.MOVE || canvasView.mode == BoardView.ERASE || canvasView.mode == BoardView.SELECT)) setMode(BoardView.PEN)
        paintTools()
    }

    /** Samsung Notes'taki gibi: altta geniş alana büyük yazılır, panodaki kutuya küçülerek yerleşir */
    private fun togglePad() {
        pad?.let { it.close(); return }
        setMode(BoardView.PEN)
        val p = WritePad(a, board, canvasView, onClose = { pad = null; paintTools() }, onPalette = { v -> popup(v) { box, close -> title(box, "Renk"); colors(box, close) } })
        pad = p; paintTools()
        val col = canvasView.parent as LinearLayout
        col.addView(p, col.indexOfChild(canvasView) + 1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        p.open()
    }
    private lateinit var sizeBtn: TextView
    private lateinit var colorBtn: TextView
    private lateinit var nameTv: TextView
    val view: View = build()

    private fun dp(v: Int) = a.dp(v)

    private fun build(): View {
        root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(if (embedded) 16 else 12), dp(2), dp(6), 0)
        }
        if (!embedded) head.addView(a.label("←", 24f).apply {
            setPadding(dp(4), dp(8), dp(16), dp(8))
            setOnClickListener { onBack() }
        })
        nameTv = a.label(board.name, 18f).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { rename() }
        }
        head.addView(nameTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(a.yardim("pano"))
        // yeni pano: görünür bir düğme (menüde aranmasın)
        head.addView(a.label("+ Pano", 14f, Look.accent).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setStroke(dp(1), Look.accent) }
            setOnClickListener { a.buzz(); newBoard() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) })
        head.addView(a.label("⋯", 22f, Look.gray).apply {
            setPadding(dp(10), dp(6), dp(8), dp(6))
            setOnClickListener { boardMenu() }
        }.also { editViews += it })
        if (embedded) head.addView(a.label("Bitti", 16f, Look.accent).apply {
            setPadding(dp(10), dp(6), dp(8), dp(6))
            setOnClickListener { setEditing(false) }
        }.also { doneTv = it })
        root.addView(head)

        val tools = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(12), dp(6))
        }
        toolsBox = tools
        // her araç bir simge; adı basılı tutunca çıkar
        fun icon(kind: String, name: String, on: () -> Boolean = { false }, long: ((View) -> Unit)? = null, kisa: String = "", click: (View) -> Unit) {
            val v = android.widget.ImageView(a).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER; setImageDrawable(ToolIcon(a, kind)); contentDescription = Dil.c(name); tooltipText = Dil.c(name)
                setOnClickListener { a.buzz(); click(this) }
                if (long != null) setOnLongClickListener { a.buzz(); long(this); true }
            }
            toolBtns += v to on
            // simgenin altında kısa adı: ne işe yaradığı denemeden anlaşılsın
            tools.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                addView(v, LinearLayout.LayoutParams(dp(40), dp(38)).apply { topMargin = dp(1) })
                addView(a.label(kisa, 10.5f, Look.gray).apply { gravity = Gravity.CENTER; maxLines = 1; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; setPadding(0, 0, 0, dp(3)); visibility = if (aracAd) View.VISIBLE else View.GONE; setOnClickListener { v.performClick() } }.also { aracAdlari += it }, LinearLayout.LayoutParams(-1, -2))
            }, LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        // dokununca araç seçilir ve küçük menüsü (kalınlık, renk, şekil) açılır
        icon("pen", "Kalem", { canvasView.mode == BoardView.PEN }, kisa = "Kalem") { setMode(BoardView.PEN); penMenu(it) }
        icon("marker", "Fosforlu kalem", { canvasView.mode == BoardView.MARKER }, kisa = "Fosforlu") { setMode(BoardView.MARKER); penMenu(it) }
        icon(if (Db.flag("eraseCut")) "eraseCut" else "erase", "Silgi (basılı tut: silgi türü)", { canvasView.mode == BoardView.ERASE }, { setMode(BoardView.ERASE); eraseMenu(it) }, kisa = "Silgi") {
            if (canvasView.mode == BoardView.ERASE) eraseMenu(it) else setMode(BoardView.ERASE)
        }
        eraseBtn = toolBtns.last().first
        icon("undo", "Geri al", kisa = "Geri al") { canvasView.undo() }
        icon("redo", "İleri al", kisa = "İleri al") { canvasView.redo() }
        icon("shape", "Şekil", { canvasView.mode in BoardView.SHAPES }, kisa = "Şekil") { if (canvasView.mode !in BoardView.SHAPES) setMode(lastShape); shapeMenu(it) }
        icon("text", "Yazı ekle: panoya ya da resmin üstüne", { canvasView.mode == BoardView.TEXT }, kisa = "Yazı") {
            setMode(BoardView.TEXT); yaziMenu(it)
        }
        icon("bant", "Ezber bandı: üstünü kapat, dokununca aç", { canvasView.mode == BoardView.BANT }, kisa = "Bant") {
            setMode(BoardView.BANT); if (!Db.flag("bantTip")) { Db.setFlag("bantTip", true); a.toast("Kapatmak istediğin yazının üstünden çek. Banda dokununca açılır, bir daha dokununca kapanır.") }
        }
        icon("select", "Seç: çevresini çiz ya da köşeden köşeye çek", { canvasView.mode == BoardView.SELECT || canvasView.mode == BoardView.GROUP }, kisa = "Seç") {
            setMode(BoardView.SELECT); if (!Db.flag("kementTip")) { Db.setFlag("kementTip", true); a.toast("Çevresini çizerek ya da köşeden köşeye çekerek seç") }
        }
        icon("move", "Taşı", { canvasView.mode == BoardView.MOVE }, kisa = "Taşı") { setMode(BoardView.MOVE) }
        icon("fill", "Boya kovası", { canvasView.mode == BoardView.FILL }, kisa = "Boya") { setMode(BoardView.FILL); fillMenu(it) }
        icon("pad", "Yazma alanı: büyük yaz, küçük yerleşsin", { pad != null }, kisa = "Büyük yaz") { togglePad() }
        // seyrek kullanılanlar tek düğmede, adlarıyla
        icon("plus", "Ekle: not, resim, el yazısını çevir", kisa = "Ekle") {
            a.choose("Panoya ekle", listOf("Yazı (resmin üstüne de)", "Not kâğıdı", "Resim", "El yazısını metne çevir (Google Lens)")) { w -> when (w) { 0 -> { setMode(BoardView.TEXT); a.toast("Yazının geleceği yere dokun") }; 1 -> editNote(null); 2 -> pickImage(); else -> Yazi.start(a, allInk()) } }
        }
        colorBtn = a.label("", 1f)
        // araçlar ve renkler altta: başparmakla ulaşmak kolay

        // renk paleti: renkli yuvarlaklar
        // renkler her zaman görünür; seçili olan halkalı. Dokununca kalem o renkle hazır olur.
        palette = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(6), dp(12), dp(2)) }
        for (i in Boards.PEN_ORDER) {
            palette.addView(View(a).apply {
                setOnClickListener { pickColor(i) }
            }.also { dots += it }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(8) })
        }
        val paletteRow = HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(palette) }.also { editViews += it }

        canvasView = BoardView(a, board).apply {
            penColor = Db.flagInt("penColor")
            size = (Db.flagInt("penSize") - 1).takeIf { it >= 0 } ?: 1
            onChange = { Boards.save() }
            onEditNote = { if (it.type == "text") editText(it) else editNote(it) }
            onText = { x, y -> if (satiraMi()) satirYaz(x, y) else editText(null, x, y) }
            onSerbest = { x, y -> editText(null, x, y) }
            onSatir = { x, y -> if (satiraMi()) { satirYaz(x, y); true } else false }
            onOpenImage = { a.startActivity(Intent(a, ImageActivity::class.java).putExtra("file", it.file)) }
            onMenu = { itemMenu(it) }
            onUnlock = { setEditing(true) }
            onFocusBack = { Yazi.onBack(a, board, dims().first, { snapshot() }) { invalidate() } }
            onSelection = { sel -> selectionMenu(sel) }
            onKalem = { a.toast("Kalem algılandı: artık yalnız kalem yazar, parmağın panoyu kaydırır. ⋯ menüsünden değiştirebilirsin.") }
        }
        // orta: [sol araçlar] [pano + yazma alanı] [sağ araçlar]; üst/alt araçlar bunun üstünde/altında
        val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        column.addView(canvasView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            setMargins(dp(4), dp(2), dp(4), dp(2))
        })
        middle = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        middle.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        stage = android.widget.FrameLayout(a)
        stage.addView(middle, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        buildDock()
        placeTools(Db.flagInt("toolPos"))
        root.addView(a.label(
            "", 11.5f, Look.dim
        ).apply {
            gravity = Gravity.CENTER
            if (!embedded) visibility = View.GONE
            setPadding(dp(12), 0, dp(12), dp(6))
        }.also { hintTv = it })
        setMode(BoardView.MOVE)
        if (embedded) { editing = true; setEditing(false) }
        return root
    }

    fun refresh() {
        nameTv.text = board.name
        canvasView.invalidate()
    }

    /**
     * Seçilenler çerçeveye girer: sürükle taşınır, köşesinden büyür; üstteki çubuktan renk, kalınlık, kopya…
     * Hiçbir şey değişmeden bırakılırsa pano seçimden önceki hâline döner (yazı blokları bölünmüş kalmaz).
     */
    private fun selectionMenu(sel: BoardView.Sel) {
        canvasView.clearSelection(); canvasView.snapshot()
        val l = sel.items + takeOut(sel); if (l.isEmpty()) return
        val ilk = canvasView.durum(); secTut = false
        canvasView.onGroupEnd = { secCubuk?.let { stage.removeView(it) }; secCubuk = null; dismissPopups(); if (!secTut && canvasView.durum() == ilk) canvasView.vazgec() }
        canvasView.onGroupDone = { setMode(BoardView.SELECT) }
        canvasView.startGroup(l); paintTools(); secCubukAc()
        if (!Db.flag("secTip")) { Db.setFlag("secTip", true); a.toast("Sürükle: taşı · köşedeki yuvarlak: büyüt · boş yere dokun: bitir") }
    }
    private var secCubuk: View? = null; private var secTut = false
    internal val secimCubugu: View? get() = secCubuk
    private fun secCubukAc() {
        val row = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), dp(2), dp(6), dp(2)) }
        fun tus(t: String, c: Int = Look.fg, f: (View) -> Unit) = row.addView(a.label(t, 15f, c).apply { gravity = Gravity.CENTER; minHeight = dp(44); setPadding(dp(11), 0, dp(11), 0); setOnClickListener { a.buzz(); f(this) } })
        fun grup() = canvasView.grup ?: emptyList()
        val g = grup(); val yazi = g.any { it.type == "ink" }
        if (g.any { it.type == "ink" || it.type == "text" || it.type == Bant.TUR }) tus("Renk") { v -> popup(v, toolPos != 1) { box, close -> colors(box, close, grup().firstNotNullOfOrNull { if (it.type == "ink") it.ink.firstOrNull()?.color else it.tc } ?: 0) { secRenk(it) } } }
        if (yazi) tus("Kalınlık") { v -> popup(v, toolPos != 1) { box, close -> chips(box, listOf("İnce", "Orta", "Kalın", "Çok kalın"), { -1 }) { secKalin(it); close() } } }
        tus("Kopyala") { canvasView.snapshot(); val k = grup().map { c -> BItem(Goals.newId(), c.type, c.x + .05f, c.y + .05f, c.w, c.h, c.text, c.color, c.file, c.tc, c.fs, c.ink) }
            board.items += k; Boards.save(); canvasView.grupDegistir(k); a.toast("Kopya hazır: sürükleyip yerleştir") }
        if (yazi) tus("Yazıya çevir") { val ink = grup().filter { it.type == "ink" }; val id = ink.map { it.id }.toSet(); val cz = ink.flatMap { Ink.toBoard(it) }; secTut = true; canvasView.endGroup()
            Yazi.start(a, cz) { val kalan = cz.filterNot { Yazi.kalemMi(it) }; board.items.removeAll { it.id in id }; if (kalan.isNotEmpty()) board.items += Ink.make(Goals.newId(), kalan) } }
        if (Boards.list.size > 1) tus("Başka panoya") { baskaPano(grup().toList()) }
        tus("Sil", Look.red) { val k = grup().toList(); board.items.removeAll { x -> k.any { it === x } }; Boards.save(); canvasView.endGroup() }
        val bar = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; isClickable = true; elevation = dp(6).toFloat(); contentDescription = Dil.c("Seçim araçları")
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Look.card); setStroke(dp(1), Look.cardStroke) }
            addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(dp(24)); addView(row) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(a.label("Bitti", 15f, Look.accent).apply { gravity = Gravity.CENTER; minHeight = dp(44); setPadding(dp(12), 0, dp(16), 0); setOnClickListener { a.buzz(); canvasView.endGroup() } }) }
        secCubuk?.let { stage.removeView(it) }; secCubuk = bar
        stage.addView(bar, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, if (toolPos == 1) Gravity.BOTTOM else Gravity.TOP).apply {
            setMargins(dp(10) + (if (toolPos == 2) dock.width else 0), dp(8), dp(10) + (if (toolPos == 3) dock.width else 0), dp(8)) })
    }
    private fun secRenk(i: Int) { val g = canvasView.grup ?: return; canvasView.snapshot(); for (it in g) if (it.type == "ink") Ink.recolor(it, i) else if (it.type == "text" || it.type == Bant.TUR) it.tc = i; Boards.save(); canvasView.invalidate() }
    private fun secKalin(k: Int) { val g = canvasView.grup ?: return; canvasView.snapshot()
        canvasView.grupDegistir(g.map { if (it.type != "ink") it else Ink.kalin(it, k).also { y -> val i = board.items.indexOfFirst { x -> x === it }; if (i >= 0) board.items[i] = y } }); Boards.save() }

    /**
     * Seçilen çizgileri yerlerinden alır (yanındaki yazılardan ayrılır) ve yeni bir el yazısı parçası yapar.
     * Bloğun seçilmeyen kısmı yerinde kalır. Dönen liste panoya eklenmiş yeni parçadır.
     */
    private fun takeOut(sel: BoardView.Sel): List<BItem> {
        val strokes = sel.strokes
        board.strokes.removeAll { s -> sel.loose.any { it === s } }
        for (p in sel.parts) {
            val rest = p.all.filterNot { s -> p.picked.any { it === s } }
            val idx = board.items.indexOf(p.item)
            if (idx < 0) continue
            if (rest.isEmpty()) board.items.removeAt(idx) else board.items[idx] = Ink.make(p.item.id, rest)
        }
        if (strokes.isEmpty()) { Boards.save(); return emptyList() }
        val blk = Ink.make(Goals.newId(), strokes)
        board.items += blk
        Boards.save()
        return listOf(blk)
    }

    /** Panodaki tüm kalem yazısı: serbest çizgiler ve el yazısı blokları */
    private fun allInk(): List<Stroke> { canvasView.flushGroup(); return board.strokes + board.items.filter { it.type == "ink" }.flatMap { Ink.toBoard(it) } }

    private fun setMode(m: Int) {
        if (kat != null) satirBitir()
        if (::canvasView.isInitialized && m != BoardView.GROUP && canvasView.mode == BoardView.GROUP && canvasView.grup != null) { canvasView.onGroupDone = null; canvasView.endGroup() }
        if (::canvasView.isInitialized) { if (m != BoardView.SELECT) canvasView.clearSelection(); if (m != BoardView.PEN) canvasView.flushGroup() }
        canvasView.mode = m
        paintTools()
        if (m in BoardView.SHAPES && !Db.flag("holdTip")) { Db.setFlag("holdTip", true); a.toast("Çizdiğin şekli taşımak için üstüne basılı tut, sonra sürükle") }
    }

    private fun paintTools() {
        if (::sizeBtn.isInitialized) sizeBtn.text = arrayOf("İnce", "Orta", "Kalın", "Çok kalın")[canvasView.size.coerceIn(0, 3)]
        val pc = Boards.penColor(canvasView.penColor, board.paper)
        for ((v, isOn) in toolBtns) {
            val on = isOn()
            (v.drawable as ToolIcon).apply { color = if (on) Look.bg else Look.fg; pen = pc }
            v.background = if (on) android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(13).toFloat(); setColor(Look.accent) } else null
        }
        for ((i, v) in dots.withIndex()) v.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Boards.penColor(i, board.paper))
            if (i == canvasView.penColor) setStroke(dp(3), Look.accent) else setStroke(dp(1), Look.cardStroke)
        }
        pad?.refreshColors()
        val c = Boards.penColor(canvasView.penColor, board.paper)
        colorBtn.setTextColor(c)
        colorBtn.setShadowLayer(if (Math.abs(android.graphics.Color.luminance(c) - android.graphics.Color.luminance(Look.bg)) < 0.2f) 3f else 0f, 0f, 0f, Look.gray)
    }

    // ---------------------------------------------------------------- araç menüleri

    /** Açık araç menüsü: ana ekrana dönünce, sayfa değişince ya da düzenleme bitince kapanır */
    private var curPopup: android.widget.PopupWindow? = null
    fun dismissPopups() { runCatching { curPopup?.dismiss() }; curPopup = null }

    private fun popup(anchor: View, asagi: Boolean? = null, build: (LinearLayout, () -> Unit) -> Unit) {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Look.card); setStroke(dp(1), Look.cardStroke) }
        }
        val pw = android.widget.PopupWindow(box, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
        curPopup?.dismiss(); curPopup = pw
        pw.isOutsideTouchable = true; pw.elevation = dp(10).toFloat()
        build(box) { pw.dismiss() }
        val loc = IntArray(2); anchor.getLocationInWindow(loc)
        val ww = a.window.decorView.width; val wh = a.window.decorView.height
        // menü araç çubuğunun panoya bakan tarafında açılır
        val below = asagi ?: (toolPos == 1 || (toolPos == 4 && dock.translationY < stage.height / 2f))
        fun spot(): Pair<Int, Int> {
            box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val (x, y) = when {
                below -> loc[0] to loc[1] + anchor.height + dp(6)
                asagi == null && toolPos == 2 -> loc[0] + anchor.width + dp(6) to loc[1]
                asagi == null && toolPos == 3 -> loc[0] - box.measuredWidth - dp(6) to loc[1]
                else -> loc[0] to loc[1] - box.measuredHeight - dp(6)
            }
            return x.coerceAtMost(ww - box.measuredWidth - dp(8)).coerceAtLeast(dp(8)) to y.coerceAtMost(wh - box.measuredHeight - dp(8)).coerceAtLeast(dp(8))
        }
        val (x, y) = spot()
        pw.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
        // "Tüm renkler" açılınca menü büyür: ekrandan taşmadan yeniden yerleşir
        popupGrow = { val (nx, ny) = spot(); pw.update(nx, ny, box.measuredWidth, box.measuredHeight) }
    }
    private var popupGrow: () -> Unit = {}
    internal val popupView: View? get() = curPopup?.contentView

    private fun title(box: LinearLayout, t: String) = box.addView(a.label(t, 13f, Look.gray).apply { setPadding(dp(2), 0, 0, dp(8)) })

    /** Renk: önce tek sıra (en çok kullanılanlar), istenirse bütün tonlar. Dokununca seçilir ve menü kapanır. */
    private fun colors(box: LinearLayout, close: () -> Unit, cur: Int = canvasView.penColor, sec: (Int) -> Unit = { pickColor(it) }) {
        // "zemine göre" açık zeminde siyah, koyuda beyazdır: aynısı ikinci kez gösterilmez
        val dup = if (board.paper) 5 else 6
        fun dot(i: Int) = object : View(a) {
            private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val r = width / 2f; val on = i == cur
                p.style = android.graphics.Paint.Style.FILL; p.color = Boards.penColor(i, board.paper); c.drawCircle(r, r, if (on) r - dp(5) else r - dp(3), p)
                p.style = android.graphics.Paint.Style.STROKE
                if (on) { p.color = Look.accent; p.strokeWidth = dp(2).toFloat(); c.drawCircle(r, r, r - dp(1), p) }
                else { p.color = Look.cardStroke; p.strokeWidth = dp(1).toFloat(); c.drawCircle(r, r, r - dp(3), p) }
            }
        }.apply { contentDescription = Dil.c(Boards.PEN_NAMES.getOrElse(i) { "Renk" }); setOnClickListener { a.buzz(); sec(i); close() } }
        fun row(l: List<Int?>) = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL
            l.forEach { i -> addView(if (i == null) View(a) else dot(i), LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(4); topMargin = dp(2); bottomMargin = dp(2) }) } }
        // seçili renk ilk sırada yoksa sona eklenir ki hep görünsün
        val quick = listOf(0, 1, 7, 4, 3, 2, 8).let { q -> if (cur in q) q else q.dropLast(1) + cur }
        val first = row(quick); box.addView(first)
        val all = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        Boards.PEN_ORDER.toList().chunked(6).forEach { r -> all.addView(row(r.map { i -> if (i == dup && cur != i) null else i })) }
        box.addView(all)
        box.addView(a.label("Tüm renkler", 14f, Look.accent).apply {
            setPadding(dp(4), dp(8), dp(12), dp(2))
            setOnClickListener { a.buzz(); all.visibility = View.VISIBLE; first.visibility = View.GONE; visibility = View.GONE; popupGrow() }
        })
    }

    /** Seçenek düğmeleri sırası (kalınlık, şekil): seçili olan dolu */
    private fun chips(box: LinearLayout, names: List<String>, sel: () -> Int, pick: (Int) -> Unit) {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(10)) }
        val views = ArrayList<TextView>()
        fun paint() = views.forEachIndexed { i, v ->
            val on = i == sel()
            v.setTextColor(if (on) Look.bg else Look.fg)
            v.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(14).toFloat(); if (on) setColor(Look.fg) else setStroke(dp(1), Look.cardStroke) }
        }
        names.forEachIndexed { i, n ->
            row.addView(a.label(n, 15f).apply {
                setPadding(dp(11), dp(7), dp(11), dp(7)); setOnClickListener { a.buzz(); pick(i); paint() }
            }.also { views += it }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        paint(); box.addView(row)
    }

    /** Kalınlık: yazı yerine çizginin kendisi, seçili renkte ve gerçek kalınlık oranında */
    private fun sizes(box: LinearLayout) {
        val names = listOf("İnce", "Orta", "Kalın", "Çok kalın"); val marker = canvasView.mode == BoardView.MARKER
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(12)) }
        val vs = ArrayList<View>()
        names.forEachIndexed { i, n ->
            val v = object : View(a) {
                private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
                override fun onDraw(c: Canvas) {
                    val on = i == canvasView.size; val w = width.toFloat(); val h = height.toFloat(); val r = dp(9).toFloat()
                    p.style = android.graphics.Paint.Style.FILL; p.alpha = 255; p.color = Boards.bgColor(board); c.drawRoundRect(dp(1).toFloat(), dp(1).toFloat(), w - dp(1), h - dp(1), r, r, p)
                    p.style = android.graphics.Paint.Style.STROKE; p.color = if (on) Look.accent else Look.cardStroke; p.strokeWidth = dp(if (on) 2 else 1).toFloat()
                    c.drawRoundRect(dp(1).toFloat(), dp(1).toFloat(), w - dp(1), h - dp(1), r, r, p)
                    p.color = Boards.penColor(canvasView.penColor, board.paper); if (marker) p.alpha = 90
                    p.strokeWidth = (if (marker) floatArrayOf(4f, 7f, 10f, 14f) else floatArrayOf(1.5f, 3f, 5f, 8f))[i] * resources.displayMetrics.density
                    val path = android.graphics.Path().apply { moveTo(w * 0.25f, h * 0.6f); cubicTo(w * 0.42f, h * 0.2f, w * 0.58f, h * 0.85f, w * 0.75f, h * 0.42f) }
                    c.drawPath(path, p)
                }
            }.apply { contentDescription = Dil.c(n); setOnClickListener { a.buzz(); canvasView.size = i; Db.setFlagInt("penSize", i + 1); paintTools(); vs.forEach { it.invalidate() } } }
            vs += v
            row.addView(v, LinearLayout.LayoutParams(dp(46), dp(34)).apply { marginEnd = dp(6) })
        }
        box.addView(row)
    }

    private fun penMenu(anchor: View) = popup(anchor) { box, close -> sizes(box); colors(box, close) }

    private fun shapeMenu(anchor: View) = popup(anchor) { box, close ->
        title(box, "Sürükleyerek çiz")
        chips(box, listOf("╱", "→", "□", "○", "△", "☆"), { BoardView.SHAPES.indexOf(canvasView.mode) }) {
            lastShape = BoardView.SHAPES[it]; Db.setFlagInt("lastShape", lastShape); setMode(lastShape)
        }
        sizes(box); colors(box, close)
    }

    private var eraseBtn: android.widget.ImageView? = null
    private fun eraseMenu(anchor: View) = popup(anchor) { box, _ ->
        title(box, "Silgi")
        chips(box, listOf("Normal silgi", "Çizgiyi sil"), { if (canvasView.eraseCut) 0 else 1 }) {
            canvasView.eraseCut = it == 0; Db.setFlag("eraseCut", it == 0)
            (eraseBtn?.drawable as? ToolIcon)?.kind = if (it == 0) "eraseCut" else "erase"
        }
        box.addView(a.label("Normal silgi değdiği yeri siler. Çizgiyi sil, dokunduğun çizginin tamamını siler.", 12f, Look.gray).apply { setPadding(dp(2), 0, 0, dp(10)) })
        title(box, "Boyu")
        chips(box, listOf("Küçük", "Orta", "Büyük"), { canvasView.eraseSize }) { canvasView.eraseSize = it; Db.setFlagInt("eraseSz", it + 1) }
    }

    // ---------------------------------------------------------------- satıra yazma (Word gibi)

    /** 0 zemine göre (çizgili, kareli, güzel yazıda satıra), 1 hep satıra, 2 hep serbest */
    private fun satiraMi() = when (Db.flagInt("yaziKip")) { 1 -> true; 2 -> false; else -> Desen.cizilir(board) }
    private fun yaziMenu(anchor: View) = popup(anchor) { box, close ->
        title(box, "Yazı"); chips(box, listOf("Satıra yaz", "Serbest yazı"), { if (satiraMi()) 0 else 1 }) { Db.setFlagInt("yaziKip", it + 1); close() }
        box.addView(a.label("Satıra yaz: defter gibi, dokunduğun satırdan başlar.\nSerbest yazı: taşınır, büyür, resmin üstüne konur.\nSonra panoya dokun.", 12.5f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(dp(2), 0, 0, dp(4)) })
    }
    private var kat: SatirKat? = null; private var katCubuk: View? = null; private var klavyeKip = -1
    internal val satirKati: SatirKat? get() = kat
    private val katKaydet = Runnable { Boards.save() }
    /** Dokunulan satırdan yazmaya başlar; araç çubuğunun yerini biçim çubuğu alır */
    internal fun satirYaz(x: Float, y: Float) {
        kat?.let { it.git(x, y); it.klavye(); return }
        pad?.close(); canvasView.flushGroup(); canvasView.selected = null; dismissPopups()
        var uyari = 0L
        val k = SatirKat(a, board, canvasView, { canvasView.removeCallbacks(katKaydet); canvasView.postDelayed(katKaydet, 900) }) { if (System.currentTimeMillis() - uyari > 3000) { uyari = System.currentTimeMillis(); a.toast("Sayfa doldu. Yeni pano aç ya da Boyut'u \"Ekran\" yap.") } }
        kat = k; klavyeKip = a.window.attributes.softInputMode; @Suppress("DEPRECATION") a.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        stage.addView(k, 1, android.widget.FrameLayout.LayoutParams(canvasView.width, canvasView.height)); katYeri()
        dock.visibility = View.GONE
        val c = k.cubuk({ v, sec -> popup(v, false) { box, close -> title(box, "Yazı rengi"); colors(box, close, k.acik("r") ?: 0, sec) } }) { satirBitir() }; katCubuk = c
        stage.addView(c, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)); c.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> padBody() }
        canvasView.addOnLayoutChangeListener(katIzle); canvasView.okunur(Satir.adim(board)); k.git(x, y); k.post { k.klavye() }
        if (!Db.flag("satirTip")) { Db.setFlag("satirTip", true); a.toast("İstediğin satıra dokun ve yaz · sürükle: sayfa kayar") }
    }
    private val katIzle = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> canvasView.post { katYeri(); kat?.imlecGorunsun() } }
    /** Yazı katmanı panonun tam üstünde durur */
    private fun katYeri() { val k = kat ?: return; val p = k.layoutParams as android.widget.FrameLayout.LayoutParams; var l = 0; var t = 0; var v: View = canvasView; while (v !== stage) { l += v.left; t += v.top; v = v.parent as? View ?: break }
        if (p.width != canvasView.width || p.height != canvasView.height || p.leftMargin != l || p.topMargin != t) { p.width = canvasView.width; p.height = canvasView.height; p.leftMargin = l; p.topMargin = t; k.layoutParams = p } }
    /** true: yazma açıktı ve bitti */
    fun satirBitir(): Boolean { val k = kat ?: return false; kat = null; k.klavyeKapat(); k.bitir(); canvasView.removeOnLayoutChangeListener(katIzle); canvasView.removeCallbacks(katKaydet); stage.removeView(k); katCubuk?.let { stage.removeView(it) }; katCubuk = null
        if (klavyeKip >= 0) a.window.setSoftInputMode(klavyeKip); dismissPopups(); if (editing) dock.visibility = View.VISIBLE; padBody(); Boards.save(); setMode(BoardView.MOVE); return true }

    private fun fillMenu(anchor: View) = popup(anchor) { box, close ->
        title(box, "Kapalı bir alanın içine dokun")
        colors(box, close)
    }

    fun newBoard() = a.ask("Pano adı", "") { n ->
        val nb = Board(Goals.newId(), n.ifBlank { "Pano ${Boards.list.size + 1}" })
        Boards.list += nb; Boards.save(); onBoardsChanged()
    }

    private fun rename() {
        a.ask("Pano adı", board.name) { n -> if (n.isNotEmpty()) { board.name = n; nameTv.text = n; Boards.save(); onBoardsChanged() } }
    }

    internal var menuDlg: android.app.Dialog? = null
    /** ⋯ menüsü: üstte sık işler, altında başlıklı gruplar; her satırda simge, ad ve şu anki değer */
    internal fun boardMenu() {
        satirBitir()
        menuDlg = a.altSayfa(board.name) { l, d ->
            val W = ViewGroup.LayoutParams.WRAP_CONTENT
            val ust = LinearLayout(a).apply { setPadding(0, dp(4), 0, dp(4)) }; l.addView(ust, LinearLayout.LayoutParams(-1, W))
            fun kutu(tur: String, ad: String, f: () -> Unit) = ust.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = Dil.c(ad); minimumHeight = dp(76); background = KartPage.round(a, 14, Look.card, Look.cardStroke)
                addView(android.widget.ImageView(a).apply { setImageDrawable(ToolIcon(a, tur)) }, LinearLayout.LayoutParams(dp(24), dp(24))); addView(a.label(ad, 12f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(dp(2), dp(6), dp(2), 0) })
                setOnClickListener { a.buzz(); d.dismiss(); f() } }, LinearLayout.LayoutParams(0, W, 1f).apply { if (ust.childCount > 0) marginStart = dp(8) })
            fun baslik(t: String) = l.addView(a.label(t.uppercase(java.util.Locale("tr")), 12f, Look.gray).apply { letterSpacing = .08f; setPadding(0, dp(18), 0, dp(2)) })
            fun satir(tur: String, ad: String, deger: String = "", renk: Int = Look.fg, f: () -> Unit) = l.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(50); contentDescription = Dil.c(ad)
                addView(android.widget.ImageView(a).apply { setImageDrawable(ToolIcon(a, tur).apply { color = renk }) }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(14) })
                addView(a.label(ad, 16.5f, renk)); addView(a.label(deger, 14f, Look.gray).apply { gravity = Gravity.END; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(12), 0, 0, 0) }, LinearLayout.LayoutParams(0, W, 1f))
                setOnClickListener { a.buzz(); d.dismiss(); f() } }, LinearLayout.LayoutParams(-1, W))
            kutu("image", "Resim olarak kaydet") { canvasView.flushGroup(); PanoExport.saveImage(a, board) }
            kutu("yazdir", "Yazdır ya da PDF") { canvasView.flushGroup(); PanoExport.print(a, board) }
            kutu("lens", "Yazıya çevir") { Yazi.start(a, allInk()) }
            if (embedded) kutu("tamekran", "Tam ekran aç") { a.startActivity(Intent(a, BoardActivity::class.java).putExtra("id", board.id)) }
            baslik("Görünüm")
            satir("kagit", "Kâğıt", "${Boards.BG_NAMES[board.bg.coerceIn(0, 3)]} · ${Desen.KISA[board.desen]}") { kagitSayfasi() }
            satir("boyut", "Boyut", Boards.SIZE_LABELS[board.size.coerceIn(0, 5)]) { a.choose("Pano boyutu", listOf("Ekran · telefon genişliği, aşağı uzar", "A4 dikey", "A4 yatay", "A3 dikey", "A3 yatay", "Sonsuz · yazdıkça sağa ve aşağı büyür")) { k ->
                board.size = k; Satir.olc(board); Boards.save(); canvasView.resetView(); if (k != 0) a.toast("İki parmakla uzaklaşınca panonun tamamı görünür") } }
            satir("grip", "Araç çubuğu", TOOL_POS[toolPos] + if (aracAd) "" else " · adsız") { a.choose("Araç çubuğu\nNoktalı tutamaçtan sürükleyerek de taşınır.", TOOL_POS.toList() + (if (aracAd) "Simgelerin adını gizle" else "Simgelerin adını göster")) { p ->
                if (p < TOOL_POS.size) { Db.setFlagInt("toolPos", p); placeTools(p) } else { Db.setFlag("aracAd", !aracAd); aracAdlari.forEach { it.visibility = if (aracAd) View.VISIBLE else View.GONE }; stage.post { positionFloat() } } } }
            baslik("Yazma")
            satir("pen", "Ne yazsın", if (BoardView.kalemKip == 1) "Yalnız kalem" else "Parmak ve kalem") { a.choose("Panoya ne yazsın?\nYalnız kalem: avucun iz bırakmaz, parmağın panoyu kaydırır. Telefonun kalemi ayırt edebiliyorsa (S Pen gibi) çalışır; kalemin yoksa öbüründe kalsın.", listOf("Parmak ve kalem", "Yalnız kalem")) { BoardView.kalemKip = if (it == 1) 1 else 2 } }
            val b = board.items.filter { it.type == Bant.TUR }
            if (b.isNotEmpty()) satir("bant", "Ezber bantları", "${b.count { !Bant.acik(it) }} kapalı · ${b.count { Bant.acik(it) }} açık") { a.choose("Ezber bantları", listOf("Hepsini kapat", "Hepsini aç")) { Bant.hepsi(board, it == 1); Boards.save(); canvasView.invalidate() } }
            baslik("Panolar")
            if (embedded && Boards.list.size > 1) satir("sirala", "Panoların sırası", "${Boards.list.size} pano") { siraSayfasi() }
            satir("text", "Adını değiştir", board.name) { rename() }
            satir("plus", "Yeni pano") { newBoard() }
            if (Kisayol.gorunur(a, "pano_${board.id}")) satir("plus", "Ana ekrana ekle", "bu pano ayrı simge olur") { Boards.save(); Kisayol.pano(a, board) }
            baslik("Silme")
            satir("erase", "Temizle", "çizim, not, resim") { a.choose("Ne temizlensin?", listOf("Çizimler", "Notlar", "Resimler", "Hepsi")) { w2 ->
                canvasView.snapshot()
                when (w2) {
                    0 -> board.strokes.clear()
                    1 -> board.items.removeAll { it.type != "img" }
                    2 -> board.items.removeAll { it.type == "img" }
                    else -> { board.strokes.clear(); board.items.clear() }
                }
                Boards.save(); canvasView.invalidate(); a.toast("Temizlendi · geri almak için ↶") } }
            satir("sil", "Bu panoyu sil", renk = Look.red) { panoyuSil() }
            if (embedded) satir("diger", "Pano sayfasını gizle", "silinmez") { a.slowConfirm("Pano sayfası gizlensin mi?", "Panoların silinmez. Geri açmak için: Ayarlar › Görünüm › Sayfalar.", 0, quick = true) { Pages.setHidden(MainActivity.P_PANO, true); a.recreate() } }
        }
    }
    private fun panoyuSil() = a.slowConfirm("${board.name} silinsin mi?", "Panodaki resimler, notlar ve çizimler silinir." +
        (if (Boards.list.size == 1) " Son pano: Pano sayfası da kalkar; Ayarlar › Görünüm › Sayfalar'dan geri açabilirsin." else ""), 5, quick = true) {
        // resim dosyalarını da sil
        board.items.filter { it.type == "img" && it.file.isNotEmpty() }.forEach { runCatching { java.io.File(Pano.dir(a), it.file).delete() } }
        Boards.list.remove(board)
        if (Boards.list.isEmpty()) {
            Boards.list += Board(Goals.newId(), "Pano")
            Pages.setHidden(MainActivity.P_PANO, true)
            Boards.save(); a.recreate(); return@slowConfirm
        }
        Boards.save(); onBoardsChanged()
    }
    private fun siraSayfasi() { canvasView.flushGroup(); Sirala.sheet(a, "Panoların sırası", Boards.list.map { it.id.toString() to it.name }, board.id.toString()) { ids -> Boards.sirala(ids.mapNotNull { it.toLongOrNull() }); onBoardsChanged() } }

    /** Kâğıt: zemin rengi, desen ve aralık tek sayfada; dokununca arkadaki panoda hemen görünür */
    private fun kagitSayfasi() {
        menuDlg = a.altSayfa("Kâğıt") { l, _ ->
            fun ciz() {
                l.removeAllViews()
                fun kutular(n: Int, sutun: Int, ad: (Int) -> String, secili: (Int) -> Boolean, ayar: (Board, Int) -> Unit, sec: (Int) -> Unit) { for (r in (0 until n).chunked(sutun)) { val row = LinearLayout(a); l.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                    for (k in 0 until sutun) { val i = r.getOrNull(k); if (i == null) { row.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(8) }); continue }
                        val orn = Board(0, "").apply { bg = board.bg; desen = board.desen; aralik = board.aralik; ayar(this, i) }
                        row.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; contentDescription = Dil.c(ad(i)); setOnClickListener { a.buzz(); sec(i); Boards.save(); paintTools(); Satir.olc(board); canvasView.refreshBg(); ciz() }
                            addView(object : View(a) { private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                                override fun onDraw(c: Canvas) { val g = dp(12).toFloat(); val q = RectF(1f, 1f, width - 1f, height - 1f); val on = secili(i)
                                    c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(q, g, g, android.graphics.Path.Direction.CW) }); c.drawColor(Boards.bgColor(orn)); val u = width * 2.4f; val v = RectF(0f, 0f, width / u, height / u); Desen.ciz(c, orn, u, v, 9f, 9f, dp(1).toFloat())
                                    if (orn.desen == Desen.NOKTA) { p.style = android.graphics.Paint.Style.FILL; p.color = Boards.dotColor(orn); var y = u / 20; while (y < height) { var x = u / 20; while (x < width) { c.drawCircle(x, y, dp(1).toFloat(), p); x += u / 20 }; y += u / 20 } }
                                    c.restore(); p.style = android.graphics.Paint.Style.STROKE; p.color = if (on) Look.accent else Look.cardStroke; p.strokeWidth = dp(if (on) 3 else 1).toFloat(); q.inset(p.strokeWidth / 2, p.strokeWidth / 2); c.drawRoundRect(q, g, g, p) } }, LinearLayout.LayoutParams(-1, dp(58)))
                            addView(a.label(ad(i), 12f, if (secili(i)) Look.fg else Look.gray).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(4), 0, 0) }, LinearLayout.LayoutParams(-1, -2)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (k > 0) marginStart = dp(8) }) } } }
                fun baslik(t: String) = l.addView(a.label(t, 14f, Look.gray).apply { setPadding(0, dp(14), 0, 0) })
                baslik("Renk"); kutular(4, 4, { Boards.BG_NAMES[it] }, { it == board.bg }, { o, i -> o.bg = i; o.desen = Desen.DUZ }) { board.bg = it }
                baslik("Desen"); kutular(5, 3, { Desen.KISA[it] }, { it == board.desen }, { o, i -> o.desen = i }) { board.desen = it }
                if (Desen.cizilir(board)) { baslik("Satır aralığı"); l.addView(View(a), LinearLayout.LayoutParams(1, dp(8))); chips(l, Desen.ARA.toList(), { board.aralik }) { board.aralik = it; Satir.olc(board); Boards.save(); canvasView.invalidate(); ciz() } }
            }
            ciz()
        }
    }

    private fun pickImage() {
        Pano.pendingBoard = board.id
        try {
            @Suppress("DEPRECATION")
            a.startActivityForResult(Pano.pickIntent(), Pano.PICK)
        } catch (_: Exception) { a.toast("Galeri açılamadı") }
    }

    /** Galeriden seçilen resim (Activity.onActivityResult'tan çağrılır). */
    fun addImage(uri: android.net.Uri) {
        Thread {
            val ok = Pano.addImage(a.applicationContext, uri)
            a.runOnUiThread {
                if (!ok) { a.toast("Resim eklenemedi"); return@runOnUiThread }
                val p = Pano.items.removeAt(0); Pano.save()
                val r = Boards.imageRatio(a, p.file)
                canvasView.snapshot()
                val w = 0.7f
                val y = (canvasView.visibleCenterY() - w * r / 2).coerceAtLeast(0.02f)
                board.items += BItem(Goals.newId(), "img", (canvasView.visibleCenterX() - w / 2).coerceAtLeast(0.02f), y, w, w * r, "", 0, p.file)
                Boards.save(); canvasView.invalidate()
            }
        }.start()
    }

    /** Resmi 90° saat yönünde döndürür (dosya yeniden yazılır). */
    private fun rotate(it: BItem) {
        Thread {
            val nf = Pano.transform(a, it.file, 90, null)
            a.runOnUiThread {
                if (nf == null) { a.toast("Döndürülemedi"); return@runOnUiThread }
                val cx = it.x + it.w / 2; val cy = it.y + it.h / 2
                val w = it.h; val h = it.w
                it.file = nf; it.w = w; it.h = h; it.x = cx - w / 2; it.y = cy - h / 2
                Boards.save(); canvasView.invalidate()
            }
        }.start()
    }

    private fun editNote(item: BItem?) {
        val et = a.styleField(EditText(a)).apply {
            setText(item?.text ?: "")
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        // yazı boyu: kutudaki harfler seçilen boyda görünür
        var boy = item?.fs ?: Boards.notBoyu
        val kutu = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val sira = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false; setPadding(dp(24), dp(8), dp(24), dp(4)) }
        fun ciz() {
            et.textSize = floatArrayOf(13f, 17f, 23f, 30f)[boy.coerceIn(0, 3)] * Look.scale
            sira.removeAllViews()
            Boards.SIZE_NAMES.forEachIndexed { i, ad -> sira.addView(a.label("A", floatArrayOf(13f, 17f, 21f, 26f)[i], if (i == boy) Look.bg else Look.fg).apply {
                contentDescription = Dil.c("Yazı boyu: $ad"); gravity = Gravity.CENTER; background = KartPage.round(a, 14, if (i == boy) Look.accent else 0, if (i == boy) 0 else Look.cardStroke)
                setOnClickListener { a.buzz(); boy = i; ciz() }
            }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (i < 3) marginEnd = dp(8) }) }
        }
        ciz(); et.maxLines = 8; kutu.addView(sira); kutu.addView(a.fieldBox(et))
        noteDlg = Pencere(a)
            .setTitle(if (item == null) "Yeni not" else "Not")
            .setView(kutu)
            .setNegativeButton("Vazgeç", null)
            .setNeutralButton("El yazısı") { _, _ -> Yazi.handwritingTip(a) }
            .setPositiveButton("Kaydet") { _, _ ->
                val t = et.text.toString().trim()
                if (t.isEmpty()) return@setPositiveButton
                canvasView.snapshot()
                if (item == null) {
                    val y = canvasView.visibleCenterY() - 0.15f
                    val x = (canvasView.visibleCenterX() - 0.25f).coerceAtLeast(0.02f)
                    board.items += BItem(Goals.newId(), "note", x, y.coerceAtLeast(0.02f), 0.5f, 0.3f, t, 0, "", 0, boy).also { Boards.fitNote(a, it) }
                } else { item.text = t; item.fs = boy; Boards.fitNote(a, item) }
                Boards.notBoyu = boy
                Boards.save(); canvasView.invalidate()
            }
            .show()
    }

    /**
     * Zeminsiz yazı: pencere altta, yazı panoda dokunulan yerde yazılırken görünür. Klavye kapatmasın diye pano geçici olarak yukarı kayar.
     * Geri alma tek adımdır: yazma bitince kaydedilir, boş bırakılırsa hiç eklenmez.
     */
    private fun editText(item: BItem?, x: Float = 0f, y: Float = 0f) {
        val old = item?.copy(); val h0 = 0.075f / canvasView.zoomNow
        val t = item ?: BItem(Goals.newId(), "text", x, y - h0 / 2, 0.1f, h0, "", Db.flagInt("textBg"), "", canvasView.penColor, Db.flagInt("textBold")).also { board.items += it }
        canvasView.selected = t; canvasView.invalidate()
        val d = android.app.Dialog(a); d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = KartPage.round(a, 20, Look.pane, Look.cardStroke) }
        val et = a.styleField(EditText(a)).apply { setText(t.text); setSelection(t.text.length); hint = Dil.t("Yazını yaz"); maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        // harf boyu sabit; panonun kenarına gelen satır alta iner, sağda başlayan yazı sola kayar
        var line = t.h / Boards.textLines(t).size; val x0 = t.x; val bw = canvasView.dims().first
        fun fit() {
            t.text = Boards.wrapText(et.text.toString(), bw - 0.04f, line, t.fs == 1); t.h = line * Boards.textLines(t).size
            Boards.fitText(t); t.x = minOf(x0, bw - 0.02f - t.w).coerceAtLeast(0f); canvasView.invalidate()
        }
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, 0) }
        fun paint() {
            row.removeAllViews()
            fun chip(s: String, on: Boolean, f: () -> Unit) = row.addView(a.label(s, 14f, if (on) Look.bg else Look.fg).apply {
                gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8)); background = KartPage.round(a, 14, if (on) Look.accent else 0, if (on) 0 else Look.cardStroke); setOnClickListener { a.buzz(); f(); fit(); paint() } },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            chip("A−", false) { line = (line * 0.85f).coerceAtLeast(0.02f) }; chip("A+", false) { line = (line * 1.18f).coerceAtMost(0.8f) }
            chip("Kalın", t.fs == 1) { t.fs = 1 - t.fs; Db.setFlagInt("textBold", t.fs) }
            chip(listOf("Zeminsiz", "Gölgeli", "Zeminli")[Boards.textBg(t)], Boards.textBg(t) != 0) { t.color = (t.color + 1) % 3; Db.setFlagInt("textBg", t.color) }
        }
        val pal = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        fun dots() { pal.removeAllViews(); for (i in Boards.PEN_ORDER) pal.addView(View(a).apply { contentDescription = Dil.c(Boards.PEN_NAMES[i])
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Boards.penColor(i, board.paper)); setStroke(dp(if (i == t.tc) 3 else 1), if (i == t.tc) Look.accent else Look.gray) }
            setOnClickListener { a.buzz(); t.tc = i; fit(); dots() } }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(8) }) }
        paint(); dots()
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) {
                fit()
            }
        })
        val top = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(et, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(a.label("Tamam", 16f, Look.accent).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD); setPadding(dp(14), dp(10), dp(4), dp(10)); setOnClickListener { a.buzz(); d.dismiss() } })
        box.addView(top); box.addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) }); box.addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(pal) })
        d.setContentView(box)
        d.window?.let { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0)); w.setGravity(Gravity.BOTTOM); w.setDimAmount(0f)
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            @Suppress("DEPRECATION") w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        canvasView.focusOn(t)
        d.setOnDismissListener {
            canvasView.focusOn(null)
            val now = t.copy(); now.text = now.text.trimEnd()
            // geri alma kaydı eski hâl üzerinden alınır
            if (old == null) board.items.remove(t) else put(t, old)
            if (now.text.isBlank()) { if (old != null) { canvasView.snapshot(); board.items.remove(t) } }
            else if (old == null || old.text != now.text || old.h != now.h || old.tc != now.tc || old.fs != now.fs || old.color != now.color) {
                canvasView.snapshot(); put(t, now); Boards.fitText(t); if (old == null) board.items += t
            }
            canvasView.selected = t.takeIf { it in board.items }; setMode(BoardView.MOVE); Boards.save(); canvasView.invalidate()
        }
        d.show(); et.requestFocus()
        textDlg = d; textEt = et
    }
    internal var noteDlg: android.app.Dialog? = null
    internal fun notAc(item: BItem?) = editNote(item)
    internal var textDlg: android.app.Dialog? = null; internal var textEt: EditText? = null
    private fun put(t: BItem, v: BItem) { t.x = v.x; t.y = v.y; t.w = v.w; t.h = v.h; t.text = v.text; t.color = v.color; t.tc = v.tc; t.fs = v.fs }

    /** Seçilenleri başka panonun altına kopyalar; aralarındaki yerleşim korunur, resmin dosyası da ayrı kopyalanır */
    private fun baskaPano(l: List<BItem>) {
        val d = Boards.list.filter { it.id != board.id }; if (d.isEmpty() || l.isEmpty()) return
        a.choose("Hangi panoya?", d.map { it.name }) { w -> Boards.kopyala(a, l, d[w]); a.toast("${d[w].name} panosuna kopyalandı") }
    }

    private fun itemMenu(it: BItem) {
        val opts = mutableListOf("Öne getir", "Arkaya gönder")
        if (it.type == "note") { opts += "Görevlere ekle"; opts += "Düzenle"; opts += "Not rengi"; opts += "Yazı rengi"; opts += "Yazı boyu" }
        if (it.type == "text") { opts += "Düzenle"; opts += "Görevlere ekle" }
        if (it.type == "img") { opts += "Döndür"; opts += "Kırp"; opts += "Tam ekran aç" }
        if (it.type == "ink") { opts += "Yazıya çevir (Google Lens)"; opts += "Renk" }
        if (it.type == "ink") opts += "Kalınlık"
        if (it.type == Bant.TUR) opts += "Bant rengi"
        opts += "Kopyala"
        if (Boards.list.size > 1) opts += "Başka panoya kopyala"
        opts += "Sil"
        a.choose(when (it.type) { Bant.TUR -> "Ezber bandı"; "img" -> "Resim"; "ink" -> "El yazısı"; "text" -> "Yazı"; else -> "Not" }, opts) { w ->
            canvasView.snapshot()
            when (opts[w]) {
                "Öne getir" -> { board.items.remove(it); board.items += it }
                "Arkaya gönder" -> { board.items.remove(it); board.items.add(0, it) }
                "Düzenle" -> if (it.type == "text") editText(it) else editNote(it)
                "Görevlere ekle" -> Yazi.toTasks(a, it.text)
                "Not rengi" -> a.choose("Not rengi", Boards.NOTE_NAMES.toList()) { c -> it.color = c; Boards.save(); canvasView.invalidate() }
                "Yazı rengi" -> a.choose("Yazı rengi", Boards.TEXT_NAMES.toList()) { c -> it.tc = c; Boards.save(); canvasView.invalidate() }
                "Yazı boyu" -> a.choose("Yazı boyu", Boards.SIZE_NAMES.toList()) { c -> it.fs = c; Boards.fitNote(a, it); Boards.save(); canvasView.invalidate() }
                "Döndür" -> rotate(it)
                "Kırp" -> a.startActivity(Intent(a, CropActivity::class.java).putExtra("board", board.id).putExtra("item", it.id))
                "Tam ekran aç" -> a.startActivity(Intent(a, ImageActivity::class.java).putExtra("file", it.file))
                "Yazıya çevir (Google Lens)" -> Yazi.start(a, Ink.toBoard(it)) {
                    val i = board.items.indexOfFirst { x -> x.id == it.id }; val kalan = Ink.toBoard(it).filterNot { s -> Yazi.kalemMi(s) }
                    if (i >= 0) { if (kalan.isEmpty()) board.items.removeAt(i) else board.items[i] = Ink.make(it.id, kalan) }
                }
                "Renk" -> a.choose("Yazı rengi", Boards.PEN_NAMES.toList()) { c -> Ink.recolor(it, c); Boards.save(); canvasView.invalidate() }
                "Bant rengi" -> a.choose("Bant rengi", Boards.PEN_NAMES.toList()) { c -> it.tc = c; Boards.save(); canvasView.invalidate() }
                "Kalınlık" -> a.choose("Kalınlık", listOf("İnce", "Orta", "Kalın", "Çok kalın")) { k -> val i = board.items.indexOfFirst { x -> x === it }; if (i >= 0) { board.items[i] = Ink.kalin(it, k); canvasView.selected = board.items[i] }; Boards.save(); canvasView.invalidate() }
                "Kopyala" -> board.items += BItem(Goals.newId(), it.type, it.x + 0.04f, it.y + 0.04f, it.w, it.h, it.text, it.color, it.file, it.tc, it.fs, it.ink)
                "Başka panoya kopyala" -> baskaPano(listOf(it))
                "Sil" -> { board.items.remove(it); canvasView.selected = null }
            }
            Boards.save(); canvasView.invalidate()
        }
    }
}

/** Tam ekran pano. */
class BoardActivity : BaseActivity() {
    private var editor: BoardEditor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Boards.load(this)
        val b = Boards.byId(intent.getLongExtra("id", -1))
        if (b == null) { finish(); return }
        val e = BoardEditor(this, b, embedded = false, onBack = { finish() }, onBoardsChanged = { if (Boards.byId(b.id) == null) finish() })
        editor = e
        setContentView(e.view)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != Pano.PICK || resultCode != RESULT_OK) return
        data?.data?.let { editor?.addImage(it) }
    }

    override fun onResume() {
        super.onResume()
        Devam.clear()
        editor?.refresh()
    }

    override fun onBack() { if (editor?.satirBitir() != true) finish() }

    override fun onPause() {
        editor?.satirBitir(); Boards.save()
        editor?.board?.let { b -> if (isFinishing) Devam.clear() else Devam.set("pano", "Pano · ${b.name}") { it.put("id", b.id) } }
        super.onPause()
    }
}

/** Panonun çizildiği ve dokunulduğu yüzey. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class BoardView(ctx: Context, private val board: Board) : View(ctx) {

    companion object {
        const val MOVE = 0; const val PEN = 1; const val MARKER = 2; const val ERASE = 3
        const val LINE = 4; const val RECT = 5; const val CIRCLE = 6; const val SELECT = 7
        /** Seçilenleri birlikte sürükleme (Seç › Taşı / Kopyala) */
        const val GROUP = 8
        const val FILL = 9; const val ARROW = 10; const val TRI = 11; const val STAR = 12
        /** Yazı ekle: dokunulan yere yazılır */
        const val TEXT = 13
        /** Ezber bandı çekme */
        const val BANT = 14
        val KALEM = floatArrayOf(0.004f, 0.008f, 0.014f, 0.024f); val FOSFOR = floatArrayOf(0.02f, 0.035f, 0.05f, 0.07f)
        /** 0 henüz kalem görülmedi, 1 yalnız kalem yazar (parmak kaydırır), 2 parmak da yazar */
        var kalemKip: Int
            get() = Db.flagInt("kalemKip").coerceIn(0, 2)
            set(v) = Db.setFlagInt("kalemKip", v)
        val SHAPES = intArrayOf(LINE, ARROW, RECT, CIRCLE, TRI, STAR)

        /** Kenarları sık noktalarla doldurur ki yumuşatma köşeleri yuvarlamasın. */
        fun shapePoints(kind: Int, x0: Float, y0: Float, x1: Float, y1: Float): FloatArray {
            val out = ArrayList<Float>()
            fun seg(ax: Float, ay: Float, bx: Float, by: Float) {
                val n = 24
                for (i in 0 until n) { val t = i / n.toFloat(); out += ax + (bx - ax) * t; out += ay + (by - ay) * t }
            }
            fun poly(vararg p: Float) { var i = 0; while (i + 3 < p.size) { seg(p[i], p[i + 1], p[i + 2], p[i + 3]); i += 2 }; out += p[p.size - 2]; out += p[p.size - 1] }
            when (kind) {
                LINE -> { out += x0; out += y0; out += x1; out += y1 }
                ARROW -> {
                    val ang = Math.atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                    val len = hypot(x1 - x0, y1 - y0); val h = (len * 0.28f).coerceIn(0.015f, 0.08f)
                    val ax = x1 - h * Math.cos(ang - 0.45).toFloat(); val ay = y1 - h * Math.sin(ang - 0.45).toFloat()
                    val bx = x1 - h * Math.cos(ang + 0.45).toFloat(); val by = y1 - h * Math.sin(ang + 0.45).toFloat()
                    poly(x0, y0, x1, y1, ax, ay, x1, y1, bx, by)
                }
                TRI -> poly((x0 + x1) / 2, y0, x1, y1, x0, y1, (x0 + x1) / 2, y0)
                STAR -> {
                    val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
                    val rx = abs(x1 - x0) / 2; val ry = abs(y1 - y0) / 2
                    val p = FloatArray(22)
                    for (i in 0..10) {
                        val r = if (i % 2 == 0) 1f else 0.42f
                        val t = -Math.PI / 2 + Math.PI * i / 5
                        p[2 * i] = cx + rx * r * Math.cos(t).toFloat(); p[2 * i + 1] = cy + ry * r * Math.sin(t).toFloat()
                    }
                    poly(*p)
                }
                RECT -> {
                    seg(x0, y0, x1, y0); seg(x1, y0, x1, y1); seg(x1, y1, x0, y1); seg(x0, y1, x0, y0)
                    out += x0; out += y0
                }
                else -> {
                    val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
                    val rx = abs(x1 - x0) / 2; val ry = abs(y1 - y0) / 2
                    val n = 72
                    for (i in 0..n) {
                        val t = (2 * Math.PI * i / n)
                        out += cx + rx * Math.cos(t).toFloat(); out += cy + ry * Math.sin(t).toFloat()
                    }
                }
            }
            return out.toFloatArray()
        }
    }

    var mode = MOVE
    var penColor = 0
    var selected: BItem? = null
    var onChange: (() -> Unit)? = null
    var onEditNote: ((BItem) -> Unit)? = null
    var onOpenImage: ((BItem) -> Unit)? = null
    var onText: ((Float, Float) -> Unit)? = null
    /** Resmin üstüne yazı: hep serbest */
    var onSerbest: ((Float, Float) -> Unit)? = null
    /** Taşı aracında boş bir satıra dokunuldu; true dönerse yazma açıldı */
    var onSatir: ((Float, Float) -> Boolean)? = null
    /** Bakış (yakınlık, kayma) her çizimde bildirilir: üstteki yazı katmanı panoyla birlikte gitsin */
    var onBakis: (() -> Unit)? = null
    fun ekranX(x: Float) = x * u * zoom + panX
    fun birimX(x: Float) = (x - panX) / zoom / u
    fun birimY(y: Float) = (y - panY) / zoom / u
    fun kaydirBakis(dx: Float, dy: Float) { panX += dx; panY += dy; clampView(); invalidate() }
    fun yakinlastir(e: MotionEvent) { zoomTouch(e) }
    /** Yazarken satır çok küçük kalıyorsa yakınlaşır */
    fun okunur(satir: Float) { val en = 19 * resources.displayMetrics.density; if (satir * u * zoom < en) { zoom = (en / (satir * u)).coerceAtMost(3f); clampView(); invalidate() } }
    /** İmleç görünür kalsın (birim) */
    fun gorun(x: Float, y0: Float, y1: Float) { if (height == 0) return; val m = 14 * resources.displayMetrics.density; val ust = y0 * u * zoom + panY; val alt = y1 * u * zoom + panY; val sx = x * u * zoom + panX; var dx = 0f; var dy = 0f
        if (alt > height - m) dy = height - m - alt; if (ust + dy < 0f) dy = -ust; if (sx > width - m) dx = width - 3 * m - sx else if (sx < m) dx = minOf(3 * m - sx, -panX); if (dx != 0f || dy != 0f) kaydirBakis(dx, dy) }
    fun gecmiseKoy(d: String) { undoStack.addLast(d); while (undoStack.size > 40) undoStack.removeFirst(); redoStack.clear(); onChange?.invoke() }
    val zoomNow: Float get() = zoom
    /** Panodaki bir yüksekliğin görünüm içindeki yeri (px) */
    fun screenY(y: Float) = y * u * zoom + panY
    private var focusItem: BItem? = null
    private var focusBack: Triple<Float, Float, Float>? = null
    /**
     * Yazılırken öğe görünümün üstünde tutulur. Klavye açılınca pano da küçülür; bu yüzden yer her çizimde yeniden hesaplanır.
     * null: eski bakışa dön.
     */
    fun focusOn(t: BItem?) {
        if (t != null && focusItem == null) focusBack = Triple(zoom, panX, panY)
        focusItem = t
        if (t == null) focusBack?.let { (z, x, y) -> zoom = z; panX = x; panY = y; focusBack = null }
        clampView(); invalidate()
    }
    var onMenu: ((BItem) -> Unit)? = null

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var drawing: MutableList<Float>? = null
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var wasSelected = false
    private var scaling = false
    private var pendingSnap: String? = null
    private val u: Float get() = width.toFloat().coerceAtLeast(1f)
    private val bgPaint = Paint().apply { color = Boards.bgColor(board) }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Boards.dotColor(board) }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    /** Sağ alt tutamaçtan boyutlandırma */
    private var resizing = false
    private var shapeStart: Pair<Float, Float>? = null

    fun refreshBg() {
        bgPaint.color = Boards.bgColor(board)
        dotPaint.color = Boards.dotColor(board)
        invalidate()
    }
    private val livePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    init {
        clipToOutline = true
        background = (ctx as android.app.Activity).cardBg(16)
    }

    fun visibleCenterY(): Float = ((height / 2f - panY) / zoom) / u
    fun visibleCenterX(): Float = ((width / 2f - panX) / zoom) / u
    /** Bir öğe en fazla ne kadar genişleyebilir (büyük panoda daha çok) */
    private fun maxW(): Float = maxOf(1.6f, dims().first)

    // ---------------------------------------------------------------- panoyu yakınlaştırma / kaydırma (iki parmak)

    /** Görünüm: yakınlık ve kayma (piksel). Pano verisi değişmez, yalnızca bakış. */
    var zoom = 1f; private set
    private var panX = 0f; private var panY = 0f
    private val viewM = android.graphics.Matrix(); private val invM = android.graphics.Matrix()
    /** İki parmakla pano yakınlaştırılıyor (bu dokunuş bitene kadar başka işe gitmez) */
    private var boardZoom = false
    private var lastFx = 0f; private var lastFy = 0f
    private val chip = RectF()
    private var chipDown = false
    private val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipText = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * Panonun boyutu (birim). Ekran: genişlik 1, içerik aşağı uzadıkça uzar.
     * A4/A3: sabit sayfa. Sonsuz: içerik sağa ve aşağı gittikçe pano da büyür.
     */
    fun dims(): Pair<Float, Float> {
        Boards.fixedDims(board)?.let { return it }
        val viewH = height / u
        val (r, bt) = Boards.contentEnd(board)
        val live = if (board.size == 5) maxOf(1f, r + 0.6f) to maxOf(viewH, bt + 0.6f)
            else 1f to maxOf(viewH, bt + 0.35f)
        // dokunuş sürerken pano küçülmez (taşınan şey yüzünden görüntü kaymasın, yakınlık zıplamasın)
        val f = touchDims ?: return live
        return maxOf(f.first, live.first) to maxOf(f.second, live.second)
    }
    private var touchDims: Pair<Float, Float>? = null

    /** En uzak yakınlık: sabit ve sonsuz panoda tamamı ekrana sığar; ekran panosunda 1 */
    private fun minZoom(): Float {
        if (board.size == 0) return 1f
        val (bw, bh) = dims()
        return minOf(1f, width / (bw * u), height / (bh * u)).coerceAtLeast(0.1f)
    }

    private fun clampView() {
        // yakınlık burada zorla değiştirilmez (içerik silinince/taşınınca kendiliğinden yakınlaşmasın);
        // sınırı iki parmakla yakınlaştırırken uygulanır
        zoom = zoom.coerceIn(0.1f, 5f)
        val (bw, bh) = dims()
        val cw = bw * u * zoom; val ch = bh * u * zoom
        // A4/A3 sayfası ortada; ekran ve sonsuz pano sola ve yukarı yaslı (solda boşluk olmaz)
        val fixed = Boards.fixedDims(board) != null
        if (board.size == 5) {
            // sonsuz pano: köşeye ve kenara rahat yaklaşılsın diye her yanda ekranın üçte biri kadar boşluk
            val mx = width * 0.35f; val my = height * 0.35f
            panX = panX.coerceIn(minOf(0f, width - cw) - mx, mx)
            panY = panY.coerceIn(minOf(0f, height - ch) - my, my)
        } else {
            panX = if (cw <= width) (if (fixed) (width - cw) / 2 else 0f) else panX.coerceIn(width - cw, 0f)
            panY = if (ch <= height) (if (fixed) (height - ch) / 2 else 0f) else panY.coerceIn(height - ch, 0f)
        }
        focusItem?.let { panY = minOf(panY, context.dp(56) - it.y * u * zoom) }
        viewM.reset(); viewM.postScale(zoom, zoom); viewM.postTranslate(panX, panY); viewM.invert(invM)
    }

    /** Ekranda görünen bölge (birim) */
    private fun visible(): RectF = RectF(-panX / zoom / u, -panY / zoom / u, (width - panX) / zoom / u, (height - panY) / zoom / u)

    /** "Sığdır": panonun tamamı (ekran panosunda genişlik) görünür */
    fun resetView() { zoom = minZoom(); panX = 0f; panY = 0f; clampView(); invalidate() }

    private val boardScaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val nz = (zoom * d.scaleFactor).coerceIn(minZoom(), 5f)
            val fx = d.focusX; val fy = d.focusY
            panX = fx - (fx - panX) * (nz / zoom); panY = fy - (fy - panY) * (nz / zoom)
            zoom = nz
            clampView(); invalidate(); return true
        }
    })

    /** İki parmak: pano yakınlaşır ve kayar. true = olay burada kaldı */
    private fun zoomTouch(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_POINTER_DOWN && !boardZoom && yaziyor(e)) return false     // yazarken değen avuç çizgiyi kesmez
        if (e.actionMasked == MotionEvent.ACTION_POINTER_DOWN && e.pointerCount == 2 && !boardZoom) {
            // Taşı modunda iki parmak seçili öğenin üstündeyse onu büyütür; başka yerdeyse panoyu
            val sel = selected
            if (mode == MOVE && sel != null) {
                val p = floatArrayOf((e.getX(0) + e.getX(1)) / 2, (e.getY(0) + e.getY(1)) / 2); invM.mapPoints(p)
                val m = 0.06f
                if (p[0] / u in (sel.x - m)..(sel.x + sel.w + m) && p[1] / u in (sel.y - m)..(sel.y + sel.h + m)) return false
                // öğeye başlamış tek parmaklı sürüklemeyi bırak
                pendingSnap?.let { snap -> if (snap != state()) { undoStack.addLast(snap); redoStack.clear(); onChange?.invoke() } }
                resizing = false
            }
            boardZoom = true; endGrab()
            drawing = null; shapeStart = null; selRect = null; selYol.clear(); pendingSnap = null
            lastFx = (e.getX(0) + e.getX(1)) / 2; lastFy = (e.getY(0) + e.getY(1)) / 2
            invalidate()
        }
        if (!boardZoom) return false
        boardScaler.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_MOVE && e.pointerCount >= 2) {
            val fx = (e.getX(0) + e.getX(1)) / 2; val fy = (e.getY(0) + e.getY(1)) / 2
            if (!boardScaler.isInProgress || true) { panX += fx - lastFx; panY += fy - lastFy; clampView(); invalidate() }
            lastFx = fx; lastFy = fy
        }
        if (e.actionMasked == MotionEvent.ACTION_POINTER_UP && e.pointerCount == 2) {
            val k = if (e.actionIndex == 0) 1 else 0
            lastFx = e.getX(k); lastFy = e.getY(k)
        }
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) boardZoom = false
        return true
    }

    // ---------------------------------------------------------------- geri al / ileri al

    private fun state(): String = board.toJson().toString()

    private fun restore(json: String) {
        val b = Board.from(JSONObject(json))
        board.items.clear(); board.items.addAll(b.items)
        board.strokes.clear(); board.strokes.addAll(b.strokes)
        fresh.clear(); removeCallbacks(groupRun)
        if (group != null) { group = null; groupDrag = false; post { bitir() } }
        selected = null; grab = null; removeCallbacks(holdRun)
        onChange?.invoke(); invalidate()
    }

    fun durum(): String = state()
    /** Son anlık görüntüye iz bırakmadan döner (seçilip hiçbir şey değiştirilmediyse) */
    fun vazgec() { undoStack.removeLastOrNull()?.let { restore(it) } }

    fun snapshot() {
        undoStack.addLast(state())
        while (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo() {
        val s = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(state()); restore(s)
    }

    fun redo() {
        val s = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(state()); restore(s)
    }

    // ---------------------------------------------------------------- çizim

    /**
     * Yarım kalan çizgi, şekil önizlemesi, seçim kutusu ve birlikte taşınanlar.
     * uu: birim başına piksel; sc: ekrandaki büyütme (çizgi kalınlıkları için). Yazma alanı da çağırır.
     */
    fun drawLive(c: Canvas, uu: Float, sc: Float) {
        val d = resources.displayMetrics.density / sc
        drawing?.let { pts ->
            if (pts.size >= 2) Boards.drawStroke(c, Stroke(penColor, strokeW(), strokeA(), pts.toFloatArray()), uu, livePaint, board.paper)
        }
        (grab?.let { g -> RectF(g.box).apply { offset(g.dx, g.dy) } } ?: groupBounds())?.let { r ->
            val rr = RectF(r.left * uu - 6 * d, r.top * uu - 6 * d, r.right * uu + 6 * d, r.bottom * uu + 6 * d)
            selFill.color = Look.accent; selFill.alpha = 22; c.drawRoundRect(rr, 6 * d, 6 * d, selFill)
            selLine.color = Look.accent; selLine.strokeWidth = 2f * d; c.drawRoundRect(rr, 6 * d, 6 * d, selLine)
            if (group != null) { selFill.alpha = 255; c.drawCircle(rr.right, rr.bottom, 9 * d, selFill) }
        }
        if (selRect != null && mode == SELECT && !Kement.kutuMu(selYol)) {
            val yol = android.graphics.Path().apply { moveTo(selYol[0] * uu, selYol[1] * uu); var i = 2; while (i + 1 < selYol.size) { lineTo(selYol[i] * uu, selYol[i + 1] * uu); i += 2 } }
            selFill.color = Look.accent; selFill.alpha = 28; c.drawPath(yol, selFill); selLine.color = Look.accent; selLine.strokeWidth = 1.8f * d; c.drawPath(yol, selLine)
        } else selRect?.let { r ->
            val rr = RectF(minOf(r.left, r.right) * uu, minOf(r.top, r.bottom) * uu, maxOf(r.left, r.right) * uu, maxOf(r.top, r.bottom) * uu)
            selFill.color = Look.accent; selFill.alpha = 28; c.drawRoundRect(rr, 6 * d, 6 * d, selFill)
            selLine.color = Look.accent; selLine.strokeWidth = 1.6f * d; c.drawRoundRect(rr, 6 * d, 6 * d, selLine)
        }
    }

    /**
     * Yazma alanından gelen dokunuş (kalem dışındaki araçlar: silgi, şekil, seç, kova, taşı…).
     * m: alan pikselinden pano pikseline; sc: alandaki büyütme (dokunma alanları buna göre).
     */
    fun padTouch(e: MotionEvent, m: android.graphics.Matrix, sc: Float) {
        if (e.pointerCount > 1) return
        val ev = MotionEvent.obtain(e); ev.transform(m)
        val z0 = zoom; zoom = sc
        try { dispatchTool(ev) } finally { zoom = z0; ev.recycle() }
    }

    // ---------------------------------------------------------------- basılı tutup taşıma (her araçta)

    /** Taşınan şekil, onunla giden boya ve kenar çizgileri, el yazısı blokları ya da öğeler; hepsi başlangıç yerleriyle */
    private class Grab(val x: Float, val y: Float, val at: List<Pair<Int, Stroke>>, val items: List<Triple<BItem, Float, Float>>, val box: RectF, val snap: String) { var dx = 0f; var dy = 0f }
    private var grab: Grab? = null
    internal val grabbing get() = grab != null
    private var holdX = 0f; private var holdY = 0f; private var holdR = 0f
    private val holdRun = Runnable {
        val x = holdX; val y = holdY
        // kalemle yazarken yalnız şeklin çizgisi tutar; öbür araçlarda şeklin içi ve not/resim de
        val pen = mode == PEN || mode == MARKER
        if (pen && board.strokes.none { s -> fresh.none { it === s } && Sekil.near(s, x, y, holdR) }) return@Runnable
        flushGroup()
        val s = lineAt(x, y, holdR).takeIf { pen || Bant.bul(board, x, y) == null }
        val item = if ((s == null || Bant.bul(board, x, y) != null) && !pen) hit(x * u, y * u) else null
        val t = s ?: if (item == null && !pen) areaAt(x, y) else null
        if (t != null || item != null) { startGrab(x, y, t, item); performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
    }

    private fun lineAt(x: Float, y: Float, r: Float) = board.strokes.lastOrNull { !it.fill && Sekil.near(it, x, y, r) }
    /** Dokunulan boyalı alan ya da kapalı şekil (en küçüğü) */
    private fun areaAt(x: Float, y: Float) = board.strokes.filter { (it.fill || Boards.closed(it)) && it.box.contains(x, y) && Boards.inside(it, x, y) }.minByOrNull { it.box.width() * it.box.height() }

    private fun startGrab(x: Float, y: Float, s: Stroke?, item: BItem?) {
        val snap = state()
        val (ss, blocks) = if (s != null) Sekil.linked(board, s) else emptyList<Stroke>() to listOfNotNull(item)
        val at = ss.map { k -> board.strokes.indexOfFirst { it === k } to k }
        val box = RectF(); var first = true
        fun add(r: RectF) { if (first) { box.set(r); first = false } else box.set(minOf(box.left, r.left), minOf(box.top, r.top), maxOf(box.right, r.right), maxOf(box.bottom, r.bottom)) }
        ss.forEach { add(it.box) }; blocks.forEach { add(RectF(it.x, it.y, it.x + it.w, it.y + it.h)) }
        drawing = null; shapeStart = null; selRect = null; pendingSnap = null; selected = null
        grab = Grab(x, y, at, blocks.map { Triple(it, it.x, it.y) }, box, snap)
        invalidate()
    }

    private fun grabTo(x: Float, y: Float) {
        val g = grab ?: return
        val (bw, bh) = dims(); val m = 0.05f
        // sola ve yukarı taşmaz (zaten taşmışsa olduğu kadar); sağda ve altta bir parçası hep panoda kalır. Sonsuz panoda sağ ve alt serbest.
        g.dx = (x - g.x).coerceAtLeast(minOf(0f, -g.box.left)); g.dy = (y - g.y).coerceAtLeast(minOf(0f, -g.box.top))
        if (board.size != 5) { g.dx = g.dx.coerceAtMost(maxOf(0f, bw - m - g.box.left)); if (Boards.fixedDims(board) != null) g.dy = g.dy.coerceAtMost(maxOf(0f, bh - m - g.box.top)) }
        for ((i, s) in g.at) board.strokes[i] = Sekil.moved(s, g.dx, g.dy)
        for ((it, x0, y0) in g.items) { it.x = x0 + g.dx; it.y = y0 + g.dy }
        invalidate()
    }

    private fun endGrab() {
        removeCallbacks(holdRun)
        val g = grab ?: return
        grab = null
        if (g.dx != 0f || g.dy != 0f) { undoStack.addLast(g.snap); while (undoStack.size > 40) undoStack.removeFirst(); redoStack.clear(); onChange?.invoke() }
        invalidate()
    }

    /** true: dokunuş taşımaya ait, araca gitmez */
    private fun grabTouch(e: MotionEvent): Boolean {
        val x = e.x / u; val y = e.y / u
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                endGrab()
                if (mode == ERASE || mode == GROUP) return false
                holdX = x; holdY = y; holdR = 0.03f / zoom
                if (mode == MOVE) {
                    // Taşı aracı: beklemeden sürüklenir. Seçili öğenin tutamacı ve üstteki not/resim önce gelir.
                    val sel = selected
                    if (sel != null && hypot(e.x - (sel.x + sel.w) * u, e.y - (sel.y + sel.h) * u) < 26 * resources.displayMetrics.density / zoom) return false
                    if (Bant.bul(board, x, y) != null) return false
                    val s = lineAt(x, y, holdR * 0.7f) ?: if (hit(e.x, e.y) == null) areaAt(x, y) else null
                    if (s != null) { startGrab(x, y, s, null); return true }
                } else postDelayed(holdRun, 420)
            }
            MotionEvent.ACTION_MOVE -> {
                if (grab != null) { if (e.pointerCount == 1) grabTo(x, y); return true }
                if (hypot(x - holdX, y - holdY) * u * zoom > 9 * resources.displayMetrics.density) removeCallbacks(holdRun)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { val had = grab != null; endGrab(); return had }
        }
        return grab != null
    }

    private fun dispatchTool(ev: MotionEvent) {
        if (grabTouch(ev)) return
        when (mode) {
            PEN, MARKER -> drawTouch(ev)
            LINE, RECT, CIRCLE, ARROW, TRI, STAR -> shapeTouch(ev)
            ERASE -> eraseTouch(ev)
            SELECT -> selectTouch(ev)
            GROUP -> groupTouch(ev)
            BANT -> bantTouch(ev)
            FILL -> fillTouch(ev)
            TEXT -> if (ev.actionMasked == MotionEvent.ACTION_UP) { val i = hit(ev.x, ev.y); if (i?.type == "text") onEditNote?.invoke(i) else if (i?.type == "img") onSerbest?.invoke(ev.x / u, ev.y / u) else onText?.invoke(ev.x / u, ev.y / u) }
            else -> moveTouch(ev)
        }
    }

    /**
     * Boya kovası: dokunulan noktayı çevreleyen alan dolar. Alan tek bir kapalı şekil de olabilir,
     * birbirine değen çizgilerin arası da (uçlarda küçük boşluk kalsa bile).
     */
    private fun fillTouch(e: MotionEvent) {
        if (e.actionMasked != MotionEvent.ACTION_UP) return
        flushGroup()
        val x = e.x / u; val y = e.y / u
        val lines = board.strokes.filter { !it.fill } + board.items.filter { it.type == "ink" }.flatMap { Ink.toBoard(it) }.filter { !it.fill }
        val shape = lines.filter { Boards.closed(it) && it.box.contains(x, y) && Boards.inside(it, x, y) }.minByOrNull { it.box.width() * it.box.height() }
        if (filling) return
        filling = true
        // büyük panoda alan hesabı yarım saniyeyi bulabilir: arka planda, ekran donmasın
        Thread {
            val full = runCatching { Sekil.regionFull(lines, x, y) }.getOrNull()
            post { filling = false; applyFill(x, y, shape, full?.first, full?.second ?: emptyList()) }
        }.start()
    }

    private var filling = false
    internal val fillBusy get() = filling

    private fun applyFill(x: Float, y: Float, shape: Stroke?, reg: FloatArray?, holes: List<FloatArray> = emptyList()) {
        // alan tek şeklin kendisiyse onun pürüzsüz sınırı kullanılır
        val pts = when {
            reg == null -> shape?.pts
            shape != null && abs(Sekil.area(reg) / Sekil.area(shape.pts).coerceAtLeast(1e-6f) - 1f) < 0.15f -> shape.pts
            else -> reg
        }
        if (pts == null) { context.toast("Burası kapalı değil: çizgilerin uçlarını birleştir"); return }
        snapshot()
        val f = Stroke(penColor, 0f, 255, pts.copyOf(), true, holes); val a = Sekil.area(pts)
        // aynı alanın eski boyası yenisiyle değişir (el yazısı bloğunun içindeki eski boya da)
        fun same(o: Stroke) = o.fill && o.box.contains(x, y) && Boards.inside(o, x, y) && abs(Sekil.area(o.pts) / a - 1f) < 0.12f
        board.strokes.removeAll { same(it) }
        for (it in board.items) if (it.type == "ink") { val l = Ink.toBoard(it); if (l.any { s -> same(s) }) it.ink = it.ink.filterIndexed { i, _ -> !same(l[i]) } }
        // çizgilerin altına; daha büyük boyalı bir alanın içindeyse onun üstüne
        if (!Ink.putFill(board, f, x, y))
            board.strokes.add(board.strokes.indexOfLast { it.fill && it.box.contains(x, y) && Boards.inside(it, x, y) } + 1, f)
        onChange?.invoke(); invalidate()
    }

    override fun onDraw(c: Canvas) {
        clampView(); onBakis?.invoke()
        val (bw, bh) = dims()
        val fixed = Boards.fixedDims(board) != null
        if (fixed) {
            // sayfa: dışı koyu, sayfa kenarlı
            c.drawColor(if (Look.light) Color.rgb(214, 214, 210) else Color.rgb(12, 12, 12))
        } else c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        c.save()
        c.concat(viewM)
        if (fixed) c.drawRect(0f, 0f, bw * u, bh * u, bgPaint)
        if (board.size == 5 && (panX > 0f || panY > 0f)) {
            val d = resources.displayMetrics.density; val v = visible()
            edgePaint.color = Boards.dotColor(board); edgePaint.strokeWidth = 1.5f * d / zoom
            c.drawLine(0f, 0f, maxOf(0f, v.right) * u, 0f, edgePaint); c.drawLine(0f, 0f, 0f, maxOf(0f, v.bottom) * u, edgePaint)
        }
        val vis = visible()
        Desen.ciz(c, board, u, vis, bw, bh, resources.displayMetrics.density / zoom, zoom)
        // ince nokta ızgarası (yalnızca görünen kısım)
        val step = u / 20f
        val x0 = maxOf(step, (Math.floor((vis.left * u / step).toDouble()).toFloat() + 1) * step)
        var y = maxOf(step, (Math.floor((vis.top * u / step).toDouble()).toFloat() + 1) * step)
        val xEnd = minOf(bw * u, vis.right * u); val yEnd = minOf(bh * u, vis.bottom * u)
        if (board.desen == Desen.NOKTA && (xEnd - x0) / step * (yEnd - y) / step < 6000) while (y < yEnd) {
            var x = x0
            while (x < xEnd) { c.drawCircle(x, y, 1.2f / zoom.coerceAtMost(1f), dotPaint); x += step }
            y += step
        }
        Boards.draw(context, c, board, width, if (mode == MOVE) selected else null, vis)
        drawLive(c, u, zoom)
        if (eraseShow && mode == ERASE) {
            val d = resources.displayMetrics.density
            erasePaint.strokeWidth = 1.5f * d / zoom; erasePaint.color = Look.gray
            c.drawCircle(eraseX * u, eraseY * u, eraseR() * u, erasePaint)
        }
        padBox?.let { r ->
            val d = resources.displayMetrics.density
            val rr = RectF(r.left * u, r.top * u, r.right * u, r.bottom * u)
            padPaint.style = Paint.Style.FILL; padPaint.color = Look.accent; padPaint.alpha = 22; c.drawRect(rr, padPaint)
            padPaint.style = Paint.Style.STROKE; padPaint.alpha = 255; padPaint.strokeWidth = 1.8f * d; c.drawRect(rr, padPaint)
        }
        c.restore()
        onDrawn?.invoke()
        // yakınlaştırılmışken: köşede yüzde ve "Sığdır"
        if (zoom > minZoom() + 0.01f || (board.size == 0 && panY < -1f)) {
            val d = resources.displayMetrics.density
            val t = Dil.t("%${Math.round(zoom * 100)} · Sığdır")
            chipText.textSize = 12 * d; chipText.color = Look.bg
            val tw = chipText.measureText(t)
            chip.set(width - tw - 30 * d, 8 * d, width - 8 * d, 36 * d)
            chipPaint.color = Look.fg; chipPaint.alpha = 200
            c.drawRoundRect(chip, 14 * d, 14 * d, chipPaint)
            c.drawText(t, chip.left + 11 * d, chip.centerY() + 4.3f * d, chipText)
        } else chip.setEmpty()
    }

    // ---------------------------------------------------------------- seçim (kalem yazısını resme çevirmek için)

    /** Birim cinsinden; sol/üst = başlangıç, sağ/alt = parmağın yeri */
    private var selRect: RectF? = null
    var onSelection: ((Sel) -> Unit)? = null

    /** Seçim: serbest çizgiler, el yazısı bloklarının kutuya giren kısımları, ortası kutuda olan resim/notlar */
    class Part(val item: BItem, val all: List<Stroke>, val picked: List<Stroke>)
    class Sel(val loose: List<Stroke>, val parts: List<Part>, val items: List<BItem>) {
        val strokes: List<Stroke> get() = loose + parts.flatMap { it.picked }
        val empty get() = loose.isEmpty() && parts.isEmpty() && items.isEmpty()
    }
    private val selFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val selLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f)
    }
    fun clearSelection() { selYol.clear(); if (selRect != null) { selRect = null; invalidate() } }
    /** Seçerken parmağın çizdiği yol (birim) */
    private val selYol = ArrayList<Float>()

    // ---------------------------------------------------------------- birlikte taşıma

    private var group: List<BItem>? = null
    private var groupDrag = false
    /** Köşeden büyütme: çerçevenin ve parçaların başlangıç hâli */
    private var buyut: Pair<RectF, List<FloatArray>>? = null
    var onGroupDone: (() -> Unit)? = null
    /** Seçim hangi yoldan biterse bitsin bir kez çağrılır */
    var onGroupEnd: (() -> Unit)? = null
    val grup: List<BItem>? get() = group
    fun grupDegistir(l: List<BItem>) { if (group != null) { group = l; onChange?.invoke(); invalidate() } }

    fun startGroup(items: List<BItem>) { group = items; selRect = null; selYol.clear(); selected = null; mode = GROUP; invalidate() }
    private fun bitir() { val f = onGroupEnd; onGroupEnd = null; f?.invoke(); val d = onGroupDone; onGroupDone = null; d?.invoke() }
    fun endGroup() { if (group == null) return; group = null; groupDrag = false; buyut = null; invalidate(); bitir() }

    private fun groupBounds(): RectF? {
        val g = group ?: return null
        if (g.isEmpty()) return null
        return RectF(g.minOf { it.x }, g.minOf { it.y }, g.maxOf { it.x + it.w }, g.maxOf { it.y + it.h })
    }

    private fun groupTouch(e: MotionEvent) {
        val g = group ?: return
        val x = e.x / u; val y = e.y / u
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val b = groupBounds() ?: return
                val m = 0.04f / zoom
                if (hypot(x - b.right, y - b.bottom) * u * zoom < 28 * resources.displayMetrics.density) { buyut = b to g.map { floatArrayOf(it.x, it.y, it.w, it.h) }; pendingSnap = state() }
                else if (x in (b.left - m)..(b.right + m) && y in (b.top - m)..(b.bottom + m)) {
                    groupDrag = true; lastX = x; lastY = y; pendingSnap = state()
                } else endGroup()   // dışarı dokunmak: bitti
            }
            MotionEvent.ACTION_MOVE -> {
                buyut?.let { (b, l) ->
                    if (e.pointerCount > 1) return
                    val k = (((x - b.left) + (y - b.top)) / (b.width() + b.height()).coerceAtLeast(.001f)).coerceIn(.04f / maxOf(b.width(), b.height()), maxOf(1f, minOf(maxW() / b.width(), 3f / b.height())))
                    g.forEachIndexed { i, it -> val q = l[i]; it.x = b.left + (q[0] - b.left) * k; it.y = b.top + (q[1] - b.top) * k; it.w = q[2] * k; it.h = q[3] * k }
                    invalidate(); return
                }
                if (!groupDrag || e.pointerCount > 1) return
                val dx = x - lastX; val dy = y - lastY
                val b = groupBounds() ?: return
                // sola ve yukarı taşmasın
                val ddx = if (board.size == 5 || Boards.fixedDims(board) != null) maxOf(dx, -b.left) else dx
                val ddy = maxOf(dy, -b.top)
                g.forEach { it.x += ddx; it.y += ddy }
                lastX = x; lastY = y; invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (groupDrag || buyut != null) {
                    groupDrag = false; buyut = null
                    pendingSnap?.let { snap -> if (snap != state()) { undoStack.addLast(snap); redoStack.clear(); onChange?.invoke() } }
                    pendingSnap = null
                }
            }
        }
    }

    // ---------------------------------------------------------------- el yazısı blokları

    private val fresh = ArrayList<Stroke>()
    private val groupRun = Runnable { flushGroup() }

    /** Kalem çizgisi ekler; kalemle yazılanlar kısa bir duraksamadan sonra yakınlarıyla tek parça olur */
    fun addStroke(s: Stroke, group: Boolean) {
        snapshot()
        board.strokes += s
        if (group) { fresh += s; removeCallbacks(groupRun); postDelayed(groupRun, 1200) }
        onChange?.invoke(); invalidate()
    }

    fun flushGroup() {
        removeCallbacks(groupRun)
        if (fresh.isEmpty()) return
        val l = fresh.toList(); fresh.clear()
        if (Ink.group(board, l)) { onChange?.invoke(); invalidate() }
    }

    override fun onDetachedFromWindow() { endGrab(); flushGroup(); super.onDetachedFromWindow() }

    // ---------------------------------------------------------------- yazma alanı kutusu

    /** Yazma alanı açıkken panodaki hedef kutu (birim); dokunuş kutuyu taşır */
    var padBox: RectF? = null
    var onPadPlace: ((Float, Float) -> Unit)? = null
    /** Pano her çizildiğinde (yazma alanındaki büyüteç de tazelensin) */
    var onDrawn: (() -> Unit)? = null
    private val padPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun selectTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { selRect = RectF(e.x / u, e.y / u, e.x / u, e.y / u); selYol.clear(); selYol += e.x / u; selYol += e.y / u; invalidate() }
            MotionEvent.ACTION_MOVE -> selRect?.let { it.right = e.x / u; it.bottom = e.y / u
                for (h in 0 until e.historySize) { selYol += e.getHistoricalX(h) / u; selYol += e.getHistoricalY(h) / u }; selYol += e.x / u; selYol += e.y / u; invalidate() }
            MotionEvent.ACTION_UP -> {
                if (selRect == null || selYol.size < 2) return
                val yol = selYol.toList(); val box = Kement.sinir(yol); val ic = Kement.icinde(yol)
                flushGroup()
                val parts = board.items.filter { it.type == "ink" }.mapNotNull { it ->
                    val all = Ink.toBoard(it); val p = Boards.strokesIn(all, ic)
                    if (p.isEmpty()) null else Part(it, all, p)
                }
                val sel = Sel(Boards.strokesIn(board.strokes, ic), parts,
                    board.items.filter { it.type != "ink" && it.type != Satir.TUR && ic(it.x + it.w / 2, it.y + it.h / 2) })
                if (sel.empty) {
                    clearSelection()
                    if (box.width() > 0.02f || box.height() > 0.02f) context.toast("Seçtiğin alanda bir şey yok")
                    else context.toast("Seçmek istediğin yerin çevresini parmağınla çiz")
                } else onSelection?.invoke(sel)
            }
            MotionEvent.ACTION_CANCEL -> clearSelection()
        }
    }

    // ---------------------------------------------------------------- ezber bandı

    private fun bantAcKapat(it: BItem) { it.fs = if (Bant.acik(it)) 0 else 1; performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); onChange?.invoke(); invalidate() }
    private fun bantTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { selRect = RectF(e.x / u, e.y / u, e.x / u, e.y / u); invalidate() }
            MotionEvent.ACTION_MOVE -> selRect?.let { it.right = e.x / u; it.bottom = e.y / u; invalidate() }
            MotionEvent.ACTION_UP -> { val r = selRect ?: return; selRect = null; r.sort()
                if (r.width() > .03f) { snapshot(); board.items += Bant.yeni(r); onChange?.invoke() }
                else if (r.height() < .03f) Bant.bul(board, e.x / u, e.y / u)?.let { bantAcKapat(it) }
                invalidate() }
            MotionEvent.ACTION_CANCEL -> { selRect = null; invalidate() }
        }
    }

    // ---------------------------------------------------------------- kalem ve avuç

    var onKalem: (() -> Unit)? = null
    private var kalemAt = 0L; private var parmakYok = false; private var kaydirma = false; private var geciciMod = -1
    private var px0 = 0f; private var py0 = 0f; private var ciziBas = 0L
    private val cizimModu get() = mode == PEN || mode == MARKER || mode == ERASE || mode in SHAPES
    private fun kalemVar(e: MotionEvent) = (0 until e.pointerCount).any { e.getToolType(it) == MotionEvent.TOOL_TYPE_STYLUS || e.getToolType(it) == MotionEvent.TOOL_TYPE_ERASER }
    private fun kalemGoruldu(e: MotionEvent) { kalemAt = e.eventTime; if (e.actionMasked == MotionEvent.ACTION_DOWN && kalemKip == 0) { kalemKip = 1; onKalem?.invoke() } }
    /** Yazma alanı için: yalnız kalem yazarken parmak iz bırakmaz */
    fun parmakYasak(e: MotionEvent): Boolean { if (kalemVar(e)) { kalemGoruldu(e); return false }; return kalemKip == 1 && cizimModu }
    override fun onHoverEvent(e: MotionEvent): Boolean { if (kalemVar(e)) kalemAt = e.eventTime; return super.onHoverEvent(e) }
    /** Çizgi belirgin biçimde ilerledi: ikinci temas yakınlaştırma değil, avuçtur */
    private fun yaziyor(e: MotionEvent): Boolean { val l = drawing ?: return false; if (mode != PEN && mode != MARKER || l.size < 6) return false; if (kalemVar(e)) return true
        val b = Kement.sinir(l); return e.eventTime - ciziBas > 250 && maxOf(b.width(), b.height()) * u * zoom > 16 * resources.displayMetrics.density }
    /** true: dokunuş araca gitmez. Yalnız kalem yazarken parmak panoyu kaydırır; kalem yakındayken değen avuç yok sayılır */
    private fun avucTouch(e: MotionEvent): Boolean {
        if (kalemVar(e)) { kalemGoruldu(e)
            if (e.actionMasked == MotionEvent.ACTION_DOWN && cizimModu && mode != ERASE && (e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER || e.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY) != 0)) { geciciMod = mode; mode = ERASE }
            return false }
        if (kalemKip != 1 || !cizimModu || padBox != null) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { parmakYok = e.eventTime - kalemAt < 600; px0 = e.x; py0 = e.y; kaydirma = false; return true }
        if (parmakYok) return true
        if (zoomTouch(e)) return true
        if (e.actionMasked == MotionEvent.ACTION_MOVE) { if (!kaydirma && hypot(e.x - px0, e.y - py0) > 8 * resources.displayMetrics.density) { kaydirma = true; px0 = e.x; py0 = e.y }
            if (kaydirma) { panX += e.x - px0; panY += e.y - py0; px0 = e.x; py0 = e.y; clampView(); invalidate() } }
        return true
    }

    /** Kalınlık: 0 ince · 1 orta · 2 kalın · 3 çok kalın */
    var size = 1
    private fun strokeW() = (if (mode == MARKER) FOSFOR else KALEM)[size.coerceIn(0, 3)]
    private fun strokeA() = if (mode == MARKER) 90 else 255

    // ---------------------------------------------------------------- dokunma

    private fun hit(x: Float, y: Float): BItem? {
        Bant.bul(board, x / u, y / u)?.let { return it }
        for (i in board.items.indices.reversed()) {
            val it = board.items[i]; if (it.type == Satir.TUR) continue
            val r = RectF(it.x * u, it.y * u, (it.x + it.w) * u, (it.y + it.h) * u)
            r.inset(-8f / zoom, -8f / zoom)
            if (!r.contains(x, y)) continue
            // el yazısı: seçiliyse kutunun her yeri, değilse yalnızca mürekkebin yakını
            if (it.type == "ink" && it !== selected && !Ink.hitsInk(it, x / u, y / u, 0.035f / zoom)) continue
            return it
        }
        return null
    }

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
            val s = selected ?: return false
            if (pendingSnap == null) pendingSnap = state()
            scaling = true
            return s.type.isNotEmpty()
        }

        override fun onScale(d: ScaleGestureDetector): Boolean {
            val s = selected ?: return false
            val f = d.scaleFactor
            val nw = (s.w * f).coerceIn(0.04f, maxW())
            val k = nw / s.w
            val cx = s.x + s.w / 2; val cy = s.y + s.h / 2
            s.w = nw
            s.h = (s.h * k).coerceIn(0.025f, 3f)
            s.x = cx - s.w / 2; s.y = cy - s.h / 2
            moved = true
            invalidate()
            return true
        }
    })

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val it = hit(e.x, e.y)
            if (it?.type == Bant.TUR && !moved) { bantAcKapat(it); return true }
            if (it == null && !moved && !oncekiSecili && onSatir?.invoke(e.x / u, e.y / u) == true) return true
            if ((it?.type == "note" || it?.type == "text") && it === selected && wasSelected && !moved) { onEditNote?.invoke(it); return true }
            return false
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val it = hit(e.x, e.y) ?: return false
            if (it.type == Bant.TUR) bantAcKapat(it) else if (it.type == "img") onOpenImage?.invoke(it) else if (it.type == "note" || it.type == "text") onEditNote?.invoke(it)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (moved || scaling) return
            hit(e.x, e.y)?.let { selected = it; invalidate(); onMenu?.invoke(it) }
        }
    })

    /** Kilitliyken yalnızca basılı tutmayı dinler (düzenlemeyi açar); kaydırma sayfaya kalır */
    var locked = false
    var onUnlock: (() -> Unit)? = null
    /** Başka uygulamadan (Lens) dönünce: pano ancak odak varken okunabilir */
    var onFocusBack: (() -> Unit)? = null
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && Yazi.pendingAt > 0L) post { onFocusBack?.invoke() }
    }
    private var lockX = 0f; private var lockY = 0f; private var lockDown = 0L; private var lastTap = 0L

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (locked) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { lockX = e.x; lockY = e.y; lockDown = e.eventTime }
                MotionEvent.ACTION_UP -> {
                    // çift dokunma: düzenleme açılır
                    val tap = e.eventTime - lockDown < 250 && Math.abs(e.x - lockX) < 30 && Math.abs(e.y - lockY) < 30
                    val q = floatArrayOf(e.x, e.y); invM.mapPoints(q); val bant = if (tap) Bant.bul(board, q[0] / u, q[1] / u) else null
                    if (bant != null) { lastTap = 0; bantAcKapat(bant) }
                    else if (tap) {
                        if (e.eventTime - lastTap < 320) { lastTap = 0; performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); onUnlock?.invoke() }
                        else lastTap = e.eventTime
                    }
                }
            }
            return true
        }
        parent?.requestDisallowInterceptTouchEvent(true)
        // köşedeki "Sığdır"
        if (e.actionMasked == MotionEvent.ACTION_DOWN && !chip.isEmpty && chip.contains(e.x, e.y)) { chipDown = true; return true }
        if (chipDown) { if (e.actionMasked == MotionEvent.ACTION_UP) { chipDown = false; resetView(); performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY) }
            if (e.actionMasked == MotionEvent.ACTION_CANCEL) chipDown = false; return true }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) touchDims = dims()
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) post { touchDims = null; invalidate() }
        if (avucTouch(e)) return true
        if (zoomTouch(e)) return true
        // olaylar pano koordinatına çevrilir (yakınlık ve kayma çıkarılır)
        val ev = MotionEvent.obtain(e); ev.transform(invM)
        try {
            if (padBox != null) {
                // yazma alanı açık: panoya dokunmak kutuyu oraya taşır
                if (ev.pointerCount == 1 && (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_MOVE)) onPadPlace?.invoke(ev.x / u, ev.y / u)
                return true
            }
            dispatchTool(ev)
        } finally { ev.recycle(); if (geciciMod >= 0 && (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)) { mode = geciciMod; geciciMod = -1 } }
        return true
    }

    private fun drawTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { ciziBas = e.eventTime; drawing = mutableListOf(maxOf(0f, e.x / u), maxOf(0f, e.y / u)) }
            MotionEvent.ACTION_MOVE -> {
                val d = drawing ?: return
                for (h in 0 until e.historySize) { d += maxOf(0f, e.getHistoricalX(h) / u); d += maxOf(0f, e.getHistoricalY(h) / u) }
                d += maxOf(0f, e.x / u); d += maxOf(0f, e.y / u)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (e.actionMasked == MotionEvent.ACTION_POINTER_UP && e.actionIndex != 0) return      // avuç kalktı, çizgi sürüyor
                val d = drawing ?: return
                drawing = null
                addStroke(Stroke(penColor, strokeW(), strokeA(), d.toFloatArray()), mode == PEN)
            }
            MotionEvent.ACTION_CANCEL -> { drawing = null; invalidate() }
        }
    }

    private fun shapeTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { shapeStart = e.x / u to e.y / u; drawing = null }
            MotionEvent.ACTION_MOVE -> {
                val (sx, sy) = shapeStart ?: return
                drawing = shapePoints(mode, sx, sy, e.x / u, e.y / u).toMutableList()
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val d = drawing
                shapeStart = null; drawing = null
                if (d != null && d.size >= 4) {
                    snapshot()
                    board.strokes += Stroke(penColor, strokeW(), strokeA(), d.toFloatArray())
                    onChange?.invoke()
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { shapeStart = null; drawing = null; invalidate() }
        }
    }

    private var eraseX = 0f; private var eraseY = 0f
    /** Silgi türü: true = normal silgi (yalnız değdiği kısmı siler), false = dokunduğu çizgiyi tümüyle siler */
    var eraseCut = Db.flag("eraseCut")
    /** Silgi boyu: 0 küçük, 1 orta, 2 büyük */
    var eraseSize = Db.flagInt("eraseSz").let { if (it == 0) 1 else it - 1 }
    private fun eraseR() = floatArrayOf(0.012f, 0.025f, 0.05f)[eraseSize.coerceIn(0, 2)] / zoom.coerceAtLeast(0.5f)
    private var eraseShow = false
    private val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private fun eraseTouch(e: MotionEvent) {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) pendingSnap = state()
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            val x = e.x / u; val y = e.y / u
            val r = eraseR()
            eraseShow = true
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { eraseX = x; eraseY = y }
            // parmak hızlı gidince iki olay arası boş kalmasın: aradaki yol da silinir
            val n = Math.ceil((hypot(x - eraseX, y - eraseY) / r).toDouble()).toInt().coerceIn(1, 60)
            var removed = false
            for (k in 1..n) {
                val px = eraseX + (x - eraseX) * k / n; val py = eraseY + (y - eraseY) * k / n
                if (eraseCut) {
                    var ch = false; val nl = ArrayList<Stroke>(board.strokes.size)
                    for (s in board.strokes) { val c = Sekil.cut(s, px, py, r); if (c == null) nl += s else { nl += c; ch = true } }
                    if (ch) { fresh.removeAll { f -> nl.none { it === f } }; board.strokes.clear(); board.strokes.addAll(nl); removed = true }
                    if (Ink.cut(board, px, py, r)) removed = true
                } else {
                    if (board.strokes.removeAll { s -> !s.fill && Sekil.near(s, px, py, r) }) removed = true
                    if (Ink.erase(board, px, py, r)) removed = true
                }
            }
            eraseX = x; eraseY = y
            // çizgiye değmeden boyaya dokunmak boyayı siler
            if (e.actionMasked == MotionEvent.ACTION_DOWN && !removed)
                board.strokes.lastOrNull { it.fill && it.box.contains(x, y) && Boards.inside(it, x, y) }?.let { f -> board.strokes.removeAll { it === f }; removed = true }
            invalidate()
        }
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { eraseShow = false; invalidate() }
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val snap = pendingSnap
            pendingSnap = null
            if (snap != null && snap != state()) {
                undoStack.addLast(snap); redoStack.clear(); onChange?.invoke()
            }
        }
    }

    /** Boşa dokunmak önce seçimi kaldırır, yazmayı açmaz */
    private var oncekiSecili = false
    private fun moveTouch(e: MotionEvent) {
        scaler.onTouchEvent(e)
        if (e.actionMasked != MotionEvent.ACTION_DOWN) gestures.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moved = false; scaling = false
                val prev = selected; oncekiSecili = prev != null
                // seçili öğenin sağ alt tutamacı: serbest boyutlandırma
                val hs = prev
                val d = resources.displayMetrics.density
                if (hs != null && hypot(e.x - (hs.x + hs.w) * u, e.y - (hs.y + hs.h) * u) < 26 * d / zoom) {
                    resizing = true; moved = false
                    lastX = e.x; lastY = e.y
                    pendingSnap = state()
                    return
                }
                resizing = false
                selected = hit(e.x, e.y)
                wasSelected = prev != null && prev === selected
                lastX = e.x; lastY = e.y
                pendingSnap = if (selected != null) state() else null
                gestures.onTouchEvent(e)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val s = selected ?: return
                if (resizing) {
                    val dx = (e.x - lastX) / u; val dy = (e.y - lastY) / u
                    if (s.type == "img" || s.type == "ink" || s.type == "text") {
                        val ratio = s.h / s.w
                        s.w = (s.w + dx).coerceIn(0.04f, maxW()); s.h = s.w * ratio
                    } else {
                        s.w = (s.w + dx).coerceIn(0.04f, maxW()); s.h = (s.h + dy).coerceIn(0.025f, maxOf(3f, dims().second))
                    }
                    lastX = e.x; lastY = e.y; moved = true
                    invalidate(); return
                }
                if (e.pointerCount > 1 || scaling) return
                val dx = e.x - lastX; val dy = e.y - lastY
                if (!moved && abs(dx) + abs(dy) < 6) return
                moved = true
                // panonun boyutuna göre sınır: sonsuzda sağa ve aşağı serbest (pano büyür), sola taşmaz
                val (bw, bh) = dims()
                val inf = board.size == 5
                s.x = (s.x + dx / u).coerceIn(if (inf) 0f else -s.w + 0.05f, if (inf) bw + 0.5f else bw - 0.05f)
                s.y = (s.y + dy / u).coerceIn(if (inf) 0f else -s.h + 0.05f, if (inf) bh + 0.5f else bh - 0.05f)
                lastX = e.x; lastY = e.y
                invalidate()
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // ikinci parmak kalkınca kalan parmaktan devam et
                val keep = if (e.actionIndex == 0) 1 else 0
                lastX = e.getX(keep); lastY = e.getY(keep)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val snap = pendingSnap
                pendingSnap = null
                if (snap != null && (moved || scaling)) {
                    undoStack.addLast(snap); redoStack.clear(); onChange?.invoke()
                }
                scaling = false; resizing = false
            }
        }
    }
}
