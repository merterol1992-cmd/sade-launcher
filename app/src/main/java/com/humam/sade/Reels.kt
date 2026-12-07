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

    /**
     * Uygulamaya göre kısa video bölümünün iç adları. Dikkat: Instagram'da "reel" hikâyeler (story) demektir;
     * Instagram Reels'in iç adı "clips".
     */
    private fun keys(pkg: String): List<String> = when {
        pkg.startsWith("com.instagram") -> listOf("clips")
        pkg.contains("youtube") -> listOf("reel", "shorts")
        pkg.startsWith("com.facebook") -> listOf("reel", "short", "fb_shorts")
        pkg == "com.snapchat.android" -> listOf("spotlight")
        else -> listOf("reel", "clips", "shorts")
    }

    /** Son görülen kaydırma (Ayarlar'daki test satırı için) */
    @Volatile var diag = ""

    /**
     * Kaydırılan bölüm kısa video mu?
     * 1) İç ad eşleşmesi (en güvenilir; içerik okuma izni gerekir)
     * 2) Yedek: ekranın tamamını kaplayan listede aynı anda tek öğe görünüyor (tam ekran video sayfası)
     */
    fun isShort(pkg: String, src: AccessibilityNodeInfo?, h: Int, screenH: Int, from: Int, to: Int): Boolean {
        val ids = ArrayList<String>()
        var hit = false
        if (src != null) {
            hit = hasKey(pkg, src.viewIdResourceName, ids)
            var n: AccessibilityNodeInfo? = if (hit) null else src.parent
            var depth = 0
            while (n != null && depth < 5) {
                if (hasKey(pkg, n.viewIdResourceName, ids)) hit = true
                val up = if (hit) null else n.parent
                if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") n.recycle()
                n = up; depth++
            }
        }
        val full = screenH > 0 && h >= screenH * 0.6
        val single = from >= 0 && to == from
        val short = when {
            pkg in TIKTOK -> full
            hit -> full
            // iç ad yoksa: tam ekran ve tek öğe (Instagram'da hikâyeler de tek öğe olduğu için yalnızca adla)
            !pkg.startsWith("com.instagram") && single && full -> true
            else -> false
        }
        diag = "${pkg.substringAfterLast('.')}  ·  ${if (short) "KISA VİDEO" else "değil"}  ·  boy %${if (screenH > 0) h * 100 / screenH else 0}  ·  öğe $from–$to\n" +
            (if (src == null) "içerik okunamıyor: erişilebilirlik iznini kapatıp aç" else ids.joinToString(" › ").ifEmpty { "ad yok" })
        return short
    }

    private fun hasKey(pkg: String, id: String?, seen: MutableList<String>): Boolean {
        if (id.isNullOrEmpty()) return false
        val s = id.substringAfter(":id/").lowercase()
        if (seen.size < 4) seen += s
        return keys(pkg).any { s.contains(it) }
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
