package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.view.Gravity
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject

/**
 * Muhasebe konuşması: "Bu hafta nasıl geçti?" — dört cevap, her biri kendi yoluyla.
 * Gevşetmeler ertesi gün başlar (10 sn bekleme + "emin misin?"); "silesim geliyor" yolu (rahat hafta) hemen geçerli.
 * Kararları kişi verir; uygulama sessizce bir şey değiştirmez.
 */
object Konusma {
    val CEVAP = listOf("İyi gidiyor", "Zorlanıyorum", "Çok sıkıyor", "Silesim geliyor")
    private val SABIR = listOf(
        "Sabredenlere ecirleri hesapsız verilir. — Zümer 39/10",
        "Allah sabredenlerle beraberdir. — Bakara 2/153",
        "Amellerin Allah katında en sevimlisi, az da olsa devamlı olanıdır. — Buhârî, Rikâk 18",
        "Kim sabretmeye çalışırsa Allah ona sabır verir. — Buhârî, Zekât 50")

    private fun week() = WeekActivity.weekKey()
    fun answer(): Int = Db.flagStr("hisW").split(":").let { if (it.size == 2 && it[0] == week()) it[1].toIntOrNull() ?: -1 else -1 }
    private fun setAnswer(i: Int) { Db.setFlagStr("hisW", "${week()}:$i"); Db.logInc("his$i") }

