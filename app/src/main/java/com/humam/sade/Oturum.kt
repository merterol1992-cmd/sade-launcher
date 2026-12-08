package com.humam.sade

import org.json.JSONObject

/**
 * Akıllı oturum: "gerekli" işaretlenen ama dikkat dağıtan uygulamalar (YouTube, Instagram, tarayıcı…).
 *
 * Araştırmaya dayalı ilkeler:
 *  - Girişte asıl etkili olan uzun bekleme değil, vazgeçme seçeneği (one sec, PNAS 2023) → tek dokunuşla niyet, geri sayım yok.
 *  - Başka bir uygulamadaki bağlantıdan açılış amaçlıdır (Lukoff, CHI 2021) → hiç sorulmaz, sessizce süre tutulur.
 *  - Asıl müdahale oturumun ortasında: kişiye özel T dakikada "hâlâ işin için mi?" yoklaması (Wellspent, JMIR 2026).
 *  - Sert kilit kızdırır ve hedef gevşetilir (GoalKeeper, 2019) → kademeli: iki yoklama, sonra normal bekleme ekranı.
 *  - T, yoklama cevaplarından öğrenilir; söz seçimi Koç'un etkinlik öğrenmesine bağlıdır.
 * Hepsi telefonda; hiçbir şey dışarı gitmez.
 */
object Oturum {

    val BROWSERS = setOf(
        "com.android.chrome", "org.mozilla.firefox", "com.microsoft.emmx", "com.brave.browser",
        "com.opera.browser", "com.sec.android.app.sbrowser", "com.chrome.beta", "com.kiwibrowser.browser"
    )

    private fun distracting(pkg: String): Boolean = Auto.kindOf(pkg).let { it == Auto.SOCIAL || it == Auto.VIDEO || it == Auto.GAME }

    /** Gerekli işaretli ve dikkat dağıtıcı (akıllı oturumla açılır). */
    fun risky(pkg: String): Boolean = runCatching { pkg in Smart.profile.needed }.getOrDefault(false) && distracting(pkg)

    /** Şu an kısıtlı bir saat mi (odak, iş/ders, sabah, yatmadan önce; serbest saat değil)? */
    fun focusNow(): Boolean {
        val m = Policy.current().mode
        return m.id != 0 && (m.block.isNotEmpty() || m.friction.isNotEmpty())
    }

    /** Uyku, namaz ve sessizlikte akıllı oturum yok: olağan kurallar geçerli. */
    fun strictNow(): Boolean {
        val m = Policy.current().mode
        return Policy.isSleep(m) || m.id == Db.PRAYER_MODE || m.id == Db.SILENCE_MODE
    }

    /** Kişinin "işim genelde şu kadar sürer" cevabı (varsayılan 30 dk) */
    fun seed(): Int = Db.flagInt("ntT").takeIf { it > 0 } ?: 30

    /** Bu uygulamada ilk yoklamaya kadar süre: cevap + öğrenilen düzeltme; odak saatinde üçte iki. */
    fun tFor(pkg: String, focus: Boolean = focusNow()): Int {
        val base = (seed() + Db.flagInt("ntAdj_$pkg")).coerceIn(10, 60)
        return if (focus) maxOf(10, base * 2 / 3) else base
    }

    // ---------------------------------------------------------------- oturum

    fun isLight(pkg: String): Boolean = Db.flag("lt_$pkg")
    fun checkins(pkg: String): Int = Db.flagInt("ltc_$pkg")

    /** Akıllı oturumu başlatır. link: başka uygulamadaki bağlantıdan açıldı. */
    fun start(pkg: String, minutes: Int, work: Boolean, link: Boolean) {
        val now = System.currentTimeMillis()
        Db.closeWorkSession(pkg, now)
        Db.setSession(pkg, now, now + minutes * 60_000L)
        Db.setWork(pkg, work)
        if (work) { Db.addWorkSession(pkg, now, now + minutes * 60_000L); Db.logAdd("workmin", minutes) }
        Db.setFlag("lt_$pkg", true)
        Db.setFlag("ltw_$pkg", work)
        Db.setFlagInt("ltc_$pkg", 0)
        Db.setFlagStr("ltAt_$pkg", now.toString())
        Db.logInc(if (link) "linkOpen" else "lightOpen")
        Db.incOpen(pkg); Db.logInc("open")
    }

    /** Bağlantıdan açılış yeniden başlatılabilir mi? WhatsApp ↔ YouTube gidip gelerek süre sıfırlanmasın. */
    fun linkAllowed(pkg: String): Boolean {
        val last = Db.flagStr("ltAt_$pkg").toLongOrNull() ?: 0L
        return System.currentTimeMillis() - last > 15 * 60_000L
    }

