package com.humam.sade

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout

/** Bütün bildirimler tek yerde: mesajlar önde, toplananlar raf raf ([BildirimPano]) */
class NotificationsActivity : PageActivity() {
    private lateinit var body: LinearLayout
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Bildirimler")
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

    private fun render() {
        body.removeAllViews()
        if (!NotifService.connected) {
            body.addView(label("Bildirim erişimi kapalı.", 16f, Look.gray))
            body.addView(label("Aç  ›", 18f).apply {
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            })
        }
        if (Toplu.sorulsun) body.addView(Toplu.kart(this) { render() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(8) })
        val var_ = BildirimPano(this, body) { render() }.ciz(NotifService.active(), NotifService.snapshot())
        if (!var_) body.addView(label("Bildirim yok.", 16f, Look.dim).apply { setPadding(0, dp(16), 0, dp(10)) })
        fun bag(t: String, f: () -> Unit) = body.addView(label(t, 15f, Look.gray).apply { setPadding(dp(4), dp(14), 0, dp(4)); setOnClickListener { buzz(); f() } })
        if (var_) bag("Hepsini temizle") { NotifService.clear(); NotifService.clearSystem(); render() }
        bag("Bildirim düzeni  ›") { startActivity(Intent(this, NotifRulesActivity::class.java)) }
    }
}
