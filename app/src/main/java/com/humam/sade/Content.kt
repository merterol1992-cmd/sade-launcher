package com.humam.sade

import java.util.Calendar

/**
 * Ana ekrandaki günlük söz kartı.
 * Biçim: "metin\n— kaynak". Ayet mealleri Diyanet mealine yakın tutuldu;
 * hadis kaynakları kitap/bölüm düzeyinde. Hasan el-Bennâ ve Seyyid Kutub sözleri
 * yaygın olarak onlara nispet edilen ifadelerdir.
 * Ayarlar › Ayet / hadis bölümünden kendi listeni yazabilirsin.
 */
object Content {
    val DEFAULT = listOf(
        // ---- Allah'ın yardımı, tevekkül
        "Ey iman edenler! Eğer siz Allah'(ın dinin)e yardım ederseniz, O da size yardım eder ve ayaklarınızı sağlam bastırır.\n— Muhammed, 47/7",
        "Eğer Allah size yardım ederse, sizi yenecek hiçbir güç yoktur.\n— Âl-i İmrân, 3/160",
        "Gevşemeyin, üzülmeyin. Eğer inanıyorsanız en üstün olan sizsiniz.\n— Âl-i İmrân, 3/139",
        "Bir işe azmettiğin zaman artık Allah'a tevekkül et.\n— Âl-i İmrân, 3/159",
        "Kim Allah'a karşı gelmekten sakınırsa, Allah ona bir çıkış yolu açar ve onu ummadığı yerden rızıklandırır. Kim Allah'a tevekkül ederse O, ona yeter.\n— Talâk, 65/2-3",
        "Ey iman edenler! Sabır ve namazla yardım dileyin. Şüphesiz Allah sabredenlerle beraberdir.\n— Bakara, 2/153",
        "Üzülme, çünkü Allah bizimle beraberdir.\n— Tevbe, 9/40",
        "Bizim uğrumuzda mücadele edenleri elbette yollarımıza ileteceğiz.\n— Ankebût, 29/69",
        "Allah'ı gözet ki seni korusun. Allah'ı gözet ki O'nu karşında bulasın. İstediğinde Allah'tan iste, yardım dilediğinde Allah'tan dile.\n— Tirmizî, Sıfatü'l-kıyâme",
        "Deveni bağla, sonra tevekkül et.\n— Tirmizî, Sıfatü'l-kıyâme",

        // ---- Harekete geçiren
        "Bir toplum kendi durumunu değiştirmedikçe Allah onların durumunu değiştirmez.\n— Ra'd, 13/11",
        "İnsan için ancak çalıştığının karşılığı vardır.\n— Necm, 53/39",
        "Boş kaldın mı hemen başka bir işe koyul ve yalnız Rabbine yönel.\n— İnşirâh, 94/7-8",
        "Güçlü mümin, Allah katında zayıf müminden daha hayırlı ve daha sevimlidir. Sana fayda verecek şeye sarıl, Allah'tan yardım iste ve acze düşme.\n— Müslim, Kader",
        "Kıyamet kopuyor olsa ve birinizin elinde bir fidan bulunsa, onu dikmeye gücü yetiyorsa diksin.\n— Ahmed b. Hanbel, Müsned; Buhârî, el-Edebü'l-müfred",
        "Sizden biriniz bir kötülük gördüğünde onu eliyle değiştirsin; buna gücü yetmezse diliyle; buna da gücü yetmezse kalbiyle. Bu da imanın en zayıfıdır.\n— Müslim, Îmân",
        "Vazifeler vakitlerden fazladır. Başkasının da vaktini değerlendirmesine yardım et.\n— Hasan el-Bennâ, On Tavsiye",
        "Ezanı duyduğunda, hangi halde olursan ol, namaza kalk.\n— Hasan el-Bennâ, On Tavsiye",
        "Kur'an oku, bir şey mütalaa et, dinle ya da Allah'ı zikret; vaktinin hiçbir parçasını faydasız şeylere harcama.\n— Hasan el-Bennâ, On Tavsiye",
        "Kendileri için yaşayanlar küçük yaşar, küçük ölür. Başkaları için yaşayanlar ise büyük yaşar, büyük ölür.\n— Seyyid Kutub'a nispet edilir",
        "Eğitim geleceğin pasaportudur; yarın, bugünden ona hazırlananlarındır.\n— Malcolm X",
        "Hakikatten yanayım, kim söylerse söylesin. Adaletten yanayım, kimin lehine ya da aleyhine olursa olsun.\n— Malcolm X",
        "Vakit hayattır.\n— Hasan el-Bennâ'ya nispet edilir",
        "Sözlerimiz, biz onlar uğruna ölünceye kadar cansız birer kalıp olarak kalır; ancak onlar için can verdiğimizde dirilir ve yaşarlar.\n— Seyyid Kutub'a nispet edilir",
        "Namazda Allah'ın birliğine şahitlik eden bir parmak, bir zalimin hükmünü onaylayan tek bir harf yazmayı reddeder.\n— Seyyid Kutub'a nispet edilir",

        // ---- Dünya ve ahiret dengesi
        "Allah'ın sana verdiği şeylerde ahiret yurdunu ara; dünyadan da nasibini unutma.\n— Kasas, 28/77",
        "Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru.\n— Bakara, 2/201",
        "Fakat siz dünya hayatını tercih ediyorsunuz. Oysa ahiret daha hayırlı ve daha kalıcıdır.\n— A'lâ, 87/16-17",
        "Bilin ki dünya hayatı ancak bir oyun, bir eğlence, bir süs, aranızda bir övünme ve mal ve evlatça bir çoğalma yarışıdır.\n— Hadîd, 57/20",
        "Dünyada bir garip yahut bir yolcu gibi ol.\n— Buhârî, Rikâk",
        "Kimin derdi ahiret olursa, Allah zenginliği onun kalbine koyar, işlerini toparlar; dünya da ona boyun eğerek gelir.\n— Tirmizî, Sıfatü'l-kıyâme",
        "Dünya arkasını dönmüş gidiyor, ahiret yüzünü dönmüş geliyor. Bugün amel var hesap yok; yarın hesap var amel yok.\n— Hz. Ali (Buhârî, Rikâk)",
        "Hesaba çekilmeden önce kendinizi hesaba çekin.\n— Hz. Ömer (Tirmizî, Sıfatü'l-kıyâme)",
        "Beş şey gelmeden önce beş şeyin kıymetini bil: ihtiyarlıktan önce gençliğin, hastalıktan önce sağlığın, fakirlikten önce zenginliğin, meşguliyetten önce boş vaktin, ölümden önce hayatın.\n— Hâkim, el-Müstedrek",
        "İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit.\n— Buhârî, Rikâk",
        "Kul kıyamet günü ömrünü nerede tükettiği sorulmadıkça yerinden ayrılamaz.\n— Tirmizî, Sıfatü'l-kıyâme",
        "Kişinin kendisini ilgilendirmeyen şeyi terk etmesi, Müslümanlığının güzelliğindendir.\n— Tirmizî, Zühd; İbn Mâce, Fiten",
        "Onlar boş ve yararsız şeylerden yüz çevirirler.\n— Mü'minûn, 23/3",
        "Kulak, göz ve kalp; bunların hepsi ondan sorumludur.\n— İsrâ, 17/36",

        // ---- Huzur ve mutluluk
        "Bilesiniz ki kalpler ancak Allah'ı anmakla huzur bulur.\n— Ra'd, 13/28",
        "Erkek veya kadın, mümin olarak kim salih amel işlerse, onu mutlaka güzel bir hayatla yaşatırız.\n— Nahl, 16/97",
        "Kim de beni anmaktan yüz çevirirse, mutlaka ona dar bir geçim vardır.\n— Tâhâ, 20/124",
        "Şüphesiz güçlükle beraber bir kolaylık vardır. Evet, güçlükle beraber bir kolaylık vardır.\n— İnşirâh, 94/5-6",
        "Müminin durumu ne hoştur! Her işi onun için hayırdır. Sevindiren bir şey olursa şükreder, bu onun için hayır olur; başına bir sıkıntı gelirse sabreder, bu da onun için hayır olur.\n— Müslim, Zühd",
        "Zenginlik mal çokluğu değildir; asıl zenginlik gönül zenginliğidir.\n— Buhârî, Rikâk; Müslim, Zekât",
        "Allah hiçbir kimseye gücünün yetmediği bir şeyi yüklemez.\n— Bakara, 2/286",
        "Allah katında amellerin en sevimlisi, az da olsa devamlı olanıdır.\n— Buhârî, Rikâk; Müslim, Müsâfirîn",
        "Güçlü kimse güreşte rakibini yenen değil, öfke anında kendine hâkim olandır.\n— Buhârî, Edeb; Müslim, Birr",
        "Kur'an'ın gölgesinde yaşamak bir nimettir; onu ancak tadan bilir. Ömrü yücelten, bereketlendiren ve arındıran bir nimet.\n— Seyyid Kutub, Fî Zılâli'l-Kur'ân, Mukaddime"
    )

