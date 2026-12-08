package com.humam.sade

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs

/**
 * Sağa-sola kaydırılan sayfalar (dikey kaydırma yerine). Her sayfa ekran genişliğindedir;
 * yatay sürükleme sayfayı çevirir, dikey hareketler sayfanın içine bırakılır. Altta noktalar.
 */
class HPager(ctx: Context) : FrameLayout(ctx) {
    private val strip = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    private val dots = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER }
    private val pages = ArrayList<View>()
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    var page = 0; private set
    var onPage: ((Int) -> Unit)? = null

    init {
        addView(strip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(dots, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM).apply { bottomMargin = ctx.dp(18) })
    }

    fun add(v: View) {
        pages += v
        val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        strip.addView(v, LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.MATCH_PARENT))
        // şerit ekrandan geniş olmalı; yoksa FrameLayout onu ekran genişliğine sıkıştırır ve ikinci sayfa boş kalır
        strip.layoutParams = strip.layoutParams.apply { width = w * pages.size }
        paintDots()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        post {
            for (p in pages) p.layoutParams = (p.layoutParams as LinearLayout.LayoutParams).apply { width = w }
            strip.layoutParams = strip.layoutParams.apply { width = w * pages.size }
            strip.translationX = -page * w.toFloat()
        }
    }

    private fun paintDots() {
        dots.removeAllViews()
        if (pages.size < 2) return
        pages.indices.forEach { i ->
            dots.addView(View(context).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(if (i == page) Look.fg else Look.dim)
                }
                setOnClickListener { go(i) }
            }, LinearLayout.LayoutParams(context.dp(8), context.dp(8)).apply { leftMargin = context.dp(5); rightMargin = context.dp(5) })
        }
    }

    fun go(p: Int) {
        page = p.coerceIn(0, pages.size - 1)
        strip.animate().translationX(-page * width.toFloat()).setDuration(220).start()
        paintDots(); onPage?.invoke(page)
    }

    private var downX = 0f; private var downY = 0f; private var dragging = false

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX; val dy = e.y - downY
                if (!dragging && abs(dx) > slop * 1.5f && abs(dx) > abs(dy) * 1.3f) dragging = true
            }
        }
        return dragging
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; return true }
            MotionEvent.ACTION_MOVE -> {
                var t = -page * w + (e.x - downX)
                t = t.coerceIn(-(pages.size - 1) * w - w * 0.15f, w * 0.15f)
                strip.translationX = t
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = e.x - downX
                dragging = false
                go(when { dx < -w * 0.18f -> page + 1; dx > w * 0.18f -> page - 1; else -> page })
            }
        }
        return true
    }
}
