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
    private const val DAY = 86_400_000L

    /** "Dayanabilirim" diyene: kısa, sakin, tatmin edici */
    private val DAYAN = listOf(
        "Allah sabredenlerle beraberdir. — Bakara 2/153",
        "Şüphesiz ki zorlukla beraber bir kolaylık vardır. — İnşirah 94/6",
        "Amellerin Allah katında en sevimlisi, az da olsa devamlı olanıdır. — Buhârî, Rikâk 18",
        "Kim sabretmeye çalışırsa Allah ona sabır verir. — Buhârî, Zekât 50",
        "Allah kimseye gücünün yetmeyeceği bir yük yüklemez. — Bakara 2/286",
        "Bugün dayandığın her an, yarın için biraz daha güç demek.",
        "En zor kısım ilk günler. Sonra yol kendiliğinden açılır.",
        "Vazgeçmediğin sürece kaybetmiş sayılmazsın.")

    /** "Çok sıkılıyorum" diyene: gaz veren ama abartmayan */
    private val GAZ = listOf(
        "Bu istek bir dalga gibi. Çoğu zaman 15-20 dakika içinde tepe yapar ve geçer. Üstünde dur, seni devirmesine izin verme.",
        "Sıkıntı, beynin alıştığı kolay hazzı araması. Haftalar içinde alışkanlık değişir, istek de zayıflar.",
        "İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit. — Buhârî, Rikâk 1",
        "Kaydırınca geçen yarım saat iz bırakmaz. Elinle yaptığın beş dakika bırakır.",
        "Güçlü kimse, öfkelendiği zaman kendine hâkim olandır. — Buhârî, Edeb 76",
        "Şu an sıkılman yolda olduğunu gösteriyor. Alışkanlık değişirken ilk hissedilen şey budur.",
        "Canın sıkılınca telefona değil, bir işe uzan. Sıkıntı oyalanınca değil, uğraşınca geçer.",
        "Hesaba çekilmeden önce kendinizi hesaba çekin. — Hz. Ömer")

    /** Sıkılınca: kişinin açık özelliklerinden; en çok seçilen öne çıkar */
    class Alt(val id: String, val text: String, val go: (Activity) -> Unit)

    private fun page(a: Activity, p: Int) = a.startActivity(Intent(a, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, p)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))

    fun alts(a: Activity): List<Alt> {
        val l = ArrayList<Alt>()
        l += Alt("pano", "Panoda bir resim yap") { page(it, MainActivity.P_PANO) }
        runCatching { Kart.init(a) }
        val due = runCatching { Kart.dueCards().size }.getOrDefault(0)
        if (Kart.decks.isNotEmpty()) l += Alt("kart", if (due > 0) "Kartlarla öğren · $due kart bekliyor" else "Kartlarla bir şeyler öğren") {
            it.startActivity(Intent(it, KartActivity::class.java).apply { if (due > 0) putExtra(KartActivity.EXTRA_REVIEW, true) else putExtra(KartActivity.EXTRA_MODE, "mix") }) }
        if (Db.featYol) l += Alt("hadis", "Günün hadisini oku") { page(it, MainActivity.P_YOL) }
        l += Alt("kuran", "Kur'an'dan bir sayfa ya da meal oku") { page(it, MainActivity.P_KURAN) }
        l += Alt("kitap", "Kitaplığından bir kitap aç ya da eğlenceli bir kitap yükle") { page(it, MainActivity.P_OKU) }
        l += Alt("paylas", "Alıntılarını ve favori hadislerini birine gönder") { it.startActivity(Intent(it, FavActivity::class.java)) }
        l += Alt("ara", "Bir arkadaşını ara, halini hatırını sor") { a2 -> runCatching { a2.startActivity(Intent(Intent.ACTION_DIAL)) } }
        l += Alt("yuru", "Kalk, abdest al, beş dakika yürü") { it.toast("Hadi bakalım. Dönünce iyi geleceğini göreceksin.") }
        return l.sortedByDescending { Db.flagInt("altN_${it.id}") }
    }

    // ---------------------------------------------------------------- ne zaman sorulur

    private fun esn(o: JSONObject) = o.optInt("acil") + o.optInt("kapiAcil") + o.optInt("loosen") + o.optInt("planLoose") + o.optInt("ltDevam") + o.optInt("nightDevam")

    /** Soru şartları: art arda esnetme, haftalık birikim, kullanımda sıçrama, pazar akşamı. Cevaptan sonra 3 gün sorulmaz. */
    fun dueReason(ctx: android.content.Context): String? {
        if (System.currentTimeMillis() - (Db.flagStr("konusAt").toLongOrNull() ?: 0L) < 3 * DAY) return null
        val t = esn(Db.logDay(Db.today()))
        if (t >= 3) return "Bugün $t kez esnettin."
        val w = weekStats()
        if (w.esnetme >= 5) return "Son 7 günde ${w.esnetme} kez esnettin."
        runCatching {
            val a = (1..7).mapNotNull { Gunluk.stored(ctx, it) }.filter { !it.empty }; val b = (8..14).mapNotNull { Gunluk.stored(ctx, it) }.filter { !it.empty }
            if (a.size >= 4 && b.size >= 4) { val x = a.sumOf { it.total } / a.size; val y = b.sumOf { it.total } / b.size
                if (y > 30 * 60_000 && x >= y * 1.3) return "Bu hafta kullanım geçen haftadan %${(x - y) * 100 / y} fazla." }
        }
        val c = java.util.Calendar.getInstance()
        if (c.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY && c.get(java.util.Calendar.HOUR_OF_DAY) >= 18) return "Haftanın muhasebesi."
        return null
    }

    private fun done(i: Int) { Db.setFlagStr("konusAt", System.currentTimeMillis().toString()); Db.setFlagStr("hisW", "${WeekActivity.weekKey()}:$i"); Db.logInc("his$i") }

    // ---------------------------------------------------------------- akış

    /** Konuşmanın adımı (ekran açıkken): 0 soru, 1 zorlanıyorum, 2 sıkılıyorum, 3 silesin mi, 4 gevşet, 5 mola, 10 iyi, 11 dayan, 12 seçti, 13 geçer */
    var step = 0
    private var shownAt = 0L

    private fun chip(a: Activity, t: String, strong: Boolean, click: () -> Unit) = a.label(t, 14.5f, if (strong) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10))
        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(18).toFloat(); if (strong) setColor(Look.accent) else setStroke(a.dp(1), Look.cardStroke) }
        setOnClickListener { a.buzz(); click() }
    }

    private fun flow(a: Activity, c: LinearLayout, views: List<android.view.View>) {
        var row: LinearLayout? = null
        views.forEachIndexed { i, v ->
            if (i % 2 == 0) { row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(4), 0, a.dp(4)) }; c.addView(row) }
            row!!.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 2 == 0) marginEnd = a.dp(5) else marginStart = a.dp(5) })
        }
    }

    private fun text(a: Activity, c: LinearLayout, t: String, size: Float = 16f, color: Int = Look.fg, top: Int = 4) =
        c.addView(a.label(t, size, color).apply { setLineSpacing(0f, 1.22f); setPadding(0, a.dp(top), 0, a.dp(6)) })

    private fun pick(l: List<String>) = l[((System.currentTimeMillis() / 60_000) % l.size).toInt()]

    /** reason: neden soruluyor (null: kişi kendisi açtı). close: konuşmayı kapat */
    fun draw(a: Activity, c: LinearLayout, d: Gosterge.Data, reason: String?, reload: () -> Unit, close: () -> Unit) {
        val hit = Hitap.word().let { if (it.isEmpty()) "" else ", $it" }
        if (Vicdan.acik) {
            text(a, c, Vicdan.kisa(), 15f, Look.accent, 0)
            c.addView(a.label("${Vicdan.BASLAT}  ›", 14f, Look.accent).apply { setPadding(0, 0, 0, a.dp(10)); setOnClickListener { a.buzz(); Vicdan.geriAc(a) { reload() } } })
        }
        fun go(s: Int) { step = s; shownAt = System.currentTimeMillis(); reload() }
        when (step) {
            0 -> {
                if (reason != null) text(a, c, reason, 13f, Look.gray, 0)
                text(a, c, "Bu hafta nasıl gidiyor$hit?", 18f)
                flow(a, c, listOf(chip(a, "İyi gidiyor", false) { done(0); go(10) }, chip(a, "Zorlanıyorum", false) { go(1) }))
            }
            1 -> {
                text(a, c, "Anlıyorum. Ne kadar zorlanıyorsun?", 17f)
                flow(a, c, listOf(chip(a, "Dayanabilirim", false) { done(1); Db.setFlagStr("hedef3", Db.today()); go(11) }, chip(a, "Çok sıkılıyorum", false) { go(2) }))
            }
            2 -> {
                text(a, c, pick(GAZ), 15.5f)
                text(a, c, "Şunlardan birini dene:", 13.5f, Look.gray, 6)
                for (x in alts(a)) c.addView(a.label("›  ${x.text}", 15.5f).apply {
                    setPadding(0, a.dp(9), 0, a.dp(9))
                    setOnClickListener { a.buzz(); Db.setFlagInt("altN_${x.id}", Db.flagInt("altN_${x.id}") + 1); Db.logInc("alt_${x.id}"); done(2); step = 12; x.go(a) }
                })
                c.addView(a.label("Hiçbiri iyi gelmiyor", 14.5f, Look.gray).apply { setPadding(0, a.dp(12), 0, a.dp(4)); setOnClickListener { a.buzz(); go(if (Vicdan.acik || Db.pinOn) 3 else 5) } })
            }
            // mola ancak buraya kadar gelen, seçenekleri deneyip yetmeyen kişiye önerilir
            5 -> {
                text(a, c, "Kısa bir ara iyi gelebilir.", 17f)
                text(a, c, "Molada günlük hakların 2 katına çıkar, planın kapalı saatleri bekletmeli olur. Uyku ve namaz aynı kalır.", 13.5f, Look.gray)
                flow(a, c, listOf(chip(a, "Mola ver", false) { done(2); Vicdan.sor(a) { step = 0; reload() } }, chip(a, "Yetmez, silesim geliyor", false) { go(3) }))
                c.addView(a.label("Vazgeçtim, dayanırım", 14.5f, Look.accent).apply { setPadding(0, a.dp(12), 0, a.dp(4)); setOnClickListener { a.buzz(); done(1); go(11) } })
            }
            3 -> {
                text(a, c, "Silesin mi geliyor?", 18f)
                flow(a, c, listOf(chip(a, "Evet", false) {
                    a.slowConfirm("Bir dakika", "Biraz bekle, sonra birlikte bakalım.", 15, force = true) { done(3); go(4) }
                }, chip(a, "Hayır, geçer", false) { done(2); go(13) }))
            }
            4 -> {
                if (Db.pinOn) { text(a, c, "Ayarlar veli kilidinde. Bunu velinle konuşalım; zorlandığın yeri ona söyle.", 15.5f); c.addView(closeLink(a, close)); return }
                text(a, c, "Silmeden önce, bir yol seçelim. Tek kuralı gevşetmek yarın başlar; tamamen kapatmak hemen, 7 gün sürer.", 15.5f)
                flow(a, c, listOf(chip(a, "Gevşetilecekleri seç", true) { gevset(a, d, false, reload = reload) }, chip(a, "7 gün tamamen kapat" + Vicdan.kalanGun(Vicdan.TAM).let { if (it > 0) " · $it gün sonra" else "" }, false) {
                    val kalan = Vicdan.kalanGun(Vicdan.TAM)
                    if (kalan > 0) Vicdan.hakYok(a, Vicdan.TAM, null)
                    else Pencere(a).setTitle("7 gün tamamen kapansın mı?").setMessage("Hiçbir kural uygulanmaz: bekleme, süre sınırı, uyku ve namaz modu durur. Menüler, namaz bildirimleri ve kullanım kaydı çalışır. 7 gün sonra planın kendiliğinden döner. Hak ${Vicdan.ARALIK} günde bir.")
                        .setNegativeButton("Vazgeç", null).setPositiveButton("Kapat") { _, _ -> Vicdan.basla(Vicdan.TAM); a.toast("Kapandı: 7 gün hiçbir kural yok"); go(14) }.show()
                }))
                pendingList(a, c, reload)
            }
            10 -> {
                text(a, c, "Elhamdülillah$hit. Böyle devam.", 17f)
                if (weekStats().let { it.esnetme == 0 && it.days >= 5 }) text(a, c, "Bu hafta hiç esnetmedin. İstersen Öneriler'den bir adım ileri gidebilirsin.", 13.5f, Look.dim)
                c.addView(closeLink(a, close))
            }
            11 -> {
                text(a, c, pick(DAYAN), 16f)
                text(a, c, "Küçük bir hedef: üç gün hiçbir kuralı esnetmeden dene.", 13.5f, Look.gray)
                // cevap hemen değiştirilemez: anlık istekle geri dönülmesin
                val ch = a.label("Cevabı değiştir", 13f, Look.dim).apply { setPadding(0, a.dp(10), 0, 0); visibility = android.view.View.INVISIBLE
                    setOnClickListener { a.buzz(); Db.setFlagStr("konusAt", ""); Db.setFlagStr("hedef3", ""); go(1) } }
                c.addView(ch)
                val wait = 10_000 - (System.currentTimeMillis() - shownAt)
                if (wait <= 0) ch.visibility = android.view.View.VISIBLE else ch.postDelayed({ ch.visibility = android.view.View.VISIBLE }, wait)
                c.addView(closeLink(a, close))
            }
            12 -> { text(a, c, "Hayırlı olsun. Döndüğünde buradayım.", 16f); c.addView(closeLink(a, close)) }
            13 -> { text(a, c, pick(DAYAN), 16f); text(a, c, "Geçer. Ne zaman istersen en alttaki \"Bir sorun mu var?\"a dokun.", 13.5f, Look.gray); c.addView(closeLink(a, close)) }
            14 -> { text(a, c, "Kurallar kapandı. Bir hafta sonra kendiliğinden geri gelir; o zaman zorlandığın yerleri tek tek konuşuruz.", 15.5f); c.addView(closeLink(a, close)) }
        }
    }

    private fun closeLink(a: Activity, close: () -> Unit) = a.label("Kapat", 14f, Look.accent).apply { setPadding(0, a.dp(12), 0, 0); setOnClickListener { a.buzz(); step = 0; close() } }

    /** Üç gün esnetmeden: tuttuysa bir kez tebrik (null: gösterilecek bir şey yok) */
    fun hedefNote(): String? {
        val s = Db.flagStr("hedef3"); if (s.isEmpty()) return null
        val days = (0 until 4).map { Gun.key(it) }.filter { it >= s }
        if (days.size < 4) return null
        Db.setFlagStr("hedef3", "")
        return if (days.all { esn(Db.logDay(it)) == 0 }) "Üç gün hiçbir kuralı esnetmedin. Maşallah, devam." else null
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
        return Week(e, n, WeekActivity.weekKey().hashCode().let { if (it < 0) -it else it })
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

    fun gevset(a: Activity, d: Gosterge.Data, wait: Boolean = true, veli: Boolean = false, reload: () -> Unit) {
        if (Db.pinOn && !veli) { a.withParent("Kural gevşesin mi?") { gevset(a, d, false, true, reload) }; return }
        val ks = kurallar(d)
        if (ks.isEmpty()) { a.toast("Gevşetilecek bir kural bulamadım"); return }
        a.choose("Neyi gevşetelim?\nEn çok kullandıkların üstte. Değişiklik yarın başlar.", ks.map { it.text }) { w ->
            val k = ks[w]
            val ok = { Pencere(a).setTitle("Emin misin?").setMessage("${k.text}\n\nYarın başlar; o zamana kadar vazgeçebilirsin.")
                    .setNegativeButton("Vazgeç", null).setPositiveButton("Evet, yarın başlasın") { _, _ -> Db.logInc("loosen"); Bekleyen.add(k.item); a.toast("Yarın başlayacak"); reload() }.show(); Unit }
            if (wait) a.slowConfirm("Gevşetilsin mi?", k.text, 10, force = true) { ok() } else ok()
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
            listOf("Gevşetilecekleri seç" to { gevset(a, d, true, reload = reload) }, "Bu hafta değil" to { snooze("esn"); reload() }))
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
        // gece işi alışkanlığa döndüyse: sınırı değil saati konuş
        val gc = Gece.haftaGece()
        if (cards.size < 2 && gc >= 4 && !snoozed("gece")) card("Gece işi alışkanlık oluyor", "Son 7 gecenin $gc gecesinde uyku saatinde girdin. İşlerini gündüz bitir: akşam için belli bir iş saati koy. Gerçekten geç çalışıyorsan uyku saatini düzelt.",
            listOf("Saatlerimi düzenle" to { a.startActivity(Intent(a, SmartActivity::class.java)) }, "Bu hafta değil" to { snooze("gece"); reload() }))
        // en zor saat: oyalanmanın en yoğun saati (son 7 günün kaydından); akıllı plan bu saate göre kurulabilir
        if (cards.size < 2 && !snoozed("saat")) runCatching {
            val days = (1..7).mapNotNull { Gunluk.stored(a, it) }.filter { !it.empty }
            if (days.size >= 4) {
                val dh = LongArray(24)
                days.forEach { d0 -> listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME).forEach { k -> d0.kindHours[k]?.let { for (i in 0 until 24) dh[i] += it[i] } } }
                val h = dh.indices.maxByOrNull { dh[it] } ?: 0; val avg = dh[h] / days.size
                if (avg >= 20 * 60_000) card(String.format(java.util.Locale.US, "En zor saatin %02d:00–%02d:00", h, (h + 1) % 24),
                    "Son ${days.size} günde bu saatte günde ortalama ${Usage.fmt(avg)} sosyal medya, video ya da oyun. Akıllı plan bu saati hedeflerse genel bir sınırdan daha az zorlar ve daha çok işe yarar.",
                    listOf("Akıllı planı aç" to { a.startActivity(Intent(a, SmartActivity::class.java)) }, "Bu hafta değil" to { snooze("saat"); reload() }))
            }
        }
        for (i in runCatching { BildirimOneri.list(a) }.getOrDefault(emptyList()).take(1)) card("${Apps.labelOf(a, i.pkg)} bildirimleri", "${i.n} bildirim geldi, hiçbirini açmadın. Gereksizse kapatmak dikkatini korur.",
            listOf("Bak" to { BildirimOneri.menu(a, i) { reload() } }, "Böyle kalsın" to { Db.setFlag("nbIgn_${i.pkg}", true); reload() }))
        if (cards.isEmpty()) { c.addView(a.label("Şimdilik öneri yok. Veri biriktikçe (en az bir hafta) burada belirir.", 13.5f, Look.dim).apply { setLineSpacing(0f, 1.2f) }); return }
        cards.take(2).forEach { it() }
    }

    /** Mola ver › Silesim geliyor: konuşmayı o sorudan açar */
    fun openSilesim(a: Activity) = a.startActivity(Intent(a, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, 1).putExtra("silesim", true))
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

    fun sil(t: String, k: String) { if (list().any { it.t == t && it.k == k }) save(list().filterNot { it.t == t && it.k == k }) }
    fun deger(t: String, k: String): Int? = list().firstOrNull { it.t == t && it.k == k }?.v

    /** Uygulamanın günlük süresi: azaltmak hemen, artırmak ya da kaldırmak yarın. Yarına kaldıysa true */
    fun appSure(pkg: String, ad: String, v: Int, veli: Boolean = false): Boolean {
        val cur = Db.cfg(pkg).limit
        if (cur == 0 && v > 0) yeniKondu("appLim", pkg)
        if (!veli && cur > 0 && (v == 0 || v > cur) && !yeni("appLim", pkg)) { Db.logInc("loosen"); add(Item("appLim", pkg, v, Db.today(), if (v == 0) "$ad süresiz" else "$ad günde $v dk")); return true }
        sil("appLim", pkg); if (v != cur) Db.edit(pkg) { it.limit = v }; return false
    }
    /** Yeni konan kural denemedir: ilk 24 saat hemen geri alınır */
    private fun yeniKondu(t: String, k: String) = Db.setFlagStr("yk_$t$k", "${System.currentTimeMillis()}")
    private fun yeni(t: String, k: String): Boolean = System.currentTimeMillis() - (Db.flagStr("yk_$t$k").toLongOrNull() ?: 0L) in 0..DENEME

    private const val DENEME = 24 * 60 * 60_000L
    // ---- "bugünlük aç": kişinin o uygulamaya kendi koyduğu engel, bekleme ve süre gün bitene kadar durur. Haftada 2; veli PIN'i varken yok
    const val BUGUNLUK = 2
    fun bugunluk(pkg: String): Boolean = !Db.pinOn && Db.flagStr("bgAc_$pkg") == Db.today()
    private fun acilan(now: Long = System.currentTimeMillis()): List<Long> = Db.flagStr("bgAcN").split(',').mapNotNull { it.toLongOrNull() }.filter { now - it in 0 until 7 * 86_400_000L }
    fun bugunlukKalan(): Int = (BUGUNLUK - acilan().size).coerceAtLeast(0)
    fun bugunlukAc(pkg: String): Boolean { if (Db.pinOn || bugunlukKalan() == 0) return false
        Db.setFlagStr("bgAcN", (acilan() + System.currentTimeMillis()).joinToString(",")); Db.setFlagStr("bgAc_$pkg", Db.today()); Db.logInc("loosen"); FocusService.poke(); return true }
    /** Eski bir kural gevşerken: yarın kalıcı olarak ya da 60 saniye bekleyip yalnız bugün */
    private fun nasil(a: Activity, pkg: String, ad: String, kalici: String, yarin: () -> Unit, done: () -> Unit) { val k = bugunlukKalan()
        if (bugunluk(pkg)) { yarin(); return }
        a.choose("$ad\nYarını beklemek zorunda değilsin.", listOf(kalici, if (k > 0) "Bugünlük aç · 60 sn bekle (bu hafta $k hak)" else "Bugünlük aç · bu haftaki hakkın bitti")) { i ->
            if (i == 0) yarin() else if (k > 0) a.slowConfirm("$ad bugünlük açılsın mı?", "Kendi koyduğun kural bugün durur, yarın kendiliğinden geri gelir. Plan ve uyku saatleri değişmez.", 60, force = true) { bugunlukAc(pkg); a.toast("$ad bugün açık"); done() } } }

    /** Her açılışta bekleme ("appFr") ya da tam engel ("appBl"): koymak hemen, kaldırmak yarın. Yarına kaldıysa true */
    fun kural(t: String, pkg: String, ad: String, ac: Boolean, veli: Boolean = false): Boolean {
        fun yaz(v: Boolean) = Db.edit(pkg) { if (t == "appBl") it.block = v else it.friction = v }
        val var_ = Db.cfg(pkg).let { if (t == "appBl") it.block else it.friction }
        if (ac) { sil(t, pkg); if (!var_) { yaz(true); yeniKondu(t, pkg) }; return false }
        if (!var_) return false
        if (veli || yeni(t, pkg)) { sil(t, pkg); yaz(false); return false }
        Db.logInc("loosen"); add(Item(t, pkg, 0, Db.today(), if (t == "appBl") "$ad engeli kalkar" else "$ad beklemesi kalkar")); return true
    }
    /** Uygulama menüsündeki satır: yarın kalkacaksa öyle yazar, dokununca vazgeçilir */
    fun kuralAdi(t: String, pkg: String, kaldir: String, koy: String): String = when {
        deger(t, pkg) != null -> (if (t == "appBl") "Engel" else "Bekleme ekranı") + " yarın kalkacak · vazgeç"
        Db.cfg(pkg).let { if (t == "appBl") it.block else it.friction } -> kaldir
        else -> koy
    }
    fun kuralSor(a: Activity, t: String, pkg: String, ad: String, done: () -> Unit) {
        val var_ = Db.cfg(pkg).let { if (t == "appBl") it.block else it.friction }
        fun bitti() { FocusService.poke(); done() }
        when {
            deger(t, pkg) != null -> { sil(t, pkg); a.toast("Vazgeçildi, kural sürüyor"); bitti() }
            !var_ -> Auto.muzikSor(a, pkg, ad) { kural(t, pkg, ad, true); bitti() }
            Db.pinOn -> a.withParent(if (t == "appBl") "$ad engeli kalksın mı?" else "$ad beklemesi kalksın mı?") { kural(t, pkg, ad, false, true); bitti() }
            yeni(t, pkg) -> { kural(t, pkg, ad, false); bitti() }
            else -> nasil(a, pkg, ad, "Yarın kalksın", { if (kural(t, pkg, ad, false)) a.toast("Yarın kalkacak. Vazgeçmek için yine dokun"); bitti() }) { bitti() }
        }
    }

    /** Günlük kısa video sınırı: aynı kural */
    fun kisaHak(v: Int, veli: Boolean = false): Boolean { val cur = KisaHak.hak
        if (cur == 0 && v > 0) yeniKondu("kvHak", "")
        if (!veli && KisaHak.gevsek(v, cur) && !yeni("kvHak", "")) { Db.logInc("loosen"); add(Item("kvHak", "", v, Db.today(), if (v == 0) "Kısa video sınırı kalkar" else "Kısa video ${KisaHak.yazi(v)}")); return true }
        sil("kvHak", ""); if (v != cur) KisaHak.hak = v; return false }
    /** İş ve ders süresi: aynı kural */
    fun isSure(v: Int, veli: Boolean = false): Boolean {
        val n = v.coerceIn(0, 600)
        if (!veli && n > Db.workCap) { if (deger("workCap", "") != n) Db.logInc("loosen"); add(Item("workCap", "", n, Db.today(), "İş ve ders günde $n dk")); return true }
        if (n < Db.workCap || veli) { sil("workCap", ""); Db.workCap = n }
        return false
    }
    fun appSureSor(a: Activity, pkg: String, ad: String, v: Int, done: () -> Unit) {
        fun yaz(veli: Boolean) { if (appSure(pkg, ad, v, veli)) a.toast("Yarın başlayacak. Vazgeçmek için: Muhasebe"); FocusService.poke(); done() }
        val cur = Db.cfg(pkg).limit
        if (Db.pinOn && cur > 0 && (v == 0 || v > cur)) a.withParent("$ad süresi gevşesin mi?") { yaz(true) }
        else if (cur > 0 && (v == 0 || v > cur) && !yeni("appLim", pkg)) nasil(a, pkg, ad, if (v == 0) "Yarın süresiz olsun" else "Yarın $v dk olsun", { yaz(false) }) { FocusService.poke(); done() }
        else if (cur == 0 && v > 0) Auto.muzikSor(a, pkg, ad) { yaz(false) } else yaz(false)
    }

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
                "workCap" -> Db.workCap = i.v
                "koruma" -> Koruma.yaz(false)
                "kvHak" -> KisaHak.hak = i.v
                "appFr" -> Db.edit(i.k) { it.friction = false }
                "appBl" -> Db.edit(i.k) { it.block = false }
                "modeFr" -> { Db.modes.filter { Smart.isPlanMode(it.id) && i.k in it.block }.forEach { it.block.remove(i.k); it.friction.add(i.k) }; Db.saveModes() }
            }
        }
        save(rest); runCatching { FocusService.poke() }
    }
}
