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
        val winLog = ArrayList<String>()

        /** Ekranda 4 sn test etiketi gösterir; hata varsa metnini döndürür. */
        fun testOverlay(): String? {
            val s = instance ?: return "Odak servisi çalışmıyor (Android servisi bağlamamış)."
            return s.showTest()
        }

        /** Ayar değişince hemen yeniden değerlendir. */
        const val KAPI_YOK = "kapiAcilmadi"
        /** Bekleme ekranı açıldı: izin yerinde */
        fun kapiGeldi() { if (Db.flag(KAPI_YOK)) { Db.setFlag(KAPI_YOK, false); instance?.let { s -> s.handler.post { s.removeCheckin() } } } }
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
            val t0 = System.nanoTime()
            val ok = updateCounter(); Yuk.add(System.nanoTime() - t0, false, "sayaç")
            if (!ok) { counterRunning = false; return }
            handler.postDelayed(this, 1000)
        }
    }

    /** Şu an gerçekten önde olan uygulama */
    private val onde: String? get() = if (disarida) null else current

    private val tick = object : Runnable {
        override fun run() {
            val t0 = System.nanoTime()
            // hangi adımın ne kadar sürdüğü (yük kaydında en uzun döngünün içinde görünür)
            val parts = ArrayList<Pair<String, Long>>(5)
            fun step(n: String, f: () -> Unit) { val s = System.nanoTime(); runCatching { f() }; parts += n to (System.nanoTime() - s) }
            step("pencere") { verifyFg(null) }
            step("kural") { check() }
            val inner = checkParts.filter { it.second > 5_000_000L }.sortedByDescending { it.second }.take(2).joinToString("+") { "${it.first} ${it.second / 1_000_000}" }
            step("uyarı") { if (!disarida) nudges() }
            step("tarayıcı") { onde?.let { p -> if (p in Oturum.URL_BAR && web != null) { webAccount(); webEval(p) } } }
            step("reels") { onde?.let { p -> if (medyaIs(p)) izBak(p, System.currentTimeMillis()) } }      // sayaç kapalıyken de
            step("koç") { Koc.tick(this@FocusService, onde, fgSince, (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive) }
            onde?.let { p -> if (!counterRunning && p != packageName && runCatching { counted(p) }.getOrDefault(false)) { counterRunning = true; handler.post(counterTick) } }
            // ekran kapalıyken dakikada bir yeter (pil)
            val on = runCatching { (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive }.getOrDefault(true)
            Yuk.add(System.nanoTime() - t0, false) { "kontrol: " + (if (inner.isNotEmpty()) "[$inner] " else "") + parts.filter { it.second > 5_000_000L }.sortedByDescending { it.second }.take(2).joinToString(", ") { "${it.first} ${it.second / 1_000_000}" } }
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
                screenOffAt = System.currentTimeMillis(); Veli.kapat()
                // ekran kapalıyken sayaç durur, kontrol döngüsü dakikada bire iner (mod geçişleri, Rahatsız Etmeyin)
                handler.removeCallbacks(counterTick); counterRunning = false
                removeNudge()
                current?.let { markLeft(it, System.currentTimeMillis()) }
                current = null; disarida = false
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
        // veli kaydı: servis kapatılıp yeniden açıldıysa ne kadar kapalı kaldığı
        Db.flagStr("focusOff").toLongOrNull()?.let { off ->
            val m = (System.currentTimeMillis() - off) / 60_000
            if (Db.pinOn && m >= 1) Db.logVeli("Odak servisi kapalıydı · $m dk")
            Db.setFlagStr("focusOff", "")
        }
        Veli.migrate()
        SetupActivity.bringBack(this)
        val sf = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, sf, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenReceiver, sf)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val t0 = System.nanoTime()
        try { onEvent(event) } finally {
            Yuk.add(System.nanoTime() - t0, true) { (when (event?.eventType) { AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "geçiş"; AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "içerik"
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> "kaydırma"; else -> "olay" }) + " " + (event?.packageName?.toString()?.let { Apps.labelOf(this, it) } ?: "") }
        }
    }

    private fun onEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) { runCatching { onScroll(event) }; return }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            // başka bir uygulamanın içeriği değişiyor ama "geçiş" yakalanmadı (ör. WhatsApp'taki linkten açılan YouTube): öndeki pencereye bak
            event.packageName?.toString()?.let { p -> if (p != current || disarida) runCatching { verifyFg(p) } }
            if (event.packageName?.toString() in Oturum.URL_BAR) runCatching { onWebContent(event) } else runCatching { onYtContent(event) }
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" || pkg == "android" || pkg == imePackage()) return
        // son uygulamalar ekranı (telefonun kendi ana ekran paketi): az önce açıksa bekleme ekranı hemen fırlatılmaz
        // Son uygulamalar ekranı açıkken servis hiçbir şey yapmaz: ana ekrana atmak ya da bekleme ekranı açmak
        // telefonun son uygulamalar ekranını kilitliyordu (Xiaomi: kartlar dokunmaya cevap vermiyor, sonra ana ekrana düşüyor)
        if (pkg in homePkgs) {
            if (!inRecents) logWin(pkg, event.className?.toString(), "son uygulamalar")
            inRecents = true; recentsAt = System.currentTimeMillis(); cikti(recentsAt); return
        }
        inRecents = false; if (pkg == current) dondu(pkg)
        // Yalnızca gerçek uygulama ekranları: sayacın kendi penceresi, açılır menüler,
        // diyaloglar ve sistem katmanları "uygulama değişti" sayılmaz.
        val cls = event.className?.toString()
        if (!isActivity(pkg, cls)) { if (pkg != current) logWin(pkg, cls, "atlandı"); return }
        if (pkg != current) logWin(pkg, cls, "geçiş")
        switchTo(pkg)
        check()
    }

    /** Telefonun kendi ana ekranında ya da son uygulamalarda: [current] son uygulamadır ama önde değildir */
    private var disarida = false
    /** Uygulamadan ana ekrana çıkıldı: sayaç ve çubuk kalkar, oturum o anda durur */
    private fun cikti(now: Long) {
        if (!disarida) { disarida = true; current?.let { markLeft(it, now) } }
        handler.removeCallbacks(counterTick); counterRunning = false; removeCheckin(); hideBar(); hideCounter()
    }
    /** Aynı uygulamaya dönüldü: kısa çıkışta kaldığı yerden sayar, uzun çıkışta yeniden sorulur */
    private fun dondu(pkg: String) {
        if (!disarida) return
        disarida = false; inRecents = false; fgSince = System.currentTimeMillis(); Db.sessionReturn(pkg, fgSince)
    }

    /** Pencere geçiş kaydı (Ayarlar › Kurulum › Pencere kaydı): algılanmayan geçişleri bulmak için, son 40 */
    private fun logWin(pkg: String, cls: String?, what: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        synchronized(winLog) { winLog.add(0, "$t  $what  ${Apps.labelOf(this, pkg)}  ${cls?.substringAfterLast('.') ?: "-"}"); while (winLog.size > 40) winLog.removeAt(winLog.size - 1) }
    }

    private var verifyAt = 0L
    private var mismatchPkg: String? = null

    /**
     * Öndeki pencerenin sahibi, servisin "şu an burada" dediği uygulamadan farklıysa onu esas al.
     * İçerik olayından gelince (pkg verilir) hemen; döngüden gelince aynı fark iki kez görülürse.
     */
    private fun verifyFg(hint: String?) {
        if (hint != null && (hint == packageName || hint == "com.android.systemui" || hint == "android" || hint in homePkgs)) return
        val now = System.currentTimeMillis()
        if (hint != null && now - verifyAt < 1500) return
        verifyAt = now
        // öndeki pencerenin sahibini sormak o uygulamaya bir çağrıdır; uygulama meşgulse (video, gizli klasör, uygulama kilidi)
        // cevap saniyeler sürebilir. Ana iş parçacığında beklenmez: ayrı iş parçacığında sorulur, sonucu buraya döner.
        if (rootAsking) return
        rootAsking = true
        rootExec.execute {
            val root = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            handler.post { rootAsking = false; if (root != null) runCatching { afterRoot(root, hint) } }
        }
    }

    private val rootExec = java.util.concurrent.Executors.newSingleThreadExecutor()
    @Volatile private var rootAsking = false

    private fun afterRoot(root: String, hint: String?) {
        if (disarida && root == current) { mismatchPkg = null; dondu(root); check(); return }
        if (root == current || root == packageName || root == "com.android.systemui" || root == "android" || root == imePackage() || root in homePkgs) { mismatchPkg = null; return }
        if (hint != null && root != hint) return
        if (hint == null && mismatchPkg != root) { mismatchPkg = root; return }
        mismatchPkg = null
        if (packageManager.getLaunchIntentForPackage(root) == null) return
        logWin(root, null, "öndeki pencereden")
        switchTo(root)
        check()
    }

    private fun switchTo(pkg: String) {
        if (disarida) { if (pkg == current) dondu(pkg) else disarida = false }
        if (pkg != current) {
            val now = System.currentTimeMillis()
            current?.let { markLeft(it, now) }
            // "işim var" deyip 3 dk dolmadan çıktı: haftalık aynada görünür (yalnız ilk çıkış)
            current?.let { prev -> Db.flagStr("nyAt_$prev").toLongOrNull()?.let { at -> if (now - at < 3 * 60_000L) Db.logInc("niyetKisa"); Db.setFlagStr("nyAt_$prev", "") } }
            // oturumdaki uygulamaya dönüş: kısa çıkışta sayaç dışarıda durmuş sayılır (kalan süreden devam);
            // uzun çıkışta (iş/ders ve akıllı oturumda 3 dk, diğerlerinde 30 sn) oturum biter, yeniden sorulur
            Db.sessionReturn(pkg, now)
            // tarayıcı yoklaması: kısa çıkışta kaldığı yerden; uzun çıkışta yeni ziyaret
            current?.let { prev -> if (prev in Oturum.BROWSERS && browserNextAsk > 0) browserLeft[prev] = longArrayOf(browserNextAsk - now, now) }
            current = pkg
            // kaynak uygulamaya girildi: bekletilen bildirimleri görülmüş sayılır (Bugün listesinde kalmasın)
            runCatching { NotifService.seenPkg(pkg) }
            if (pkg in Auto.TELEGRAM && Auto.tgUse < 0 && Db.flagStr("tgAsk") != Db.today()) {
                Db.setFlagStr("tgAsk", Db.today()); handler.postDelayed({ if (current == pkg) askTelegram(pkg) }, 1200)
            }
            webAccount(); web = null; webWarnAt = 0L; removeCheckin()
            browserNextAsk = if (pkg in Oturum.BROWSERS) {
                val b = browserLeft.remove(pkg)
                if (b != null && now - b[1] <= 3 * 60_000L) now + maxOf(b[0], 30_000L) else now + Oturum.tFor(pkg) * 60_000L
            } else 0L
            reelN = 0; reelLast = 0L; reelHiz.clear(); reelYavas = false; reelWarnAt = 0L; reelIdx = -1; ytIn = false; ytSeen.clear(); ytSig = emptySet()
            watchScroll(Db.featReels && Reels.watched(pkg), (Db.featReels && pkg.contains("youtube") && Reels.watched(pkg)) || pkg in Oturum.URL_BAR)
            runCatching { Koc.onSwitch(pkg) }
            Koc.onForeground(pkg)
            warnPkg = null
            fgSince = now
            lastReminder = fgSince
        }
    }

    // ---------------------------------------------------------------- akıllı oturum

    private var checkinView: View? = null
    private var checkinPkg: String? = null
    private var browserNextAsk = 0L
    private val browserLeft = HashMap<String, LongArray>()
    /** Üstte dokunulabilir küçük kart: metin + düğmeler; 30 sn cevap yoksa onTimeout */
    private var cardTimeout: Runnable? = null
    private fun showCard(pkg: String, text: String, buttons: List<Pair<String, () -> Unit>>, onTimeout: () -> Unit): Boolean {
        removeCheckin()
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(18).toFloat(); setColor(0xF2111111.toInt()); setStroke(dp(1), 0x55FFFFFF)
            }
        }
        box.addView(MetinView(this).apply { this.text = text; textSize = 15f; setTextColor(0xFFFFFFFF.toInt()); setLineSpacing(0f, 1.2f) })
        val row = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        buttons.forEachIndexed { k, (t, act) ->
            row.addView(MetinView(this).apply {
                this.text = t; textSize = 15f; setTextColor(if (k == 0) 0xFF7FC8A9.toInt() else 0xFFCCCCCC.toInt())
                setPadding(dp(4), dp(8), dp(20), dp(8)); setOnClickListener { removeCheckin(); act() }
            })
        }
        box.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        return try {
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
            val r = Runnable { removeCheckin(); onTimeout() }
            cardTimeout = r
            handler.postDelayed(r, 30_000L)
            true
        } catch (e: Exception) { lastError = "Kart gösterilemedi: $e"; false }
    }

    /** Gece mesajlaşma vicdan kartı: "N dk oldu, uyku daha önemli" · Bırakıyorum / Devam · 5 dk */
    private fun showNightCard(pkg: String) {
        if (checkinView != null && checkinPkg == pkg) return
        val step = Kapi.NIGHT_STEP
        showCard(pkg, Kapi.nightCardText(Kapi.nightUsed()), listOf(
            "Bırakıyorum" to {
                Db.logInc("nightBirak"); current = null; hideBar(); hideCounter()
                performGlobalAction(GLOBAL_ACTION_HOME); Unit
            },
            "Devam · $step dk" to {
                Kapi.addNight(step); Db.logInc("nightDevam")
                val n = System.currentTimeMillis(); Db.setSession(pkg, n, n + step * 60_000L)
                check()
            }
        )) {
            // cevap yok: olağan bekleme ekranı
            kick(GateActivity.friction(this, pkg, null, true, false, Kapi.nightGateText(pkg), null))
        }
    }

    /** Telegram ilk kez açılınca (ya da sonradan yüklenince) bir kez: ne için kullanıyorsun? */
    private fun askTelegram(pkg: String) {
        showCard(pkg, "Telegram'ı ne için kullanıyorsun? Gece ve odak saatlerinde buna göre davranacağım.", listOf(
            "Mesajlaşma" to { Auto.setTelegramUse(0); FocusService.poke() },
            "Kanal, video" to { Auto.setTelegramUse(1); FocusService.poke() },
            "İkisi de" to { Auto.setTelegramUse(2); FocusService.poke() }
        )) { }
    }

    /** "Hâlâ işin için mi?": oturumun içinde, üstte küçük bir kart. 30 sn cevap yoksa olağan bekleme ekranı. */
    private fun showCheckin(pkg: String, browser: Boolean) {
        if (checkinView != null && checkinPkg == pkg) return
        removeCheckin()
        val name = Apps.labelOf(this, pkg)
        val work = !browser && Db.flag("ltw_$pkg")
        val g = if (browser) 0 else Gece.sureli(pkg); val gecen = if (g > 0) Gece.gecen(this, g) else 0
        val ext = if (g > 0) Gece.adim(gecen) else maxOf(10, minOf(15, Oturum.tFor(pkg) / 2))
        val text = if (g > 0) "Uyku saatin. Bu gece ${Gece.grupAdi(g)} $gecen dk oldu. Yarına kalsa olur mu?"
            else if (!browser && !work && Oturum.niyet(pkg) && !Oturum.risky(pkg)) "$name: bakış süren doldu. Bırakıyor musun?"
            else Koc.checkinText(name, work, browser)
        val ok = showCard(pkg, text, listOf(
            "Bitir" to {
                if (browser) { Db.logInc("ltBitir"); browserNextAsk = 0L } else Oturum.onEnd(pkg)
                current = null; hideBar(); hideCounter()
                performGlobalAction(GLOBAL_ACTION_HOME); Unit
            },
            "Devam · $ext dk" to {
                if (browser) { Db.logInc("ltDevam"); browserNextAsk = System.currentTimeMillis() + ext * 60_000L }
                else Oturum.onContinue(pkg, if (g > 0) ext else 0)
                check()
            }
        )) {
            if (browser) { browserNextAsk = System.currentTimeMillis() + 5 * 60_000L; Db.logInc("ltSure") } else Oturum.expire(pkg)
            check()
        }
        if (ok) Db.logInc("ltSor") else if (!browser) Oturum.expire(pkg)
    }

    private fun removeCheckin() {
        cardTimeout?.let { handler.removeCallbacks(it) }; cardTimeout = null
        val v = checkinView ?: return
        checkinView = null; checkinPkg = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) { }
    }

    // ---------------------------------------------------------------- tarayıcı: yalnızca adres çubuğundaki site

    private var web: Oturum.Site? = null
    private var webWarnAt = 0L
    private var webCheckAt = 0L
    private var webAccAt = 0L
    /** Site izinleri: site → [bitiş, iş/ders(1/0), yoklama sayısı] (bellekte; servis yeniden başlarsa yeniden sorulur) */
    private val webGrant = HashMap<String, LongArray>()

    /**
     * Tarayıcıda dikkat dağıtıcı site: yalnızca adres çubuğu okunur (kişi yazarken okunmaz).
     * Site, uygulamasının kuralına uyar:
     *  - uygulaması serbestse serbest (süresi yine o uygulamanın/türün hakkına eklenir)
     *  - bekletmeliyse üstte kart: "Ne için?" İş/ders (T dk, yoklamalı) · 5 dk · Vazgeç
     *  - kapalıysa, hakkı dolduysa ya da uyku/namaz vaktiyse: uyarı, 20 sn sonra kapanır
     *  - kısa video yolu (/shorts, /reels, tiktok) kısıtlı saatte: uyarı, 20 sn sonra kapanır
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
        val hit = Oturum.site(node.text?.toString() ?: "")
        if (hit == null) { webAccount(); web = null; webWarnAt = 0L; if (checkinPkg == pkg) removeCheckin(); return }
        val old = web
        if (old != null && old.host == hit.host && old.short == hit.short) return
        webAccount()
        web = hit; webWarnAt = 0L; webAccAt = now
        webEval(pkg)
    }

    /** Sitede geçen süreyi uygulamasının hakkına ekler (iş/ders izni hariç) */
    private fun webAccount() {
        val w = web ?: return
        val now = System.currentTimeMillis()
        val sec = ((now - webAccAt) / 1000).toInt().coerceIn(0, 15)
        webAccAt = now
        val g = webGrant[w.host]
        if (g != null && g[1] == 1L && g[0] > now) return
        Oturum.addWeb(w.app, sec)
    }

    /** Tarayıcıda Reels, Shorts: yalnız plandaki serbest saatte. Medyacının işini yaptığı uygulamanınki hep uygulamadan: süresi orada sayılır. */
    private fun webKisa(w: Oturum.Site): Boolean = w.short && (Oturum.focusNow() || Plansiz.aktif || Medya.gerekli(w.app))

    /** Sitenin şu anki durumu: 0 serbest · 1 bekletmeli (kart) · 2 kapalı */
    private fun webVerdict(w: Oturum.Site): Int {
        if (Vicdan.tam) return 0
        if (Oturum.strictNow()) return 2
        if (webKisa(w)) return 2
        val installed = Apps.cache.any { it.pkg == w.app }
        if (installed) return when (val d = Policy.decide(this, w.app)) {
            is Policy.Decision.Allow -> 0
            is Policy.Decision.Block -> 2
            is Policy.Decision.Friction -> if (d.over != null) 2 else 1
        }
        if (Db.catRule(w.kind) == 2) return 2
        if (!Veli.open(w.kind)) return 2
        val lim = Policy.catLimit(w.kind)
        if (lim > 0 && Stats.catTodayMs(this, w.kind) / 60_000 >= lim) return 2
        return if (Oturum.focusNow() || Plansiz.aktif) 1 else 0
    }

    private fun webEval(pkg: String) {
        val w = web ?: return
        val now = System.currentTimeMillis()
        val g = webGrant[w.host]
        if (g != null && g[0] > now && !webKisa(w) && !Oturum.strictNow()) return
        if (g != null && g[0] <= now) {
            // iş/ders izni bitti: en çok iki yoklama, sonra kapanır
            if (g[1] == 1L && g[2] < 2 && !Oturum.strictNow()) { webCheckin(pkg, w, g); return }
            webGrant.remove(w.host); webClose(pkg, w, "Sitedeki süren doldu"); return
        }
        when (webVerdict(w)) {
            0 -> return
            1 -> webCard(pkg, w)
            else -> webClose(pkg, w, if (w.short) (if (Medya.gerekli(w.app)) "Reels'i uygulamasından izle, süren orada sayılıyor" else "Kısa videoya şu an yer yok") else "Şu an buna ayrılan zaman değil")
        }
    }

    private fun webCard(pkg: String, w: Oturum.Site) {
        if (checkinView != null && checkinPkg == pkg) return
        val t = Oturum.tFor(w.app)
        val workLeft = if (Db.workCap > 0) (Db.workCap - Stats.workUsedTotal(this) / 60_000).toInt().coerceAtLeast(0) else 0
        val wm = minOf(t, workLeft)
        val btns = ArrayList<Pair<String, () -> Unit>>()
        btns += "5 dk" to { webGrant[w.host] = longArrayOf(System.currentTimeMillis() + 5 * 60_000L, 0, 0); Db.logInc("i0") }
        if (wm > 0) btns += "İş/ders · $wm dk" to {
            webGrant[w.host] = longArrayOf(System.currentTimeMillis() + wm * 60_000L, 1, 0)
            Db.logAdd("workmin", wm); Db.logInc("i1")
        }
        btns += "Vazgeç" to { webGiveUp(pkg) }
        Db.logInc("webCard")
        showCard(pkg, "${w.host} · Ne için açıyorsun?", btns) { webGiveUp(pkg) }
    }

    private fun webCheckin(pkg: String, w: Oturum.Site, g: LongArray) {
        if (checkinView != null && checkinPkg == pkg) return
        val ext = maxOf(10, minOf(15, Oturum.tFor(w.app) / 2))
        showCard(pkg, Koc.checkinText(w.host, true, false), listOf(
            "Bitir" to { Db.logInc("ltBitir"); webGrant.remove(w.host); webGiveUp(pkg, counted = false) },
            "Devam · $ext dk" to { Db.logInc("ltDevam"); g[0] = System.currentTimeMillis() + ext * 60_000L; g[2]++; Db.logAdd("workmin", ext) }
        )) { Db.logInc("ltSure"); webGrant.remove(w.host); webClose(pkg, w, "Cevap gelmedi") }
        Db.logInc("ltSor")
    }

    /** Vazgeçti: ana ekrana döner (sayılır) */
    private fun webGiveUp(pkg: String, counted: Boolean = true) {
        if (counted) { Db.logInc("cancel"); Db.setFlagInt("cancelTotal", Db.flagInt("cancelTotal") + 1) }
        webAccount(); web = null
        if (current == pkg) { current = null; hideBar(); hideCounter(); performGlobalAction(GLOBAL_ACTION_HOME) }
    }

    private fun webClose(pkg: String, w: Oturum.Site, why: String) {
        if (webWarnAt > 0) return
        webWarnAt = System.currentTimeMillis()
        showNudge("Tarayıcıda ${w.host}. $why; 20 sn sonra kapanacak.")
        handler.postDelayed({
            if (current == pkg && web?.host == w.host && webWarnAt > 0) {
                Db.logInc("webKick")
                webAccount(); web = null
                kick(GateActivity.webInfo(this, pkg, w.host))
            }
        }, 20_000L)
    }

    // ---------------------------------------------------------------- kısa video

    private var reelN = 0           // bu girişteki kısa video sayısı
    private var reelWarnAt = 0L     // odakta ilk uyarı zamanı
    private var reelWarnN = 0
    private var reelIdx = -1
    private var reelLast = 0L
    private val reelHiz = ArrayDeque<Long>()      // son videolarda geçen süreler
    private val iz = Reels.Iz()                   // medyacı: akışta mı
    private var izAt = 0L
    /** Medyacının iş oturumu mu (Reels geri sayımı burada işler) */
    private fun medyaIs(pkg: String) = Medya.gerekli(pkg) && Db.isWork(pkg) && !Vicdan.tam
    private fun izBasladi() { if (Medya.leftMs() > 0) showNudge("Reels geri sayımın başladı: ${Medya.leftMin()} dk") else showNudge(Medya.bittiText()) }

    /** Birkaç saniyede bir: Reels bölümü ekranda mı? Süre akışta işler, çıkınca iş sayacına dönülür. */
    private fun izBak(pkg: String, now: Long) {
        if (now - izAt < 4000 || rootAsking) return
        izAt = now
        val ad = if (pkg.contains("youtube")) "$pkg:id/reel_recycler" else Db.flagStr("reelAd_$pkg")
        val h = resources.displayMetrics.heightPixels
        rootAsking = true
        rootExec.execute {
            val g = if (ad.isEmpty()) null else runCatching { Reels.ekranda(pkg, rootInActiveWindow, ad, h) }.getOrNull()
            handler.post {
                rootAsking = false
                if (current != pkg || !medyaIs(pkg)) return@post
                val once = iz.acik; val t = System.currentTimeMillis(); val ms = iz.bak(t, g, hemen = iz.gecen(t) >= Medya.leftMs())
                if (ms > 0) when (Medya.watch(ms)) {
                    Medya.Tur.AZ_KALDI -> showNudge("İş için Reels süren bitiyor: 2 dk. Bulduğunu kaydet.")
                    Medya.Tur.SIMDI_BITTI -> showNudge(Medya.bittiText())
                    else -> {}
                }
                if (!once && iz.acik) izBasladi()
                if (once && !iz.acik && reelLast > 0L) { Reels.sureYaz(t - reelLast); reelLast = 0L }
            }
        }
    }
    private var reelYavas = false                 // bu girişte "yavaşla" dendi mi
    private var balon: android.widget.TextView? = null
    private val balonGizle = Runnable { balon?.animate()?.alpha(0f)?.setDuration(500)?.withEndAction { balonKaldir() }?.start() }
    private fun balonKaldir() { val v = balon ?: return; balon = null; runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } }

    /** Kaçıncı Reels: üstte silik gri yuvarlak; her kaydırışta çıkar, kaybolur. Dokunuşu engellemez. */
    private fun balonGoster(n: Int, yazi: String = "$n") {
        handler.removeCallbacks(balonGizle)
        val v = balon ?: try {
            val t = MetinView(this).apply {
                textSize = 14f; setTextColor(0xE6FFFFFF.toInt()); gravity = Gravity.CENTER; minWidth = dp(38); minHeight = dp(38)
                setPadding(dp(9), 0, dp(9), 0)
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(19).toFloat(); setColor(0x80666666.toInt()) }
            }
            val sbId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val sb = if (sbId > 0) resources.getDimensionPixelSize(sbId) else dp(24)
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(t, WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = sb + dp(4) })
            balon = t; t
        } catch (e: Exception) { lastError = "Reels sayacı gösterilemedi: $e"; return }
        v.animate().cancel(); v.alpha = 1f; v.text = yazi
        handler.postDelayed(balonGizle, 1500)
    }

    /** Akış açıkken ara uyarılar: hızlı kaydırma (girişte bir kez), her 20 videoda soru, 60'ta düğmeli kart */
    private fun reelsAra(pkg: String, work: Boolean) {
        if (!reelYavas && Reels.hizli(reelHiz.toList())) { reelYavas = true; showNudge("Yavaşla: videoları görmeden geçiyorsun."); return }
        val n = Reels.toplam(); val s = Reels.soru(n, work) ?: return
        if (n % 60 != 0) { showNudge(s); return }
        showCard(pkg, s, listOf(
            (if (work) "Buldum, çık" else "Çık") to {
                val t = System.currentTimeMillis()
                Db.closeWorkSession(pkg, t); Db.setSession(pkg, t - 1, t - 1); Db.setGrant(pkg, 0L); Db.setOverPass(pkg, 0L); Db.logInc("reelsCik")
                current = null; hideBar(); hideCounter(); performGlobalAction(GLOBAL_ACTION_HOME); Unit
            },
            "Devam" to { }
        )) { }
    }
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
        if (pkg != current || !Db.featReels || !pkg.contains("youtube") || !Reels.watched(pkg)) return
        val now = System.currentTimeMillis()
        if (now - ytCheckAt < 250) {
            // sık olayları birleştir: kısa süre sonra bir kez daha bak (hızlı geçişler kaçmasın)
            handler.removeCallbacks(ytRecheck); handler.postDelayed(ytRecheck, 300); return
        }
        ytPoll()
    }

    private fun ytPoll() {
        val pkg = current ?: return
        if (!pkg.contains("youtube") || !Reels.watched(pkg)) return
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

    private fun countReel(pkg: String, now: Long) = Db.logToplu { countReel0(pkg, now) }
    private fun countReel0(pkg: String, now: Long) {
        val gap = if (reelLast > 0) now - reelLast else 0L
        reelLast = now
        reelN++
        Reels.sureYaz(gap)
        if (reelN > 1) { reelHiz.addLast(gap); if (reelHiz.size > 10) reelHiz.removeFirst() }
        val work = Db.isWork(pkg)
        // medyacı, işini yaptığı uygulamada "İş" diyerek girdi: günlük Reels süresi işler
        if (work && Medya.gerekli(pkg) && !Vicdan.tam) {
            Reels.sonAd?.let { a -> if (!pkg.contains("youtube") && a.startsWith("$pkg:") && Db.flagStr("reelAd_$pkg") != a) Db.setFlagStr("reelAd_$pkg", a) }
            val yeni = !iz.acik
            val t = Medya.watch(iz.video(now))
            Db.logInc("reelsIs"); Db.logInc("rw:$pkg"); balonGoster(Reels.toplam())
            when (t) {
                Medya.Tur.ACIK -> if (yeni) izBasladi() else reelsAra(pkg, true)
                Medya.Tur.AZ_KALDI -> showNudge("İş için Reels süren bitiyor: 2 dk. Bulduğunu kaydet.")
                Medya.Tur.SIMDI_BITTI -> showNudge(Medya.bittiText())
                Medya.Tur.KAPALI -> if (reelN <= 1) showNudge(Medya.bittiText()) else {     // mesajdan açılan tek video serbest
                    Db.logInc("reelsKick")
                    Db.closeWorkSession(pkg, now); Db.setSession(pkg, now - 1, now - 1); Db.setGrant(pkg, 0L); Db.setOverPass(pkg, 0L); Db.setWork(pkg, false)
                    if (Oturum.isLight(pkg)) Oturum.expire(pkg)
                    reelWarnAt = 0L; reelN = 0; reelLast = 0L; iz.kapat(now)
                    kick(GateActivity.reelsInfo(this, pkg, true).putExtra("kickMedya", true))
                }
            }
            return
        }
        Db.logInc("reels"); Db.logInc("rl:$pkg"); gap.coerceIn(0L, Medya.TEK).toInt().let { if (it > 0) Db.logAdd("kvMs", it) }
        if (KisaHak.on && !Vicdan.tam) balonGoster(KisaHak.bugun(), KisaHak.balon()) else balonGoster(Reels.toplam())
        if (Vicdan.tam) return
        // günlük kısa video sınırı: dolunca mesajdan açılan tek video serbest, kaydırma kapatır
        var soylendi = false
        if (KisaHak.on) { val sure = KisaHak.sure; val kalanMs = if (sure) KisaHak.kalanMs() else 0L
            // süreyle: dolduğu ilk kaydırmada söylenir, sonrakinde kapanır
            val ilk = sure && kalanMs <= 0 && Db.flagStr("kvBitti") != Db.today()
            if (ilk) Db.setFlagStr("kvBitti", Db.today())
            val kalan = if (!sure) KisaHak.tavan() - KisaHak.bugun() else if (kalanMs > 0 || ilk) 99 else -1
            if (kalan < 0) {
                if (reelN <= 1) { showNudge(KisaHak.bittiYazi()); return }
                Db.logInc("kvDoldu"); Db.closeWorkSession(pkg, now); Db.setSession(pkg, now - 1, now - 1); Db.setGrant(pkg, 0L); Db.setOverPass(pkg, 0L); if (work) Db.setWork(pkg, false)
                if (Oturum.isLight(pkg)) Oturum.expire(pkg)
                reelWarnAt = 0L; reelN = 0; reelLast = 0L
                kick(GateActivity.reelsInfo(this, pkg, work).putExtra("kickHak", true)); return
            }
            if (sure) { if (ilk) { soylendi = true; showNudge(KisaHak.bittiYazi()) } else if (kalanMs <= 5 * 60_000L && KisaHak.tavan() >= 15 && Db.flagStr("kvAz") != Db.today()) { Db.setFlagStr("kvAz", Db.today()); soylendi = true; showNudge("5 dakikalık kısa video süren kaldı.") } }
            else if (kalan == 0) { soylendi = true; showNudge("Bu, bugünkü son kısa videon.") } else if (kalan == 5 && KisaHak.tavan() >= 15) { soylendi = true; showNudge("5 kısa video hakkın kaldı.") }
        }
        // akıllı oturum (bağlantıdan ya da niyetle açılan gerekli uygulama): bağlantıdaki tek video serbest, kaydırma yok.
        // Mod ne olursa olsun geçerli; ikinci kısa videoda kapanır ve oturum biter.
        if (Oturum.isLight(pkg) && Db.sessionEnd(pkg) > now) {
            if (reelN <= 1) return
            if (reelN == 2) { showNudge("Kısa videoda kaydırma yok. Bir daha kaydırırsan kapanır."); return }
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
        if (!focus) { if (!soylendi) reelsAra(pkg, false); return }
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
        // akıştan çıkış: son videoda geçen süre de iş için Reels süresine yazılır
        if (pkg == current && reelLast > 0L) { Reels.sureYaz(now - reelLast); reelLast = 0L }
        if (iz.acik) { val ms = iz.kapat(now); if (medyaIs(pkg)) Medya.ekle(ms) }
        if (Db.sessionEnd(pkg) > now && Db.sessionLeft(pkg) == 0L) {
            Db.setSessionLeft(pkg, now)
            if (Db.isWork(pkg)) Db.closeWorkSession(pkg, now)      // dışarıdaki süre iş sayılmaz
        }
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

    /** Son kural kontrolünün adımları (yük kaydında hangi adımın sürdüğü) */
    private val checkParts = ArrayList<Pair<String, Long>>(6)

    fun check() {
        checkParts.clear()
        try { checkInner() } catch (e: Exception) { lastError = e.toString() }
    }

    private fun checkInner() {
        // son uygulamalar ekranı öndeyken dokunma; gerçekten çıkıldıysa (öndeki pencere başkasınınsa) devam
        if (inRecents) {
            val root = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            if (root == null || root in homePkgs || root == "com.android.systemui") {
                // ana ekranda oturulurken de mod (Rahatsız Etmeyin) zamanında değişsin; pencere açılmaz
                if (System.currentTimeMillis() - recentsAt > 5000) applyMode(Policy.current().mode)
                return
            }
            inRecents = false; if (root == current) dondu(root)
        }
        if (disarida) { applyMode(Policy.current().mode); return }
        var t = System.nanoTime()
        fun lap(n: String) { val x = System.nanoTime(); checkParts += n to (x - t); t = x }
        val active = Policy.current()
        applyMode(active.mode)
        lap("mod")

        val pkg = current
        if (pkg == null || pkg == packageName) {
            hideBar(); hideCounter()
            applyGray(active.mode, null)
            return
        }
        applyGray(active.mode, pkg)

        val d = Policy.decide(this, pkg)
        lap("karar")
        // akıllı oturum bitti: önce oturumun içinde yoklama (en çok iki kez), sonra olağan bekleme ekranı
        // gece mesajlaşma (WhatsApp gibi): 5 dk dolunca kapı yerine vicdan kartı; gecelik toplam dolunca olağan bekleme
        if (d is Policy.Decision.Friction && Kapi.nightMsg(pkg) && Kapi.pureOpen(pkg) && !Kapi.pureFree(pkg)) {
            val end = Db.sessionEnd(pkg); val now0 = System.currentTimeMillis()
            if (end > 0 && now0 - end < 10 * 60_000L) { showNightCard(pkg); return }
        }
        if (d is Policy.Decision.Friction && d.over == null && !d.workOnly && Oturum.isLight(pkg)) {
            // niyet uygulaması (gerekli, yapay zekâ): kart her seferinde; karar kişide
            val free = Oturum.niyetNow(pkg) && !Oturum.risky(pkg)
            if (free || (Oturum.checkins(pkg) < 2 && !Oturum.strictNow())) { showCheckin(pkg, browser = false); return }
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
        if (d !is Policy.Decision.Allow && shouldDefer(pkg)) return
        when (d) {
            is Policy.Decision.Block -> { runCatching { Smart.logBlock(pkg) }; kick(GateActivity.block(this, pkg, d.reason, d.tasks)) }
            is Policy.Decision.Friction -> kick(GateActivity.friction(this, pkg, null, d.expired, d.workOnly, d.reason, d.over))
            is Policy.Decision.Allow -> {
                // tarayıcı: odak saatinde uzun oturumda yoklama
                if (pkg in Oturum.BROWSERS && browserNextAsk > 0 && System.currentTimeMillis() >= browserNextAsk && Oturum.focusNow() && !Oturum.strictNow())
                    showCheckin(pkg, browser = true)
                updateBar(pkg); lap("çubuk")
                remind(pkg); lap("hatırlatma")
                if (!counterRunning && counted(pkg)) { counterRunning = true; handler.post(counterTick) }
            }
        }
    }

    /** Telefonun kendi ana ekran / son uygulamalar paketleri (bizimki hariç) */
    private val homePkgs: Set<String> by lazy {
        val known = setOf("com.miui.home", "com.mi.android.globallauncher", "com.android.launcher3", "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher", "com.huawei.android.launcher", "com.oppo.launcher", "com.bbk.launcher2", "com.android.quickstep")
        val found = runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        (known + found) - packageName
    }
    @Volatile private var recentsAt = 0L
    @Volatile private var inRecents = false
    private var deferPkg: String? = null
    private var deferN = 0

    /**
     * Son uygulamalarda karta basılı tutma ya da geçiş animasyonu sürerken ana ekrana atmak ve bekleme ekranı açmak
     * telefonun animasyonunu kilitliyor (Xiaomi): ekran gerçekten o uygulamaya geçene kadar biraz beklenir (en çok ~3 sn).
     */
    private fun shouldDefer(pkg: String): Boolean {
        val now = System.currentTimeMillis()
        val root = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        val busy = now - recentsAt < 1500 || (root != null && root != pkg && root in homePkgs)
        if (!busy) { deferPkg = null; deferN = 0; return false }
        if (deferPkg != pkg) { deferPkg = pkg; deferN = 0 }
        if (deferN >= 4) { deferPkg = null; deferN = 0; return false }
        deferN++
        handler.postDelayed({ check() }, 750)
        return true
    }

    private fun kick(gate: Intent) {
        current = null
        hideBar()
        hideCounter()
        performGlobalAction(GLOBAL_ACTION_HOME)
        gate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val at = android.os.SystemClock.elapsedRealtime()
        handler.postDelayed({ try { startActivity(gate) } catch (_: Exception) { } }, 350)
        handler.postDelayed({ kapiBak(at) }, 3400)
    }

    /** Uygulama kapatıldı ama bekleme ekranı gelmediyse: telefon arka planda pencere açtırmıyor. Kişi "tak diye kapandı" sanmasın, nedeni söylenir */
    internal fun kapiBak(at: Long) {
        if (GateActivity.sonAcilis >= at || !runCatching { (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive }.getOrDefault(true)) return
        Db.setFlag(KAPI_YOK, true); val t = Perms.kapiNeden(); runCatching { Perms.kapiBildir(this, t) }
        showCard(packageName, "Bekleme ekranını açamadım. $t", listOf("İzni aç" to { kapiIzni() }, "Kapat" to { })) { }
    }
    /** İzin kapalıyken ayar sayfası da açılmayabilir: o zaman bildirim paneli iner, oradaki bildirim açar */
    private fun kapiIzni() { runCatching { startActivity(Perms.kapiAc(this)) }
        handler.postDelayed({ if (runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() != packageName) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }, 1500) }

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
        // gece serbest mesajlaşma: sayaç yok
        if (Kapi.nightMsg(pkg) && Kapi.pureFree(pkg)) return false
        if (Apps.cache.isEmpty()) runCatching { Apps.load(this) }
        if (Auto.kindOf(pkg) != Auto.NONE) return true
        if (Policy.watched(pkg)) return true
        val m = Policy.current().mode
        return pkg in m.friction || pkg in m.block
    }

    /** false dönerse sayaç durur. */
    private var tcKey = ""; private var tcAt = 0L; private var tcVal = 0L
    private fun todayCached(key: String, now: Long, f: () -> Long): Long {
        if (key != tcKey || now - tcAt > 20_000L || now < tcAt) { tcKey = key; tcAt = now; tcVal = f() }
        return tcVal + (now - tcAt)
    }

    private fun updateCounter(): Boolean {
        val pkg = onde
        val warning = pkg != null && warnPkg == pkg && warnUntil > System.currentTimeMillis()
        if (pkg == null || (!warning && !counted(pkg))) { hideCounter(); return false }
        val now = System.currentTimeMillis()
        val end = Db.sessionEnd(pkg)
        val kind = Auto.kindOf(pkg)
        // bugünkü toplam her saniye yeniden hesaplanmaz: 20 sn'de bir sorulur, arada geçen süre eklenir
        val today = when {
            !Usage.granted(this) -> ""
            kind != Auto.NONE && Policy.catLimit(kind) > 0 ->
                "  ·  ${Auto.kindName(kind).lowercase(java.util.Locale("tr"))} ${todayCached("k$kind", now) { Stats.catTodayMs(this, kind) } / 60_000}/${Policy.catLimit(kind)} dk"
            else -> "  ·  bugün ${Usage.fmt(todayCached(pkg, now) { Usage.todayMs(this, pkg) })}"
        }
        // ileri sayım: bu girişten beri geçen süre; oturum varsa sınırı da yazar
        val sec = ((now - fgSince) / 1000).coerceAtLeast(0)
        val start = Db.sessionStart(pkg)
        val limit = if (end > now && start in 1 until end) "  /  ${((end - start) / 60_000)} dk" else ""
        val work = Db.isWork(pkg)
        // oturum varsa kalan süre gösterilir (çıkıp girince sayaç sıfırdan başlıyor gibi görünmesin)
        val rem = if (end > now && start in 1 until end) (end - now) / 1000 else -1L
        val remText = if (rem >= 0) String.format(java.util.Locale.US, "%d:%02d kaldı", rem / 60, rem % 60) else ""
        // medyacı akıştayken yalnız Reels geri sayımı görünür; iş süresi arkada işler, çıkınca kalanından sürer
        if (medyaIs(pkg)) izBak(pkg, now)
        val reels = if (iz.acik && medyaIs(pkg)) { val s = (Medya.leftMs() - iz.gecen(now)).coerceAtLeast(0L) / 1000
            if (s <= 0) "Reels süren bitti" else String.format(java.util.Locale.US, "Reels  ·  %d:%02d kaldı", s / 60, s % 60) } else null
        val text = when {
            warning -> "${((warnUntil - now) / 1000) + 1} sn sonra kapanacak"
            rem >= 0 && !work -> remText + today
            reels != null -> reels
            rem >= 0 && work -> "iş/ders  ·  $remText"
            work -> "iş/ders  ·  " + String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60) + limit
            else -> String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60) + limit + today
        }.let { full ->
            // dokununca kısa görünüm: yalnızca süre
            if (Db.flag("counterCompact") && !warning && reels == null) (if (rem >= 0) remText else String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60)) else full
        }
        val tv = counter ?: try {
            val v = MetinView(this).apply {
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
            val v = MetinView(this).apply {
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
            val v = MetinView(this).apply {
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
        Toast.makeText(this, Dil.t("${Apps.labelOf(this, pkg)}: bu oturum $session$today"), Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        Db.setFlagStr("focusOff", System.currentTimeMillis().toString())
        hideBar()
        hideCounter()
        removeNudge()
        removeCheckin()
        balonKaldir()
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

/**
 * Odak servisinin yükü (Ayarlar › Sorun giderme › Pencere kaydı): dakika dakika kaç olay işlendi,
 * toplam ne kadar sürdü. Telefon kastığında "servis mi, değil mi" sorusunu sayıyla cevaplamak için.
 */
object Yuk {
    private var start = 0L; private var ev = 0; private var other = 0; private var ns = 0L; private var max = 0L
    private val log = ArrayList<String>()
    private val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT)

    /** event: erişilebilirlik olayı mı (değilse sayaç/kontrol döngüsü) */
    private var maxTag = ""
    fun add(dt: Long, event: Boolean = true, tag: String) = add(dt, event) { tag }
    /** tag yalnız en uzun iş olursa hesaplanır (ucuz kalsın) */
    fun add(dt: Long, event: Boolean = true, tag: (() -> String)? = null) = synchronized(this) {
        val now = System.currentTimeMillis()
        if (start == 0L) start = now
        if (now - start >= 60_000L) roll(now)
        if (event) ev++ else other++
        ns += dt; if (dt > max) { max = dt; maxTag = runCatching { tag?.invoke() ?: "" }.getOrDefault("") }
    }

    private fun line(): String {
        val ms = ns / 1_000_000; val pct = ns / 1_000_000.0 / 600.0   // 60 sn'nin yüzdesi
        return "${fmt.format(java.util.Date(start))}  $ev olay + $other döngü · ${ms} ms (%${String.format(java.util.Locale.US, "%.1f", pct)}) · en uzun ${max / 1_000_000} ms${if (maxTag.isNotEmpty() && max > 100_000_000L) " ($maxTag)" else ""}"
    }

    private fun roll(now: Long) {
        log.add(0, line()); while (log.size > 15) log.removeAt(log.size - 1)
        start = now; ev = 0; other = 0; ns = 0L; max = 0L; maxTag = ""
    }

    fun summary(): String = synchronized(this) {
        if (start == 0L) return "Kayıt yok (Odak servisi kapalı ya da yeni açıldı)."
        (listOf(line() + "  ← şu an") + log).joinToString("\n")
    }
}
