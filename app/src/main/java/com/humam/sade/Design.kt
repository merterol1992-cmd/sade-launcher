package com.humam.sade

import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView

/**
 * Özel tasarım: ekrandaki bütün kartlar (arka planı yuvarlak köşeli şekil olan her kutu) boyanabilir.
 * Tasarım açıkken dokunuşlar uygulamaya gitmez: dokunulan noktanın altındaki en küçük kartın rengi
 * sıradaki renge geçer. Kaydırmalar (sayfa, liste) çalışır; tıklama ve uzun basma çalışmaz.
 * Renkler kartın içindeki ilk yazıya göre saklanır, her çizimde yeniden uygulanır, yedeğe girer.
 */
object Design {
    private const val TAG_ORIG = 0x5ade0001
    private const val TAG_KEY = 0x5ade0002

    val on: Boolean get() = Look.paintMode

    private fun firstText(v: View): String? {
        if (v is TextView) return v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.lineSequence()?.first()?.take(30)
        if (v is ViewGroup) for (i in 0 until v.childCount) firstText(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun isCard(v: View): Boolean {
        if (v is PCard) return true
        val bg = v.background ?: return false
        if (bg !is GradientDrawable) return false
        // küçük hap düğmeleri değil, kart boyutunda kutular
        return v.width >= v.resources.displayMetrics.density * 120 && v.height >= v.resources.displayMetrics.density * 40
    }

    private fun key(v: View): String = "dc_" + (firstText(v) ?: "x${v.width / 50}_${v.height / 50}")

    private fun radiusOf(v: View): Int {
        val o = (v.getTag(TAG_ORIG) as? Drawable) ?: v.background
        val r = (o as? GradientDrawable)?.let { runCatching { it.cornerRadius }.getOrDefault(0f) } ?: 0f
        return (r / v.resources.displayMetrics.density).toInt()
    }

    /** Kayıtlı renkleri ekrandaki kartlara uygular (her çizimden sonra) */
    fun apply(root: View) {
        if (!Look.colored || !Db.flag("dcAny")) return
        walk(root) { v ->
            if (v is PCard || !isCard(v)) return@walk
            val k = key(v)
            val idx = Db.flagInt(k)
            if (idx > 0) {
                if (v.getTag(TAG_ORIG) == null) v.setTag(TAG_ORIG, v.background)
                if (v.getTag(TAG_KEY) != "$k/$idx") {
                    v.background = v.context.tintBg(Look.SWATCH[(idx - 1).coerceIn(0, Look.SWATCH.size - 1)].second, radiusOf(v), force = true)
                    v.setTag(TAG_KEY, "$k/$idx")
                }
            } else (v.getTag(TAG_ORIG) as? Drawable)?.let { v.background = it; v.setTag(TAG_ORIG, null); v.setTag(TAG_KEY, null) }
        }
    }

    private fun walk(v: View, f: (View) -> Unit) {
        f(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), f)
    }

    /** Noktanın altındaki en içteki kart */
    private fun cardAt(root: View, x: Float, y: Float): View? {
        var best: View? = null
        val r = Rect()
        walk(root) { v ->
            if (!v.isShown || !isCard(v)) return@walk
            v.getGlobalVisibleRect(r)
            if (r.contains(x.toInt(), y.toInt())) best = v   // ağaçta sonra gelen = daha içte
        }
        return best
    }

    fun tap(root: View, x: Float, y: Float): Boolean {
        val v = cardAt(root, x, y) ?: return false
        if (v is PCard) { v.paintTap(); return true }
        val k = key(v)
        Db.setFlagInt(k, (Db.flagInt(k) + 1) % (Look.SWATCH.size + 1)); Db.setFlag("dcAny", true)
        v.setTag(TAG_KEY, null)
        apply(v)
        return true
    }

    // ---------------------------------------------------------------- dokunma süzgeci

    private var down: MotionEvent? = null
    private var passing = false

    /**
     * Activity.dispatchTouchEvent'ten çağrılır. true: dokunuş tüketildi.
     * Basılı tutma ve tıklama uygulamaya hiç gitmez; parmak kayarsa olay kaydırma için iletilir.
     */
    fun filter(root: View, ev: MotionEvent, pass: (MotionEvent) -> Boolean): Boolean {
        val slop = ViewConfiguration.get(root.context).scaledTouchSlop
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { down?.recycle(); down = MotionEvent.obtain(ev); passing = false; return true }
            MotionEvent.ACTION_MOVE -> {
                val d = down
                if (!passing && d != null && (Math.abs(ev.x - d.x) > slop || Math.abs(ev.y - d.y) > slop)) {
                    passing = true; pass(d)
                }
                if (passing) pass(ev)
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (passing) { pass(ev) } else { root.context.buzz(); tap(root, ev.rawX, ev.rawY) }
                passing = false; down?.recycle(); down = null
                return true
            }
            MotionEvent.ACTION_CANCEL -> { if (passing) pass(ev); passing = false; return true }
        }
        if (passing) pass(ev)
        return true
    }
}
