package com.humam.sade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Uygulamanın önüne çıkan ekran. İki türü var:
 *  - Bekleme: geri sayım, sonra 2/5/15 dk'lık oturum seçimi. Gün içinde her açılışta +5 sn.
 *  - Engel: sebep ve "Ana ekran" düğmesi; geçiş yok.
 */
class GateActivity : BaseActivity() {

    companion object {
        private const val PKG = "pkg"
        private const val KEY = "key"
        private const val EXPIRED = "expired"
        private const val REASON = "reason"
        /** Ekran en son ne zaman gerçekten açıldı: telefon açılmasına izin vermediyse servis buradan anlar */
        @Volatile var sonAcilis = 0L
        private const val KICK = "kick"

        /** Kısa video yüzünden kapatma bilgisi (bekleme ekranı değil) */
        fun reelsInfo(ctx: Context, pkg: String, work: Boolean): Intent = Intent(ctx, GateActivity::class.java)
            .putExtra(PKG, pkg).putExtra(KICK, true).putExtra("kickWork", work)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        /** Tarayıcıda dikkat dağıtıcı site yüzünden kapatma bilgisi */
        fun webInfo(ctx: Context, browser: String, site: String): Intent = Intent(ctx, GateActivity::class.java)
            .putExtra(PKG, browser).putExtra(KICK, true).putExtra("kickSite", site)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        /** Bekleme ekranının açıklaması: engel ekranının REASON'ı ile aynı anahtar olursa bekleme ekranı engel ekranı gibi açılır */
        private const val F_REASON = "fReason"
        private const val WRAP = android.view.ViewGroup.LayoutParams.WRAP_CONTENT

        val INTENTS = arrayOf("Mesaj / paylaşım", "Dernek / okul işi", "Ders / sohbet", "Boş vakit")

        /** Bu niyetlerde uzun oturum açılır ve süre kategori hakkından düşmez. */
        fun isWorkIntent(i: Int) = i == 1 || i == 2

        private const val WORK_ONLY = "workOnly"

        fun friction(ctx: Context, pkg: String, key: String?, expired: Boolean, workOnly: Boolean = false, reason: String? = null, over: String? = null): Intent =
            Intent(ctx, GateActivity::class.java)
                .putExtra(PKG, pkg).putExtra(KEY, key).putExtra(EXPIRED, expired).putExtra(WORK_ONLY, workOnly)
                .putExtra(F_REASON, reason).putExtra("over", over)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private const val TASKS = "tasks"

        fun block(ctx: Context, pkg: String, reason: String, tasks: Boolean = false): Intent =
            Intent(ctx, GateActivity::class.java)
                .putExtra(PKG, pkg).putExtra(REASON, reason).putExtra(TASKS, tasks)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private lateinit var pkg: String
    private var key: String? = null
    private var left = 0
    private lateinit var countTv: TextView
    private val durationBtns = mutableListOf<TextView>()

    private var choice: Int = -1
    private val intentBtns = mutableListOf<TextView>()
    private var countdownDone = false
    private var bosHint: TextView? = null

    /** Bekleme ekranının üç anı; showStage ile biri görünür */
    private val stages = ArrayList<LinearLayout>()
    private val READY = "Devam etmek\nistiyor musun?"
    /** Süre ve zikir bitti: daire düğmeye döner. Son zikir dokunuşu yanlışlıkla geçirmesin diye bir saniye dokunuş almaz. */
    private var readyAt = 0L
    private var onReady: (() -> Unit)? = null
    private fun checkReady() {
        val pure = Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg)
        if (readyAt > 0L || !countdownDone || !(pure || zikrDone())) return
        readyAt = android.os.SystemClock.uptimeMillis()
        countTv.text = READY; countTv.textSize = 18f * Look.scale; countTv.typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD)
        onReady?.invoke()
    }
    internal fun showStage(i: Int) {
        stages.forEachIndexed { k, v -> v.visibility = if (k == i) android.view.View.VISIBLE else android.view.View.GONE }
        stages.getOrNull(i)?.apply { alpha = 0f; animate().alpha(1f).setDuration(220).start() }
    }

    private var zikr = 0
    private var zikrTv: TextView? = null

    private fun zikrDone() = !Db.featZikr || zikr >= Db.zikrCount

    private var workInfo: TextView? = null
    private var workOnly = false
    /** Hak doldu / plan engeli: ek süre anahtarı */
    private var over: String? = null

    /** İşi sosyal medya olan, uyku saatinde: gecelik süreden kalan */
    private val medyaGece by lazy { Policy.current().mode.let { Medya.night(pkg, it) || Gece.oyalayan(pkg, it) } }
    private fun workLeftMin(): Int = (Db.workCap - (Stats.workUsedTotal(this) / 60_000).toInt()).coerceAtLeast(0).let { if (medyaGece) minOf(it, Gece.medyaKalan()) else it }

    private fun updateButtons() {
        val nightMsg = Kapi.nightMsg(pkg)
        val nightPure = nightMsg && Kapi.isPureMsg(pkg)
        val nightFree = nightPure && Kapi.pureFree(pkg)
        // gece mesajlaşma (WhatsApp gibi): niyet ve zikir sorulmaz. Yumuşak/Dengeli: uyarı (Dengeli 10 sn), sonra süresiz gir; Kararlı: "kısaca, 5 dk"
        val ready = countdownDone && (nightPure || (((!Db.featIntent && over == null) || choice >= 0) && zikrDone() && (!workOnly || isWorkIntent(choice))))
        val work = !nightMsg && isWorkIntent(choice) && Db.workCap > 0
        val mins = if (nightMsg) Kapi.nightMsgMins(pkg)       // gece mesajlaşma: kısa
            else if (Oturum.unknownBrowser(this, pkg)) intArrayOf(1, 3, 5)   // sitesi okunamayan tarayıcı: en çok 5 dk
            else if (work) intArrayOf(30, 60, 120) else if (over != null) intArrayOf(5, 10, 15) else intArrayOf(2, 5, 15)
        val workLeft = if (work) workLeftMin() else 0
        durationBtns.forEachIndexed { i, b ->
            val m = mins[i]
            b.tag = m
            b.text = if (nightFree) "Gir" else if (nightPure) "Kısaca yaz · $m dk" else if (m >= 60) "${m / 60} sa" else "$m dk"
            if (nightPure) b.visibility = if (i == 1) android.view.View.VISIBLE else android.view.View.GONE
            val ok = ready && (!work || m <= workLeft || (i == 0 && workLeft > 0))
            b.isEnabled = ok
            b.setTextColor(if (ok) Look.fg else Look.dimYazi)
        }
        workInfo?.let { w ->
            w.visibility = if (work) android.view.View.VISIBLE else android.view.View.GONE
            w.text = if (workLeft > 0) "İş/ders oturumu: süre günlük ${Auto.kindName(Auto.kindOf(pkg)).lowercase(java.util.Locale("tr"))} hakkından düşmez. Bugün kalan iş/ders hakkı: ${Usage.fmt(workLeft * 60_000L)}."
            else "Bugünkü iş/ders hakkın doldu (${Db.workCap} dk)."
        }
        intentBtns.forEachIndexed { i, b ->
            b.setTextColor(if (i == choice) Look.bg else Look.fg)
            b.background = if (i == choice) android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(20).toFloat(); setColor(Look.fg)
            } else cardBg(20)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (left <= 0) {
                countdownDone = true
                countTv.text = "Zikrini\ntamamla"
                countTv.textSize = 19f * Look.scale
                checkReady()
                updateButtons()
                return
            }
            countTv.text = left.toString()
            left--
            handler.postDelayed(this, 1000)
        }
    }

    private fun whyLink() = label("Neden?  ›", 15f, Look.gray).apply {
        setPadding(0, dp(18), 0, dp(8))
        setOnClickListener { showWhy(pkg) }
    }

    /**
     * "Yerine şunu yap": kart tekrarı, kitaba devam, bir sayfa Kur'an. Seçmek vazgeçmek sayılır.
     * Ayarlar › Okuma ve öğrenme › Bekleme ekranında öneriler ile kapatılır.
     */
    private fun insteadRow(): android.view.View? {
        if (!Db.flag("gateBridge", true)) return null
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        Kart.init(this)
        val due = Kart.dueCount()
        if (due > 0) opts += "Kart tekrarı · $due" to { startActivity(Intent(this, KartActivity::class.java).putExtra(KartActivity.EXTRA_REVIEW, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        val books = runCatching { org.json.JSONArray(Db.flagStr("readerBooks").ifEmpty { "[]" }) }.getOrNull()
        val last = books?.let { b -> (0 until b.length()).map { b.getJSONObject(it) }.maxByOrNull { it.optLong("at") } }
        if (last != null) opts += "Kitaba devam" to {
            if (last.optString("t") == "epub") startActivity(Intent(this, EpubActivity::class.java).putExtra(EpubActivity.EXTRA_FILE, last.optString("u")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_OKU).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (Db.featYol && Yol.on("kuran")) opts += "1 sayfa Kur'an" to {
            startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_KURAN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (opts.isEmpty()) return null
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        opts.forEachIndexed { i, (t, go) -> row.addView(label(t, 13f, Look.accent).apply {
            gravity = android.view.Gravity.CENTER; maxLines = 2; setPadding(dp(6), 0, dp(6), 0)
            background = KartPage.round(this@GateActivity, 16, 0, Look.accent)
            setOnClickListener {
                buzz()
                if (!cancelled) { Db.logInc("cancel"); Etki.cancel(pkg); cancelled = true }
                Db.logInc("yerine")
                go(); finish()
            }
        }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { if (i > 0) marginStart = dp(8) }) }
        return row
    }

    /** Bekleme ekranının ilk sayfası: testler sığdığını buradan ölçer */
    internal var mainPage: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sonAcilis = android.os.SystemClock.elapsedRealtime(); FocusService.kapiGeldi()
        Veli.kapat()
        val p = intent.getStringExtra(PKG)
        if (p == null) { finish(); return }
        pkg = p
        key = intent.getStringExtra(KEY)
        val name = Apps.labelOf(this, pkg)
        val reason = intent.getStringExtra(REASON)
        if (intent.getBooleanExtra(KICK, false)) { kickInfo(name, intent.getBooleanExtra("kickWork", false), intent.getStringExtra("kickSite")); return }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(64), dp(32), dp(32))
        }
        setContentView(android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) })
        catAsk(col)

        if (reason != null) {
            col.addView(label(name, 34f).apply { typeface = Look.thin })
            col.addView(label(reason, 18f, Look.gray).apply { setPadding(0, dp(16), 0, dp(4)) })
            // kaçıncı deneme (her giriş sayılır)
            val tries = Db.incBlockTry(pkg)
            if (tries > 1) col.addView(label("Bugün bu uygulamayı $tries. kez denedin.", 14f, Look.amber).apply { setPadding(0, dp(6), 0, 0) })
            // sebebe göre bir kardeş nasihati: sakin, renkli bir kartta
            col.addView(label(Nasihat.pick(this, pkg, reason, intent.getBooleanExtra(TASKS, false), wait = false), 21f, Look.fg).apply {
                setLineSpacing(0f, 1.3f); setPadding(dp(20), dp(22), dp(20), dp(22))
                background = tintBg(Look.SWATCH[if (reason.contains("Uyku") || reason.contains("uyku")) 7 else 0].second, 20, force = true)
            }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(18); bottomMargin = dp(18) })
            earnOptions(col, reason, intent.getBooleanExtra(TASKS, false))
            veliOptions(col, reason)
            if (Oturum.unknownBrowser(this, pkg)) tarayicilar(col)
            if (intent.getBooleanExtra(TASKS, false)) {
                kilitliIsler(col, reason)
                col.addView(label("Görevlere git  ›", 22f).apply {
                    setPadding(0, dp(12), 0, dp(12))
                    setOnClickListener {
                        startActivity(Intent(this@GateActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TASKS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    }
                })
            }
            col.addView(label("Ana ekran", 22f).apply {
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { leave() }
            })
            col.addView(whyLink())
            return
        }

        val expired = intent.getBooleanExtra(EXPIRED, false)
        workOnly = intent.getBooleanExtra(WORK_ONLY, false)
        over = intent.getStringExtra("over")
        if (!intent.getBooleanExtra("full", false) && Oturum.unknownBrowser(this, pkg)) { tarayiciGate(name); return }
        // uyku saatinde medyacı ve tarayıcı: zikir ve nefes yok, kısa süre var
        if (medyaGece || Gece.tarayici(pkg) || Gece.sureli(pkg) > 0) { geceGate(name); return }
        // gerekli ama dikkat dağıtıcı: geri sayım yok, tek dokunuşla niyet (akıllı oturum)
        // gece WhatsApp (Yumuşak/Dengeli): yalnız uyarı; niyet, zikir, süre yok
        if (over == null && Kapi.nightMsg(pkg) && Kapi.pureFree(pkg)) { nightWarn(name); return }
        if (over == null && !intent.getBooleanExtra("full", false) && Oturum.niyetNow(pkg) && !(Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg))) { lightGate(name); return }
        val count = Db.openCount(pkg)
        val usedToday = if (Usage.granted(this)) Usage.todayMs(this, pkg) else -1L
        val kind = Auto.kindOf(pkg)
        val base = if (kind != Auto.NONE) Db.catWait(kind) else Db.waitSeconds
        left = (base + count * Etki.step(pkg)).coerceAtMost(120)
        if (Plansiz.aktif) left = Plansiz.SN
        // ek süre: her seferinde daha uzun bekleme (30, 60, 90 … sn)
        over?.let { left = (30 + Smart.extCount(it) * 30).coerceAtMost(180) }
        if (Kapi.nightMsg(pkg)) left = Kapi.nightMsgWait(pkg)

        // Her şey tek sayfaya sığar: sabit bölümler sıkı, kalan yükseklik halkaya gider (halka ekrana göre büyür/küçülür).
        // Kısa ekranda (tight) boşluklar ve yazılar bir kademe daha küçüktür.
        val tight = resources.displayMetrics.let { it.heightPixels / it.density } / resources.configuration.fontScale.coerceAtLeast(1f) < 720
        fun page(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(if (tight) 10 else 22), dp(24), dp(36))
        }
        val main = page(); mainPage = main
        Oturum.naOpen(pkg)
        if (Oturum.suggestNeeded(pkg)) main.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); background = cardBg(16)
            addView(label("Bunu sık iş için açıyorsun. Gerekli işaretleyeyim mi? O zaman beklemeden açılır: \"İşim var\" ya da \"Bir bakıp çıkacağım\".", 14f, Look.fg).apply { setLineSpacing(0f, 1.2f) })
            val row = LinearLayout(this@GateActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
            row.addView(label("Evet, gerekli", 15f, Look.accent).apply { setPadding(0, dp(6), dp(24), dp(6)); setOnClickListener { buzz(); Oturum.markNeeded(pkg); FocusService.poke(); reopen() } })
            val me = this
            row.addView(label("Hayır", 15f, Look.gray).apply { setPadding(0, dp(6), dp(12), dp(6)); setOnClickListener { buzz(); Oturum.declineNeeded(pkg); me.visibility = android.view.View.GONE } })
            addView(row)
        }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(14) })
        // üç an: 1) dur (nefes, zikir, söz, yerine) 2) niyet 3) süre. Aynı anda yalnız biri görünür; "Vazgeç" hep altta.
        fun stageBox(top: Boolean) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = if (top) android.view.Gravity.CENTER_HORIZONTAL else android.view.Gravity.CENTER
            visibility = if (stages.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
            stages += this
        }
        val dur = stageBox(true); val niyet = stageBox(false); val sure = stageBox(false)

        main.addView(label(if (expired) "Süre doldu." else name, if (tight) 25f else 30f).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER })
        val info = buildString {
            append(if (count == 0) "Bugün ilk kez" else "Bugün $count. kez")
            if (usedToday >= 0) append("  ·  toplam ${Usage.fmt(usedToday)}")
            append("  ·  neden?")
        }
        main.addView(label(info, 13f, Look.gray).apply { gravity = android.view.Gravity.CENTER; setPadding(dp(12), dp(4), dp(12), dp(4)); setOnClickListener { buzz(); showWhy(pkg) } })
        resumeEnd().let { e -> if (e > 0) main.addView(label("Önceki oturumundan ${((e - System.currentTimeMillis()) / 60_000 + 1)} dk kaldı; çıkıp girmek süreyi yenilemez.", 13f, Look.gray).apply { gravity = android.view.Gravity.CENTER }) }
        planLine()?.let { main.addView(it.apply { gravity = android.view.Gravity.CENTER }) }
        if (Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg))
            main.addView(label(Kapi.nightGateText(pkg), 15f, Look.accent).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(10), 0, 0); setLineSpacing(0f, 1.15f) })
        (over ?: if (workOnly) "" else null)?.let {
            val t = if (workOnly) (intent.getStringExtra(F_REASON) ?: "Bugünkü ${Auto.kindName(Auto.kindOf(pkg)).lowercase(java.util.Locale("tr"))} hakkın doldu.") + " Yalnızca iş ya da ders için."
                else (intent.getStringExtra(F_REASON) ?: "") + (if (kind == Auto.GAME) "" else " Gerekiyorsa bekleyip niyetini seç.")
            main.addView(label(t.trim(), 14f, Look.accent).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.15f) })
            if (workOnly) kilitliIsler(main, intent.getStringExtra(F_REASON))
        }

        // zikir: halkaya dokunarak (ayrı kart yok); adı ve ilerlemesi halkanın üstünde
        val zikrOn = Db.featZikr && !(Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg))
        if (zikrOn) {
            zikrName = label(nice(DuaAr.soyle(zText)), if (tight) 17f else 19f, Look.fg).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(if (tight) 6 else 14), 0, 0) }
            zikrCountTv = label("", 14f, Look.areaColor("dua")).apply { gravity = android.view.Gravity.CENTER }
            zikrDots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER; setPadding(0, dp(6), 0, 0) }
            dur.addView(zikrName); dur.addView(zikrDots); dur.addView(zikrCountTv)
        }

        countTv = label("", if (tight) 46f else 56f).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER }
        // nefes halkası: 4 sn al, 4 sn ver
        val ring = object : android.view.View(this) {
            val tone = Look.areaColor("ibadet").takeIf { Look.pastel } ?: Look.accent
            val rp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(3).toFloat(); color = tone }
            val fp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL; color = tone }
            val gp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(1).toFloat(); color = tone; alpha = 50 }
            var f = 0f; var btn = false
            override fun onDraw(c: android.graphics.Canvas) {
                val max = minOf(minOf(width, height) / 2f - dp(4), dp(124).toFloat())
                // en küçük hâlinde de içindeki yazıyı sarar
                val lo = (dp(66) / max).coerceIn(0.55f, 0.86f)
                val r = max * (lo + (1 - lo) * f)
                c.drawCircle(width / 2f, height / 2f, max, gp)
                fp.alpha = if (btn) 70 else (18 + 40 * f).toInt()
                c.drawCircle(width / 2f, height / 2f, r, fp)
                rp.alpha = (110 + 120 * f).toInt()
                c.drawCircle(width / 2f, height / 2f, r, rp)
            }
        }
        val breathTv = label("nefes al", 15f, Look.gray).apply { gravity = android.view.Gravity.CENTER; letterSpacing = 0.08f }
        zikrHint = label(if (zikrOn) "dokun · zikir" else "", 12f, Look.dim).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(4), 0, 0) }
        val breath = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4000; repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener { ring.f = it.animatedValue as Float; ring.invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationRepeat(a: android.animation.Animator) { breathTv.text = if (breathTv.text == "nefes al") "nefes ver" else "nefes al" }
            })
            start()
        }
        // nefes biter; daire büyüyüp "Devam etmek istiyor musun?" düğmesi olur
        onReady = {
            breath.cancel(); breathTv.visibility = android.view.View.GONE
            zikrHint?.apply { text = "dokun"; setTextColor(Look.fg) }
            ring.btn = true
            android.animation.ValueAnimator.ofFloat(ring.f, 0.8f).apply { duration = 350; addUpdateListener { ring.f = it.animatedValue as Float; ring.invalidate() }; start() }
        }
        val frame = android.widget.FrameLayout(this).apply {
            setOnClickListener {
                if (zikrOn && zikr < Db.zikrCount) {
                    zikr++
                    Yol.gateZikr(this@GateActivity, zText)
                    buzz(); paintZikr()
                    updateButtons(); checkReady()
                } else if (readyAt > 0L && android.os.SystemClock.uptimeMillis() - readyAt > 1000) {
                    buzz(); showStage(if (intentBtns.isEmpty() || Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg)) 2 else 1)
                }
            }
        }
        frame.minimumHeight = dp(if (tight) 108 else 150)
        frame.addView(ring, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER }
        inner.addView(countTv); inner.addView(breathTv); inner.addView(zikrHint)
        frame.addView(inner, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP, android.view.Gravity.CENTER))
        dur.addView(frame, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(6); bottomMargin = dp(6) })
        if (zikrOn) paintZikr()

        // söz: bazen durup düşündüren soru, bazen ayet, hadis, nasihat, kendi sözün ya da gidişatın. Kırpılmaz; uzun gelirse kısa bir başkası seçilir. Dokununca başka bir tane
        val limit = if (tight) 90 else 140
        fun aday(i: Int): String = when (i % 4) { 0 -> Texts.question(this, pkg); 3 -> Stats.gateLine(this, pkg) ?: Nasihat.pick(this, pkg, null, false, wait = true, soru = false); else -> Nasihat.pick(this, pkg, null, false, wait = true, soru = false) }
        fun sec(i: Int): String { var s = aday(i); var n = 0; while (s.length > limit && n++ < 14) aday(i).let { if (it.length < s.length) s = it }; return if (s.length > limit) Texts.question(this, pkg).let { q -> if (q.length < s.length) q else s } else s }
        var sozNo = count % 3; val soru = sec(sozNo)
        dur.addView(label(soru, if (tight) 15f else if (soru.length > 95) 15.5f else 17f, Look.fg).apply {
            setOnClickListener { buzz(); text = sec(++sozNo).also { textSize = (if (tight) 15f else if (it.length > 95) 15.5f else 17f) * Look.scale } }
            gravity = android.view.Gravity.CENTER; setLineSpacing(0f, 1.12f); setPadding(dp(4), dp(2), dp(4), dp(if (tight) 8 else 14))

            typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.ITALIC)
        })
        insteadRow()?.let { v ->
            dur.addView(label("Yerine", 12f, Look.gray).apply { gravity = android.view.Gravity.CENTER; setPadding(0, 0, 0, dp(4)) })
            dur.addView(v, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(if (tight) 8 else 14) })
        }

        // oyun oyun için açılır: "mesaj mı, iş mi, ders mi" diye sorulmaz, doğrudan süre. Hak dolduysa tek yol 33 zikir.
        val oyun = kind == Auto.GAME && !workOnly
        if (Db.featIntent && oyun && over == null) choice = 3
        if (if (oyun) over != null else Db.featIntent || workOnly || over != null) {
            val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            for (r in 0 until 2) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (c in 0 until 2) {
                    val idx = r * 2 + c; if (oyun && idx != 3) continue
                    // odak saatinde ya da hak doluyken boş vakit bedelsiz değil: önce 33 zikir (günde en çok 3)
                    val paid = idx == 3 && over != null
                    val earnLeft = 3 - Db.logDay(Db.today()).optInt("earn")
                    val b = label(if (paid) (if (earnLeft > 0) (if (oyun) "Önce 33 zikir, sonra oyun" else "Boş vakit · önce 33 zikir") else if (oyun) "Oyun bugünlük bitti" else "Boş vakit · bugünlük bitti") else if (idx == 1 && Medya.on) "İş · içerik" else INTENTS[idx], if (paid) 13f else 16f).apply {
                        gravity = android.view.Gravity.CENTER
                        setPadding(dp(6), 0, dp(6), 0)
                        if (workOnly && !isWorkIntent(idx)) alpha = 0.4f
                        if (paid && earnLeft <= 0) { isEnabled = false; alpha = 0.4f }
                        setOnClickListener {
                            buzz()
                            if (paid) { if (countdownDone) earnByZikir(passOnly = true) else toast("Önce geri sayım bitsin"); return@setOnClickListener }
                            // hak/plan yalnız iş ve derse izin veriyorsa diğer niyetlerde süre sayfasına geçilmez
                            if (workOnly && !isWorkIntent(idx)) { toast("Şu an yalnız iş ya da ders için açılır"); return@setOnClickListener }
                            choice = idx
                            bosHint?.visibility = if (idx == 3) android.view.View.VISIBLE else android.view.View.GONE
                            updateButtons(); showStage(2)
                        }
                    }
                    intentBtns += b
                    row.addView(b, LinearLayout.LayoutParams(0, dp(if (tight) 54 else 64), 1f).apply {
                        setMargins(if (c == 0) 0 else dp(4), dp(4), if (c == 0) dp(4) else 0, dp(4))
                    })
                }
                grid.addView(row)
            }
            niyet.addView(label(if (oyun) "Biraz daha mı?" else "Ne için açıyorsun?", 24f).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER; setPadding(0, 0, 0, dp(18)) })
            niyet.addView(grid, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP))
            if (Db.featYol && Yol.flag("gateBenna", true)) {
                bosHint = label("Önce bir sayfa Kur'an ya da biraz zikir?  ›", 14f, Look.accent).apply {
                    gravity = android.view.Gravity.CENTER; setPadding(0, dp(8), 0, 0)
                    visibility = android.view.View.GONE
                    setOnClickListener {
                        if (!cancelled) { Db.logInc("cancel"); Etki.cancel(pkg); cancelled = true }
                        startActivity(Intent(this@GateActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    }
                }
                sure.addView(bosHint)
            }
        }

        sure.addView(label(if (oyun) "Ne kadar oynayacaksın?" else "Ne kadar?", 24f).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER; setPadding(0, 0, 0, dp(18)) }, 0)
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (min in intArrayOf(2, 5, 15)) {
            val b = label("$min dk", 20f, Look.dim).apply {
                isEnabled = false; tag = min; gravity = android.view.Gravity.CENTER
                setPadding(dp(4), dp(if (tight) 13 else 17), dp(4), dp(if (tight) 13 else 17))
                background = KartPage.round(this@GateActivity, 18, Look.card, Look.cardStroke)
            }
            b.setOnClickListener { v ->
                val m = v.tag as Int
                if (Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg) && !Kapi.pureFree(pkg)) Kapi.addNight(m)
                val work = !Kapi.nightMsg(pkg) && isWorkIntent(choice) && Db.workCap > 0
                proceed(if (work) minOf(m, workLeftMin()) else m, work)
            }
            durationBtns.add(b)
            row.addView(b, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(8) })
        }
        sure.addView(row, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP))
        workInfo = label("", 12f, Look.gray).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(2), 0, 0); visibility = android.view.View.GONE }
        sure.addView(workInfo)
        // ana ekranı başka olana, süre seçerken: sakin bir hatırlatma (haftalık öneri kapatılınca bu da çıkmaz)
        val satir = Koruma.satirSirasi(this)
        if (!satir && !Db.flag("evSatirYok") && Koruma.oner && !Db.pinOn && Db.flag("setupDone") && !Perms.isDefaultHome(this)) sure.addView(label(arrayOf("Renkli simgeler çağırır, sade ekran çağırmaz. Ana ekran yap  ›", "Telefona daha az bakmanın kolay yolu: sade ana ekran. Dene  ›", "Sade ana ekranı dene. Eski ekranına istediğin an dönersin  ›")[Math.floorMod(count, 3)], 14f, Look.accent).apply {
            gravity = android.view.Gravity.CENTER; setLineSpacing(0f, 1.2f); setPadding(dp(10), dp(20), dp(10), dp(8)); setOnClickListener { buzz(); Koruma.ac(this@GateActivity, "ev"); finish() } })
        for (b in stages) main.addView(b, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        // gece, mesajlaşma süresi dolduysa: beklemeden günlük acil hakkıyla 5 dk
        if (Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg) && !Kapi.pureOpen(pkg)) {
            val acilLeft = 2 - Db.logDay(Db.today()).optInt("acil")
            if (acilLeft > 0) main.addView(label("Acil · beklemeden 5 dk (bugün $acilLeft hak)  ›", 15f, Look.gray).apply {
                gravity = android.view.Gravity.CENTER; setPadding(0, dp(10), 0, 0)
                setOnClickListener { Db.logInc("acil"); Kapi.addNight(5); grantAndOpen(5) }
            })
        }
        // en belirgin düğme vazgeçmek; devam etmek için süre (ve zikir) bitince daireye dokunulur
        main.addView(label(if (Kapi.nightMsg(pkg) && Kapi.isPureMsg(pkg)) "Sabaha bırakıyorum" else "Vazgeç", 19f, Look.bg).apply {
            gravity = android.view.Gravity.CENTER; background = KartPage.round(this@GateActivity, 18, Look.accent)
            setOnClickListener { leave() }
        }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(if (tight) 48 else 58)).apply { topMargin = dp(if (tight) 8 else 12) })
        if (satir) main.addView(Koruma.evSatiri(this), LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP))
        setContentView(android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(main) })
        updateButtons()
        handler.post(tick)
    }

    /**
     * Akıllı oturum girişi: gerekli işaretlenen uygulama. Geri sayım yok; niyet tek dokunuş.
     * İş/ders: T dk (iş/ders hakkından düşer) · Kısa bakış: 5 dk · Boş vakit: olağan bekleme ekranı.
     * T dolunca oturumun içinde "hâlâ işin için mi?" diye sorulur.
     */
    /** Gece mesajlaşma (Yumuşak/Dengeli): tek uyarı cümlesi; Dengeli'de 10 sn sonra "Gir". Süre ve sayaç yok. */
    private fun nightWarn(name: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
            setPadding(dp(32), dp(48), dp(32), dp(40)); rootBg(opaque = true)
        }
        box.addView(label(name, 34f).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER })
        box.addView(label(Kapi.nightGateText(pkg), 19f, Look.accent).apply {
            gravity = android.view.Gravity.CENTER; setPadding(0, dp(18), 0, dp(36)); setLineSpacing(0f, 1.2f)
        })
        var wait = Kapi.nightMsgWait(pkg)
        val go = label(if (wait > 0) "Gir · $wait" else "Gir", 24f, if (wait > 0) Look.dim else Look.fg).apply {
            gravity = android.view.Gravity.CENTER; setPadding(dp(24), dp(16), dp(24), dp(16))
            background = cardBg(22)
            setOnClickListener {
                if (wait > 0) return@setOnClickListener
                buzz()
                // süresiz: önceki oturumun kalanı, süre yazısı ve sayaç yok
                val now = System.currentTimeMillis()
                Db.closeWorkSession(pkg, now)
                Db.setSession(pkg, now, now + Kapi.FREE_SESSION * 60_000L)
                Db.setWork(pkg, false)
                Db.incOpen(pkg); Db.logInc("open"); Db.logInc("nightOpen")
                Apps.start(this@GateActivity, key, pkg); finish()
            }
        }
        box.addView(go, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP))
        if (wait > 0) {
            val h = android.os.Handler(mainLooper)
            val tick = object : Runnable {
                override fun run() {
                    wait--
                    if (wait > 0) { go.text = "Gir · $wait"; h.postDelayed(this, 1000) }
                    else { go.text = "Gir"; go.setTextColor(Look.fg) }
                }
            }
            h.postDelayed(tick, 1000)
        }
        box.addView(label("Sabaha bırakıyorum", 20f).apply {
            gravity = android.view.Gravity.CENTER; setPadding(dp(24), dp(22), dp(24), dp(8))
            setOnClickListener { leave() }
        })
        setContentView(android.widget.ScrollView(this).apply { isFillViewport = true; addView(box) })
    }

    /** Takip edilebilen tarayıcılardan biriyle aç; hiç yoksa yükle */
    private fun tarayicilar(col: LinearLayout) {
        val y = Tarayici.yuklu()
        col.addView(label(if (y.isEmpty()) "Takip edebildiğim bir tarayıcı yüklü değil." else "Şunlardan biriyle aç", 15f, Look.gray).apply { setPadding(0, dp(14), 0, dp(8)) })
        y.forEach { e -> col.addView(label(e.sysLabel, 19f).apply {
            setPadding(dp(18), dp(15), dp(18), dp(15)); background = cardBg(18)
            setOnClickListener { buzz(); Tarayici.sec(e.pkg); Apps.start(this@GateActivity, null, e.pkg); finish() }
        }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(10) }) }
        if (y.isEmpty()) col.addView(label("Tarayıcı yükle  ›", 18f, Look.accent).apply { setPadding(0, dp(4), 0, dp(10)); setOnClickListener { buzz(); Tarayici.yukle(this@GateActivity) } })
    }

    /** Tanınmayan tarayıcı: hangi sitede olunduğu görülemez */
    private fun tarayiciGate(name: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(32), dp(48), dp(32), dp(40)); rootBg(opaque = true)
        }
        box.addView(label(name, 34f).apply { typeface = Look.thin })
        box.addView(label("Bu tarayıcıda hangi sitede olduğunu göremiyorum. Takip edebildiğim biriyle beklemeden açabilirsin.", 17f, Look.gray).apply { setPadding(0, dp(10), 0, 0); setLineSpacing(0f, 1.25f) })
        tarayicilar(box)
        box.addView(label("Yine de burada aç · en çok 5 dk  ›", 15f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(8)); setOnClickListener { buzz(); startActivity(friction(this@GateActivity, pkg, key, false).putExtra("full", true)); finish() }
        })
        box.addView(label("Vazgeç", 20f).apply { setPadding(0, dp(12), dp(24), dp(8)); setOnClickListener { Db.logInc("cancel"); Etki.cancel(pkg); leave() } })
        setContentView(android.widget.ScrollView(this).apply { isFillViewport = true; addView(box) })
    }

    /** Uyku saatinde kısa kapı: koruyan şey bekletmek değil, gecelik süre */
    private fun geceGate(name: String) {
        Db.setFlag("lt_$pkg", false)
        val is_ = medyaGece
        val kalan = if (is_) workLeftMin() else if (Gece.tarToplam == 0) Gece.tarAdim else (Gece.tarToplam - Gece.tarKullanilan(this)).coerceAtLeast(0)
        val g = if (is_) 0 else Gece.sureli(pkg); val gecen = if (g > 0) Gece.gecen(this, g) else 0; val kp = if (g > 0) Gece.kapi(g, gecen) else null
        val acil = g == 0 && !is_ && kalan <= 0
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(32), dp(48), dp(32), dp(40)); rootBg(opaque = true)
        }
        box.addView(label(name, 34f).apply { typeface = Look.thin })
        box.addView(label("Uyku saatin.", 17f, Look.gray).apply { setPadding(0, dp(10), 0, dp(4)) })
        box.addView(label(when {
            kp != null && kp.doldu -> "Bu gece ${Gece.grupAdi(g)} $gecen dk oldu. Yarına kalsa olur mu? Gerekiyorsa bekle, 5 dk açılır."
            kp != null -> (if (gecen > 0) "Bu gece ${Gece.grupAdi(g)} $gecen dk oldu. " else "") + "${(Gece.rahat - gecen)} dk daha rahat girersin; sonra her giriş bekletir."
            is_ && !Medya.gerekli(pkg) -> "Yalnız iş ya da ders için: bu gece $kalan dk kaldı. Dolunca sabaha kadar kapalı."
            is_ -> "İş için bu gece $kalan dk kaldı. Reels bunun en çok ${minOf(Medya.leftMin(), kalan)} dakikası."
            acil -> "Bu gece tarayıcıda ${Gece.tarKullanilan(this)} dk geçirdin; gecelik süren doldu. Gerçekten acilse kısaca bak."
            Gece.tarToplam == 0 -> "Kısaca bak, sonra bırak. Sosyal medya ve video siteleri kapalı."
            else -> "Bu gece $kalan dk kaldı. Sosyal medya ve video siteleri kapalı."
        }, 17f).apply { setLineSpacing(0f, 1.25f); setPadding(0, 0, 0, dp(6)) })
        box.addView(label(Gece.soz(), 14.5f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, 0, 0, dp(20)) })
        val sure = kp?.sureler ?: if (is_) listOf(5, kalan).filter { it <= kalan }.distinct().ifEmpty { listOf(kalan) } else if (acil) listOf(5) else listOf(minOf(Gece.tarAdim, kalan))
        var sn = kp?.bekle ?: if (acil) 60 else Gece.bekle
        val dug = ArrayList<Pair<TextView, String>>()
        sure.filter { it > 0 }.forEach { m ->
            val yazi = (if (is_) "İş" else if (acil) "Acil" else "Aç") + " · $m dk"
            val b = label(yazi, 19f).apply {
                setPadding(dp(18), dp(16), dp(18), dp(16)); background = cardBg(18)
                setOnClickListener { if (sn > 0) return@setOnClickListener; buzz(); if (is_) choice = 1; Gece.gir(pkg)
                    if (kp == null) { proceed(m, work = is_); return@setOnClickListener }
                    if (kp.doldu) Gece.ustGir(g)
                    Oturum.start(pkg, m, work = true, link = false, resume = false); Db.logInc("i1"); toast("$m dk"); Apps.start(this@GateActivity, key, pkg); finish() }
            }
            dug += b to yazi
            box.addView(b, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(10) })
        }
        fun yaz() = dug.forEach { (b, t) -> b.text = if (sn > 0) "$t  ·  $sn" else t; b.setTextColor(if (sn > 0) Look.dimYazi else Look.fg) }
        yaz()
        if (sn > 0) handler.postDelayed(object : Runnable { override fun run() { sn--; yaz(); if (sn > 0) handler.postDelayed(this, 1000) } }, 1000)
        box.addView(label("Vazgeç", 20f).apply { setPadding(0, dp(12), dp(24), dp(8)); setOnClickListener { Db.logInc("cancel"); Etki.cancel(pkg); leave() } })
        setContentView(android.widget.ScrollView(this).apply { isFillViewport = true; addView(box) })
    }

    private fun frictionReason(): String? = intent.getStringExtra(F_REASON)

    /** Plan yoksa neden beklediğini söyler, dokununca kurar */
    private fun planLine(): TextView? = if (!Plansiz.aktif) null else label(Plansiz.NEDEN + " · plan kur  ›", 14f, Look.accent).apply {
        setPadding(0, dp(8), 0, dp(2))
        setOnClickListener { buzz(); startActivity(Intent(this@GateActivity, SmartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
    }

    /**
     * Niyet ekranı (gerekli uygulamalar ve yapay zekâ): sayaç, zikir, bekleme yok.
     * "İşim var" süre seçer (haktan düşmez, bitince sorar); "Bakıp çıkacağım" 5 dk, bitince karar kişide (kart).
     * Dikkat dağıtıcı gerekliler (YouTube gibi) için iş/ders hakkı ve "Boş vakit" seçeneği geçerli.
     */
    private fun lightGate(name: String) {
        val distract = Oturum.risky(pkg); val medya = Medya.gerekli(pkg)
        val asil = if (distract) Policy.asil(this, pkg) else null
        val asilOver = (asil as? Policy.Decision.Friction)?.over; val hakBitti = asilOver != null && !asilOver.startsWith("mode:")
        val t = Oturum.tFor(pkg)
        val workLeft = if (!distract) Int.MAX_VALUE else if (Db.workCap > 0) workLeftMin() else 0
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(32), dp(48), dp(32), dp(40)); rootBg(opaque = true)
        }
        box.addView(label(name, 34f).apply { typeface = Look.thin })
        box.addView(label("Ne için açıyorsun?", 17f, Look.gray).apply { setPadding(0, dp(10), 0, dp(22)) })
        fun card(on: Boolean) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(14))
            background = cardBg(18); alpha = if (on) 1f else 0.45f
        }
        val lp = { LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(10) } }
        // kalan süre kuralı yalnız dikkat dağıtıcı gereklilerde (YouTube gibi); iş araçlarında her açılış temiz
        val rw = if (distract) Oturum.resumeLeft(pkg, true) else null
        val rs = if (distract) Oturum.resumeLeft(pkg, false) else null

        // İşim var: süre seçerek
        val wc = card(workLeft > 0)
        wc.addView(label(if (medya) "İş · içerik" else "İşim var · gerçekten lazım", 19f))
        wc.addView(label(when {
            workLeft <= 0 -> "Bugünkü iş/ders hakkın doldu"
            rw != null -> "Önceki oturumundan $rw dk kaldı · kapatıp açmak süreyi yenilemez"
            medya -> "Haktan düşmez · iş için Reels: " + if (Medya.leftMs() <= 0) "bugünlük bitti" else "${Medya.leftMin()} dk kaldı"
            else -> "Günlük haktan düşmez · süre bitince sorarım"
        }, 13f, Look.gray).apply { setPadding(0, dp(2), 0, dp(8)) })
        val opts = if (medya && workLeft > 15) intArrayOf(15, 30, 60).filter { it <= workLeft }.toIntArray() else if (distract) intArrayOf(minOf(t, workLeft)) else intArrayOf(15, 30, 60)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        opts.forEachIndexed { i, m0 ->
            val m = rw?.let { minOf(m0, it) } ?: m0
            row.addView(label(if (m >= 60) "${m / 60} saat" else "$m dk", 16f, if (workLeft > 0) Look.fg else Look.dim).apply {
                gravity = android.view.Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0); setStroke(dp(1), if (i == 1 || opts.size == 1) Look.accent else Look.cardStroke) }
                setOnClickListener {
                    if (workLeft <= 0) return@setOnClickListener
                    buzz()
                    val mm = Oturum.start(pkg, m, work = true, link = false, resume = distract); Db.logInc("i1"); Db.logInc("niyetIs")
                    Db.setFlagStr("nyAt_$pkg", System.currentTimeMillis().toString())
                    toast("$mm dk · iş"); Apps.start(this@GateActivity, key, pkg); finish()
                }
            }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i < opts.size - 1) rightMargin = dp(8) })
        }
        wc.addView(row)
        box.addView(wc, lp())

        // Bakıp çıkacağım: 5 dk; bitince kart (bırak / devam), karar kişide
        val sm = rs?.let { minOf(5, it) } ?: 5
        if (!medya && !workOnly && !hakBitti) box.addView(card(true).apply {
            addView(label("Bir bakıp çıkacağım", 19f))
            addView(label(if (rs != null && sm < 5) "Önceki bakışından $sm dk kaldı" else "5 dk · bitince sorarım", 13f, Look.gray).apply { setPadding(0, dp(2), 0, 0) })
            setOnClickListener {
                buzz()
                val m = Oturum.start(pkg, sm, work = false, link = false, resume = distract); Db.logInc("i0"); Db.logInc("niyetBak")
                // dikkat dağıtıcıda 5 dk bitince olağan kural; diğerlerinde kart
                if (distract) { Db.setFlag("lt_$pkg", false); Oturum.bak(pkg, m) }
                toast("$m dk"); Apps.start(this@GateActivity, key, pkg); finish()
            }
        }, lp())
        if (workOnly) kilitliIsler(box, frictionReason())
        if (workOnly) frictionReason()?.let { box.addView(label(it, 14f, Look.gray).apply { setPadding(0, 0, 0, dp(6)); setLineSpacing(0f, 1.2f) }, 1) }
        if (distract && !workOnly && asil !is Policy.Decision.Block) box.addView(card(true).apply {
            addView(label("Boş vakit", 19f))
            addView(label(if (hakBitti) "Bugünkü hakkın doldu · kısa ek süre" else if (asilOver != null) "Plan bu saatte kapalı tutuyor · kısa süre" else "Olağan bekleme ekranı", 13f, Look.gray).apply { setPadding(0, dp(2), 0, 0) })
            setOnClickListener { buzz(); startActivity(friction(this@GateActivity, pkg, key, false, reason = (asil as? Policy.Decision.Friction)?.reason, over = asilOver).putExtra("full", true)); finish() }
        }, lp())
        box.addView(label("Vazgeç", 20f).apply {
            setPadding(0, dp(16), dp(24), dp(8))
            setOnClickListener {
                Db.logInc("cancel"); Etki.cancel(pkg); Db.setFlagInt("cancelTotal", Db.flagInt("cancelTotal") + 1)
                val n = Db.logDay(Db.today()).optInt("cancel")
                thanks(Nasihat.leave(), if (n > 1) "Bugün $n. vazgeçişin" else "Bugünün ilk vazgeçişi")
            }
        })
        if (Koruma.satirSirasi(this)) box.addView(Koruma.evSatiri(this))
        setContentView(android.widget.ScrollView(this).apply { isFillViewport = true; addView(box) })
    }

    /** Gösterilen zikir: Estağfirullah hedefi dolunca Ahiret Yolum'daki kalan zikirler */
    private val zNow by lazy { runCatching { Yol.gateZikirNow() }.getOrDefault(Db.zikrText to "") }
    private val zText get() = zNow.first

    private var zikrName: TextView? = null
    private var zikrCountTv: TextView? = null
    private var zikrDots: LinearLayout? = null
    private var zikrHint: TextView? = null

    /** "estağfirullah" → "Estağfirullah" (Türkçe büyük harf) */
    private fun nice(t: String) = t.trim().replaceFirstChar { it.titlecase(java.util.Locale("tr")) }

    private fun paintZikr() {
        val c = zikrCountTv ?: return
        val done = zikrDone()
        val n = Db.zikrCount
        c.text = "$zikr / $n"; c.visibility = if (n > 15) android.view.View.VISIBLE else android.view.View.GONE
        zikrHint?.apply { text = if (done) "Allah kabul etsin" else "dokun · zikir"; setTextColor(if (done) Look.areaColor("dua") else Look.gray) }
        val dots = zikrDots ?: return
        dots.removeAllViews()
        if (n in 1..15) for (i in 0 until n) dots.addView(android.view.View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                if (i < zikr) setColor(Look.areaColor("dua")) else { setColor(0); setStroke(dp(1), Look.dim) }
            }
        }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { leftMargin = dp(3); rightMargin = dp(3) })
    }

    /** Çıkınca biten ama süresi dolmamış oturum: yeniden girişte süre baştan verilmez, kalan kadar devam eder. */
    private fun resumeEnd(): Long {
        val now = System.currentTimeMillis()
        val end = Db.sessionEnd(pkg)
        // iş/ders oturumu da dahil: çıkıp girmek süreyi baştan başlatmaz
        return if (end > now + 30_000 && Db.sessionLeft(pkg) > 0) end else 0L
    }

    private fun proceed(minutes0: Int, work: Boolean = false) {
        if (minutes0 <= 0) return
        val now = System.currentTimeMillis()
        val re = resumeEnd()
        val minutes = if (re > 0) minOf(minutes0, ((re - now) / 60_000L + 1).toInt()) else minutes0
        Db.closeWorkSession(pkg, now)
        Db.setSession(pkg, now, now + minutes * 60_000L)
        // önceki iş/ders oturumunun işareti yeni boş vakit oturumuna geçmesin (yoksa hak ve engel atlanır)
        Db.setWork(pkg, work)
        if (isWorkIntent(choice)) Oturum.naWork(pkg)
        if (work) {
            Db.addWorkSession(pkg, now, now + minutes * 60_000L)
            Db.logAdd("workmin", minutes)
        }
        over?.let { key ->
            if (!work) {
                Smart.addExt(key, minutes)
                Db.setOverPass(pkg, now + minutes * 60_000L)
                // gevşetme kaydı: niyet → sebep (iletişim/iş/ders cezalandırılmaz)
                val r = when (choice) { 0 -> 2; 1 -> 0; 2 -> 1; else -> 4 }
                Plan.logLoosen("Hak/engel", Apps.labelOf(this, pkg), r, now + minutes * 60_000L)
            }
        }
        Db.incOpen(pkg)
        Db.logInc("open"); Etki.enter(pkg)
        Db.logAdd("min", minutes)
        if (choice >= 0) Db.logInc("i$choice")
        val hint = if (FocusService.instance != null) " · sağ üstte sayaç" else " · sayaç için Odak servisini aç"
        if (minutes < Kapi.FREE_SESSION) toast((if (work) "İş/ders: " else "") + (if (minutes >= 60) "${minutes / 60} sa" else "$minutes dk") + " başladı$hint")
        Apps.start(this, key, pkg)
        finish()
    }

    private var cancelled = false

    private fun leave() {
        // Bekleme ekranında vazgeçmek haftalık muhasebede sayılır (engel ekranı hariç)
        if (!cancelled && ::countTv.isInitialized) {
            Db.logInc("cancel"); Etki.cancel(pkg); cancelled = true
            Db.setFlagInt("cancelTotal", Db.flagInt("cancelTotal") + 1)
            // vazgeçmek en değerli davranış: kısa bir teşekkür
            val n = Db.logDay(Db.today()).optInt("cancel")
            thanks(Nasihat.leave(), if (n > 1) "Bugün $n. vazgeçişin" else "Bugünün ilk vazgeçişi")
            return
        }
        goHome()
        finish()
    }

    /**
     * Engel ekranında "bir şey mi lazım?": 33 zikir ya da bir sayfa Kur'an karşılığı 15 dk (günde en çok 3),
     * gerçekten acil iş için bekleyerek 5 dk (günde en çok 2). Uyku ve namaz vaktinde yalnızca acil.
     * Kilit ve görev engellerinde yok: orada çözüm işin kendisi. Hepsi haftalık kontrolde görünür.
     */
    /** Kapalı tutan işler, yanında "Bitti": kişi görevlere gidip aramadan buradan işaretler */
    private fun kilitliIsler(kap: LinearLayout, sebep: String?) { if (sebep == null || !(sebep.startsWith(Goals.KILIT) || sebep.startsWith("Bugünün işleri bitmedi"))) return
        for (t in Goals.tutan(this).take(3)) kap.addView(LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL; background = cardBg(16); setPadding(dp(16), dp(4), dp(6), dp(4)); minimumHeight = dp(52)
            addView(label("", 16f).apply { text = t.text; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label("Bitti", 16f, Look.accent).apply { gravity = android.view.Gravity.CENTER; minHeight = dp(48); setPadding(dp(16), 0, dp(12), 0); setOnClickListener { buzz(); t.done = true; t.doneDay = Db.today(); t.bekle = ""; Reminders.cancel(this@GateActivity, t.id); Goals.save()
                if (Goals.tutan(this@GateActivity).isEmpty()) { toast("Kilit açıldı"); FocusService.poke(); leave() } else recreate() } }) }, LinearLayout.LayoutParams(-1, WRAP).apply { topMargin = dp(8); bottomMargin = dp(4) }) }

    private fun earnOptions(col: LinearLayout, reason: String, tasks: Boolean) {
        if (tasks || reason.startsWith("Önce:") || reason.contains("her zaman engelli")) return
        // veli kurallarında zikirle/acil hakkıyla açmak yok: karar velinin
        if (Db.pinOn && (reason.contains("bugün kapalı") || reason.startsWith("İlk ") || reason.startsWith("Bugünkü") || reason == Veli.NEW_APP)) return
        val m = runCatching { Policy.current().mode }.getOrNull()
        val strict = m != null && (Policy.isSleep(m) || m.id == Db.PRAYER_MODE)
        val day = Db.logDay(Db.today())
        val earnLeft = 3 - day.optInt("earn"); val acilLeft = 2 - day.optInt("acil")
        if ((strict || earnLeft <= 0) && acilLeft <= 0) return
        col.addView(label("Bir şey mi lazım?", 15f, Look.gray).apply { setPadding(0, dp(6), 0, dp(4)) })
        if (!strict && earnLeft > 0) {
            col.addView(label("33 zikir çek, 15 dk açılsın  ›", 18f, Look.areaColor("dua")).apply {
                setPadding(0, dp(10), 0, dp(10)); setOnClickListener { buzz(); earnByZikir() }
            })
            if (Db.featYol && Yol.on("kuran")) col.addView(label("Bir sayfa Kur'an oku, 15 dk açılsın  ›", 18f, Look.areaColor("kuran")).apply {
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener {
                    buzz()
                    Yol.init(this@GateActivity)
                    Db.setFlagStr("earnK", "$pkg|${Yol.day().optInt("kuran")}|${Db.today()}")
                    toast("Bir sayfa oku; döndüğünde 15 dk açık olacak")
                    startActivity(Intent(this@GateActivity, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_KURAN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    finish()
                }
            })
        }
        if (acilLeft > 0) col.addView(label("Acil işim var · 5 dk  ›", 16f, Look.gray).apply {
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                looseConfirm("Gerçekten acil mi?", (if (Reels.watched(pkg)) "5 dakika açılır; kısa videoya kayarsan kapanır." else "5 dakika açılır, sonra kapanır.") + " Haftalık kontrolde görünür. Bugün $acilLeft hakkın var.") {
                    Db.logInc("acil"); grantAndOpen(5)
                }
            }
        })
    }

    /**
     * İlk kez açılan kategori (sosyal medya, video, oyun): hangi günler ve günde ne kadar.
     * PIN açıksa kaydetmek veli ister; yokken "şimdilik böyle" ile geçilebilir.
     */
    private fun catAsk(col: LinearLayout) {
        val k = Auto.kindOf(pkg)
        if (k !in Veli.ASK || Veli.asked(k)) return
        val kn = Auto.kindName(k).lowercase(java.util.Locale("tr"))
        var days = Db.catDays(k)
        val mins = intArrayOf(30, 60, 120, 0)
        var lim = Db.catLimit(k)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16)); background = cardBg(18)
        }
        box.addView(label("İlk kez bir $kn uygulaması açılıyor", 18f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
        box.addView(label(if (Db.pinOn) "Velinle birlikte seçin: hangi günler, günde ne kadar?" else "Hangi günler, günde ne kadar olsun? Sonra Ayarlar › Kategoriler'den değişir.", 14f, Look.gray).apply { setPadding(0, dp(6), 0, dp(4)) })
        box.addView(dayChips(days) { days = it })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(4)) }
        val cells = ArrayList<TextView>()
        fun paint() = cells.forEachIndexed { i, v ->
            val on = mins[i] == lim
            v.setTextColor(if (on) android.graphics.Color.WHITE else Look.fg)
            v.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(10).toFloat(); if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) } }
        }
        mins.forEachIndexed { i, m ->
            val v = label(when (m) { 0 -> "Sınırsız"; 30 -> "30 dk"; else -> "${m / 60} saat" }, 14f).apply {
                gravity = android.view.Gravity.CENTER; setPadding(0, dp(9), 0, dp(9))
                setOnClickListener { buzz(); lim = m; paint() }
            }
            cells += v
            row.addView(v, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i < mins.size - 1) rightMargin = dp(4) })
        }
        paint()
        box.addView(row)
        box.addView(label(if (Db.pinOn) "Veli onayıyla kaydet  ›" else "Kaydet  ›", 17f, Look.accent).apply {
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener {
                buzz()
                withParent("${Auto.kindName(k)}: ${Veli.daysText(days)} · ${if (lim == 0) "sınırsız" else "günde $lim dk"}") {
                    Db.setCatDays(k, days); Db.setCatLimit(k, lim); Db.clearCatLimitPending(k); Veli.setAsked(k)
                    FocusService.poke(); reopen()
                }
            }
        })
        if (!Db.pinOn) box.addView(label("Şimdilik böyle kalsın", 14f, Look.gray).apply {
            setPadding(0, dp(10), 0, dp(2))
            setOnClickListener { buzz(); Veli.setAsked(k); col.removeView(box) }
        })
        col.addView(box, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(20) })
    }

    /** PIN açıkken engel ekranında: veli onayıyla kısa süre aç, ya da yeni uygulamanın türünü seç */
    private fun veliOptions(col: LinearLayout, reason: String) {
        if (!Db.pinOn) return
        if (reason == Veli.NEW_APP) {
            col.addView(label("Veli: türünü seç  ›", 18f, Look.accent).apply {
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener {
                    buzz()
                    withParent("${Apps.labelOf(this@GateActivity, pkg)} ne tür bir uygulama?") {
                        val opts = listOf(Auto.GAME to "Oyun", Auto.SOCIAL to "Sosyal medya", Auto.VIDEO to "Video",
                            Auto.AI to "Yapay zekâ", Auto.COMM to "İletişim (mesaj, arama)", Auto.NONE to "Diğer (ders, araç)")
                        choose("Tür", opts.map { it.second }) { w ->
                            val v = opts[w].first
                            Db.edit(pkg) { it.cat = v }; Auto.placeManual(pkg, v)
                            Db.logVeli("${Apps.labelOf(this@GateActivity, pkg)}: ${opts[w].second}")
                            FocusService.poke(); reopen()
                        }
                    }
                }
            })
            return
        }
        if (reason.startsWith("İlk ")) return
        col.addView(label("Veli onayı  ›", 18f, Look.accent).apply {
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                buzz()
                withParent("Veli onayı") {
                    val opts = intArrayOf(15, 30, 60)
                    choose("Ne kadar açılsın?", opts.map { if (it == 60) "1 saat" else "$it dk" } + "Kuralları ve planı düzenle  ›") { w ->
                        if (w == opts.size) { Veli.ac(); startActivity(Intent(this@GateActivity, VeliActivity::class.java)); finish(); return@choose }
                        Db.logInc("veli"); Db.logVeli("${Apps.labelOf(this@GateActivity, pkg)} · ${opts[w]} dk onay")
                        grantAndOpen(opts[w])
                    }
                }
            }
        })
    }

    /** Karar değişti: uygulamayı yeniden dene (yeni karara göre açılır ya da yeni ekran gelir) */
    private fun reopen() {
        val e = Apps.cache.firstOrNull { it.pkg == pkg }
        finish()
        if (e != null) Apps.open(this, e)
    }

    private fun grantAndOpen(min: Int) {
        Db.setGrant(pkg, System.currentTimeMillis() + min * 60_000L)
        FocusService.poke()
        toast("$min dk açık")
        Apps.start(this, key, pkg)
        finish()
    }

    /** 33 zikir: her dokunuş bir; bitince 15 dk */
    private fun earnByZikir(passOnly: Boolean = false) {
        var n = 0
        val zk = listOf("Sübhânallah", "Elhamdülillah", "Allahu ekber")
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32)); rootBg(opaque = true)
        }
        val name = label(zk[0], 30f, Look.fg).apply { gravity = android.view.Gravity.CENTER }
        val cnt = label("0 / 33", 56f, Look.areaColor("dua")).apply { gravity = android.view.Gravity.CENTER; typeface = Look.thin; setPadding(0, dp(12), 0, dp(12)) }
        box.addView(name); box.addView(cnt)
        box.addView(label("ekrana dokun · her dokunuş bir zikir", 14f, Look.gray).apply { gravity = android.view.Gravity.CENTER })
        box.setOnClickListener {
            if (n >= 33) return@setOnClickListener
            n++; buzz()
            name.text = zk[((n - 1) / 11).coerceAtMost(2)]
            cnt.text = "$n / 33"
            if (n == 33) {
                Db.logInc("earn"); Db.setFlagInt("earnTotal", Db.flagInt("earnTotal") + 1)
                cnt.text = "✓"
                box.postDelayed({
                    if (passOnly) {
                        // bekleme ekranından: yalnızca plan engeli ve günlük hakkı aşar (kilitler yine geçerli)
                        val now = System.currentTimeMillis()
                        Db.setOverPass(pkg, now + 15 * 60_000L)
                        // oturum da açılır: bekletmeli kategori/uygulama kuralı 15 dk içinde yeniden bekleme ekranı açmasın
                        Db.closeWorkSession(pkg, now)
                        Db.setSession(pkg, now, now + 15 * 60_000L); Db.setWork(pkg, false)
                        over?.let { Plan.logLoosen("Hak/engel", Apps.labelOf(this, pkg), 4, now + 15 * 60_000L) }
                        Db.logInc("i3"); Db.incOpen(pkg); Db.logInc("open")
                        FocusService.poke(); toast("15 dk · Allah kabul etsin")
                        Apps.start(this, key, pkg); finish()
                    } else grantAndOpen(15)
                }, 700)
            }
        }
        setContentView(box)
    }

    /**
     * Kısa video yüzünden kapatıldı: bekleme ekranı ve geri sayım yok, yalnızca bilgi ve nasihat.
     * Serbest zamanı hatırlatır; "Tamam" ana ekrana döner.
     */
    private fun kickInfo(name: String, work: Boolean, site: String? = null) {
        val m = runCatching { Policy.current().mode }.getOrNull()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(32), dp(40), dp(32), dp(40)); rootBg(opaque = true)
        }
        box.addView(label("$name kapandı", 30f).apply { typeface = Look.thin })
        box.addView(label(if (site != null) "Tarayıcıda $site açtın; bu yüzden kapattım. Gerekiyorsa uygulamasından aç, orada bekleme ekranı ve iş/ders seçeneği var." else if (intent.getBooleanExtra("kickHak", false)) "Bugünkü kısa video hakkın doldu." else "Kısa videoya kaydın; bu yüzden kapattım. Bilgin olsun.", 18f, Look.gray).apply { setPadding(0, dp(12), 0, 0); setLineSpacing(0f, 1.2f) })
        val medya = intent.getBooleanExtra("kickMedya", false)
        val hakBitti = intent.getBooleanExtra("kickHak", false)
        val why = when {
            hakBitti -> (if (KisaHak.sure) "Günde ${KisaHak.tavan()} dakika kısa video demiştin." else "Günde ${KisaHak.tavan()} kısa video demiştin.") + " Yarın yenilenir. Mesaj ve paylaşım için uygulamayı yeniden açabilirsin; kaydırırsan yine kapanır."
            medya && m != null && Policy.isSleep(m) -> "Bu geceki Reels süren doldu (en çok ${Gece.reelsDk} dk). Paylaşım ve mesaj için kalan süren: ${Gece.medyaKalan()} dk. İşlerini gündüz bitir."
            medya -> "Bugün iş için Reels'te ${Medya.usedMin()} dk geçirdin; hakkın ${Medya.hak()} dk idi. Yarın yenilenir. Paylaşım ve mesaj için uygulamayı yeniden açabilirsin."
            work -> "Bu uygulamayı iş ya da ders için açmıştın. İşin bitince kısa videolara serbest zamanında bakarsın."
            m != null && Policy.isSleep(m) -> "Şu an uyku zamanı. Lütfen bu saatte kaydırma yapma; yarın sabah daha dinç olursun."
            m != null && m.id == Db.PRAYER_MODE -> "Şu an namaz vakti. Önce namaz; kaydırma bekleyebilir."
            else -> "Şu an ${m?.name?.lowercase(java.util.Locale("tr")) ?: "odak"} zamanı. Lütfen bu saatlerde kaydırma yapma; serbest zamanın zaten var, kısa videoları oraya ayır."
        }
        box.addView(label(why, 21f, Look.fg).apply {
            setLineSpacing(0f, 1.3f); setPadding(dp(20), dp(22), dp(20), dp(22))
            background = tintBg(Look.SWATCH[7].second, 20, force = true)
        }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(22); bottomMargin = dp(14) })
        if (site == null && !medya) box.addView(label(Reels.advice(work).substringAfter("\n\n"), 15f, Look.gray).apply { setLineSpacing(0f, 1.2f) })
        box.addView(label("Tamam", 22f).apply {
            setPadding(0, dp(28), dp(24), dp(10))
            setOnClickListener { goHome(); finish() }
        })
        setContentView(box)
    }

    /** Vazgeçince: sözü tam ekranda, rahat okunur biçimde birkaç saniye göster; dokununca kapanır */
    private fun thanks(text: String, sub: String) {
        handler.removeCallbacksAndMessages(null)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
            setPadding(dp(36), dp(36), dp(36), dp(36)); rootBg(opaque = true)
        }
        box.addView(label("✓", 54f, Look.areaColor("ibadet")).apply { gravity = android.view.Gravity.CENTER; typeface = Look.thin })
        box.addView(label(text, 26f, Look.fg).apply { gravity = android.view.Gravity.CENTER; setLineSpacing(0f, 1.3f); setPadding(0, dp(18), 0, dp(14)) })
        box.addView(label(sub, 15f, Look.gray).apply { gravity = android.view.Gravity.CENTER })
        val close = { if (!isFinishing) { goHome(); finish() } }
        box.setOnClickListener { close() }
        setContentView(box)
        box.alpha = 0f; box.animate().alpha(1f).setDuration(250).start()
        box.postDelayed({ close() }, 4500)
    }

    override fun onBack() {
        // süre sayfasından geri: yanlış niyet seçildiyse niyete dön
        if (stages.getOrNull(2)?.visibility == android.view.View.VISIBLE && intentBtns.isNotEmpty() && choice >= 0) { choice = -1; updateButtons(); showStage(1) } else leave()
    }

    private object Texts {
        /** Kişinin beyan ettiği sebebe göre soru (yarı yarıya), yoksa genel */
        fun question(ctx: android.content.Context, pkg: String): String {
            val tr = Db.flagInt("trig")
            val own = listOf(
                "Canın mı sıkıldı? Sıkıntının ilacı ekran değil; bir sayfa Kur'an?",
                "Yorgun musun? Ekran dinlendirmez; beş dakika göz kapat.",
                "Biriyle konuşmak mı istiyorsun? Bir kardeşini ara.",
                "Bir bildirim mi çekti seni? Önce ona bak, sonra çık.",
                "El alışkanlıkla mı uzandı? Fark ettin; bu bile bir kazanç.",
                "İş için mi açıyorsun? O zaman iş bitince çık; söz mü?")
            // oyuna "iş için mi", tarayıcıya "biriyle konuşmak mı" diye sorulmaz
            val olur = when (Auto.reportKind(pkg)) { Auto.GAME -> setOf(0, 1, 4); Auto.SOCIAL, Auto.COMM -> setOf(0, 1, 2, 3, 4, 5); Auto.AI -> setOf(2, 4, 5); else -> setOf(0, 1, 4, 5) }
            val mine = own.indices.filter { it in olur && tr and (1 shl it) != 0 }
            return if (mine.isNotEmpty() && Math.random() < 0.3) own[mine.random()] else Nasihat.pick(ctx, pkg, null, false, wait = true)
        }

    }
}
