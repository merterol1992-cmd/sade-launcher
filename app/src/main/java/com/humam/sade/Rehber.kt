package com.humam.sade

import org.json.JSONObject

/**
 * Rehber: Ahiret Yolum kayıtlarına bakıp eksiğe göre tavsiye ve haftalık hedef önerir.
 * Telefonda çalışan basit kurallardır; kaynaklı ayet/hadislerle konuşur.
 */
object Rehber {
    val VAKIT = arrayOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")

    /** Vakte göre hadis/ayet (metin, kaynak) */
    private val NAMAZ_SOZ: Array<List<Pair<String, String>>> = arrayOf(
        listOf( // sabah
            "Sabah namazını kılan, Allah'ın koruması altındadır." to "Müslim, Mesâcid 261",
            "Münafıklara en ağır gelen namaz yatsı ve sabah namazıdır. Bu ikisinde ne (sevap) olduğunu bilselerdi emekleyerek de olsa gelirlerdi." to "Buhârî, Ezân 34; Müslim, Mesâcid 252",
            "Kim iki serin vakit namazını (sabah ve ikindi) kılarsa cennete girer." to "Buhârî, Mevâkît 26; Müslim, Mesâcid 215",
            "Kim yatsıyı cemaatle kılarsa gecenin yarısını, sabahı da cemaatle kılarsa gecenin tamamını ihya etmiş gibidir." to "Müslim, Mesâcid 260"),
        listOf( // öğle
            "Amellerin Allah'a en sevimlisi, vaktinde kılınan namazdır." to "Buhârî, Mevâkît 5; Müslim, Îmân 137",
            "Beş vakit namaz, kapısının önünden akan bir nehirde günde beş kez yıkanmak gibidir." to "Buhârî, Mevâkît 6; Müslim, Mesâcid 283",
            "Sabır ve namazla Allah'tan yardım dileyin." to "Bakara 2:45"),
        listOf( // ikindi
            "İkindi namazını terk edenin ameli boşa gider." to "Buhârî, Mevâkît 15",
            "İkindi namazını kaçıran, ailesi ve malı elinden alınmış gibidir." to "Buhârî, Mevâkît 14; Müslim, Mesâcid 200",
            "Namazlara ve orta namaza devam edin." to "Bakara 2:238"),
        listOf( // akşam
            "Amellerin Allah'a en sevimlisi, vaktinde kılınan namazdır." to "Buhârî, Mevâkît 5; Müslim, Îmân 137",
            "Gündüzün iki ucunda ve gecenin ilk saatlerinde namaz kıl; iyilikler kötülükleri giderir." to "Hûd 11:114"),
        listOf( // yatsı
            "Münafıklara en ağır gelen namaz yatsı ve sabah namazıdır. Bu ikisinde ne (sevap) olduğunu bilselerdi emekleyerek de olsa gelirlerdi." to "Buhârî, Ezân 34; Müslim, Mesâcid 252",
            "Kim yatsıyı cemaatle kılarsa gecenin yarısını ihya etmiş gibidir." to "Müslim, Mesâcid 260",
            "Gündüzün iki ucunda ve gecenin ilk saatlerinde namaz kıl; iyilikler kötülükleri giderir." to "Hûd 11:114"),
    )
    private val KURAN_SOZ = listOf(
        "Kur'an okuyun; çünkü o, kıyamet günü okuyanlara şefaatçi olarak gelecektir." to "Müslim, Müsâfirîn 252",
        "Sizin en hayırlınız Kur'an'ı öğrenen ve öğretendir." to "Buhârî, Fezâilü'l-Kur'ân 21")
    private val ZIKIR_SOZ = listOf(
        "Rabbini anan ile anmayanın durumu, diri ile ölünün durumu gibidir." to "Buhârî, Daavât 66",
        "Bilesiniz ki kalpler ancak Allah'ı anmakla huzur bulur." to "Ra'd 13:28")
    private val DEVAM_SOZ = "Amellerin Allah'a en sevimlisi, az da olsa devamlı olanıdır." to "Buhârî, Rikâk 18; Müslim, Müsâfirîn 216"
    private val ILIM_SOZ = "Kim ilim öğrenmek için bir yola girerse, Allah ona cennete giden yolu kolaylaştırır." to "Müslim, Zikir 38"

