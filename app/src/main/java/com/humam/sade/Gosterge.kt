package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Göstergeler: Muhasebe'deki kutucuklar; Bugün, Görevler, Ahiret Yolum ve Kartlar'a da eklenebilir.
 * Her sayfa: kendi bölümleri + eklenen göstergeler, tek sırada. Gizle/göster, sırala, ekle, değiştir, ayarla.
 * Yarım genişlikteki göstergeler yan yana ikişer durur.
 */
object Gosterge {
    private val tr = Locale("tr")

    // ---------------------------------------------------------------- katalog

    class Tip(val id: String, val name: String, val group: String, val half: Boolean, val period: Boolean = true)

    val TIPS = listOf(
        Tip("gelisim", "Gelişim haritası", "Muhasebe", false, false),
        Tip("oneriler", "Öneriler", "Muhasebe", false, false),
        Tip("ozet", "Toplam süre", "Telefon", true),
        Tip("carpici", "Böyle giderse", "Telefon", false, false),
        Tip("gunler", "Günler grafiği", "Telefon", false),
        Tip("kategori", "Nereye gitti", "Telefon", true),
        Tip("reels", "Reels, Shorts", "Telefon", true),
        Tip("gece", "Uyku saatinde", "Telefon", true),
        Tip("uygulama", "Uygulamalara göre", "Telefon", false),
        Tip("encok", "En çok kullanılanlar", "Telefon", false),
        Tip("saat", "Günün saatleri", "Telefon", false),
        Tip("kilit", "Kilit açma ve açılışlar", "Telefon", true),
        Tip("dikkat", "Dikkat isteyenler", "Telefon", false),
        Tip("takas", "Takas", "Telefon", true),
        Tip("bekleme", "Bekleme ekranı", "Bekleme ve plan", true),
        Tip("esnetme", "Esnetmeler", "Bekleme ve plan", true),
        Tip("niyet", "Niyetler ve iş uygulamaları", "Bekleme ve plan", false),
        Tip("yol", "Ahiret Yolum istikrarı", "Ahiret Yolum", true),
        Tip("ogrenme", "Öğrenme", "Öğrenme", true),
        Tip("kartlar", "Bugünkü kartlar", "Öğrenme", true, false))
    fun tip(id: String) = TIPS.firstOrNull { it.id == id }
    val PERIODS = listOf(1 to "Bugün", 7 to "7 gün", 30 to "30 gün")
    fun periodName(len: Int) = PERIODS.firstOrNull { it.first == len }?.second ?: "$len gün"

    // ---------------------------------------------------------------- veri

    class Agg(val days: List<Gunluk.Day>) {
        val data = days.filter { !it.empty }
        val total = days.sumOf { it.total }
        val unlocks = days.sumOf { it.unlocks }
        val perApp = HashMap<String, Long>().apply { days.forEach { d -> d.perApp.forEach { (k, v) -> put(k, (get(k) ?: 0L) + v) } } }
        val opens = HashMap<String, Int>().apply { days.forEach { d -> d.opens.forEach { (k, v) -> put(k, (get(k) ?: 0) + v) } } }
        val hours = LongArray(24).apply { days.forEach { d -> for (i in 0 until 24) this[i] += d.hours[i] } }
        val kindHours = HashMap<Int, LongArray>().apply { days.forEach { d -> d.kindHours.forEach { (k, h) -> val a = getOrPut(k) { LongArray(24) }; for (i in 0 until 24) a[i] += h[i] } } }
        val full = data.filter { it.back != 0 }.ifEmpty { data }
        val avg = if (full.isEmpty()) 0L else full.sumOf { it.total } / full.size
        fun log(k: String) = days.sumOf { it.log.optInt(k) }
    }

    class Data(val cur: Agg, val prev: Agg, val dataDays: Int, val len: Int, val off: Int, val advice: List<Advice.Suggestion>, val at: Long = System.currentTimeMillis())

    fun compute(ctx: Context, len: Int, off: Int): Data {
        val cur = Agg(Gunluk.range(ctx, off * len, len))
        val prev = Agg(Gunluk.range(ctx, (off + 1) * len, if (len == 1) 7 else len))
        val adv = if (off == 0) runCatching { Advice.suggestions(ctx) }.getOrDefault(emptyList()) else emptyList()
        return Data(cur, prev, Gunluk.dataDays(ctx), len, off, adv)
    }

    /** Diğer sayfalar için önbellek: son hesap hemen gösterilir, eskiyse arka planda yenilenir */
    private val cache = HashMap<Int, Data>()
    private val loading = HashSet<Int>()
    fun cached(ctx: Context, len: Int, onReady: () -> Unit): Data? {
        val d = synchronized(cache) { cache[len] }
        if ((d == null || System.currentTimeMillis() - d.at > 60_000) && synchronized(loading) { loading.add(len) }) {
            val app = ctx.applicationContext
            Thread {
                val n = runCatching { compute(app, len, 0) }.getOrNull()
                synchronized(cache) { if (n != null) cache[len] = n }
                synchronized(loading) { loading.remove(len) }
                if (n != null) android.os.Handler(android.os.Looper.getMainLooper()).post(onReady)
            }.start()
        }
        return d
    }
    fun invalidate() = synchronized(cache) { cache.clear() }

    // ---------------------------------------------------------------- sayfa düzeni

    /** Bir sayfaya eklenmiş gösterge: tür, dönem, yarım mı */
    class Inst(val id: String, var tip: String, var len: Int, var half: Boolean)

    /** Yeni varsayılan düzen geçerli mi: yeni kurulum ya da o sayfada "Varsayılana dön" denmiş */
    fun yeniDuzen(sayfa: String) = Db.flagStr("duzen") == "yeni" || Db.flag("dz_$sayfa")
    /** Kişi eklemeden hazır gelen gösterge: Bugün'de uygulamalara göre halka */
    private fun hazir(page: String) = if (page == "bugun" && Db.flagStr("gl_$page").isEmpty() && yeniDuzen(page)) listOf("w1") else emptyList()
    /** "-": hepsi bilerek kaldırılmış */
    fun insts(page: String): List<Inst> = Db.flagStr("gl_$page").split("|").filter { it.isNotEmpty() && it != "-" }.ifEmpty { hazir(page) }.mapNotNull { id ->
        Db.flagStr("gc_${page}_$id").ifEmpty { if (id in hazir(page)) "uygulama:1:0" else "" }.split(":").takeIf { it.size == 3 }?.let { Inst(id, it[0], it[1].toIntOrNull() ?: 1, it[2] == "1") }
    }
    fun inst(page: String, id: String) = insts(page).firstOrNull { it.id == id }
    fun saveInst(page: String, i: Inst) = Db.setFlagStr("gc_${page}_${i.id}", "${i.tip}:${i.len}:${if (i.half) 1 else 0}")
    fun addInst(page: String, tip: String, len: Int, half: Boolean): Inst {
        val var_ = insts(page); var_.forEach { saveInst(page, it) }; val ids = var_.map { it.id }
        var n = 1; while ("w$n" in ids) n++
        val i = Inst("w$n", tip, len, half); saveInst(page, i)
        Db.setFlagStr("gl_$page", (ids + i.id).joinToString("|"))
        return i
    }
    fun removeInst(page: String, id: String) = insts(page).let { l -> l.forEach { saveInst(page, it) }; Db.setFlagStr("gl_$page", l.map { it.id }.filter { it != id }.joinToString("|").ifEmpty { "-" }) }

