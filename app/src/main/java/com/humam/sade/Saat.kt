package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Saat seçme penceresi (yuvarlak kadranın yerine): saat ve dakika büyük yazıyla durur; ▲▼ ile değişir (basılı tutunca akar),
 * üstüne dokunup rakamla yazılır, dakika için 00 · 15 · 30 · 45 hazırdır.
 */
object Saat {
    const val STEP = 5
    /** Dakikayı 5'in katlarında gezdirir; 5'in katı değilse önce en yakın kata gider */
    fun minStep(m: Int, up: Boolean): Int = (if (up) (m / STEP + 1) * STEP else (m + STEP - 1) / STEP * STEP - STEP).let { ((it % 60) + 60) % 60 }

    fun sure(a: Int, b: Int): String {
        val d = ((b - a) % 1440 + 1440) % 1440
        if (d == 0) return "Başlangıç ve bitiş aynı olamaz"
        return listOfNotNull(if (d >= 60) "${d / 60} saat" else null, if (d % 60 > 0) "${d % 60} dk" else null).joinToString(" ") + if (b < a) " · ertesi güne geçer" else ""
    }

    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    /** Büyük saat düzenleyici; değer değişince onChange */
    class Secici(private val a: Activity, var v: Int, private val onChange: (Int) -> Unit) {
        private var silent = false
        private val hour: EditText = digit("Saat", 23) { h -> set(h * 60 + v % 60, false) }
        private val minute: EditText = digit("Dakika", 59) { m -> set(v / 60 * 60 + m, false) }
        private val quick: List<Pair<TextView, Int>> = listOf(0, 15, 30, 45).map { q ->
            a.label(":%02d".format(q), 16f).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(11), 0, a.dp(11)); setOnClickListener { a.buzz(); drop(); set(v / 60 * 60 + q) } } to q
        }
        val view: View = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; isFocusableInTouchMode = true   // açılışta klavye çıkmasın
            addView(LinearLayout(a).apply {
                gravity = Gravity.CENTER
                addView(column(hour, "Saat") { up -> set(((v / 60 + if (up) 1 else 23) % 24) * 60 + v % 60) })
                addView(a.label(":", 44f).apply { setPadding(a.dp(6), 0, a.dp(6), a.dp(6)) })
                addView(column(minute, "Dakika") { up -> set(v / 60 * 60 + minStep(v % 60, up)) })
            }, LinearLayout.LayoutParams(-1, WRAP))
            addView(LinearLayout(a).apply { quick.forEachIndexed { i, (t, _) -> addView(t, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i > 0) leftMargin = a.dp(8) }) } },
                LinearLayout.LayoutParams(-1, WRAP).apply { topMargin = a.dp(12) })
        }
        init { set(v) }

        fun set(n: Int, write: Boolean = true) {
            v = ((n % 1440) + 1440) % 1440
            if (write) { silent = true; hour.setText("%02d".format(v / 60)); minute.setText("%02d".format(v % 60)); silent = false }
            quick.forEach { (t, q) -> val on = v % 60 == q
                t.setTextColor(if (on) Look.bg else Look.fg); t.background = if (on) KartPage.round(a, 14, Look.accent) else KartPage.round(a, 14, 0, Look.dim) }
            onChange(v)
        }
        /** Yazma bitti: imleç ve klavye gider, tek haneli yazılan tamamlanır */
        fun drop() { if (hour.hasFocus() || minute.hasFocus()) { view.requestFocus()
            (a.getSystemService(Activity.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(view.windowToken, 0) } }

        private fun digit(d: String, max: Int, on: (Int) -> Unit): EditText = EditText(a).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; filters = arrayOf(InputFilter.LengthFilter(2)); setSelectAllOnFocus(true)
            textSize = 48f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD); setTextColor(Look.accent); gravity = Gravity.CENTER
            background = null; setPadding(0, 0, 0, 0); minWidth = a.dp(88); contentDescription = Dil.c(d)
            imeOptions = if (max == 23) EditorInfo.IME_ACTION_NEXT else EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, act, _ -> if (act == EditorInfo.IME_ACTION_DONE) { drop(); true } else false }
            setOnFocusChangeListener { _, f -> if (!f) set(v) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (silent) return
                    val n = s.toString().toIntOrNull() ?: return
                    on(n.coerceAtMost(max))
                    if (max == 23 && (s!!.length == 2 || n > 2)) minute.requestFocus()   // saat bitti: dakikaya geç
                }
            })
        }

        private fun column(num: View, ad: String, step: (Boolean) -> Unit) = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(arrow("▲", "$ad artır") { step(true) }); addView(num, LinearLayout.LayoutParams(a.dp(96), WRAP)); addView(arrow("▼", "$ad azalt") { step(false) })
        }

        private fun arrow(t: String, d: String, step: () -> Unit): TextView = a.label(t, 20f, Look.gray).apply {
            gravity = Gravity.CENTER; contentDescription = Dil.c(d); minWidth = a.dp(96); minHeight = a.dp(48)
            setOnClickListener { a.buzz(); drop(); step() }
            // basılı tutunca akar
            val run = object : Runnable { override fun run() { if (!isPressed || !isAttachedToWindow) return; step(); postDelayed(this, 110) } }
            setOnLongClickListener { a.buzz(); drop(); run.run(); true }
            setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) removeCallbacks(run); false }
        }
    }
}