    // ---------------------------------------------------------------- veriler

    /** Son n tamamlanmış gün (dün dahil, bugün hariç) */
    private fun days(n: Int): List<JSONObject> = (1..n).map { Yol.day(Yol.dayKey(it)) }

    /** Kayıt girilmiş günler (uygulama kullanılmadan önceki günleri saymamak için) */
    private fun recorded(l: List<JSONObject>) = l.filter { Yol.touched(it) || Mazeret.count(it) == 5 }

    class VakitStat(val idx: Int, val done: Int, val total: Int) { val rate get() = if (total == 0) 1f else done.toFloat() / total }

    fun namazStats(n: Int): List<VakitStat> {
        val d = recorded(days(n))
        return (0..4).map { i -> VakitStat(i, d.count { it.optBoolean("f$i") }, d.count { !it.optBoolean("m$i") }) }
    }

    // ---------------------------------------------------------------- tavsiye

    /** key: hedefin anahtarı (namaz0..4, kuran, meal, zikir, hadis, kitap); target: 7 günde kaç gün */
    class Advice(val key: String, val title: String, val why: String, val text: String, val src: String, val target: Int)

    /** Eksiklere göre sıralı tavsiyeler (en önemlisi başta). Yeterli kayıt yoksa boş. */
    fun advices(): List<Advice> {
        val d = recorded(days(14))
        if (d.size < 4) return emptyList()
        val out = ArrayList<Pair<Float, Advice>>()   // (öncelik, tavsiye) küçük olan önce
        val day = (System.currentTimeMillis() / 86_400_000L).toInt()
        if (Yol.on("namaz")) {
            for (st in namazStats(14)) {
                if (!Ahiret.vakitOn(st.idx) || st.total < 4 || st.rate >= 0.86f) continue
                val soz = NAMAZ_SOZ[st.idx][day % NAMAZ_SOZ[st.idx].size]
                val target = (Math.ceil(st.rate * 7.0).toInt() + 2).coerceIn(3, 7)
                out += st.rate to Advice("namaz${st.idx}", "${VAKIT[st.idx]} namazı",
                    "Son ${st.total} günde ${st.done} kez işaretlendi.", soz.first, soz.second, target)
            }
        }
        fun rateOf(f: (JSONObject) -> Boolean) = d.count(f).toFloat() / d.size
        if (Yol.on("kuran")) {
            val r = rateOf { it.optInt("kuran") > 0 || it.optInt("meal") > 0 || Mazeret.count(it) == 5 }
            if (r < 0.5f) { val s = KURAN_SOZ[day % 2]; out += (0.3f + r) to Advice("kuran", "Her gün Kur'an", "Son ${d.size} günün ${d.count { it.optInt("kuran") > 0 || it.optInt("meal") > 0 }} gününde okundu.", s.first, s.second, 5) }
        }
        if (Yol.on("zikir")) {
            val r = rateOf { Yol.met("zikir", it) == true }
            if (r < 0.5f) { val s = ZIKIR_SOZ[day % 2]; out += (0.5f + r) to Advice("zikir", "Günlük zikir", "Son ${d.size} günde ${d.count { Yol.met("zikir", it) == true }} gün tamamlandı.", s.first, s.second, 4) }
        }
        if (Yol.on("hadis")) {
            val r = rateOf { it.optBoolean("hadis") }
            if (r < 0.4f) out += (0.6f + r) to Advice("hadis", "Günün hadisi", "Son ${d.size} günde ${d.count { it.optBoolean("hadis") }} gün okundu.", ILIM_SOZ.first, ILIM_SOZ.second, 4)
        }
        if (Yol.on("namaz") && Ahiret.kazaOn && Db.flagInt("kaza") > 0) {
            out += 0.7f to Advice("kaza", "Kaza namazı", "${Db.flagInt("kaza")} vakit kaza kaydın var. Günde bir kaza, bir yılda 365 vakit eder.", DEVAM_SOZ.first, DEVAM_SOZ.second, 5)
        }
        return out.sortedBy { it.first }.map { it.second }
    }

    /** Eksik yokken: devam teşviki */
    fun praise(): Pair<String, String>? {
        val d = recorded(days(14))
        if (d.size < 7) return null
        val n = d.filter { Yol.met("namaz", it) != null }
        if (n.size < 7) return null
        val full = n.count { Yol.met("namaz", it) == true }
        return if (full >= n.size - 1) "Son ${n.size} günde beş vakit tamam." to "${DEVAM_SOZ.first} (${DEVAM_SOZ.second})" else null
    }

