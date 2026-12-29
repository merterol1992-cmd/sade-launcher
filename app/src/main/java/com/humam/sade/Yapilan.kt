package com.humam.sade

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Yapılanlar: biten iş gün sonunda listeden buraya geçer ve süresiz durur. Listeden silinen bitmiş iş ve silinen grubun bitenleri de burada kalır;
 * yalnız buradan silinen gerçekten silinir. Ayrı saklanır ki yıllar sonra bile görev listesi küçük kalsın.
 */
object Yapilan {
    class Is(val id: Long, val text: String, val gid: Long, val grup: String, val renk: Int, val gun: String, val durum: List<Durum>)
    private const val ANAHTAR = "yapilan"

    private var ham = ""; private var hazir: List<Is> = emptyList()
    /** Kayıt değişmedikçe yeniden çözülmez: liste yıllarca büyüse de Görevler sayfası yavaşlamaz */
    private fun oku(): MutableList<Is> { val s = Db.flagStr(ANAHTAR); if (s == ham) return hazir.toMutableList(); val l = ArrayList<Is>()
        runCatching { val a = JSONArray(s.ifEmpty { "[]" })
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); val d = ArrayList<Durum>()
                o.optJSONArray("dr")?.let { x -> for (n in 0 until x.length()) x.getJSONObject(n).let { d += Durum(it.optLong("a"), it.optString("s")) } }
                l += Is(o.getLong("id"), o.getString("x"), o.optLong("g"), o.optString("n"), o.optInt("c", -1), o.optString("dd"), d) } }
        ham = s; hazir = l.toList(); return l }
    private fun yaz(l: List<Is>) { val a = JSONArray()
        for (x in l) a.put(JSONObject().put("id", x.id).put("x", x.text).put("g", x.gid).put("n", x.grup).put("c", x.renk).put("dd", x.gun)
            .apply { if (x.durum.isNotEmpty()) put("dr", JSONArray().apply { x.durum.forEach { put(JSONObject().put("a", it.at).put("s", it.soz)) } }) })
        Db.setFlagStr(ANAHTAR, a.toString()) }
    private fun olustur(g: Goal, t: GoalTask) = Is(t.id, t.text, g.id, g.name, g.color, t.doneDay, t.durum.toList())

    /** Biten işleri listeden alıp buraya koyar. Önce burası yazılır: yarıda kesilirse iş kaybolmaz, aynı iş iki kez de girmez */
    fun tasi(secilen: (GoalTask) -> Boolean): Boolean { val l = Goals.groups.flatMap { g -> g.tasks.filter { it.done && secilen(it) }.map { g to it } }; if (l.isEmpty()) return false
        val eski = oku(); val var_ = l.map { it.second.id }.toHashSet(); eski.removeAll { it.id in var_ }; yaz(eski + l.map { (g, t) -> olustur(g, t) })
        for ((g, t) in l) g.tasks.remove(t); Goals.save(); return true }

    /** Gün bitince: bugünden önce tamamlananlar */
    fun gunSonu() { if (!Db.autoArchive) return; val b = Db.today(); tasi { it.doneDay != b } }

    /** Yenisi üstte; bugün bitip henüz listede duranlar da içinde */
    fun hepsi(): List<Is> = (Goals.groups.flatMap { g -> g.tasks.filter { it.done }.map { olustur(g, it) } } + oku().asReversed()).distinctBy { it.id }.sortedByDescending { it.gun }
    /** Pazartesiden beri biten */
    fun hafta(l: List<Is> = hepsi()): Int { val c = Calendar.getInstance(); while (c.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) c.add(Calendar.DAY_OF_MONTH, -1); val k = SimpleDateFormat("yyyyMMdd", Locale.US).format(c.time); return l.count { it.gun >= k } }

    fun sil(x: Is) { yaz(oku().filter { it.id != x.id }); if (Goals.groups.count { g -> g.tasks.removeAll { it.id == x.id } } > 0) Goals.save() }
    /** Yeniden yapılacaklara döner; grubu silinmişse grup da geri gelir */
    fun geriAl(x: Is) { Goals.find(x.id)?.let { it.done = false; it.doneDay = ""; it.archived = false; Goals.save(); return }
        val g = Goals.groups.firstOrNull { it.id == x.gid } ?: Goals.groups.firstOrNull { it.name == x.grup } ?: Goal(x.gid, x.grup, x.renk).also { Goals.groups += it }
        g.tasks.add(0, GoalTask(x.id, x.text).apply { durum += x.durum }); Goals.save(); yaz(oku().filter { it.id != x.id }) }
}

