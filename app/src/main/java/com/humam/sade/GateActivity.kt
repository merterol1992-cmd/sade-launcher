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

    private var zikr = 0
    private var zikrTv: TextView? = null

    private fun zikrDone() = !Db.featZikr || zikr >= Db.zikrCount

    private var workInfo: TextView? = null
    private var workOnly = false
    /** Hak doldu / plan engeli: ek süre anahtarı */
    private var over: String? = null

    private fun workLeftMin(): Int = (Db.workCap - (Stats.workUsedTotal(this) / 60_000).toInt()).coerceAtLeast(0)

    private fun updateButtons() {
        val ready = countdownDone && ((!Db.featIntent && over == null) || choice >= 0) && zikrDone() && (!workOnly || isWorkIntent(choice))
        val work = isWorkIntent(choice) && Db.workCap > 0
        val mins = if (work) intArrayOf(30, 60, 120) else if (over != null) intArrayOf(5, 10, 15) else intArrayOf(2, 5, 15)
        val workLeft = if (work) workLeftMin() else 0
        durationBtns.forEachIndexed { i, b ->
            val m = mins[i]
            b.tag = m
            b.text = if (m >= 60) "${m / 60} sa" else "$m dk"
            val ok = ready && (!work || m <= workLeft || (i == 0 && workLeft > 0))
            b.isEnabled = ok
            b.setTextColor(if (ok) Look.fg else Look.dim)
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
                countTv.text = when {
                    !zikrDone() -> "Zikrini tamamla."
                    workOnly && !isWorkIntent(choice) -> "İş ya da ders seç."
                    Db.featIntent && choice < 0 -> "Niyetini seç."
                    else -> "Ne kadar?"
                }
                countTv.textSize = 20f * Look.scale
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = intent.getStringExtra(PKG)
        if (p == null) { finish(); return }
        pkg = p
        key = intent.getStringExtra(KEY)
        val name = Apps.labelOf(this, pkg)
        val reason = intent.getStringExtra(REASON)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(64), dp(32), dp(32))
        }
        setContentView(android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) })

        if (reason != null) {
            col.addView(label(name, 34f).apply { typeface = Look.thin })
            col.addView(label(reason, 18f, Look.gray).apply { setPadding(0, dp(16), 0, dp(4)) })
            // kaçıncı deneme (her giriş sayılır)
            val tries = Db.incBlockTry(pkg)
            if (tries > 1) col.addView(label("Bugün bu uygulamayı $tries. kez denedin.", 14f, Look.amber).apply { setPadding(0, dp(6), 0, 0) })
            // sebebe göre bir kardeş nasihati: sakin, renkli bir kartta
            col.addView(label(Texts.blockAdvice(reason, intent.getBooleanExtra(TASKS, false)), 21f, Look.fg).apply {
                setLineSpacing(0f, 1.3f); setPadding(dp(20), dp(22), dp(20), dp(22))
                background = tintBg(Look.SWATCH[if (reason.contains("Uyku") || reason.contains("uyku")) 7 else 0].second, 20, force = true)
            }, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(18); bottomMargin = dp(18) })
            earnOptions(col, reason, intent.getBooleanExtra(TASKS, false))
            if (intent.getBooleanExtra(TASKS, false)) {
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
        val count = Db.openCount(pkg)
        val usedToday = if (Usage.granted(this)) Usage.todayMs(this, pkg) else -1L
        val kind = Auto.kindOf(pkg)
        val base = if (kind != Auto.NONE) Db.catWait(kind) else Db.waitSeconds
        left = (base + count * 5).coerceAtMost(120)
        // ek süre: her seferinde daha uzun bekleme (30, 60, 90 … sn)
        over?.let { left = (30 + Smart.extCount(it) * 30).coerceAtMost(180) }

        col.addView(label(if (expired) "Süre doldu." else name, 34f).apply { typeface = Look.thin })
        over?.let {
            col.addView(label((intent.getStringExtra(F_REASON) ?: "") +
                " Gerçekten gerekiyorsa bekleyip niyetini seç: iş/ders oturumu sayılmaz, diğerleri kısa ek süre açar ve haftalık kontrolde görünür.", 16f, Look.accent).apply {
                setPadding(0, dp(10), 0, 0); setLineSpacing(0f, 1.2f)
            })
        }
        if (workOnly) col.addView(label((intent.getStringExtra(F_REASON)
                ?: "Bugünkü ${Auto.kindName(Auto.kindOf(pkg)).lowercase(java.util.Locale("tr"))} hakkın doldu.") +
                " Yalnızca dernek/okul işi ya da ders için açabilirsin.", 16f, Look.accent).apply {
            setPadding(0, dp(10), 0, 0)
        })
        val info = buildString {
            append(if (count == 0) "Bugün ilk kez açıyorsun." else "Bugün $count kez açtın.")
            if (usedToday >= 0) append("  Toplam ${Usage.fmt(usedToday)}.")
        }
        col.addView(label(info, 16f, Look.gray).apply { setPadding(0, dp(14), 0, 0) })
        Stats.gateLine(this, pkg)?.let { col.addView(label(it, 14f, Look.accent).apply { setPadding(0, dp(4), 0, 0) }) }
        col.addView(label(Yol.gateAdvice(kind) ?: Content.randomTool(), 16f, Look.fg)
            .apply { setPadding(0, dp(8), 0, dp(28)); setLineSpacing(0f, 1.2f) })

        // zikir: her dokunuşta bir; tamamlanmadan devam edilemez
        if (Db.featZikr) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
                background = areaBg("dua", 24)
                setPadding(dp(16), dp(26), dp(16), dp(24))
            }
            zikrName = label(nice(zText), 30f, Look.fg).apply { gravity = android.view.Gravity.CENTER }
            zikrCountTv = label("", 52f, Look.areaColor("dua")).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER; setPadding(0, dp(6), 0, 0) }
            zikrDots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
            zikrHint = label("dokun", 13f, Look.gray).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
            box.addView(zikrName); box.addView(zikrCountTv); box.addView(zikrDots); box.addView(zikrHint)
            val z = box.apply {
                setOnClickListener {
                    if (zikr < Db.zikrCount) {
                        zikr++
                        Yol.gateZikr(this@GateActivity, zText)
                        buzz()
                        paintZikr()
                        if (zikrDone() && countdownDone) countTv.text = if (Db.featIntent && choice < 0) "Niyetini seç." else "Ne kadar?"
                        updateButtons()
                    }
                }
            }
            col.addView(z, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(20) })
            paintZikr()
        }

        // durup düşündüren soru (her açılışta farklı)
        col.addView(label(Texts.question(), 19f, Look.fg).apply {
            gravity = android.view.Gravity.CENTER; setLineSpacing(0f, 1.2f); setPadding(dp(8), dp(4), dp(8), dp(8))
            typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.ITALIC)
        })

        countTv = label("", 72f).apply { typeface = Look.thin; gravity = android.view.Gravity.CENTER }
        // nefes halkası: 4 sn al, 4 sn ver
        val ring = object : android.view.View(this) {
            val tone = Look.areaColor("ibadet").takeIf { Look.pastel } ?: Look.accent
            val rp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(3).toFloat(); color = tone }
            val fp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL; color = tone }
            val gp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(1).toFloat(); color = tone; alpha = 50 }
            var f = 0f
            override fun onDraw(c: android.graphics.Canvas) {
                val max = minOf(width, height) / 2f - dp(4)
                val r = max * (0.55f + 0.45f * f)
                c.drawCircle(width / 2f, height / 2f, max, gp)          // dış sınır: nefesin varacağı yer
                fp.alpha = (18 + 40 * f).toInt()
                c.drawCircle(width / 2f, height / 2f, r, fp)
                rp.alpha = (110 + 120 * f).toInt()
                c.drawCircle(width / 2f, height / 2f, r, rp)
            }
        }
        val breathTv = label("nefes al", 17f, Look.gray).apply { gravity = android.view.Gravity.CENTER; letterSpacing = 0.08f }
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4000; repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener { ring.f = it.animatedValue as Float; ring.invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationRepeat(a: android.animation.Animator) { breathTv.text = if (breathTv.text == "nefes al") "nefes ver" else "nefes al" }
            })
            start()
        }
        val frame = android.widget.FrameLayout(this)
        frame.addView(ring, android.widget.FrameLayout.LayoutParams(dp(270), dp(270), android.view.Gravity.CENTER))
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER }
        inner.addView(countTv); inner.addView(breathTv)
        frame.addView(inner, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, WRAP, android.view.Gravity.CENTER))
        col.addView(frame, LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(285)).apply { topMargin = dp(8) })

        if (Db.featIntent || workOnly || over != null) {
            col.addView(label("Ne için açıyorsun?", 14f, Look.gray).apply { setPadding(0, dp(28), 0, dp(10)) })
            val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            for (r in 0 until 2) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (c in 0 until 2) {
                    val idx = r * 2 + c
                    val b = label(INTENTS[idx], 15f).apply {
                        gravity = android.view.Gravity.CENTER
                        setPadding(dp(8), dp(12), dp(8), dp(12))
                        setOnClickListener {
                            buzz()
                            choice = idx
                            if (countdownDone) countTv.text = "Ne kadar?"
                            bosHint?.visibility = if (idx == 3) android.view.View.VISIBLE else android.view.View.GONE
                            updateButtons()
                        }
                    }
                    intentBtns += b
                    row.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                        setMargins(if (c == 0) 0 else dp(5), dp(5), if (c == 0) dp(5) else 0, dp(5))
                    })
                }
                grid.addView(row)
            }
            col.addView(grid)
            if (Db.featYol && Yol.flag("gateBenna", true)) {
                bosHint = label("Vaktinin hiçbir parçasını faydasız şeylere harcama. Önce bir sayfa Kur'an ya da biraz zikir?  ›", 15f, Look.accent).apply {
                    setPadding(0, dp(12), 0, 0)
                    visibility = android.view.View.GONE
                    setOnClickListener {
                        if (!cancelled) { Db.logInc("cancel"); cancelled = true }
                        startActivity(Intent(this@GateActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    }
                }
                col.addView(bosHint)
            }
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(36), 0, 0)
        }
        for (min in intArrayOf(2, 5, 15)) {
            val b = label("$min dk", 22f, Look.dim).apply {
                isEnabled = false
                tag = min
                setPadding(0, dp(12), dp(32), dp(12))
            }
            b.setOnClickListener { v ->
                val m = v.tag as Int
                val work = isWorkIntent(choice) && Db.workCap > 0
                proceed(if (work) minOf(m, workLeftMin()) else m, work)
            }
            durationBtns.add(b)
            row.addView(b)
        }
        col.addView(row)
        resumeEnd().let { e -> if (e > 0) col.addView(label("Önceki oturumundan ${((e - System.currentTimeMillis()) / 60_000 + 1)} dk kaldı; çıkıp girmek süreyi yenilemez.", 13f, Look.gray).apply { setPadding(0, dp(4), 0, 0) }) }
        workInfo = label("", 13f, Look.gray).apply { setPadding(0, dp(4), 0, 0); visibility = android.view.View.GONE }
        col.addView(workInfo)
        col.addView(label("Vazgeç", 22f).apply {
            setPadding(0, dp(24), 0, dp(12))
            setOnClickListener { leave() }
        })
        updateButtons()
        handler.post(tick)
        col.addView(whyLink())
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
        c.text = if (done) "✓" else "$zikr"
        zikrHint?.text = if (done) "Allah kabul etsin" else if (zikr == 0) "her dokunuş bir zikir" else "$n'e kadar"
        zikrHint?.setTextColor(if (done) Look.areaColor("dua") else Look.gray)
        val dots = zikrDots ?: return
        dots.removeAllViews()
        if (n in 1..15) for (i in 0 until n) dots.addView(android.view.View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                if (i < zikr) setColor(Look.areaColor("dua")) else { setColor(0); setStroke(dp(1), Look.dim) }
            }
        }, LinearLayout.LayoutParams(dp(9), dp(9)).apply { leftMargin = dp(3); rightMargin = dp(3) })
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
        if (work) {
            Db.setWork(pkg, true)
            Db.addWorkSession(pkg, now, now + minutes * 60_000L)
            Db.logAdd("workmin", minutes)
        }
        over?.let { key ->
            if (!work) {
                Smart.addExt(key, minutes)
                // gevşetme kaydı: niyet → sebep (iletişim/iş/ders cezalandırılmaz)
                val r = when (choice) { 0 -> 2; 1 -> 0; 2 -> 1; else -> 4 }
                Plan.logLoosen("Hak/engel", Apps.labelOf(this, pkg), r, now + minutes * 60_000L)
            }
        }
        Db.incOpen(pkg)
        Db.logInc("open")
        Db.logAdd("min", minutes)
        if (choice >= 0) Db.logInc("i$choice")
        val hint = if (FocusService.instance != null) " · sağ üstte sayaç" else " · sayaç için Odak servisini aç"
        toast((if (work) "İş/ders: " else "") + (if (minutes >= 60) "${minutes / 60} sa" else "$minutes dk") + " başladı$hint")
        Apps.start(this, key, pkg)
        finish()
    }

    private var cancelled = false

    private fun leave() {
        // Bekleme ekranında vazgeçmek haftalık muhasebede sayılır (engel ekranı hariç)
        if (!cancelled && ::countTv.isInitialized) {
            Db.logInc("cancel"); cancelled = true
            Db.setFlagInt("cancelTotal", Db.flagInt("cancelTotal") + 1)
            // vazgeçmek en değerli davranış: kısa bir teşekkür
            val n = Db.logDay(Db.today()).optInt("cancel")
            thanks(Texts.LEAVE.random(), if (n > 1) "Bugün $n. vazgeçişin" else "Bugünün ilk vazgeçişi")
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
    private fun earnOptions(col: LinearLayout, reason: String, tasks: Boolean) {
        if (tasks || reason.startsWith("Önce:") || reason.contains("her zaman engelli")) return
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
                looseConfirm("Gerçekten acil mi?", "5 dakika açılır; kısa videoya kayarsan kapanır. Haftalık kontrolde görünür. Bugün $acilLeft hakkın var.") {
                    Db.logInc("acil"); grantAndOpen(5)
                }
            }
        })
    }

    private fun grantAndOpen(min: Int) {
        Db.setGrant(pkg, System.currentTimeMillis() + min * 60_000L)
        FocusService.poke()
        toast("$min dk açık")
        Apps.start(this, key, pkg)
        finish()
    }

    /** 33 zikir: her dokunuş bir; bitince 15 dk */
    private fun earnByZikir() {
        var n = 0
        val zk = listOf("Sübhânallah", "Elhamdülillah", "Allahu ekber")
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32)); setBackgroundColor(Look.bg)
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
                box.postDelayed({ grantAndOpen(15) }, 700)
            }
        }
        setContentView(box)
    }

    /** Vazgeçince: sözü tam ekranda, rahat okunur biçimde birkaç saniye göster; dokununca kapanır */
    private fun thanks(text: String, sub: String) {
        handler.removeCallbacksAndMessages(null)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
            setPadding(dp(36), dp(36), dp(36), dp(36)); setBackgroundColor(Look.bg)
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

    override fun onBack() = leave()

    private object Texts {
        /** Engel ekranı: sebebe göre vakarlı, samimi bir nasihat */
        fun blockAdvice(reason: String, tasks: Boolean): String {
            val m = runCatching { Policy.current().mode }.getOrNull()
            val pool = when {
                reason.startsWith("Önce:") -> listOf(
                    "Önce o iş. Bitince her şey serbest; söz.",
                    "Günün ilk hakkı Rabbimizin. Sonrası zaten bekliyor.",
                    "Birkaç dakikalık iş; bitirince içinin rahatlığı da cabası.")
                tasks -> listOf(
                    "Önce işlerimizi bitirelim, sonra rahat rahat bakarsın.",
                    "İş bitmeden açılan uygulama işi bitirmez, uzatır. Hadi, az kaldı.",
                    "Bir iş bitince gelen huzur, bir saatlik kaydırmadan iyidir.")
                m != null && m.id == Db.PRAYER_MODE -> listOf(
                    "Kardeşim, namaz vakti. Önce secde, sonra her şey.",
                    "Ezan okundu; ekran bekler, vakit beklemez.",
                    "Namazdan sonra hepsi yerinde olacak. Önce O'nun huzuruna.")
                m != null && Policy.isSleep(m) -> listOf(
                    "Kardeşim, uyku vakti. Bu saatte açılan hiçbir şey sabah namazından kıymetli değil.",
                    "Yarınki sana bir iyilik yap: telefonu bırak, gözlerini kapat.",
                    "Gece kaydırması sabahın bereketini yer. Hadi, yatağa.",
                    "Uyku da ibadete hazırlıktır; niyet et, yat.")
                m != null && m.id == Db.SILENCE_MODE -> listOf(
                    "Sessizlik zamanı. Bu birkaç saat sana ait; kimse seni çekmesin.",
                    "Şu an kalbin dinlensin. Ekran sonra da orada.")
                reason.contains("hakkın doldu") -> listOf(
                    "Bugünlük bu kadar. Yarın yine buradayız.",
                    "Hakkını kullandın; geri kalan vakit artık senin.",
                    "Az olsun, öz olsun. Yarın görüşürüz.")
                else -> listOf(
                    "Önce işlerimizi bitirelim; serbest saatin zaten geliyor.",
                    "Şu an odak zamanı. Serbest vaktimiz var, onu bekleyelim.",
                    "Bu saati kendine ayırdın; kendine verdiğin sözü tut.",
                    "Az sonra gelecek serbest saat, şimdi çalınan dakikadan tatlıdır.")
            }
            // kendi sözün varsa bazen onu hatırlat
            Smart.myWhy().takeIf { it.isNotEmpty() && Math.random() < 0.35 }?.let { return "Kendi sözün: \u201c$it\u201d" }
            return pool.random()
        }

        /** Kişinin beyan ettiği sebebe göre soru (yarı yarıya), yoksa genel */
        fun question(): String {
            val tr = Db.flagInt("trig")
            val own = listOf(
                "Canın mı sıkıldı? Sıkıntının ilacı ekran değil; bir sayfa Kur'an?",
                "Yorgun musun? Ekran dinlendirmez; beş dakika göz kapat.",
                "Biriyle konuşmak mı istiyorsun? Bir kardeşini ara.",
                "Bir bildirim mi çekti seni? Önce ona bak, sonra çık.",
                "El alışkanlıkla mı uzandı? Fark ettin; bu bile bir kazanç.",
                "İş için mi açıyorsun? O zaman iş bitince çık; söz mü?")
            val mine = own.indices.filter { tr and (1 shl it) != 0 }
            return if (mine.isNotEmpty() && Math.random() < 0.5) own[mine.random()] else QUESTIONS.random()
        }

        /** Durup düşündüren sorular */
        val QUESTIONS = listOf(
            "Gerçekten işin var mı, yoksa el alışkanlıkla mı uzandı?",
            "Telefonu eline alırken aslında ne arıyordun?",
            "Beş dakika sonra bu kararından memnun olacak mısın?",
            "Az önce ne yapıyordun? Belki ona dönmek daha hayırlı.",
            "Canın mı sıkıldı, işin mi var? İkisi de olur; yeter ki bil.",
            "Bunu açmasan ne kaybedersin?",
            "Şu an seni bekleyen daha güzel bir iş var mı?",
            "Kalbin şu an neye ihtiyaç duyuyor: ekrana mı, sükûnete mi?",
            "Bu vakit sana emanet. Nereye harcamak istersin?",
            "Açtıktan sonra ne yapacağını biliyor musun?"
        )
        /** Vazgeçince: vakarlı ama samimi, biraz da tebessüm ettiren */
        val LEAVE = listOf(
            "Allah bereket versin. Vaktine sahip çıktın.",
            "Aferin. Bence çok iyi bir tercihti.",
            "Ben de olsam böyle yapardım.",
            "Maşallah, irade sağlam.",
            "Telefon kaybetti, sen kazandın.",
            "Sosyal medya bir şey kaçırmadı; sen de kaçırmadın.",
            "Nefis şaşırdı, sen gülümse.",
            "Güzel. Şimdi bir bardak su iç, bir de dua et.",
            "Boşa gitmeyen her dakika hayra yazılır inşallah.",
            "Vazgeçmek de bir ibadet: vakti korumak.",
            "Helal olsun. Bu kararın tadı o videolardan uzun sürer.",
            "Seni tebrik ediyorum; bu kolay değildi."
        )
    }
}
