package com.humam.sade

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Kısa video (Reels, Shorts, TikTok) algılama.
 * Yöntem: kaydırılan bölümün ekran adı (ör. YouTube "reel_recycler", Instagram "clips_viewer…") ve
 * ekranın neredeyse tamamını kaplaması. TikTok baştan sona kısa video olduğu için yalnızca boyuta bakılır.
 * Uygulamalar güncellenip iç adları değiştirirse algılama durabilir; bu yüzden ad listesi geniş tutuldu.
 */
object Reels {
    private val TIKTOK = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")
    val PKGS = setOf(
        "com.instagram.android", "com.instagram.lite",
        "com.google.android.youtube", "app.revanced.android.youtube",
        "com.facebook.katana", "com.facebook.lite",
        "com.snapchat.android"
    ) + TIKTOK

    /** Gerekli ama kısa videoya karşı korunan uygulamalar (serbest zaman dışında uyarı) */
    fun strict(): Set<String> = Db.flagStr("reelsStrict").split(',').filter { it.isNotEmpty() }.toSet()
    fun setStrict(pkg: String, on: Boolean) = Db.setFlagStr("reelsStrict", (if (on) strict() + pkg else strict() - pkg).joinToString(","))

    private val KEYS = listOf("reel", "clips", "shorts", "short_video", "fullscreen_video", "spotlight")

    fun isShort(pkg: String, src: AccessibilityNodeInfo, h: Int, screenH: Int): Boolean {
        if (screenH <= 0 || h < screenH * 0.6) return false
        if (pkg in TIKTOK) return true
        if (hasKey(src.viewIdResourceName)) return true
        // birkaç üst katmana bak
        var n: AccessibilityNodeInfo? = src.parent
        var depth = 0
        while (n != null && depth < 4) {
            val hit = hasKey(n.viewIdResourceName)
            val up = n.parent
            if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") n.recycle()
            if (hit) { if (up != null && Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") up.recycle(); return true }
            n = up; depth++
        }
        if (n != null && Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") n.recycle()
        return false
    }

    private fun hasKey(id: String?): Boolean {
        if (id.isNullOrEmpty()) return false
        val s = id.substringAfter(":id/").lowercase()
        return KEYS.any { s.contains(it) }
    }

    private val ADVICE = listOf(
        "«İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit.» (Buhârî, Rikâk 1)",
        "«Kişinin, kendisini ilgilendirmeyen şeyi terk etmesi, Müslümanlığının güzelliğindendir.» (Tirmizî, Zühd 11)",
        "Kısa videolar dikkati parça parça alır; bir saatlik iş, on dakikalık kaydırmadan sonra iki saate uzar.",
        "Vakit sermayedir. Sermayeyi kimin harcadığına sen karar ver."
    )

    fun advice(work: Boolean): String {
        val head = if (work) "Bu uygulamayı iş/ders için açmıştın, kısa videolara kaydın." else "Odak zamanında kısa videolara kaydın."
        return head + "\n\n" + ADVICE[(System.currentTimeMillis() / 60_000L % ADVICE.size).toInt()]
    }

    /** Son n günde toplam kısa video ve alt kayıtlar */
    fun sum(field: String, days: Int): Int {
        var t = 0
        val c = java.util.Calendar.getInstance()
        val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        repeat(days) { t += Db.logDay(f.format(c.time)).optInt(field); c.add(java.util.Calendar.DAY_OF_MONTH, -1) }
        return t
    }

    fun today(): Int = Db.logDay(Db.today()).optInt("reels")

    /** Son n günde en çok kısa video izlenen uygulama */
    fun topApp(days: Int): Pair<String, Int>? {
        val m = HashMap<String, Int>()
        val c = java.util.Calendar.getInstance()
        val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        repeat(days) {
            val d = Db.logDay(f.format(c.time))
            for (k in d.keys()) if (k.startsWith("rl:")) m[k.removePrefix("rl:")] = (m[k.removePrefix("rl:")] ?: 0) + d.optInt(k)
            c.add(java.util.Calendar.DAY_OF_MONTH, -1)
        }
        return m.maxByOrNull { it.value }?.toPair()
    }
}
