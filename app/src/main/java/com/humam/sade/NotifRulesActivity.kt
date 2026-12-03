package com.humam.sade

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout

/**
 * Uygulama başına bildirim kuralı:
 *  Öncelikli      — hiç bekletilmez (Odak, Namaz, Uyku dahil)
 *  Normal         — modun ayarına göre
 *  Her zaman beklet — panele hiç düşmez, Bugün sayfasında toplanır
 */
class NotifRulesActivity : PageActivity() {
    private lateinit var body: LinearLayout
    private val names = arrayOf("Normal", "Öncelikli", "Her zaman beklet")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Bildirim kuralları")
        note("Öncelikli: hiçbir modda bekletilmez (ör. WhatsApp, aile, okul). Her zaman beklet: panele hiç düşmez, Bugün sayfasında toplanır. Normal: aktif modun ayarına göre. Varsayılan telefon ve SMS uygulaması zaten hiç bekletilmez.")
        body = box()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        body.removeAllViews()
        val apps = Apps.cache.ifEmpty { Apps.load(this) }.filter { !it.work }.distinctBy { it.pkg }
        // önce öncelikliler, sonra bekletilenler, sonra diğerleri
        val groups = listOf(1, 2, 0)
        for (rule in groups) {
            val list = apps.filter { Db.cfg(it.pkg).notif == rule }
            if (list.isEmpty()) continue
            body.addView(label(names[rule].uppercase(java.util.Locale("tr")), 12f, if (rule == 1) Look.accent else Look.gray).apply {
                letterSpacing = 0.15f
                setPadding(0, dp(26), 0, dp(6))
            })
            for (e in list) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(46)
                    setOnClickListener {
                        choose(e.label, names.toList()) { w ->
                            val cur = Db.cfg(e.pkg).notif
                            // "her zaman beklet"ten çıkarmak gevşetmedir
                            if (cur == 2 && w != 2) slowConfirm(e.label, "Bildirimler yeniden panele düşecek.", 10) {
                                Db.edit(e.pkg) { it.notif = w }; render()
                            } else { Db.edit(e.pkg) { it.notif = w }; render() }
                        }
                    }
                }
                row.addView(label(e.label, 17f, if (rule == 0) Look.fg else Look.fg), LinearLayout.LayoutParams(0, MainActivity.WRAP, 1f))
                row.addView(label(names[rule], 13f, when (rule) { 1 -> Look.accent; 2 -> Look.gray; else -> Look.dim }))
                body.addView(row)
            }
        }
    }
}
