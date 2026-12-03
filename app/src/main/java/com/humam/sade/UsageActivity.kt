package com.humam.sade

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout

/** Bugünkü kullanım: toplam süre, kilit açma sayısı, uygulama bazında süre ve çubuk. */
class UsageActivity : PageActivity() {
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Bugün")
        action("Haftalık muhasebe  ›", 16f, Look.gray) {
            startActivity(android.content.Intent(this, WeekActivity::class.java))
        }
        body = box()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        body.removeAllViews()
        if (!Usage.granted(this)) {
            body.addView(label("Kullanım erişimi izni yok.", 17f, Look.gray))
            body.addView(label("İzni ver  ›", 18f).apply {
                setPadding(0, dp(14), 0, dp(14))
                setOnClickListener { safeStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            })
            return
        }
        val t = Usage.today(this, 0)
        body.addView(label(Usage.fmt(t.total), 48f).apply { typeface = Look.thin })
        body.addView(label("ekran süresi  ·  ${t.unlocks} kez kilit açıldı", 14f, Look.gray)
            .apply { setPadding(0, 0, 0, dp(24)) })

        val rows = t.perApp.entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(40)
        val max = rows.firstOrNull()?.value?.toFloat() ?: 1f
        for ((pkg, ms) in rows) {
            val c = Db.cfg(pkg)
            val tag = when {
                c.limit > 0 -> "  /  ${c.limit} dk"
                else -> ""
            }
            body.addView(label("${Apps.labelOf(this, pkg)}   ${Usage.fmt(ms)}$tag", 16f).apply {
                setPadding(0, dp(10), 0, dp(4))
            })
            val frac = (ms / max).coerceIn(0.02f, 1f)
            val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            bar.addView(View(this).apply { setBackgroundColor(if (c.limit > 0 && ms >= c.limit * 60_000L) Look.fg else if (Look.colored) Look.catColor(Auto.reportKind(pkg)).let { k -> if (k == Look.gray) Look.accent else k } else Look.gray) },
                LinearLayout.LayoutParams(0, dp(2), frac))
            bar.addView(View(this), LinearLayout.LayoutParams(0, dp(2), 1f - frac + 0.0001f))
            body.addView(bar)
        }
        body.addView(label("1 dakikanın altındakiler gösterilmez. Veri Android'in kendi kullanım kayıtlarından gelir.", 12f, Look.dim)
            .apply { setPadding(0, dp(24), 0, 0) })
    }
}
