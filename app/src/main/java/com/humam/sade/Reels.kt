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
        "com.snapchat.android",
        "com.twitter.android", "com.twitter.android.lite"
    ) + TIKTOK

    /** Gerekli ama kısa videoya karşı korunan uygulamalar (serbest zaman dışında uyarı) */
    fun strict(): Set<String> = Db.flagStr("reelsStrict").split(',').filter { it.isNotEmpty() }.toSet()
    fun setStrict(pkg: String, on: Boolean) = Db.setFlagStr("reelsStrict", (if (on) strict() + pkg else strict() - pkg).joinToString(","))

    /**
     * Uygulamaya göre kısa video bölümünün iç adları. Dikkat: Instagram'da "reel" hikâyeler (story) demektir;
     * Instagram Reels'in iç adı "clips".
     */
    /** Kaydırması dinlenen uygulamalar (YouTube'un farklı paketleri dahil) */
    fun watched(pkg: String) = pkg in PKGS || (pkg.contains("youtube") && !Auto.muzik(pkg))

    private fun keys(pkg: String): List<String> = when {
        pkg.startsWith("com.twitter") -> listOf("videotab", "immersive", "video_player")
        pkg.startsWith("com.instagram") -> listOf("clips")
        pkg.contains("youtube") -> listOf("reel", "shorts")
        pkg.startsWith("com.facebook") -> listOf("reel", "short", "fb_shorts")
        pkg == "com.snapchat.android" -> listOf("spotlight")
        else -> listOf("reel", "clips", "shorts")
    }

    /** Uygulama başına son görülen kaydırma (Ayarlar'daki test satırı için) */
    val diags = java.util.concurrent.ConcurrentHashMap<String, String>()
    var diag: String
        get() = diags.values.joinToString("\n")
        set(v) { }
    private fun app(pkg: String) = when {
        pkg.startsWith("com.instagram") -> "Instagram"; pkg.contains("youtube") -> "YouTube"; pkg.startsWith("com.facebook") -> "Facebook"
        pkg.startsWith("com.twitter") -> "X"; pkg == "com.snapchat.android" -> "Snapchat"; pkg in TIKTOK -> "TikTok"; else -> pkg.substringAfterLast('.')
    }

    /**
     * YouTube Shorts sayfası: Shorts listesi (reel_recycler) görünür ve ekranın çoğunu kaplıyorsa,
     * ekranı en çok kaplayan sayfanın liste sırası (rowIndex). Sıra yoksa o sayfadaki yazılar.
     * null = Shorts ekranında değil (uzun video, ana sayfa…).
     */
    class YtPage(val index: Int, val sig: Set<String>, val list: Int = 0)

    fun youtubePage(pkg: String, root: AccessibilityNodeInfo, screenH: Int): YtPage? {
        val list = runCatching { root.findAccessibilityNodeInfosByViewId("$pkg:id/reel_recycler") }.getOrNull().orEmpty()
        val rv = list.firstOrNull { n ->
            val r = android.graphics.Rect(); n.getBoundsInScreen(r)
            n.isVisibleToUser && r.height() >= screenH * 0.6
        }
        if (rv == null) {
            diags["YouTube"] = "YouTube  ·  Shorts değil" + if (list.isNotEmpty()) " (liste arkada, görünmüyor)" else ""
            return null
        }
        // ekranı en çok kaplayan sayfa
        var best: AccessibilityNodeInfo? = null; var bestH = 0
        val r = android.graphics.Rect()
        for (i in 0 until rv.childCount) {
            val c = rv.getChild(i) ?: continue
            c.getBoundsInScreen(r)
            val vis = minOf(r.bottom, screenH) - maxOf(r.top, 0)
            if (c.isVisibleToUser && vis > bestH) { bestH = vis; best = c }
        }
        // ana sayfadan açılan Shorts ile alttaki Shorts sekmesi ayrı listelerdir: her birinin sırası ayrı tutulur
        val listKey = rv.hashCode()
        val page = best ?: run { diags["YouTube"] = "YouTube  ·  SHORTS  ·  sayfa bulunamadı"; return YtPage(-1, emptySet(), listKey) }
        val idx = page.collectionItemInfo?.rowIndex ?: -1
        val sig = HashSet<String>()
        if (idx < 0) {
            // sıra yoksa yalnızca bu sayfanın yazıları (başlık, kanal…): yorumlar, üst çubuk karışmaz
            val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(page); var seen = 0
            while (q.isNotEmpty() && seen < 120) {
                val n = q.removeFirst(); seen++
                for (t in listOf(n.text, n.contentDescription)) t?.toString()?.trim()?.let { if (it.length in 3..80 && !it.any { ch -> ch == ':' } && sig.size < 25) sig += it }
                for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
            }
        }
        diags["YouTube"] = "YouTube  ·  SHORTS  ·  liste ${Integer.toHexString(listKey).takeLast(4)}  ·  " + if (idx >= 0) "sıra $idx" else "sırasız, ${sig.size} yazı"
        return YtPage(idx, sig, listKey)
    }

    class YtScan(val shorts: Boolean, val sig: Set<String>)

    /**
     * YouTube ekran ağacını tarar (en çok 500 öğe): Shorts oynatıcısına ait ad var mı ve ekrandaki kısa yazılar.
     * Yazılar videoya özgüdür (başlık, kanal, beğeni sayısı); büyük kısmı değişince yeni video demektir.
     */
    fun scanYoutube(root: AccessibilityNodeInfo, screenH: Int): YtScan {
        val rect = android.graphics.Rect()
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        val sig = HashSet<String>(); val ids = LinkedHashSet<String>()
        var shorts = false; var seen = 0
        while (q.isNotEmpty() && seen < 500) {
            val n = q.removeFirst(); seen++
            val id = n.viewIdResourceName?.substringAfter(":id/")?.lowercase()
            if (id != null) { if (ids.size < 8 && (id.contains("reel") || id.contains("short"))) ids += id; if ((id.contains("reel") || id.contains("shorts")) && !shorts) {
                // ana sayfadaki Shorts rafı sayılmasın: oynatıcı ekranın çoğunu kaplamalı
                n.getBoundsInScreen(rect); if (rect.height() >= screenH * 0.6) shorts = true
            } }
            for (t in listOf(n.text, n.contentDescription)) t?.toString()?.trim()?.let { if (it.length in 2..80 && sig.size < 40) sig += it }
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
            if (n !== root && Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") n.recycle()
        }
        diags["YouTube"] = "YouTube  ·  ${if (shorts) "SHORTS EKRANI" else "Shorts değil"}  ·  $seen öğe\n" + ids.joinToString(" › ").ifEmpty { "ad yok" }
        return YtScan(shorts, sig)
    }

    /** YouTube Shorts oynatıcısının ekranda olup olmadığı (kaydırılan liste adsızsa) */
    private val YT_IDS = listOf("reel_recycler", "reel_player_page_container", "reel_watch_player", "reel_progress_bar", "shorts_player_container", "reel_time_bar")
    fun youtubeShorts(pkg: String, root: AccessibilityNodeInfo?): Boolean {
        root ?: return false
        for (id in YT_IDS) {
            val found = runCatching { root.findAccessibilityNodeInfosByViewId("$pkg:id/$id") }.getOrNull()
            if (!found.isNullOrEmpty()) {
                if (Build.VERSION.SDK_INT < 33) found.forEach { @Suppress("DEPRECATION") it.recycle() }
                return true
            }
        }
        return false
    }

    /**
     * Kaydırılan bölüm kısa video mu?
     * 1) İç ad eşleşmesi (en güvenilir; içerik okuma izni gerekir)
     * 2) Yedek: ekranın tamamını kaplayan listede aynı anda tek öğe görünüyor (tam ekran video sayfası)
     */
    fun isShort(pkg: String, src: AccessibilityNodeInfo?, h: Int, screenH: Int, from: Int, to: Int, extra: Boolean = false): Boolean {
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
        if (extra) hit = true
        val single = from >= 0 && to == from
        val short = when {
            pkg in TIKTOK -> full
            hit -> full
            // iç ad yoksa: tam ekran ve tek öğe (Instagram'da hikâyeler de tek öğe olduğu için yalnızca adla)
            !pkg.startsWith("com.instagram") && single && full -> true
            else -> false
        }
        diags[app(pkg)] = "${app(pkg)}  ·  ${if (short) "KISA VİDEO" else "değil"}  ·  boy %${if (screenH > 0) h * 100 / screenH else 0}  ·  öğe $from–$to\n" +
            (if (src == null) "içerik okunamıyor: erişilebilirlik iznini kapatıp aç" else ids.joinToString(" › ").ifEmpty { "ad yok" })
        return short
    }

    private fun hasKey(pkg: String, id: String?, seen: MutableList<String>): Boolean {
        if (id.isNullOrEmpty()) return false
        val s = id.substringAfter(":id/").lowercase()
        if (seen.size < 4) seen += s
        return keys(pkg).any { s.contains(it) }.also { if (it) sonAd = id }
    }
    /** Son tanınan kısa video bölümünün tam adı: ekranda durup durmadığı bununla sorulur */
    var sonAd: String? = null
        private set

    /** Kısa video bölümü şu an ekranda mı; bilinemiyorsa null */
    fun ekranda(pkg: String, root: AccessibilityNodeInfo?, ad: String, screenH: Int): Boolean? {
        if (root == null || ad.isEmpty() || root.packageName?.toString() != pkg) return null
        return runCatching { root.findAccessibilityNodeInfosByViewId(ad).orEmpty().any { n -> val r = android.graphics.Rect(); n.getBoundsInScreen(r); n.isVisibleToUser && r.height() >= screenH * 0.6 } }.getOrNull()
    }

    /**
     * Akışta mı, dışında mı (medyacının Reels geri sayımı). İki kaynak: kaydırılan video ve birkaç saniyede bir ekrana bakış.
     * Ekranda bir kez olsun görülmüşse "yok" cevabına güvenilir ve iki bakışta kapanır; görülemiyorsa son işaretten [Medya.TEK] sonra kapanır.
     * Dönen değer: hesaba yazılacak süre (ms).
     */
    class Iz {
        var acik = false; private set
        private var at = 0L; private var son = 0L; private var yok = 0; private var gordu = false
        fun gecen(now: Long): Long = if (acik) (now - at).coerceIn(0L, Medya.TEK) else 0L
        fun video(now: Long): Long { val ms = gecen(now); acik = true; at = now; son = now; yok = 0; return ms }
        /** hemen: süre dolmak üzere, bekletmeden yaz; yoksa [YAZ] aralıkla yazılır (her bakışta kayıt yazmak pil harcar) */
        fun bak(now: Long, gorunur: Boolean?, hemen: Boolean = false): Long = when {
            gorunur == true -> { gordu = true; if (!acik || hemen || now - at >= YAZ) video(now) else { son = now; yok = 0; 0L } }
            !acik -> 0L
            gorunur == false && gordu -> if (++yok >= 2) kapat(son) else 0L       // yalnız ekranda görüldüğü ana kadar
            now - at >= Medya.TEK -> kapat(now)
            else -> 0L
        }
        fun kapat(now: Long): Long { val ms = gecen(now); acik = false; yok = 0; return ms }
        companion object { const val YAZ = 15_000L }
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
    /** Bugün görülen bütün kısa videolar (iş için olanlar dahil): ekrandaki yuvarlak sayaç */
    fun toplam(): Int = Db.logDay(Db.today()).let { it.optInt("reels") + it.optInt("reelsIs") }

    /** Bir videoda geçen süre: günün toplamına ve ölçülen video sayısına yazılır (tek videoya en çok [Medya.TEK]) */
    fun sureYaz(gap: Long) { val ms = gap.coerceIn(0L, Medya.TEK).toInt(); if (ms > 0) { Db.logAdd("reelsMs", ms); Db.logInc("reelsOlc") } }
    /** Günün kaydından: görülen video sayısı */
    fun adet(log: org.json.JSONObject): Int = log.optInt("reels") + log.optInt("reelsIs")
    /** Günün kaydından: Reels'te geçen süre (ms). Ölçüm yoksa (eski günler) video başına 20 sn sayılır. */
    fun sureMs(log: org.json.JSONObject): Long { val n = adet(log).toLong(); val o = log.optInt("reelsOlc"); val ms = log.optLong("reelsMs")
        return if (o <= 0) n * 20_000L else ms + (n - o).coerceAtLeast(0L) * minOf(ms / o, 20_000L) }

    /** Son 10 videonun ortalaması 3 saniyenin altındaysa: hızlı kaydırıyor */
    fun hizli(son: List<Long>): Boolean = son.size >= 10 && son.takeLast(10).average() < 3000.0
    /** Her 20 videoda bir soru; 60'ta düğmeli kart */
    fun soru(n: Int, work: Boolean): String? = if (n <= 0 || n % 20 != 0) null else "$n Reels oldu. " + when { work && n % 40 == 0 -> "İşin bitti mi?"; work -> "Aradığını buldun mu?"; n % 40 == 0 -> "Hâlâ izlemek istiyor musun?"; else -> "Ne arıyordun?" }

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
