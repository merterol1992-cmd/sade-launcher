package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Ezber: ekleme (Kur'an / hadis / dua / diğer), kendini sınama, Kur'an'a bağlantı, geri alma.
 * Ahiret Yolum'daki kart, Tüm ezberler ekranı ve mushaf aynı yardımcıları kullanır.
 */
object EzberUi {
    val KINDS = listOf("kuran" to "Kur'an", "hadis" to "Hadis", "dua" to "Dua", "diger" to "Diğer")

    // ---------------------------------------------------------------- Kur'an bağlantısı

    /** Ezberin ayet aralığı: kayıtlıysa o; eski kayıtlarda adından ("Kur'an 67:1", "Mülk 1–10", "Mülk suresi") */
    fun range(e: Yol.Ezber): IntRange? {
        if (e.g0 >= 0) return e.g0..maxOf(e.g0, e.g1)
        if (!Quran.ready) return null
        if (e.kind.isNotEmpty() && e.kind != "kuran") return null
        Regex("Kur'an (\\d+):(\\d+)").find(e.name)?.let { m ->
            val s = m.groupValues[1].toInt(); val a = m.groupValues[2].toInt()
            if (s !in 1..114) return null
            val su = Quran.sures[s - 1]
            val end = Regex("\\d+[–-](\\d+)").find(e.name.substringBefore(" · "))?.groupValues?.get(1)?.toIntOrNull()
            return Quran.g(s, a)..Quran.g(s, (end ?: a).coerceIn(a, su.count))
        }
        return parse(e.name)
    }

    /** "Mülk", "Mülk suresi", "Mülk 1-10", "67", "67:1-5" → ayet aralığı (sure tek başına: bütün sure) */
    fun parse(q0: String): IntRange? {
        if (!Quran.ready) return null
        val q = q0.trim().replace(Regex("(?i)\\s*(suresi|sûresi|süresi)"), "").replace('–', '-')
        // 67 · 67:1 · 67:1-5
        Regex("^(\\d{1,3})(?:\\s*[:/.]\\s*(\\d{1,3})(?:\\s*-\\s*(\\d{1,3}))?)?$").find(q)?.let { m ->
            val s = m.groupValues[1].toInt(); if (s !in 1..114) return null
            val su = Quran.sures[s - 1]
            val a = m.groupValues[2].toIntOrNull() ?: return Quran.g(s, 1)..Quran.g(s, su.count)
            val b = m.groupValues[3].toIntOrNull() ?: a
            return Quran.g(s, a.coerceIn(1, su.count))..Quran.g(s, b.coerceIn(a.coerceIn(1, su.count), su.count))
        }
        // Mülk · Mülk 1 · Mülk 1-10
        val m = Regex("^(.+?)\\s*(\\d{1,3})?(?:\\s*-\\s*(\\d{1,3}))?$").find(q) ?: return null
        val nm = Quran.plainTr(m.groupValues[1]).replace("'", "").replace(" ", "").replace("-", "")
        val su = Quran.sures.firstOrNull { Quran.plainTr(it.name).replace("'", "").replace(" ", "").replace("-", "") == nm } ?: return null
        val a = m.groupValues[2].toIntOrNull() ?: return Quran.g(su.no, 1)..Quran.g(su.no, su.count)
        val b = m.groupValues[3].toIntOrNull() ?: a
        val aa = a.coerceIn(1, su.count)
        return Quran.g(su.no, aa)..Quran.g(su.no, b.coerceIn(aa, su.count))
    }

    fun rangeName(r: IntRange): String = runCatching { rangeName0(r) }.getOrDefault("Kur'an")
    private fun rangeName0(r: IntRange): String {
        val s = Quran.sureOf(r.first); val a = r.first - s.start + 1; val b = r.last - s.start + 1
        return if (a == 1 && b == s.count) "${s.name} suresi" else if (a == b) "${s.name} $a" else "${s.name} $a–$b"
    }

    /** Bütün ezberlerdeki ayetler (mushafta işaret için) */
    fun ayetSet(): Set<Int> {
        if (!Quran.ready) return emptySet()
        val out = HashSet<Int>()
        for (e in Yol.ezberler()) range(e)?.let { r -> if (r.last - r.first < 400) out.addAll(r) }
        return out
    }

    fun kindName(e: Yol.Ezber): String = KINDS.firstOrNull { it.first == effKind(e) }?.second ?: "Ezber"
    fun effKind(e: Yol.Ezber): String = e.kind.ifEmpty { if (range(e) != null || e.name.contains("Kur'an")) "kuran" else "diger" }

    /** Kartın altındaki satır: Kur'an'daysa yeri, değilse türü */
    fun subLine(e: Yol.Ezber): String {
        val r = range(e)
        return if (r != null) "${rangeName(r)} · Kur'an'da aç ›" else kindName(e) + if (e.text.isNotEmpty()) " · metni var" else ""
    }

    fun openQuran(a: Activity, g: Int) {
        Db.setFlag("kuranPdf", false)
        QuranText.jumpTo = g
        if (a is MainActivity) a.openKuran()
        else a.startActivity(Intent(a, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_KURAN)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    // ---------------------------------------------------------------- geri al

    /** Son işlemden önceki hâl: ezber listesi + o günün "çalıştım" işaretleri */
    class Undo(val label: String, val list: String, val day: String)
    var undo: Undo? = null

    fun snapshot(label: String) { undo = Undo(label, Yol.text("ezber", "[]"), Yol.day().toString()) }

    fun restore(): Boolean {
        val u = undo ?: return false
        Yol.setText("ezber", u.list)
        val old = runCatching { org.json.JSONObject(u.day) }.getOrNull()
        if (old != null) Yol.edit { o ->
            val keys = o.keys().asSequence().filter { it.startsWith("ez_") || it == "ezber" }.toList()
            keys.forEach { o.remove(it) }
            old.keys().asSequence().filter { it.startsWith("ez_") || it == "ezber" }.forEach { k -> o.put(k, old.get(k)) }
        }
        undo = null
        return true
    }

    // ---------------------------------------------------------------- işlemler

    fun studied(e: Yol.Ezber) { snapshot("${e.name}: çalıştım"); Yol.edit { it.put("ez_${e.id}", !it.optBoolean("ez_${e.id}")); it.put("ezber", true) } }
    fun learned(e: Yol.Ezber) { snapshot("${e.name}: ezberledim"); Yol.markLearned(e.id) }
    fun review(e: Yol.Ezber, ok: Boolean) { snapshot("${e.name}: " + if (ok) "tamam" else "zorlandım"); Yol.reviewEzber(e.id, ok) }

    /** Sonraki tekrar: "bugün", "yarın", "5 gün sonra" */
    fun dueText(e: Yol.Ezber): String {
        if (!e.learned) return "ezberleniyor"
        if (e.due.isEmpty() || e.due <= Yol.dayKey()) return "bugün tekrar"
        for (d in 1..120) if (Yol.dueKey(d) >= e.due) return if (d == 1) "yarın tekrar" else "$d gün sonra tekrar"
        return "tekrar: ${e.due}"
    }

    // ---------------------------------------------------------------- ekle

    fun add(a: Activity, done: () -> Unit) {
        a.choose("Ne ezberliyorsun?", KINDS.map { it.second }) { w ->
            val kind = KINDS[w].first
            if (kind == "kuran") {
                Thread { Quran.load(a); a.runOnUiThread { addKuran(a, done) } }.start()
                return@choose
            }
            a.ask("${KINDS[w].second}: kısa adı (ör. ${if (kind == "hadis") "Ameller niyetlere göredir" else if (kind == "dua") "Rabbena âtina" else "Kaside"})", "") { n ->
                if (n.isBlank()) return@ask
                a.askLong("Metni (isteğe bağlı) · tekrar ederken kendini sınamak için", "") { t ->
                    askLearned(a, n.trim()) { learned -> save(Yol.Ezber(Goals.newId(), n.trim(), learned, 0, if (learned) Yol.dayKey() else "", kind, t.trim())); done() }
                }
            }
        }
    }

    private fun addKuran(a: Activity, done: () -> Unit) {
        a.ask("Sure ve ayet (ör. Mülk · Mülk 1-10 · 67:1-5)", "") { q ->
            if (q.isBlank()) return@ask
            val r = parse(q)
            if (r == null) { a.toast("\"$q\" bulunamadı. Surenin adını ya da numarasını yaz."); return@ask }
            val name = rangeName(r)
            askLearned(a, name) { learned -> save(Yol.Ezber(Goals.newId(), name, learned, 0, if (learned) Yol.dayKey() else "", "kuran", "", r.first, r.last)); done() }
        }
    }

    fun askLearned(a: Activity, name: String, cb: (Boolean) -> Unit) =
        a.choose(name, listOf("Ezberliyorum", "Zaten ezberimde (tekrara al)")) { cb(it == 1) }

    fun save(e: Yol.Ezber) { val l = Yol.ezberler(); l += e; Yol.saveEzber(l); Yol.setFlag("ezber", true) }

    // ---------------------------------------------------------------- kendini sına

    /** Metin gizli gelir: içinden oku, "Göster" ile kontrol et, sonra Zorlandım / Tamam */
    fun test(a: Activity, e: Yol.Ezber, done: () -> Unit) {
        val r = range(e)
        val body = when {
            r != null -> r.joinToString("  ") { g -> Quran.ar[g] + " ﴿" + Quran.arDigits(g - Quran.sureOf(g).start + 1) + "﴾" }
            e.text.isNotEmpty() -> e.text
            else -> null
        }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(8), a.dp(22), a.dp(4)) }
        col.addView(a.label(if (body == null) "Bu ezberin metni yok. İçinden oku, sonra nasıl gittiğini seç." else "Önce içinden oku. Sonra \"Göster\" ile kontrol et.", 14f, Look.gray))
        val tv = a.label("", if (r != null) 22f else 17f).apply {
            setPadding(0, a.dp(14), 0, a.dp(8)); setLineSpacing(a.dp(4).toFloat(), 1.25f)
            if (r != null) { Quran.font?.let { typeface = it }; gravity = Gravity.END; textDirection = TextView.TEXT_DIRECTION_RTL }
        }
        val show = a.label("Göster", 17f, Look.accent).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, a.dp(16), 0, a.dp(8)) }
        if (body != null) {
            col.addView(show); col.addView(tv)
            show.setOnClickListener { a.buzz(); tv.text = body; show.visibility = android.view.View.GONE }
        }
        val sv = ScrollView(a).apply { addView(col) }
        val d = AlertDialog.Builder(a, Look.dialogTheme).setTitle(e.name).setView(sv)
        if (e.learned) {
            d.setPositiveButton("Tamam") { _, _ -> review(e, true); done() }
            d.setNegativeButton("Zorlandım") { _, _ -> review(e, false); done() }
        } else {
            d.setPositiveButton("Ezberledim") { _, _ -> learned(e); done() }
            d.setNegativeButton("Çalıştım") { _, _ -> if (!Yol.day().optBoolean("ez_${e.id}")) studied(e); done() }
        }
        if (r != null) d.setNeutralButton("Kur'an'da aç") { _, _ -> openQuran(a, r.first) }
        d.show()
    }

    // ---------------------------------------------------------------- düzenle

    fun menu(a: Activity, e: Yol.Ezber, done: () -> Unit) {
        val r = range(e)
        val opts = ArrayList<Pair<String, () -> Unit>>()
        opts += "Kendini sına" to { test(a, e, done) }
        if (r != null) opts += "Kur'an'da aç" to { openQuran(a, r.first) }
        opts += "Adını değiştir" to {
            a.ask("Ad", e.name) { n -> if (n.isNotBlank()) edit(e) { it.name = n.trim() }; done() }
        }
        if (r == null) opts += (if (e.text.isEmpty()) "Metin ekle" else "Metni düzenle") to {
            a.askLong("Metin", e.text, skippable = false) { t -> edit(e) { it.text = t.trim() }; done() }
        }
        opts += (if (e.learned) "Yeniden ezberle (tekrardan çıkar)" else "Ezberledim") to {
            snapshot("${e.name}: " + if (e.learned) "yeniden ezberle" else "ezberledim")
            edit(e) { x -> if (x.learned) { x.learned = false; x.level = 0; x.due = "" } else { x.learned = true; x.level = 0; x.due = Yol.dueKey(1) } }
            done()
        }
        opts += "Sil" to {
            AlertDialog.Builder(a, Look.dialogTheme).setTitle("${e.name} silinsin mi?").setNegativeButton("Vazgeç", null)
                .setPositiveButton("Sil") { _, _ -> snapshot("${e.name}: silindi"); val l = Yol.ezberler(); l.removeAll { it.id == e.id }; Yol.saveEzber(l); done() }.show()
        }
        a.choose(e.name, opts.map { it.first }) { opts[it].second() }
    }

    private fun edit(e: Yol.Ezber, f: (Yol.Ezber) -> Unit) {
        val l = Yol.ezberler(); l.firstOrNull { it.id == e.id }?.let(f); Yol.saveEzber(l)
    }
}

