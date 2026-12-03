package com.humam.sade

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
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
    private lateinit var home: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var favBox: LinearLayout
    private lateinit var prayerTv: TextView
    private lateinit var modeTv: TextView
    private lateinit var usageTv: TextView
    private lateinit var notifTv: TextView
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

    private val ticker = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, 30_000)
        }
    }

    // ------------------------------------------------------------ yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        setContentView(root)
        build()

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (abs(dy) < abs(dx) || abs(dy) < dp(70)) return false
                if (drawer.visibility == View.VISIBLE) {
                    if (dy > 0 && !listView.canScrollVertically(-1)) { closeDrawer(); return true }
                    return false
                }
                if (dy < 0) openDrawer() else expandNotifications()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (drawer.visibility == View.VISIBLE) return false
                if (!FocusService.lock()) toast("Çift dokunup kilitlemek için Odak servisini aç")
                return true
            }
        })
        gestures.setIsLongpressEnabled(false)
    }

    /** Tema/yazı tipi değişince arayüzü yeniden kurar. */
    private fun build() {
        Look.load()
        Look.applyWindow(this)
        themeStamp = "${Db.theme}/${Db.font}/${Db.textSize}"
        root.removeAllViews()
        root.setBackgroundColor(Look.bg)
        home = buildHome()
        drawer = buildDrawer().apply { visibility = View.GONE }
        root.addView(home, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(drawer, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        if (themeStamp != "${Db.theme}/${Db.font}/${Db.textSize}") build()
        NotifService.onChange = { runOnUiThread { refreshStatus() } }
        reloadApps()
        refreshHome()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        NotifService.onChange = null
        super.onPause()
    }

    override fun onStop() {
        closeDrawer()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.visibility != View.VISIBLE) return
        if (folder != null) { folder = null; filter(search.text.toString(), false) } else closeDrawer()
    }

    // ------------------------------------------------------------ ana ekran

    private fun buildHome(): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(52), dp(28), dp(32))
            isLongClickable = true
            setOnLongClickListener { openSettings(); true }
        }
        val clock = TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 68f * Look.scale
            setTextColor(Look.fg)
            typeface = Look.thin
            setOnClickListener { openClock() }
        }
        val date = TextClock(this).apply {
            format24Hour = "d MMMM EEEE"; format12Hour = "d MMMM EEEE"
            textSize = 16f * Look.scale
            setTextColor(Look.gray)
            typeface = Look.font
            setOnClickListener { openCalendar() }
        }
        prayerTv = line { openSettings() }
        modeTv = line { modeMenu() }
        usageTv = line { startActivity(Intent(this, UsageActivity::class.java)) }
        notifTv = line { startActivity(Intent(this, NotificationsActivity::class.java)) }
        favBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contentText = label("", 17f, Look.fg).apply { setLineSpacing(0f, 1.3f) }
        contentSrc = label("", 12f, Look.gray).apply { setPadding(0, dp(10), 0, 0) }
        contentCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(20), dp(18), dp(20), dp(18))
            addView(contentText)
            addView(contentSrc)
            setOnClickListener {
                Db.contentShift = Db.contentShift + 1
                showContent()
            }
        }

        col.addView(clock)
        col.addView(date)
        col.addView(prayerTv)
        col.addView(modeTv)
        col.addView(usageTv)
        col.addView(notifTv)
        val favScroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, dp(18), 0, dp(18))
                addView(favBox, LinearLayout.LayoutParams(MATCH, WRAP))
            }, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))
        }
        col.addView(favScroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        col.addView(contentCard, LinearLayout.LayoutParams(MATCH, WRAP))
        return col
    }

    private fun line(onClick: () -> Unit): TextView = label("", 15f, Look.gray).apply {
        setPadding(0, dp(6), 0, 0)
        setOnClickListener { onClick() }
    }

    private fun refreshHome() {
        showContent()
        refreshStatus()
        refreshFavorites()
    }

    private fun refreshStatus() {
        // namaz vakti
        prayerTv.text = if (!Db.hasLocation) "Namaz vakti için konum gir"
        else {
            val n = PrayerTimes.next(Db.lat, Db.lon, Db.offsets)
            "${n.name} ${PrayerTimes.hhmm(n.minuteOfDay)}  ·  ${PrayerTimes.remaining(n.minutesLeft)}"
        }
        // mod
        val a = Policy.current()
        modeTv.text = if (a.mode.id == 0 && !a.manual) "Serbest"
        else "${a.mode.name}  ·  ${Policy.untilText(a.until)}".trimEnd(' ', '·')
        modeTv.setTextColor(if (a.mode.id == 0) Look.dim else Look.gray)
        // kullanım
        if (Usage.granted(this)) {
            val t = Usage.today(this)
            usageTv.visibility = View.VISIBLE
            usageTv.text = "Ekran ${Usage.fmt(t.total)}  ·  ${t.unlocks} kez açıldı"
        } else usageTv.visibility = View.GONE
        // bildirim
        val c = NotifService.count()
        notifTv.visibility = if (c > 0) View.VISIBLE else View.GONE
        notifTv.text = "$c bildirim bekliyor"
    }

    private fun showContent() {
        val (text, src) = Content.split(Content.today())
        contentText.text = text
        contentSrc.text = src
        contentSrc.visibility = if (src.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Favoriler: iki sütunlu, ikonsuz koyu kartlar. Alt satırda durum bilgisi. */
    private fun refreshFavorites() {
        favBox.removeAllViews()
        val source = apps.ifEmpty { Apps.cache }
        if (source.isEmpty()) return
        val cards = ArrayList<View>()
        for (k in Db.favorites) {
            if (k.startsWith("folder:")) {
                val name = k.removePrefix("folder:")
                val items = Db.folders[name] ?: continue
                cards += card(name, "${items.size} uygulama  ›", false, { openDrawer(name) }, { folderMenu(name) })
                continue
            }
            val e = source.firstOrNull { it.key == k } ?: continue
            val d = Policy.decide(this, e.pkg)
            cards += card(e.label, statusLine(e, d), d is Policy.Decision.Block, { open(e) }, { appMenu(e) })
        }
        if (cards.isEmpty()) {
            favBox.addView(label("Yukarı kaydır → uygulamalar\nUygulamaya uzun bas → favorilere ekle", 15f, Look.dim))
            return
        }
        val gap = dp(10)
        var i = 0
        while (i < cards.size) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (j in 0 until 2) {
                val lp = LinearLayout.LayoutParams(0, dp(84), 1f)
                if (j == 0) lp.rightMargin = gap / 2 else lp.leftMargin = gap / 2
                if (i + j < cards.size) row.addView(cards[i + j], lp) else row.addView(View(this), lp)
            }
            favBox.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = gap })
            i += 2
        }
    }

    private fun statusLine(e: AppEntry, d: Policy.Decision): String {
        val c = Db.cfg(e.pkg)
        val used = if (Usage.granted(this)) Usage.todayMs(this, e.pkg) else 0L
        return when {
            d is Policy.Decision.Block -> "engelli"
            c.limit > 0 -> "${used / 60_000} / ${c.limit} dk"
            d is Policy.Decision.Friction -> "bekletmeli" + if (used >= 60_000) " · ${Usage.fmt(used)}" else ""
            used >= 60_000 -> "bugün ${Usage.fmt(used)}"
            else -> ""
        }
    }

    private fun card(title: String, sub: String, dimmed: Boolean, click: () -> Unit, long: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.BOTTOM
            background = cardBg()
            setPadding(dp(16), dp(12), dp(16), dp(14))
            addView(label(title, 17f, if (dimmed) Look.dim else Look.fg).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            if (sub.isNotEmpty()) addView(label(sub, 11.5f, Look.gray).apply {
                maxLines = 1
                setPadding(0, dp(3), 0, 0)
            })
            setOnClickListener { click() }
            setOnLongClickListener { long(); true }
        }

    // ------------------------------------------------------------ çekmece

    private fun buildDrawer(): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(40), dp(24), 0)
            setBackgroundColor(Look.bg)
        }
        search = EditText(this).apply {
            hint = "ara"
            setHintTextColor(Look.dim)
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
                adapter.items.firstOrNull { it is AppEntry }?.let { open(it as AppEntry) }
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
        col.addView(listView, LinearLayout.LayoutParams(MATCH, 0, 1f))
        return col
    }

    private fun rowClick(r: Any) {
        when (r) {
            is AppEntry -> open(r)
            is String -> { folder = r; search.setText(""); filter("", false) }
        }
    }

    private fun reloadApps() {
        val ctx = applicationContext
        Thread {
            val list = Apps.load(ctx)
            runOnUiThread {
                apps = list
                val placed = Auto.apply(list)
                if (placed > 0) {
                    toast("$placed dikkat dağıtıcı uygulama modlara eklendi (Ayarlar › Modlar)")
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
            search.hint = "$f ›"
        } else {
            search.hint = "ara"
            val last = Recent.lastUsed(this)
            val visible = apps.filter { !Db.cfg(it.pkg).hidden }
            if (n.isEmpty()) {
                val recent = visible.filter { !it.work && (last[it.pkg] ?: 0L) > 0L }
                    .sortedByDescending { last[it.pkg] ?: 0L }
                    .distinctBy { it.pkg }
                    .take(6)
                if (recent.isNotEmpty()) {
                    rows.add(Header("Son kullanılanlar"))
                    rows.addAll(recent)
                }
                if (Db.folders.isNotEmpty()) {
                    rows.add(Header("Klasörler"))
                    rows.addAll(Db.folders.keys)
                }
                rows.add(Header("Tümü"))
                rows.addAll(visible)
            } else {
                // önce adı aranan harflerle başlayanlar, sonra en son kullanılanlar
                rows.addAll(visible.filter { it.norm.contains(n) }.sortedWith(
                    compareBy<AppEntry> { if (normalize(it.label).startsWith(n)) 0 else 1 }
                        .thenByDescending { last[it.pkg] ?: 0L }
                ))
            }
        }
        adapter.items = rows
        adapter.notifyDataSetChanged()
        if (typed && n.isNotEmpty() && Db.autoOpen && rows.size == 1) {
            (rows[0] as? AppEntry)?.let { open(it) }
        }
    }

    private fun open(e: AppEntry) {
        Apps.open(this, e)
        handler.postDelayed({ closeDrawer() }, 250)
    }

    private fun openDrawer(inFolder: String? = null) {
        folder = inFolder
        filter("", false)
        home.visibility = View.GONE
        drawer.visibility = View.VISIBLE
        listView.setSelection(0)
        if (inFolder == null) {
            search.requestFocus()
            handler.postDelayed({
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
            }, 120)
        }
    }

    private fun closeDrawer() {
        if (!::drawer.isInitialized) return
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(search.windowToken, 0)
        folder = null
        if (search.text.isNotEmpty()) search.setText("")
        drawer.visibility = View.GONE
        home.visibility = View.VISIBLE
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
                    tv.text = r.text.uppercase(java.util.Locale("tr"))
                    tv.textSize = 11f * Look.scale
                    tv.letterSpacing = 0.15f
                    tv.setTextColor(Look.dim)
                    tv.setPadding(0, if (position == 0) dp(8) else dp(22), 0, dp(6))
                }
                is AppEntry -> {
                    style(tv); tv.text = r.label; tv.setTextColor(colorFor(r))
                }
                is String -> {
                    style(tv); tv.text = "$r ›"; tv.setTextColor(Look.fg)
                }
            }
            return tv
        }

        private fun style(tv: TextView) {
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
        if (fav && Db.favorites.indexOf(e.key) > 0) acts += "Yukarı taşı" to { moveUp(e.key) }
        acts += "Yeniden adlandır" to {
            ask("Yeni isim (boş = orijinal)", c.name) { s -> Db.edit(e.pkg) { it.name = s }; refreshAll() }
        }
        acts += "Klasöre ekle / çıkar" to { folderPick(e) }
        acts += "Günlük limit: ${if (c.limit > 0) "${c.limit} dk" else "yok"}" to { limitPick(e) }
        acts += (if (c.friction) "Bekleme ekranını kaldır" else "Her açılışta bekleme ekranı") to {
            if (c.friction) slowConfirm("${e.label}", "Bekleme ekranı kaldırılsın mı?") {
                Db.edit(e.pkg) { it.friction = false }; refreshAll()
            } else { Db.edit(e.pkg) { it.friction = true }; refreshAll() }
        }
        acts += (if (c.block) "Engeli kaldır" else "Tamamen engelle") to {
            if (c.block) slowConfirm("${e.label}", "Engel kaldırılsın mı?", 30) {
                Db.edit(e.pkg) { it.block = false }; refreshAll()
            } else { Db.edit(e.pkg) { it.block = true }; refreshAll() }
        }
        acts += (if (c.gray) "Gri tonu kapat" else "Bu uygulamada gri ton") to {
            if (!SystemCtl.canGray(this)) toast("Önce Ayarlar › Gri ton iznini ver")
            Db.edit(e.pkg) { it.gray = !c.gray }; FocusService.poke()
        }
        acts += "Bildirim: ${arrayOf("normal", "öncelikli", "her zaman beklet")[c.notif]}" to {
            choose("Bildirimler", listOf(
                "Normal (moda göre)",
                "Öncelikli (hiç bekletme)",
                "Her zaman beklet"
            )) { w -> Db.edit(e.pkg) { it.notif = w } }
        }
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
        acts += "Kaldır" to { safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${e.pkg}"))) }

        choose(e.label, acts.map { it.first }) { acts[it].second() }
    }

    private fun limitPick(e: AppEntry) {
        if (!Usage.granted(this)) toast("Limit için Ayarlar › Kullanım erişimi gerekli")
        val opts = intArrayOf(0, 10, 15, 30, 45, 60, 90, 120)
        val cur = Db.cfg(e.pkg).limit
        choose("Günlük limit", opts.map { if (it == 0) "Yok" else "$it dk" }) { w ->
            val v = opts[w]
            if (cur > 0 && (v == 0 || v > cur)) {
                slowConfirm(e.label, "Limiti gevşetmek istediğine emin misin?") {
                    Db.edit(e.pkg) { it.limit = v }; refreshAll()
                }
            } else { Db.edit(e.pkg) { it.limit = v }; refreshAll() }
        }
    }

    private fun folderPick(e: AppEntry) {
        val names = Db.folders.keys.toList()
        val items = names.map { n -> if (e.key in Db.folders[n]!!) "✓ $n" else n } + "Yeni klasör…"
        choose("Klasör", items) { w ->
            if (w == names.size) {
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
        if (fav && Db.favorites.indexOf(key) > 0) acts += "Yukarı taşı" to { moveUp(key) }
        acts += "Yeniden adlandır" to {
            ask("Klasör adı", name) { n ->
                if (n.isEmpty() || n in Db.folders) return@ask
                val items = Db.folders.remove(name) ?: return@ask
                Db.folders[n] = items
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

    private fun moveUp(key: String) {
        val l = Db.favorites.toMutableList()
        val i = l.indexOf(key)
        if (i <= 0) return
        l.removeAt(i); l.add(i - 1, key)
        Db.favorites = l
        refreshFavorites()
    }

    /** Elle mod seçimi. Serbest'e geçmek ve takvimi bozmak bekletmeli. */
    private fun modeMenu() {
        val modes = Db.modes.toList()
        val items = modes.map { it.name } + "Takvime dön"
        choose("Mod", items) { w ->
            if (w == modes.size) {
                slowConfirm("Takvime dön", "Elle seçilen mod bitecek.", 10) {
                    Db.overrideMode = -1; FocusService.poke(); refreshStatus()
                }
                return@choose
            }
            val m = modes[w]
            val durs = intArrayOf(30, 60, 120, 240)
            choose("${m.name} ne kadar?", durs.map { if (it < 60) "$it dk" else "${it / 60} saat" }) { d ->
                val doIt = {
                    Db.overrideMode = m.id
                    Db.overrideUntil = System.currentTimeMillis() + durs[d] * 60_000L
                    FocusService.poke(); refreshStatus()
                }
                val loosening = m.block.size < Policy.current().mode.block.size || m.id == 0
                if (loosening) slowConfirm(m.name, "Daha serbest bir moda geçiyorsun.") { doIt() } else doIt()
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
        try {
            @Suppress("WrongConstant")
            val sb = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
