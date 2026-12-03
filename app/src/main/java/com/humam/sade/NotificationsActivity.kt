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
        val list = NotifService.snapshot()
        if (list.isEmpty()) {
            body.addView(label("Bekleyen bildirim yok.", 16f, Look.dim).apply { setPadding(0, dp(16), 0, 0) })
            return
        }
        // Uygulamaya göre grupla
        for ((pkg, items) in list.groupBy { it.pkg }) {
            body.addView(label("${Apps.labelOf(this, pkg)}  (${items.size})", 13f, Look.gray).apply {
                setPadding(0, dp(24), 0, dp(4))
            })
            for (h in items) {
                val text = buildString {
                    append(fmt.format(Date(h.time))).append("  ").append(h.title)
                    if (h.text.isNotEmpty()) append("\n").append(h.text)
                }
                body.addView(label(text, 16f).apply {
                    maxLines = 4
                    setPadding(0, dp(8), 0, dp(8))
                    setOnClickListener {
                        NotifService.remove(h)
                        openHeld(h)
                        render()
                    }
                    setOnLongClickListener { NotifService.remove(h); render(); true }
                })
            }
        }
    }
}
