package com.humam.sade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Günün hikâyesi (gün sonu raporu). İlk ekran kısa: bir sayı, en çok üç cümle, tek öneri; telefonun ayrıntısı burada yazılmaz, Muhasebe'de açılır.
 * Dokundukça gelen sayfalar yalnız işaretlenecek şeyler: namaz, günün amelleri ve yarının niyeti. Hepsi telefondaki verilerden.
 */
class StoryActivity : BaseActivity() {
    private class Slide(val tone: Int, val kicker: String, val big: String, val text: String, val extra: ((LinearLayout) -> Unit)? = null)

    private val slides = ArrayList<Slide>()
    private var i = 0
    private lateinit var bars: LinearLayout
    private lateinit var holder: FrameLayout

    /** 0 = bugün, 1 = dün */
    private var off = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Yol.init(this)
        off = intent.getIntExtra(OFF, -1).takeIf { it >= 0 } ?: run {
            // gün içinde açınca dünün (tamamlanmış günün) hikâyesi; hikâye saatinden sonra bugünün
            val c = java.util.Calendar.getInstance(); val m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
            if (Koc.kapanis(m)) 0 else 1
        }
        runCatching { build() }
        if (slides.isEmpty()) slides += Slide(Look.SWATCH[1].second, "BUGÜN", "Henüz veri yok", "Kullanım erişimi izni açıkken gün boyunca veriler birikir.")
        val root = FrameLayout(this).apply { rootBg() }
        holder = FrameLayout(this)
        root.addView(holder, FrameLayout.LayoutParams(-1, -1))
        bars = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(14), dp(14), dp(14), 0) }
        root.addView(bars, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        // hangi günün hikâyesi: her zaman görünür
        val cal = java.util.Calendar.getInstance().apply { time = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(Gun.key(off)) ?: time }
        val dateTxt = java.text.SimpleDateFormat("d MMMM EEEE", Dil.yerel).format(cal.time)
        root.addView(label((if (off == 0) "Bugün · " else "Dün · ") + dateTxt, 13f, Look.gray).apply { setPadding(dp(18), dp(30), 0, 0) },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        // gün değiştir
        root.addView(label(if (off == 0) "dün  ›" else "bugün  ›", 13f, Look.accent).apply {
            setPadding(dp(18), dp(10), dp(18), dp(18))
            setOnClickListener { startActivity(Intent(this@StoryActivity, StoryActivity::class.java).putExtra(OFF, 1 - off)); finish() }
        }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        root.addView(label("✕", 22f, Look.gray).apply { setPadding(dp(18), dp(28), dp(18), dp(10)); setOnClickListener { finish() } },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))
        // sağa dokun: ileri, sola dokun: geri
        root.setOnTouchListener { v, e ->
            if (e.action == android.view.MotionEvent.ACTION_UP && !(ozetli && i == 0)) { if (e.x < v.width * 0.3f) show(i - 1) else show(i + 1) }
            true
        }
        setContentView(root)
        show(0)
    }

    /** İlk ekran gün özeti mi: orada dokunmak sayfa çevirmez, ayrıntılar isteyene */
    private var ozetli = false
    /** Günü tamamlama sayfalarının ilki (ondan öncekiler özet ve hikâye) */
    private var tamam = 1
    private var x0 = 0f; private var y0 = 0f
    /** Yana kaydırma: ileri, geri. Düğmelerin üstünden başlasa da çalışır */
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) { x0 = e.x; y0 = e.y }
        if (e.actionMasked == android.view.MotionEvent.ACTION_UP) { val dx = e.x - x0; if (Math.abs(dx) > dp(56) && Math.abs(dx) > Math.abs(e.y - y0) * 1.5f) {
            val x = android.view.MotionEvent.obtain(e).apply { action = android.view.MotionEvent.ACTION_CANCEL }; super.dispatchTouchEvent(x); x.recycle(); if (dx < 0) show(i + 1) else if (i > 0) show(i - 1); return true } }
        return super.dispatchTouchEvent(e)
    }
    private fun show(n: Int) {
        if (n >= slides.size) { finish(); return }
        i = n.coerceAtLeast(0)
        bars.removeAllViews(); bars.visibility = if (ozetli && i == 0) View.INVISIBLE else View.VISIBLE
        slides.indices.forEach { k ->
            bars.addView(View(this).apply { setBackgroundColor(if (k <= i) Look.fg else Look.dim) },
                LinearLayout.LayoutParams(0, dp(3), 1f).apply { if (k < slides.size - 1) rightMargin = dp(4) })
        }
        val s = slides[i]
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(30), dp(70), dp(30), dp(50))
            background = tintBg(s.tone, 0, force = true)
        }
        col.addView(label(s.kicker, 13f, Look.textFor(s.tone)).apply { letterSpacing = 0.18f })
        if (s.big.isNotEmpty()) col.addView(label(s.big, 46f, Look.fg).apply { typeface = Look.thin; setPadding(0, dp(10), 0, dp(6)) })
        col.addView(label(s.text, 22f, Look.fg).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(8), 0, 0) })
        s.extra?.invoke(col)
        if (i == slides.size - 1 && s.extra == null && !(ozetli && i == 0)) col.addView(label("Kapat", 18f, Look.gray).apply { setPadding(0, dp(30), 0, 0) })
        else if (i == 0 && !ozetli) col.addView(label("dokundukça devam eder  ›", 13f, Look.gray).apply { setPadding(0, dp(30), 0, 0) })
        holder.removeAllViews()
        holder.addView(col, FrameLayout.LayoutParams(-1, -1))
        col.alpha = 0f; col.animate().alpha(1f).setDuration(220).start()
    }

    // ---------------------------------------------------------------- sayfalar

    private fun c(k: Int) = Look.SWATCH[k].second
    private fun build() {
        val yk = Gun.key(off)
        val o = Yol.day(yk)

        // 1 · açılış
        val oz = GunSonu.ozet(this, off)
        if (oz != null) { ozetli = true; ozetSayfasi(oz) } else slides += Slide(c(1), if (off == 0) "BUGÜNÜN HİKÂYESİ" else "DÜNÜN HİKÂYESİ", "",
            if (off == 0) Hitap.fmt("Gün bitmeden bakalım{,h}: bugün nasıl geçti?") else Hitap.fmt("Günaydın{,h}. Dün nasıl geçti, birlikte bakalım; eksik kalan varsa burada tamamlarız."))

        // günün aynası: sola kaydırdıkça bir sayı, bir cümle
        if (oz != null) runCatching { val d = Gunluk.range(this, off, 1).firstOrNull(); GunHikaye.laflar(GunHikaye.veri(oz, d), Gun.key(off).toInt()).forEachIndexed { n, l -> slides += Slide(c(intArrayOf(3, 6, 4, 2)[n % 4]), l.ust, l.buyuk, l.soz) } }
        tamam = slides.size

        // 7 · namaz: her vakit için açıkça "Kıldım" / "Kılamadım"
        if (Db.featYol && Yol.on("namaz") && Mazeret.count(o) < 5) {
            val farz = (0..4).count { o.optBoolean("f$it") }
            slides += Slide(c(0), "NAMAZ", "$farz / 5",
                if (farz == 5) "Beş vakit tam. Allah kabul etsin."
                else "Her vaktin yanında durumu yazıyor. Kıldıysan \"Kıldım\"a bas; kılamadıysan \"Kılamadım\" de, kazaya yazılır. Yanlış bastıysan öbürüne bas, düzelir.") { col ->
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, 0) }
                for (v in 0..4) if (Ahiret.vakitOn(v) && !o.optBoolean("m$v")) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
                    val st = label("", 16f, Look.fg)
                    lateinit var yes: TextView; lateinit var no: TextView
                    fun paint() {
                        val d = Yol.day(yk)
                        val kil = d.optBoolean("f$v"); val kz = d.optBoolean("q$v")
                        st.text = VAKIT[v] + "\n" + when { kil -> "kılındı ✓"; kz -> "kazaya kaldı"; else -> "işaretlenmedi" }
                        st.setTextColor(if (kil) Look.fg else Look.gray)
                        yes.alpha = if (kil) 1f else 0.55f; no.alpha = if (kz && !kil) 1f else 0.55f
                    }
                    yes = chip("Kıldım") { _ ->
                        val d = Yol.day(yk)
                        if (d.optBoolean("q$v")) Yol.unKaza(yk, v) else Yol.edit(yk) { it.put("f$v", true) }
                        buzz(); paint()
                    }
                    no = chip("Kılamadım") { _ ->
                        val d = Yol.day(yk)
                        Yol.edit(yk) { it.remove("f$v"); if (!d.optBoolean("q$v")) it.put("q$v", true) }
                        if (!d.optBoolean("q$v")) Db.setFlagInt("kaza", Db.flagInt("kaza") + 1)
                        buzz(); paint()
                    }
                    row.addView(st, LinearLayout.LayoutParams(0, -2, 1f)); row.addView(yes); row.addView(no)
                    paint(); box.addView(row)
                }
                col.addView(box)
            }
            // kaza borcu: kıldıkça düş, yanlışsa geri al
            val kaza = Db.flagInt("kaza")
            if (kaza > 0 && Yol.kazaGor) slides += Slide(c(0), "KAZA", "$kaza", "Kaza borcun bu kadar vakit. Bir kaza namazı kıldıysan \"Bir kaza kıldım\" de; yanlış bastıysan \"Geri al\".") { col ->
                lateinit var t: TextView
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
                row.addView(chip("Bir kaza kıldım") { _ -> Db.setFlagInt("kaza", (Db.flagInt("kaza") - 1).coerceAtLeast(0)); t.text = "Kalan: ${Db.flagInt("kaza")} vakit"; buzz() })
                row.addView(chip("Geri al") { _ -> Db.setFlagInt("kaza", Db.flagInt("kaza") + 1); t.text = "Kalan: ${Db.flagInt("kaza")} vakit"; buzz() })
                t = label("Kalan: $kaza vakit", 16f, Look.gray).apply { setPadding(0, dp(10), 0, 0) }
                col.addView(row); col.addView(t)
            }
        }

        // 8 · Ahiret Yolum: planladıkların; yapılan ✓, yapılmayanı buradan işaretle
        if (Db.featYol) {
            class Item(val name: String, val done: () -> Boolean, val set: (Boolean) -> Unit, val detail: () -> String)
            fun num(key: String, goal: Int, unit: String) = Item("", { Yol.day(yk).optInt(key) >= goal }, { on ->
                Yol.edit(yk) { d ->
                    if (on) { d.put("${key}_prev", d.optInt(key)); d.put(key, maxOf(goal, d.optInt(key))) }
                    else d.put(key, d.optInt("${key}_prev").coerceAtMost(goal - 1).coerceAtLeast(0))
                }
            }, { "${Yol.day(yk).optInt(key)} / $goal $unit" })
            fun flag(key: String) = Item("", { Yol.day(yk).optBoolean(key) }, { on -> Yol.edit(yk) { d -> if (on) d.put(key, true) else d.remove(key) } }, { "" })
            val items = ArrayList<Pair<String, Item>>()
            if (Yol.on("kuran")) items += "Kur'an" to num("kuran", Yol.kuranGoal, "sayfa")
            if (Yol.on("meal")) items += "Meal" to num("meal", Yol.mealGoal, "sayfa")
            items += "Dua" to flag("dua")
            if (Yol.on("hadis")) items += "Günün hadisi" to flag("hadis")
            if (Yol.on("kitap")) items += "Kitap" to num("kitap", Yol.kitapGoal, "sayfa")
            if (Yol.on("arapca")) items += "Günün Arapçası" to flag("arapca")
            if (Yol.on("ezber")) items += "Ezber tekrarı" to flag("ezber")
            val doneN = items.count { it.second.done() }
            slides += Slide(c(2), if (off == 0) "BUGÜN YAPTIKLARIN" else "DÜN YAPTIKLARIN", "$doneN / ${items.size}",
                "Planındakiler aşağıda. Yaptıysan ama işaretlemeyi unuttuysan \"Yaptım\"a bas; yanlışsa \"Yapmadım\".") { col ->
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, 0) }
                for ((nm, it) in items) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5)) }
                    val st = label("", 16f, Look.fg)
                    lateinit var yes: TextView; lateinit var no: TextView
                    fun paint() {
                        val d = it.done()
                        st.text = nm + "\n" + (if (d) "yapıldı ✓" else "yapılmadı") + it.detail().let { x -> if (x.isNotEmpty()) "  · $x" else "" }
                        st.setTextColor(if (d) Look.fg else Look.gray)
                        yes.alpha = if (d) 1f else 0.55f; no.alpha = if (d) 0.55f else 1f
                    }
                    yes = chip("Yaptım") { _ -> if (!it.done()) it.set(true); buzz(); paint() }
                    no = chip("Yapmadım") { _ -> if (it.done()) it.set(false); buzz(); paint() }
                    row.addView(st, LinearLayout.LayoutParams(0, -2, 1f)); row.addView(yes); row.addView(no)
                    paint(); box.addView(row)
                }
                col.addView(box)
            }
        }

        // 11 · niyet: seçili olan görünür, değiştirilebilir
        val niyet = listOf("Daha erken yatmak", "Güne telefonsuz başlamak", "Sosyal medyayı yarıya indirmek", "Bir kardeşimin halini sormak", "Kur'an'a sabah başlamak")
        val nKey = Gun.key(if (off == 0) -1 else 0)
        // tek kaynak: Ahiret Yolum'daki günün niyeti (eski kayıt yedek olarak okunur)
        val curNiyet = Yol.niyet(Yol.day(nKey)).ifEmpty { null }
            ?: Db.flagStr("niyetYarin").split('|').takeIf { it.size == 2 && it[0] == nKey }?.get(1)
        val setNiyet = { t: String -> Yol.edit(nKey) { it.put("niyet", t); it.remove("niyetOk") }; Db.setFlagStr("niyetYarin", "$nKey|$t") }
        slides += Slide(c(5), if (off == 0) "YARIN" else "BUGÜN", "", (Smart.myWhy().takeIf { it.isNotEmpty() }?.let { "Kendi sözün: “$it”\n\n" } ?: "") +
            (if (curNiyet != null) "Niyetin: $curNiyet. İstersen değiştir." else if (off == 0) "Yarın için tek bir niyet seç; sabah sana hatırlatayım." else "Bugün için tek bir niyet seç.")) { col ->
            val chips = ArrayList<TextView>()
            var ownChip: TextView? = null
            for (t in niyet) {
                val ch = chip((if (t == curNiyet) "●  " else "○  ") + t) { b ->
                    setNiyet(t); buzz()
                    chips.forEach { x -> x.text = "○  " + x.tag }
                    ownChip?.text = "✎  Kendim yazayım"
                    b.text = "●  $t"; toast("Niyet: $t · inşallah")
                }.apply { tag = t; (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(8) }
                chips += ch; col.addView(ch)
            }
            val own = curNiyet?.takeIf { it !in niyet }
            ownChip = chip(if (own != null) "●  $own" else "✎  Kendim yazayım") { b ->
                ask("Niyetin", own ?: "") { t ->
                    val v = t.trim(); if (v.isEmpty()) return@ask
                    setNiyet(v); buzz()
                    chips.forEach { x -> x.text = "○  " + x.tag }
                    b.text = "●  $v"; toast("Niyet: $v · inşallah")
                }
            }.apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(8) }
            col.addView(ownChip)
        }
        if (off == 0) Db.setFlagStr("storySeen", Db.today()) else Db.setFlagStr("storySeenPrev", Gun.key(1))
    }

    /** Gün özeti: bir sayı, en çok üç cümle, yarın için en çok bir öneri; gerisi "Ayrıntılar"da */
    private fun ozetSayfasi(o: GunSonu.Ozet) {
        slides += Slide(c(1), if (off == 0) "BUGÜN TELEFONDA" else "DÜN TELEFONDA", GunSonu.dur(o.dk), GunSonu.cumleler(o, off).joinToString("\n")) { col ->
            runCatching { GunSonu.oneri(this, o, off) }.getOrNull()?.let { x -> col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = KartPage.round(this@StoryActivity, 18, Look.card, Look.accent); setPadding(dp(18), dp(14), dp(18), dp(14))
                addView(label(x.soru, 18f, Look.fg).apply { setLineSpacing(0f, 1.25f); setPadding(0, 0, 0, dp(12)) }); val kart = this
                fun bitti(t: String) { kart.removeAllViews(); kart.addView(label(t, 17f, Look.gray)) }
                addView(LinearLayout(this@StoryActivity).apply { addView(chip(x.evet) { x.yap(this@StoryActivity); GunSonu.sustur(x.k, 5); buzz(); bitti("Tamam. Hayırlı olsun.") }); addView(chip("Şimdi değil") { GunSonu.sustur(x.k); buzz(); bitti("Peki, böyle kalsın.") }) })
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) }) }
            fun bag(t: String, f: () -> Unit) = col.addView(label(t, 16f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setOnClickListener { buzz(); f() } }, LinearLayout.LayoutParams(-1, -2))
            // haritadan tek cümle: yalnız gerçekten büyüyen köşe varsa
            val hr = label("", 17f, Look.gray).apply { visibility = View.GONE; setLineSpacing(0f, 1.25f); setPadding(0, dp(18), 0, 0) }; col.addView(hr)
            Gelisim.buyuyen(this) { ad -> if (!isFinishing) { hr.text = "Son 4 haftada en çok $ad köşen büyüdü."; hr.visibility = View.VISIBLE } }
            col.addView(View(this), LinearLayout.LayoutParams(1, dp(14)))
            val g = Yol.day(Gun.key(off)); val eksik = if (Db.featYol && Yol.on("namaz")) (0..4).count { Ahiret.vakitOn(it) && !g.optBoolean("m$it") && !g.optBoolean("f$it") && !g.optBoolean("q$it") } else 0
            if (eksik > 0 && off == 1) slides.indexOfFirst { it.kicker == "NAMAZ" }.takeIf { it > 0 }?.let { n -> bag("$eksik vakit namaz işaretlenmedi  ›") { show(n) } }
            if (Db.featYol && off == 0) bag("Bahçem bugün  ›") { Avlu.ac(this, "gunsonu") }
            bag("Muhasebeye bak  ›") { startActivity(Intent(this, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, 0).putExtra(MuhasebeActivity.EXTRA_OFF, off)) }
            if (slides.size > tamam && !(eksik > 0 && off == 1)) bag(if (slides.size == tamam + 1) (if (off == 0) "Yarın için niyet et  ›" else "Bugün için niyet et  ›") else "Günü tamamla  ›") { show(tamam) }
            bag("Kapat") { finish() }
            if (tamam > 1) col.addView(label("Kaydır: günün hikâyesi  ›", 14f, Look.gray).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setOnClickListener { buzz(); show(1) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    private val VAKIT = arrayOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")

    /** Hikâyede dokunulabilir düğme (sayfa geçişini tetiklemez) */
    private fun chip(t: String, onClick: (TextView) -> Unit): TextView = label(t, 16f, Look.fg).apply {
        background = cardBg(20); setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) }
        setOnClickListener { onClick(this) }
    }

    companion object {
        const val OFF = "off"
        fun open(ctx: Context) = ctx.startActivity(Intent(ctx, StoryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
