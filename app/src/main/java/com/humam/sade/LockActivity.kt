package com.humam.sade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Son uygulamalarda kilitlenecek kart. Ana ekran son uygulamalarda görünmez (kilitlenemez);
 * bu ayrı görev görünür ve kilitlendiğinde telefon "Tümünü temizle"de uygulamayı (ana ekranı da) kapatmaz.
 * "Yaptım" deyince görev kapanmaz, arkaya alınır: kart son uygulamalarda kalır.
 */
class LockActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(28), dp(40), dp(28), dp(40)) }
        col.addView(label("Bu kartı kilitle", 28f).apply { typeface = Look.thin; setPadding(0, 0, 0, dp(16)) })
        val xi = Perms.isXiaomi()
        val steps = if (xi) listOf(
            "Son uygulamalar tuşuna bas (kare tuş ya da alttan yukarı kaydırıp bekle).",
            "\"Sadece Telefon\" kartını basılı tut ya da aşağı çek.",
            "Kilit simgesine dokun. Kartın üstünde küçük bir kilit görünür.",
            "Sonra bu ekrana dönüp \"Yaptım\"a bas.")
        else listOf(
            "Son uygulamalar tuşuna bas.",
            "\"Sadece Telefon\" kartının simgesine ya da kartın kendisine basılı tut.",
            "\"Kilitle\", \"Açık tut\" ya da benzeri bir seçenek varsa seç.",
            "Sonra bu ekrana dönüp \"Yaptım\"a bas.")
        steps.forEachIndexed { i, s -> col.addView(label("${i + 1}.  $s", 17f).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(6), 0, dp(6)) }) }
        col.addView(label("Bu kart son uygulamalarda kalmalı; kapatma. Kilitli kart, \"Tümünü temizle\"de Sadece Telefon'un ve ana ekranın kapanmasını önler.", 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(16), 0, dp(20)) })
        col.addView(label("Yaptım", 20f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { buzz(); Db.setFlag("recentLock", true); toast("Tamam"); moveTaskToBack(true) }
        })
        col.addView(label("Telefonumda kilit yok", 16f, Look.gray).apply {
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener { Db.setFlag("recentLock", true); finishAndRemoveTask() }
        })
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(col) })
    }

    companion object {
        fun open(ctx: Context) = ctx.startActivity(Intent(ctx, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }
}
