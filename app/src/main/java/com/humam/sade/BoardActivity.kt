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
 * Pano düzenleyici: resim ve notları sürükle, iki parmakla büyüt/küçült,
 * kalem / fosforlu kalem ile üstüne çiz, silgi, geri al / ileri al.
 */
class BoardActivity : BaseActivity() {

    private lateinit var board: Board
    private lateinit var canvasView: BoardView
    private val toolBtns = HashMap<Int, TextView>()
    private lateinit var colorBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Boards.load(this)
        val b = Boards.byId(intent.getLongExtra("id", -1))
        if (b == null) { finish(); return }
        board = b

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // başlık
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(6), dp(8), 0)
        }
        head.addView(label("←", 24f).apply {
            setPadding(dp(4), dp(8), dp(16), dp(8))
            setOnClickListener { finish() }
        })
        head.addView(label(board.name, 20f).apply {
            maxLines = 1
            setOnClickListener {
                ask("Pano adı", board.name) { n -> if (n.isNotEmpty()) { board.name = n; text = n; Boards.save() } }
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(label("+ Resim", 15f, Look.gray).apply {
            setPadding(dp(10), dp(10), dp(8), dp(10))
            setOnClickListener { try { startActivityForResult(Pano.pickIntent(), Pano.PICK) } catch (_: Exception) { toast("Galeri açılamadı") } }
        })
        head.addView(label("+ Not", 15f, Look.gray).apply {
            setPadding(dp(10), dp(10), dp(8), dp(10))
            setOnClickListener { editNote(null) }
        })
        root.addView(head)

        // araçlar
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(12), dp(6))
        }
        fun tool(id: Int, t: String) {
            val v = label(t, 15f).apply {
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener { setMode(id) }
            }
            toolBtns[id] = v
            tools.addView(v)
        }
        tool(BoardView.MOVE, "Taşı")
        tool(BoardView.PEN, "Kalem")
        tool(BoardView.MARKER, "Fosforlu")
        tool(BoardView.ERASE, "Silgi")
        colorBtn = label("●", 20f).apply {
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener {
                choose("Kalem rengi", Boards.PEN_NAMES.toList()) { canvasView.penColor = it; paintTools() }
            }
        }
        tools.addView(colorBtn)
        tools.addView(label("↶", 22f).apply {
            setPadding(dp(14), dp(4), dp(10), dp(4))
            setOnClickListener { canvasView.undo() }
        })
        tools.addView(label("↷", 22f).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { canvasView.redo() }
        })
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tools) })

        canvasView = BoardView(this, board).apply {
            onChange = { Boards.save() }
            onEditNote = { editNote(it) }
            onOpenImage = { startActivity(Intent(this@BoardActivity, ImageActivity::class.java).putExtra("file", it.file)) }
            onMenu = { itemMenu(it) }
        }
        root.addView(canvasView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            setMargins(dp(10), 0, dp(10), dp(10))
        })
        root.addView(label("Taşı: sürükle · iki parmakla büyüt · resme çift dokun: tam ekran · uzun bas: seçenekler", 11.5f, Look.dim).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), dp(8))
        })
        setContentView(root)
        setMode(BoardView.MOVE)
    }

    private fun setMode(m: Int) {
        canvasView.mode = m
        paintTools()
    }

    private fun paintTools() {
        for ((id, v) in toolBtns) {
            val on = id == canvasView.mode
            v.setTextColor(if (on) Look.bg else Look.fg)
            v.background = if (on) android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(16).toFloat(); setColor(Look.fg)
            } else null
        }
        colorBtn.setTextColor(Boards.penColor(canvasView.penColor))
    }

    private fun editNote(item: BItem?) {
        val et = EditText(this).apply {
            setText(item?.text ?: "")
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        android.app.AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle(if (item == null) "Yeni not" else "Not")
            .setView(et)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Kaydet") { _, _ ->
                val t = et.text.toString().trim()
                if (t.isEmpty()) return@setPositiveButton
                canvasView.snapshot()
                if (item == null) {
                    val y = canvasView.visibleCenterY() - 0.15f
                    board.items += BItem(Goals.newId(), "note", 0.25f, y.coerceAtLeast(0.02f), 0.5f, 0.3f, t, 0)
                } else item.text = t
                Boards.save(); canvasView.invalidate()
            }
            .show()
    }

    private fun itemMenu(it: BItem) {
        val opts = mutableListOf("Öne getir", "Arkaya gönder")
        if (it.type == "note") { opts += "Düzenle"; opts += "Renk" }
        if (it.type == "img") opts += "Tam ekran aç"
        opts += "Kopyala"
        opts += "Sil"
        choose(if (it.type == "img") "Resim" else "Not", opts) { w ->
            canvasView.snapshot()
            when (opts[w]) {
                "Öne getir" -> { board.items.remove(it); board.items += it }
                "Arkaya gönder" -> { board.items.remove(it); board.items.add(0, it) }
                "Düzenle" -> editNote(it)
                "Renk" -> choose("Not rengi", Boards.NOTE_NAMES.toList()) { c -> it.color = c; Boards.save(); canvasView.invalidate() }
                "Tam ekran aç" -> startActivity(Intent(this, ImageActivity::class.java).putExtra("file", it.file))
                "Kopyala" -> board.items += BItem(Goals.newId(), it.type, it.x + 0.04f, it.y + 0.04f, it.w, it.h, it.text, it.color, it.file)
                "Sil" -> { board.items.remove(it); canvasView.selected = null }
            }
            Boards.save(); canvasView.invalidate()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != Pano.PICK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        Thread {
            val ok = Pano.addImage(applicationContext, uri)
            runOnUiThread {
                if (!ok) { toast("Resim eklenemedi"); return@runOnUiThread }
                // Pano.addImage dosyayı kaydeder ve eski listeye ekler; panoya taşı
                val p = Pano.items.removeAt(0); Pano.save()
                val r = Boards.imageRatio(this, p.file)
                canvasView.snapshot()
                val w = 0.7f
                val y = (canvasView.visibleCenterY() - w * r / 2).coerceAtLeast(0.02f)
                board.items += BItem(Goals.newId(), "img", 0.15f, y, w, w * r, "", 0, p.file)
                Boards.save(); canvasView.invalidate()
            }
        }.start()
    }

    override fun onPause() {
        Boards.save()
        super.onPause()
    }
}