/** Yapılanlar sayfası: gün gün, istenirse tek gruba göre. Puan ve karşılaştırma yok, yalnız kayıt */
class YapilanActivity : PageActivity() {
    private lateinit var body: LinearLayout
    private var grup = ""; private var kac = SAYFA; private val acik = HashSet<Long>()
    private companion object { const val SAYFA = 80 }

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); title("Yapılanlar"); body = box(); Goals.load(this); grup = intent.getStringExtra("grup") ?: "" }
    override fun onResume() { super.onResume(); ciz() }

    private fun gunAdi(k: String): String { val f = SimpleDateFormat("yyyyMMdd", Locale.US); val d = runCatching { f.parse(k) }.getOrNull() ?: return "Daha önce"
        val dun = f.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -1) }.time)
        return if (k == Db.today()) "Bugün" else if (k == dun) "Dün" else SimpleDateFormat(if (k.take(4) == Db.today().take(4)) "d MMMM EEEE" else "d MMMM yyyy", Dil.yerel).format(d) }

    private fun ciz() { body.removeAllViews(); val hepsi = Yapilan.hepsi()
        if (hepsi.isEmpty()) { body.addView(label("Bitirdiğin işler gün gün burada durur.", 16f, Look.gray).apply { setPadding(0, dp(16), 0, 0) }); return }
        val gruplar = hepsi.map { it.grup }.distinct(); if (grup !in gruplar) grup = ""
        if (gruplar.size > 1) body.addView(Sar(this, dp(8)).apply { for (g in listOf("") + gruplar) { val s = g == grup
            addView(label("", 14.5f, if (s) Look.bg else Look.fg).apply { text = if (g.isEmpty()) Dil.t("Hepsi") else g; gravity = Gravity.CENTER; minHeight = dp(40); setPadding(dp(15), dp(6), dp(15), dp(6))
                background = KartPage.round(context, 20, if (s) Look.accent else Look.card, if (s) 0 else Look.cardStroke); setOnClickListener { buzz(); grup = g; kac = SAYFA; ciz() } }) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val l = hepsi.filter { grup.isEmpty() || it.grup == grup }; var gun: String? = null
        for (x in l.take(kac)) { if (x.gun != gun) { gun = x.gun; body.addView(label(gunAdi(x.gun), 14f, Look.accent).apply { setPadding(0, dp(24), 0, dp(4)) }) }; satir(x) }
        if (l.size > kac) body.addView(label("Daha eskiler  ›", 15f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(52); setOnClickListener { buzz(); kac += SAYFA; ciz() } })
        body.addView(View(this), LinearLayout.LayoutParams(1, dp(32))) }

    private fun satir(x: Yapilan.Is) { val a = x.id in acik
        body.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(46)
            addView(label("", 16.5f, Look.gray).apply { text = x.text; paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG; setPadding(0, dp(7), dp(10), dp(7)) }, LinearLayout.LayoutParams(0, -2, 1f))
            if (grup.isEmpty()) addView(label("", 12.5f, Look.gray).apply { text = x.grup; maxLines = 1; maxWidth = dp(110); ellipsize = android.text.TextUtils.TruncateAt.END })
            if (x.durum.isNotEmpty()) addView(DurumIsaret(context, false, a).apply { contentDescription = Dil.c(if (a) "Durumu gizle" else "Durumu göster"); setOnClickListener { buzz(); if (!acik.add(x.id)) acik.remove(x.id); ciz() } }, LinearLayout.LayoutParams(dp(44), dp(44)))
            setOnClickListener { choose(x.text, listOf("Yeniden yapılacaklara al", "Tamamen sil")) { w -> if (w == 0) Yapilan.geriAl(x) else Yapilan.sil(x); ciz() } } })
        if (a) { val f = SimpleDateFormat("d MMM", Dil.yerel); for (d in x.durum.reversed()) body.addView(LinearLayout(this).apply { setPadding(dp(4), dp(3), 0, dp(5))
            addView(label(f.format(Date(d.at)), 13f, Look.gray), LinearLayout.LayoutParams(dp(58), -2)); addView(label("", 14.5f, Look.fg).apply { text = d.soz }, LinearLayout.LayoutParams(0, -2, 1f)) }) } }
}
