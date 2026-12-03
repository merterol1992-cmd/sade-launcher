package com.humam.sade

import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bekletilen bildirimler. Dokun: aç. Uzun bas: sil. */
class NotificationsActivity : PageActivity() {
    private lateinit var body: LinearLayout
    private val fmt = SimpleDateFormat("HH:mm", Locale("tr"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Bildirimler")
        action("Bekleyenleri temizle", 16f) { NotifService.clear(); render() }
        action("Bildirim panelini de temizle", 16f) {
            if (NotifService.clearSystem()) toast("Bildirim paneli temizlendi")
            else toast("Bildirim erişimi kapalı")
        }
        body = box()
    }

    override fun onResume() {
        super.onResume()
        NotifService.onChange = { runOnUiThread { render() } }
        render()
    }

    override fun onPause() {
        NotifService.onChange = null
        super.onPause()
    }

    private fun openHeld(h: NotifService.Held) {
        val pi = h.intent
        if (pi == null) { Apps.start(this, null, h.pkg); return }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(this, 0, null, null, null, null, opts.toBundle())
            } else {
                pi.send()
            }
        } catch (_: Exception) {
            Apps.start(this, null, h.pkg)
        }
    }

    private fun render() {
        body.removeAllViews()
        if (!NotifService.connected) {
            body.addView(label("Bildirim erişimi kapalı.", 16f, Look.gray))
            body.addView(label("Aç  ›", 18f).apply {
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            })
        }
        val held = NotifService.snapshot()
        val active = NotifService.active()
        if (held.isEmpty() && active.isEmpty()) {
            body.addView(label("Bildirim yok.", 16f, Look.dim).apply { setPadding(0, dp(16), 0, 0) })
            return
        }
        fun group(title: String, items: List<NotifService.Held>, fromPanel: Boolean) {
            if (items.isEmpty()) return
            body.addView(label(title.uppercase(Locale("tr")), 12f, Look.gray).apply {
                letterSpacing = 0.15f
                setPadding(0, dp(22), 0, dp(8))
            })
            for ((pkg, g) in items.groupBy { it.pkg }) {
                body.addView(notifGroupView(pkg, g, fromPanel) { render() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            }
        }
        group("Bekletilenler", held, false)
        group("Bildirim panelinde", active, true)
    }
}
