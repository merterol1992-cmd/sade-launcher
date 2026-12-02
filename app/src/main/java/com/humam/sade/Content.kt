package com.humam.sade

import java.util.Calendar

/**
 * Ana ekranın altındaki günlük ayet/hadis.
 * Kaynaklar kitap/bölüm düzeyinde verildi; Ayarlar'dan kendi listeni yazabilirsin
 * (her öğe arasında bir boş satır).
 */
object Content {
    val DEFAULT = listOf(
        "Onlar boş ve yararsız şeylerden yüz çevirirler.\n— Mü'minûn, 23/3",
        "Kulak, göz ve kalp; bunların hepsi ondan sorumludur.\n— İsrâ, 17/36",
        "Boş kaldın mı hemen başka bir işe koyul ve yalnız Rabbine yönel.\n— İnşirâh, 94/7-8",
        "Şüphesiz güçlükle beraber bir kolaylık vardır.\n— İnşirâh, 94/6",
        "Bilesiniz ki kalpler ancak Allah'ı anmakla huzur bulur.\n— Ra'd, 13/28",
        "Asra yemin olsun ki insan gerçekten ziyandadır. Ancak iman edip salih amel işleyenler, birbirine hakkı ve sabrı tavsiye edenler müstesna.\n— Asr, 103/1-3",
        "Allah hiçbir kimseye gücünün yetmediği bir şeyi yüklemez.\n— Bakara, 2/286",
        "Kim Allah'a tevekkül ederse O, ona yeter.\n— Talâk, 65/3",
        "Kişinin kendisini ilgilendirmeyen şeyi terk etmesi, Müslümanlığının güzelliğindendir.\n— Tirmizî, Zühd; İbn Mâce, Fiten",
        "İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit.\n— Buhârî, Rikâk",
        "Allah katında amellerin en sevimlisi, az da olsa devamlı olanıdır.\n— Buhârî, Rikâk; Müslim, Müsâfirîn",
        "Güçlü kimse güreşte rakibini yenen değil, öfke anında kendine hâkim olandır.\n— Buhârî, Edeb; Müslim, Birr",
        "Ameller ancak niyetlere göredir.\n— Buhârî, Bed'ü'l-vahy; Müslim, İmâre",
        "Kul kıyamet günü ömrünü nerede tükettiği sorulmadıkça yerinden ayrılamaz.\n— Tirmizî, Sıfatü'l-kıyâme",
        "Beş şey gelmeden önce beş şeyin kıymetini bil: ihtiyarlıktan önce gençliğin, hastalıktan önce sağlığın, fakirlikten önce zenginliğin, meşguliyetten önce boş vaktin, ölümden önce hayatın.\n— Hâkim, el-Müstedrek"
    )

    fun items(): List<String> {
        val custom = Db.customContent.trim()
        if (custom.isEmpty()) return DEFAULT
        val parts = custom.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        return parts.ifEmpty { DEFAULT }
    }

    fun today(): String {
        val list = items()
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val idx = Math.floorMod(day + Db.contentShift, list.size)
        return list[idx]
    }
}
