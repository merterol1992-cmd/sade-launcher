package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.graphics.drawable.GradientDrawable
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Sürükleyerek sıralama: basılı tut, yukarı/aşağı kaydır, bırakınca oraya oturur.
 * Bölümler (Görevler, Ahiret Yolum), favori uygulamalar ve sayfalar için ortak.
 */
object Sirala {

    /** Kayıtlı sıra: bilinmeyenler atılır, yeni eklenenler varsayılan yerlerinde araya girer */
    fun order(key: String, defaults: List<String>): List<String> {
        val saved = Db.flagStr(key).split('|').filter { it.isNotEmpty() && it in defaults }.distinct()
        if (saved.isEmpty()) return defaults
        val out = saved.toMutableList()
        for ((i, d) in defaults.withIndex()) if (d !in out) {
            // varsayılan sırada kendisinden önce gelen en yakın öğenin ardına
            val prev = defaults.subList(0, i).lastOrNull { it in out }
            out.add(if (prev == null) 0 else out.indexOf(prev) + 1, d)
        }
        return out
    }

    fun save(key: String, ids: List<String>) = Db.setFlagStr(key, ids.joinToString("|"))

    /**
     * Sıralama penceresi. items: (kimlik, görünen ad). lifted: basılı tutulan öğe (vurgulanır).
     * Her satıra basılı tutup sürükle; "Tamam" ile kaydedilir.
     */
    fun sheet(a: Activity, title: String, items: List<Pair<String, String>>, lifted: String? = null, onDone: (List<String>) -> Unit) {
        if (items.size < 2) { a.toast("Sıralanacak başka bölüm yok"); return }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(16), a.dp(4), a.dp(16), a.dp(8)) }
        col.addView(a.label("Basılı tut, yukarı ya da aşağı kaydır; bırakınca oraya oturur.", 13f, Look.gray).apply { setPadding(a.dp(4), 0, 0, a.dp(10)) })
        val rows = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        col.addView(rows)
        var dragging: View? = null

        fun rowBg(hot: Boolean) = GradientDrawable().apply {
            cornerRadius = a.dp(14).toFloat(); setColor(Look.card)
            setStroke(a.dp(if (hot) 2 else 1), if (hot) Look.accent else Look.dim)
        }

        for ((id, name) in items) {
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(a.dp(16), a.dp(14), a.dp(14), a.dp(14)); tag = id
                background = rowBg(id == lifted)
                addView(a.label(name, 16f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(a.label("≡", 22f, Look.gray))
                setOnLongClickListener { v ->
                    a.buzz()
                    dragging = v
                    v.startDragAndDrop(ClipData.newPlainText("s", id), View.DragShadowBuilder(v), v, 0)
                    v.alpha = 0.25f
                    true
                }
                // satırın üstüne gelince sürüklenen satır buraya taşınır
                setOnDragListener { target, e ->
                    val d = dragging ?: return@setOnDragListener e.action == DragEvent.ACTION_DRAG_STARTED
                    when (e.action) {
                        DragEvent.ACTION_DRAG_ENTERED -> if (target !== d) {
                            val to = rows.indexOfChild(target)
                            rows.removeView(d); rows.addView(d, to)
                            a.buzz()
                        }
                        DragEvent.ACTION_DRAG_ENDED -> { d.alpha = 1f; dragging = null }
                    }
                    true
                }
            }
            rows.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = a.dp(8) })
        }
        AlertDialog.Builder(a, Look.dialogTheme)
            .setTitle(title)
            .setView(ScrollView(a).apply { addView(col) })
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Tamam") { _, _ -> onDone((0 until rows.childCount).map { rows.getChildAt(it).tag as String }) }
            .show()
    }
}
