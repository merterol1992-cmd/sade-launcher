package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

/** Haftalık öneri penceresi: Kabul · Değiştir · Şimdilik kalsın. */
fun Activity.planProposal(onDone: () -> Unit) {
    startActivity(android.content.Intent(this, SmartActivity::class.java))
}

@Suppress("unused")
private fun Activity.legacyPlanProposal(onDone: () -> Unit) {
    val p = Plan.legacyPending() ?: return
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), dp(4)) }
    val first = p.optBoolean("first")
    val ronly = p.optBoolean("ronly")
    box.addView(label(
        if (ronly) "Uygulama ve saat analizine göre takvim, modlar ve uygulama hakları. Kategori hakların ve hafta sayacı değişmez."
        else if (first) "Son ${p.optInt("days")} günün kullanımına göre ilk adım. Hedefe birden değil, küçük adımlarla gidilir."
        else "Geçen haftaya göre öneri. Bu hafta ${p.optInt("loosen")} kez gevşetme oldu.", 14f, Look.gray))
    for (l in Plan.lines(p)) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, 0) }
        val verdict = when (l.verdict) {
            "ilerle" -> "Bir adım ileri"; "tekrar" -> "Bu hafta tekrar deneyelim"; "geri" -> "Bir adım geri"
            "başla" -> "İlk adım"; "hedefte" -> "Hedefte"; else -> "Yalnızca ölçülüyor"
        }
        val change = if (l.verdict == "ölç") "" else if (l.from <= 0) "  ${l.to} dk/gün" else "  ${l.from} → ${l.to} dk/gün"
        row.addView(label("${Auto.kindName(l.kind)}$change", 17f))
        row.addView(label("$verdict · ${l.note}", 13f, if (l.verdict == "geri") Look.accent else Look.gray))
        box.addView(row)
    }
    p.optJSONObject("night")?.let { n ->
        val from = n.optInt("from"); val to = n.optInt("to")
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, 0) }
        row.addView(label("Gece sınırı  " + (if (from > 0) "${Plan.hhmm(from)} → " else "") + (if (to > 0) Plan.hhmm(to) else "yok"), 17f))
        row.addView(label("Gece (23:00–04:00) ortalama ${n.optInt("min")} dk. Bu saatten sonra Uyku modu.", 13f, Look.gray))
        box.addView(row)
    }
    // analiz özeti ve planın kurduğu takvim
    val n = p.optInt("rdays")
    val conf = arrayOf("düşük", "orta", "yüksek")[p.optInt("conf").coerceIn(0, 2)]
    box.addView(label("Analiz", 17f).apply { setPadding(0, dp(18), 0, 0) })
    box.addView(label("$n günlük uygulama/saat verisi · güven $conf" +
        (if (p.optInt("conf") == 0 && n >= 5) ". Plan kabaca kuruldu; veri arttıkça her hafta düzeltilir." else "."), 13f, Look.gray))
    p.optJSONArray("pattern")?.let { a -> for (i in 0 until a.length()) box.addView(label("• " + a.getString(i), 13f, Look.gray)) }
    val slots = p.optJSONArray("slots")
    if (slots != null && slots.length() > 0) {
        box.addView(label("Buna göre takvim", 17f).apply { setPadding(0, dp(14), 0, 0) })
        val pm = p.optJSONObject("pmodes")
        for (i in 0 until slots.length()) {
            val o = slots.getJSONObject(i)
            val sl = Slot(o.getInt("d"), o.getInt("s"), o.getInt("e"), o.getInt("m"))
            box.addView(label("${sl.daysText()} ${Plan.hhmm(sl.start)}–${Plan.hhmm(sl.end)} · ${Plan.planModeName(sl.mode)}", 15f))
        }
        pm?.keys()?.forEach { id ->
            val o = pm.getJSONObject(id)
            val b = o.optJSONArray("b"); val f = o.optJSONArray("f")
            fun names(a: org.json.JSONArray?) = if (a == null) "" else (0 until a.length()).joinToString(", ") { Apps.labelOf(this, a.getString(it)) }
            box.addView(label(Plan.planModeName(id.toInt()) + ":" +
                (if ((b?.length() ?: 0) > 0) " kapalı: ${names(b)}." else "") +
                (if ((f?.length() ?: 0) > 0) " bekleme: ${names(f)}." else ""), 12f, Look.dim))
        }
        box.addView(label("Kendi takvim dilimlerin silinmez; çakışan saatlerde ikisinin kısıtı birlikte geçerli olur.", 12f, Look.dim))
    }
    val apps = Plan.appLines(p)
    if (apps.isNotEmpty()) {
        box.addView(label("Uygulama hakları (günlük)", 17f).apply { setPadding(0, dp(14), 0, 0) })
        for (l in apps) {
            val verdict = when (l.verdict) {
                "ilerle" -> "bir adım ileri"; "tekrar" -> "tekrar"; "geri" -> "bir adım geri"; "başla" -> "ilk adım"; else -> "hedefte"
            }
            box.addView(label("${Apps.labelOf(this, l.pkg)}  " + (if (l.from > 0) "${l.from} → " else "") + "${l.to} dk", 15f))
            box.addView(label("ortalama ${l.avg} dk · $verdict" + (if (l.from > 0) " · ${l.ok}/7 gün tuttu" else ""), 12f,
                if (l.verdict == "geri") Look.accent else Look.gray))
        }
    }
    box.addView(label("\nKüçük bir kayma her şeyi bozmaz: tutmayan hafta tekrar denenir, zorlanınca bir adım geri çekilir.", 12f, Look.dim))
    val scroll = ScrollView(this).apply { addView(box) }
    AlertDialog.Builder(this, Look.dialogTheme)
        .setTitle(if (p.optBoolean("ronly")) "Kademeli plan · analiz" else if (first) "Kademeli plan · ilk adım" else "Kademeli plan · ${Plan.week + 1}. hafta")
        .setView(scroll)
        .setPositiveButton("Kabul") { _, _ ->
            if (Plan.loosens(p)) slowConfirm("Haklar artacak", "Öneri bazı hakları artırıyor.", 0) { Plan.accept(this); onDone() }
            else { Plan.accept(this); onDone() }
        }
        .setNeutralButton("Değiştir") { _, _ ->
            startActivity(android.content.Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "plan"))
        }
        .setNegativeButton("Şimdilik kalsın") { _, _ -> Plan.keep(); onDone() }
        .show()
}
