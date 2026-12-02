package com.humam.sade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Uygulamanın önüne çıkan ekran. İki türü var:
 *  - Bekleme: geri sayım, sonra 2/5/15 dk'lık oturum seçimi. Gün içinde her açılışta +5 sn.
 *  - Engel: sebep ve "Ana ekran" düğmesi; geçiş yok.
 */
class GateActivity : BaseActivity() {

    companion object {
        private const val PKG = "pkg"
        private const val KEY = "key"
        private const val EXPIRED = "expired"
        private const val REASON = "reason"

        fun friction(ctx: Context, pkg: String, key: String?, expired: Boolean): Intent =
            Intent(ctx, GateActivity::class.java)
                .putExtra(PKG, pkg).putExtra(KEY, key).putExtra(EXPIRED, expired)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun block(ctx: Context, pkg: String, reason: String): Intent =
            Intent(ctx, GateActivity::class.java)
                .putExtra(PKG, pkg).putExtra(REASON, reason)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private lateinit var pkg: String
    private var key: String? = null
    private var left = 0
    private lateinit var countTv: TextView
    private val durationBtns = mutableListOf<TextView>()

    private val tick = object : Runnable {
        override fun run() {
            if (left <= 0) {
                countTv.text = "Seç ya da vazgeç."
                countTv.textSize = 20f * Look.scale
                durationBtns.forEach { it.isEnabled = true; it.setTextColor(Look.fg) }
                return
            }
            countTv.text = left.toString()
            left--
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = intent.getStringExtra(PKG)
        if (p == null) { finish(); return }
        pkg = p
        key = intent.getStringExtra(KEY)
        val name = Apps.labelOf(this, pkg)
        val reason = intent.getStringExtra(REASON)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(96), dp(32), dp(48))
        }
        setContentView(col)

        if (reason != null) {
            col.addView(label(name, 34f).apply { typeface = Look.thin })
            col.addView(label(reason, 18f, Look.gray).apply { setPadding(0, dp(16), 0, dp(48)) })
            col.addView(label("Ana ekran", 22f).apply {
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { leave() }
            })
            return
        }

        val expired = intent.getBooleanExtra(EXPIRED, false)
        val count = Db.openCount(pkg)
        val usedToday = if (Usage.granted(this)) Usage.todayMs(this, pkg) else -1L
        left = (Db.waitSeconds + count * 5).coerceAtMost(90)

        col.addView(label(if (expired) "Süre doldu." else name, 34f).apply { typeface = Look.thin })
        val info = buildString {
            append(if (count == 0) "Bugün ilk kez açıyorsun." else "Bugün $count kez açtın.")
            if (usedToday >= 0) append("  Toplam ${Usage.fmt(usedToday)}.")
        }
        col.addView(label(info, 16f, Look.gray).apply { setPadding(0, dp(14), 0, 0) })
        col.addView(label("Neye ihtiyacın var? Onu yap ve çık.", 16f, Look.gray)
            .apply { setPadding(0, dp(4), 0, dp(40)) })

        countTv = label("", 64f).apply { typeface = Look.thin }
        col.addView(countTv)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(36), 0, 0)
        }
        for (min in intArrayOf(2, 5, 15)) {
            val b = label("$min dk", 22f, Look.dim).apply {
                isEnabled = false
                setPadding(0, dp(12), dp(32), dp(12))
                setOnClickListener { proceed(min) }
            }
            durationBtns.add(b)
            row.addView(b)
        }
        col.addView(row)
        col.addView(label("Vazgeç", 22f).apply {
            setPadding(0, dp(24), 0, dp(12))
            setOnClickListener { leave() }
        })
        handler.post(tick)
    }

    private fun proceed(minutes: Int) {
        val now = System.currentTimeMillis()
        Db.setSession(pkg, now, now + minutes * 60_000L)
        Db.incOpen(pkg)
        Apps.start(this, key, pkg)
        finish()
    }

    private fun leave() {
        goHome()
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = leave()
}
