package com.humam.sade

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.provider.MediaStore
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.abs

/**
 * Ana ekran.
 *  yukarı kaydır → uygulamalar + arama     aşağı kaydır → bildirim paneli
 *  çift dokun → kilitle                    boş alana uzun bas → ayarlar
 *  uygulamaya uzun bas → favori, isim, klasör, limit, engel, gri, bildirim...
 */
class MainActivity : BaseActivity() {

    private lateinit var root: FrameLayout
    private var designBar: View? = null
    private val designApply = android.view.ViewTreeObserver.OnGlobalLayoutListener { if (Look.colored) Design.apply(root) }
    private lateinit var home: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var favBox: LinearLayout
    private lateinit var prayerTv: TextView
    private lateinit var modeTv: TextView
    private lateinit var yolTv: TextView
    private lateinit var warnTv: TextView
    private var tipPad = IntArray(4)
    private lateinit var notifTv: TextView
    private lateinit var dots: DotsView
    private lateinit var addPageTv: TextView
    private lateinit var tipTv: TextView
    private var tipId: String? = null
    private lateinit var pager: Pager
    private lateinit var tasksPage: TasksPage
    private lateinit var todayPage: TodayPage
    private val boardEditors = mutableListOf<BoardEditor>()
    /** Dokunuş bir pano yüzeyinde başladıysa sayfa kaydırma devre dışı */
    private var touchOnBoard = false
    private lateinit var yolPage: YolSayfa
    private val quranPage by lazy { ReaderPage(this, quran = true) }
    private val bookPage by lazy { ReaderPage(this, quran = false) }
    private val kartPage by lazy { KartPage(this) }
    private var webMode = false
    private lateinit var contentCard: LinearLayout
    private lateinit var contentText: TextView
    private lateinit var contentSrc: TextView
    private lateinit var search: EditText
    private lateinit var listView: ListView
    private lateinit var gestures: GestureDetector
    private val adapter = RowAdapter()
    private var apps: List<AppEntry> = emptyList()
    private var folder: String? = null
    private var themeStamp = ""

    private val statusDebounce = Runnable { refreshStatus() }

