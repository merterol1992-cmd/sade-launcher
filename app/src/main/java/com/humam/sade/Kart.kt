package com.humam.sade

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tekrar kartları (aralıklı tekrar). Desteler ve kartlar telefonda kalır (İnternet yok).
 * Zamanlama SM-2'nin sadeleştirilmiş hâli: iyi bilinen kart giderek seyrek gelir, unutulan yarın tekrar gelir.
 * Günler Yol.dayNo() ile sayılır (yerel takvim günü).
 */
object Kart {
    class Card(val id: Long, var f: String, var b: String, var due: Int = 0, var iv: Int = 0, var ef: Float = 2.5f, var reps: Int = 0, var lapses: Int = 0) {
        /** Okunuş (Arapça), kaynak (ayet yeri, hadis kitabı) ve kelime kelime karşılıklar */
        var okunus = ""; var src = ""; var words: List<Pair<String, String>> = emptyList()
        /** Son değerlendirme (oturumdaki ilk gösterimde): 0 bilemedim, 1 zor, 2 iyi, 3 kolay; -1 hiç */
        var lg = -1
        /** Bilinemediği (ya da zor geldiği) gün; başka bir gün bilinince "bilemediklerim"den çıkar */
        var ld = -1
        val isNew get() = reps == 0
        fun json(): JSONObject = JSONObject().put("id", id).put("f", f).put("b", b).put("d", due).put("i", iv).put("e", ef.toDouble()).put("r", reps).put("l", lapses).apply {
            if (lg >= 0) put("g", lg); if (ld >= 0) put("ld", ld)
            if (okunus.isNotEmpty()) put("ok", okunus)
            if (src.isNotEmpty()) put("sr", src)
            if (words.isNotEmpty()) put("w", JSONArray().apply { words.forEach { put(JSONArray().put(it.first).put(it.second)) } })
        }
    }
    /** kind: kart düzenleme alanlarını belirler. 0 genel (ön/arka), 1 Arapça, 2 hadis */
    class Deck(val id: Long, var name: String, val cards: MutableList<Card> = mutableListOf(), var src: String = "", var kind: Int = 0, var shuffle: Boolean = true) {
        /** Arşivdeki deste günlük tekrara ve karışık çalışmaya girmez; arşivlendiği gün (tekrar günleri donar) */
        var archivedAt = -1
        val archived get() = archivedAt >= 0
        fun json(): JSONObject = JSONObject().put("id", id).put("n", name).put("s", src).put("k", kind).put("sh", shuffle).put("ar", archivedAt).put("c", JSONArray().apply { cards.forEach { put(it.json()) } })
    }
    const val GENEL = 0; const val ARAPCA = 1; const val HADIS = 2
    val KINDS = listOf("Genel: ön yüz ve arka yüz", "Arapça: ifade, anlam, kelime kelime meal", "Hadis: metin ve kaynak")

    /** Puan: 0 tekrar (bilemedim), 1 zor, 2 iyi, 3 kolay */
    val GRADES = arrayOf("Bilemedim", "Zor", "İyi", "Kolay")

    private var sp: SharedPreferences? = null
    val decks = mutableListOf<Deck>()
    private var loaded = false