    /** Telefonun bir araç olduğunu hatırlatan kısa sözler (kartta ve bekleme ekranında). */
    val TOOL = listOf(
        "Telefon bir araçtır. Onu sen kullan, o seni kullanmasın.\n— Sadece Telefon",
        "Neden açtığını hatırlıyor musun? İşini bitir ve çık.\n— Sadece Telefon",
        "Akışın sonu yok. Senin vaktinin var.\n— Sadece Telefon",
        "Bildirim beklesin. Sen bekleme.\n— Sadece Telefon",
        "Telefon cebinde dursun, gönlünde değil.\n— Sadece Telefon",
        "Ekrandaki hayatlara bakarken kendi hayatın geçiyor.\n— Sadece Telefon",
        "Kaydırdığın her dakikayı bir algoritma senin yerine planlıyor.\n— Sadece Telefon",
        "Bugün kime faydan dokundu? Ekrana değil, insana bak.\n— Sadece Telefon",
        "Başını kaldır. Karşındaki insan da bir nimet.\n— Sadece Telefon",
        "Boş vakit bir nimettir; onu doldurmak zorunda değilsin.\n— Sadece Telefon"
    )

    fun randomTool(): String = split(TOOL.random()).first

    fun items(): List<String> {
        val base = baseItems()
        val fav = favItems()
        return when (Db.flagInt("quoteSrc")) {
            1 -> fav.ifEmpty { base }
            2 -> fav + base
            else -> base
        }
    }