    /** Yoklamada "Devam": kısa bir uzatma (15 dk ya da T'nin yarısı) */
    fun onContinue(pkg: String): Int {
        val now = System.currentTimeMillis()
        val ext = maxOf(10, minOf(15, tFor(pkg) / 2))
        val work = Db.flag("ltw_$pkg")
        Db.setSession(pkg, Db.sessionStart(pkg).takeIf { it > 0 } ?: now, now + ext * 60_000L)
        Db.setWork(pkg, work)
        if (work) { Db.addWorkSession(pkg, now, now + ext * 60_000L); Db.logAdd("workmin", ext) }
        Db.setFlagInt("ltc_$pkg", checkins(pkg) + 1)
        Db.logInc("ltDevam")
        learn(pkg, 'd')
        return ext
    }

    /** Yoklamada "Bitir" */
    fun onEnd(pkg: String) {
        val now = System.currentTimeMillis()
        Db.closeWorkSession(pkg, now)
        Db.setSession(pkg, now - 1, now - 1)
        Db.setFlag("lt_$pkg", false)
        Db.logInc("ltBitir")
        learn(pkg, 'b')
    }

    /** Yoklamalar bitti ya da cevap gelmedi: olağan bekleme ekranına geçilir. */
    fun expire(pkg: String) {
        Db.setFlag("lt_$pkg", false)
        Db.logInc("ltSure")
    }

    /**
     * Öğrenme: son 10 yoklamanın 6'sında "devam" dendiyse T 5 dk kısalır (yoklama işini bölmüyor, sürükleniyor);
     * 8'inde "bitir" dendiyse ve önceden kısalmışsa 5 dk geri uzar. En az 10 dk.
     */
    private fun learn(pkg: String, c: Char) {
        val h = (Db.flagStr("ltH_$pkg") + c).takeLast(10)
        Db.setFlagStr("ltH_$pkg", h)
        if (h.length < 10) return
        val adj = Db.flagInt("ntAdj_$pkg")
        val d = h.count { it == 'd' }
        when {
            d >= 6 && seed() + adj > 10 -> { Db.setFlagInt("ntAdj_$pkg", adj - 5); Db.setFlagStr("ltH_$pkg", ""); Db.logInc("ltKisa") }
            d <= 2 && adj < 0 -> { Db.setFlagInt("ntAdj_$pkg", adj + 5); Db.setFlagStr("ltH_$pkg", "") }
        }
    }

    // ---------------------------------------------------------------- tarayıcı

    /** Adres çubuğunun görünüm kimliği (yalnızca site adı okunur) */
    val URL_BAR = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.chrome.beta" to "com.chrome.beta:id/url_bar",
        "com.brave.browser" to "com.brave.browser:id/url_bar",
        "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar",
        "com.kiwibrowser.browser" to "com.kiwibrowser.browser:id/url_bar",
        "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.opera.browser" to "com.opera.browser:id/url_field"
    )

    /** Site → aynı işi gören uygulama (kurallar o uygulamanınkiyle aynı işler) */
    private val SITES = listOf(
        "youtube.com" to "com.google.android.youtube", "youtu.be" to "com.google.android.youtube",
        "instagram.com" to "com.instagram.android", "tiktok.com" to "com.zhiliaoapp.musically",
        "facebook.com" to "com.facebook.katana", "x.com" to "com.twitter.android", "twitter.com" to "com.twitter.android",
        "reddit.com" to "com.reddit.frontpage", "twitch.tv" to "tv.twitch.android.app", "netflix.com" to "com.netflix.mediaclient"
    )

    /** Adres çubuğundaki metinden site; eşleşen uygulama paketi ya da null */
    fun siteApp(urlText: String): Pair<String, String>? {
        val host = urlText.trim().lowercase()
            .removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?').removePrefix("www.").removePrefix("m.")
        if (host.isEmpty() || ' ' in host) return null
        val hit = SITES.firstOrNull { (d, _) -> host == d || host.endsWith(".$d") } ?: return null
        return hit.first to hit.second
    }

    /** Haftalık değerlendirme için özet */
    fun weekly(): JSONObject = JSONObject()
        .put("link", Reels.sum("linkOpen", 7)).put("light", Reels.sum("lightOpen", 7))
        .put("devam", Reels.sum("ltDevam", 7)).put("bitir", Reels.sum("ltBitir", 7))
        .put("sure", Reels.sum("ltSure", 7)).put("web", Reels.sum("webKick", 7))
}
