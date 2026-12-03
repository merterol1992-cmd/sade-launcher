package com.humam.sade

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Sohbet modu kürsü ekranı: ekran açık kalır, geçen süre büyük yazılır,
 * sohbet notu ve panolar elinin altındadır. Arka planda Sessizlik kısıtları geçerlidir.
 */
class SohbetActivity : BaseActivity() {

    private lateinit var elapsedTv: TextView
    private lateinit var leftTv: TextView
    private lateinit var noteEt: EditText

    private val tick = object : Runnable {
        override fun run() {
            paint()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(32))
        }
        setContentView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) })

        col.addView(label("Sohbet", 14f, Look.gray).apply { letterSpacing = 0.15f })
        elapsedTv = label("00:00", 72f).apply { typeface = Look.thin; includeFontPadding = false }
        col.addView(elapsedTv)
        leftTv = label("", 14f, Look.gray)
        col.addView(leftTv)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
        row.addView(btn("+15 dk") {
            Db.silenceUntil = Db.silenceUntil + 15 * 60_000L
            FocusService.poke(); paint()
        })
        row.addView(btn("Pano") { openBoard() })
        row.addView(btn("Bitir") {
            slowConfirm("Sohbet bitsin mi?", "Sessizlik kalkacak, takvimdeki moda dönülecek.", 30, force = true) {
                saveNote(); Policy.endSilence(); finish()
            }
        })
        col.addView(row)

        val topics = Fikir.topics()
        if (topics.isNotEmpty()) {
            col.addView(label("SOHBET KONULARI", 12f, Look.gray).apply {
                letterSpacing = 0.15f
                setPadding(0, dp(28), 0, dp(6))
            })
            for (t in topics) {
                col.addView(label("• ${t.text}", 17f).apply {
                    setPadding(0, dp(6), 0, dp(6))
                    setOnClickListener {
                        choose(t.text.take(40), listOf("Nota ekle", "Konuşuldu, listeden çıkar")) { w ->
                            if (w == 0) noteEt.append((if (noteEt.text.isEmpty()) "" else "\n") + t.text)
                            else { Fikir.removeTopic(t.id); visibility = android.view.View.GONE }
                        }
                    }
                })
            }
        }

        col.addView(label("SOHBET NOTU", 12f, Look.gray).apply {
            letterSpacing = 0.15f
            setPadding(0, dp(28), 0, dp(6))
        })
        noteEt = EditText(this).apply {
            setText(Db.sohbetNote)
            hint = "Başlıklar, ayetler, örnekler…"
            setHintTextColor(Look.dim)
            setTextColor(Look.fg)
            textSize = 20f * Look.scale
            typeface = Look.font
            setLineSpacing(0f, 1.25f)
            gravity = Gravity.TOP
            minLines = 8
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = cardBg(16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        col.addView(noteEt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(label("Geri tuşu bu ekranı kapatır; sohbet modu sürer. Gelen aramalar ve öncelikli kişiler geçer.", 12f, Look.dim).apply {
            setPadding(0, dp(12), 0, 0)
        })
    }

    private fun btn(t: String, click: () -> Unit): TextView = label(t, 16f).apply {
        gravity = Gravity.CENTER
        background = cardBg(16)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        setOnClickListener { click() }
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
    }

    private fun paint() {
        if (!Db.silenceActive) {
            elapsedTv.text = "bitti"
            leftTv.text = "Sohbet süresi doldu."
            return
        }
        val now = System.currentTimeMillis()
        val e = ((now - Db.silenceStart).coerceAtLeast(0) / 1000).toInt()
        elapsedTv.text = if (e >= 3600) String.format(java.util.Locale.US, "%d:%02d:%02d", e / 3600, (e / 60) % 60, e % 60)
        else String.format(java.util.Locale.US, "%02d:%02d", e / 60, e % 60)
        val left = ((Db.silenceUntil - now) / 60_000).toInt()
        leftTv.text = "${Policy.untilText(Db.silenceUntil)} · $left dk kaldı"
    }

    private fun openBoard() {
        Boards.load(this)
        val list = Boards.list
        if (list.isEmpty()) { toast("Henüz pano yok"); return }
        choose("Pano", list.map { it.name }) { i ->
            startActivity(Intent(this, BoardActivity::class.java).putExtra("id", list[i].id))
        }
    }

    private fun saveNote() { Db.sohbetNote = noteEt.text.toString() }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        saveNote()
        super.onPause()
    }
}