/** Çok satırlı metin girişi (dua, hadis metni) */
fun Activity.askLong(title: String, initial: String, skippable: Boolean = true, onOk: (String) -> Unit) {
    val et = EditText(this).apply {
        setText(initial); setSelection(initial.length)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        minLines = 3; maxLines = 8; gravity = Gravity.TOP or Gravity.START
        setTextColor(Look.fg); setHintTextColor(Look.gray); textSize = 16f * Look.scale; hint = "Yapıştırabilir ya da yazabilirsin"
    }
    val box = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(et, LinearLayout.LayoutParams(-1, -2)) }
    AlertDialog.Builder(this, Look.dialogTheme).setTitle(title).setView(box)
        .apply { if (skippable) setNegativeButton("Geç") { _, _ -> onOk("") } else setNegativeButton("Vazgeç", null) }
        .setPositiveButton("Tamam") { _, _ -> onOk(et.text.toString()) }
        .show()
}

/** Tüm ezberler: ezberleniyor / ezberimde (sonraki tekrar, seviye) */
class EzberActivity : BaseActivity() {
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Yol.init(this)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(28), dp(24), dp(40)) }
        setContentView(ScrollView(this).apply { addView(body) })
        if (!Quran.ready) Thread { Quran.load(this); runOnUiThread { if (!isFinishing) render() } }.start()
        render()
    }

    override fun onResume() { super.onResume(); if (::body.isInitialized) render() }

    private fun render() {
        body.removeAllViews()
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(label("Ezberlerim", 30f).apply { typeface = Look.thin }, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(label("+ Ekle", 16f, Look.accent).apply { setPadding(dp(12), dp(8), 0, dp(8)); setOnClickListener { buzz(); EzberUi.add(this@EzberActivity) { render() } } })
        body.addView(head)
        EzberUi.undo?.let { u ->
            body.addView(label("↶  Geri al · ${u.label}", 14f, Look.accent).apply {
                setPadding(0, dp(10), 0, dp(4)); setOnClickListener { buzz(); EzberUi.restore(); render() }
            })
        }
        val all = Yol.ezberler()
        if (all.isEmpty()) { body.addView(label("Henüz ezber yok. Sure, ayet, hadis ya da dua ekle; ezberledikten sonra 1, 2, 4, 7, 15, 30, 60 gün arayla tekrar için karşına çıkar.", 15f, Look.gray).apply { setPadding(0, dp(16), 0, 0) }); return }
        section("Ezberliyorum", all.filter { !it.learned })
        section("Ezberimde", all.filter { it.learned }.sortedBy { it.due })
        body.addView(label("Dokun: kendini sına · basılı tut: düzenle, sil, Kur'an'da aç", 12f, Look.dim).apply { setPadding(0, dp(18), 0, 0) })
    }

    private fun section(t: String, l: List<Yol.Ezber>) {
        if (l.isEmpty()) return
        body.addView(label("${t.uppercase(java.util.Locale("tr"))}  ${l.size}", 12f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, dp(22), 0, dp(6)) })
        for (e in l) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); background = cardBg(14)
            }
            row.setOnClickListener { buzz(); EzberUi.test(this, e) { render() } }
            row.setOnLongClickListener { buzz(); EzberUi.menu(this, e) { render() }; true }
            row.addView(label(e.name, 17f))
            val lvl = if (e.learned) " · seviye ${e.level + 1}/${Yol.INTERVALS.size}" else ""
            row.addView(label(EzberUi.dueText(e) + lvl + " · " + EzberUi.kindName(e), 13f, if (Yol.ezberDue(e)) Look.accent else Look.gray).apply { setPadding(0, dp(3), 0, 0) })
            body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }
}