/** Tek saat seç (gece yarısından dakika) */
fun Activity.saatSec(title: String, initial: Int, onPick: (Int) -> Unit) {
    val s = Saat.Secici(this, initial) {}
    val box = LinearLayout(this).apply { setPadding(dp(24), dp(10), dp(24), dp(4)); addView(s.view, LinearLayout.LayoutParams(-1, -2)) }
    Pencere(this).setTitle(title).setView(box).setNegativeButton("Vazgeç", null).setPositiveButton("Tamam") { _, _ -> onPick(s.v) }.show()
}

/** Başlangıç ve bitiş aynı pencerede: üstte ikisi durur, dokunulan altta düzenlenir */
fun Activity.saatAralik(title: String, adA: String, a0: Int, adB: String, b0: Int, second: Boolean = false, onPick: (Int, Int) -> Unit) {
    val t = intArrayOf(a0, b0); var sel = if (second) 1 else 0
    val info = label("", 14f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) }
    var dlg: AlertDialog? = null
    lateinit var paint: () -> Unit
    val s = Saat.Secici(this, t[sel]) { v -> t[sel] = v; if (dlg != null) paint() }
    val tabs = listOf(adA, adB).mapIndexed { i, ad -> LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(9), 0, dp(9))
        addView(label(ad, 13f, Look.gray).apply { gravity = Gravity.CENTER }); addView(label("", 21f).apply { gravity = Gravity.CENTER; typeface = Typeface.create(Look.font, Typeface.BOLD) })
        setOnClickListener { buzz(); s.drop(); sel = i; s.set(t[i]) }
    } }
    paint = {
        tabs.forEachIndexed { i, b -> (b.getChildAt(1) as TextView).apply { text = Smart.hh(t[i]); setTextColor(if (i == sel) Look.accent else Look.fg) }
            b.background = KartPage.round(this, 16, 0, if (i == sel) Look.accent else Look.dim) }
        info.text = Saat.sure(t[0], t[1]); info.setTextColor(if (t[0] == t[1]) Look.amber else Look.gray)
        dlg?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = t[0] != t[1]
    }
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(10), dp(24), dp(4))
        addView(LinearLayout(context).apply { tabs.forEachIndexed { i, b -> addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(10) }) } }, LinearLayout.LayoutParams(-1, -2))
        addView(s.view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }); addView(info, LinearLayout.LayoutParams(-1, -2))
    }
    dlg = Pencere(this).setTitle(title).setView(box).setNegativeButton("Vazgeç", null).setPositiveButton("Tamam") { _, _ -> onPick(t[0], t[1]) }.show()
    paint()
}