    private fun chip(a: Activity, t: String, strong: Boolean, click: () -> Unit) = a.label(t, 14.5f, if (strong) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(a.dp(14), a.dp(9), a.dp(14), a.dp(9))
        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(18).toFloat(); if (strong) setColor(Look.accent) else setStroke(a.dp(1), Look.cardStroke) }
        setOnClickListener { a.buzz(); click() }
    }

    private fun flow(a: Activity, c: LinearLayout, views: List<android.view.View>) {
        // dar ekranda alt alta kayar
        var row: LinearLayout? = null
        views.forEachIndexed { i, v ->
            if (i % 2 == 0) { row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(4), 0, a.dp(4)) }; c.addView(row) }
            row!!.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 2 == 0) marginEnd = a.dp(5) else marginStart = a.dp(5) })
        }
    }

    fun draw(a: Activity, c: LinearLayout, d: Gosterge.Data, reload: () -> Unit) {
        val hit = Hitap.word().let { if (it.isEmpty()) "" else ", $it" }
        if (Rahat.active) {
            c.addView(a.label("Rahat hafta · ${Rahat.daysLeft()} gün kaldı", 16f, Look.accent))
            c.addView(a.label("Kapalı olanlar şimdilik bekletmeli. Sayaçlar ve muhasebe çalışıyor; hafta bitince kurallar kendiliğinden geri gelir.", 13.5f, Look.gray).apply { setPadding(0, a.dp(4), 0, a.dp(6)); setLineSpacing(0f, 1.2f) })
            c.addView(a.label("Erken bitir  ›", 14f, Look.accent).apply { setPadding(0, a.dp(4), 0, a.dp(10)); setOnClickListener { a.buzz(); Rahat.stop(); reload() } })
        } else if (Rahat.justEnded()) {
            c.addView(a.label("Rahat hafta bitti; kurallar geri geldi. Zorlandığın bir yer olursa \"Çok sıkıyor\" de, birlikte tek tek gevşetelim.", 13.5f, Look.gray).apply { setPadding(0, 0, 0, a.dp(8)); setLineSpacing(0f, 1.2f) })
        }
        val ans = answer()
        if (ans < 0) {
            c.addView(a.label("Bu hafta nasıl geçti$hit?", 18f))
            c.addView(a.label("Cevabına göre birlikte bakalım.", 13f, Look.gray).apply { setPadding(0, a.dp(2), 0, a.dp(8)) })
            flow(a, c, CEVAP.mapIndexed { i, t -> chip(a, t, false) { setAnswer(i); reload() } })
            pendingList(a, c, reload)
            return
        }
        c.addView(a.label("Bu hafta: ${CEVAP[ans].lowercase(java.util.Locale("tr"))}", 15f, Look.gray))
        val week = weekStats()
        when (ans) {
            0 -> {
                c.addView(a.label("Elhamdülillah$hit. İstikrar her şeyden kıymetli; aynı yoldan devam.", 16f).apply { setPadding(0, a.dp(6), 0, a.dp(6)); setLineSpacing(0f, 1.2f) })
                if (week.esnetme == 0 && week.days >= 5) c.addView(a.label("Bu hafta hiç esnetmedin. İstersen \"Öneriler\"den bir adım ileri gidebilirsin.", 13.5f, Look.dim).apply { setLineSpacing(0f, 1.2f) })
            }
            1 -> {
                c.addView(a.label(SABIR[(week.seed) % SABIR.size], 15f).apply { setPadding(0, a.dp(6), 0, a.dp(6)); setLineSpacing(0f, 1.2f) })
                hardest(d, week)?.let { c.addView(a.label(it, 14f, Look.gray).apply { setPadding(0, 0, 0, a.dp(8)); setLineSpacing(0f, 1.2f) }) }
                flow(a, c, listOf(chip(a, "Bir hafta daha dayanayım", true) { Db.logInc("hisDayan"); a.toast("Allah kolaylaştırsın"); reload() },
                    chip(a, "Biraz değiştirelim", false) { gevset(a, d, reload) }))
            }
            2 -> {
                c.addView(a.label("Plan seni yormamalı; yorarsa bırakırsın. Neyi gevşetelim? Değişiklik yarın başlar.", 15f).apply { setPadding(0, a.dp(6), 0, a.dp(6)); setLineSpacing(0f, 1.2f) })
                hardest(d, week)?.let { c.addView(a.label(it, 14f, Look.gray).apply { setPadding(0, 0, 0, a.dp(8)); setLineSpacing(0f, 1.2f) }) }
                flow(a, c, listOf(chip(a, "Gevşetilecekleri seç", true) { gevset(a, d, reload) }))
            }
            3 -> {
                if (Db.pinOn) c.addView(a.label("Ayarlar veli kilidinde. Bunu velinle birlikte konuşalım; zorlandığın yeri ona söyle.", 15f).apply { setPadding(0, a.dp(6), 0, a.dp(6)); setLineSpacing(0f, 1.2f) })
                else if (!Rahat.active) {
                    c.addView(a.label("Silmeden önce bir hafta dene: bütün kapalılar bekletmeli olur, sayaçlar ve muhasebe çalışmaya devam eder. Hafta bitince kurallar geri gelir; sonra zorlandığın yerleri tek tek gevşetiriz.", 15f).apply { setPadding(0, a.dp(6), 0, a.dp(8)); setLineSpacing(0f, 1.2f) })
                    flow(a, c, listOf(chip(a, "Rahat haftayı başlat", true) {
                        a.slowConfirm("Rahat hafta başlasın mı?", "7 gün boyunca kapalı uygulamalar bekleme ekranıyla açılır. Hemen geçerli.", 10, force = true) {
                            Rahat.start(); a.toast("Rahat hafta başladı"); reload()
                        }
                    }, chip(a, "Önce tek tek bakalım", false) { gevset(a, d, reload) }))
                }
            }
        }
        c.addView(a.label("Cevabı değiştir", 13f, Look.dim).apply { setPadding(0, a.dp(10), 0, 0); setOnClickListener { a.buzz(); Db.setFlagStr("hisW", ""); reload() } })
        pendingList(a, c, reload)
    }

    private fun pendingList(a: Activity, c: LinearLayout, reload: () -> Unit) {
        val l = Bekleyen.list(); if (l.isEmpty()) return
        c.addView(a.label("YARIN BAŞLAYACAK", 11f, Look.gray).apply { letterSpacing = 0.12f; setPadding(0, a.dp(14), 0, a.dp(4)) })
        l.forEachIndexed { i, it ->
            c.addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(4), 0, a.dp(4))
                addView(a.label(it.text, 14.5f), LinearLayout.LayoutParams(0, -2, 1f))
                addView(a.label("vazgeç", 13f, Look.accent).apply { setPadding(a.dp(10), a.dp(4), 0, a.dp(4)); setOnClickListener { a.buzz(); Bekleyen.remove(i); reload() } })
            })
        }
    }

    class Week(val esnetme: Int, val days: Int, val seed: Int)
    private fun weekStats(): Week {
        var e = 0; var n = 0
        for (b in 0 until 7) { val o = Db.logDay(Gunluk.keyOf(Gunluk.start(b))); if (o.length() > 0) n++
            e += o.optInt("acil") + o.optInt("kapiAcil") + o.optInt("loosen") + o.optInt("planLoose") + o.optInt("ltDevam") + o.optInt("nightDevam") }
        return Week(e, n, week().hashCode().let { if (it < 0) -it else it })
    }

    /** En çok zorlanılan yer: oyalanmanın en yoğun saati ve uygulaması, en çok esnetilen kural türü */
    private fun hardest(d: Gosterge.Data, w: Week): String? {
        val cur = d.cur
        val dh = LongArray(24); listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).forEach { k -> cur.kindHours[k]?.let { for (i in 0 until 24) dh[i] += it[i] } }
        val h = dh.indices.maxByOrNull { dh[it] } ?: return null
        if (dh[h] < 10 * 60_000) return if (w.esnetme > 0) "Bu hafta ${w.esnetme} kez esnettin." else null
        val app = cur.perApp.filter { Auto.reportKind(it.key) in setOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.maxByOrNull { it.value }?.key
        return String.format(java.util.Locale.US, "En çok %02d:00–%02d:00 arası zorlanıyorsun", h, (h + 1) % 24) +
            (app?.let { ", en çok ${Apps.labelOf(Db.appCtx, it)}" } ?: "") + "." + if (w.esnetme > 0) " Bu hafta ${w.esnetme} kez esnettin." else ""
    }

    // ---------------------------------------------------------------- gevşetme

    class Kural(val text: String, val item: Bekleyen.Item, val weight: Long)

    fun kurallar(d: Gosterge.Data): List<Kural> {
        val out = ArrayList<Kural>(); val day = Db.today()
        val used = d.cur.perApp
        for (k in Auto.CATS) {
            val kn = Auto.kindName(k); val catUse = used.filter { Auto.reportKind(it.key) == k }.values.sum()
            if (Db.catRule(k) == 2) out += Kural("$kn: kapalı → bekletmeli", Bekleyen.Item("catRule", "$k", 1, day, "$kn bekletmeli olur"), catUse + 1)
            val lim = Db.catLimit(k)
            if (lim > 0 && Db.catLimitPending(k) == null) out += Kural("$kn: günlük hak $lim dk → ${lim + 15} dk", Bekleyen.Item("catLim", "$k", lim + 15, day, "$kn günde ${lim + 15} dk"), catUse)
        }
        for (e in Apps.cache.distinctBy { it.pkg }) {
            val c = Db.cfg(e.pkg)
            if (c.limit > 0) out += Kural("${e.label}: günde ${c.limit} dk → ${c.limit + 15} dk", Bekleyen.Item("appLim", e.pkg, c.limit + 15, day, "${e.label} günde ${c.limit + 15} dk"), used[e.pkg] ?: 0L)
        }
        val planBlocked = Db.modes.filter { Smart.isPlanMode(it.id) }.flatMap { it.block }.toSet()
        for (p in planBlocked) out += Kural("${Apps.labelOf(Db.appCtx, p)}: plan saatlerinde kapalı → bekletmeli", Bekleyen.Item("modeFr", p, 0, day, "${Apps.labelOf(Db.appCtx, p)} plan saatlerinde bekletmeli"), (used[p] ?: 0L) + 1)
        val pending = Bekleyen.list().map { it.t + it.k }.toSet()
        return out.filter { it.item.t + it.item.k !in pending }.sortedByDescending { it.weight }
    }

    fun gevset(a: Activity, d: Gosterge.Data, reload: () -> Unit) {
        if (Db.pinOn && !Veli.parentNow()) { a.toast("Bu ayarlar veli kilidinde"); return }
        val ks = kurallar(d)
        if (ks.isEmpty()) { a.toast("Gevşetilecek bir kural bulamadım"); return }
        a.choose("Neyi gevşetelim?\nEn çok kullandıkların üstte. Değişiklik yarın başlar.", ks.map { it.text }) { w ->
            val k = ks[w]
            a.looseConfirm("Gevşetilsin mi?", "${k.text}\n\nYarın başlar; o zamana kadar vazgeçebilirsin.", 10) {
                AlertDialog.Builder(a, Look.dialogTheme).setTitle("Emin misin?").setMessage(k.text)
                    .setNegativeButton("Vazgeç", null).setPositiveButton("Evet, yarın başlasın") { _, _ -> Bekleyen.add(k.item); a.toast("Yarın başlayacak"); reload() }.show()
            }
        }
    }

    // ---------------------------------------------------------------- öneriler

    private fun snoozed(k: String) = Db.flagStr("snz_$k") > Db.today()
    private fun snooze(k: String) {
        val c = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, 7) }
        Db.setFlagStr("snz_$k", java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(c.time))
    }

    /** Haftada en fazla iki öneri: kullanım (sınır), esnetme (gevşet), iyi gidiyorsa bir adım ileri */
    fun suggestions(a: Activity, c: LinearLayout, d: Gosterge.Data, reload: () -> Unit) {
        val w = weekStats()
        val cards = ArrayList<() -> Unit>()
        fun card(title: String, why: String, buttons: List<Pair<String, () -> Unit>>) = cards.add {
            c.addView(a.label(title, 16f).apply { setPadding(0, a.dp(if (c.childCount > 0) 14 else 0), 0, a.dp(2)) })
            c.addView(a.label(why, 13.5f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, 0, 0, a.dp(6)) })
            flow(a, c, buttons.mapIndexed { i, (t, f) -> chip(a, t, i == 0, f) })
        }
        if (w.esnetme >= 5 && !snoozed("esn")) card("Bir kural fazla sıkı olabilir", "Son 7 günde ${w.esnetme} kez esnettin. Sık esnetilen kural ya çok sıkıdır ya yanlış saattedir.",
            listOf("Gevşetilecekleri seç" to { gevset(a, d, reload) }, "Bu hafta değil" to { snooze("esn"); reload() }))
        for (s in d.advice.filter { !snoozed(it.pkg) && it.pkg !in Db.adviceIgnored }) {
            val lim = Advice.suggestedLimit(s)
            card("${Apps.labelOf(a, s.pkg)}: günde $lim dk", "${s.reason}. Sınır hemen başlar.",
                listOf("Uygula" to { Db.edit(s.pkg) { it.limit = lim }; FocusService.poke(); Db.logInc("oneriOk"); a.toast("${Apps.labelOf(a, s.pkg)}: günde $lim dk"); reload() },
                    "Bu hafta değil" to { snooze(s.pkg); reload() },
                    "Bir daha gösterme" to { Db.adviceIgnored = Db.adviceIgnored + s.pkg; reload() }))
        }
        if (cards.size < 2 && w.esnetme == 0 && w.days >= 5 && d.prev.data.size >= 3 && d.cur.avg > 0 && d.cur.avg < d.prev.avg * 0.9 && !snoozed("ileri")) {
            val k = Auto.SOCIAL; val lim = Db.catLimit(k)
            if (lim > 15) card("Bir adım ileri", "Bu hafta hiç esnetmedin ve kullanım azaldı. Sosyal medya günlük hakkı $lim dk → ${lim - 15} dk olsun mu? Hemen başlar.",
                listOf("Uygula" to { Db.setCatLimit(k, lim - 15); FocusService.poke(); Db.logInc("oneriOk"); reload() }, "Bu hafta değil" to { snooze("ileri"); reload() }))
        }
        if (cards.isEmpty()) { c.addView(a.label("Şimdilik öneri yok. Veri biriktikçe (en az bir hafta) burada belirir.", 13.5f, Look.dim).apply { setLineSpacing(0f, 1.2f) }); return }
        cards.take(2).forEach { it() }
    }

    fun openMuhasebe(a: Activity) = a.startActivity(Intent(a, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, 1))
}

