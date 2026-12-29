package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs

/** Yana kaydırılan sakin sayfalar: her birinde tek şey durur, altta kaçıncıda olduğunu gösteren noktalar. [dokun]: boş yere ya da yazıya dokununca; [uzun]: basılı tutunca */
@SuppressLint("ViewConstructor")
class Yana(private val a: Activity, private val n: Int, ilk: Int, private val uzun: () -> Unit, private val dokun: () -> Unit, private val yaz: (Int, LinearLayout) -> Unit) : LinearLayout(a) {
    var sira = ilk; private set
    private val yer = FrameLayout(a); private val nokta = LinearLayout(a).apply { gravity = Gravity.CENTER }
    private val slop = ViewConfiguration.get(a).scaledTouchSlop; private var x0 = 0f; private var y0 = 0f; private var tut = false
    init { orientation = VERTICAL; addView(yer, LayoutParams(-1, 0, 1f)); addView(nokta, LayoutParams(-1, a.dp(48))); kur() }

    private fun kur() { yer.removeAllViews()
        val k = LinearLayout(a).apply { orientation = VERTICAL; gravity = Gravity.CENTER; setPadding(0, a.dp(8), 0, a.dp(8)); isLongClickable = true; setOnLongClickListener { uzun(); true }; setOnClickListener { dokun() } }; yaz(sira, k)
        yer.addView(ScrollView(a).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(k) }, FrameLayout.LayoutParams(-1, -1)); noktalar() }
    private fun noktalar() { nokta.removeAllViews(); nokta.contentDescription = Dil.c("${sira + 1} / $n")
        for (i in 0 until n) nokta.addView(FrameLayout(a).apply { addView(View(a).apply { background = KartPage.round(a, 4, if (i == sira) Hz.ALTIN else Hz.CIZGI) }, FrameLayout.LayoutParams(a.dp(if (i == sira) 18 else 7), a.dp(7), Gravity.CENTER)); setOnClickListener { git(i) } }, LayoutParams(a.dp(34), -1)) }
    fun git(i: Int) { if (i == sira || i !in 0 until n) { yer.animate().translationX(0f).alpha(1f).setDuration(200).start(); return }
        val yon = if (i > sira) 1 else -1; sira = i; a.buzz(); yer.animate().cancel()
        yer.animate().translationX(-yon * width * .3f).alpha(0f).setDuration(160).withEndAction { kur(); yer.translationX = yon * width * .3f; yer.animate().translationX(0f).alpha(1f).setDuration(320).start() }.start() }
    /** Aynı sayfanın içi değişti */
    fun yenile() { yer.animate().cancel(); yer.animate().alpha(0f).setDuration(150).withEndAction { kur(); yer.animate().alpha(1f).setDuration(300).start() }.start() }

    private fun yanaMi(e: MotionEvent) = abs(e.x - x0) > slop && abs(e.x - x0) > 1.4f * abs(e.y - y0)
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; tut = false }; MotionEvent.ACTION_MOVE -> if (yanaMi(e)) { tut = true; return true } }; return false }
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { val dx = e.x - x0
        when (e.actionMasked) { MotionEvent.ACTION_MOVE -> { if (!tut && yanaMi(e)) tut = true; if (tut) { val uc = (dx > 0 && sira == 0) || (dx < 0 && sira == n - 1); yer.translationX = dx * if (uc) .2f else .7f; yer.alpha = 1f - (abs(dx) / width.coerceAtLeast(1)).coerceAtMost(.7f) } }
            MotionEvent.ACTION_UP -> { if (tut && abs(dx) > a.dp(48)) git(sira + if (dx < 0) 1 else -1) else git(sira); tut = false }
            MotionEvent.ACTION_CANCEL -> { tut = false; git(sira) } }
        return true }
}
