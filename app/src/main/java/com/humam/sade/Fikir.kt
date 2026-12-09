package com.humam.sade

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fikir yakalama: aklına gelen bir fikir, sohbet konusu ya da proje tek dokunuşla
 * gelen kutusuna düşer; sonra görevlere, panoya ya da sohbet konularına taşınır.
 */
object Fikir {
    val KINDS = arrayOf("Fikir", "Sohbet konusu", "Proje")

    class Item(val id: Long, var text: String, var kind: Int, val at: Long)

    private fun read(key: String): MutableList<Item> {
        val out = mutableListOf<Item>()
        runCatching {
            val a = JSONArray(Yol.text(key, "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out += Item(o.getLong("id"), o.optString("t"), o.optInt("k"), o.optLong("at"))
            }
        }
        return out
    }

    private fun write(key: String, list: List<Item>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("t", it.text).put("k", it.kind).put("at", it.at)) }
        Yol.setText(key, a.toString())
    }

    fun inbox() = read("inbox")
    fun topics() = read("topics")

    fun add(text: String, kind: Int) {
        val l = inbox()
        l.add(0, Item(Goals.newId(), text.trim(), kind, System.currentTimeMillis()))
        write("inbox", l)
    }

    fun remove(id: Long) = write("inbox", inbox().filter { it.id != id })
    fun update(id: Long, text: String, kind: Int) = write("inbox", inbox().onEach { if (it.id == id) { it.text = text; it.kind = kind } })

    /** Sohbet konuları listesine taşı (kürsü ekranında görünür). */
    fun toTopics(it: Item) {
        val t = topics(); t.add(0, it); write("topics", t); remove(it.id)
    }
    fun removeTopic(id: Long) = write("topics", topics().filter { it.id != id })

    fun toTask(ctx: Context, it: Item, groupIdx: Int, today: Boolean) {
        Goals.load(ctx)
        val g = if (groupIdx >= 0 && groupIdx < Goals.groups.size) Goals.groups[groupIdx]
        else Goal(Goals.newId(), "Gelen kutusu").also { Goals.groups += it }
        g.tasks += GoalTask(Goals.newId(), it.text, day = if (today) Db.today() else "")
        Goals.save()
        remove(it.id)
    }

    fun toBoard(ctx: Context, it: Item, boardIdx: Int) {
        Boards.load(ctx)
        val b = Boards.list.getOrNull(boardIdx) ?: return
        val y = (b.items.maxOfOrNull { i -> i.y + i.h } ?: 0f) + 0.04f
        b.items += BItem(Goals.newId(), "note", 0.1f, y, 0.8f, 0.3f, it.text, it.kind.coerceIn(0, 4))
        Boards.save()
        remove(it.id)
    }

    val enabled: Boolean get() = Db.featYol && Yol.on("fikir")

    /** Ayıklama: fikri bir yere taşı (görev, bugün, pano, sohbet konusu), düzenle ya da sil */
    fun menu(a: android.app.Activity, it: Item, done: () -> Unit) {
        val opts = listOf("Bugünün işi yap", "Görev grubuna taşı", "Panoya taşı", "Sohbet konularına taşı", "Düzenle", "Sil")
        a.choose(it.text.take(60), opts) { w ->
            when (w) {
                0, 1 -> {
                    Goals.load(a)
                    val names = Goals.groups.map { g -> g.name } + "+ Yeni grup: Gelen kutusu"
                    a.choose(if (w == 0) "Bugünün işi · hangi grupta dursun?" else "Hangi grup?", names) { g ->
                        toTask(a, it, if (g < Goals.groups.size) g else -1, w == 0)
                        a.toast(if (w == 0) "Bugünün işlerine eklendi" else "Göreve taşındı"); done()
                    }
                }
                2 -> {
                    Boards.load(a)
                    if (Boards.list.isEmpty()) { a.toast("Henüz pano yok"); return@choose }
                    a.choose("Hangi pano?", Boards.list.map { b -> b.name }) { b -> toBoard(a, it, b); a.toast("Panoya not olarak eklendi"); done() }
                }
                3 -> { toTopics(it); a.toast("Sohbet konularına taşındı"); done() }
                4 -> a.ask("Düzenle", it.text) { t -> if (t.isNotBlank()) update(it.id, t.trim(), it.kind); done() }
                5 -> {
                    remove(it.id); done()
                    a.toast("Silindi")
                }
            }
        }
    }
}

