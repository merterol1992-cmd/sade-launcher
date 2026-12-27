package com.humam.sade

/**
 * Kullanıcının hazır listelere eklediği maddeler: Ahiret Yolum'daki günün hadisi ve günün Arapçası, ana ekrandaki sözler.
 * Hazır liste uygulamada kalır; eklenenler kartlarla aynı satır biçiminde (alanlar " | ") ayrı saklanır ve listelere katılır.
 * Böylece yapay zekâya hazırlatılan yüzlerce madde tek tek yazılmadan içe aktarılır, aynı biçimle dışa aktarılır.
 */
object Liste {
    const val HADIS = "hadis"; const val ARAPCA = "arapca"; const val SOZ = "soz"
    val ALL = listOf(HADIS, ARAPCA, SOZ)

    private fun key(k: String) = when (k) { HADIS -> "yolHadisEk"; ARAPCA -> "yolArapcaEk"; else -> "sozEk" }
    fun kind(k: String) = if (k == ARAPCA) Kart.ARAPCA else Kart.HADIS
    fun title(k: String) = when (k) { HADIS -> "Günün hadisi"; ARAPCA -> "Günün Arapçası"; else -> "Ana ekran sözleri" }
    fun unit(k: String) = when (k) { HADIS -> "hadis"; ARAPCA -> "ifade"; else -> "söz" }
    fun format(k: String) = if (k == ARAPCA) "Arapça | anlam | okunuş | kaynak | kelime kelime anlam (/ ile, kelime sırasıyla)"
        else if (k == HADIS) "hadis metni | kaynak" else "söz | kaynak"

    /** Kullanıcının eklediği maddeler; her biri (ön, metin/anlam, okunuş, kaynak, kelime anlamları) */
    fun items(k: String): List<Array<String>> = Kart.parse(Db.flagStr(key(k)), kind(k))

    /** Uygulamanın hazır listesi, aynı biçimde */
    fun builtin(k: String): List<Array<String>> = when (k) {
        HADIS -> Icerik.AHIRET_HADIS.map { arrayOf("", it.first, "", it.second, "") }
        ARAPCA -> Yol.ARABIC.map { a -> arrayOf(a.ar, a.anlam, a.okunus, a.yer, a.words.joinToString(" / ") { it.second }) }
        else -> Content.seed().map { s -> Content.split(s).let { (t, src) -> arrayOf("", t, "", src, "") } }
    }

    private fun esc(s: String) = s.replace("|", "/").replace("\r", "").replace("\n", "\\n").trim()
    fun line(k: String, a: Array<String>): String =
        (if (k == ARAPCA) listOf(a[0], a[1], a[2], a[3], a.getOrElse(4) { "" }) else listOf(a[1], a[3]))
            .map { esc(it) }.dropLastWhile { it.isEmpty() }.joinToString(" | ")

    private fun same(k: String, a: Array<String>) = (if (k == ARAPCA) a[0] else a[1]).filter { it.isLetterOrDigit() }

    private fun save(k: String, list: List<Array<String>>) = Db.setFlagStr(key(k), list.joinToString("\n") { line(k, it) })

    /** Metindeki satırları ekler; hazır listede ya da daha önce eklenmiş olanları atlar. Eklenen sayı. */
    fun add(k: String, text: String): Int {
        val have = (builtin(k) + items(k)).map { same(k, it) }.toHashSet()
        val fresh = Kart.parse(text, kind(k)).filter { have.add(same(k, it)) }
        if (fresh.isNotEmpty()) save(k, items(k) + fresh)
        return fresh.size
    }

    fun remove(k: String, i: Int) { val l = items(k).toMutableList(); if (i in l.indices) { l.removeAt(i); save(k, l) } }
    fun clear(k: String) = Db.setFlagStr(key(k), "")

    fun export(k: String, withBuiltin: Boolean): String = buildString {
        append("# ${title(k)} · ${format(k)}\n")
        for (a in (if (withBuiltin) builtin(k) else emptyList()) + items(k)) append(line(k, a)).append('\n')
    }

    fun prompt(k: String, topic: String, count: Int = 30): String = komut(k, topic, count).joinToString("") { Dil.t(it) }
    private fun komut(k: String, topic: String, count: Int): List<String> = when (k) {
        ARAPCA -> listOf("$topic konusunda, günlük hayatta söylenebilecek $count kısa Arapça ifade seç (Kur'an ayetleri ve sahih hadislerden). Her ifade tek satır olsun ve tam şu biçimde yaz:\n",
            "Arapça (harekeli) | Türkçe anlamı | okunuşu (Türkçe harflerle) | kaynak (sure adı sure no/ayet no ya da hadis kitabı) | kelime kelime anlam\n",
            "Kelime kelime anlam: Arapçadaki boşlukla ayrılmış her kelimenin Türkçe karşılığı, aynı sırayla, aralarına / koyarak. Karşılık sayısı kelime sayısına eşit olsun.\n",
            "Örnek: رَبِّ زِدْنِي عِلْمًا | Rabbim, ilmimi artır. | Rabbi zidnî ilmâ | Tâhâ 20/114 | Rabbim / bana artır / ilim\n",
            "Harekeleri dikkatle yaz, kaynağı uydurma. Başlık, numara ya da açıklama yazma; satırların hepsini tek bir kod bloğu içinde ver.")
        HADIS -> listOf("$topic konusunda $count hadis seç. Her hadis tek satır olsun ve tam şu biçimde yaz:\n",
            "Hadisin Türkçe metni (kısa ve akılda kalıcı) | Kaynak (kitap, bölüm, hadis no)\n",
            "Sadece sahih ve kaynağı belli hadisleri yaz; emin olmadığın kaynağı uydurma. Başlık, numara ya da açıklama yazma.\n",
            "Satırların hepsini tek bir kod bloğu içinde ver (kopyalayınca satırlar bozulmasın).")
        else -> listOf("$topic konusunda, telefonun ana ekranında her gün bir tanesini göreceğim $count kısa söz hazırla: ayet mealleri, sahih hadisler ve İslam âlimlerinin sözleri karışık. ",
            "Her söz en çok iki cümle, akılda kalıcı olsun. Her satır tam şu biçimde:\n",
            "söz | kaynak (ayetse sure adı sure no/ayet no, hadisse kitap ve no, sözse söyleyen kişi)\n",
            "Kaynağını bilmediğin sözü yazma, kaynak uydurma. Başlık, numara ya da açıklama yazma; satırların hepsini tek bir kod bloğu içinde ver.")
    }
}
