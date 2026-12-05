package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

/** Haftalık öneri penceresi: Kabul · Değiştir · Şimdilik kalsın. */
fun Activity.planProposal(onDone: () -> Unit) {
    val p = Plan.pending() ?: return
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), dp(4)) }
    val first = p.optBoolean("first")
    box.addView(label(
        if (first) "Son ${p.optInt("days")} günün kullanımına göre ilk adım. Hedefe birden değil, küçük adımlarla gidilir."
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
    box.addView(label("\nKüçük bir kayma her şeyi bozmaz: tutmayan hafta tekrar denenir, zorlanınca bir adım geri çekilir.", 12f, Look.dim))
    val scroll = ScrollView(this).apply { addView(box) }
    AlertDialog.Builder(this, Look.dialogTheme)
        .setTitle(if (first) "Kademeli plan · ilk adım" else "Kademeli plan · ${Plan.week + 1}. hafta")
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