    fun sozFor(key: String): Pair<String, String> = when {
        key.startsWith("namaz") -> NAMAZ_SOZ[key.removePrefix("namaz").toIntOrNull()?.coerceIn(0, 4) ?: 0].random()
        key == "kuran" -> KURAN_SOZ.random()
        key == "zikir" -> ZIKIR_SOZ.random()
        key == "hadis" -> ILIM_SOZ
        key == "oruc" -> "Ameller pazartesi ve perşembe günleri arz edilir; amelimin oruçluyken arz edilmesini isterim." to "Tirmizî, Savm 44"
        else -> DEVAM_SOZ
    }

    // ---------------------------------------------------------------- haftalık hedef

    class Goal(val key: String, val title: String, val target: Int, val start: String)

    fun goal(): Goal? {
        val o = runCatching { JSONObject(Yol.text("rehberGoal")) }.getOrNull() ?: return null
        val g = Goal(o.optString("k"), o.optString("t"), o.optInt("n", 5), o.optString("s"))
        // 7 gün dolunca biter (sonuç ayrıca saklanır)
        return if (daysSince(g.start) >= 7) { finish(g); null } else g
    }

    fun setGoal(a: Advice) {
        Yol.setText("rehberGoal", JSONObject().put("k", a.key).put("t", a.title).put("n", a.target).put("s", Yol.dayKey()).toString())
    }

    fun clearGoal() = Yol.setText("rehberGoal", "")

    /** Hedefin gün sayısı içinde tutturulan günler */
    fun progress(g: Goal): Int {
        val n = daysSince(g.start).coerceIn(0, 6)
        return (0..n).count { doneOn(g.key, Yol.day(Yol.dayKey(it))) }
    }

    fun daysLeft(g: Goal): Int = (6 - daysSince(g.start)).coerceAtLeast(0)

    fun doneOn(key: String, o: JSONObject): Boolean = when {
        key.startsWith("namaz") -> key.removePrefix("namaz").let { o.optBoolean("f$it") || o.optBoolean("m$it") }
        key == "kuran" -> o.optInt("kuran") > 0 || o.optInt("meal") > 0
        key == "zikir" -> Yol.met("zikir", o) == true
        key == "hadis" -> o.optBoolean("hadis")
        key == "kaza" -> o.optBoolean("kazaK")
        key == "oruc" -> o.optBoolean("oruc") || o.optBoolean("kaza")
        else -> false
    }

    /** Biten hedefin sonucu: son 8 hedef saklanır */
    private fun finish(g: Goal) {
        val done = (0..6).count { off -> doneOn(g.key, Yol.day(shift(g.start, off))) }
        val l = runCatching { org.json.JSONArray(Yol.text("rehberPast", "[]")) }.getOrDefault(org.json.JSONArray())
        l.put(JSONObject().put("t", g.title).put("n", g.target).put("d", done).put("s", g.start))
        while (l.length() > 8) l.remove(0)
        Yol.setText("rehberPast", l.toString())
        clearGoal()
    }

    fun past(): List<String> {
        val l = runCatching { org.json.JSONArray(Yol.text("rehberPast", "[]")) }.getOrDefault(org.json.JSONArray())
        return (0 until l.length()).reversed().map { val o = l.getJSONObject(it); "${o.optString("t")}: ${o.optInt("d")}/${o.optInt("n")}" + if (o.optInt("d") >= o.optInt("n")) " ✓" else "" }
    }

    private val fmt = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
    private fun daysSince(key: String): Int {
        val s = runCatching { fmt.parse(key)!!.time }.getOrNull() ?: return 99
        val t = runCatching { fmt.parse(Yol.dayKey())!!.time }.getOrNull() ?: return 99
        return ((t - s + 3_600_000L) / 86_400_000L).toInt()
    }
    private fun shift(key: String, d: Int): String {
        val c = java.util.Calendar.getInstance(); runCatching { c.time = fmt.parse(key)!! }
        c.add(java.util.Calendar.DAY_OF_MONTH, d); return fmt.format(c.time)
    }
}