/** Panonun çizildiği ve dokunulduğu yüzey. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class BoardView(ctx: Context, private val board: Board) : View(ctx) {

    companion object {
        const val MOVE = 0; const val PEN = 1; const val MARKER = 2; const val ERASE = 3
    }

    var mode = MOVE
    var penColor = 0
    var selected: BItem? = null
    var onChange: (() -> Unit)? = null
    var onEditNote: ((BItem) -> Unit)? = null
    var onOpenImage: ((BItem) -> Unit)? = null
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
    private val bgPaint = Paint().apply { color = Look.card }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.cardStroke }
    private val livePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    init {
        clipToOutline = true
        background = (ctx as android.app.Activity).cardBg(16)
    }

    fun visibleCenterY(): Float = (height / 2f) / u

    // ---------------------------------------------------------------- geri al / ileri al

    private fun state(): String = board.toJson().toString()

    private fun restore(json: String) {
        val b = Board.from(JSONObject(json))
        board.items.clear(); board.items.addAll(b.items)
        board.strokes.clear(); board.strokes.addAll(b.strokes)
        selected = null
        onChange?.invoke(); invalidate()
    }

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

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        // ince nokta ızgarası
        val step = u / 20f
        var y = step
        while (y < height) {
            var x = step
            while (x < width) { c.drawCircle(x, y, 1.2f, dotPaint); x += step }
            y += step
        }
        Boards.draw(context, c, board, width, if (mode == MOVE) selected else null)
        drawing?.let { pts ->
            if (pts.size >= 2) Boards.drawStroke(c, Stroke(penColor, strokeW(), strokeA(), pts.toFloatArray()), u, livePaint)
        }
    }

    private fun strokeW() = if (mode == MARKER) 0.035f else 0.008f
    private fun strokeA() = if (mode == MARKER) 90 else 255

    // ---------------------------------------------------------------- dokunma

    private fun hit(x: Float, y: Float): BItem? {
        for (i in board.items.indices.reversed()) {
            val it = board.items[i]
            val r = RectF(it.x * u, it.y * u, (it.x + it.w) * u, (it.y + it.h) * u)
            r.inset(-8f, -8f)
            if (r.contains(x, y)) return it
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
            val nw = (s.w * f).coerceIn(0.1f, 1.6f)
            val k = nw / s.w
            val cx = s.x + s.w / 2; val cy = s.y + s.h / 2
            s.w = nw
            s.h = (s.h * k).coerceIn(0.06f, 3f)
            s.x = cx - s.w / 2; s.y = cy - s.h / 2
            moved = true
            invalidate()
            return true
        }
    })

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val it = hit(e.x, e.y)
            if (it?.type == "note" && it === selected && wasSelected && !moved) { onEditNote?.invoke(it); return true }
            return false
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val it = hit(e.x, e.y) ?: return false
            if (it.type == "img") onOpenImage?.invoke(it) else onEditNote?.invoke(it)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (moved || scaling) return
            hit(e.x, e.y)?.let { selected = it; invalidate(); onMenu?.invoke(it) }
        }
    })

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        when (mode) {
            PEN, MARKER -> drawTouch(e)
            ERASE -> eraseTouch(e)
            else -> moveTouch(e)
        }
        return true
    }

    private fun drawTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> drawing = mutableListOf(e.x / u, e.y / u)
            MotionEvent.ACTION_MOVE -> {
                val d = drawing ?: return
                for (h in 0 until e.historySize) { d += e.getHistoricalX(h) / u; d += e.getHistoricalY(h) / u }
                d += e.x / u; d += e.y / u
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val d = drawing ?: return
                snapshot()
                board.strokes += Stroke(penColor, strokeW(), strokeA(), d.toFloatArray())
                drawing = null
                onChange?.invoke(); invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { drawing = null; invalidate() }
        }
    }

    private fun eraseTouch(e: MotionEvent) {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) pendingSnap = state()
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            val x = e.x / u; val y = e.y / u
            val r = 0.03f
            val removed = board.strokes.removeAll { s ->
                var hitIt = false
                var i = 0
                while (i + 1 < s.pts.size) {
                    if (hypot(s.pts[i] - x, s.pts[i + 1] - y) < r + s.width / 2) { hitIt = true; break }
                    i += 2
                }
                hitIt
            }
            if (removed) { invalidate() }
        }
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val snap = pendingSnap
            pendingSnap = null
            if (snap != null && snap != state()) {
                undoStack.addLast(snap); redoStack.clear(); onChange?.invoke()
            }
        }
    }

    private fun moveTouch(e: MotionEvent) {
        scaler.onTouchEvent(e)
        if (e.actionMasked != MotionEvent.ACTION_DOWN) gestures.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moved = false; scaling = false
                val prev = selected
                selected = hit(e.x, e.y)
                wasSelected = prev != null && prev === selected
                lastX = e.x; lastY = e.y
                pendingSnap = if (selected != null) state() else null
                gestures.onTouchEvent(e)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val s = selected ?: return
                if (e.pointerCount > 1 || scaling) return
                val dx = e.x - lastX; val dy = e.y - lastY
                if (!moved && abs(dx) + abs(dy) < 6) return
                moved = true
                s.x = (s.x + dx / u).coerceIn(-s.w + 0.05f, 0.95f)
                s.y = (s.y + dy / u).coerceIn(-s.h + 0.05f, height / u - 0.05f)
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
                scaling = false
            }
        }
    }
}
