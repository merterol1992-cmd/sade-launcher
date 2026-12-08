package com.humam.sade

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * Odak servisi — uygulamanın kalbi. Erişilebilirlik ayarından açılır.
 * Yalnızca hangi uygulamanın önde olduğuna bakar, ekran içeriğini okumaz.
 *
 *  - Engelli / limiti dolmuş uygulama öne gelirse ana ekrana döner, engel ekranını gösterir.
 *  - Bekletmeli uygulama oturumsuz açılırsa (bildirimden, son uygulamalardan) bekleme ekranı.
 *  - Oturum süresi dolunca çıkarır.
 *  - İzlenen uygulamalarda üstte ince ilerleme çubuğu ve periyodik hatırlatma.
 *  - Mod değişince Rahatsız Etmeyin ve gri tonu uygular.
 *  - Ana ekranda çift dokunuşla kilit, aşağı kaydırmayla bildirim paneli.
 */
class FocusService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: FocusService? = null
            private set

        fun lock(): Boolean {
            val s = instance ?: return false
            return Build.VERSION.SDK_INT >= 28 && s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }

        fun notifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false

        @Volatile var lastError: String? = null

        /** Ekranda 4 sn test etiketi gösterir; hata varsa metnini döndürür. */
        fun testOverlay(): String? {
            val s = instance ?: return "Odak servisi çalışmıyor (Android servisi bağlamamış)."
            return s.showTest()
        }

        /** Ayar değişince hemen yeniden değerlendir. */
        fun poke() { instance?.let { s -> s.handler.post { s.check() } } }
        /** Ekran içeriğini okuma yetkisi (kısa video algılaması için). null = servis kapalı */
        fun canRead(): Boolean? = instance?.serviceInfo?.let {
            it.capabilities and android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0
        }
    }

    val handler = Handler(Looper.getMainLooper())
    private val WARN_MS = 30_000L
    private var current: String? = null
    private var fgSince = 0L
    private var lastReminder = 0L
    private var bar: BarView? = null
    private var counter: android.widget.TextView? = null
    private var counterRunning = false
    private var screenOnSince = System.currentTimeMillis()
    private var screenOffAt = 0L
    private var lastBreakNudge = 0L
    private val appNudgeAt = HashMap<String, Long>()
    private val dailyWarned = HashSet<String>()
    private var nudgeView: android.widget.TextView? = null
    private val hideNudge = Runnable { removeNudge() }
    private var warnPkg: String? = null
    private var warnUntil = 0L

    private val counterTick = object : Runnable {
        override fun run() {
            if (!updateCounter()) { counterRunning = false; return }
            handler.postDelayed(this, 1000)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            check()
            runCatching { nudges() }
            runCatching { Koc.tick(this@FocusService, current, fgSince, (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive) }
            current?.let { p -> if (!counterRunning && p != packageName && runCatching { counted(p) }.getOrDefault(false)) { counterRunning = true; handler.post(counterTick) } }
            // ekran kapalıyken dakikada bir yeter (pil)
            val on = runCatching { (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive }.getOrDefault(true)
            handler.postDelayed(this, if (on) 5000 else 60_000)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i?.action == Intent.ACTION_SCREEN_ON) {
                // döngü ekran açılınca yeniden başlar
                handler.removeCallbacks(tick); handler.post(tick)
                val now = System.currentTimeMillis()
                // 2 dk'dan uzun kapalı kaldıysa mola sayılır, aralıksız süre sıfırlanır
                if (now - screenOffAt > 2 * 60_000L) { screenOnSince = now; lastBreakNudge = 0L }
                return
            }
            if (i?.action == Intent.ACTION_SCREEN_OFF) {
                screenOffAt = System.currentTimeMillis()
                // ekran kapalıyken sayaç durur, kontrol döngüsü dakikada bire iner (mod geçişleri, Rahatsız Etmeyin)
                handler.removeCallbacks(counterTick); counterRunning = false
                removeNudge()
                current?.let { markLeft(it, System.currentTimeMillis()) }
                current = null
                hideBar()
                hideCounter()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Db.init(this)
        Yol.init(this)
        instance = this
        SetupActivity.bringBack(this)
        val sf = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, sf, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenReceiver, sf)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) { runCatching { onScroll(event) }; return }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (event.packageName?.toString() in Oturum.URL_BAR) runCatching { onWebContent(event) } else runCatching { onYtContent(event) }
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" || pkg == "android" || pkg == imePackage()) return
        // Yalnızca gerçek uygulama ekranları: sayacın kendi penceresi, açılır menüler,
        // diyaloglar ve sistem katmanları "uygulama değişti" sayılmaz.
        if (!isActivity(pkg, event.className?.toString())) return
        if (pkg != current) {
            val now = System.currentTimeMillis()
            current?.let { markLeft(it, now) }
            // oturumdaki uygulamaya kısa sürede geri dönüldüyse çıkış silinir
            val left = Db.sessionLeft(pkg)
            if (left > 0 && now - left <= Db.LEAVE_GRACE) Db.setSessionLeft(pkg, 0L)
            // akıllı oturum: başka uygulamaya bakıp dönünce kalan süreden devam (süre yenilenmez, her dönüşte de sorulmaz)
            else if (left > 0 && Oturum.isLight(pkg) && Db.sessionEnd(pkg) > now) Db.setSessionLeft(pkg, 0L)
            val prev = current
            current = pkg
            webSite = null; webWarnAt = 0L; removeCheckin()
            browserNextAsk = if (pkg in Oturum.BROWSERS) now + Oturum.tFor(pkg) * 60_000L else 0L
            runCatching { maybeLink(prev, pkg, now) }
            reelN = 0; reelWarnAt = 0L; reelIdx = -1; ytIn = false; ytSeen.clear(); ytSig = emptySet()
            watchScroll(Db.featReels && Reels.watched(pkg), (Db.featReels && pkg.contains("youtube")) || pkg in Oturum.URL_BAR)
            runCatching { Koc.onSwitch(pkg) }
            Koc.onForeground(pkg)
            warnPkg = null
            fgSince = now
            lastReminder = fgSince
        }
        check()
    }

    // ---------------------------------------------------------------- akıllı oturum

    private var homes: Set<String>? = null
    private fun homePackages(): Set<String> = homes ?: runCatching {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet()).also { homes = it }

    /**
     * Bağlantıdan açılış: gerekli uygulama, başka bir (dikkat dağıtmayan) uygulamadan hemen açıldıysa amaçlıdır.
     * Ana ekrandan, son uygulamalardan ya da başka bir dikkat dağıtıcıdan gelişler sayılmaz.
     */
    private fun maybeLink(prev: String?, pkg: String, now: Long) {
        if (prev == null || prev == packageName || prev == pkg) return
        if (!Oturum.risky(pkg) || Oturum.strictNow() || Db.sessionEnd(pkg) > now || !Oturum.linkAllowed(pkg)) return
        if (prev in homePackages() || Auto.kindOf(prev) != Auto.NONE) return
        val d = Policy.decide(this, pkg)
        if (d !is Policy.Decision.Friction || d.over != null || d.workOnly) return
        val t = Oturum.tFor(pkg)
        Oturum.start(pkg, t, work = false, link = true)
        handler.postDelayed({ showNudge("Bağlantıdan açıldı. $t dk sonra bir sorarım.") }, 600)
    }

    private var checkinView: View? = null
    private var checkinPkg: String? = null
    private var browserNextAsk = 0L
    private val checkinTimeout = Runnable {
        val p = checkinPkg
        removeCheckin()
        if (p != null) {
            if (p in Oturum.BROWSERS) { browserNextAsk = System.currentTimeMillis() + 5 * 60_000L; Db.logInc("ltSure") }
            else Oturum.expire(p)
        }
        check()
    }

    /** "Hâlâ işin için mi?": oturumun içinde, üstte küçük bir kart. 30 sn cevap yoksa olağan bekleme ekranı. */
    private fun showCheckin(pkg: String, browser: Boolean) {
        if (checkinView != null && checkinPkg == pkg) return
        removeCheckin()
        val name = Apps.labelOf(this, pkg)
        val work = !browser && Db.flag("ltw_$pkg")
        val ext = maxOf(10, minOf(15, Oturum.tFor(pkg) / 2))
        val text = Koc.checkinText(name, work, browser)
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(18).toFloat(); setColor(0xF2111111.toInt()); setStroke(dp(1), 0x55FFFFFF)
            }
        }
        box.addView(android.widget.TextView(this).apply { this.text = text; textSize = 15f; setTextColor(0xFFFFFFFF.toInt()); setLineSpacing(0f, 1.2f) })
        val row = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        fun btn(t: String, strong: Boolean, act: () -> Unit) = row.addView(android.widget.TextView(this).apply {
            this.text = t; textSize = 15f; setTextColor(if (strong) 0xFF7FC8A9.toInt() else 0xFFCCCCCC.toInt())
            setPadding(dp(4), dp(8), dp(22), dp(8)); setOnClickListener { act() }
        })
        btn("Bitir", true) {
            removeCheckin()
            if (browser) { Db.logInc("ltBitir"); browserNextAsk = 0L } else Oturum.onEnd(pkg)
            current = null; hideBar(); hideCounter()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        btn("Devam · $ext dk", false) {
            removeCheckin()
            if (browser) { Db.logInc("ltDevam"); browserNextAsk = System.currentTimeMillis() + ext * 60_000L }
            else Oturum.onContinue(pkg)
            check()
        }
        box.addView(row)
        try {
            val sbId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val sb = if (sbId > 0) resources.getDimensionPixelSize(sbId) else dp(24)
            val lp = WindowManager.LayoutParams(
                resources.displayMetrics.widthPixels - dp(32), WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = sb + dp(40) }
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(box, lp)
            checkinView = box; checkinPkg = pkg
            Db.logInc("ltSor")
            handler.postDelayed(checkinTimeout, 30_000L)
        } catch (e: Exception) {
            lastError = "Yoklama gösterilemedi: $e"
            if (!browser) Oturum.expire(pkg)
        }
    }

    private fun removeCheckin() {
        handler.removeCallbacks(checkinTimeout)
        val v = checkinView ?: return
        checkinView = null; checkinPkg = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) { }
    }

    // ---------------------------------------------------------------- tarayıcı: yalnızca adres çubuğundaki site

    private var webSite: String? = null
    private var webWarnAt = 0L
    private var webCheckAt = 0L

    /**
     * Tarayıcıda dikkat dağıtıcı site (youtube.com, instagram.com…): o uygulamanın kuralı geçerli.
     * Yalnızca adres çubuğu okunur; kişi yazarken (çubuk odaktayken) okunmaz. Odak saatinde ya da
     * hak dolmuş/plan kapalıyken önce uyarı, 20 sn sonra hâlâ oradaysa kapatıp bilgi verir.
     */
    private fun onWebContent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg != current) return
        val now = System.currentTimeMillis()
        if (now - webCheckAt < 1500) return
        webCheckAt = now
        val id = Oturum.URL_BAR[pkg] ?: return
        val root = rootInActiveWindow ?: return
        val node = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()?.firstOrNull() ?: return
        if (node.isFocused) return
        val hit = Oturum.siteApp(node.text?.toString() ?: "")
        if (hit == null) { webSite = null; webWarnAt = 0L; return }
        val (site, app) = hit
        if (site == webSite) return
        webSite = site; webWarnAt = 0L
        if (Oturum.strictNow().not() && !Oturum.focusNow()) {
            // serbest saatte yalnızca hak/plan engeli
            val d = Policy.decide(this, app)
            if (!(d is Policy.Decision.Block || (d is Policy.Decision.Friction && d.over != null))) return
        } else if (Policy.decide(this, app) is Policy.Decision.Allow) return
        webWarnAt = now
        showNudge("Tarayıcıda $site. Şu an buna ayrılan zaman değil; 20 sn sonra kapanacak.")
        handler.postDelayed({
            if (current == pkg && webSite == site && webWarnAt > 0) {
                Db.logInc("webKick")
                kick(GateActivity.webInfo(this, pkg, site))
            }
        }, 20_000L)
    }

    // ---------------------------------------------------------------- kısa video

    private var reelN = 0           // bu girişteki kısa video sayısı
    private var reelWarnAt = 0L     // odakta ilk uyarı zamanı
    private var reelWarnN = 0
    private var reelIdx = -1
    private var reelLast = 0L
    private var scrollWatch = false

    /** Kaydırma olayları yalnızca kısa video uygulamaları öndeyken dinlenir (pil). */
    private var contentWatch = false
    /** content: YouTube kaydırma bildirmediği için ekran değişimleri de dinlenir (yalnızca YouTube öndeyken) */
    private fun watchScroll(on: Boolean, content: Boolean = false) {
        if (on == scrollWatch && content == contentWatch) return
        val info = serviceInfo ?: return
        var t = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (on) t = t or AccessibilityEvent.TYPE_VIEW_SCROLLED
        if (content) t = t or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        info.eventTypes = t
        info.flags = info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        runCatching { serviceInfo = info; scrollWatch = on; contentWatch = content }
    }

    private var ytCheckAt = 0L
    private val ytSeen = HashMap<Int, Int>()      // Shorts listesi → görülen en ileri sıra
    private var ytSig: Set<String> = emptySet()
    private var ytIn = false
    private val ytRecheck = Runnable { ytPoll() }

    /** YouTube Shorts: kaydırma bildirmediği için ekran değişimlerinde Shorts listesinin sırasına bakılır */
    private fun onYtContent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg != current || !Db.featReels || !pkg.contains("youtube")) return
        val now = System.currentTimeMillis()
        if (now - ytCheckAt < 250) {
            // sık olayları birleştir: kısa süre sonra bir kez daha bak (hızlı geçişler kaçmasın)
            handler.removeCallbacks(ytRecheck); handler.postDelayed(ytRecheck, 300); return
        }
        ytPoll()
    }

    private fun ytPoll() {
        val pkg = current ?: return
        if (!pkg.contains("youtube")) return
        val now = System.currentTimeMillis()
        ytCheckAt = now
        val root = rootInActiveWindow ?: return
        val page = Reels.youtubePage(pkg, root, resources.displayMetrics.heightPixels)
        if (page == null) { ytIn = false; ytSig = emptySet(); return }
        if (page.index >= 0) {
            // her Shorts listesinin kendi en ileri sırası: listeler arası geçişte, geri dönüşte ve ekran geçişindeki
            // titremelerde aynı video yeniden sayılmaz; yalnızca o listede daha önce görülmemiş ileri videolar sayılır
            ytIn = true
            val max = ytSeen[page.list]
            if (max == null) { ytSeen[page.list] = page.index; countReel(pkg, now); return }
            if (page.index > max) { repeat(minOf(page.index - max, 3)) { countReel(pkg, now) }; ytSeen[page.list] = page.index }
            return
        }
        if (page.sig.isEmpty()) return
        val old = ytSig
        ytSig = page.sig
        if (!ytIn) { ytIn = true; countReel(pkg, now); return }
        val common = old.intersect(page.sig).size
        val base = maxOf(old.size, page.sig.size)
        if (base >= 2 && common * 2 < base) countReel(pkg, now)
    }

    private fun onScroll(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg != current || !Db.featReels || pkg == packageName) return
        if (pkg.contains("youtube")) return   // YouTube Shorts ayrı yolla sayılır (ytPoll)
        val src = e.source
        val r = android.graphics.Rect(); src?.getBoundsInScreen(r)
        val screenH = resources.displayMetrics.heightPixels
        // içerik okunamıyorsa boy bilinmez: tam ekran sayılır, karar tek öğe ölçütüne kalır
        val h = if (src != null) r.height() else screenH
        // YouTube: kaydırılan liste adsız olabilir; tam ekran kaydırmada Shorts oynatıcısı ekranda mı diye bakılır
        val short = Reels.isShort(pkg, src, h, screenH, e.fromIndex, e.toIndex)
        if (src != null && Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") src.recycle()
        if (!short) return
        val now = System.currentTimeMillis()
        // yeni video: dizin değişti ya da (dizin yoksa) son sayımdan 1,5 sn geçti
        val newItem = if (e.fromIndex >= 0) e.fromIndex != reelIdx else now - reelLast > 1500
        if (e.fromIndex >= 0) reelIdx = e.fromIndex
        if (!newItem || now - reelLast < 700) return
        countReel(pkg, now)
    }

    private fun countReel(pkg: String, now: Long) {
        reelLast = now
        reelN++
        Db.logInc("reels"); Db.logInc("rl:$pkg")
        val work = Db.isWork(pkg)
        // akıllı oturum (bağlantıdan ya da niyetle açılan gerekli uygulama): bağlantıdaki tek video serbest, kaydırma yok.
        // Mod ne olursa olsun geçerli; ikinci kısa videoda kapanır ve oturum biter.
        if (Oturum.isLight(pkg) && Db.sessionEnd(pkg) > now) {
            if (reelN <= 1) { showNudge("Açtığın videoyu izle. Kısa videolarda kaydırırsan kapanır."); return }
            Db.logInc("reelsKick"); Db.logInc("ltReel")
            Db.closeWorkSession(pkg, now)
            Db.setSession(pkg, now - 1, now - 1)
            Db.setGrant(pkg, 0L); Db.setOverPass(pkg, 0L)
            Oturum.expire(pkg)
            reelWarnAt = 0L
            kick(GateActivity.reelsInfo(this, pkg, work))
            return
        }
        val m = Policy.current().mode
        val focus = work || (m.id != 0 && (pkg in m.friction || pkg in m.block || pkg in Reels.strict()))
        if (!focus) return
        if (work) Db.logInc("reelsWork") else Db.logInc("reelsFocus")
        if (reelWarnAt == 0L) {
            reelWarnAt = now; reelWarnN = reelN
            showNudge(if (work) "Kısa videoya geçtin. Bu uygulamayı iş/ders için açmıştın." else "Kısa videoya geçtin. Şu an odak zamanı.")
            return
        }
        if (reelN - reelWarnN >= Db.reelsAfter || now - reelWarnAt >= 60_000L) {
            Db.logInc("reelsKick")
            Db.setSession(pkg, now - 1, now - 1)
            // kazanılan/acil izin ve plan geçişi de biter: yoksa yeniden açınca kısa videoya kaldığı yerden devam edilir
            Db.setGrant(pkg, 0L); Db.setOverPass(pkg, 0L)
            if (work) Db.setWork(pkg, false)
            reelWarnAt = 0L
            kick(GateActivity.reelsInfo(this, pkg, work))
        }
    }

    /** Aktif oturumu olan uygulamadan çıkıldığını kaydeder. */
    private fun markLeft(pkg: String, now: Long) {
        if (pkg == packageName) return
        if (Db.sessionEnd(pkg) > now && Db.sessionLeft(pkg) == 0L) Db.setSessionLeft(pkg, now)
    }

    private val activityCache = HashMap<String, Boolean>()

    private fun isActivity(pkg: String, cls: String?): Boolean {
        if (cls.isNullOrEmpty()) return false
        val key = "$pkg/$cls"
        return activityCache.getOrPut(key) {
            try {
                packageManager.getActivityInfo(android.content.ComponentName(pkg, cls), 0)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun imePackage(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    fun check() {
        try { checkInner() } catch (e: Exception) { lastError = e.toString() }
    }

    private fun checkInner() {
        val active = Policy.current()
        applyMode(active.mode)

        val pkg = current
        if (pkg == null || pkg == packageName) {
            hideBar(); hideCounter()
            applyGray(active.mode, null)
            return
        }
        applyGray(active.mode, pkg)

        val d = Policy.decide(this, pkg)
        // akıllı oturum bitti: önce oturumun içinde yoklama (en çok iki kez), sonra olağan bekleme ekranı
        if (d is Policy.Decision.Friction && d.over == null && !d.workOnly && Oturum.isLight(pkg)) {
            if (Oturum.checkins(pkg) < 2 && !Oturum.strictNow()) { showCheckin(pkg, browser = false); return }
            Oturum.expire(pkg)
        }
        if (d !is Policy.Decision.Allow) {
            // Uygulamanın içindeyken kısıt başladıysa (mod değişti, süre doldu) 30 sn süre tanı
            val now = System.currentTimeMillis()
            val inside = now - fgSince > 3000
            if (inside) {
                if (warnPkg != pkg) {
                    warnPkg = pkg
                    warnUntil = now + WARN_MS
                    handler.postDelayed({ check() }, WARN_MS + 300)
                }
                if (now < warnUntil) {
                    if (!counterRunning) { counterRunning = true; handler.post(counterTick) }
                    return
                }
            }
            warnPkg = null
        }
        when (d) {
            is Policy.Decision.Block -> { runCatching { Smart.logBlock(pkg) }; kick(GateActivity.block(this, pkg, d.reason, d.tasks)) }
            is Policy.Decision.Friction -> kick(GateActivity.friction(this, pkg, null, d.expired, d.workOnly, d.reason, d.over))
            is Policy.Decision.Allow -> {
                // tarayıcı: odak saatinde uzun oturumda yoklama
                if (pkg in Oturum.BROWSERS && browserNextAsk > 0 && System.currentTimeMillis() >= browserNextAsk && Oturum.focusNow() && !Oturum.strictNow())
                    showCheckin(pkg, browser = true)
                updateBar(pkg)
                remind(pkg)
                if (!counterRunning && counted(pkg)) { counterRunning = true; handler.post(counterTick) }
            }
        }
    }

    private fun kick(gate: Intent) {
        current = null
        hideBar()
        hideCounter()
        performGlobalAction(GLOBAL_ACTION_HOME)
        gate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        handler.postDelayed({ try { startActivity(gate) } catch (_: Exception) { } }, 350)
    }

    // ---------------------------------------------------------------- mod / gri / DND

    private fun applyMode(mode: Mode) {
        if (Db.appliedMode == mode.id) return
        Db.appliedMode = mode.id
        SystemCtl.applyDnd(this, mode.dnd)
        if (!mode.mute) NotifService.releaseAll()
    }

    private fun applyGray(mode: Mode, pkg: String?) {
        if (!SystemCtl.canGray(this)) return
        val want = Db.grayAlways || mode.gray || (pkg != null && Db.cfg(pkg).gray)
        SystemCtl.setGray(this, want)
    }

    // ---------------------------------------------------------------- ilerleme çubuğu

    /** 0..1 arası doluluk; null = çubuk yok */
    private fun progressFor(pkg: String): Float? {
        val now = System.currentTimeMillis()
        val end = Db.sessionEnd(pkg)
        val start = Db.sessionStart(pkg)
        if (end > now && start in 1 until end) {
            return ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f)
        }
        val limit = Policy.limitOf(pkg)
        if (limit > 0 && Usage.granted(this)) {
            return (Usage.todayMs(this, pkg).toFloat() / (limit * 60_000f)).coerceIn(0f, 1f)
        }
        return null
    }

    private fun updateBar(pkg: String) {
        val p = if (Policy.watched(pkg)) progressFor(pkg) else null
        if (p == null) { hideBar(); return }
        val b = bar ?: try {
            val v = BarView(this)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                dp(4),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START }
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(v, lp)
            bar = v
            v
        } catch (_: Exception) {
            return
        }
        b.frac = p
        b.invalidate()
    }

    private fun hideBar() {
        val b = bar ?: return
        bar = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(b) } catch (_: Exception) { }
    }

    private class BarView(ctx: Context) : View(ctx) {
        var frac = 0f
        private val paint = Paint().apply { color = 0xCCFFFFFF.toInt() }
        private val back = Paint().apply { color = 0x33FFFFFF }
        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), back)
            canvas.drawRect(0f, 0f, width * frac, height.toFloat(), paint)
        }
    }

    // ---------------------------------------------------------------- canlı sayaç

    /** Sosyal medya, video, oyun ve kısıtlı uygulamalarda sayaç gösterilir. */
    private fun counted(pkg: String): Boolean {
        if (!Db.featCounter || pkg == packageName) return false
        if (Apps.cache.isEmpty()) runCatching { Apps.load(this) }
        if (Auto.kindOf(pkg) != Auto.NONE) return true
        if (Policy.watched(pkg)) return true
        val m = Policy.current().mode
        return pkg in m.friction || pkg in m.block
    }

    /** false dönerse sayaç durur. */
    private fun updateCounter(): Boolean {
        val pkg = current
        val warning = pkg != null && warnPkg == pkg && warnUntil > System.currentTimeMillis()
        if (pkg == null || (!warning && !counted(pkg))) { hideCounter(); return false }
        val now = System.currentTimeMillis()
        val end = Db.sessionEnd(pkg)
        val kind = Auto.kindOf(pkg)
        val today = when {
            !Usage.granted(this) -> ""
            kind != Auto.NONE && Db.catLimit(kind) > 0 ->
                "  ·  ${Auto.kindName(kind).lowercase(java.util.Locale("tr"))} ${Stats.catTodayMs(this, kind) / 60_000}/${Db.catLimit(kind)} dk"
            else -> "  ·  bugün ${Usage.fmt(Usage.todayMs(this, pkg))}"
        }
        // ileri sayım: bu girişten beri geçen süre; oturum varsa sınırı da yazar
        val sec = ((now - fgSince) / 1000).coerceAtLeast(0)
        val start = Db.sessionStart(pkg)
        val limit = if (end > now && start in 1 until end) "  /  ${((end - start) / 60_000)} dk" else ""
        val work = Db.isWork(pkg)
        // oturum varsa kalan süre gösterilir (çıkıp girince sayaç sıfırdan başlıyor gibi görünmesin)
        val rem = if (end > now && start in 1 until end) (end - now) / 1000 else -1L
        val remText = if (rem >= 0) String.format(java.util.Locale.US, "%d:%02d kaldı", rem / 60, rem % 60) else ""
        val reelTxt = if (pkg in Reels.PKGS && Db.featReels) Reels.today().let { if (it > 0) "  ·  $it kısa video" else "" } else ""
        val text = when {
            warning -> "${((warnUntil - now) / 1000) + 1} sn sonra kapanacak"
            rem >= 0 && !work -> remText + today
            rem >= 0 && work -> "iş/ders  ·  $remText"
            work -> "iş/ders  ·  " + String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60) + limit
            else -> String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60) + limit + today
        }.let { it + if (!warning) reelTxt else "" }.let { full ->
            // dokununca kısa görünüm: yalnızca süre
            if (Db.flag("counterCompact") && !warning) (if (rem >= 0) remText else String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60)) else full
        }
        val tv = counter ?: try {
            val v = android.widget.TextView(this).apply {
                textSize = 13f
                setTextColor(0xFFFFFFFF.toInt())
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(0xD9000000.toInt())
                    setStroke(dp(1), 0x55FFFFFF)
                }
                setPadding(dp(12), dp(5), dp(12), dp(5))
            }
            val sbId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val sb = if (sbId > 0) resources.getDimensionPixelSize(sbId) else dp(24)
            // sayaç sürüklenebilir (uygulamanın düğmelerini kapatmasın); yeri hatırlanır
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = Db.flagInt("counterX").takeIf { it > 0 } ?: dp(10)
                y = Db.flagInt("counterY").takeIf { it > 0 } ?: (sb + dp(6))
            }
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
            v.setOnTouchListener { view, e ->
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX; val dy = e.rawY - downY
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true
                        if (moved) {
                            val dm = resources.displayMetrics
                            lp.x = (startX - dx).toInt().coerceIn(0, dm.widthPixels - view.width)  // END'e göre: sağa çekince x azalır
                            lp.y = (startY + dy).toInt().coerceIn(0, dm.heightPixels - view.height)
                            runCatching { wm.updateViewLayout(view, lp) }
                        }
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        if (moved) { Db.setFlagInt("counterX", lp.x.coerceAtLeast(1)); Db.setFlagInt("counterY", lp.y.coerceAtLeast(1)) }
                        else { Db.setFlag("counterCompact", !Db.flag("counterCompact")); updateCounter() }
                    }
                }
                true
            }
            wm.addView(v, lp)
            counter = v
            v
        } catch (e: Exception) {
            lastError = "Sayaç gösterilemedi: $e"
            return false
        }
        tv.text = text
        return true
    }

    fun showTest(): String? {
        return try {
            val v = android.widget.TextView(this).apply {
                text = "Sayaç testi · çalışıyor"
                textSize = 14f
                setTextColor(0xFFFFFFFF.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat(); setColor(0xE6000000.toInt()); setStroke(dp(1), 0x88FFFFFF.toInt())
                }
                setPadding(dp(14), dp(8), dp(14), dp(8))
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(10); y = dp(80) }
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            wm.addView(v, lp)
            handler.postDelayed({ try { wm.removeView(v) } catch (_: Exception) { } }, 4000)
            null
        } catch (e: Exception) {
            e.toString()
        }
    }

    private fun hideCounter() {
        val c = counter ?: return
        counter = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(c) } catch (_: Exception) { }
    }

    // ---------------------------------------------------------------- akıllı uyarılar

    /** Mola, uzun oturum ve günlük toplam uyarıları (5 sn'de bir kontrol). */
    private fun nudges() {
        val pkg = current ?: return
        val now = System.currentTimeMillis()

        // 1) aralıksız ekran süresi
        val every = Db.breakEvery
        if (every > 0) {
            val on = now - screenOnSince
            if (on >= every * 60_000L && now - lastBreakNudge >= every * 60_000L) {
                lastBreakNudge = now
                showNudge(Koc.nudgeBreak(on / 60_000))
                return
            }
        }
        if (!Advice.watchable(this, pkg)) return
        val name = Apps.labelOf(this, pkg)

        // 2) tek oturum
        val sess = Db.appSessionWarn
        if (sess > 0 && now - fgSince >= sess * 60_000L) {
            val last = appNudgeAt[pkg] ?: 0L
            if (last < fgSince || now - last >= sess * 60_000L) {
                appNudgeAt[pkg] = now
                showNudge(Koc.nudgeSession(name, (now - fgSince) / 60_000))
                return
            }
        }

        // 3) günlük toplam (günde bir kez)
        val daily = Db.appDailyWarn
        if (daily > 0 && Usage.granted(this)) {
            val key = Db.today() + pkg
            if (key !in dailyWarned && Usage.todayMs(this, pkg) >= daily * 60_000L) {
                dailyWarned += key
                showNudge(Koc.nudgeDaily(name, Usage.fmt(Usage.todayMs(this, pkg))))
            }
        }
    }

    private fun showNudge(text: String) {
        handler.removeCallbacks(hideNudge)
        val tv = nudgeView ?: try {
            val v = android.widget.TextView(this).apply {
                textSize = 14f
                setTextColor(0xFFFFFFFF.toInt())
                maxWidth = resources.displayMetrics.widthPixels - dp(48)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat(); setColor(0xE6000000.toInt()); setStroke(dp(1), 0x55FFFFFF)
                }
                setPadding(dp(16), dp(10), dp(16), dp(10))
            }
            val sbId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val sb = if (sbId > 0) resources.getDimensionPixelSize(sbId) else dp(24)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = sb + dp(44) }
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(v, lp)
            nudgeView = v
            v
        } catch (e: Exception) {
            lastError = "Uyarı gösterilemedi: $e"
            return
        }
        tv.text = text
        handler.postDelayed(hideNudge, 7000)
    }

    private fun removeNudge() {
        val v = nudgeView ?: return
        nudgeView = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) { }
    }

    // ---------------------------------------------------------------- hatırlatma

    private fun remind(pkg: String) {
        val every = Db.reminderEvery
        if (every <= 0 || !Policy.watched(pkg)) return
        val now = System.currentTimeMillis()
        if (now - lastReminder < every * 60_000L) return
        lastReminder = now
        val session = Usage.fmt(now - fgSince)
        val today = if (Usage.granted(this)) " · bugün ${Usage.fmt(Usage.todayMs(this, pkg))}" else ""
        Toast.makeText(this, "${Apps.labelOf(this, pkg)}: bu oturum $session$today", Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        hideBar()
        hideCounter()
        removeNudge()
        removeCheckin()
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
