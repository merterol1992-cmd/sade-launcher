package com.humam.sade

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Locale

/** Namaz ve Ahiret Yolum raporu: vakit vakit oranlar, gün gün çizelge, eksiğe göre tavsiye ve haftalık hedef */
class RaporActivity : Activity() {
    private lateinit var list: LinearLayout
    private var range = 14

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Look.applyWindow(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(36), dp(22), dp(40)) }
        setContentView(ScrollView(this).apply { rootBg(); isVerticalScrollBarEnabled = false; addView(list) })
        draw()
    }

    private fun card() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = cardBg(); setPadding(dp(18), dp(14), dp(18), dp(14)) }
    private fun lp(top: Int = 12) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun section(t: String) = list.addView(label(t.uppercase(Locale("tr")), 12f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, dp(24), 0, dp(4)) })

    private fun bar(f: Float, warn: Boolean): View = object : View(this) {
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: android.graphics.Canvas) {
            val h = height.toFloat(); val r = h / 2
            p.color = Look.dim; c.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, p)
            p.color = if (warn) Look.amber else Look.accent
            c.drawRoundRect(0f, 0f, (width * f.coerceIn(0f, 1f)).coerceAtLeast(h), h, r, r, p)
        }
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(4); bottomMargin = dp(8) } }

    private fun pill(t: String, on: Boolean, click: () -> Unit) = label(t, 14f, if (on) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(dp(14), dp(7), dp(14), dp(7))
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } }
        setOnClickListener { buzz(); click() }
    }

    private fun draw() {
        list.removeAllViews()
        list.addView(label("‹ Ahiret Yolum", 15f, Look.gray).apply { setPadding(0, 0, 0, dp(10)); setOnClickListener { finish() } })
        list.addView(label("Rapor", 32f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        list.addView(label("Hikâyem  ›", 16f, Look.accent).apply {
            setPadding(0, dp(8), 0, 0)
            setOnClickListener { buzz(); startActivity(android.content.Intent(this@RaporActivity, StoryActivity::class.java)) }
        })
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0)
            for (n in listOf(7, 14, 30, 90)) addView(pill("$n gün", range == n) { range = n; draw() }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        })

        val keys = (1..range).map { Yol.dayKey(it) }
        val days = keys.map { Yol.day(it) }
        val rec = days.count { Yol.touched(it) }
        list.addView(label("Dün dahil son $range gün · $rec gün kayıt var · bugün hariç", 12f, Look.gray).apply { setPadding(0, dp(8), 0, 0) })
        list.addView(label("Haftalık karneyi paylaş (hoca, veli, arkadaş)  ›", 15f, Look.accent).apply {
            setPadding(0, dp(12), 0, 0); setOnClickListener { buzz(); shareKarne() }
        })

        // ---- tavsiye ve hedef
        rehberBlock()

        // ---- namaz
        if (Yol.on("namaz")) {
            section("Namaz")
            val c = card()
            val tot = days.sumOf { o -> (0..4).count { o.optBoolean("f$it") } }
            val full = days.count { o -> (0..4).all { o.optBoolean("f$it") } }
            val base = rec.coerceAtLeast(1)
            val den = (base * 5 - days.filter { Yol.touched(it) }.sumOf { Mazeret.count(it) }).coerceAtLeast(maxOf(1, tot))
            c.addView(label("Farz: $tot / $den · %${tot * 100 / den}", 20f))
            c.addView(label("Beş vakti tam gün: $full / $base · seri ${Yol.streak("namaz")} gün · kaza ${Db.flagInt("kaza")} vakit", 13f, Look.gray).apply { setPadding(0, dp(4), 0, dp(10)) })
            for (st in Rehber.namazStats(range)) {
                val pct = (st.rate * 100).toInt()
                c.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(label(Rehber.VAKIT[st.idx], 15f), LinearLayout.LayoutParams(0, -2, 1f))
                    addView(label("${st.done}/${st.total} · %$pct", 14f, if (pct < 70) Look.amber else Look.gray))
                })
                c.addView(bar(st.rate, pct < 70))
            }
            if (Yol.on("sunnet")) {
                val sn = days.sumOf { o -> (0..4).count { o.optBoolean("s$it") } }
                c.addView(label("Sünnet: $sn / $den", 14f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
            }
            list.addView(c, lp(6))

            // gün gün çizelge
            section("Gün gün")
            val g = card()
            g.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(label("", 13f), LinearLayout.LayoutParams(0, -2, 1f))
                for (v in Rehber.VAKIT) addView(label(Dil.t(v).take(2), 12f, Look.gray).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(34), -2))
            })
            val inF = SimpleDateFormat("yyyyMMdd", Locale.US); val outF = SimpleDateFormat("d MMM EEE", Dil.yerel)
            for (i in keys.indices.take(31)) {
                val o = days[i]
                val name = runCatching { outF.format(inF.parse(keys[i])!!) }.getOrDefault(keys[i])
                g.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5))
                    addView(label(name, 14f, if (o.length() == 0) Look.dim else Look.fg), LinearLayout.LayoutParams(0, -2, 1f))
                    for (k in 0..4) addView(label(if (o.optBoolean("f$k")) "●" else if (o.optBoolean("m$k")) "–" else "○", 16f,
                        if (o.optBoolean("f$k")) Look.accent else if (!Yol.touched(o) || o.optBoolean("m$k")) Look.dim else Look.amber).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(34), -2))
                })
            }
            if (range > 31) g.addView(label("Çizelgede son 31 gün gösterilir.", 12f, Look.gray).apply { setPadding(0, dp(6), 0, 0) })
            list.addView(g, lp(6))
        }

        // ---- diğerleri
        section("Diğer")
        val c = card()
        fun line(t: String) = c.addView(label(t, 15f).apply { setPadding(0, dp(3), 0, dp(3)) })
        if (Yol.on("kuran")) {
            line("Kur'an: ${days.sumOf { it.optInt("kuran") }} sayfa · ${days.count { it.optInt("kuran") > 0 }} gün")
            line("Hatim ayracı: Kur'an s.${Yol.num("hatimPage", 0)} (${Yol.num("hatimCount", 0)} tamam) · Meal s.${Yol.num("hatimMPage", 0)} (${Yol.num("hatimMCount", 0)} tamam)")
        }
        if (Yol.on("meal")) line("Meal: ${days.sumOf { it.optInt("meal") }} sayfa · ${days.count { it.optInt("meal") > 0 }} gün")
        line("Dua: ${days.count { it.optBoolean("dua") }} gün")
        if (Yol.on("zikir")) line("Zikir tamam: ${days.count { Yol.met("zikir", it) == true }} gün")
        if (Yol.on("hadis")) line("Günün hadisi okundu: ${days.count { it.optBoolean("hadis") }} gün")
        if (Yol.on("kitap")) line("Kitap: ${days.sumOf { it.optInt("kitap") }} sayfa")
        if (Yol.on("ezber")) line("Ezber çalışılan: ${days.count { it.optBoolean("ezber") }} gün")
        list.addView(c, lp(6))

        val seri = Yol.STREAK_KEYS.filter { Yol.on(it) }.mapNotNull { k -> Yol.streak(k).takeIf { it > 0 }?.let { "${Yol.PILLARS.firstOrNull { p -> p.first == k }?.second ?: k}: $it gün" } }
        if (seri.isNotEmpty()) {
            section("Seriler")
            list.addView(card().apply { seri.forEach { addView(label(it, 15f).apply { setPadding(0, dp(3), 0, dp(3)) }) } }, lp(6))
        }

        // başarılar: kazanılanlar renkli, kalanlar soluk (hedef olsun)
        section("Başarılar")
        val got = Basari.earned()
        list.addView(card().apply {
            for (r in Basari.ALL) {
                val have = r.id in got
                addView(label((if (have) "★  " else "☆  ") + r.title, 16f, if (have) Look.areaColor("ilim") else Look.dim).apply { setPadding(0, dp(5), 0, 0) })
                addView(label(r.desc + if (r.reward >= 0) " · ödül: ${Basari.EXTRA[r.reward].first} rengi" else "", 13f, if (have) Look.gray else Look.dim).apply { setPadding(dp(22), 0, 0, dp(4)) })
            }
        }, lp(6))

        val past = Rehber.past()
        if (past.isNotEmpty()) {
            section("Geçmiş haftalık hedefler")
            list.addView(card().apply { past.forEach { addView(label(it, 14f).apply { setPadding(0, dp(3), 0, dp(3)) }) } }, lp(6))
        }
    }

    /** Son 7 günün özeti, düz metin; yalnızca kullanıcı paylaşırsa gider */
    private fun shareKarne() {
        val d = (1..7).map { Yol.day(Yol.dayKey(it)) }
        val sb = StringBuilder("Ahiret Yolum · son 7 gün\n")
        if (Yol.on("namaz")) {
            val tot = d.sumOf { o -> (0..4).count { o.optBoolean("f$it") } }
            // mazeretli gün varsa paydası ve eksik listesi yazılmaz: paylaşılan karneden anlaşılmasın
            val gizli = d.any { Mazeret.count(it) > 0 }
            sb.append(if (gizli) "Namaz: $tot vakit" else "Namaz: $tot/35 vakit")
            val weak = if (gizli) "" else Rehber.namazStats(7).filter { it.rate < 0.7f && Ahiret.vakitOn(it.idx) }.joinToString(", ") { "${Rehber.VAKIT[it.idx]} ${it.done}/7" }
            if (weak.isNotEmpty()) sb.append(" (eksik: $weak)")
            sb.append("\n")
        }
        if (Yol.on("kuran")) sb.append("Kur'an: ${d.sumOf { it.optInt("kuran") }} sayfa · hatim s.${Yol.num("hatimPage", 0)}\n")
        if (Yol.on("meal")) sb.append("Meal: ${d.sumOf { it.optInt("meal") }} sayfa\n")
        if (Yol.on("zikir")) sb.append("Zikir: ${d.count { Yol.met("zikir", it) == true }}/7 gün\n")
        if (Yol.on("hadis")) sb.append("Günün hadisi: ${d.count { it.optBoolean("hadis") }}/7 gün\n")
        if (Yol.on("sunnetler")) sb.append("Haftanın sünneti (${Sunnetler.current()[0]}): ${d.count { it.optString("sunY").isNotEmpty() }}/7 gün\n")
        sb.append("Sünnet haritası: ${Sunnetler.has().size}/${Sunnetler.LIST.size}\n")
        if (Yol.on("oruc")) d.count { it.optBoolean("oruc") }.takeIf { it > 0 }?.let { sb.append("Oruç: $it gün\n") }
        if (Yol.on("infak", false)) sb.append("İnfak: ${d.count { it.optBoolean("infak") }} gün\n")
        Rehber.goal()?.let { sb.append("Haftanın hedefi: ${it.title} ${Rehber.progress(it)}/${it.target}\n") }
        safeStart(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, Dil.t(sb.toString().trim())), Dil.t("Karneyi paylaş")))
    }

    private fun rehberBlock() {
        val g = Rehber.goal()
        if (g != null) {
            section("Haftanın hedefi")
            list.addView(goalCard(this, g) { draw() }, lp(6))
        }
        val adv = Rehber.advices().filter { it.key != g?.key }
        if (adv.isEmpty()) {
            Rehber.praise()?.let { (t, s) ->
                section("Durum")
                list.addView(card().apply { addView(label(t, 16f)); addView(label(s, 14f, Look.gray).apply { setPadding(0, dp(6), 0, 0) }) }, lp(6))
            }
            return
        }
        section("Eksiğe göre tavsiye")
        for (a in adv.take(3)) list.addView(adviceCard(this, a, g == null) { draw() }, lp(6))
    }

    companion object {
        /** Tavsiye kartı (Ahiret Yolum ve raporda ortak) */
        fun adviceCard(a: Activity, ad: Rehber.Advice, canSet: Boolean, changed: () -> Unit): View = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; background = a.cardBg(); setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            addView(a.label(ad.title, 17f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
            addView(a.label(ad.why, 13f, Look.amber).apply { setPadding(0, a.dp(2), 0, a.dp(8)) })
            addView(a.label("“${ad.text}”", 15f).apply { setLineSpacing(0f, 1.3f) })
            addView(a.label("— ${ad.src}", 12f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
            if (canSet) addView(a.label("Bu haftanın hedefi yap: 7 günde ${ad.target}  ›", 15f, Look.accent).apply {
                setPadding(0, a.dp(12), 0, a.dp(2))
                setOnClickListener { a.buzz(); Rehber.setGoal(ad); a.toast("Hedef kondu · bir hafta sürer"); changed() }
            })
        }

        fun goalCard(a: Activity, g: Rehber.Goal, changed: () -> Unit): View = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; background = a.cardBg(); setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            val p = Rehber.progress(g)
            addView(a.label("${g.title}: $p / ${g.target}", 20f, if (p >= g.target) Look.accent else Look.fg))
            addView(a.label(if (p >= g.target) "Hedef tuttu. ${Rehber.daysLeft(g)} gün daha var, devam." else "${Rehber.daysLeft(g)} gün kaldı · ${(g.target - p).coerceAtLeast(0)} gün daha", 13f, Look.gray).apply { setPadding(0, a.dp(2), 0, a.dp(8)) })
            val s = Rehber.sozFor(g.key)
            addView(a.label("“${s.first}”", 14f).apply { setLineSpacing(0f, 1.3f) })
            addView(a.label("— ${s.second}", 12f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
            setOnLongClickListener {
                a.choose(g.title, listOf("Hedefi bırak")) { Rehber.clearGoal(); changed() }
                true
            }
        }
    }
}
