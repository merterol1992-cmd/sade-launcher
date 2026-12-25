package com.humam.sade

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Uygulamanın kendi penceresi. AlertDialog'un davranışı aynı; görünüşü telefonun temasından (Material You'nun
 * duvar kâğıdından ürettiği kahverengi, pembe) değil, uygulamanın renklerinden ve yazı tipinden gelir.
 * Başlıkta ilk satır kalın, varsa sonraki satırlar küçük açıklamadır.
 */
class Pencere(private val c: Context) : AlertDialog.Builder(c, Look.dialogTheme) {

    override fun setTitle(t: CharSequence?): AlertDialog.Builder {
        val s = t?.toString().orEmpty().trim()
        if (s.isEmpty()) return this
        return setCustomTitle(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; setPadding(c.dp(24), c.dp(22), c.dp(24), c.dp(6))
            addView(c.label(s.substringBefore('\n'), 19f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
            s.substringAfter('\n', "").trim().takeIf { it.isNotEmpty() }?.let { addView(c.label(it, 14f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, c.dp(6), 0, 0) }) }
        })
    }

    // metinler seçili dilde
    override fun setMessage(t: CharSequence?): AlertDialog.Builder = super.setMessage(Dil.c(t))
    override fun setPositiveButton(t: CharSequence?, l: android.content.DialogInterface.OnClickListener?): AlertDialog.Builder = super.setPositiveButton(Dil.c(t), l)
    override fun setNegativeButton(t: CharSequence?, l: android.content.DialogInterface.OnClickListener?): AlertDialog.Builder = super.setNegativeButton(Dil.c(t), l)
    override fun setNeutralButton(t: CharSequence?, l: android.content.DialogInterface.OnClickListener?): AlertDialog.Builder = super.setNeutralButton(Dil.c(t), l)
    private fun cev(l: Array<out CharSequence>?): Array<CharSequence>? = l?.map { Dil.c(it)!! }?.toTypedArray()
    override fun setItems(l: Array<out CharSequence>?, f: android.content.DialogInterface.OnClickListener?): AlertDialog.Builder = super.setItems(cev(l), f)
    override fun setMultiChoiceItems(l: Array<out CharSequence>?, s: BooleanArray?, f: android.content.DialogInterface.OnMultiChoiceClickListener?): AlertDialog.Builder = super.setMultiChoiceItems(cev(l), s, f)
    override fun setSingleChoiceItems(l: Array<out CharSequence>?, i: Int, f: android.content.DialogInterface.OnClickListener?): AlertDialog.Builder = super.setSingleChoiceItems(cev(l), i, f)

    override fun create(): AlertDialog {
        val d = super.create()
        d.window?.let { w ->
            w.setBackgroundDrawable(KartPage.round(c, 24, Look.pane, Look.cardStroke))
            w.setDimAmount(0.55f)
            w.decorView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    runCatching {
                        paint(d)
                        val m = c.resources.displayMetrics
                        w.setLayout(minOf(m.widthPixels - c.dp(40), c.dp(480)), ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                }
                override fun onViewDetachedFromWindow(v: View) {}
            })
        }
        return d
    }

    private fun paint(d: AlertDialog) {
        d.findViewById<TextView>(android.R.id.message)?.apply {
            typeface = Look.font; textSize = 15.5f * Look.scale; setTextColor(Look.fg); setLineSpacing(0f, 1.25f)
        }
        fun btn(which: Int, color: Int, bold: Boolean) = d.getButton(which)?.apply {
            isAllCaps = false; letterSpacing = 0f; textSize = 16f * Look.scale
            typeface = if (bold) Typeface.create(Look.font, Typeface.BOLD) else Look.font
            // beklemeli onayda düğme kapalıyken soluk
            setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(Look.dim, color)))
        }
        btn(AlertDialog.BUTTON_POSITIVE, Look.accent, true)
        btn(AlertDialog.BUTTON_NEGATIVE, Look.gray, false)
        btn(AlertDialog.BUTTON_NEUTRAL, Look.gray, false)
    }
}

/** Bütün sayfaların başlığı: tek boy, tek kalınlık */
fun Context.pageTitle(t: String): TextView = label(t, 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
