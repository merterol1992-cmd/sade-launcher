package com.humam.sade

import android.content.Context
import android.graphics.Color

/**
 * Başarılar: seriler ve iyi davranışlar için rozet, tebrik ve küçük ödüller (yeni renk tonları).
 * Kişinin kendi verisinden; günde birkaç kez kontrol edilir, yeni kazanılan bildirimle kutlanır.
 */
object Basari {
    class Rozet(val id: String, val title: String, val desc: String, val reward: Int = -1, val check: (Context) -> Boolean)

    /** Ödül renkleri: rozetle açılır (Bahar temasında alan rengi olarak seçilebilir) */
    val EXTRA = listOf("Altın" to Color.rgb(225, 185, 90), "Zümrüt" to Color.rgb(60, 175, 125),
        "Gece mavisi" to Color.rgb(95, 120, 215), "Gül" to Color.rgb(230, 125, 170))

    val ALL = listOf(
        Rozet("vaz10", "İlk adımlar", "Bekleme ekranında 10 kez vazgeçtin") { Db.flagInt("cancelTotal") >= 10 },
        Rozet("vaz50", "İrade", "50 kez vazgeçtin", 2) { Db.flagInt("cancelTotal") >= 50 },
        Rozet("vaz200", "Nefse hâkim", "200 kez vazgeçtin") { Db.flagInt("cancelTotal") >= 200 },
        Rozet("seri3", "Üç gün", "3 gün üst üste sınırında kaldın") { Stats.streak(it) >= 3 },
        Rozet("seri7", "Bir hafta", "7 gün üst üste sınırında kaldın", 0) { Stats.streak(it) >= 7 },
        Rozet("seri30", "Bir ay", "30 gün üst üste sınırında kaldın", 3) { Stats.streak(it) >= 30 },
        Rozet("namaz7", "Vaktinde bir hafta", "7 gün beş vakit tam", 1) { Db.featYol && Yol.on("namaz") && Yol.streak("namaz") >= 7 },
        Rozet("namaz40", "Kırk gün", "40 gün beş vakit tam") { Db.featYol && Yol.on("namaz") && Yol.streak("namaz") >= 40 },
        Rozet("kuran7", "Kur'an'la bir hafta", "7 gün üst üste günlük Kur'an hedefi") { Db.featYol && Yol.on("kuran") && Yol.streak("kuran") >= 7 },
        Rozet("earn5", "Hakkını hayırla kazandın", "5 kez zikir ya da Kur'an karşılığı izin") { Db.flagInt("earnTotal") >= 5 },
        Rozet("reels0", "Kısa videosuz gün", "Kısa video izlediğin günlerden sonra hiç izlemediğin bir gün") {
            val y = Reels.sum("reels", 2) - Reels.today()          // dün
            y == 0 && Reels.sum("reels", 8) - Reels.sum("reels", 2) > 0
        }
    )

    fun earned(): Set<String> = Db.flagStr("badges").split(',').filter { it.isNotEmpty() }.toSet()

    /** Açılmış ödül renkleri */
    fun unlocked(): List<Pair<String, Int>> {
        val e = earned()
        return ALL.filter { it.reward >= 0 && it.id in e }.map { EXTRA[it.reward] }
    }

    /** Yeni kazanılanları kaydeder ve döndürür */
    fun check(ctx: Context): List<Rozet> {
        val have = earned()
        val neu = ALL.filter { it.id !in have && runCatching { it.check(ctx) }.getOrDefault(false) }
        if (neu.isNotEmpty()) Db.setFlagStr("badges", (have + neu.map { it.id }).joinToString(","))
        return neu
    }
}
