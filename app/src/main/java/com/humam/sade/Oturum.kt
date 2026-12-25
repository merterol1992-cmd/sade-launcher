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
    fun risky(pkg: String): Boolean = Smart.neededNow(pkg) && distracting(pkg)

    // ---------------------------------------------------------------- "gerekli mi?" önerisi

    private fun naRead(pkg: String): org.json.JSONObject = runCatching { org.json.JSONObject(Db.flagStr("na_$pkg")) }.getOrDefault(org.json.JSONObject())
    private fun naAdd(pkg: String, idx: Int) {
        val o = naRead(pkg); val k = Db.today()
        val a = o.optJSONArray(k) ?: org.json.JSONArray().put(0).put(0)
        a.put(idx, a.optInt(idx) + 1); o.put(k, a)
        // yalnız son 7 gün
        val keep = o.keys().asSequence().toList().sorted().takeLast(7).toSet()
        o.keys().asSequence().toList().filter { it !in keep }.forEach { o.remove(it) }
        Db.setFlagStr("na_$pkg", o.toString())
    }
    /** Bekleme ekranı gösterildi */
    fun naOpen(pkg: String) = naAdd(pkg, 0)
    /** Bekleme ekranında iş/ders niyeti seçildi */
    fun naWork(pkg: String) = naAdd(pkg, 1)

    /**
     * Sık iş için açılan, dikkat dağıtıcı olmayan uygulama: "gerekli işaretleyeyim mi?" (bir kez; hayır denirse bir daha sorulmaz).
     * Son 7 günde en az 3 ayrı gün, 5+ açılış ve açılışların en az yarısında iş/ders niyeti.
     */
    fun suggestNeeded(pkg: String): Boolean {
        // Kararlı'da gerekli eklemek gevşetmedir (24 saat kuralı): öneri yok; Akıllı planlamadan eklenir
        if (distracting(pkg) || niyet(pkg) || runCatching { pkg in Smart.profile.needed }.getOrDefault(false) || Db.flag("naNo_$pkg") || Db.pinOn || Kapi.tempo == 2) return false
        val o = naRead(pkg)
        var days = 0; var opens = 0; var work = 0
        for (k in o.keys()) { val a = o.optJSONArray(k) ?: continue; if (a.optInt(0) > 0) days++; opens += a.optInt(0); work += a.optInt(1) }
        return days >= 3 && opens >= 5 && work * 2 >= opens
    }
    fun markNeeded(pkg: String) { Smart.profile = Smart.profile.also { it.needed.add(pkg) }; Db.logInc("naYes") }
    fun declineNeeded(pkg: String) { Db.setFlag("naNo_$pkg", true); Db.logInc("naNo") }

    /** Niyet ekranı: gerekli işaretlenen her uygulama ve yapay zekâ uygulamaları (bekleme yerine "işim var / bakıp çıkacağım") */
    fun niyet(pkg: String): Boolean = Smart.neededNow(pkg) || Plansiz.bekler(pkg) ||
        (Auto.kindOf(pkg) == Auto.AI && !Db.pinOn)     // veli PIN'i açıkken yapay zekâ da velinin kuralına bağlı (gerekli seçilmedikçe)

    /** Niyet ekranı şu an geçerli mi: namaz ve sessizlikte yok; uykuda dikkat dağıtıcı gerekliler (YouTube gibi) olağan kurala bağlı */
    fun niyetNow(pkg: String): Boolean {
        if (Vicdan.tam) return false
        if (!niyet(pkg)) return false
        val m = Policy.current().mode
        if (m.id == Db.PRAYER_MODE || m.id == Db.SILENCE_MODE) return false
        if (Policy.isSleep(m) && distracting(pkg)) return false
        return true
    }

    /** Şu an kısıtlı bir saat mi (odak, iş/ders, sabah, yatmadan önce; serbest saat değil)? */
    fun focusNow(): Boolean {
        if (Vicdan.tam) return false
        val m = Policy.current().mode
        return m.id != 0 && (m.block.isNotEmpty() || m.friction.isNotEmpty())
    }

    /** Uyku, namaz ve sessizlikte akıllı oturum yok: olağan kurallar geçerli. */
    fun strictNow(): Boolean {
        if (Vicdan.tam) return false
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

    /** "Bir bakıp çıkacağım": 5 dk, kapalı saatte de geçer */
    fun bak(pkg: String, minutes: Int) = Db.setFlagStr("bak_$pkg", (System.currentTimeMillis() + minutes * 60_000L).toString())
    fun bakista(pkg: String, now: Long): Boolean = (Db.flagStr("bak_$pkg").toLongOrNull() ?: 0L) > now

    fun isLight(pkg: String): Boolean = Db.flag("lt_$pkg")
    fun checkins(pkg: String): Int = Db.flagInt("ltc_$pkg")

    /** Akıllı oturumu başlatır. link: başka uygulamadaki bağlantıdan açıldı. */
    fun start(pkg: String, minutes0: Int, work: Boolean, link: Boolean, resume: Boolean = true): Int {
        val now = System.currentTimeMillis()
        // kapatıp yeniden açmak süreyi yenilemez: aynı niyetle önceki oturumun kalanı kadar (gerekli iş uygulamalarında yok)
        val minutes = (if (resume) resumeLeft(pkg, work) else null)?.let { minOf(minutes0, it) } ?: minutes0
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
        return minutes
    }

    /** Çıkılmış ama süresi dolmamış aynı niyetli oturumun kalan dakikası (yoksa null) */
    fun resumeLeft(pkg: String, work: Boolean): Int? {
        val now = System.currentTimeMillis(); val end = Db.sessionEnd(pkg)
        if (end <= now + 30_000L || Db.sessionLeft(pkg) <= 0) return null
        if (Db.flag("ltw_$pkg") != work) return null
        return ((end - now) / 60_000L + 1).toInt()
    }

    /** Bağlantıdan açılış yeniden başlatılabilir mi? WhatsApp ↔ YouTube gidip gelerek süre sıfırlanmasın. */
    fun linkAllowed(pkg: String): Boolean {
        val last = Db.flagStr("ltAt_$pkg").toLongOrNull() ?: 0L
        return System.currentTimeMillis() - last > 15 * 60_000L
    }

    /** Yoklamada "Devam": kısa bir uzatma (15 dk ya da T'nin yarısı) */
    fun onContinue(pkg: String, gece: Int = 0): Int {
        val now = System.currentTimeMillis()
        val ext = if (gece > 0) gece else maxOf(10, minOf(15, tFor(pkg) / 2))
        val work = Db.flag("ltw_$pkg")
        Db.setSession(pkg, Db.sessionStart(pkg).takeIf { it > 0 } ?: now, now + ext * 60_000L)
        Db.setWork(pkg, work)
        if (work) { Db.addWorkSession(pkg, now, now + ext * 60_000L); Db.logAdd("workmin", ext) }
        Db.setFlagInt("ltc_$pkg", checkins(pkg) + 1)
        Db.logInc("ltDevam")
        if (gece == 0) learn(pkg, 'd')      // gece uzatmaları gündüzkü süreyi kısaltmasın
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

    /** Site → aynı işi gören uygulama ve tür. Uygulaması olmayanlar için "web.<tür>" (kuralı türünden). */
    private val SITES = listOf(
        Triple("youtube.com", "com.google.android.youtube", Auto.VIDEO), Triple("youtu.be", "com.google.android.youtube", Auto.VIDEO),
        Triple("instagram.com", "com.instagram.android", Auto.SOCIAL), Triple("tiktok.com", "com.zhiliaoapp.musically", Auto.VIDEO),
        Triple("facebook.com", "com.facebook.katana", Auto.SOCIAL), Triple("fb.com", "com.facebook.katana", Auto.SOCIAL),
        Triple("x.com", "com.twitter.android", Auto.SOCIAL), Triple("twitter.com", "com.twitter.android", Auto.SOCIAL),
        Triple("reddit.com", "com.reddit.frontpage", Auto.SOCIAL), Triple("snapchat.com", "com.snapchat.android", Auto.SOCIAL),
        Triple("pinterest.com", "com.pinterest", Auto.SOCIAL), Triple("threads.net", "com.instagram.barcelona", Auto.SOCIAL),
        Triple("tumblr.com", "web.social", Auto.SOCIAL), Triple("9gag.com", "web.social", Auto.SOCIAL), Triple("eksisozluk.com", "web.social", Auto.SOCIAL),
        Triple("twitch.tv", "tv.twitch.android.app", Auto.VIDEO), Triple("kick.com", "web.video", Auto.VIDEO),
        Triple("netflix.com", "com.netflix.mediaclient", Auto.VIDEO), Triple("dailymotion.com", "com.dailymotion.dailymotion", Auto.VIDEO),
        Triple("disneyplus.com", "com.disney.disneyplus", Auto.VIDEO), Triple("primevideo.com", "web.video", Auto.VIDEO),
        Triple("poki.com", "web.game", Auto.GAME), Triple("crazygames.com", "web.game", Auto.GAME), Triple("miniclip.com", "web.game", Auto.GAME),
        Triple("y8.com", "web.game", Auto.GAME), Triple("friv.com", "web.game", Auto.GAME), Triple("kizi.com", "web.game", Auto.GAME),
        Triple("coolmathgames.com", "web.game", Auto.GAME), Triple("armorgames.com", "web.game", Auto.GAME), Triple("kongregate.com", "web.game", Auto.GAME),
        Triple("agame.com", "web.game", Auto.GAME), Triple("silvergames.com", "web.game", Auto.GAME), Triple("gamezop.com", "web.game", Auto.GAME),
        Triple("oyunskor.com", "web.game", Auto.GAME), Triple("oyunu.com.tr", "web.game", Auto.GAME), Triple("kraloyun.com", "web.game", Auto.GAME),
        Triple("chess.com", "web.game", Auto.GAME), Triple("lichess.org", "web.game", Auto.GAME), Triple("slither.io", "web.game", Auto.GAME),
        Triple("krunker.io", "web.game", Auto.GAME), Triple("agar.io", "web.game", Auto.GAME)
    )

    class Site(val host: String, val app: String, val kind: Int, val short: Boolean)

    /** Adres çubuğundaki metinden site; eşleşmezse null. short: kısa video yolu (/shorts, /reels, tiktok) */
    fun site(urlText: String): Site? {
        val t = urlText.trim().lowercase().removePrefix("https://").removePrefix("http://")
        val host = t.substringBefore('/').substringBefore('?').removePrefix("www.").removePrefix("m.")
        if (host.isEmpty() || ' ' in host || '.' !in host) return null
        val hit = SITES.firstOrNull { (d, _, _) -> host == d || host.endsWith(".$d") } ?: return null
        val path = t.substringAfter('/', "")
        val short = hit.second == "com.zhiliaoapp.musically" || path.startsWith("shorts") || path.startsWith("reel") || path.startsWith("reels")
        return Site(hit.first, hit.second, hit.third, short)
    }

    /** Bugün bu uygulamanın sitesinde geçen süre (iş/ders hariç) */
    fun webMs(app: String): Long = Db.logDay(Db.today()).optLong("wms:$app") * 1000L
    fun addWeb(app: String, sec: Int) { if (sec > 0) Db.logAdd("wms:$app", sec) }

    /** Bugün bir türdeki sitelerde geçen süre */
    fun webKindMs(kind: Int): Long {
        val o = Db.logDay(Db.today()); var sum = 0L
        for (k in o.keys()) if (k.startsWith("wms:")) {
            val app = k.removePrefix("wms:")
            val kk = when (app) { "web.game" -> Auto.GAME; "web.social" -> Auto.SOCIAL; "web.video" -> Auto.VIDEO; else -> Auto.kindOf(app) }
            if (kk == kind) sum += o.optLong(k) * 1000L
        }
        return sum
    }

    // ---------------------------------------------------------------- tanınmayan tarayıcı

    /** Web bağlantısı açabilse de tarayıcı sayılmayanlar: Google uygulaması arama içindir, sonuçları Chrome'da açar. */
    private val NOT_BROWSERS = setOf(
        "com.google.android.googlequicksearchbox", "com.google.android.apps.searchlite",
        "com.google.android.gm", "com.google.android.apps.docs", "com.google.android.apps.maps"
    )

    internal var browserSet: Set<String>? = null
    /** Hangi uygulama listesiyle bulundu: yeni yüklenen tarayıcı da hemen tanınsın */
    internal var browserFor: Any? = null
    fun browserMi(pkg: String): Boolean = pkg in URL_BAR || browserSet?.contains(pkg) == true
    /** Web bağlantılarını açabilen bütün uygulamalar (gerçek tarayıcılar) */
    fun browsers(ctx: android.content.Context): Set<String> {
        val c = Apps.cache
        browserSet?.let { if (browserFor === c) return it }
        // liste her açılışta yenilenir; uygulamalar aynıysa sisteme yeniden sorulmaz
        val iz = c.map { it.pkg }.toSet().hashCode()
        browserSet?.let { if (iz == browserIz) { browserFor = c; return it } }
        val s = runCatching {
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))
                .addCategory(android.content.Intent.CATEGORY_BROWSABLE)
            ctx.packageManager.queryIntentActivities(i, android.content.pm.PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
                .filter { it != ctx.packageName && it !in NOT_BROWSERS && !Auto.bilinen(it) }.toSet()
        }.getOrDefault(emptySet())
        browserSet = s; browserFor = c; browserIz = iz
        return s
    }
    private var browserIz = 0

    /** Sitesini okuyamadığımız tarayıcı */
    fun unknownBrowser(ctx: android.content.Context, pkg: String): Boolean = pkg !in URL_BAR && pkg in browsers(ctx)

    fun needed(pkg: String): Boolean = Smart.neededNow(pkg)

    /** Haftalık değerlendirme için özet */
    fun weekly(): JSONObject = JSONObject()
        .put("link", Reels.sum("linkOpen", 7)).put("light", Reels.sum("lightOpen", 7))
        .put("devam", Reels.sum("ltDevam", 7)).put("bitir", Reels.sum("ltBitir", 7))
        .put("sure", Reels.sum("ltSure", 7)).put("web", Reels.sum("webKick", 7)).put("webCard", Reels.sum("webCard", 7))
}