    fun init(ctx: Context) {
        if (loaded) return
        sp = ctx.applicationContext.getSharedPreferences("kartlar", Context.MODE_PRIVATE)
        decks.clear()
        runCatching {
            val a = JSONArray(sp!!.getString("decks", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val cs = o.optJSONArray("c") ?: JSONArray()
                decks += Deck(o.getLong("id"), o.optString("n"), (0 until cs.length()).map { k ->
                    val c = cs.getJSONObject(k)
                    Card(c.getLong("id"), c.optString("f"), c.optString("b"), c.optInt("d"), c.optInt("i"), c.optDouble("e", 2.5).toFloat(), c.optInt("r"), c.optInt("l")).apply {
                        okunus = c.optString("ok"); src = c.optString("sr"); lg = c.optInt("g", -1); ld = c.optInt("ld", -1)
                        c.optJSONArray("w")?.let { w -> words = (0 until w.length()).map { i -> w.getJSONArray(i).let { it.optString(0) to it.optString(1) } } }
                    }
                }.toMutableList(), o.optString("s"), o.optInt("k", -1),
                    // 1.2.16 öncesi eklenen hazır desteler: kütüphanedeki varsayılan (siyer hariç karışık)
                    if (o.has("sh")) o.optBoolean("sh") else o.optString("s").let { it.startsWith("a:") && it != "a:siyer" }).also { it.archivedAt = o.optInt("ar", -1); if (it.kind < 0) upgrade(it) }
            }
        }
        // 1.2.19: karışık varsayılan oldu; o güne kadarki desteler bir kez karışığa alınır (siyer kronolojik kalır)
        if (!sp!!.getBoolean("mix1", false)) {
            decks.forEach { if (it.src != "a:siyer") it.shuffle = true }
            sp!!.edit().putBoolean("mix1", true).apply(); save()
        }
        loaded = true
    }

    /** Önceki sürümün hazır desteleri: okunuş, anlam ve kaynak ayrı alanlara; Arapça'ya kelime kelime meal eklenir. Tekrar günleri korunur. */
    internal fun upgrade(d: Deck) {
        d.kind = when (d.src) { "arapca" -> ARAPCA; "hadis" -> HADIS; else -> GENEL }
        for (c in d.cards) when (d.kind) {
            ARAPCA -> {
                val i = Yol.ARABIC_KURAN.indexOfFirst { it.ar == c.f }
                if (i >= 0) c.words = Kelime.ready(i)
                val parts = c.b.split("\n\n", limit = 2)
                val cut = parts.getOrNull(1)?.lastIndexOf("\n— ") ?: -1
                if (cut > 0) { c.okunus = parts[0]; c.b = parts[1].substring(0, cut); c.src = parts[1].substring(cut + 3) }
            }
            HADIS -> c.b.lastIndexOf("\n— ").let { cut -> if (cut > 0) { c.src = c.b.substring(cut + 3); c.b = c.b.substring(0, cut) } }
        }
    }

    /** Hadis kartının ön yüzü: metnin başı (hatırlatıcı yazılmadıysa) */
    fun hint(t: String): String = t.substringBefore(":").takeIf { it.length in 12..70 && t.contains(":") }?.let { "$it: …" }
        ?: if (t.length <= 24) t.substringBefore(' ') + " …" else t.take(minOf(70, t.length * 2 / 3)).substringBeforeLast(' ') + " …"

    fun save() { sp?.edit()?.putString("decks", JSONArray().apply { decks.forEach { put(it.json()) } }.toString())?.apply() }

    /** Testler için: belleği sıfırla */
    internal fun resetForTest() { decks.clear(); loaded = true }

    fun on(): Boolean = Db.flag("featKart", true)
    fun today(): Int = Yol.dayNo()

    /** Günde en çok kaç yeni kart (Ayarlar › Okuma ve öğrenme › Gelişmiş) */
    val newPerDay get() = Db.flagInt("kartNew").takeIf { it in 1..100 } ?: 10

    /** Bugün başlanan yeni kart sayısı */
    private fun newToday(): Int = Db.logDay(Db.today()).optInt("kartYeni")

    /** Arşivde olmayan desteler: günlük tekrar, bilemediklerim ve karışık çalışma bunlardan */
    fun active(): List<Deck> = decks.filter { !it.archived }
    fun archivedDecks(): List<Deck> = decks.filter { it.archived }

    /** Arşivle: tekrar günleri donar. Geri alınca arşivde geçen gün kadar ileri kayar, birikmiş yığın çıkmaz. */
    fun archive(d: Deck) { if (!d.archived) { d.archivedAt = today(); save() } }
    fun unarchive(d: Deck) {
        if (!d.archived) return
        val shift = (today() - d.archivedAt).coerceAtLeast(0)
        d.cards.forEach { if (!it.isNew) it.due += shift }
        d.archivedAt = -1; save()
    }

    /** Karışık çalışmada seçili desteler (hatırlanır); seçim boşsa ya da seçilenlerin hepsi silinmiş/arşivdeyse bütün aktif desteler */
    fun mixDecks(): List<Deck> {
        val ids = Db.flagStr("kartMix").split(",").mapNotNull { it.toLongOrNull() }.toSet()
        return active().filter { it.id in ids }.ifEmpty { active() }
    }
    fun setMixDecks(l: List<Deck>) = Db.setFlagStr("kartMix", l.joinToString(",") { it.id.toString() })

    /** Bugün hangi desteden kaç yeni kart başlandı: "gün|deste:n,deste:n" */
    private fun dayMap(key: String): Map<Long, Int> = Db.flagStr(key).split('|').let { p -> if (p.size == 2 && p[0] == today().toString())
        p[1].split(',').mapNotNull { e -> e.split(':').let { if (it.size == 2) (it[0].toLongOrNull() ?: return@mapNotNull null) to (it[1].toIntOrNull() ?: 0) else null } }.toMap() else emptyMap() }
    private fun dayAdd(key: String, id: Long, n: Int) { val m = dayMap(key) + (id to (dayMap(key)[id] ?: 0) + n); Db.setFlagStr(key, "${today()}|" + m.entries.joinToString(",") { "${it.key}:${it.value}" }) }

    /**
     * Günün yeni kart payı destelere paylaştırılır; destede ve toplamda aynı sayı görünür (eskiden her deste payın tamamını kendine sayıyordu).
     * Sıra her gün bir kayar: deste sayısı paydan çoksa sondakiler hiç gelmiyordu. Dönüş: destede bugün kalan yeni kart.
     */
    fun shares(): Map<Long, Int> {
        val act = active(); if (act.isEmpty()) return emptyMap()
        val began = dayMap("kartYeniD"); val extra = dayMap("kartBonusD")
        val l = act.drop(today() % act.size) + act.take(today() % act.size)
        val cap = l.associate { it.id to fresh(it) + (began[it.id] ?: 0) }
        val give = HashMap<Long, Int>(); var left = newPerDay + bonusToday()
        while (left > 0) { var any = false
            for (d in l) if (left > 0 && (give[d.id] ?: 0) < cap.getValue(d.id)) { give[d.id] = (give[d.id] ?: 0) + 1; left--; any = true }
            if (!any) break }
        var room = (newPerDay + bonusToday() + extra.values.sum() - newToday()).coerceAtLeast(0)
        return l.associate { d -> val n = ((give[d.id] ?: 0) + (extra[d.id] ?: 0) - (began[d.id] ?: 0)).coerceIn(0, minOf(room, fresh(d))); room -= n; d.id to n }
    }

    /** Destenin bugünkü sayısı */
    fun dueIn(d: Deck, pay: Map<Long, Int> = shares()): Int = if (d.archived) 0 else today().let { t -> d.cards.count { !it.isNew && it.due <= t } } + (pay[d.id] ?: 0)

    /** Bugünün tekrar listesi: vakti gelenler + günlük yeni kart payı */
    fun dueCards(deck: Deck? = null): List<Pair<Deck, Card>> {
        val t = today()
        if (deck?.archived == true) return emptyList()
        val src = if (deck != null) listOf(deck) else active()
        val due = src.flatMap { d -> d.cards.filter { !it.isNew && it.due <= t }.map { d to it } }.sortedBy { it.second.due }
        val pay = shares()
        val fresh = src.flatMap { d -> d.cards.filter { it.isNew }.let { if (d.shuffle) it.shuffled() else it }.take(pay[d.id] ?: 0).map { d to it } }
        return order(due + fresh)
    }

    /**
     * Desteler birbirine karışır: her adımda kalan kart sayısına göre rastgele bir desteden sıradaki kart gelir.
     * Karışık destenin kendi içi de karışır; sıralı destenin (siyer gibi) kendi sırası korunur.
     */
    fun order(list: List<Pair<Deck, Card>>, rnd: java.util.Random = java.util.Random()): List<Pair<Deck, Card>> {
        if (list.size < 2) return list
        // her destenin kartları 0..1 aralığına eşit aralıkla yayılır (biraz oynatılarak) ve hepsi birlikte sıralanır:
        // 50 kartlık desteden 5, 20 kartlıktan 2 gelir; aynı desteden art arda yığılma olmaz, ilk 10 kart da oranı korur
        val groups = list.groupBy { it.first.id }.values.map { g -> if (g.first().first.shuffle) g.shuffled(rnd) else g }
        return groups.flatMap { g -> g.mapIndexed { i, p -> (i + 0.5 + (rnd.nextDouble() - 0.5) * 0.8) / g.size to p } }
            .sortedBy { it.first }.map { it.second }
    }

    // ---------------------------------------------------------------- bilemediklerim, serbest çalışma, ek yeni kart

    /** Bilemediklerim: oturumdaki ilk gösterimde "bilemedim" ya da "zor" denen kartlar; ilk seferde bilinince listeden çıkar */
    fun weak(c: Card) = c.lg in 0..1 || (c.lg < 0 && c.lapses > 0 && c.iv <= 1)
    fun weakCards(deck: Deck? = null): List<Pair<Deck, Card>> = (if (deck != null) listOf(deck) else active()).flatMap { d -> d.cards.filter { weak(it) }.map { d to it } }
    /** Bilinemeyenler önce, "zor" denenler sonra; her grup kendi içinde karışık */
    fun orderWeak(l: List<Pair<Deck, Card>>): List<Pair<Deck, Card>> = l.partition { it.second.lg != 1 }.let { (a, b) -> order(a) + order(b) }
    fun allCards(): List<Pair<Deck, Card>> = active().flatMap { d -> d.cards.map { d to it } }
    fun newLeft(): Int = active().sumOf { d -> d.cards.count { it.isNew } }
    fun learning(d: Deck) = d.cards.count { !it.isNew && it.iv < 7 && !weak(it) }
    fun fresh(d: Deck) = d.cards.count { it.isNew }

    /**
     * Serbest çalışmada cevap: tekrar günü değişmez, ama "bilemedim" denen kart yarından geç gelmesin diye öne çekilir.
     * Bugün bilinemeyen kart bugün bilinse de "bilemediklerim"de kalır: cevap az önce görüldü, asıl ölçü başka bir gün hatırlamak.
     */
    fun practiced(c: Card, g: Int) {
        Db.logInc("kartSerbest")
        if (g <= 1) mark(c, g) else if (c.ld != today()) c.lg = g
        if (g == 0 && !c.isNew) c.due = minOf(c.due, today() + 1)
        save()
    }
    private fun mark(c: Card, g: Int) { c.lg = g; c.ld = if (g <= 1) today() else -1 }

    /** Bugün ek yeni kart ("+10 yeni kart"): günün payına eklenir, ertesi gün sıfırlanır */
    fun bonusToday(): Int = Db.flagStr("kartBonus").split(":").let { if (it.size == 2 && it[0] == today().toString()) it[1].toIntOrNull() ?: 0 else 0 }
    fun addBonus(n: Int, d: Deck? = null) = if (d != null) dayAdd("kartBonusD", d.id, n) else Db.setFlagStr("kartBonus", "${today()}:${bonusToday() + n}")

    fun dueCount(): Int = if (!on()) 0 else dueCards().size

    /**
     * Cevap: kartın bir sonraki tekrar günü. Kart her durumda o gün için okunmuş sayılır; bilemedim: yarın yine gelir.
     * Aynı turda yeniden sorulmaz (az kart kalınca aynı kart art arda geliyordu); isteyen tur bitince bilemediklerini çalışır.
     */
    fun answer(c: Card, g: Int) {
        val t = today()
        mark(c, g)
        if (c.isNew) { Db.logInc("kartYeni"); decks.firstOrNull { d -> d.cards.any { it === c } }?.let { dayAdd("kartYeniD", it.id, 1) } }
        Db.logInc("kart")
        when (g) {
            0 -> { c.lapses++; c.iv = 0; c.ef = (c.ef - 0.2f).coerceAtLeast(1.3f); c.reps = maxOf(1, c.reps); c.due = t + 1; save(); return }
            1 -> { c.ef = (c.ef - 0.15f).coerceAtLeast(1.3f); c.iv = maxOf(1, Math.round(c.iv * 1.2f)) }
            // dün bilinemeyip bugün bilinen kart yarın yine gelir (eskiden yeni kartta 3-6 gün sonraya atlıyordu)
            2 -> c.iv = if (relearning(c)) 1 else when (c.reps) { 0 -> 1; 1 -> 3; else -> maxOf(c.iv + 1, Math.round(c.iv * c.ef)) }
            else -> if (relearning(c)) c.iv = 2 else { c.ef = (c.ef + 0.15f).coerceAtMost(3f); c.iv = when (c.reps) { 0 -> 3; 1 -> 6; else -> maxOf(c.iv + 2, Math.round(c.iv * c.ef * 1.3f)) } }
        }
        c.iv = c.iv.coerceAtMost(365)
        c.reps++
        c.due = t + c.iv
        save()
    }

    /** Bilinemedi ve henüz doğru cevaplanmadı */
    private fun relearning(c: Card) = c.iv == 0 && c.reps > 0

    /** Bir sonraki aralığın kısa yazısı (düğmelerin altında): "1 gün", "6 gün" */
    fun preview(c: Card, g: Int): String {
        val copy = Card(c.id, c.f, c.b, c.due, c.iv, c.ef, c.reps, c.lapses)
        if (g == 0) return "1 gün"
        val t = today()
        val ef0 = copy.ef
        when (g) {
            1 -> copy.iv = maxOf(1, Math.round(copy.iv * 1.2f))
            2 -> copy.iv = if (relearning(copy)) 1 else when (copy.reps) { 0 -> 1; 1 -> 3; else -> maxOf(copy.iv + 1, Math.round(copy.iv * ef0)) }
            else -> copy.iv = if (relearning(copy)) 2 else when (copy.reps) { 0 -> 3; 1 -> 6; else -> maxOf(copy.iv + 2, Math.round(copy.iv * (ef0 + 0.15f).coerceAtMost(3f) * 1.3f)) }
        }
        val d = copy.iv.coerceAtMost(365)
        if (t < 0) return ""
        return when { d < 30 -> "$d gün"; d < 365 -> "${d / 30} ay"; else -> "1 yıl" }
    }

    fun newDeck(name: String, src: String = "", kind: Int = GENEL): Deck = Deck(Goals.newId(), name, src = src, kind = kind).also { decks += it; save() }

    fun addCard(d: Deck, f: String, b: String): Card = Card(Goals.newId() + d.cards.size, f.trim(), b.trim()).also { d.cards += it; save() }

    /** Kitaplardan ve favorilerden yapılan kartların destesi */
    fun fromText(t: String, source: String) {
        val d = decks.firstOrNull { it.src == "alinti" } ?: newDeck("Kitaplardan", "alinti")
        addCard(d, hint(t), t).src = source
        save()
    }

    /** Öğrenilen: en az bir kez bilinmiş ve aralığı 7 günü geçmiş kartlar */
    fun learned(d: Deck) = d.cards.count { it.iv >= 7 }
    fun doneToday(): Int = Db.logDay(Db.today()).optInt("kart")

    // ---------------------------------------------------------------- hazır desteler

    /** Uygulamadaki içerikten deste: Kur'an'dan Arapça ifadeler, hadisler */
    /** Uygulamanın içindeki hazır desteler (assets/kartlar klasöründeki txt dosyaları, içe aktarma biçiminde): anahtar, ad, tür */
    val LIBRARY = listOf(
        Triple("siyer", "Siyer-i Nebî (27)", GENEL), Triple("sahabe", "Sahabe (21)", GENEL), Triple("tarih", "İslam tarihinden ibretler (20)", GENEL),
        Triple("peygamberler", "Peygamberler (20)", GENEL), Triple("peygambersahne", "Peygamber kıssaları (36)", GENEL),
        Triple("erkeksahabe", "Erkek sahabiler (32)", GENEL), Triple("hanimsahabe", "Hanım sahabiler (28)", GENEL), Triple("esma", "Esmâ-ül Hüsnâ (29)", ARAPCA), Triple("kavramlar", "Kur'an kavramları (20)", GENEL),
        Triple("fikih", "Namaz ve abdest · Hanefî (17)", GENEL), Triple("tecvid", "Tecvid (15)", GENEL),
        Triple("matematik", "Matematik formülleri (25)", GENEL), Triple("ingilizce", "Akademik İngilizce (30)", GENEL))

    val READY: List<Pair<String, String>> get() = listOf("ezber" to "Ezber ayetlerim", "gunluk" to "Günlük Arapça (61)", "arapca" to "Kur'an'dan Arapça (50 ifade)", "hadis" to "Hadisler (77)", "sozler" to "Ana ekrandaki sözler") +
        LIBRARY.filter { !Dil.ceviri || dosya(Db.appCtx, it.first) != null }.map { "a:${it.first}" to it.second }
    /** Destenin metni seçili dilde; o dilde yoksa null (deste gösterilmez) */
    private fun dosya(c: Context, ad: String): String? = runCatching { (if (Dil.ceviri) Dil.dosya(c, "kartlar/$ad.txt") else c.assets.open("kartlar/$ad.txt"))?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull()

    fun hasReady(key: String) = decks.any { it.src == key }

    /** Hazır destenin kartları (kaydetmeden; önizleme için). Ezber ayetleri için Kur'an metni yüklü olmalı. */
    fun buildReady(ctx: Context, key: String): Deck {
        val name = READY.firstOrNull { it.first == key }?.second?.substringBefore(" (") ?: "Deste"
        val d = Deck(Goals.newId(), name, src = key)
        if (key.startsWith("a:")) {
            val lib = LIBRARY.firstOrNull { "a:${it.first}" == key } ?: return d
            d.kind = lib.third
            d.shuffle = lib.first != "siyer"   // siyer kronolojik kalsın
            val text = dosya(ctx, lib.first) ?: ""
            var n = 0L
            for (a in parse(text, d.kind)) d.cards += Card(d.id + (n++), a[0], a[1]).also { it.okunus = a[2]; it.src = a[3]; if (d.kind == ARAPCA) it.words = wordsOf(a[0], a[4]) }
            return d
        }
        var n = 0L
        fun add(f: String, b: String, source: String) = Card(d.id + (n++), f, b).also { it.src = source; d.cards += it }
        when (key) {
            // Ahiret Yolum'daki listeler: hazır olanlar ve kullanıcının eklediği
            // günlük Arapça (Ahiret Yolum'daki liste ve eklenenler): arka yüzde ne zaman söyleneceği de var
            "gunluk" -> { d.kind = ARAPCA; Yol.arabicAll().forEach { (it, w) -> add(it.ar, it.anlam + if (it.ne.isNotEmpty()) "\n\n" + Dil.t("Ne zaman: ${it.ne}") else "", it.yer).apply { okunus = it.okunus; words = w } } }
            "arapca" -> { d.kind = ARAPCA; Yol.ARABIC_KURAN.forEachIndexed { i, it -> add(it.ar, it.anlam, it.yer).apply { okunus = it.okunus; words = Kelime.ready(i) } } }
            "hadis" -> { d.kind = HADIS; Yol.hadisAll().forEach { (t, s) -> add(hint(Dil.t(t)), t, s) } }
            "ezber" -> {
                // Ahiret Yolum'daki Kur'an ezberleri: her ayet bir kart. Ön yüz: yeri ve ilk kelimeleri; arka: ayetin tamamı ve meali
                if (!Quran.ready) Quran.load(ctx)
                for (e in Yol.ezberler()) {
                    val r = EzberUi.range(e) ?: continue
                    for (g in r) {
                        val ar = Quran.ar.getOrNull(g) ?: continue
                        val head = ar.split(' ').filter { it.isNotBlank() }.take(3).joinToString(" ")
                        add("${Quran.ref(g)}\n$head …", ar + "\n\n" + (Quran.tr.getOrNull(g) ?: ""), Quran.ref(g))
                    }
                }
            }
            "sozler" -> Content.items().forEach { s -> val (t, src) = Content.split(s); if (t.isNotBlank()) add(hint(Dil.t(t)), t, src) }
            else -> Yol.BENNA.forEachIndexed { i, t -> add("On Tavsiye ${i + 1}", t, Yol.BENNA_SRC) }
        }
        return d
    }

    fun addReady(key: String, ctx: Context? = null): Deck? {
        if (hasReady(key)) return null
        val d = buildReady(ctx ?: Db.appCtx, key)
        if (d.cards.isEmpty()) return null
        decks += d; save()
        return d
    }

    // ---------------------------------------------------------------- içe / dışa aktarma

    /**
     * Metin biçimi: her satır bir kart, alanlar " | " ile ayrılır. Kart içindeki yeni satır: \n
     *  Genel:  ön yüz | arka yüz | kaynak (isteğe bağlı)
     *  Arapça: Arapça | anlam | okunuş | kaynak
     *  Hadis:  hadis metni | kaynak
     * Sekmeyle ayrılmış (Excel/Sheets'ten yapıştırma) ve ";" ile ayrılmış satırlar da okunur.
     */
    /** Kelime kelime anlam alanı ("Rabbim / bana artır / ilim"): Arapçanın kelimeleriyle sırayla eşleşir */
    fun wordsOf(ar: String, m: String): List<Pair<String, String>> {
        if (m.isBlank()) return emptyList()
        val ms = m.split("/").map { it.trim() }
        return Kelime.split(ar).mapIndexed { i, w -> w to ms.getOrElse(i) { "" } }
    }

    fun formatHelp(kind: Int): String = when (kind) {
        ARAPCA -> "Arapça | anlam | okunuş | kaynak | kelime kelime anlam (isteğe bağlı, / ile)"
        HADIS -> "hadis metni | kaynak"
        else -> "ön yüz | arka yüz | kaynak (isteğe bağlı)"
    }

    private fun esc(s: String) = s.replace("|", "/").replace("\r", "").replace("\n", "\\n")
    private fun unesc(s: String) = s.replace("\\n", "\n").trim()

    fun export(d: Deck): String = buildString {
        append("# ${d.name} · ${formatHelp(d.kind)}\n")
        for (c in d.cards) append(when (d.kind) {
            ARAPCA -> listOf(c.f, c.b, c.okunus, c.src, c.words.joinToString(" / ") { it.second }).dropLastWhile { it.isEmpty() }
            HADIS -> listOf(c.b, c.src)
            else -> listOfNotNull(c.f, c.b, c.src.takeIf { it.isNotEmpty() })
        }.joinToString(" | ") { esc(it) }).append('\n')
    }

    /** Satırları kartlara çevirir; (ön, arka, okunuş, kaynak). Boş ve # ile başlayan satırlar atlanır. */
    fun parse(text: String, kind: Int): List<Array<String>> { val src = clean(text); val pipes = src.any { it.contains('|') }
        return (if (kind == GENEL) src.flatMap { unjoin(it) } else src).mapNotNull { raw ->
        val l = raw.trim().removePrefix("-").removePrefix("•").trim()
        if (l.isEmpty() || l.startsWith("#")) return@mapNotNull null
        // satırlar "|" ile geldiyse aradaki noktalı virgüllü açıklama cümlesi kart sanılmasın
        val sep = when { l.contains('|') -> "|"; l.contains('\t') -> "\t"; !pipes && l.contains(';') -> ";"; else -> return@mapNotNull null }
        val p = l.split(sep).map { unesc(it) }
        when (kind) {
            ARAPCA -> if (p.size >= 2 && p[0].isNotEmpty() && p[1].isNotEmpty()) arrayOf(p[0], p[1], p.getOrElse(2) { "" }, p.getOrElse(3) { "" }, p.getOrElse(4) { "" }) else null
            HADIS -> if (p[0].isNotEmpty()) arrayOf(hint(p[0]), p[0], "", p.getOrElse(1) { "" }, "") else null
            else -> if (p.size >= 2 && p[0].isNotEmpty() && p[1].isNotEmpty()) arrayOf(p[0], p[1], "", p.getOrElse(2) { "" }, "") else null
        }
    } }

    /** Yapay zekâ cevabındaki süsler: tablo çizgileri ve başlığı, kod bloğu işaretleri, kalın yazı, sıra numaraları */
    internal fun clean(text: String): List<String> {
        val out = text.lines().map { it.trim() }.filterNot { it.startsWith("```") || (it.contains('|') && it.all { c -> c in "|-: " }) }.map { l ->
            var s = l.replace("**", "")
            if (s.startsWith("|")) s = s.removePrefix("|").trim().removeSuffix("|").trim()
            s
        }.filterNot { l -> val k = l.lowercase(java.util.Locale("tr")); HEADS.any { h -> k.startsWith(h) } || (Dil.ceviri && l.lowercase(Dil.yerel).let { e -> HEADS.any { h -> e.startsWith(Dil.t(h).lowercase(Dil.yerel)) } }) }
        // "1. … 2. … 3. …": yalnız satırların hepsi sırayla numaralıysa silinir ("1. Dünya Savaşı" gibi sorular bozulmasın)
        val num = Regex("^(\\d{1,3})[.)]\\s+"); val rows = out.filter { it.contains('|') }
        val seq = rows.size >= 3 && rows.withIndex().all { (i, s) -> num.find(s)?.groupValues?.get(1)?.toInt() == i + 1 }
        return if (seq) out.map { if (it.contains('|')) it.replace(num, "") else it } else out
    }
    private val HEADS = listOf("ön yüz | arka yüz", "ön yüz|arka yüz", "soru | cevap", "soru|cevap", "hadis | kaynak", "hadis metni | kaynak", "arapça | türkçe", "arapça | anlam", "söz | kaynak", "örnek:")

    /** Aynı kart mı: noktalama ve boşluk farkı sayılmaz */
    fun sameKey(s: String) = s.lowercase(java.util.Locale("tr")).filter { it.isLetterOrDigit() || it in '\u064B'..'\u0652' }

    /**
     * Kopyalarken satır sonları kaybolup tüm kartlar tek satıra yapışırsa ("soru? | cevap. Soru? | cevap.")
     * ayırır: iki "|" arasındaki parçada son cümle bir sonraki kartın ön yüzüdür.
     */
    internal fun unjoin(line: String): List<String> {
        val segs = line.split('|').map { it.trim() }
        if (segs.size < 4) return listOf(line)
        val out = ArrayList<String>()
        var q = segs[0]
        for (i in 1 until segs.size) {
            val s = segs[i]
            if (i == segs.size - 1) { out += "$q | $s"; break }
            // son cümle sonu (. ! ? … ve ardından boşluk): ondan sonrası yeni soru
            val m = Regex("[.!?…][\"”')\\]]?\\s+").findAll(s).lastOrNull()
            if (m == null) { q = "$q | $s"; continue }   // ayrılamadı: olduğu gibi bırak
            out += "$q | ${s.substring(0, m.range.first + 1).trim()}"
            q = s.substring(m.range.last + 1).trim()
        }
        return out
    }

    /** Satırları desteye ekler; aynı ön yüzlü kart varsa atlar. Eklenen sayı. */
    fun import(d: Deck, text: String): Int = addParsed(d, parse(text, d.kind))

    fun addParsed(d: Deck, list: List<Array<String>>): Int {
        var n = 0
        for (a in list) {
            if (d.cards.any { it.f == a[0] && it.b == a[1] }) continue
            addCard(d, a[0], a[1]).apply { okunus = a[2]; src = a[3]; if (d.kind == ARAPCA) words = wordsOf(a[0], a[4]) }
            n++
        }
        save(); return n
    }

    val LEVELS = listOf("Genel", "İlkokul", "Ortaokul", "Lise", "Üniversite")
    private const val MARK = "KART SATIRLARI:"
    /** Panodaki metin bizim komutumuz mu (cevap sanılmasın) */
    fun isPrompt(s: String) = listOf(MARK, "hepsini tek bir kod bloğu içinde ver").any { it in s || Dil.t(it).trim('.') in s }
    /** Kısa konu değil, uzun not yapıştırılmış */
    fun isNote(s: String) = s.trim().length > 160

    /**
     * Yapay zekâya verilecek komut; cevabı doğrudan okunur. have: destedeki kartlar (aynısı gelmesin).
     * İlkeler: her kart tek bilgi sorar, cevap kısa ve tek anlamlıdır, konu kolaydan zora baştan sona kapsanır.
     */
    fun prompt(kind: Int, topic: String = "[KONU]", count: Int = 30, level: Int = 0, have: List<String> = emptyList()): String = govde(kind, topic, count, level, have)
    private fun govde(kind: Int, topic: String, count: Int, level: Int, have: List<String>): String = buildString {
        fun yaz(s: String) { append(Dil.t(s)) }
        val what = when (kind) { ARAPCA -> "Arapça kelime ve ifade kartı"; HADIS -> "hadis"; else -> "tekrar kartı" }
        if (isNote(topic)) yaz("Aşağıdaki nottan $count $what hazırla. Yalnız nottaki bilgiyi kullan, dışarıdan ekleme yapma; not yetmiyorsa daha az yaz.\n\nNOT:\n$topic\n")
        else yaz("Konu: $topic\nBu konuda $count $what hazırla.\n")
        if (level in 1 until LEVELS.size) yaz("Seviye: ${LEVELS[level].lowercase(java.util.Locale("tr"))} öğrencisi. Dili ve zorluğu buna göre ayarla.\n")
        yaz("\nKurallar:\n")
        when (kind) {
            ARAPCA -> yaz("- Arapçayı tam harekeli yaz.\n- En çok işe yarayanlardan başla.\n- Kaynak yalnız ayet ya da hadisse yazılır (sure adı ve numarası); değilse boş bırak, uydurma.\n" +
                "- Son alanda Arapçadaki her kelimenin karşılığını aynı sırayla, / ile ayırarak yaz; sayısı kelime sayısına eşit olsun.\n")
            HADIS -> yaz("- Yalnız sahih ya da hasen, kaynağını bildiğin hadisleri yaz; emin değilsen o hadisi atla.\n- Kaynakta kitap, bölüm ve numara olsun.\n- Metin kısa ve akılda kalıcı olsun, hadisin anlamını değiştirme.\n")
            else -> yaz("- Her kart tek bir bilgi sorsun; \"nelerdir\" diye uzun liste isteme, onu ayrı kartlara böl.\n- Soru tek başına anlaşılsın ve tek doğru cevabı olsun.\n- Cevap en çok bir iki kısa cümle.\n" +
                "- Tanım, neden, karşılaştırma ve örnek sorularını karıştır; konuyu kolaydan zora kapsa.\n- Emin olmadığın bilgiyi yazma.\n")
        }
        if (have.isNotEmpty()) yaz("- Şunlar zaten var, tekrar yazma: ${have.takeLast(40).joinToString("; ") { it.replace('\n', ' ').replace('|', '/').take(60) }}\n")
        yaz("\nBiçim: her kart tek satır, alanlar | ile ayrılır. Metnin içinde | kullanma. Numara, başlık, tablo ve açıklama yazma. Satırların hepsini tek bir kod bloğu içinde ver.\n\n$MARK\n")
        yaz(when (kind) {
            ARAPCA -> "Arapça | Türkçe anlamı | okunuşu | kaynak | kelime kelime anlam\nÖrnek: رَبِّ زِدْنِي عِلْمًا | Rabbim, ilmimi artır. | Rabbi zidnî ilmâ | Tâhâ 20/114 | Rabbim / bana artır / ilim"
            HADIS -> "Hadisin Türkçe metni | Kaynak\nÖrnek: Ameller niyetlere göredir. | Buhârî, Bed'ü'l-vahy 1"
            else -> "Ön yüz | Arka yüz\nÖrnek: Kalbin kanı akciğere gönderen bölümü hangisidir? | Sağ karıncık."
        })
    }

    /** Arapça ifade kartında ön yüz sağdan sola yazılır */
    fun isArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }
}