/** Ertesi gün başlayacak gevşetmeler */
object Bekleyen {
    class Item(val t: String, val k: String, val v: Int, val day: String, val text: String)

    fun list(): List<Item> = runCatching {
        val a = JSONArray(Db.flagStr("bekleyen").ifEmpty { "[]" })
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Item(o.getString("t"), o.getString("k"), o.optInt("v"), o.optString("d"), o.optString("x")) } }
    }.getOrDefault(emptyList())

    private fun save(l: List<Item>) = Db.setFlagStr("bekleyen", JSONArray().apply { l.forEach { put(JSONObject().put("t", it.t).put("k", it.k).put("v", it.v).put("d", it.day).put("x", it.text)) } }.toString())
    fun add(i: Item) = save(list().filter { it.t + it.k != i.t + i.k } + i)
    fun remove(i: Int) = save(list().filterIndexed { j, _ -> j != i })

    /** Günü gelenler uygulanır (gün değişince) */
    fun apply() {
        val today = Db.today()
        val (due, rest) = list().partition { it.day < today }
        if (due.isEmpty()) return
        for (i in due) runCatching {
            when (i.t) {
                "catRule" -> Db.setCatRule(i.k.toInt(), i.v)
                "catLim" -> Db.setCatLimit(i.k.toInt(), i.v)
                "appLim" -> Db.edit(i.k) { it.limit = i.v }
                "modeFr" -> { Db.modes.filter { Smart.isPlanMode(it.id) && i.k in it.block }.forEach { it.block.remove(i.k); it.friction.add(i.k) }; Db.saveModes() }
            }
        }
        save(rest); runCatching { FocusService.poke() }
    }
}

/** Rahat hafta: "silesim geliyor" yolu. 7 gün boyunca kapalılar bekletmeli (veli kuralları hariç). */
object Rahat {
    private const val WEEK = 7 * 86_400_000L
    private fun until() = Db.flagStr("rahatUntil").toLongOrNull() ?: 0L
    val active: Boolean get() = !Db.pinOn && until() > System.currentTimeMillis()
    fun daysLeft(): Int = (((until() - System.currentTimeMillis()) + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(0)
    fun justEnded(): Boolean { val u = until(); val n = System.currentTimeMillis(); return u in 1..n && n - u < 3 * 86_400_000L }
    fun start() { Db.setFlagStr("rahatUntil", (System.currentTimeMillis() + WEEK).toString()); Db.logInc("rahat"); runCatching { FocusService.poke() } }
    fun stop() { Db.setFlagStr("rahatUntil", System.currentTimeMillis().toString()); runCatching { FocusService.poke() } }
}