    private val ticker = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, 30_000)
        }
    }

    // ------------------------------------------------------------ yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // son sayfada "Başlayalım"a basmadan ana ekran tuşuyla çıkılmışsa kurulum bitmiş sayılır; her açılışta geri gelmesin
        if (Db.flag("setupDone") && Db.flag("setupRunning") && !SetupActivity.active) Db.setFlag("setupRunning", false)
        root = FrameLayout(this)
        setContentView(root)
        root.viewTreeObserver.addOnGlobalLayoutListener(designApply)
        build()
        if (savedInstanceState == null && intent?.hasExtra(EXTRA_PAGE) != true && acilis() != P_HOME) goLogical(acilis())

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                // yatay: sayfalar arası (çekmece kapalıyken)
                if (abs(dx) > abs(dy) * 1.3f && abs(dx) > dp(70)) {
                    if (drawer.visibility == View.VISIBLE || touchOnBoard || dragDone) return false
                    val t = if (dx > 0) pager.page - 1 else pager.page + 1
                    if (t < 0) edgeBump(-1) else if (t > lastPage()) edgeBump(1)
                    goPhys(t)
                    return true
                }
                if (abs(dy) < abs(dx) || abs(dy) < dp(70)) return false
                // dikey hareketler yalnızca ana sayfada (yan sayfalar kaydırılabilir listeler)
                if (drawer.visibility != View.VISIBLE && pager.page != homeIdx()) return false
                if (drawer.visibility == View.VISIBLE) {
                    if (dy > 0 && !listView.canScrollVertically(-1)) { closeDrawer(); return true }
                    return false
                }
                runGesture(if (dy < 0) Gestures.UP else Gestures.DOWN)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (drawer.visibility == View.VISIBLE || pager.page != homeIdx()) return false
                runGesture(Gestures.DOUBLE)
                return true
            }
        })
        gestures.setIsLongpressEnabled(false)
    }

    /** Tema/yazı tipi değişince arayüzü yeniden kurar. */
    private fun build() {
        Look.load()
        Look.applyWindow(this)
        themeStamp = "${Db.theme}/${Db.font}/${Db.textSize}/${Db.favStyleRaw}/${Fikir.enabled}/${Look.icons}${Look.harf}/${Pages.orderKey()}/${Avlu.acik}/${Ev.iz()}${Dil.kod}/${Look.paintMode}/${Wall.stamp(this)}/${konukHesap()}"
        konukMu = konukHesap()
        root.removeAllViews(); duzenV = null; val dersti = ders != null; ders = null
        root.rootBg()
        val keepKind = if (::pager.isInitialized) kindAt(pager.page) else Gestures.action(Gestures.HOME).let { if (it >= Gestures.PAGE && Db.flag("setupDone")) it - Gestures.PAGE else P_HOME }
        home = buildHome()
        tasksPage = TasksPage(this)
        todayPage = TodayPage(this)
        yolPage = if (Avlu.acik) AvluPage(this) else YolPage(this)
        pager = Pager(this).apply { onPage = { p -> boardEditors.forEach { it.setEditing(false) }; onPageShown(p) } }
        drawer = buildDrawer().apply { visibility = View.GONE }
        root.addView(pager, FrameLayout.LayoutParams(MATCH, MATCH))
        altKur()
        root.addView(drawer, FrameLayout.LayoutParams(MATCH, MATCH))
        if (dersti && IlkDers.gerekli()) root.post { if (ders == null) dersKur() }
        // özel tasarım açıkken her sayfanın üstünde: bitir
        designBar = null
        if (Look.paintMode) root.addView(LinearLayout(this).apply {
            designBar = this
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(36), dp(18), dp(12))
            setBackgroundColor(Look.accent)
            addView(label("Özel tasarım · karta dokun, rengi değişsin", 14f, Look.bg), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label("Bitir ✓", 16f, Look.bg).apply { setPadding(dp(14), dp(6), 0, dp(6)) })
            setOnClickListener {
                buzz(); Db.setFlag("designMode", false)
                toast("Renkler kaydedildi")
                build()
            }
        }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))
        buildPages()
        // açılışta istenen sayfa (kısayol, bildirim) düzen oturmadan gelmişse o açılır
        pager.post { val k = istenen.takeIf { it >= 0 } ?: keepKind; istenen = -1; pager.go(phys(k).takeIf { it >= 0 } ?: homeIdx(), false); altBoya() }
    }
    private var istenen = -1

    // ---------------------------------------------------------------- başka ana ekran kullanan ("konuk"): alt menü, kaldığı yer

    /** Ana ekranı başka bir uygulama olan: burası sıradan bir uygulama gibi açılır. Sade ekranı seçip henüz vermemiş olan sayılmaz */
    private fun konukHesap() = Db.flag("setupDone") && !Perms.isDefaultHome(this) && (!Koruma.ev || Perms.evVardi())
    private var konukMu = false
    private var altBar: LinearLayout? = null; private var altUyari: TextView? = null; private val altDugme = HashMap<Int, View>(); private var tam = false
    private val altBak = android.view.ViewTreeObserver.OnGlobalLayoutListener { altGor() }
    fun tamEkran(on: Boolean) { tam = on; altGor() }
    private fun altGor() { val b = altBar ?: return; if (!::pager.isInitialized) return
        val klavye = if (android.os.Build.VERSION.SDK_INT >= 30) root.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true else root.height < resources.displayMetrics.heightPixels * 3 / 4
        val g = !tam && !klavye; val v = if (g) View.VISIBLE else View.GONE; if (b.visibility != v) b.visibility = v
        val ust = altUyari?.takeIf { it.visibility == View.VISIBLE && g }?.let { dp(46) } ?: 0; val lp = pager.layoutParams as FrameLayout.LayoutParams; val alt = if (g) dp(60) else 0
        if (lp.bottomMargin != alt || lp.topMargin != ust) { lp.bottomMargin = alt; lp.topMargin = ust; pager.layoutParams = lp } }
    private fun altKur() { altBar = null; altUyari = null; altDugme.clear(); if (!konukMu) return
        root.viewTreeObserver.removeOnGlobalLayoutListener(altBak); root.viewTreeObserver.addOnGlobalLayoutListener(altBak)
        val yol = Db.featYol && !Tips.pageOff(P_YOL)
        fun dugme(ikon: Int, ad: String, kind: Int, f: () -> Unit) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = Dil.t(ad)
            addView(ImageView(context).apply { setImageResource(ikon); setColorFilter(Look.gray) }, LinearLayout.LayoutParams(dp(23), dp(23)))
            addView(label(ad, 11.5f, Look.gray).apply { maxLines = 1; gravity = Gravity.CENTER; setPadding(0, dp(3), 0, 0) }); setOnClickListener { buzz(); f() }; if (kind >= 0) altDugme[kind] = this }
        altBar = LinearLayout(this).apply { setBackgroundColor(Look.bg); isClickable = true
            val l = listOf(if (yol) dugme(R.drawable.ic_yol, "Ahiret", P_YOL) { altGit(P_YOL) } else dugme(R.drawable.ic_bugun, "Bugün", P_TODAY) { altGit(P_TODAY) }, dugme(R.drawable.ic_kuran, "Kur'an", P_KURAN) { altGit(P_KURAN); quranPage.refresh() },
                dugme(R.drawable.ic_gorev, "Görevler", P_TASKS) { altGit(P_TASKS) }, dugme(R.drawable.ic_pano, "Pano", P_PANO) { altGit(P_PANO) }, dugme(R.drawable.ic_tune, "Ayarlar", -1) { openSettings() })
            l.forEach { addView(it, LinearLayout.LayoutParams(0, MATCH, 1f)) } }
        root.addView(altBar, FrameLayout.LayoutParams(MATCH, dp(60), Gravity.BOTTOM))
        altUyari = label("Koruma durdu. Aç  ›", 15f, android.graphics.Color.WHITE).apply { gravity = Gravity.CENTER; setBackgroundColor(android.graphics.Color.rgb(196, 48, 54)); visibility = View.GONE; setOnClickListener { warnTv.performClick() } }
        root.addView(altUyari, FrameLayout.LayoutParams(MATCH, dp(46), Gravity.TOP)); altGor() }
    /** Menüden geçiş: aradaki sayfalar önünden akmaz */
    private fun altGit(p: Int) { if (Tips.pageOff(p)) { sayfaAc(p); return }; val i = phys(p); if (i >= 0) pager.go(i, false) }
    private fun altBoya() { if (altBar == null) return; val k = slots.getOrNull(pager.page)?.kind
        for ((kind, v) in altDugme) { val c = if (kind == k) Look.accent else Look.gray; v.isSelected = kind == k; (v as LinearLayout).let { (it.getChildAt(0) as ImageView).setColorFilter(c); (it.getChildAt(1) as TextView).setTextColor(c) } } }

    // parmağı takip eden sayfa kaydırma
    private var dragX = 0f; private var dragY = 0f; private var dragging = false; private var dragDone = false
    private var dragEdgeOnly = false
    private var vt: android.view.VelocityTracker? = null

    private fun dragTouch(ev: MotionEvent): Boolean {
        if (!::pager.isInitialized || drawer.visibility == View.VISIBLE) return false
        val w = pager.width.takeIf { it > 0 } ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragX = ev.rawX; dragY = ev.rawY; dragging = false; dragDone = false
                val slot = slots.getOrNull(pager.page)
                val edge = dp(48)
                @Suppress("UNUSED_VARIABLE") val unusedE = edge
                dragEdgeOnly = false
                vt?.recycle(); vt = android.view.VelocityTracker.obtain(); vt?.addMovement(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1 && !dragging) return false   // iki parmak: yakınlaştırma
                vt?.addMovement(ev)
                val dx = ev.rawX - dragX; val dy = ev.rawY - dragY
                if (!dragging) {
                    if (dragEdgeOnly || touchOnBoard) return false
                    if (abs(dx) > dp(18) && abs(dx) > abs(dy) * 1.5f) {
                        dragging = true
                        // çocuklara iptal gönder (liste tıklaması vb. tetiklenmesin)
                        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                        super.dispatchTouchEvent(cancel); cancel.recycle()
                    } else return false
                }
                val base = pager.page * w
                val x = (base - dx).toInt().coerceIn(0, lastPage() * w)
                pager.scrollTo(x, 0)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) { vt?.recycle(); vt = null; return false }
                vt?.addMovement(ev); vt?.computeCurrentVelocity(1000)
                val v = vt?.xVelocity ?: 0f
                vt?.recycle(); vt = null
                val dx = ev.rawX - dragX
                dragging = false; dragDone = true
                val target = when {
                    dx < -w * 0.25f || v < -dp(600) -> pager.page + 1
                    dx > w * 0.25f || v > dp(600) -> pager.page - 1
                    else -> pager.page
                }
                if (target != pager.page && target in 0..lastPage()) { buzz(); goPhys(target) } else {
                    pager.go(pager.page)
                    if (target < 0) edgeBump(-1) else if (target > lastPage()) edgeBump(1)
                }
                return true
            }
        }
        return false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // özel tasarım: dokunuş yalnızca renk değiştirir (üstteki "Bitir" şeridi hariç)
        if (Look.paintMode) {
            val bar = designBar
            val r = android.graphics.Rect()
            if (bar != null && bar.getGlobalVisibleRect(r) && r.contains(ev.rawX.toInt(), ev.rawY.toInt())) return super.dispatchTouchEvent(ev)
            // kaydırma olarak iletilen olaylar normal yoldan geçer (sayfa kaydırma da burada)
            return Design.filter(root, ev) { e -> dispatchNormal(e) }
        }
        return dispatchNormal(ev)
    }

    // ana ekranda boş yere basılı tutma: içteki kaydırma alanı dokunuşu yuttuğu için burada, en üstte ölçülür
    private var basX = 0f; private var basY = 0f
    private val bosBas = Runnable {
        if (duzenV != null || drawer.visibility == View.VISIBLE || dragging || isFinishing) return@Runnable
        val c = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, basX, basY, 0); super.dispatchTouchEvent(c); c.recycle()
        dragDone = true; duzenAc()
    }
    private fun bosBasma(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(bosBas); basX = ev.rawX; basY = ev.rawY
                if (duzenV == null && ::pager.isInitialized && drawer.visibility != View.VISIBLE && pager.page == homeIdx() && !Look.paintMode && !tiklanir(home, ev.rawX, ev.rawY))
                    handler.postDelayed(bosBas, android.view.ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(ev.rawX - basX) > dp(12) || abs(ev.rawY - basY) > dp(12)) handler.removeCallbacks(bosBas)
            else -> handler.removeCallbacks(bosBas)
        }
    }
    /** Parmağın altında düğme, kart ya da dokunulan bir yazı var mı */
    private fun tiklanir(v: View, x: Float, y: Float): Boolean {
        if (v.visibility != View.VISIBLE) return false
        val p = IntArray(2); v.getLocationOnScreen(p)
        if (x < p[0] || x >= p[0] + v.width || y < p[1] || y >= p[1] + v.height) return false
        if (v is TextView && v.text.isNullOrEmpty()) return false
        return v.isClickable || v.isLongClickable || (v is android.view.ViewGroup && (0 until v.childCount).any { tiklanir(v.getChildAt(it), x, y) })
    }

    private fun dispatchNormal(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            touchOnBoard = false
            val slot = if (::pager.isInitialized) slots.getOrNull(pager.page) else null
            // okuyucu yakınlaştırılmışken sayfa kaymasın
            if (slot != null && ((slot.kind == P_KURAN && quranPage.holdsTouch(ev.rawX)) || (slot.kind == P_OKU && bookPage.holdsTouch(ev.rawX)) || (slot.kind == P_TASKS && tasksPage.holdsTouch(ev.rawX, ev.rawY)) || (slot.kind == P_YOL && yolPage.holdsTouch(ev.rawX, ev.rawY)))) touchOnBoard = true
            if (slot != null && slot.kind == P_PANO) {
                val edge = dp(48)
                val inEdge = ev.rawX < edge || ev.rawX > root.width - edge
                val ed = boardEditors.getOrNull(slot.board)
                val cv = ed?.canvasView
                // düzenleme kapalıyken pano resim gibi: her yerinden sayfa kaydırılır
                @Suppress("UNUSED_VARIABLE") val unusedEdge = inEdge
                if (cv != null && ed.editing) {
                    // düzenlerken panonun tamamı (araçlar, yazma alanı dahil) sayfa kaydırmaz; çıkmak için "Bitti"
                    val v = ed.view
                    val loc = IntArray(2); v.getLocationOnScreen(loc)
                    touchOnBoard = ev.rawX >= loc[0] && ev.rawX <= loc[0] + v.width && ev.rawY >= loc[1] && ev.rawY <= loc[1] + v.height
                }
            }
        }
        // okurken yazı seçildiyse parmak kalkmadan sağa-sola kaymak sayfa değiştirmesin
        else if (ev.actionMasked == MotionEvent.ACTION_MOVE && !touchOnBoard && !dragging && ::pager.isInitialized && slots.getOrNull(pager.page)?.kind == P_OKU && bookPage.selecting()) touchOnBoard = true
        bosBasma(ev)
        if (duzenV != null) return super.dispatchTouchEvent(ev)   // düzenlerken kaydırma, çift dokunma yok
        if (dragTouch(ev)) return true
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private var setupOffered = false
    private var crashAsked = false

    override fun onResume() {
        super.onResume()
        // sade ekran gerçekten ana ekran olduysa seçim de odur
        if (!Koruma.ev && Perms.isDefaultHome(this)) Koruma.ev = true
        // ana ekran son uygulamalarda görünmez; sıradan uygulama gibi kullananda görünür
        runCatching { getSystemService(android.app.ActivityManager::class.java).appTasks.firstOrNull { it.taskInfo?.id == taskId }?.setExcludeFromRecents(!konukHesap()) }
        Kisayol.kur(this)
        Veli.kapat()        // ayarlardan çıkıldı: velinin yetkisi biter
        // aynı sayfaya geri dönüldü (ekran kapanıp açıldı, başka uygulamadan gelindi): yarıda kalan bir şey yok
        if (!homeIntent && ::pager.isInitialized && pager.page == devamPage) Devam.clear()
        homeIntent = false; devamPage = -1; onde = true
        loadKisiler()   // izin telefonun ayarından verilip dönülmüş olabilir
        Veli.migrate()
        if (Db.flag("setupDone") && !Db.flag("tourSeen")) Db.setFlag("tourSeen", true)
        Gunluk.ensure(this)   // geçmiş günlerin özeti (günde bir kez, arka planda)
        // aynı anda tek pencere: çökme kaydı varsa önce o, uygulama türü sorusu sonraki dönüşte
        val cokme = if (crashAsked) null else Crash.pending(this)
        val dersVar = IlkDers.gerekli()
        if (duzenV == null && cokme == null && !dersVar) runCatching { Auto.sosyalSor(this) }
        if (!crashAsked) {
            crashAsked = true
            cokme?.let { txt ->
                choose("Uygulama son kullanımda çöktü\nKaydı göndermen hatanın bulunmasını sağlar. Kişisel bilgi içermez.", listOf("Kaydı gönder", "Sil")) { w ->
                    if (w == 0) Crash.send(this, txt) else Crash.clear(this)
                }
            }
        }
        if (cokme == null && duzenV == null) runCatching { kitapBekleyen() }
        // uygulama silinip yeniden kurulduysa Android (Google yedeği) eski ayarları geri getirebilir: kurulum "bitmiş" görünür. Bir kez haber ver.
        runCatching {
            val fit = packageManager.getPackageInfo(packageName, 0).firstInstallTime.toString()
            val was = Db.flagStr("installAt")
            if (was != fit) {
                Db.setFlagStr("installAt", fit)
                if (was.isNotEmpty() && Db.flag("setupDone")) Pencere(this)
                    .setTitle("Önceki ayarların geri geldi")
                    .setMessage("Uygulama yeniden kurulunca Android, Google yedeğindeki ayarlarını kendiliğinden geri yükledi: tema, planın, Ahiret Yolum kayıtların. Bu yüzden tanıtım ve sorular baştan gelmedi.\n\nİzinler yedeklenmez; eksik olanlar için kırmızı satıra dokun.")
                    .setPositiveButton("Tamam", null).show()
            }
        }
        runCatching { Perms.izle(this) }
        // ilk açılışta ya da zorunlu izin eksikken adım adım kurulum (oturum başına bir kez)
        // kurulum bitmişse bir daha baştan açılmaz: telefon izin kapattıysa günde bir kez yalnız o izinler sorulur
        // kurulum yarımda kaldıysa (izin sayfasından dönüş, ana ekran tuşu…) kaldığı yerden geri gelir; "Kapat" denene kadar
        if (Db.flag("setupRunning")) { setupOffered = true; SetupActivity.resume(this) }
        else if (!setupOffered && !Db.flag("setupDone") && SetupActivity.needed(this)) {
            setupOffered = true
            Db.setFlagStr("setupAutoDay", Db.today())
            startActivity(Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        else if (!setupOffered && Db.flagStr("setupAutoDay") != Db.today() && Perms.kapanan(this).isNotEmpty()) { setupOffered = true; Db.setFlagStr("setupAutoDay", Db.today()); Perms.kapananSor(this, Perms.kapanan(this)) }
        else if (dersVar && !SetupActivity.active && duzenV == null) { if (ders == null) dersKur() }
        // yeni kurulumun kalan adımları: akıllı planlama › Ahiret Yolum › bildirimler (her biri bir kez)
        else if (!SetupActivity.active) OnbActivity.next(this).let { if (it != null) startActivity(it) else if (!runCatching { Vicdan.donus(this) || Ramazan.sor(this) || Koruma.sor(this) }.getOrDefault(false)) runCatching { val sorulacak = Plansiz.aktif && Db.flagStr("planSorGun") != Db.today(); Plansiz.sor(this); if (!sorulacak && !KisaHak.sor(this)) Puan.dene(this) } }
        if (duzenV == null && themeStamp != "${Db.theme}/${Db.font}/${Db.textSize}/${Db.favStyleRaw}/${Fikir.enabled}/${Look.icons}${Look.harf}/${Pages.orderKey()}/${Avlu.acik}/${Ev.iz()}${Dil.kod}/${Look.paintMode}/${Wall.stamp(this)}/${konukHesap()}") build()
        NotifService.onChange = { runOnUiThread { handler.removeCallbacks(statusDebounce); handler.postDelayed(statusDebounce, 400) } }
        NotifService.ensureBound(this)
        reloadApps()
        // vakit değiştiyse arkadaki manzara da değişir (sayfalar yeniden kurulmaz)
        if (Look.bahce && BahceZemin.cizilen != Vakit.simdi()) { Look.applyWindow(this); sahneAyar(pager.page) }
        refreshHome()
        refreshPage(pager.page)
        Yol.scheduleEzan(this)
        Backup.autoIfDue(this)
        Update.check(this) { runOnUiThread { if (!isFinishing) refreshStatus() } }
        runCatching { Plan.tick(this) }
        if (Yol.refreshLocation(this)) toast("Konum değişti; namaz vakitleri güncellendi")
        if (intent?.getBooleanExtra(EXTRA_EV, false) == true) { intent.removeExtra(EXTRA_EV); handler.post { duzenAc() } }
        intent?.getIntExtra(EXTRA_PAGE, -1)?.takeIf { it >= 0 && it != P_HOME }?.let { p -> intent.removeExtra(EXTRA_PAGE); goLogical(p); focusSec(p, intent) }
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    /** Ana ekrana dönmek (onNewIntent) sayfayı değiştirmeden önce: okuma ya da düzenlenen pano yarıda kaldıysa yazılır */
    private fun devamYaz() {
        if (!::pager.isInitialized) return
        val sl = slots.getOrNull(pager.page) ?: return
        devamPage = if (sl.kind == P_KURAN || sl.kind == P_OKU || sl.kind == P_PANO) pager.page else -1
        when (sl.kind) {
            P_KURAN -> quranPage.devamYaz()
            P_OKU -> bookPage.devamYaz()
            P_PANO -> boardEditors.getOrNull(sl.board)?.takeIf { it.editing }?.let { e -> Devam.set("pano", "Pano · ${e.board.name}") { it.put("id", e.board.id) } }
        }
    }
    private var homeIntent = false
    /** Ayrılırken açık olan okuma ya da pano sayfası (-1: başka sayfa) */
    private var devamPage = -1

    private fun devamAc() {
        val d = Devam.get() ?: return refreshDevam()
        Devam.clear(); refreshDevam()
        if (Devam.open(this, d)) return
        when (d.optString("t")) {
            "pdf" -> {
                ReaderPage.openBook = d.optString("u") to d.optInt("p")
                if (Tips.pageOff(P_OKU)) { Tips.enablePage(P_OKU); build() }
                goLogical(P_OKU); bookPage.refresh()
            }
            "kuran" -> { Db.setFlag("kuranPdf", false); QuranText.openMode = d.optInt("m"); QuranText.openPage = d.optInt("p"); openKuran() }
            "kuranpdf" -> { Db.setFlag("kuranPdf", true); ReaderPage.jumpTo = d.optInt("p"); openKuran() }
        }
    }
    private var hicriTv: TextView? = null
    private var gorevRow: LinearLayout? = null; private var gorevTv: TextView? = null; private var gorevSaat: TextView? = null; private var gorev: GoalTask? = null
    /** Sıradaki görev: bir tane; görev yoksa yer kaplamaz */
    private fun refreshGorev() {
        val r = gorevRow ?: return
        val t = if (Db.featTasks) runCatching { Ev.siradaki(this) }.getOrNull() else null
        gorev = t; r.visibility = if (t == null) View.GONE else View.VISIBLE
        if (t == null) return
        gorevTv?.text = t.text
        gorevSaat?.apply { visibility = if (t.at > 0L) View.VISIBLE else View.GONE; text = if (t.at > 0L) java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date(t.at)) else ""
            setTextColor(if (t.at in 1 until System.currentTimeMillis()) Look.amber else Look.gray) }
    }
    private fun sayfaAc(p: Int) { if (Tips.pageOff(p)) { Tips.enablePage(p); build() }; goLogical(p) }
    /** Ana ekrandaki araç kısayolu */
    private fun aracAc(k: String) {
        buzz()
        when {
            k == "tool:gorev" -> sayfaAc(P_TASKS)
            k == "tool:kitap" -> sayfaAc(P_OKU)
            k == "tool:kuran" -> openKuran()
            k == "tool:kart" -> sayfaAc(P_KART)
            k == "tool:yol" -> sayfaAc(P_YOL)
            k == "tool:fikir" -> FikirActivity.open(this)
            k == "tool:favori" -> startActivity(Intent(this, FavActivity::class.java))
            k == "tool:muhasebe" -> startActivity(Intent(this, MuhasebeActivity::class.java))
            k.startsWith("tool:pano:") -> startActivity(Intent(this, BoardActivity::class.java).putExtra("id", k.substringAfterLast(':').toLongOrNull() ?: -1L))
            k.startsWith("tool:deste:") -> startActivity(Intent(this, KartActivity::class.java).putExtra(KartActivity.EXTRA_DECK, k.substringAfterLast(':').toLongOrNull() ?: -1L))
        }
    }
    private fun aracMenu(k: String, ad: String) = choose(ad, listOf("Ana ekrandan çıkar", "Ana ekranı düzenle")) { w ->
        if (w == 0) { Ev.aracYaz(Ev.secili() - k); refreshAraclar() } else duzenAc()
    }
    private var aracBox: LinearLayout? = null
    /** Araçlar: tek sıra çizgi simge ya da nerede kaldığını gösteren kartlar */
    private fun refreshAraclar() {
        val b = aracBox ?: return
        b.removeAllViews(); val l = Ev.secili().mapNotNull { k -> aracHucre(k)?.let { k to it } }
        b.visibility = if (l.isEmpty()) View.GONE else View.VISIBLE
        if (l.isNotEmpty()) b.addView(aracIzgara().apply { l.forEach { addView(it.second) } }, LinearLayout.LayoutParams(MATCH, WRAP))
    }
    private fun aracIzgara() = if (Ev.stil == 0) Izgara(this, 4, 0) else Izgara(this, 2, dp(10))
    private fun aracHucre(k: String): View? {
        val i = Ev.bilgi(this, k) ?: return null
        val renk = if (Look.colored) Look.accent else Look.fg
        val kisa = (Ev.ad(this, k) ?: i.ad).substringAfter("· ")
        val v = if (Ev.stil == 0) LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6), 0, dp(6))
            addView(FrameLayout(this@MainActivity).apply {
                addView(ImageView(this@MainActivity).apply { setImageDrawable(ToolIcon(this@MainActivity, Ev.simge(k)).apply { color = renk }); background = cardBg(18); setPadding(dp(14), dp(14), dp(14), dp(14)) },
                    FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
                if (i.rozet > 0) addView(label(if (i.rozet > 99) "99+" else "${i.rozet}", 11f, Look.bg).apply { gravity = Gravity.CENTER; minWidth = dp(18); setPadding(dp(5), 0, dp(5), 0); includeFontPadding = false
                    background = KartPage.round(this@MainActivity, 9, renk) }, FrameLayout.LayoutParams(WRAP, dp(18), Gravity.TOP or Gravity.END))
            }, LinearLayout.LayoutParams(dp(64), dp(60)))
            addView(label(kisa, 12f, Look.fg).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(2), dp(4), dp(2), 0) }, LinearLayout.LayoutParams(MATCH, WRAP))
        } else LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = cardBg(16); setPadding(dp(14), dp(12), dp(14), dp(12)); minimumHeight = dp(106)
            addView(ImageView(this@MainActivity).apply { setImageDrawable(ToolIcon(this@MainActivity, Ev.simge(k)).apply { color = renk }) }, LinearLayout.LayoutParams(dp(24), dp(24)))
            addView(label(i.ad, 15.5f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(8), 0, 0) })
            if (i.alt.isNotEmpty()) addView(label(i.alt, 12f, Look.gray).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(1), 0, 0) })
            if (i.oran >= 0f) addView(LinearLayout(this@MainActivity).apply { background = KartPage.round(this@MainActivity, 2, Look.cardStroke)
                val o = i.oran.coerceIn(0.02f, 1f)
                addView(View(this@MainActivity).apply { background = KartPage.round(this@MainActivity, 2, renk) }, LinearLayout.LayoutParams(0, MATCH, o)); addView(View(this@MainActivity), LinearLayout.LayoutParams(0, MATCH, 1f - o)) },
                LinearLayout.LayoutParams(MATCH, dp(3)).apply { topMargin = dp(8) })
        }
        v.tag = k; v.contentDescription = Dil.c(listOf(kisa, i.alt).filter { it.isNotEmpty() }.joinToString(", "))
        v.setOnClickListener { aracAc(k) }; v.setOnLongClickListener { aracMenu(k, kisa); true }
        return v
    }

    // ------------------------------------------------------------ yerinde düzenleme
    private var duzenV: Duzen? = null
    /** Ana ekran düzenleme kipine geçer: sürükle, çıkar, ekle; geri basınca öyle kalır */
    fun duzenAc() {
        if (duzenV != null || !::pager.isInitialized) return
        closeDrawer(); pager.go(homeIdx(), false); buzz()
        duzenV = Duzen(this, object : Duzen.Kaynak {
            override fun yazi(id: String): String = when (id) {
                "vakit" -> prayerTv.text.toString().ifBlank { "Namaz vakti" }
                "durum" -> modeTv.text.toString().removeSuffix("  ›").ifBlank { "Durum satırı" }
                "gorev" -> "○  " + (gorev?.text ?: "Sıradaki görev (varsa görünür)")
                "devam" -> devamTv?.text?.toString()?.takeIf { devamRow?.visibility == View.VISIBLE && it.isNotBlank() } ?: "Devam et (yarım kalan varsa görünür)"
                else -> contentText.text.toString()
            }
            override fun uygulamalar() = favListesi().map { f -> favHucre(f).apply { tag = f.key } to f.title }
            override fun uygulamaIzgara() = favIzgara()
            override fun araclar() = Ev.secili().mapNotNull { k -> aracHucre(k)?.let { it to (Ev.ad(this@MainActivity, k) ?: "") } }
            override fun aracIzgara() = this@MainActivity.aracIzgara()
            override fun liste() = apps.ifEmpty { Apps.cache }
            override fun bitti() = duzenKapat()
        }).also { root.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)) }
        pager.visibility = View.INVISIBLE
    }
    private fun duzenKapat() {
        val v = duzenV ?: return
        duzenV = null; root.removeView(v); pager.visibility = View.VISIBLE
        build(); refreshHome()
    }

    private var anketRow: LinearLayout? = null
    private var devamRow: LinearLayout? = null; private var devamTv: TextView? = null
    private fun refreshDevam() {
        val d = Devam.get()
        devamRow?.visibility = if (d == null) View.GONE else View.VISIBLE
        devamTv?.text = d?.let { "Devam et: ${it.optString("n")}" } ?: ""
    }

    /**
     * Daha önce ana ekranken açılmış görev, ana ekran başka uygulamaya geçse de sistemde "ana ekran görevi" olarak yaşar:
     * simgeye dokununca telefonun ana ekranının altında açılır, simge üstte büyüyüp takılı kalırdı.
     * Uygulamadan çıkılınca o görev bırakılır; sonraki açılış sıradan bir uygulama gibidir.
     */
    private fun evGoreviBirak() { if (isChangingConfigurations || isFinishing || !::pager.isInitialized) return
        runCatching { val t = getSystemService(android.app.ActivityManager::class.java).appTasks.firstOrNull { it.taskInfo?.id == taskId }?.taskInfo ?: return
            if (evGorevi(t.baseIntent, t.numActivities, konukHesap())) finishAndRemoveTask() } }

    override fun onPause() {
        devamYaz()
        boardEditors.forEach { it.dismissPopups() }
        handler.removeCallbacks(ticker)
        NotifService.onChange = null
        Widgetler.yenile(this)
        super.onPause()
    }

    /** Ana ekran tuşuna basıldığında zaten öndeydik (başka uygulamadan gelinmedi) */
    private var onde = false
    override fun onStop() {
        onde = false
        closeDrawer()
        super.onStop(); evGoreviBirak()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        homeIntent = true
        closeDrawer()
        boardEditors.forEach { it.dismissPopups() }
        val tus = intent?.hasExtra(EXTRA_PAGE) != true && intent?.getBooleanExtra(EXTRA_EV, false) != true
        val p = if (tus && ::pager.isInitialized) evTusu(Gestures.action(Gestures.HOME).let { if (it >= Gestures.PAGE && phys(it - Gestures.PAGE) >= 0) it - Gestures.PAGE else -1 }, onde, slots.getOrNull(pager.page)?.kind ?: P_HOME) else intent?.getIntExtra(EXTRA_PAGE, P_HOME) ?: P_HOME
        duzenKapat()
        if (::pager.isInitialized) { goLogical(if (tus && p == P_HOME) acilis() else p); focusSec(p, intent) }
        if (tus && !onde) when (Gestures.action(Gestures.HOME)) { Gestures.APPS -> openDrawer(); Gestures.SEARCH -> openDrawer(web = true) }
        if (intent?.getBooleanExtra(EXTRA_EV, false) == true) { intent.removeExtra(EXTRA_EV); duzenAc() }
    }

    /** Bildirimden gelen bölüm isteği (ör. Ahiret Yolum › Zikir): o bölüm açılır ve görünür */
    private fun focusSec(p: Int, i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_AC, false) == true && p != P_KURAN && Tips.pageOff(p)) sayfaAc(p)
        if (p == P_KURAN) { if (i?.getStringExtra(EXTRA_SEC) == "meal") { i.removeExtra(EXTRA_SEC); QuranText.openMode = 2 }; openKuran(); return }
        if (p == P_OKU && Tips.pageOff(p)) { sayfaAc(p); return }
        val sec = i?.getStringExtra(EXTRA_SEC) ?: return
        i.removeExtra(EXTRA_SEC)
        if (p == P_TASKS && sec == "ekle") { handler.postDelayed({ if (!isFinishing) tasksPage.yeniIs() }, 300); return }
        if (sec.startsWith("pano:")) { val n = Boards.list.indexOfFirst { "pano:${it.id}" == sec }; slots.indexOfFirst { it.kind == P_PANO && it.board == n }.takeIf { n >= 0 && it >= 0 }?.let { x -> handler.postDelayed({ pager.go(x, false) }, 120) }; return }
        if (p == P_YOL && ::yolPage.isInitialized) handler.postDelayed({ yolPage.focus(sec) }, 250)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ReaderPage.PICK_QURAN && resultCode == RESULT_OK) { data?.data?.let { quranPage.onPicked(it) }; return }
        if (requestCode == ReaderPage.PICK_BOOK && resultCode == RESULT_OK) { data?.data?.let { bookPage.onPicked(it) }; return }
        if (requestCode == ReaderPage.PICK_MEAL && resultCode == RESULT_OK) { data?.data?.let { quranPage.onMealPicked(it) }; return }
        if (requestCode == Pano.PICK && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            boardEditors.firstOrNull { it.board.id == Pano.pendingBoard }?.let { it.addImage(uri); return }
            Thread {
                val ok = Pano.addImage(applicationContext, uri)
                runOnUiThread { if (!ok) toast("Resim eklenemedi") }
            }.start()
        }
    }

    /** Fiziksel sayfa: hangi tür (P_*) ve panoysa hangi pano. */
    private class Slot(val kind: Int, val board: Int = -1)
    private val slots = mutableListOf<Slot>()

    private fun lastPage(): Int = slots.size - 1
    private fun kindAt(i: Int): Int = slots.getOrNull(i)?.kind ?: P_HOME
    /** Mantıksal sayfanın (P_*) bulunduğu yer; gizliyse -1. Panolar için ilk pano. */
    private fun phys(kind: Int): Int = slots.indexOfFirst { it.kind == kind }
    private fun homeIdx(): Int = phys(P_HOME).coerceAtLeast(0)

    /** Sayfaları kullanıcının sırasına göre kurar; gizlenenler hiç eklenmez. */
    private fun buildPages() {
        Boards.load(this)
        // ilk kurulumda boş pano sayfası gizli gelir; "+" ile eklenir
        if (!Db.flag("pageInit")) {
            if (Boards.list.all { it.items.isEmpty() && it.strokes.isEmpty() }) Pages.setHidden(P_PANO, true)
            Kart.init(this); if (Kart.decks.isEmpty()) Pages.setHidden(P_KART, true)
            Db.setFlag("pageInit", true)
        }
        pager.strip.removeAllViews()
        slots.clear()
        boardEditors.clear()
        // başka ana ekran kullananda bu uygulamanın ana ekranı en sağda durur
        for (k in Pages.visibleOrder().let { if (konukMu) it - P_HOME + P_HOME else it }) {
            when (k) {
                P_YOL -> { pager.addPage(yolPage.view); slots += Slot(P_YOL) }
                P_TASKS -> { pager.addPage(tasksPage.view); slots += Slot(P_TASKS) }
                P_HOME -> { pager.addPage(home); slots += Slot(P_HOME) }
                P_TODAY -> { pager.addPage(todayPage.view); slots += Slot(P_TODAY) }
                P_KURAN -> { pager.addPage(quranPage.view); slots += Slot(P_KURAN) }
                P_OKU -> { pager.addPage(bookPage.view); slots += Slot(P_OKU) }
                P_KART -> { pager.addPage(kartPage.view); slots += Slot(P_KART) }
                P_PANO -> {
                    for ((i, b) in Boards.list.withIndex()) {
                        val e = BoardEditor(this, b, embedded = true, onBoardsChanged = { onBoardsChanged(b.id) })
                        boardEditors += e
                        pager.addPage(e.view); slots += Slot(P_PANO, i)
                    }
                    // son panodan sonra: yeni pano ekleme sayfası (sağa kaydırınca görünür)
                    pager.addPage(addBoardPage()); slots += Slot(P_PANO, -2)
                }
            }
        }
        slots.forEachIndexed { i, s -> pager.strip.getChildAt(i)?.let { zeminle(it, s.kind) } }
        if (pager.width > 0) pager.requestLayout()
        pager.post { pager.relayoutPages() }
        updateDots()
    }

    /** Bahçe teması: görev, Bugün ve kart sayfalarında manzara iyice koyulaşır; Kur'an, kitap ve panoda düz zemin (okurken dikkat dağılmasın) */
    private fun zeminle(v: View, kind: Int) {
        val c = if (!Look.bahce) null else when (kind) { P_TASKS, P_TODAY, P_KART -> android.graphics.Color.argb(150, 7, 17, 15); P_KURAN, P_OKU, P_PANO -> Look.bg; else -> null }
        if (c != null) { v.background = android.graphics.drawable.ColorDrawable(c); v.setTag(R.id.bahce_zemin, true) }
        else if (v.getTag(R.id.bahce_zemin) == true) { v.setTag(R.id.bahce_zemin, null); v.background = null }
    }

    private fun addBoardPage(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(32), dp(32), dp(32), dp(32))
        addView(label("＋", 64f, Look.accent).apply { gravity = Gravity.CENTER })
        addView(label("Yeni pano", 26f).apply { gravity = Gravity.CENTER; typeface = Look.thin })
        addView(label("Her ders, proje ya da konu için ayrı bir pano açabilirsin.", 15f, Look.gray).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(20)) })
        addView(label("Pano ekle", 17f, Look.bg).apply {
            gravity = Gravity.CENTER; setPadding(dp(28), dp(12), dp(28), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Look.accent) }
            setOnClickListener {
                buzz()
                ask("Pano adı", "") { n ->
                    val nb = Board(Goals.newId(), n.ifBlank { "Pano ${Boards.list.size + 1}" })
                    Boards.list += nb; Boards.save(); onBoardsChanged(nb.id)
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun onBoardsChanged(fromId: Long) {
        val oldIdx = boardEditors.indexOfFirst { it.board.id == fromId }
        val added = boardEditors.size < Boards.list.size
        val removed = Boards.list.none { it.id == fromId }
        buildPages()
        val first = phys(P_PANO)
        val target = when {
            first < 0 -> homeIdx()
            added -> first + Boards.list.size - 1
            removed -> first + (oldIdx - 1).coerceAtLeast(0)
            else -> first + Boards.list.indexOfFirst { it.id == fromId }.coerceAtLeast(0)
        }
        pager.post { pager.go(target.coerceIn(0, lastPage()), false) }
    }

    /** Gizli (ya da kapatılmış) sayfalar: "+" ile geri eklenir */
    private fun hiddenPages(): List<Int> = listOf(P_KURAN, P_OKU, P_KART, P_YOL, P_TASKS, P_TODAY, P_PANO).filter { Tips.pageOff(it) }

    // kenarda (sayfa yokken) iki kez kaydırınca: o tarafta kapalı bir sayfa varsa hatırlat
    private var bumpSide = 0; private var bumpCount = 0; private var bumpAt = 0L
    private fun edgeBump(side: Int) {
        val now = System.currentTimeMillis()
        if (side != bumpSide || now - bumpAt > 6000) { bumpSide = side; bumpCount = 0 }
        bumpAt = now; bumpCount++
        if (bumpCount < 2) return
        bumpCount = 0
        val order = Pages.order()
        val vis = Pages.visibleOrder()
        val edgeIdx = order.indexOf(if (side < 0) vis.first() else vis.last())
        val candidates = order.filterIndexed { i, k -> Tips.pageOff(k) && (if (side < 0) i < edgeIdx else i > edgeIdx) }
            .ifEmpty { order.filter { Tips.pageOff(it) } }
        val k = candidates.firstOrNull() ?: return
        val what = mapOf(P_YOL to "Hasan el-Bennâ'nın 10 tavsiyesi, muhasebe, ezber", P_TASKS to "saatli hatırlatma ve alarmlı iş listesi",
            P_TODAY to "bekletilen bildirimler ve kullanım özeti", P_PANO to "resim, not ve ders programı panosu",
            P_KURAN to "mushafını aç, kaldığın yerden oku, hatmini takip et", P_OKU to "PDF kitaplarını oku, sayfalar Ahiret Yolum'a sayılır", P_KART to "ayet, hadis, Arapça kelime ve kendi kartlarını tekrar et")[k] ?: ""
        choose("Burada ${Pages.NAMES[k]} olabilir\n$what. Sayfayı açayım mı?", listOf("Aç", "Şimdi değil")) { w ->
            if (w == 0) { Tips.enablePage(k); build() }
        }
    }

    private fun summaryMenu() {
        val opts = mutableListOf("Mod değiştir")
        if (!Tips.pageOff(P_TODAY)) opts += "Bildirimler ve Bugün"
        if (!Tips.pageOff(P_YOL)) opts += "Ahiret Yolum"
        if (Update.available) opts.add(0, "Yeni sürümü yükle")
        opts += "Hata bildir · öneri"
        choose(durumTam.ifEmpty { modeTv.text.toString().removeSuffix("  ›") }, opts) { w ->
            when (opts[w]) { "Mod değiştir" -> modeMenu(); "Bildirimler ve Bugün" -> goLogical(P_TODAY); "Ahiret Yolum" -> goLogical(P_YOL)
                "Hata bildir · öneri" -> Feedback.send(this); "Yeni sürümü yükle" -> Update.start(this) }
        }
    }

    private fun addPageMenu() {
        val h = hiddenPages()
        if (h.isEmpty()) return
        choose("Sayfa ekle\nSıra ve gizleme: Ayarlar › Görünüm › Tema ve ana ekran › Sayfalar", h.map { Pages.NAMES[it] ?: "" }) { w ->
            Tips.enablePage(h[w]); build()
        }
    }

    private fun goPhys(i: Int) {
        if (i < 0 || i > lastPage()) return
        pager.go(i)
    }

    /** Bildirimlerden / dışarıdan gelen sayfa isteği (P_*). Gizliyse ana ekran. */
    fun openKuran() {
        if (Tips.pageOff(P_KURAN)) { Tips.enablePage(P_KURAN); build() }
        goLogical(P_KURAN); quranPage.refresh()
    }

    // ekran dönünce etkinlik yeniden kurulmaz (manifest configChanges): sayfayı koru, düzeni yenile
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::pager.isInitialized) return
        val p = pager.page
        pager.post { pager.relayoutPages(); pager.scrollTo(p * pager.width, 0); quranPage.onRotate(); bookPage.onRotate() }
    }

    /** Kapalı sayfayı da açarak gider (Ahiret Yolum'dan Kur'an ve kitaba geçiş) */
    fun sayfayaGit(p: Int) { if (p == P_KURAN) openKuran() else sayfaAc(p) }

    fun goLogical(kind: Int) {
        val i = phys(kind)
        if (pager.width == 0) istenen = kind
        pager.go(if (i >= 0) i else homeIdx())
    }

    private fun refreshPage(p: Int) {
        val sl = slots.getOrNull(p) ?: return
        when (sl.kind) {
            P_YOL -> yolPage.refresh()
            P_TASKS -> tasksPage.refresh()
            P_TODAY -> todayPage.refresh()
            P_PANO -> boardEditors.getOrNull(sl.board)?.refresh()
            P_KURAN -> quranPage.refresh()
            P_OKU -> bookPage.refresh()
            P_KART -> kartPage.refresh()
        }
    }

    /** Ana ekrandaki yukarı / aşağı kaydırma ve çift dokunma. */
    private fun runGesture(g: String) {
        when (val act = Gestures.action(g)) {
            Gestures.APPS -> { if (g == Gestures.UP && Db.flagInt("cekN") < IlkDers.CEK) Db.setFlagInt("cekN", Db.flagInt("cekN") + 1); openDrawer() }
            Gestures.SEARCH -> openDrawer(web = true)
            Gestures.NOTIF -> { expandNotifications(); ders?.olay(IlkDers.ASAGI) }
            Gestures.LOCK -> if (!FocusService.lock()) toast("Kilitlemek için Odak servisi açık olmalı")
            Gestures.IDEA -> FikirActivity.open(this)
            Gestures.CAMERA -> openCamera()
            Gestures.APP -> {
                val pkg = Gestures.appOf(g)
                val e = (apps.ifEmpty { Apps.cache }).firstOrNull { it.pkg == pkg }
                if (e != null) open(e) else toast("Uygulama bulunamadı")
            }
            Gestures.NONE -> Unit
            else -> if (act >= 100) goLogical(act - 100)
        }
    }

    private var sahnede = false
    /** Ahiret Yolum açıkken durum ve gezinme çubuğunun arkası manzaranın renginde; çıkınca tema */
    private fun sahneAyar(p: Int) { val s = Avlu.acik && slots.getOrNull(p)?.kind == P_YOL; if (s) sahneZemin(Vakit.simdi()) else if (sahnede) { sahneZemin(null) }; root.apply { if (s) background = null else if (sahnede) rootBg() }; sahnede = s }

    private fun onPageShown(p: Int) {
        if (slots.getOrNull(p)?.kind != P_KURAN && slots.any { it.kind == P_KURAN }) quranPage.onLeave()
        if (slots.getOrNull(p)?.kind != P_OKU && slots.any { it.kind == P_OKU }) bookPage.exitFull()
        updateDots(); altBoya()
        slots.getOrNull(p)?.let { s -> if (konukMu && s.kind != P_HOME) Db.setFlagInt("konukSon", s.kind + 1); if (s.kind == P_PANO) Boards.list.getOrNull(s.board)?.let { Db.setFlagStr("panoSon", "${it.id}") } }
        if (p != homeIdx()) ders?.olay(IlkDers.SAYFA)
        sahneAyar(p)
        refreshPage(p)
        when (slots.getOrNull(p)?.kind) { P_TASKS -> "gorev"; P_TODAY -> "bugun"; P_YOL -> if (Avlu.acik) "bahce" else "yol"; P_KURAN, P_OKU -> "kuran"; P_KART -> "kart"; P_PANO -> "pano"; else -> null }?.let { Yardim.gun(it) }
    }

    /** Simgeyle açılınca gelen sayfa: başka ana ekran kullanan kaldığı bölüme, ilk seferde Ahiret Yolum'a (yoksa Bugün'e) düşer */
    private fun acilis(): Int = if (!konukMu) P_HOME else (Db.flagInt("konukSon") - 1).takeIf { it >= 0 && phys(it) >= 0 } ?: if (Db.featYol && !Tips.pageOff(P_YOL)) P_YOL else P_TODAY

    override fun onBack() {
        if (duzenV != null) { duzenKapat(); return }
        if (drawer.visibility != View.VISIBLE) when (slots.getOrNull(pager.page)?.kind) {
            P_KURAN -> if (quranPage.exitFull()) return
            P_OKU -> if (bookPage.exitFull()) return
            P_PANO -> if (boardEditors.getOrNull(slots[pager.page].board)?.satirBitir() == true) return
        }
        // ana ekran başka bir uygulamaysa burası sıradan bir uygulamadır: geri tuşu çıkar
        val konuk = !Perms.isDefaultHome(this)
        if (drawer.visibility != View.VISIBLE && pager.page != homeIdx() && !(konuk && pager.page == phys(acilis()))) { pager.go(homeIdx()); return }
        if (drawer.visibility != View.VISIBLE) { if (konuk) moveTaskToBack(true); return }
        if (folder != null) { folder = null; filter(search.text.toString(), false) } else if (raf.isNotEmpty()) rafSec("") else closeDrawer()
    }

    // ------------------------------------------------------------ ana ekran

    private fun buildHome(): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(4))
        }

        // üst şerit: tarih · ayarlar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        // dil telefonun değil uygulamanın dili; refreshHome'da yenilenir
        val date = label(bugunTarih(), 15f, Look.gray).apply { tarihTv = this
            textSize = 15f * Look.scale
            setTextColor(Look.gray)
            typeface = Look.font
            setPadding(0, dp(10), dp(10), dp(10))
            setOnClickListener { openCalendar() }
        }
        val tarihBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        if (Ev.tarih != 2) tarihBox.addView(date.apply { if (Ev.tarih == 0) setPadding(0, dp(6), dp(10), 0) })
        hicriTv = if (Ev.tarih == 1) null else label("", if (Ev.tarih == 2) 15f else 12.5f, Look.gray).apply {
            setPadding(0, if (Ev.tarih == 2) dp(10) else dp(1), dp(10), if (Ev.tarih == 2) dp(10) else dp(6)); setOnClickListener { openCalendar() }
            tarihBox.addView(this)
        }
        top.addView(tarihBox, LinearLayout.LayoutParams(0, WRAP, 1f))
        // Hikâyem: yalnızca yeni hikâye hazırken görünen küçük halka; açılınca kaybolur
        storyRing = android.widget.FrameLayout(this).apply {
            addView(View(this@MainActivity).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(0); setStroke(dp(2), Look.accent)
                }
            }, android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            addView(View(this@MainActivity).apply {
                background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Look.accent) }
            }, android.widget.FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER))
            contentDescription = Dil.t("Hikâyem")
            setOnClickListener {
                buzz()
                val i = Intent(this@MainActivity, StoryActivity::class.java)
                if (storyRingOff >= 0) i.putExtra(StoryActivity.OFF, storyRingOff)   // görülmemiş olan; yoksa saate göre
                startActivity(i)
            }
        }
        top.addView(storyRing, LinearLayout.LayoutParams(dp(44), dp(44)))
        updateStoryRing()
        if (Fikir.enabled) {
            // ampul: gelen kutusundaki fikir sayısı küçük, soluk bir sayı olarak (kırmızı rozet değil)
            val fr = android.widget.FrameLayout(this)
            fr.addView(icon(R.drawable.ic_idea, Look.gray) { FikirActivity.open(this) }.apply {
                setOnLongClickListener { FikirActivity.open(this@MainActivity, voice = true); true }
            })
            ideaBadge = MetinView(this).apply {
                textSize = 10f; setTextColor(Look.gray); typeface = Look.font
                isClickable = false
            }
            fr.addView(ideaBadge, android.widget.FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply { topMargin = dp(6); rightMargin = dp(8) })
            top.addView(fr)
            updateIdeaBadge()
        }
        top.addView(icon(R.drawable.ic_search, Look.gray) { openDrawer(web = true) })
        top.addView(icon(R.drawable.ic_tune, Look.gray) { openSettings() })

        // saat + yanında küçük durum yazıları
        // saat ve altında tek satırlık durum bilgileri (sola hizalı, kırpılmaz)
        val clockRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val clock = TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 64f * Look.scale
            setTextColor(Look.fg)
            typeface = Look.thin
            includeFontPadding = false
            setOnClickListener { openClock() }
            setOnLongClickListener { duzenAc(); true }
        }
        clockRow.addView(clock, LinearLayout.LayoutParams(WRAP, WRAP))
        val status = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(6), 0, 0)
        }
        warnTv = small(status, 13f, android.graphics.Color.rgb(229, 72, 77)) {
            if ((FocusService.instance != null || Koruma.kapali) && KartTaslak.pending() != null) KartEkleActivity.resume(this)
            else if ((FocusService.instance != null || Koruma.kapali) && Perms.eksik(this).isNotEmpty()) Perms.eksikSor(this)
            else if ((FocusService.instance != null || Koruma.kapali) && Update.available) Update.start(this)
            else if (FocusService.instance == null && Perms.focusEnabledInSettings(this)) stuckHelp()
            else if (FocusService.instance == null) startActivity(Intent(this, SetupActivity::class.java).putExtra(SetupActivity.ONE, "a11y").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            else startActivity(Intent(this, SetupActivity::class.java))
        }
        fun altSatir() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), 0, 0, 0) }
        val vakitBox = altSatir(); val durumBox = altSatir()
        prayerTv = small(vakitBox, 14f, Look.fg) { openSettings() }
        // tek özet satırı: mod · bildirim · Ahiret Yolum (dokununca seçenekler)
        modeTv = small(durumBox, 13f, Look.gray) { summaryMenu() }.apply { addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) post { durumSigdir() } } }
        notifTv = small(status, 13f, Look.gray) { goLogical(P_TODAY) }.apply { visibility = View.GONE }
        yolTv = small(status, 13f, Look.gray) { goLogical(P_YOL) }.apply { visibility = View.GONE }
        // keşif ipucu: dokun → ilgili yere git · uzun bas → bir daha gösterme
        tipTv = small(status, 13f, Look.accent) {
            if (araMi) { Vicdan.geriAc(this) { refreshStatus() }; return@small }
            IlkHafta.today(this)?.let { it.open(this); return@small }
            val t = Tips.ALL.firstOrNull { it.id == tipId } ?: return@small
            Tips.dismiss(t.id); t.act(this)
        }.apply {
            maxLines = 2
            setOnLongClickListener { if (araMi) return@setOnLongClickListener true; IlkHafta.today(this@MainActivity)?.let { IlkHafta.skip(it.id) } ?: tipId?.let { Tips.dismiss(it) }; buzz(); toast("Bu ipucu bir daha çıkmayacak"); refreshStatus(); true }
        }
        tipPad = intArrayOf(tipTv.paddingLeft, tipTv.paddingTop, tipTv.paddingRight, tipTv.paddingBottom)
        if (konukMu) small(status, 14f, Look.accent) { Koruma.ac(this, "ev") }.apply { text = "Telefonun hep böyle açılsın mı? Dene  ›"; setPadding(0, dp(9), 0, dp(9)) }
        // akşam anketi: kenarda duran tek satır; pencere açmaz
        anketRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
            addView(label("Uygulama nasıl gidiyor? 5 kısa soru  ›", 13f, Look.accent).apply { setPadding(0, dp(7), 0, dp(7)); setOnClickListener { buzz(); startActivity(Intent(this@MainActivity, YeniActivity::class.java)) } }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label("×", 18f, Look.gray).apply { contentDescription = Dil.t("Anketi kapat"); setPadding(dp(14), dp(4), dp(10), dp(6)); setOnClickListener { buzz()
                choose("Kısa anket", listOf("Bu akşam değil", "Bir daha sorma")) { w -> if (w == 0) Db.setFlagStr("anketSonra", Db.today()) else { Db.setFlag("anketKapat", true); toast("Ayarlar › Yardım'da duruyor") }; refreshStatus() } } })
        }
        status.addView(anketRow, LinearLayout.LayoutParams(MATCH, WRAP))
        clockRow.addView(status, LinearLayout.LayoutParams(MATCH, WRAP))

        favBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contentText = label("", 16f, Look.fg).apply { setLineSpacing(0f, 1.3f) }
        contentSrc = label("", 12f, Look.gray).apply { setPadding(0, dp(8), 0, 0) }
        contentCard = PCard(this, "h", 14, null) { areaBg("ilim") }.apply {
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(contentText)
            addView(contentSrc)
            setOnClickListener {
                Db.contentShift = Db.contentShift + 1
                showContent()
            }
            setOnLongClickListener {
                val (t, s) = Content.split(Content.today())
                choose(s.ifEmpty { "Söz" }, listOf("Paylaş", "Favorilere ekle", "Kopyala", "Kartta ne çıksın? · " + Content.SRC_NAMES[Db.flagInt("quoteSrc").coerceIn(0, 2)].substringBefore(" ("))) { w ->
                    val full = if (s.isEmpty()) t else "$t\n— $s"
                    when (w) {
                        0 -> safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(full)), Dil.t("Paylaş")))
                        1 -> { Favs.addText(Favs.guessKind(s), t, s); toast("Favorilere eklendi"); offerFavOnHome() }
                        3 -> choose("Ana ekrandaki kartta", Content.SRC_NAMES) { k -> Db.setFlagInt("quoteSrc", k); showContent() }
                        else -> {
                            (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("söz", Dil.t(full)))
                            toast("Kopyalandı")
                        }
                    }
                }
                true
            }
            visibility = if (Db.flag("quoteCard", true)) View.VISIBLE else View.GONE
        }

        // alt şerit: telefon · sayfa noktaları · kamera
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        bottom.addView(icon(R.drawable.ic_phone, Look.fg) { openPhone() })
        dots = DotsView(this).apply { contentDescription = Dil.t("Bütün uygulamalar"); setOnClickListener { openDrawer() }; setOnLongClickListener { duzenAc(); true } }
        val mid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        mid.addView(dots, LinearLayout.LayoutParams(WRAP, dp(52)))
        addPageTv = label("+", 18f, Look.dim).apply {
            setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { addPageMenu() }
        }
        mid.addView(addPageTv)
        bottom.addView(mid, LinearLayout.LayoutParams(0, dp(52), 1f))
        bottom.addView(icon(R.drawable.ic_camera, Look.fg) { openCamera() })

        col.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(clockRow, LinearLayout.LayoutParams(MATCH, WRAP))
        // yarıda bırakılan kitap, Kur'an, pano ya da kart: tek dokunuşla geri
        devamRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = cardBg(14); visibility = View.GONE
            devamTv = label("", 15f, Look.accent).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE; setPadding(dp(14), dp(11), 0, dp(11)) }
            addView(devamTv, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label("×", 20f, Look.gray).apply { contentDescription = Dil.t("Kaldır"); setPadding(dp(14), dp(6), dp(14), dp(8)); setOnClickListener { buzz(); Devam.clear(); refreshDevam() } })
            setOnClickListener { buzz(); devamAc() }
        }
        gorevRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = cardBg(14); visibility = View.GONE
            addView(label("○", 20f, Look.accent).apply { contentDescription = Dil.t("Görevi bitir"); setPadding(dp(14), dp(9), dp(10), dp(9))
                setOnClickListener { val t = gorev ?: return@setOnClickListener; buzz(); Ev.bitir(this@MainActivity, t); toast("Bitti: ${t.text}"); refreshGorev() } })
            gorevTv = label("", 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
            addView(gorevTv, LinearLayout.LayoutParams(0, WRAP, 1f))
            gorevSaat = label("", 13f, Look.gray).apply { setPadding(dp(10), 0, dp(14), 0) }
            addView(gorevSaat)
            setOnClickListener { buzz(); sayfaAc(P_TASKS) }
        }
        val favScroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(20), 0, dp(16))
                addView(favBox, LinearLayout.LayoutParams(MATCH, WRAP))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        aracBox = null
        // parçalar kişinin sırasıyla; kapalı olan hiç eklenmez
        for (id in Ev.sira()) if (Ev.acik(id)) when (id) {
            "vakit" -> col.addView(vakitBox, LinearLayout.LayoutParams(MATCH, WRAP))
            "durum" -> col.addView(durumBox, LinearLayout.LayoutParams(MATCH, WRAP))
            "gorev" -> col.addView(gorevRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
            "devam" -> col.addView(devamRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
            "uygulama" -> col.addView(favScroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
            "arac" -> col.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; aracBox = this }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
            "soz" -> col.addView(contentCard, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        }
        if (!Ev.acik("uygulama")) col.addView(View(this), LinearLayout.LayoutParams(MATCH, 0, 1f))
        // yeni gelen uygulamaları bulsun: birkaç kez kendisi açınca kalkar
        cekRow = LinearLayout(this).apply { gravity = Gravity.CENTER; visibility = if (IlkDers.ipucu()) View.VISIBLE else View.GONE
            addView(label("Uygulamalar için yukarı çek", 14f, Look.gray).apply { gravity = Gravity.CENTER; minHeight = dp(40); setPadding(dp(10), 0, dp(2), 0); setOnClickListener { buzz(); openDrawer() } })
            addView(label("?", 14f, Look.gray).apply { gravity = Gravity.CENTER; contentDescription = Dil.t("Nasıl kullanılır?"); background = android.graphics.drawable.InsetDrawable(android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(0); setStroke(dp(1), Look.dim) }, dp(8)); setOnClickListener { buzz(); AnlatimActivity.open(this@MainActivity, "ana") } }, LinearLayout.LayoutParams(dp(42), dp(42))) }
        col.addView(cekRow, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(bottom, LinearLayout.LayoutParams(MATCH, WRAP))
        return col
    }

    /** Saatin yanındaki sağa yaslı küçük satır. */
    private fun small(parent: LinearLayout, size: Float, color: Int, onClick: () -> Unit): TextView {
        val tv = label("", size, color).apply {
            gravity = Gravity.START
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(3), 0, dp(3))
            setOnClickListener { onClick() }
        }
        parent.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
        return tv
    }

    private fun updateDots() {
        val p = if (::pager.isInitialized) pager.page else 0
        dots.set(lastPage() + 1, p)
        if (::addPageTv.isInitialized) addPageTv.visibility = if (hiddenPages().isEmpty()) View.GONE else View.VISIBLE
    }

    /** Tek renk çizgi simge, 52dp dokunma alanı. */
    private fun icon(res: Int, tint: Int, onClick: () -> Unit): ImageView = ImageView(this).apply {
        contentDescription = Dil.t(when (res) { R.drawable.ic_idea -> "Fikir yakala"; R.drawable.ic_search -> "Ara"; R.drawable.ic_tune -> "Ayarlar"; R.drawable.ic_phone -> "Telefon"; R.drawable.ic_camera -> "Kamera"; else -> "Düğme" })
        setImageResource(res)
        setColorFilter(tint)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val p = dp(13)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        setOnClickListener { onClick() }
    }

    /** Varsayılan arama uygulaması (Google) ile arar; yoksa tarayıcıda Google. */
    private fun webSearch(q: String) {
        closeDrawer()
        try {
            startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, q)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) { }
        safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).setPackage(Tarayici.tercih()))
    }

    private fun openPhone() {
        try {
            startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            toast("Telefon uygulaması bulunamadı")
        }
    }

    private fun openCamera() {
        try {
            startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            toast("Kamera bulunamadı")
        }
    }

    private fun refreshHome() {
        showContent()
        refreshStatus()
        refreshFavorites()
        refreshAraclar()
    }

    private var storyRing: View? = null
    private var storyRingOff = -1
    /**
     * Hikâyem halkası hep yerinde: görülmemiş hikâye varsa renkli, yoksa soluk.
     * Akşam (hikâye saatinden 1 sa önce) bugünün, gündüz görülmemişse dünün hikâyesi.
     */
    private fun updateStoryRing() {
        val r = storyRing as? android.widget.FrameLayout ?: return
        val c = java.util.Calendar.getInstance()
        val m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        val evening = runCatching { Koc.kapanis(m) }.getOrDefault(false)
        val y = Gun.key(1)
        val newToday = evening && Db.flagStr("storySeen") != Db.today()
        val newYesterday = !evening && Db.flagStr("storySeen") != y && Db.flagStr("storySeenPrev") != y
        storyRingOff = when { newToday -> 0; newYesterday -> 1; else -> -1 }
        val fresh = storyRingOff >= 0
        (r.getChildAt(0).background as? android.graphics.drawable.GradientDrawable)?.setStroke(dp(2), if (fresh) Look.accent else Look.dim)
        r.getChildAt(1).visibility = if (fresh) View.VISIBLE else View.GONE
        r.alpha = if (fresh) 1f else 0.6f
        r.visibility = View.VISIBLE
    }

    private var ideaBadge: TextView? = null
    private fun updateIdeaBadge() {
        val b = ideaBadge ?: return
        val n = runCatching { Fikir.inbox().size }.getOrDefault(0)
        b.text = when { n <= 0 -> ""; n > 9 -> "9+"; else -> "$n" }
    }

    /** Servis ayarda açık ama çalışmıyor: kapatıp açmak ve bir daha olmaması için kilit + otomatik başlatma */
    private fun stuckHelp() {
        val xi = Perms.isXiaomi()
        Pencere(this)
            .setTitle("Odak servisi takıldı")
            .setMessage("Arka planı temizleyince telefon Sadece Telefon'u kapattı; Android de servisi \"hatalı çalışıyor\" diye bıraktı.\n\n" +
                "Şimdi: Erişilebilirlik'te \"Sadece Telefon · Odak\"ı kapatıp yeniden aç.\n\n" +
                "Bir daha olmasın: " + (if (xi) "otomatik başlatmayı aç ve " else "") + "\"Sadece Telefon · kilit\" kartını son uygulamalarda kilitle.")
            .setPositiveButton("Erişilebilirlik'i aç") { _, _ -> safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .setNeutralButton("Kilit kartı") { _, _ -> LockActivity.open(this) }
            .setNegativeButton("Kapat", null)
            .show()
    }

    fun izinYenile() = refreshStatus()
    private var durumTam = ""; private var durumBas = emptyList<String>(); private var durumEk = emptyList<String>(); private var durumAd = ""
    /** Durum hep tek satır: sığmazsa önce sondaki ekler, sonra modun yanındakiler düşer; modun adı kalır. Tamamı dokununca görünür */
    private fun durumSigdir() { if (durumBas.isEmpty()) return
        val w = (modeTv.width.takeIf { it > 0 } ?: (resources.displayMetrics.widthPixels - dp(70))) - modeTv.paddingLeft - modeTv.paddingRight
        val b = durumBas.toMutableList(); val e = durumEk.toMutableList(); fun yazi() = (b + e).joinToString(" · ") + "  ›"
        while (modeTv.paint.measureText(Dil.t(yazi())) > w) { if (e.isNotEmpty()) e.removeAt(e.size - 1) else { val i = b.indexOfLast { it != durumAd }; if (i < 0 || b.size == 1) break; b.removeAt(i) } }
        if (modeTv.text.toString() != Dil.t(yazi())) modeTv.text = yazi() }
    /** Plan arada: mola ya da tam kapatma (korumayı hiç seçmemiş olan sayılmaz) */
    private val araMi get() = Vicdan.acik && Koruma.acik
    private fun refreshStatus() {
        refreshDevam()
        refreshGorev()
        hicriTv?.text = Ev.hicri(); tarihTv?.text = bugunTarih()
        updateIdeaBadge()
        updateStoryRing()
        // Odak servisi kapalıysa hiçbir kural çalışmaz: göze batan tek satır
        val a11yOff = Koruma.acik && FocusService.instance == null && !Perms.baglaniyor(this)
        // ayarda açık görünüp çalışmıyorsa: telefonun arka plan temizliği kapatmış ("hatalı çalışıyor")
        val stuck = a11yOff && Perms.focusEnabledInSettings(this)
        if (stuck && Db.flag("recentLock")) Db.setFlag("recentLock", false)
        val draft = KartTaslak.pending()   // yapay zekâya gidilip dönülmüş: kart hazırlığına tek dokunuş
        val eksik = runCatching { Perms.eksik(this) }.getOrDefault(emptyList())
        val izin = !a11yOff && draft == null && eksik.isNotEmpty()   // odak açık ama başka izin eksik: turuncu kutu
        val kutu = a11yOff || izin
        warnTv.visibility = if (kutu || Update.available || draft != null) View.VISIBLE else View.GONE
        // kurallar durduysa dolu kırmızı kutu: ince yazı gözden kaçıyordu
        warnTv.setTextColor(if (a11yOff) android.graphics.Color.WHITE else if (izin) Look.fg else Look.accent)
        warnTv.maxLines = if (a11yOff) 4 else if (izin) 3 else 1
        warnTv.background = if (a11yOff) KartPage.round(this, 14, android.graphics.Color.rgb(196, 48, 54)) else if (izin) KartPage.round(this, 14, KartPage.soft(Look.amber, 34), Look.amber) else null
        if (kutu) warnTv.setPadding(dp(14), dp(10), dp(14), dp(10)) else warnTv.setPadding(0, dp(3), 0, dp(3))
        warnTv.text = if (!a11yOff && draft != null) "Kart hazırlığına dön: ${KartTaslak.title(draft)}  ›" else if (izin) Perms.eksikYazi(eksik) else if (!a11yOff) "Yeni sürüm var · güncelle  ›" else if (stuck) "Şu an seni koruyan bir şey yok\nOdak servisi takıldı. Düzelt  ›" else "Şu an seni koruyan bir şey yok\nOdak servisi kapalı. Aç  ›"
        if (a11yOff && eksik.isNotEmpty()) warnTv.append("\n${eksik.size} izin daha eksik")
        // namaz vakti
        prayerTv.text = if (!Db.hasLocation) "Namaz vakti için konumunu gir  ›"
        else {
            val n = PrayerTimes.next(Db.lat, Db.lon, Db.offsets)
            // Ramazan'da imsak ve akşam, sahur ve iftar diye görünür
            val ad = if (n.name == PrayerTimes.NAMES[4] && Ramazan.icinde) "İftar" else if (n.name == PrayerTimes.NAMES[0] && Ramazan.icinde) "Sahur sonu" else n.name
            "$ad ${PrayerTimes.hhmm(n.minuteOfDay)} · ${PrayerTimes.remaining(n.minutesLeft)}"
        }
        prayerTv.setTextColor(Look.fg)
        if (Db.hasLocation) {
            // şu anki vaktin farzı: kılındıysa ✓; vaktin çıkmasına az kaldıysa amber / kırmızı
            val n = PrayerTimes.next(Db.lat, Db.lon, Db.offsets)
            val farz = when (PrayerTimes.NAMES.indexOf(n.name)) { 1 -> 0; 3 -> 1; 4 -> 2; 5 -> 3; 0 -> 4; else -> -1 }
            if (farz >= 0) {
                val prayed = runCatching { Yol.day().optBoolean("f$farz") }.getOrDefault(false)
                when {
                    prayed -> { prayerTv.text = "✓ " + prayerTv.text; prayerTv.setTextColor(Look.gray) }
                    n.minutesLeft <= 20 -> prayerTv.setTextColor(Look.red)
                    n.minutesLeft <= 45 -> prayerTv.setTextColor(Look.amber)
                }
            }
        }
        // mod
        val a = Policy.current()
        val src = when {
            a.manual -> "Elle"
            Smart.isPlanMode(a.mode.id) -> "Akıllı plan"
            else -> null
        }
        val modeText = if (a.mode.id == 0 && !a.manual) (if (Koruma.kapali) "Serbest" else if (Vicdan.acik) Vicdan.kisa() else if (Smart.current != null) "Akıllı plan · Serbest saat" else if (Plansiz.aktif) "Plan yok · hepsi bekletmeli" else "Serbest")
        else listOfNotNull(src, a.mode.name, Policy.untilText(a.until).takeIf { it.isNotEmpty() }).joinToString(" · ")
        // tek özet satırı: mod + (varsa) bildirim + (varsa) en önemli Ahiret Yolum bilgisi
        val extra = mutableListOf<String>()
        val c = NotifService.count() + NotifService.active().size
        if (c > 0) extra += "$c bildirim"
        if (WeekActivity.due()) extra += "haftalık muhasebe"
        if (Db.featYol) {
            val (done, total) = Yol.todayScore()
            val due = Yol.dueCount()
            when {
                Yol.muhasebeOpen() && !Yol.muhasebeDone() -> extra += "muhasebe"
                due > 0 -> extra += "$due hal hatır"
                Fikir.enabled && Fikir.inbox().isNotEmpty() -> extra += "${Fikir.inbox().size} fikir"
                // gece yarısından sabaha kadar yeni günün 0/8'i gösterilmez
                total > 0 && java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) >= 5 -> extra += "Ahiret Yolum $done/$total"
            }
        }
        durumTam = (listOf(modeText) + extra).joinToString(" · "); durumBas = modeText.split(" · "); durumEk = extra; durumAd = if (a.mode.id == 0 && !a.manual) durumBas.last() else a.mode.name; durumSigdir()
        altUyari?.let { it.visibility = if (a11yOff && slots.getOrNull(pager.page)?.kind != P_HOME) View.VISIBLE else View.GONE; altGor() }
        notifTv.visibility = View.GONE
        yolTv.visibility = View.GONE
        // ilk hafta: ipucu yerine günün kurulum adımı, belirgin
        // aynı anda tek uyarı: üstte izin kutusu varken ipucu, adım ve anket beklemede
        val ara = araMi      // plan kapalıyken ipucunun yerinde: planı şimdi başlat
        val adim = if (ara || kutu) null else runCatching { IlkHafta.today(this) }.getOrNull()
        val anket = !kutu && !ara && adim == null && !IlkHafta.active() && YeniActivity.aksam()
        anketRow?.visibility = if (anket) View.VISIBLE else View.GONE
        val tip = if (kutu || ara || anket || adim != null || IlkHafta.active()) null else runCatching { Tips.today(this) }.getOrNull()
        tipId = tip?.id
        tipTv.visibility = if (tip == null && adim == null && !ara) View.GONE else View.VISIBLE
        tipTv.text = if (ara) "${Vicdan.kisa()}\n${Vicdan.BASLAT}  ›" else if (adim != null) "Bugünün adımı\n${adim.text}  ›" else if (tip == null) "" else "İpucu: ${tip.text}  ›"
        tipTv.maxLines = if (adim != null || ara) 3 else 2
        tipTv.background = if (adim != null || ara) KartPage.round(this, 14, KartPage.soft(Look.accent, 28), Look.accent) else null
        (tipTv.layoutParams as? LinearLayout.LayoutParams)?.let { it.topMargin = if (adim != null || ara) dp(8) else 0; tipTv.layoutParams = it }
        if (adim != null || ara) tipTv.setPadding(dp(12), dp(9), dp(12), dp(9)) else tipTv.setPadding(tipPad[0], tipPad[1], tipPad[2], tipPad[3])
        updateDots()
        if (::pager.isInitialized && kindAt(pager.page) == P_TODAY) todayPage.refresh()
    }

    private fun showContent() {
        val (text, src) = Content.split(Content.today())
        contentText.text = text
        contentSrc.text = src
        contentSrc.visibility = if (src.isEmpty()) View.GONE else View.VISIBLE
    }

    private class Fav(val key: String, val title: String, val sub: String, val dimmed: Boolean, val icon: android.graphics.drawable.Drawable?,
                      val folderLetter: String?, val click: () -> Unit, val long: () -> Unit)
    private fun favListesi(): List<Fav> {
        val source = apps.ifEmpty { Apps.cache }
        val favs = ArrayList<Fav>()
        for (k in Ev.uygulamalar()) {
            if (k.startsWith("folder:")) {
                val name = k.removePrefix("folder:")
                val items = Db.folders[name] ?: continue
                favs += Fav(k, name, "${items.size} uygulama  ›", false, null, name.take(1).uppercase(java.util.Locale("tr")),
                    { openDrawer(name) }, { folderMenu(name) })
                continue
            }
            val e = source.firstOrNull { it.key == k } ?: continue
            val d = Policy.decide(this, e.pkg)
            favs += Fav(k, e.label, statusLine(e, d), d is Policy.Decision.Block, if (Look.icons) Apps.icon(this, e) else null,
                if (Look.icons) null else e.label.take(1).uppercase(java.util.Locale("tr")), { open(e) }, { appMenu(e) })
        }
        return favs
    }

    private fun favIzgara() = when (Look.favStyle) { 1 -> Izgara(this, 4, 0); 2 -> Izgara(this, 1, 0); else -> Izgara(this, 2, dp(10)) }

    /** Uygulamalar: kart, simge ızgarası ya da liste. Alt satırda durum bilgisi. */
    private fun refreshFavorites() {
        favBox.removeAllViews()
        if (apps.ifEmpty { Apps.cache }.isEmpty()) return
        val favs = favListesi()
        if (favs.isEmpty()) { favBox.addView(label("Sık kullandığın uygulamayı buraya koy: yukarı çek, uygulamaya basılı tut, “Favorilere ekle” de.", 15f, Look.gray).apply { setLineSpacing(0f, 1.25f) }); return }
        favBox.addView(favIzgara().apply { favs.forEach { addView(favHucre(it)) } }, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun favHucre(f: Fav): View {
        fun iconView(size: Int): View =
            if (f.icon != null) ImageView(this).apply {
                setImageDrawable(Look.styleIcon(f.icon))
                if (f.dimmed) alpha = 0.35f
                layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
            } else label(f.folderLetter ?: "•", size * 0.42f, when (Look.harf) { 1 -> android.graphics.Color.WHITE; 2 -> android.graphics.Color.BLACK; else -> Look.fg }).apply {
                gravity = Gravity.CENTER
                background = if (Look.harf == 0) cardBg(size / 3) else android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(size / 3).toFloat()
                    setColor(if (Look.harf == 1) android.graphics.Color.BLACK else android.graphics.Color.WHITE); setStroke(dp(1), if (Look.harf == 1) 0x47FFFFFF else 0x33000000) }
                if (f.dimmed) alpha = 0.5f
                layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
            }
        return when (Look.favStyle) {
            1 -> LinearLayout(this).apply { // simge + altında isim
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(8), 0, dp(8))
                addView(iconView(52))
                addView(label(f.title, 12f, if (f.dimmed) Look.dim else Look.fg).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(2), dp(6), dp(2), 0)
                }, LinearLayout.LayoutParams(MATCH, WRAP))
                setOnClickListener { f.click() }
                setOnLongClickListener { f.long(); true }
            }
            2 -> LinearLayout(this).apply { // simge + isim, sağda durum
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
                if (Look.icons) addView(iconView(34))
                addView(label(f.title, 20f, if (f.dimmed) Look.dim else Look.fg).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(14), 0, dp(8), 0)
                }, LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(label(f.sub, 12f, Look.gray))
                setOnClickListener { f.click() }
                setOnLongClickListener { f.long(); true }
            }
            else -> card(f.title, f.sub, f.dimmed, f.click, f.long, if (Look.icons) f.icon else null).apply { minimumHeight = dp(84) }
        }
    }

    private fun statusLine(e: AppEntry, d: Policy.Decision): String {
        val c = Db.cfg(e.pkg)
        val used = if (Usage.granted(this)) Usage.todayMs(this, e.pkg) else 0L
        return when {
            d is Policy.Decision.Block -> "engelli"
            Policy.limitOf(e.pkg) > 0 -> "${used / 60_000} / ${Policy.limitOf(e.pkg)} dk"
            d is Policy.Decision.Friction -> "bekletmeli" + if (used >= 60_000) " · ${Usage.fmt(used)}" else ""
            used >= 60_000 -> "bugün ${Usage.fmt(used)}"
            else -> ""
        }
    }

    private fun card(
        title: String, sub: String, dimmed: Boolean, click: () -> Unit, long: () -> Unit,
        icon: android.graphics.drawable.Drawable? = null
    ): View {
        val text = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            addView(label(title, 17f, if (dimmed) Look.dim else Look.fg).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            if (sub.isNotEmpty()) addView(label(sub, 11.5f, Look.gray).apply {
                maxLines = 1
                setPadding(0, dp(3), 0, 0)
            })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (icon != null) Gravity.CENTER_VERTICAL else Gravity.BOTTOM
            background = cardBg()
            setPadding(dp(if (icon != null) 12 else 16), dp(12), dp(14), dp(14))
            if (icon != null) {
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(icon)
                    if (dimmed) alpha = 0.35f
                }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(10) })
            }
            addView(text, LinearLayout.LayoutParams(0, WRAP, 1f))
            setOnClickListener { click() }
            setOnLongClickListener { long(); true }
        }
    }

    // ------------------------------------------------------------ çekmece

    private fun buildDrawer(): LinearLayout {
        val col = RafKutu(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), 0)
            rootBg(opaque = true)
            cekilir = { rafVar() }; gec = { rafGec(it) }
        }
        rafSerit = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        rafKay = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(dp(24)); addView(rafSerit) }
        search = EditText(this).apply {
            hint = Dil.t("Uygulama ya da kişi ara")
            setHintTextColor(Look.dimYazi)
            setTextColor(Look.fg)
            textSize = 24f * Look.scale
            typeface = Look.font
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filter(s?.toString() ?: "", true)
            })
            setOnEditorActionListener { _, _, _ ->
                val first = adapter.items.firstOrNull { it is AppEntry } as? AppEntry
                val q = search.text.toString().trim()
                if (webMode && q.isNotEmpty()) webSearch(q)
                else if (first != null) open(first) else if (q.isNotEmpty()) webSearch(q)
                true
            }
        }
        listView = ListView(this).apply {
            divider = null
            dividerHeight = 0
            setSelector(ColorDrawable(Color.TRANSPARENT))
            isVerticalScrollBarEnabled = false
            setAdapter(this@MainActivity.adapter)
            setOnItemClickListener { _, _, pos, _ -> rowClick(this@MainActivity.adapter.items[pos]) }
            setOnItemLongClickListener { _, _, pos, _ ->
                when (val r = this@MainActivity.adapter.items[pos]) {
                    is AppEntry -> appMenu(r)
                    is String -> folderMenu(r)
                }
                true
            }
        }
        col.addView(search, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(rafKay, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(listView, LinearLayout.LayoutParams(MATCH, 0, 1f)); col.govde = listView
        return col
    }

    // ------------------------------------------------------------ çekmecenin yan klasörleri

    private var raf = ""                       // seçili klasör; boş: tümü
    private var raflar: List<Raf.Sekme> = emptyList()
    private lateinit var rafSerit: LinearLayout
    private lateinit var rafKay: android.widget.HorizontalScrollView
    private fun rafVar() = !webMode && folder == null && search.text.isBlank() && raflar.isNotEmpty()
    private fun rafSec(id: String) { raf = id; filter("", false); listView.setSelection(0)
        if (id.isNotEmpty()) { search.clearFocus(); (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0) } }
    /** Baştan sona dolanır: "Tümü"nden iki yana da klasör vardır */
    private fun rafGec(yon: Int) { val l = listOf("") + raflar.map { it.id }; buzz(); rafSec(l[(l.indexOf(raf).coerceAtLeast(0) + yon).mod(l.size)]) }
    private fun rafCiz() {
        rafKay.visibility = if (rafVar()) View.VISIBLE else View.GONE; if (!rafVar()) return
        rafSerit.removeAllViews(); var secili: View? = null
        fun ekle(ad: String, on: Boolean, uzun: (() -> Unit)?, tik: () -> Unit) = rafSerit.addView(label(ad, 14.5f, if (on) Look.bg else Look.gray).apply {
            gravity = Gravity.CENTER; minHeight = dp(36); setPadding(dp(14), 0, dp(14), 0); maxLines = 1; isSelected = on; if (on) { secili = this; background = KartPage.round(this@MainActivity, 18, Look.fg) }
            setOnClickListener { buzz(); tik() }; if (uzun != null) setOnLongClickListener { uzun(); true } }, LinearLayout.LayoutParams(WRAP, dp(36)).apply { topMargin = dp(6); bottomMargin = dp(6); rightMargin = dp(2) })
        ekle("Tümü", raf.isEmpty(), null) { rafSec("") }
        for (x in raflar) ekle(x.ad, x.id == raf, { rafMenu(x) }) { rafSec(x.id) }
        ekle("Düzenle", false, null) { rafDuzenle() }
        val v = secili ?: return; rafKay.post { rafKay.smoothScrollTo((v.left - (rafKay.width - v.width) / 2).coerceAtLeast(0), 0) }
    }
    private fun rafMenu(x: Raf.Sekme) { val g = raflar.map { it.id }; val i = g.indexOf(x.id); val acts = ArrayList<Pair<String, () -> Unit>>()
        if (i > 0) acts += "Sola al" to { Raf.kaydir(x.id, -1, g); refreshAll() }
        if (i < g.size - 1) acts += "Sağa al" to { Raf.kaydir(x.id, 1, g); refreshAll() }
        if (x.id.startsWith("f:")) acts += "Klasör ayarları" to { folderMenu(x.ad) }
        else { acts += "Adını değiştir" to { ask("Klasörün adı", x.ad) { n -> Raf.adYaz(x.id, n.trim().ifEmpty { Raf.AD[x.id] ?: x.ad }); refreshAll() } }; acts += "Gizle" to { Raf.gizle(x.id); raf = ""; refreshAll() } }
        acts += "Bütün klasörleri düzenle" to { rafDuzenle() }
        choose(x.ad, acts.map { it.first }) { acts[it].second() } }
    private fun rafDuzenle() { val g = Raf.gizli(); val opts = mutableListOf("Sıralarını değiştir", "Yeni klasör"); if (g.isNotEmpty()) opts += "Gizlenenler (${g.size})"; opts += "Klasörleri kapat"
        choose("Klasörler\nUygulamayı başka klasöre taşımak için üstüne basılı tut.", opts) { w -> when (opts[w]) {
            "Sıralarını değiştir" -> Sirala.sheet(this, "Klasörlerin sırası", raflar.map { it.id to it.ad }, raf) { ids -> Raf.siraYaz(ids); refreshAll() }
            "Yeni klasör" -> rafYeni()
            "Klasörleri kapat" -> { Db.setFlag("rafAcik", false); raf = ""; refreshAll(); toast("Kapandı. Açmak için bir uygulamaya basılı tut › Klasör") }
            else -> choose("Hangisi geri gelsin?", g.map { Raf.ad(it) }) { i -> Raf.gizle(g[i], false); refreshAll() } } } }
    /** Yeni klasör: ad, sonra içine girecekler */
    private fun rafYeni(e: AppEntry? = null) = ask("Klasörün adı", "") { n0 -> val n = n0.trim(); if (n.isEmpty()) return@ask
        if (e != null) { Raf.tasi(e, "f:$n"); refreshAll(); return@ask }
        val l = apps.filter { !Db.cfg(it.pkg).hidden }; val s = BooleanArray(l.size)
        Pencere(this).setTitle("$n: neler olsun?").setMultiChoiceItems(l.map { it.label }.toTypedArray(), s) { _, i, c -> s[i] = c }.setNegativeButton("Vazgeç", null)
            .setPositiveButton("Tamam") { _, _ -> l.indices.filter { s[it] }.forEach { Raf.tasi(l[it], "f:$n") }; if (s.any { it }) raf = "f:$n"; refreshAll() }.show() }

    private fun rowClick(r: Any) {
        when (r) {
            is AppEntry -> open(r)
            is String -> { folder = r; search.setText(""); filter("", false) }
            is WebSearch -> webSearch(r.q)
            is Kisiler.Kisi -> kisiMenu(r)
            is HiddenPin -> withParent("Gizli uygulama: ${r.e.label}") { open(r.e) }
            KisiIzin -> Kisiler.ask(this)
        }
    }

    private fun reloadApps() {
        val ctx = applicationContext
        Thread {
            val list = Apps.load(ctx)
            if (Look.icons || Look.favStyle != 0) Apps.preloadIcons(ctx)
            runOnUiThread {
                apps = list; Raf.temizle()
                val placed = Auto.apply(list)
                if (placed > 0) {
                    if (!Db.flag("setupRunning")) toast("$placed dikkat dağıtıcı uygulama modlara eklendi (Ayarlar › Modlar)")
                    FocusService.poke()
                }
                filter(search.text.toString(), false)
                refreshFavorites()
            }
        }.start()
    }

    private fun filter(q: String, typed: Boolean) {
        val n = normalize(q.trim())
        val f = folder
        val rows = ArrayList<Any>()
        if (f != null) {
            val keys = Db.folders[f] ?: emptyList<String>()
            rows.addAll(apps.filter { it.key in keys && (n.isEmpty() || it.norm.contains(n)) })
            search.hint = Dil.c("$f ›")
        } else {
            search.hint = Dil.t("Uygulama ya da kişi ara")
            val last = Recent.lastUsed(this)
            val visible = apps.filter { !Db.cfg(it.pkg).hidden }
            if (n.isEmpty()) {
                val recent = visible.filter { !it.work && (last[it.pkg] ?: 0L) > 0L }
                    .sortedByDescending { last[it.pkg] ?: 0L }
                    .distinctBy { it.pkg }
                    .take(6)
                raflar = Raf.sekmeler(apps); val sek = raflar.firstOrNull { it.id == raf }; if (sek == null) raf = ""
                if (sek != null) rows.addAll(sek.l)
                else {
                if (recent.isNotEmpty()) {
                    rows.add(Header("Son kullanılanlar"))
                    rows.addAll(recent)
                }
                if (Db.folders.isNotEmpty() && !Raf.acik) {
                    rows.add(Header("Klasörler"))
                    rows.addAll(Db.folders.keys)
                }
                rows.add(Header("Tümü"))
                rows.addAll(visible)
                }
            } else {
                // önce adı aranan harflerle başlayanlar, sonra en son kullanılanlar
                rows.addAll(visible.filter { it.norm.contains(n) }.sortedWith(
                    compareBy<AppEntry> { if (normalize(it.label).startsWith(n)) 0 else 1 }
                        .thenByDescending { last[it.pkg] ?: 0L }
                ))
                // gizlenenler: yalnız tam adı yazılınca; 5 sn bekleyip görünür (veli PIN'i açıksa PIN ister)
                val hid = apps.filter { Db.cfg(it.pkg).hidden && normalize(it.label) == n }
                if (hid.isNotEmpty()) {
                    if (Db.pinOn) { rows.add(Header("Gizli")); hid.forEach { rows.add(HiddenPin(it)) } }
                    else {
                        val now = System.currentTimeMillis()
                        if (hidQuery != n) { hidQuery = n; hidAt = now + 5_000L }
                        if (now >= hidAt) { rows.add(Header("Gizli")); rows.addAll(hid) }
                        else {
                            rows.add(Header("Gizli uygulama · ${((hidAt - now + 999) / 1000)} sn"))
                            handler.removeCallbacks(hidTick); handler.postDelayed(hidTick, 1000)
                        }
                    }
                } else hidQuery = ""
                if (Db.flag("kisiAra", true)) {
                    val ks = Kisiler.find(n)
                    if (ks.isNotEmpty()) { rows.add(Header("Kişiler")); rows.addAll(ks) }
                    else if (n.length >= 2 && Kisiler.offer(this, rows.none { it is AppEntry })) rows.add(KisiIzin)
                }
            }
        }
        if (webMode && q.isBlank()) rows.clear()
        if (q.isNotBlank()) { if (webMode) rows.add(0, WebSearch(q.trim())) else rows.add(WebSearch(q.trim())) }
        // liste ancak bütün değişikliklerden sonra ve kopya olarak verilir; yoksa kaydırma sırasında ListView çöker
        adapter.items = ArrayList(rows)
        adapter.notifyDataSetChanged()
        search.hint = if (webMode) Dil.t(if (Db.flag("kisiAra", true)) "Google'da ya da kişilerde ara" else "Google'da ara") else if (f != null) "$f ›" else Dil.t("Uygulama ya da kişi ara")
        rafCiz()
        val appRows = rows.filterIsInstance<AppEntry>()
        // kişi de eşleşiyorsa otomatik açma: kullanıcı kişiyi seçmek istiyor olabilir
        if (typed && !webMode && n.isNotEmpty() && Db.autoOpen && appRows.size == 1 && rows.none { it is Kisiler.Kisi }) open(appRows[0])
    }

    private fun open(e: AppEntry) {
        Apps.open(this, e)
        handler.postDelayed({ closeDrawer() }, 250)
    }

    private fun openDrawer(inFolder: String? = null, web: Boolean = false) {
        folder = inFolder; raf = ""
        webMode = web
        filter("", false)
        loadKisiler()
        pager.visibility = View.GONE
        drawer.visibility = View.VISIBLE; ders?.olay(IlkDers.CEKMECE)
        listView.setSelection(0)
        if (inFolder == null) {
            search.requestFocus()
            handler.postDelayed({
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
            }, 120)
        }
    }

    // ---- ilk ders
    private var ders: IlkDers? = null
    private var cekRow: View? = null
    private var tarihTv: TextView? = null
    private fun bugunTarih() = java.text.SimpleDateFormat("d MMMM EEEE", Dil.yerel).format(java.util.Date())
    private fun dersKur() { if (!::pager.isInitialized) return; goLogical(P_HOME); if (drawer.visibility == View.VISIBLE) closeDrawer()
        ders = IlkDers(this) { ders?.let { root.removeView(it) }; ders = null; cekRow?.visibility = if (IlkDers.ipucu()) View.VISIBLE else View.GONE }.also { root.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)) }; cekRow?.visibility = View.INVISIBLE }
    /** Dersin "İleri" düğmesi: hareketi yapamayan da listeyi görsün */
    fun dersListe(ac: Boolean) { if (ac) openDrawer() else closeDrawer() }

    private fun closeDrawer() {
        if (!::drawer.isInitialized) return
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(search.windowToken, 0)
        folder = null
        webMode = false
        if (search.text.isNotEmpty()) search.setText("")
        val acikti = drawer.visibility == View.VISIBLE; drawer.visibility = View.GONE; if (acikti) ders?.olay(IlkDers.KAPANDI)
        cekRow?.visibility = if (ders != null) View.INVISIBLE else if (IlkDers.ipucu()) View.VISIBLE else View.GONE
        pager.visibility = View.VISIBLE
    }

    private fun colorFor(e: AppEntry): Int {
        val d = Policy.decide(this, e.pkg)
        return when (d) {
            is Policy.Decision.Block -> Look.dim
            is Policy.Decision.Friction -> Look.gray
            else -> Look.fg
        }
    }

    class Header(val text: String)
    class HiddenPin(val e: AppEntry)
    private var hidQuery = ""
    private var hidAt = 0L
    private val hidTick = Runnable { if (::drawer.isInitialized && drawer.visibility == View.VISIBLE && hidQuery.isNotEmpty()) filter(search.text.toString(), false) }
    class WebSearch(val q: String)
    object KisiIzin

    private fun kisiMenu(k: Kisiler.Kisi) {
        val wa = runCatching { packageManager.getPackageInfo("com.whatsapp", 0); true }.getOrDefault(false)
        val opts = mutableListOf("Ara", "Mesaj gönder")
        if (wa) opts += "WhatsApp"
        opts += "Kişiyi aç"
        choose("${k.name} · ${k.number}", opts) { i ->
            val tel = Uri.fromParts("tel", k.number, null)
            when (opts[i]) {
                "Ara" -> safeStart(Intent(Intent.ACTION_DIAL, tel))
                "Mesaj gönder" -> safeStart(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", k.number, null)))
                "WhatsApp" -> safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + Kisiler.intl(k.digits))).setPackage("com.whatsapp"))
                else -> safeStart(Intent(Intent.ACTION_VIEW, k.uri))
            }
            handler.postDelayed({ closeDrawer() }, 250)
        }
    }

    private fun loadKisiler() {
        if (!Kisiler.granted(this) || !Db.flag("kisiAra", true) || !Kisiler.stale()) return
        val ctx = applicationContext
        Thread { Kisiler.load(ctx); runOnUiThread { if (::search.isInitialized && search.text.isNotBlank()) filter(search.text.toString(), false) } }.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 41) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) loadKisiler()
        else Kisiler.denied(this)
        if (::search.isInitialized) filter(search.text.toString(), false)
    }

    inner class RowAdapter : BaseAdapter() {
        var items: List<Any> = emptyList()
        override fun getCount() = items.size
        override fun getItem(position: Int): Any = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = items[position] !is Header
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val tv = (convertView as? TextView) ?: label("", 21f)
            when (val r = items[position]) {
                is Header -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null) // geri dönüştürülen satırdan simge kalmasın
                    tv.text = r.text.uppercase(java.util.Locale("tr"))
                    tv.textSize = 11f * Look.scale
                    tv.letterSpacing = 0.15f
                    tv.setTextColor(Look.dimYazi)
                    tv.setPadding(0, if (position == 0) dp(8) else dp(22), 0, dp(6))
                }
                is AppEntry -> {
                    style(tv); tv.text = r.label; tv.setTextColor(colorFor(r))
                    if (Look.icons) {
                        val ic = Apps.icon(this@MainActivity, r)?.let { Look.styleIcon(it) }
                        ic?.setBounds(0, 0, dp(30), dp(30))
                        ic?.alpha = if (colorFor(r) == Look.dim) 90 else 255
                        tv.setCompoundDrawablesRelative(ic, null, null, null)
                        tv.compoundDrawablePadding = dp(14)
                    } else tv.setCompoundDrawablesRelative(null, null, null, null) // geri dönüştürülen satırda eski simge kalmasın
                }
                is Kisiler.Kisi -> {
                    style(tv); tv.text = r.name; tv.setTextColor(Look.fg)
                }
                is HiddenPin -> {
                    style(tv); tv.text = "${r.e.label} · PIN ile aç"; tv.setTextColor(Look.accent)
                }
                KisiIzin -> {
                    style(tv); tv.text = "Kişilerde de ara (izin ver)"; tv.setTextColor(Look.accent); tv.textSize = 16f * Look.scale
                }
                is WebSearch -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                    style(tv); tv.text = "Google'da ara: \u201C${r.q}\u201D"; tv.setTextColor(Look.accent)
                }
                is String -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                    style(tv); tv.text = "$r ›"; tv.setTextColor(Look.fg)
                }
            }
            return tv
        }

        private fun style(tv: TextView) {
            tv.setCompoundDrawablesRelative(null, null, null, null)
            tv.textSize = 21f * Look.scale
            tv.letterSpacing = 0f
            tv.setPadding(0, dp(11), 0, dp(11))
        }
    }

    // ------------------------------------------------------------ menüler

    private fun appMenu(e: AppEntry) {
        val c = Db.cfg(e.pkg)
        val fav = e.key in Db.favorites
        val acts = ArrayList<Pair<String, () -> Unit>>()

        acts += (if (fav) "Favorilerden çıkar" else "Favorilere ekle") to {
            Db.favorites = if (fav) Db.favorites - e.key else Db.favorites + e.key
            refreshFavorites()
        }
        if (fav && Db.favorites.size > 1) acts += "Ana ekranı düzenle" to { sortFavorites(e.key) }
        acts += "Yeniden adlandır" to {
            ask("Yeni isim (boş = orijinal)", c.name) { s -> Db.edit(e.pkg) { it.name = s }; refreshAll() }
        }
        acts += (if (Raf.acik) "Klasör: ${Raf.ad(Raf.yeri(e))}" else "Klasöre ekle / çıkar") to { if (Raf.acik) rafPick(e) else folderPick(e) }
        acts += "Kategori: ${Auto.kindName(Auto.reportKind(e.pkg))}" to { categoryPick(e) }
        val pl = Smart.planLimit(e.pkg)
        acts += "Günlük limit: ${if (c.limit > 0) "${c.limit} dk" else "yok"}" + (if (pl > 0) " · plan: $pl dk" else "") to { limitPick(e) }
        acts += "Durumu: neden açık / kapalı?" to { showWhy(e.pkg) }
        acts += Bekleyen.kuralAdi("appFr", e.pkg, "Bekleme ekranını kaldır", "Her açılışta bekleme ekranı") to { Bekleyen.kuralSor(this, "appFr", e.pkg, e.label) { refreshAll() } }
        acts += Bekleyen.kuralAdi("appBl", e.pkg, "Engeli kaldır", "Tamamen engelle") to { Bekleyen.kuralSor(this, "appBl", e.pkg, e.label) { refreshAll() } }
        acts += "Bildirim: ${Toplu.adi(e.pkg)}" to { Toplu.sor(this, e.pkg, e.label) { } }
        acts += "Listeden gizle" to {
            Db.edit(e.pkg) { it.hidden = true }
            Db.favorites = Db.favorites - e.key
            refreshAll()
        }
        acts += "Sistem bildirim ayarları" to {
            safeStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, e.pkg))
        }
        acts += "Uygulama bilgisi" to {
            safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${e.pkg}")))
        }
        acts += "Kaldır" to { withParent("${e.label} kaldırılsın mı?") { safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${e.pkg}"))) } }

        choose(e.label, acts.map { it.first }) { acts[it].second() }
    }

    private fun categoryPick(e: AppEntry) {
        val opts = listOf(-1 to "Otomatik", Auto.SOCIAL to "Sosyal medya", Auto.VIDEO to "Video",
            Auto.GAME to "Oyun", Auto.AI to "Yapay zekâ", Auto.COMM to "İletişim", Auto.NONE to "Diğer")
        choose("Kategori", opts.map { it.second }) { w ->
            val v = opts[w].first
            val before = Auto.kindOf(e.pkg)
            val doIt = {
                Db.edit(e.pkg) { it.cat = v }
                // sosyal / video / oyun yapılan uygulama modların kapalı ve bekletmeli listelerine de girer
                Auto.placeManual(e.pkg, v)
                FocusService.poke()
                refreshAll()
            }
            val after = when (v) { -1 -> Auto.kind(e); Auto.COMM -> Auto.NONE; else -> v }
            if (Db.pinOn) withParent("${e.label} kategorisi değişsin mi?") { doIt() }
            else if (before != Auto.NONE && after == Auto.NONE) looseConfirm(e.label, "Kategori kurallarının dışına çıkarıyorsun.") { doIt() }
            else doIt()
        }
    }

    private fun limitPick(e: AppEntry) {
        if (!Usage.granted(this)) toast("Limit için Ayarlar › Kullanım erişimi gerekli")
        val opts = intArrayOf(0, 10, 15, 30, 45, 60, 90, 120)
        val cur = Db.cfg(e.pkg).limit
        choose("Günlük limit" + (if (cur > 0) "\nŞu an $cur dk. Azaltmak hemen, artırmak yarın başlar." else ""), opts.map { if (it == 0) "Yok" else "$it dk" }) { w ->
            Bekleyen.appSureSor(this, e.pkg, e.label, opts[w]) { refreshAll() }
        }
    }

    private fun rafPick(e: AppEntry) { val simdi = Raf.yeri(e); val l = Raf.sira(); choose("${e.label} hangi klasörde dursun?", l.map { (if (it == simdi) "✓ " else "") + Raf.ad(it) } + "Yeni klasör…") { w -> if (w == l.size) rafYeni(e) else { Raf.tasi(e, l[w]); refreshAll() } } }
    private fun folderPick(e: AppEntry) {
        val names = Db.folders.keys.toList()
        val items = names.map { n -> if (e.key in Db.folders[n]!!) "✓ $n" else n } + "Yeni klasör…" + "Yan klasörleri aç"
        choose("Klasör", items) { w ->
            if (w == names.size + 1) { Db.setFlag("rafAcik", true); refreshAll() }
            else if (w == names.size) {
                ask("Klasör adı", "") { n ->
                    if (n.isEmpty()) return@ask
                    Db.folders.getOrPut(n) { mutableListOf() }.add(e.key)
                    Db.saveFolders(); refreshAll()
                }
            } else {
                val l = Db.folders[names[w]]!!
                if (e.key in l) l.remove(e.key) else l.add(e.key)
                Db.saveFolders(); refreshAll()
            }
        }
    }

    private fun folderMenu(name: String) {
        val key = "folder:$name"
        val fav = key in Db.favorites
        val acts = ArrayList<Pair<String, () -> Unit>>()
        acts += (if (fav) "Ana ekrandan çıkar" else "Ana ekrana ekle") to {
            Db.favorites = if (fav) Db.favorites - key else Db.favorites + key
            refreshFavorites()
        }
        if (fav && Db.favorites.size > 1) acts += "Ana ekranı düzenle" to { sortFavorites(key) }
        acts += "Yeniden adlandır" to {
            ask("Klasör adı", name) { n ->
                if (n.isEmpty() || n in Db.folders) return@ask
                val items = Db.folders.remove(name) ?: return@ask
                Db.folders[n] = items; Raf.adDegisti(name, n); if (raf == "f:$name") raf = "f:$n"
                Db.favorites = Db.favorites.map { if (it == key) "folder:$n" else it }
                Db.saveFolders(); refreshAll()
            }
        }
        acts += "Klasörü sil" to {
            Db.folders.remove(name)
            Db.favorites = Db.favorites - key
            Db.saveFolders(); refreshAll()
        }
        choose(name, acts.map { it.first }) { acts[it].second() }
    }

    /** Sıralama da ana ekranın üstünde yapılır */
    private fun sortFavorites(@Suppress("UNUSED_PARAMETER") lifted: String?) = duzenAc()

    private fun moveUp(key: String) {
        val l = Db.favorites.toMutableList()
        val i = l.indexOf(key)
        if (i <= 0) return
        l.removeAt(i); l.add(i - 1, key)
        Db.favorites = l
        refreshFavorites()
    }

    /** Elle mod seçimi. Serbest'e geçmek ve takvimi bozmak bekletmeli. */
    /**
     * Ana ekrandan mod değiştirme. Daha sıkı moda geçmek anında olur;
     * daha serbest moda geçmek (ya da takvime dönerek gevşemek) her zaman 30 sn bekletir
     * veya PIN ister — ayarlardaki "geri sayım" seçeneğinden bağımsız.
     */
    private fun modeMenu() {
        val modes = Db.modes.filter { !Smart.isPlanMode(it.id) }
        val now = Policy.current()
        if (Db.silenceActive) {
            val name = now.mode.name
            val opts = mutableListOf("$name bitsin")
            if (Db.silenceSohbet) opts.add(0, "Kürsü ekranı")
            choose("$name · ${Policy.untilText(Db.silenceUntil)}", opts) { w ->
                if (opts[w] == "Kürsü ekranı") startActivity(Intent(this, SohbetActivity::class.java))
                else looseConfirm("$name bitsin mi?", "Takvimdeki moda dönülecek.", 10) {
                    Policy.endSilence(); refreshStatus()
                }
            }
            return
        }
        val kacan = Kacan.durum(this)
        val items = modes.map { if (it.id == now.mode.id) "● ${it.name}" else it.name } +
            (if (now.manual) listOf("Plana dön") else emptyList()) + listOf("Sessizlik…", "Sohbet…", "Ben Medyacıyım" + (if (Medya.on) " · açık" else "…")) +
            (if (kacan.dk > 0) listOf(Kacan.ad(kacan)) else emptyList())
        choose((if (Smart.current != null) "Mod · plan şu an: ${Policy.scheduled().mode.name}" else "Mod") +
            "\nSerbest: modlar kalkar, günlük haklar sürer", items) { w ->
            val extra = w - modes.size - (if (now.manual) 1 else 0)
            if (extra == 3) { Kacan.sor(this) { refreshStatus() }; return@choose }
            if (extra == 2) { Medya.sor(this) { FocusService.poke(); refreshStatus() }; return@choose }
            if (extra >= 0) {
                val sohbet = extra == 1
                val durs = intArrayOf(30, 60, 90, 120, 180)
                choose(if (sohbet) "Sohbet ne kadar?" else "Sessizlik ne kadar?", durs.map { if (it < 60) "$it dk" else if (it % 60 == 0) "${it / 60} saat" else "${it / 60} sa ${it % 60} dk" }) { d ->
                    Kapi.freeStop()
                    Policy.startSilence(durs[d], sohbet)
                    refreshStatus()
                    if (sohbet) startActivity(Intent(this, SohbetActivity::class.java))
                }
                return@choose
            }
            if (w == modes.size) {
                val target = Policy.scheduled()
                val doIt = { Kapi.freeStop(); Db.overrideMode = -1; Plan.closeLoosen(); FocusService.poke(); refreshStatus() }
                if (Policy.strictness(target.mode) < Policy.strictness(now.mode))
                    askReason(now.mode.name, target.mode.name, target.until ?: (System.currentTimeMillis() + 3_600_000L)) { doIt() }
                else doIt()
                return@choose
            }
            val m = modes[w]
            if (m.id == now.mode.id) return@choose
            val loosening = Policy.strictness(m) < Policy.strictness(now.mode)
            fun set(minutes: Int, counted: Boolean) {
                val t0 = System.currentTimeMillis()
                var until = t0 + minutes * 60_000L
                // gevşek mod uyku dilimine taşmaz: uyku başlayınca biter
                if (loosening && counted) Kapi.nextSleep(t0 + 60_000L, until)?.let { until = it; toast("Uyku ${PrayerTimes.hhmm(java.util.Calendar.getInstance().apply { timeInMillis = it }.let { c -> c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE) })}'te başlıyor; o zamana kadar") }
                if (loosening) Kapi.freeStart(until) else Kapi.freeStop()
                Db.overrideMode = m.id
                Db.overrideUntil = until
                FocusService.poke(); refreshStatus()
            }
            // uyku diliminde: Dengeli/Kararlı'da yok, Yumuşak'ta gecede bir kez 15 dk
            if (loosening && Kapi.sleepNow()) {
                Kapi.nightFree(this) { mins -> Plan.logLoosen(now.mode.name, m.name, 4, System.currentTimeMillis() + mins * 60_000L); set(mins, false) }
                return@choose
            }
            // günlük Serbest bütçesi
            val left = if (loosening) Kapi.freeLeft() else Int.MAX_VALUE
            if (loosening && left <= 0) {
                Pencere(this).setTitle("Bugünkü Serbest süren bitti")
                    .setMessage("${Kapi.NAMES[Kapi.tempo]} tempoda günde ${Kapi.budget()} dk Serbest moda geçebilirsin; bugünkü süre doldu. Planın kendi serbest saatleri ayrı. Gerçekten gerekiyorsa uygulamanın bekleme ekranında \"Acil işim var · 5 dk\" var.")
                    .setPositiveButton("Tamam", null).show()
                return@choose
            }
            val durs = if (loosening) listOf(15, 30, 60, 90, 120).filter { it <= left }.ifEmpty { listOf(left) }.takeLast(4) else listOf(30, 60, 120, 240)
            val title = "${m.name} ne kadar?" + if (loosening) "\nBugün Serbest için $left dk kaldı" else ""
            choose(title, durs.map { if (it < 60) "$it dk" else if (it % 60 == 0) "${it / 60} saat" else "${it / 60} sa ${it % 60} dk" }) { d ->
                if (loosening) askReason(now.mode.name, m.name, System.currentTimeMillis() + durs[d] * 60_000L) { set(durs[d], true) }
                else set(durs[d], false)
            }
        }
    }

    /**
     * Daha serbest bir moda geçerken: önce sebep (iş, ders, iletişim cezasız; dinlenme ve
     * "dayanamadım" plana gevşetme sayılır), sonra 30 sn bekleme / PIN.
     */
    private fun askReason(from: String, to: String, until: Long, go: () -> Unit) {
        choose("$to moduna neden geçiyorsun?", Plan.REASONS.toList()) { r ->
            // tempoya göre: Yumuşak 30 sn, Dengeli 45/90, Kararlı 60→120→240 + sebep, günde 3 (iş/ders/iletişim sayılmaz)
            Kapi.instant(this, "$to moduna geç", "Şu anki $from modundan daha serbest bir moda geçiyorsun. Haftalık raporda bu süre ve açtığın uygulamalar görünecek.", counted = Plan.counts(r)) {
                Plan.logLoosen(from, to, r, until); go()
            }
        }
    }

    private fun refreshAll() {
        filter(search.text.toString(), false)
        refreshFavorites()
        FocusService.poke()
    }

    /** Saat uygulaması: önce standart alarm ekranı, olmazsa bilinen saat uygulamaları. */
    private fun openClock() {
        try {
            startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
        val known = listOf(
            "com.sec.android.app.clockpackage",   // Samsung
            "com.google.android.deskclock",       // Google / Pixel
            "com.android.deskclock",              // AOSP, Xiaomi, Oppo
            "com.oneplus.deskclock",
            "com.huawei.deskclock",
            "com.coloros.alarmclock",
            "com.miui.clock"
        )
        for (p in known) {
            val i = packageManager.getLaunchIntentForPackage(p) ?: continue
            safeStart(i)
            return
        }
        // son çare: adında "clock"/"saat" geçen uygulama
        Apps.cache.firstOrNull { it.pkg.contains("clock") || normalize(it.sysLabel) == "saat" }
            ?.let { Apps.start(this, it.key, it.pkg); return }
        toast("Saat uygulaması bulunamadı")
    }

    private fun openCalendar() {
        val i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
        safeStart(i)
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    private fun expandNotifications() {
        if (FocusService.notifications()) return
        toast("Bildirimler ekranın en üst kenarından çekince iner. Buradan açılması için Odak servisi gerekli.")
    }

    companion object {
        /** Ana ekran tuşu nereye: önce seçilen sayfa (hedef; -1 yok), oradayken basılınca uygulamaların ekranı */
        fun evTusu(hedef: Int, onde: Boolean, sayfa: Int): Int = if (hedef >= 0 && !(onde && sayfa == hedef)) hedef else P_HOME
        /** Üstünde başka sayfamız açıkken (Ayarlar, dosya seçici) bırakılmaz */
        internal fun evGorevi(i: Intent?, sayi: Int, konuk: Boolean) = konuk && sayi == 1 && i?.hasCategory(Intent.CATEGORY_HOME) == true
        const val EXTRA_PAGE = "page"
        const val EXTRA_EV = "evDuzen"
        const val EXTRA_SEC = "sec"
        /** Kısayol ve widget: kapalı sayfa da açılır */
        const val EXTRA_AC = "ac"
        const val P_YOL = 0
        const val P_TASKS = 1
        const val P_HOME = 2
        const val P_TODAY = 3
        const val P_PANO = 4
        const val P_KURAN = 5
        const val P_OKU = 6
        const val P_KART = 7
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}


/** Sayfa noktaları: etkin sayfa kapsül, diğerleri küçük nokta. */
class DotsView(ctx: android.content.Context) : View(ctx) {
    private var n = 1; private var p = 0
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    fun set(count: Int, page: Int) { n = count; p = page; requestLayout(); invalidate() }
    private val d get() = resources.displayMetrics.density
    override fun onMeasure(wm: Int, hm: Int) {
        val w = ((n - 1) * 6 * d + n * 6 * d + 12 * d + 24 * d).toInt()
        setMeasuredDimension(w, MeasureSpec.getSize(hm))
    }
    override fun onDraw(c: android.graphics.Canvas) {
        val r = 3 * d; val gap = 6 * d; val cap = 18 * d
        var x = 12 * d
        val cy = height / 2f
        for (i in 0 until n) {
            if (i == p) {
                paint.color = Look.fg
                c.drawRoundRect(x, cy - r, x + cap, cy + r, r, r, paint); x += cap + gap
            } else {
                paint.color = Look.dim
                c.drawCircle(x + r, cy, r, paint); x += 2 * r + gap
            }
        }
    }
}