/** Yakalama ekranı: yaz ya da söyle, tür seç, kaydet. */
class FikirActivity : BaseActivity() {
    private lateinit var et: EditText
    private var kind = 0
    private val kindBtns = mutableListOf<TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        setContentView(col)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(label("Gelen kutusuna", 26f).apply { typeface = Look.thin }, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_mic); setColorFilter(Look.fg)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener { voice() }
        }, LinearLayout.LayoutParams(dp(52), dp(52)))
        col.addView(head)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, dp(12)) }
        Fikir.KINDS.forEachIndexed { i, k ->
            val b = label(k, 14f).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener { buzz(); kind = i; paintKinds() }
            }
            kindBtns += b
            row.addView(b, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(6) })
        }
        col.addView(row)
        paintKinds()

        et = EditText(this).apply {
            hint = "Aklındakini yaz…"
            setHintTextColor(Look.dim)
            setTextColor(Look.fg)
            textSize = 19f * Look.scale
            typeface = Look.font
            gravity = Gravity.TOP
            minLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        styleField(et); et.textSize = 19f * Look.scale; et.setPadding(dp(16), dp(14), dp(16), dp(14))
        col.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        et.requestFocus()

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
        bottom.addView(label("Vazgeç", 18f, Look.gray).apply {
            setPadding(0, dp(10), dp(24), dp(10)); setOnClickListener { finish() }
        })
        bottom.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bottom.addView(label("Kaydet", 18f, Look.accent).apply {
            setPadding(dp(24), dp(10), 0, dp(10)); setOnClickListener { save() }
        })
        col.addView(bottom)
        // gelen kutusu: Görevler'de gösterilmiyorsa (ya da hep) buradan ayıklanır
        inboxBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(inboxBox) }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        drawInbox()
        if (intent.getBooleanExtra("voice", false)) et.post { voice() }
    }

    private lateinit var inboxBox: LinearLayout
    private fun drawInbox() {
        inboxBox.removeAllViews()
        val items = Fikir.inbox()
        val inTasks = Db.flag("tgInbox", true) && Db.featTasks
        inboxBox.addView(label(if (items.isEmpty()) "Gelen kutusu boş." else "GELEN KUTUSU  ${items.size}", 12f, if (items.isEmpty()) Look.dim else Look.gray).apply {
            letterSpacing = if (items.isEmpty()) 0f else 0.15f; setPadding(0, dp(18), 0, dp(4))
        })
        for (it in items) inboxBox.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(44)
            setOnClickListener { _ -> Fikir.menu(this@FikirActivity, it) { drawInbox() } }
            setOnLongClickListener { _ -> Fikir.menu(this@FikirActivity, it) { drawInbox() }; true }
            addView(label(it.text, 15f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label("›", 16f, Look.dim).apply { setPadding(dp(10), 0, 0, 0) })
        })
        if (items.isNotEmpty()) inboxBox.addView(label("Dokun: göreve, bugüne, panoya ya da sohbet konularına taşı, düzenle, sil." +
            if (inTasks) " Görevler sayfasının altında da görünür." else "", 12f, Look.dim).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun paintKinds() {
        kindBtns.forEachIndexed { i, b ->
            val on = i == kind
            b.setTextColor(if (on) Look.bg else Look.fg)
            b.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) }
            }
        }
    }

    private fun save() {
        val t = et.text.toString().trim()
        if (t.isEmpty()) { finish(); return }
        Fikir.add(t, kind)
        toast("Gelen kutusuna eklendi")
        finish()
    }

    @Suppress("DEPRECATION")
    private fun voice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Söyle, yazayım")
        try { startActivityForResult(i, 41) } catch (_: ActivityNotFoundException) { toast("Bu telefonda sesle yazma yok") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) {
            val s = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            val cur = et.text.toString()
            et.setText(if (cur.isBlank()) s else "$cur $s")
            et.setSelection(et.text.length)
        }
    }

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        fun open(ctx: Context, voice: Boolean = false) =
            ctx.startActivity(Intent(ctx, FikirActivity::class.java).putExtra("voice", voice).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Bildirim panelindeki hızlı ayar kutucuğu: her yerden tek dokunuşla fikir yakala. */
class FikirTile : TileService() {
    @Suppress("DEPRECATION")
    override fun onClick() {
        val i = Intent(this, FikirActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else startActivityAndCollapse(i)
    }
}
