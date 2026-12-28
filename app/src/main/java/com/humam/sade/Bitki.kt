package com.humam.sade

/**
 * Bahçedeki çiçekler: her amelin kendi yeri vardır. Yapıldıkça boy atar ve boyu hiç küçülmez; ara verilince
 * yavaşça kapanır, solup gitmez, bir kez yapınca eski boyuyla yeniden açar. "Az ama devamlı" olan böyle görünür.
 */
class Bitki(val n: Int, val ara: Int, val bugun: Boolean) {
    /** 0 kapalı tomurcuk … 1 tam açık: son yapılandan beri kaç tam gün boş geçti */
    val acik: Float get() = ACIK.getOrElse(ara) { 0f }
    /** Devam edilen günlerle büyür: ilk gün .62, kırkıncı günde 1.2 */
    val boy: Float get() = .62f + .58f * kotlin.math.sqrt((n / 40f).coerceIn(0f, 1f))
    /** Aynı kökten açan çiçek: 21 günde ikinci, 40 günde üçüncü */
    val kac: Int get() = if (n >= 40) 3 else if (n >= 21) 2 else 1

    companion object {
        private val ACIK = floatArrayOf(1f, .82f, .6f, .42f, .28f, .17f, .08f)
        val AD = listOf("Sabah namazı", "Öğle namazı", "İkindi namazı", "Akşam namazı", "Yatsı namazı", "Kur'an", "Zikir", "Dua", "Tefekkür", "Hadis", "Yazı", "Kitap", "Gece namazı", "Arapça")
        private val YOL = mapOf(5 to "kuran", 6 to "zikir", 9 to "hadis", 11 to "kitap", 13 to "arapca")
        fun yapti(i: Int, o: org.json.JSONObject): Boolean = when (i) {
            in 0..4 -> o.optBoolean("f$i"); 5 -> o.optInt("kuran") > 0 || o.optInt("meal") > 0; 6 -> (0..39).any { o.optInt("z$it") > 0 }
            7 -> o.optBoolean("dua"); 8 -> o.optBoolean("tefekkur"); 9 -> o.optBoolean("hadis"); 10 -> o.optBoolean("yazdi"); 11 -> o.optInt("kitap") > 0; 12 -> o.optBoolean("geceN"); else -> o.optBoolean("arapca") }
        private fun gorunur(i: Int) = if (i < 5) Yol.on("namaz") else YOL[i]?.let { Yol.on(it) || (i == 5 && Yol.on("meal")) } ?: true

        /** Dünün sonuna kadar olan durum: günde bir kez, en son sayılandan beri geçen günler eklenir */
        private fun gecmis(): List<IntArray> {
            val p = Db.flagStr("bitki").split('|'); val bos = List(AD.size) { intArrayOf(0, 0) }
            val eski = if (p.size == 2) p[1].split(';').map { s -> s.split(',').let { intArrayOf(it[0].toIntOrNull() ?: 0, it.getOrNull(1)?.toIntOrNull() ?: 0) } } else emptyList()
            val l = bos.mapIndexed { i, b -> eski.getOrNull(i) ?: b }
            if (p[0] == Yol.dayKey()) return l
            val once = if (p.size == 2) p[0].replace("-", "") else ""
            for (g in 59 downTo 1) { val k = Yol.dayKey(g); if (once.isNotEmpty() && k < once) continue
                val o = Yol.day(k); // mazeret her vakti kendi işaretiyle korur; Kur'an çiçeğini yalnız bütün gün mazeretliyse
                val tam = Mazeret.count(o) == 5; fun ozur(i: Int) = if (i < 5) o.optBoolean("m$i") else i == 5 && tam
                for (i in l.indices) { val x = l[i]; if (yapti(i, o)) { x[0]++; x[1] = 0 } else if (x[0] > 0 && !ozur(i)) x[1] = minOf(x[1] + 1, 999) } }
            Db.setFlagStr("bitki", "${Yol.dayKey()}|${l.joinToString(";") { "${it[0]},${it[1]}" }}"); return l
        }
        /** Bahçe baştan başlarken: bugüne kadarki çiçekler */
        fun sifirla() = Db.setFlagStr("bitki", "${Yol.dayKey()}|" + List(AD.size) { "0,0" }.joinToString(";"))
        fun liste(): List<Bitki?> { val o = Yol.day(); return gecmis().mapIndexed { i, x -> val b = yapti(i, o); if (!gorunur(i) || (x[0] == 0 && !b)) null else Bitki(x[0] + if (b) 1 else 0, if (b) 0 else x[1], b) } }
        /** Çiçeğe dokununca */
        fun soz(i: Int, b: Bitki): String = "${AD[i]} çiçeğin. " + when { b.bugun -> "Bugün de suladın."; b.acik > .7f -> "Devam ettikçe büyür."; b.acik > 0f -> "Kapanmaya başladı; bir kez yapınca yeniden açar."; else -> "Kapandı ama kökü sağlam; bir kez yapınca eski boyuyla açar." }
    }
}