    private fun baseItems(): List<String> = seed() + Liste.items(Liste.SOZ).map { if (it[3].isEmpty()) it[1] else "${it[1]}\n— ${it[3]}" }

    /** Uygulamanın seçkisi ya da ayarlarda elle yazılan liste (içe aktarılanlar hariç) */
    fun seed(): List<String> {
        val custom = Db.customContent.trim()
        if (custom.isEmpty()) return DEFAULT + TOOL
        val parts = custom.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        return parts.ifEmpty { DEFAULT + TOOL }
    }

    val SRC_NAMES = listOf("Uygulamanın seçkisi (ayet, hadis, söz)", "Sadece favorilerim", "Favorilerim + seçki karışık")

    /** Yazı olan favoriler kartta; Kur'an'dan eklenen ayetlerde sadece Türkçesi */
    private fun favItems(): List<String> = runCatching {
        Favs.all().filter { it.text.isNotBlank() && it.img.isEmpty() }.map { f ->
            val parts = f.text.split("\n\n")
            val t = if (parts.size >= 2 && parts[0].any { it in '\u0600'..'\u06FF' }) parts.drop(1).joinToString("\n\n") else f.text
            if (f.src.isEmpty()) t else "$t\n— ${f.src}"
        }
    }.getOrDefault(emptyList())

    private var permKey = ""
    private var perm = IntArray(0)

    /** Ayet, hadis, söz ve telefon tavsiyesi karışık gelsin: liste yıl başına sabit bir karışık sıraya dizilir */
    fun today(): String {
        val list = items()
        val cal = Calendar.getInstance()
        val key = "${list.size}/${cal.get(Calendar.YEAR)}"
        if (key != permKey) {
            permKey = key
            perm = (list.indices).shuffled(java.util.Random(cal.get(Calendar.YEAR) * 31L + list.size)).toIntArray()
        }
        val day = cal.get(Calendar.DAY_OF_YEAR)
        return list[perm[Math.floorMod(day + Db.contentShift, list.size)]]
    }

    /** "metin\n— kaynak" → (metin, kaynak) */
    fun split(s: String): Pair<String, String> {
        val i = s.lastIndexOf("\n—")
        return if (i < 0) s to "" else s.substring(0, i).trim() to s.substring(i + 2).trim()
    }
}