    fun hidden(key: String, def: Set<String> = emptySet()): Set<String> =
        if (!Db.flag("${key}Hs")) def else Db.flagStr("${key}H").split("|").filter { it.isNotEmpty() }.toSet()
    fun setHidden(key: String, s: Set<String>) { Db.setFlagStr("${key}H", s.joinToString("|")); Db.setFlag("${key}Hs", true) }

    /** Sayfanın tam sırası (kendi bölümleri + eklenen göstergeler) */
    fun order(key: String, page: String, natives: List<String>): List<String> = Sirala.order(key, natives + insts(page).map { it.id })

    /** Görünen sıra */
    fun visible(key: String, page: String, natives: List<String>, defHidden: Set<String> = emptySet()): List<String> =
        order(key, page, natives).filter { it !in hidden(key, defHidden) }

    // ---------------------------------------------------------------- düzenleyici

    /**
     * Düzenle penceresi: her satırda işaret (göster/gizle), ≡ (sürükle), göstergelerde ⚙ (dönem, boyut, değiştir) ve ✕.
     * Altta "+ Gösterge ekle" ve "Varsayılana dön". page null: sayfa gösterge almaz (yalnız sırala/gizle).
     */
    fun editor(a: Activity, title: String, key: String, page: String?, natives: List<Pair<String, String>>, defHidden: Set<String>, lifted: String? = null, onDone: () -> Unit) {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(16), a.dp(4), a.dp(16), a.dp(8)) }
        col.addView(a.label("İşaret: göster ya da gizle. ≡ satırına basılı tutup kaydır: sırala." + if (page != null) " ⚙: göstergenin dönemi, boyutu, türü." else "", 13f, Look.gray).apply { setPadding(a.dp(4), 0, 0, a.dp(10)); setLineSpacing(0f, 1.15f) })
        val rows = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        col.addView(rows)
        val hid = hidden(key, defHidden).toMutableSet()
        val names = natives.toMap().toMutableMap()
        if (page != null) insts(page).forEach { names[it.id] = instName(it) }
        var dragging: View? = null
        var dlg: AlertDialog? = null
        fun rowBg(hot: Boolean) = GradientDrawable().apply { cornerRadius = a.dp(14).toFloat(); setColor(Look.card); setStroke(a.dp(if (hot) 2 else 1), if (hot) Look.accent else Look.dim) }
        fun build(id: String): View = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(a.dp(6), a.dp(6), a.dp(10), a.dp(6)); tag = id; background = rowBg(id == lifted)
            val cb = CheckBox(a).apply {
                isChecked = id !in hid; buttonTintList = android.content.res.ColorStateList.valueOf(Look.accent)
                setOnCheckedChangeListener { _, v -> if (v) hid -= id else hid += id; this@apply.parent?.let { (it as View).alpha = if (v) 1f else 0.5f } }
            }
            addView(cb)
            alpha = if (id in hid) 0.5f else 1f
            addView(a.label(names[id] ?: id, 15.5f).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, -2, 1f))
            if (page != null && id.startsWith("w") && natives.none { it.first == id }) {
                addView(a.label("⚙", 18f, Look.gray).apply { setPadding(a.dp(10), a.dp(8), a.dp(6), a.dp(8)); setOnClickListener {
                    a.buzz(); configure(a, page, id) { dlg?.dismiss(); onDone(); editor(a, title, key, page, natives, defHidden, null, onDone) } } })
                addView(a.label("✕", 16f, Look.gray).apply { setPadding(a.dp(8), a.dp(8), a.dp(6), a.dp(8)); setOnClickListener {
                    a.buzz(); removeInst(page, id); rows.removeView(this@apply.parent as View) } })
            }
            addView(a.label("≡", 22f, Look.gray).apply { setPadding(a.dp(10), a.dp(4), a.dp(2), a.dp(4)) })
            setOnLongClickListener { v ->
                a.buzz(); dragging = v
                v.startDragAndDrop(ClipData.newPlainText("s", id), View.DragShadowBuilder(v), v, 0); v.alpha = 0.25f; true
            }
            setOnDragListener { target, e ->
                val d = dragging ?: return@setOnDragListener e.action == DragEvent.ACTION_DRAG_STARTED
                when (e.action) {
                    DragEvent.ACTION_DRAG_ENTERED -> if (target !== d) { val to = rows.indexOfChild(target); rows.removeView(d); rows.addView(d, to); a.buzz() }
                    DragEvent.ACTION_DRAG_ENDED -> { d.alpha = if ((d.tag as String) in hid) 0.5f else 1f; dragging = null }
                }
                true
            }
        }
        val all = Sirala.order(key, natives.map { it.first } + (page?.let { insts(it).map { i -> i.id } } ?: emptyList()))
        for (id in all) rows.addView(build(id), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = a.dp(7) })
        fun save() {
            val ids = (0 until rows.childCount).map { rows.getChildAt(it).tag as String }
            Sirala.save(key, ids); setHidden(key, hid.filter { it in ids || natives.any { n -> n.first == it } }.toSet())
        }
        if (page != null) col.addView(a.label("+  Gösterge ekle", 16f, Look.accent).apply {
            setPadding(a.dp(4), a.dp(12), 0, a.dp(6))
            setOnClickListener { a.buzz(); save(); dlg?.dismiss(); add(a, page, key) { onDone(); editor(a, title, key, page, natives, defHidden, null, onDone) } }
        })
        col.addView(a.label("Varsayılana dön", 14f, Look.gray).apply {
            setPadding(a.dp(4), a.dp(10), 0, a.dp(4))
            setOnClickListener {
                a.buzz(); Pencere(a).setTitle("Varsayılana dönülsün mü?").setMessage("Sıra ve görünürlük ilk hâline döner; eklediğin göstergeler kaldırılır.")
                    .setNegativeButton("Vazgeç", null).setPositiveButton("Dön") { _, _ ->
                        Db.setFlagStr(key, ""); Db.setFlag("${key}Hs", false); Db.setFlag("dz_$key", true); if (page != null) { Db.setFlag("dz_$page", true); Db.setFlagStr("gl_$page", ""); Db.setFlagStr("gc_${page}_w1", "") }; dlg?.dismiss(); onDone()
                    }.show()
            }
        })
        dlg = Pencere(a).setTitle(title).setView(ScrollView(a).apply { addView(col) })
            .setNegativeButton("Vazgeç", null).setPositiveButton("Bitti") { _, _ -> save(); onDone() }.show()
    }

    fun instName(i: Inst) = (tip(i.tip)?.name ?: i.tip) + (if (tip(i.tip)?.period != false) " · ${periodName(i.len).lowercase(tr)}" else "") + if (i.half) " · yarım" else ""

    /** Gösterge ekle: gruplu katalog → dönem → boyut */
    fun add(a: Activity, page: String, key: String, onDone: () -> Unit) {
        val groups = TIPS.groupBy { it.group }
        val flat = groups.flatMap { (g, l) -> l.map { g to it } }
        a.choose("Gösterge ekle", flat.map { (g, t) -> "$g · ${t.name}" }) { w ->
            val t = flat[w].second
            fun finish(len: Int) {
                if (t.half) a.choose("Boyut", listOf("Tam genişlik", "Yarım (yan yana iki tane)")) { s -> addInst(page, t.id, len, s == 1); onDone() }
                else { addInst(page, t.id, len, false); onDone() }
            }
            if (t.period) a.choose("${t.name} · hangi dönem?", PERIODS.map { it.second }) { p -> finish(PERIODS[p].first) } else finish(1)
        }
    }

    /** ⚙: dönem, boyut, türü değiştir, kaldır */
    fun configure(a: Activity, page: String, id: String, onDone: () -> Unit) {
        val i = inst(page, id) ?: return
        val t = tip(i.tip)
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        if (t?.period != false) opts += "Dönem: ${periodName(i.len)}" to { a.choose("Dönem", PERIODS.map { it.second }) { p -> i.len = PERIODS[p].first; saveInst(page, i); onDone() } }
        if (t?.half == true) opts += (if (i.half) "Boyut: yarım › tam yap" else "Boyut: tam › yarım yap") to { i.half = !i.half; saveInst(page, i); onDone() }
        opts += "Başka bir göstergeyle değiştir" to {
            a.choose("Hangi gösterge?", TIPS.map { "${it.group} · ${it.name}" }) { w -> i.tip = TIPS[w].id; if (!TIPS[w].half) i.half = false; saveInst(page, i); onDone() }
        }
        opts += "Kaldır" to { removeInst(page, id); onDone() }
        a.choose(instName(i), opts.map { it.first }) { w -> opts[w].second() }
    }

    /** Sayfa bölümüne basılı tutunca: kısa menü */
    fun pressMenu(a: Activity, name: String, key: String, page: String?, id: String, natives: List<Pair<String, String>>, defHidden: Set<String>, edit: () -> Unit, onDone: () -> Unit) {
        val opts = mutableListOf("Yukarı al", "Aşağı al", "Gizle")
        val isInst = page != null && id.startsWith("w") && natives.none { it.first == id }
        if (isInst) opts += "Ayarla (dönem, boyut, tür)"
        opts += "Düzenle…"
        a.choose(name, opts) { w ->
            when (opts[w]) {
                "Yukarı al", "Aşağı al" -> {
                    val l = Sirala.order(key, natives.map { it.first } + (page?.let { insts(it).map { i -> i.id } } ?: emptyList())).toMutableList()
                    val hid = hidden(key, defHidden); val vis = l.filter { it !in hid }; val k = vis.indexOf(id); val j = if (w == 0) k - 1 else k + 1
                    if (j in vis.indices) { val x = l.indexOf(id); val y = l.indexOf(vis[j]); l[x] = vis[j]; l[y] = id; Sirala.save(key, l); onDone() }
                }
                "Gizle" -> { setHidden(key, hidden(key, defHidden) + id); a.toast("Gizlendi · Düzenle'den geri açılır"); onDone() }
                "Düzenle…" -> edit()
                else -> configure(a, page!!, id, onDone)
            }
        }
    }

    // ---------------------------------------------------------------- çizim

    /** Gösterge kartı: başlık (ad · dönem) ve ⋯; içerik döner */
    fun frame(a: Activity, parent: LinearLayout, title: String, menu: (() -> Unit)?, top: Int = 22): LinearLayout {
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(top), 0, a.dp(6)) }
        head.addView(a.label(title.uppercase(tr), 12f, Look.gray).apply { letterSpacing = 0.15f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        if (menu != null) {
            head.addView(a.label("⋯", 18f, Look.gray).apply { setPadding(a.dp(14), 0, a.dp(4), 0); setOnClickListener { a.buzz(); menu() } })
            head.setOnLongClickListener { a.buzz(); menu(); true }
        }
        parent.addView(head)
        val c = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.cardBg(16); setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14)) }
        if (menu != null) c.setOnLongClickListener { a.buzz(); menu(); true }
        parent.addView(c, LinearLayout.LayoutParams(-1, -2))
        return c
    }

    /** Sayfaya eklenen göstergeleri çizer; ardışık yarımlar yan yana. ids: görünen sıra içinden gösterge olanlar ardışık gelir */
    fun drawInsts(a: Activity, parent: LinearLayout, page: String, ids: List<String>, menu: (String) -> Unit, refresh: () -> Unit) {
        var i = 0
        while (i < ids.size) {
            val x = inst(page, ids[i]) ?: run { i++; null } ?: continue
            val y = ids.getOrNull(i + 1)?.let { inst(page, it) }
            if (x.half && y != null && y.half) {
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
                parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(14) })
                for ((k, z) in listOf(x, y).withIndex()) {
                    val cell = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
                    row.addView(cell, LinearLayout.LayoutParams(0, -1, 1f).apply { if (k == 0) marginEnd = a.dp(6) else marginStart = a.dp(6) })
                    drawSmall(a, cell, z, refresh) { menu(z.id) }.also { it.setOnClickListener { _ -> a.buzz(); openMuhasebe(a, z) } }
                }
                i += 2; continue
            }
            if (x.half) drawSmall(a, LinearLayout(a).also { parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(14) }) }, x, refresh) { menu(x.id) }.setOnClickListener { a.buzz(); openMuhasebe(a, x) }
            else {
                val c = frame(a, parent, instName(x).substringBefore(" · yarım"), { menu(x.id) })
                val d = if (tip(x.tip)?.period == false) cached(a, 7, refresh) else cached(a, x.len, refresh)
                if (d == null && needsData(x.tip)) c.addView(a.label("Hesaplanıyor…", 14f, Look.dim))
                else runCatching { full(a, c, x.tip, d ?: Data(Agg(emptyList()), Agg(emptyList()), 0, 1, 0, emptyList()), null, refresh) }
            }
            i++
        }
    }

    /** "Böyle giderse": (büyük sayı, açıklaması); en az üç dolu gün ister, küçük kalan sayı yazılmaz */
    fun carpici(ds: List<Gunluk.Day>): List<Pair<String, String>> { if (ds.size < 3) return emptyList(); val n = ds.size; val l = ArrayList<Pair<String, String>>()
        val top = ds.sumOf { it.total } / n; val yil = (top * 365 / 86_400_000L).toInt()
        if (yil >= 5) l += "Yılda $yil tam gün" to "Günde ortalama ${Usage.fmt(top)} telefondasın. Böyle giderse bir yılın $yil günü, gece gündüz, ekranda geçer."
        val kilit = ds.sumOf { it.unlocks } / n
        if (kilit >= 20) l += "Her ${(16 * 60 / kilit).coerceAtLeast(1)} dakikada bir" to "Günde $kilit kez kilit açıyorsun. Uyanık olduğun 16 saate bölünce bu çıkıyor."
        val asim = ds.sumOf { d -> d.perApp.count { (p, ms) -> val lim = Policy.limitOf(p); lim > 0 && ms > lim * 60_000L } }
        if (asim > 0) l += "$asim kez sınır aşımı" to "Son $n günde kendi koyduğun günlük süreleri bu kadar kez geçtin."
        val kisa = ds.sumOf { Reels.adet(it.log) } / n
        if (kisa >= 10) l += "Ayda ${kisa * 30} kısa video" to "Günde ortalama $kisa. Dün izlediklerinden kaçını hatırlıyorsun?"
        val oyala = ds.sumOf { d -> d.kindHours.filterKeys { it == Auto.SOCIAL || it == Auto.VIDEO || it == Auto.GAME }.values.sumOf { it.sum() } } / n / 60_000L; val kitap = (oyala * 365 / 2 / 250).toInt()
        if (kitap >= 3) l += "Yılda $kitap kitap" to "Sosyal medya, video ve oyuna giden sürede yaklaşık bu kadar okunurdu. Sayfası 2 dakikadan, 250 sayfalık kitaplar."
        return l }

    private fun needsData(t: String) = t != "kartlar" && t != "gelisim" && t != "carpici"

    /**
     * Sayfa düzeni: kendi bölümleri (blocks) ve eklenen göstergeler, kişinin sırasıyla.
     * Göstergeye basılı tutunca kısa menü; "Düzenle" penceresi editButton ile.
     */
    fun layout(a: Activity, parent: LinearLayout, key: String, page: String, title: String, blocks: Map<String, () -> Unit>, names: Map<String, String>,
               defHidden: Set<String>, refresh: () -> Unit) {
        val natives = blocks.keys.toList()
        val ids = visible(key, page, natives, defHidden)
        val nat = natives.map { it to (names[it] ?: it) }
        fun menu(id: String) = pressMenu(a, inst(page, id)?.let { instName(it) } ?: names[id] ?: id, key, page, id, nat, defHidden,
            { editor(a, title, key, page, nat, defHidden, id, refresh) }, refresh)
        var i = 0
        while (i < ids.size) {
            val id = ids[i]
            if (id.startsWith("w") && id !in blocks) {
                var j = i; while (j < ids.size && ids[j].startsWith("w") && ids[j] !in blocks) j++
                drawInsts(a, parent, page, ids.subList(i, j), { menu(it) }, refresh)
                i = j; continue
            }
            runCatching { blocks[id]?.invoke() }
            i++
        }
    }

    /** Sağ üstteki "Düzenle" */
    fun editButton(a: Activity, title: String, key: String, page: String?, names: List<Pair<String, String>>, defHidden: Set<String>, refresh: () -> Unit): View =
        a.label("Düzenle", 15f, Look.accent).apply {
            setPadding(a.dp(12), a.dp(10), a.dp(4), a.dp(10))
            setOnClickListener { a.buzz(); editor(a, title, key, page, names, defHidden, null, refresh) }
        }

    private fun openMuhasebe(a: Activity, i: Inst) {
        if (i.tip == "kartlar") { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_REVIEW, true)); return }
        a.startActivity(Intent(a, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, when (i.len) { 1 -> 0; 7 -> 1; else -> 2 }).putExtra(MuhasebeActivity.EXTRA_KUTU, i.tip))
    }

    /** Yarım gösterge: başlık, büyük değer, alt satır */
    fun drawSmall(a: Activity, parent: LinearLayout, i: Inst, refresh: () -> Unit, menu: () -> Unit): View {
        val c = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.cardBg(16); setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12)); minimumHeight = a.dp(116) }
        c.setOnLongClickListener { a.buzz(); menu(); true }
        parent.addView(c, LinearLayout.LayoutParams(-1, -1))
        val t = tip(i.tip)
        c.addView(a.label(((t?.name ?: i.tip).substringBefore(" (")).uppercase(tr), 10.5f, Look.gray).apply { letterSpacing = 0.1f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        if (t?.period != false) c.addView(a.label(periodName(i.len).lowercase(tr), 10.5f, Look.dim))
        val d = cached(a, i.len, refresh)
        if (i.tip == "kartlar") {
            Kart.init(a)
            val due = Kart.dueCards().size; val weak = Kart.weakCards().size
            c.addView(a.label("$due", 30f, if (due > 0) Look.accent else Look.fg).apply { typeface = Look.thin })
            c.addView(a.label(if (due > 0) "kart bekliyor" else "bugünlük bitti", 12f, Look.gray))
            if (weak > 0) c.addView(a.label("$weak bilemediklerim", 12f, Look.red))
            return c
        }
        if (d == null) { c.addView(a.label("…", 26f, Look.dim)); return c }
        val (big, sub) = small(a, i.tip, d)
        if (i.tip == "kategori") {
            val kinds = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.COMM, Auto.BROWSER, Auto.NONE)
            val parts = kinds.mapIndexed { k, kk -> d.cur.perApp.filter { Auto.reportKind(it.key) == kk }.values.sum() to kindColor(kk, k) }.filter { it.first >= 60_000 }
            c.addView(DonutView(a, parts, big, ""), LinearLayout.LayoutParams(-1, a.dp(84)).apply { topMargin = a.dp(4) })
            c.addView(a.label(sub, 11.5f, Look.gray).apply { gravity = Gravity.CENTER })
            return c
        }
        c.addView(a.label(big, 26f).apply { typeface = Look.thin; setPadding(0, a.dp(4), 0, 0); maxLines = 1 })
        c.addView(a.label(sub, 12f, Look.gray).apply { maxLines = 2 })
        return c
    }

    private fun small(a: Activity, t: String, d: Data): Pair<String, String> {
        val cur = d.cur; val prev = d.prev
        fun cmp(x: Long, y: Long): String { if (y <= 0) return ""; val p = ((x - y) * 100 / y).toInt(); return when { p <= -3 -> "%${-p} az ↓"; p >= 3 -> "%$p fazla ↑"; else -> "aynı" } }
        return when (t) {
            "ozet" -> Usage.fmt(cur.total) to (if (d.len == 1) { val b = prev.data.filter { it.back > 0 }; if (b.isEmpty()) "" else "önceki günlere göre " + cmp(cur.total, b.sumOf { Gunluk.untilNow(it) } / b.size) }
                else "günde ${Usage.fmt(cur.avg)}" + (if (prev.data.size >= 3) " · " + cmp(cur.avg, prev.avg) else ""))
            "kategori" -> { val dis = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).sumOf { k -> cur.perApp.filter { Auto.reportKind(it.key) == k }.values.sum() }
                Usage.fmt(cur.total) to (if (cur.total > 0) "%${dis * 100 / cur.total} oyalanma" else "") }
            "reels" -> "${cur.days.sumOf { Reels.adet(it.log) }}" to "video · yaklaşık ${Usage.fmt(cur.days.sumOf { Reels.sureMs(it.log) })}"
            "gece" -> "${cur.days.count { it.log.optInt("gcN") > 0 }}" to "gece · ${cur.log("gcN")} giriş"
            "kilit" -> "${cur.unlocks}" to ("kilit açma" + if (d.len > 1 && cur.data.isNotEmpty()) " · günde ${cur.unlocks / cur.data.size}" else "")
            "bekleme" -> { val c = cur.log("cancel") + cur.log("kapiCancel"); val tot = c + cur.log("open"); (if (tot > 0) "%${c * 100 / tot}" else "—") to "vazgeçme · $tot giriş" }
            "esnetme" -> { val n = cur.log("acil") + cur.log("kapiAcil") + cur.log("loosen") + cur.log("planLoose") + cur.log("ltDevam") + cur.log("nightDevam")
                val p = prev.log("acil") + prev.log("kapiAcil") + prev.log("loosen") + prev.log("planLoose") + prev.log("ltDevam") + prev.log("nightDevam")
                "$n" to ("esnetme" + if (p > 0) " · önceki $p" else "") }
            "yol" -> { val keys = Yol.STREAK_KEYS.filter { Yol.on(it) }; val n = cur.days.size
                val done = cur.days.sumOf { d0 -> keys.count { Yol.met(it, d0.yol) == true } }; val all = cur.days.sumOf { d0 -> keys.count { Yol.met(it, d0.yol) != null } }
                (if (all > 0) "%${done * 100 / all}" else "—") to "hedefler tutuldu" }
            "ogrenme" -> "${cur.log("kart") + cur.log("kartSerbest")}" to "kart tekrarı · ${cur.days.sumOf { it.yol.optInt("kuran") + it.yol.optInt("kitap") }} sayfa"
            "takas" -> { val m = (cur.perApp.filter { Auto.reportKind(it.key) in setOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.values.sum() / 60_000).toInt(); "${m / 2} sayfa" to "oyalanmanın karşılığı (yaklaşık)" }
            else -> "" to ""
        }
    }

    fun kindColor(k: Int, i: Int): Int = if (Look.colored && k == Auto.NONE) DIGER else if (Look.colored) Look.catColor(k).takeIf { it != Look.gray } ?: DonutView.PALETTE[i % DonutView.PALETTE.size] else DonutView.shades(6)[i % 6]

    /** "Diğer": hiçbir türle karışmayan nötr gri */
    private val DIGER = android.graphics.Color.rgb(150, 152, 166)

    // ---------------------------------------------------------------- tam göstergeler

    /** nav: Muhasebe'de gün/dönem seçmek için (diğer sayfalarda null) */
    fun full(a: Activity, c: LinearLayout, id: String, d: Data, nav: ((Int, Int) -> Unit)?, reload: () -> Unit) {
        val cur = d.cur; val prev = d.prev; val len = d.len; val off = d.off
        val dayFmt = SimpleDateFormat(if (len > 7) "d" else "EEE", Dil.yerel)
        fun pair(l: String, r: String, dot: Int? = null, click: (() -> Unit)? = null) = c.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(6), 0, a.dp(6))
            if (dot != null) addView(View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(dot) } }, LinearLayout.LayoutParams(a.dp(9), a.dp(9)).apply { rightMargin = a.dp(10) })
            addView(a.label(l, 15.5f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(a.label(r, 14.5f, Look.gray))
            if (click != null) setOnClickListener { a.buzz(); click() }
        })
        fun hint(t: String) = c.addView(a.label(t, 13f, Look.dim).apply { setLineSpacing(0f, 1.2f); setPadding(0, a.dp(6), 0, a.dp(2)) })
        fun pct(x: Long, y: Long): String { if (y <= 0) return ""; val p = ((x - y) * 100 / y).toInt(); return when { p <= -3 -> "%${-p} az ↓"; p >= 3 -> "%$p fazla ↑"; else -> "aynı" } }
        fun arrow(x: Long, y: Long) = when { y <= 0 -> ""; x < y * 0.9 -> "  ↓"; x > y * 1.1 -> "  ↑"; else -> "" }
        when (id) {
            "gelisim" -> Gelisim.ciz(a, c, reload)
            // son 7 günün ortalaması büyük sayılarla: hepsi kendi kaydından, tahmin olan "yaklaşık" der
            "carpici" -> { val l = carpici((1..7).mapNotNull { Gunluk.stored(a, it) }.filter { !it.empty })
                if (l.isEmpty()) hint("Üç günlük kayıt birikince burada görünür.")
                l.forEachIndexed { i, (s, y) -> c.addView(a.label(s, 34f).apply { typeface = Look.thin; setPadding(0, a.dp(if (i == 0) 0 else 16), 0, 0) }); c.addView(a.label(y, 15f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, a.dp(2), 0, 0) }) } }
            "oneriler" -> Konusma.suggestions(a, c, d, reload)
            "kartlar" -> {
                Kart.init(a)
                val due = Kart.dueCards().size; val weak = Kart.weakCards().size
                pair("Bugün tekrar", if (due > 0) "$due kart" else "bitti ✓") { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_REVIEW, true)) }
                if (weak > 0) pair("Bilemediklerim", "$weak kart", Look.red) { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_MODE, "weak")) }
                pair("Karışık çalış", "›") { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_MODE, "mix")) }
            }
            "ozet" -> {
                c.addView(a.label(Usage.fmt(cur.total), 44f).apply { typeface = Look.thin })
                if (len > 1) c.addView(a.label("günde ortalama ${Usage.fmt(cur.avg)} · ${cur.data.size} günün verisi", 13.5f, Look.gray))
                val cmp = when {
                    len == 1 && off == 0 -> { val base = prev.data.filter { it.back > 0 }
                        if (base.isEmpty()) "Kıyas için en az bir günün daha verisi lazım." else "Önceki ${base.size} günün bu saatine göre " + pct(cur.total, base.sumOf { Gunluk.untilNow(it) } / base.size) }
                    len == 1 -> if (prev.data.isEmpty()) "" else "Önceki ${prev.data.size} günün ortalamasına göre " + pct(cur.total, prev.avg)
                    prev.data.size >= maxOf(3, len / 3) -> "${if (len == 7) "Önceki haftaya" else "Önceki aya"} göre günlük ortalama " + pct(cur.avg, prev.avg)
                    off == 0 && cur.data.count { it.back > 0 } >= 1 -> { val base = cur.data.filter { it.back > 0 }; val b = base.sumOf { Gunluk.untilNow(it) } / base.size
                        "Önceki ${if (len == 7) "hafta" else "ay"} için yeterli veri yok. Bugün, önceki ${base.size} günün bu saatine göre " + pct(cur.days.firstOrNull { it.back == 0 }?.total ?: 0L, b) }
                    else -> "Kıyas için yeterli veri yok."
                }
                if (cmp.isNotEmpty()) c.addView(a.label(cmp, 15f).apply { setPadding(0, a.dp(8), 0, 0); setLineSpacing(0f, 1.2f) })
                c.addView(a.label("veri: ${d.dataDays} gün", 11.5f, Look.dim).apply { setPadding(0, a.dp(8), 0, 0) })
            }
            "gunler" -> {
                if (len == 1) {
                    c.addView(HistView(a, cur.hours), LinearLayout.LayoutParams(-1, a.dp(104)))
                    if (cur.days.isNotEmpty()) {
                        val vals = prev.days.reversed().map { it.total } + cur.total
                        val labs = prev.days.reversed().map { dayFmt.format(it.start) } + dayFmt.format(cur.days[0].start)
                        hint("Son 8 gün" + if (nav != null) " · bir güne dokun:" else ":")
                        c.addView(DaysView(a, vals, labs, 0L, nav?.let { n -> { i: Int -> n(0, off + vals.size - 1 - i) } }), LinearLayout.LayoutParams(-1, a.dp(104)).apply { topMargin = a.dp(6) })
                    }
                } else {
                    val ds = cur.days.reversed()
                    c.addView(DaysView(a, ds.map { it.total }, ds.map { dayFmt.format(it.start) }, cur.avg, nav?.let { n -> { i: Int -> n(0, ds[i].back) } }), LinearLayout.LayoutParams(-1, a.dp(140)))
                    hint("Kesikli çizgi: günlük ortalama." + if (nav != null) " Bir güne dokununca o gün açılır." else "")
                    cur.data.maxByOrNull { it.total }?.let { pair("En yoğun gün", "${SimpleDateFormat("d MMM EEEE", Dil.yerel).format(it.start)} · ${Usage.fmt(it.total)}") }
                }
            }
            "reels" -> {
                val n = cur.days.sumOf { Reels.adet(it.log) }; val ms = cur.days.sumOf { Reels.sureMs(it.log) }
                val olcN = cur.log("reelsOlc"); val olcMs = cur.days.sumOf { it.log.optLong("reelsMs") }
                c.addView(a.label("$n video", 40f).apply { typeface = Look.thin })
                c.addView(a.label(if (n == 0) "Bu dönemde kısa video yok." else "yaklaşık ${Usage.fmt(ms)}" + (if (len > 1) " · günde ${n / len} video" else ""), 15f, Look.gray))
                // sayı grafiği: günde son 8 gün, haftada ve ayda dönemin günleri
                val ds = if (len == 1) prev.days.reversed() + cur.days else cur.days.reversed()
                if (ds.any { Reels.adet(it.log) > 0 }) {
                    c.addView(DaysView(a, ds.map { Reels.adet(it.log).toLong() }, ds.map { dayFmt.format(it.start) }, 0L, nav?.let { nv -> { i: Int -> nv(0, ds[i].back) } }) { "$it" },
                        LinearLayout.LayoutParams(-1, a.dp(120)).apply { topMargin = a.dp(10) })
                    hint("Günde kaç video" + if (nav != null) " · bir güne dokun:" else "")
                }
                if (n > 0) {
                    if (olcN > 0) pair("Video başına", "${olcMs / olcN / 1000} sn")
                    val isN = cur.log("reelsIs"); if (isN > 0) { pair("İş için", "$isN video"); pair("Boş vakitte", "${n - isN} video") }
                    // uygulamalara göre
                    val by = HashMap<String, Int>()
                    cur.days.forEach { d0 -> val l = d0.log; for (k in l.keys()) if (k.startsWith("rl:") || k.startsWith("rw:")) by[k.drop(3)] = (by[k.drop(3)] ?: 0) + l.optInt(k) }
                    if (by.size > 1) by.entries.sortedByDescending { it.value }.take(4).forEach { (p, v) -> pair(Apps.labelOf(a, p), "$v video") }
                    val pn = prev.days.sumOf { Reels.adet(it.log) }; val pg = prev.days.count { Reels.adet(it.log) > 0 }
                    if (len > 1 && pg >= 3) hint("Önceki döneme göre " + pct(n.toLong(), pn.toLong()))
                    if (cur.days.any { Reels.adet(it.log) > 0 && it.log.optInt("reelsOlc") == 0 }) hint("Süre ölçümü yeni başladı; önceki günlerde video başına 20 saniye varsayıldı.")
                }
            }
            "gece" -> {
                val ds = if (len == 1) prev.days.reversed() + cur.days else cur.days.reversed()
                val gece = ds.count { it.log.optInt("gcN") > 0 }; val top = ds.sumOf { it.log.optInt("gcN") }
                c.addView(a.label(if (gece == 0) "Girmedin" else "$gece gece · $top giriş", 30f).apply { typeface = Look.thin })
                c.addView(a.label("son ${ds.size} gecede, iş ya da gerekli uygulama için", 13.5f, Look.gray))
                if (gece > 0) {
                    c.addView(DaysView(a, ds.map { it.log.optInt("gcN").toLong() }, ds.map { dayFmt.format(it.start) }, 0L, nav?.let { nv -> { i: Int -> nv(0, ds[i].back) } }) { "$it" },
                        LinearLayout.LayoutParams(-1, a.dp(110)).apply { topMargin = a.dp(10) })
                    val by = HashMap<String, Int>(); ds.forEach { d0 -> for (k in d0.log.keys()) if (k.startsWith("gc:")) by[k.drop(3)] = (by[k.drop(3)] ?: 0) + d0.log.optInt(k) }
                    by.entries.sortedByDescending { it.value }.take(3).forEach { (p, v) -> pair(Apps.labelOf(a, p), "$v kez") }
                    hint(if (gece >= 2) "İşlerini gündüz bitir: paylaşım ve cevapları yatmadan bir saat önce tamamla." else "Tek gece; sorun değil. İşler gündüz biterse gece telefon durur.")
                } else hint("Uyku saatin korunmuş. Kayıt bu sürümle başladı.")
            }
            "kategori" -> {
                val kinds = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.COMM, Auto.BROWSER, Auto.NONE)
                val by = kinds.associateWith { k -> cur.perApp.filter { Auto.reportKind(it.key) == k }.values.sum() }
                val byP = kinds.associateWith { k -> prev.perApp.filter { Auto.reportKind(it.key) == k }.values.sum() }
                val shown = kinds.filter { (by[it] ?: 0L) >= 60_000 }
                val distract = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).sumOf { by[it] ?: 0L }
                c.addView(DonutView(a, shown.mapIndexed { i, k -> (by[k] ?: 0L) to kindColor(k, i) }, Usage.fmt(cur.total), if (cur.total > 0) "%${distract * 100 / cur.total} oyalanma" else ""), LinearLayout.LayoutParams(-1, a.dp(170)))
                val sc = prev.total.toFloat().takeIf { it > 0 }?.let { cur.total / it } ?: 1f
                shown.forEachIndexed { i, k -> val ms = by[k] ?: 0L
                    pair(Auto.kindName(k), "${Usage.fmt(ms)} · %${if (cur.total > 0) ms * 100 / cur.total else 0}${arrow(ms, ((byP[k] ?: 0L) * sc).toLong())}", kindColor(k, i)) }
                hint("Oyalanma: sosyal medya, video ve oyun. Bir uygulamanın türü yanlışsa \"En çok kullanılanlar\"da ona dokun, \"Türü\" ile değiştir.")
            }
            "uygulama" -> {
                val top = cur.perApp.entries.sortedByDescending { it.value }.take(5); val rest = cur.total - top.sumOf { it.value }
                c.addView(DonutView(a, top.mapIndexed { i, e -> e.value to DonutView.PALETTE[i % 5] } + (rest to Look.cardStroke), Usage.fmt(cur.total), "ilk 5"), LinearLayout.LayoutParams(-1, a.dp(170)))
                top.forEachIndexed { i, e -> pair(Apps.labelOf(a, e.key), "${Usage.fmt(e.value)} · %${if (cur.total > 0) e.value * 100 / cur.total else 0}", DonutView.PALETTE[i % 5]) { appDetail(a, e.key, reload) } }
                if (rest > 60_000) pair("Diğer", Usage.fmt(rest), Look.cardStroke)
            }
            "encok" -> {
                val top = cur.perApp.entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(8)
                if (top.isEmpty()) hint("Bu dönemde 1 dakikayı geçen kullanım yok.")
                val max = top.firstOrNull()?.value?.toFloat() ?: 1f
                val sc = if (prev.data.isNotEmpty() && cur.data.isNotEmpty()) cur.data.size.toFloat() / prev.data.size else 1f
                for ((pkg, ms) in top) {
                    val lim = Policy.limitOf(pkg)
                    pair(Apps.labelOf(a, pkg), Usage.fmt(ms) + (if (lim > 0 && len == 1) " / $lim dk" else "") + arrow(ms, ((prev.perApp[pkg] ?: 0L) * sc).toLong()), kindColor(Auto.reportKind(pkg), 0)) { appDetail(a, pkg, reload) }
                    c.addView(View(a).apply { setBackgroundColor(if (Look.colored) Look.catColor(Auto.reportKind(pkg)) else Look.gray); alpha = 0.55f },
                        LinearLayout.LayoutParams((ms / max * (a.resources.displayMetrics.widthPixels - a.dp(84))).toInt().coerceAtLeast(a.dp(3)), a.dp(3)).apply { bottomMargin = a.dp(4) })
                }
                hint("Dokun: o uygulamanın son 14 günü.")
            }
            "saat" -> {
                c.addView(HistView(a, cur.hours), LinearLayout.LayoutParams(-1, a.dp(104)))
                val peak = cur.hours.indices.maxByOrNull { cur.hours[it] } ?: 0
                val night = listOf(23, 0, 1, 2, 3, 4).sumOf { cur.hours[it] }
                if (cur.total > 0) pair("En yoğun saat", String.format(Locale.US, "%02d:00–%02d:00", peak, (peak + 1) % 24))
                pair("Gece (23:00–05:00)", Usage.fmt(night) + if (len > 1 && cur.data.isNotEmpty()) " · günde ${Usage.fmt(night / cur.data.size)}" else "")
                val dh = LongArray(24); listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).forEach { k -> cur.kindHours[k]?.let { for (i in 0 until 24) dh[i] += it[i] } }
                val p0 = dh.indices.maxByOrNull { dh[it] } ?: 0
                if (dh[p0] >= 10 * 60_000) pair("Oyalanmanın en yoğun saati", String.format(Locale.US, "%02d:00–%02d:00 · %s", p0, (p0 + 1) % 24, Usage.fmt(dh[p0])))
                if (len > 1 && cur.data.isNotEmpty() && night / cur.data.size > 40 * 60_000) hint("Gece kullanımı uykuyu ve sabah namazını zorlar. Uyku modunu 23:00'te başlatmayı düşünebilirsin.")
            }
            "kilit" -> {
                pair("Kilit açma", "${cur.unlocks}" + if (len > 1 && cur.data.isNotEmpty()) " · günde ${cur.unlocks / cur.data.size}" else "")
                cur.opens.filter { it.key != a.packageName }.entries.sortedByDescending { it.value }.take(3).forEach { (p, n) -> pair(Apps.labelOf(a, p), "$n kez açıldı") }
                val tot = cur.opens.values.sum()
                if (tot > 0 && cur.total > 0) hint("Uygulama başına ortalama oturum: ${Usage.fmt(cur.total / tot)}. Kısa ve sık açılış refleks, uzun oturum dalma işaretidir.")
            }
            "dikkat" -> {
                var any = false
                for ((pkg, ms) in cur.perApp.entries.sortedByDescending { it.value }) {
                    val lim = Policy.limitOf(pkg)
                    val over = if (lim > 0) cur.days.count { (it.perApp[pkg] ?: 0L) > lim * 60_000L } else 0
                    val p = prev.perApp[pkg] ?: 0L
                    val ca = if (cur.data.isNotEmpty()) ms / cur.data.size else 0L; val pa = if (prev.data.isNotEmpty()) p / prev.data.size else 0L
                    when {
                        over > 0 -> { pair(Apps.labelOf(a, pkg), "$over gün sınırı aştı", Look.red) { appDetail(a, pkg, reload) }; any = true }
                        pa >= 10 * 60_000 && ca > pa * 1.5 && ca - pa >= 15 * 60_000 -> { pair(Apps.labelOf(a, pkg), "günde ${Usage.fmt(pa)} → ${Usage.fmt(ca)}", Look.red) { appDetail(a, pkg, reload) }; any = true }
                    }
                }
                if (!any) hint("Sınırı aşan ya da hızla artan uygulama yok.")
            }
            "bekleme" -> {
                val cancel = cur.log("cancel") + cur.log("kapiCancel"); val open = cur.log("open")
                pair("Vazgeçtin", "$cancel kez"); pair("Devam ettin", "$open kez")
                cur.log("yerine").takeIf { it > 0 }?.let { pair("\"Yerine\" önerisini seçtin", "$it kez") }
                cur.log("workmin").takeIf { it > 0 }?.let { pair("İş / ders için ayrılan", Usage.fmt(it * 60_000L)) }
                val tries = cancel + open
                if (tries > 0) { val pc = prev.log("cancel") + prev.log("kapiCancel"); val pt = pc + prev.log("open")
                    hint("Bekleme ekranına gelen $tries girişin $cancel tanesinde vazgeçtin (%${cancel * 100 / tries})." + if (pt >= 5) " Önceki dönem: %${pc * 100 / pt}." else "") }
            }
            "esnetme" -> {
                val rows = listOf("Acil dedin" to (cur.log("acil") + cur.log("kapiAcil")), "Planı gevşettin" to (cur.log("loosen") + cur.log("planLoose")),
                    "Süre bitince devam ettin" to cur.log("ltDevam"), "Gece devam ettin" to cur.log("nightDevam"), "Kısa video sınırında atıldın" to cur.log("reelsKick"))
                val pr = listOf(prev.log("acil") + prev.log("kapiAcil"), prev.log("loosen") + prev.log("planLoose"), prev.log("ltDevam"), prev.log("nightDevam"), prev.log("reelsKick"))
                var any = false
                rows.forEachIndexed { i, (n, v) -> if (v > 0 || pr[i] > 0) { pair(n, "$v kez${arrow(v.toLong(), pr[i].toLong())}"); any = true } }
                if (off == 0 && len > 1) Plan.loosens(len).sortedByDescending { it.start }.take(5).takeIf { it.isNotEmpty() }?.let { ls ->
                    val fmt = SimpleDateFormat("EEE HH:mm", Dil.yerel); hint("Son gevşetmeler:")
                    for (l in ls) pair("${fmt.format(java.util.Date(l.start))} · ${Plan.REASONS.getOrElse(l.reason) { "?" }}", "→ ${l.to}", if (Plan.counts(l.reason)) Look.accent else null)
                }
                Bekleyen.list().takeIf { it.isNotEmpty() }?.let { l -> hint("Yarın başlayacak: " + l.joinToString(" · ") { it.text }) }
                if (!any) hint("Bu dönemde esnetme yok.")
                else hint("Bir kuralı sık esnetiyorsan kural yanlış olabilir: ya çok sıkı ya yanlış saatte. Hiç zorlanmıyorsan bir adım ileri gidebilirsin.")
            }
            "niyet" -> {
                val nyIs = cur.log("niyetIs"); val nyBak = cur.log("niyetBak"); val nyKisa = cur.log("niyetKisa"); val night = cur.log("nightOpen")
                if (nyIs > 0) pair("\"İşim var\"", "$nyIs kez"); if (nyBak > 0) pair("\"Bir bakıp çıkacağım\"", "$nyBak kez")
                if (nyKisa > 0) hint("\"İşim var\" dediğin $nyIs girişin $nyKisa tanesi 3 dakikadan kısa sürdü.")
                if (night > 0) pair("Gece mesajlaşma girişi", "$night kez")
                val intents = IntArray(4) { k -> cur.log("i$k") }
                if (intents.sum() > 0) GateActivity.INTENTS.forEachIndexed { k, n -> if (intents[k] > 0) pair(n, "${intents[k]} · %${intents[k] * 100 / intents.sum()}") }
                if (nyIs + nyBak + night + intents.sum() == 0) hint("Bu dönemde niyet kaydı yok.")
            }
            "yol" -> {
                if (!Db.featYol) { hint("Ahiret Yolum kapalı."); return }
                val now = cur.days.map { it.yol }; val pv = prev.days.take(cur.days.size).map { it.yol }; val n = cur.days.size
                for (k in Yol.STREAK_KEYS.filter { Yol.on(it) }) {
                    val x = now.count { Yol.met(k, it) == true }; val y = pv.count { Yol.met(k, it) == true }
                    pair(Yol.PILLARS.first { it.first == k }.second, if (n == 1) (if (x > 0) "✓" else "—") else "$x / $n gün${arrow(x.toLong(), y.toLong())}")
                }
                if (Yol.on("kuran")) pair("Kur'an okunan", "${now.sumOf { it.optInt("kuran") }} sayfa")
                if (Yol.on("kitap")) pair("Kitap okunan", "${now.sumOf { it.optInt("kitap") }} sayfa")
                if (n >= 7) Yol.STREAK_KEYS.filter { k -> Yol.on(k) && now.none { Yol.met(k, it) == null } }.minByOrNull { k -> now.count { Yol.met(k, it) == true } }?.let { k ->
                    val x = now.count { Yol.met(k, it) == true }
                    if (x * 2 < n) hint("En çok atlanan: ${Yol.PILLARS.first { it.first == k }.second} ($x / $n gün). Hedefi küçültmek bırakmaktan iyidir.")
                }
            }
            "ogrenme" -> {
                val k0 = cur.log("kart") + cur.log("kartSerbest")
                pair("Tekrar edilen kart", "$k0${arrow(k0.toLong(), (prev.log("kart") + prev.log("kartSerbest")).toLong())}")
                cur.log("kartYeni").takeIf { it > 0 }?.let { pair("Yeni öğrenilen kart", "$it") }
                if (off == 0) Kart.weakCards().size.takeIf { it > 0 }?.let { pair("Bilemediklerim", "$it kart", Look.red) { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_MODE, "weak")) } }
                cur.days.sumOf { it.yol.optInt("kuran") + it.yol.optInt("kitap") }.takeIf { it > 0 }?.let { pair("Okunan sayfa", "$it") }
            }
            "takas" -> {
                val distract = cur.perApp.filter { Auto.reportKind(it.key) in setOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.values.sum()
                val min = (distract / 60_000).toInt()
                if (min < 10) { hint("Bu dönemde oyalanmaya giden süre çok az."); return }
                pair("Oyalanmaya giden", Usage.fmt(distract)); pair("Bu süre yaklaşık", "${min / 2} sayfa kitap"); pair("ya da", "${min * 3} kart tekrarı")
                hint("Yaklaşık hesap: sayfa 2 dakika, kart 20 saniye. Suçlama değil, sadece bilgi.")
            }
        }
    }

    /** Bir uygulamanın son 14 günü; türünü değiştir */
    fun appDetail(a: Activity, pkg: String, reload: () -> Unit) {
        val ctx = a.applicationContext
        Thread {
            val ds = Gunluk.range(ctx, 0, 14).reversed()
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(6), a.dp(20), a.dp(6)) }
                val vals = ds.map { it.perApp[pkg] ?: 0L }; val data = ds.filter { !it.empty }
                val avg = if (data.isEmpty()) 0L else data.sumOf { it.perApp[pkg] ?: 0L } / data.size
                box.addView(DaysView(a, vals, ds.map { SimpleDateFormat("d", Dil.yerel).format(it.start) }, avg, null), LinearLayout.LayoutParams(-1, a.dp(110)))
                box.addView(a.label("14 gün: ${Usage.fmt(vals.sum())} · günde ortalama ${Usage.fmt(avg)}", 14f, Look.gray).apply { setPadding(0, a.dp(10), 0, 0) })
                val op = ds.sumOf { it.opens[pkg] ?: 0 }
                if (op > 0) box.addView(a.label("$op kez açıldı · oturum başına ${Usage.fmt(vals.sum() / op)}", 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
                val lim = Policy.limitOf(pkg)
                if (lim > 0) box.addView(a.label("Günlük sınır: $lim dk · ${ds.count { (it.perApp[pkg] ?: 0L) > lim * 60_000L }} gün aşıldı", 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
                Pencere(a).setTitle(Apps.labelOf(a, pkg)).setView(box).setPositiveButton("Tamam", null)
                    .setNeutralButton("Türü: ${Auto.kindName(Auto.reportKind(pkg))}") { _, _ ->
                        val kinds = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME, Auto.AI, Auto.COMM, Auto.NONE)
                        a.choose("${Apps.labelOf(a, pkg)} hangi türde sayılsın?\nHalka ve raporlar buna göre hesaplanır.", kinds.map { Auto.kindName(it) }) { i ->
                            Db.edit(pkg) { it.cat = kinds[i] }; FocusService.poke(); invalidate(); reload()
                        }
                    }.show()
            }
        }.start()
    }
}
