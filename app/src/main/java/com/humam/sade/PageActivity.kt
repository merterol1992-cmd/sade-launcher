package com.humam.sade

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.util.Locale

/** Kaydırılabilir, metin tabanlı ayar sayfaları için ortak iskelet. */
abstract class PageActivity : BaseActivity() {
    protected lateinit var col: LinearLayout
    protected lateinit var scroller: ScrollView
    /** Bir ayar değişip sayfa yeniden kurulunca (recreate) kaldığı yerden devam etsin, başa kaymasın */
    private var restoreY = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restoreY = savedInstanceState?.getInt("scrollY") ?: 0
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(48))
        }
        scroller = ScrollView(this).apply { addView(col) }
        setContentView(scroller)
    }

    override fun onPostResume() {
        super.onPostResume()
        val y = restoreY
        if (y > 0) {
            restoreY = 0
            scroller.post { scroller.scrollTo(0, y) }
            scroller.postDelayed({ if (scroller.scrollY < y) scroller.scrollTo(0, y) }, 120)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::scroller.isInitialized) outState.putInt("scrollY", scroller.scrollY)
    }

    /** help: o sayfanın hareketli anlatımı varsa başlığın yanında "?" */
    protected fun title(t: String, help: String? = null) {
        val tv = pageTitle(t)
        if (help == null) { col.addView(tv.apply { setPadding(0, 0, 0, dp(8)) }); return }
        col.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8))
            addView(tv, LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); addView(yardim(help)) })
    }

    protected fun section(t: String) {
        col.addView(label(t.uppercase(Locale("tr")), 12f, Look.gray).apply {
            letterSpacing = 0.15f
            setPadding(0, dp(32), 0, dp(6))
        })
    }

    protected fun action(text: String, size: Float = 18f, color: Int = Look.fg, onClick: () -> Unit): TextView {
        val tv = label(text, size, color).apply {
            setPadding(0, dp(11), 0, dp(11))
            setOnClickListener { onClick() }
        }
        col.addView(tv)
        return tv
    }

    protected fun note(text: String): TextView {
        val tv = label("", 13f, Look.dim).apply {
            setLineSpacing(0f, 1.2f)
            setPadding(0, 0, 0, dp(6))
            collapsible(text)
        }
        col.addView(tv)
        return tv
    }

    protected fun field(hint: String, value: String, kind: Int = InputType.TYPE_CLASS_TEXT): EditText {
        col.addView(label(hint, 13f, Look.gray).apply { setPadding(0, dp(10), 0, 0) })
        val et = styleField(EditText(this)).apply {
            setText(value)
            textSize = 17f * Look.scale
            isSingleLine = true
            inputType = kind
        }
        col.addView(et)
        return et
    }

    protected fun toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit): Switch {
        val s = Switch(this).apply {
            this.text = Dil.c(text)
            textSize = 16f * Look.scale
            setTextColor(Look.fg)
            typeface = Look.font
            isChecked = value
            setPadding(0, dp(10), 0, dp(10))
            tintOnOff()
            setOnCheckedChangeListener { _, c -> buzz(); onChange(c) }
        }
        col.addView(s)
        return s
    }

    /**
     * Açmak serbest; kapatmak (kısıtı gevşetmek) beklemeli onaydan ya da PIN'den geçer.
     * Onay verilmezse anahtar açık kalır.
     */
    protected fun guardedToggle(text: String, value: Boolean, onChange: (Boolean) -> Unit): Switch {
        var internal = false
        lateinit var sw: Switch
        sw = toggle(text, value) { c ->
            if (internal) return@toggle
            if (c) { onChange(true); return@toggle }
            internal = true; sw.isChecked = true; internal = false
            slowConfirm(text, "Bu özelliği kapatmak istediğine emin misin?", 15, quick = true) {
                internal = true; sw.isChecked = false; internal = false
                onChange(false)
            }
        }
        return sw
    }

    protected fun box(): LinearLayout {
        val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(b)
        return b
    }

    protected fun space(h: Int = 16) = col.addView(View(this), LinearLayout.LayoutParams(1, dp(h)))
}
