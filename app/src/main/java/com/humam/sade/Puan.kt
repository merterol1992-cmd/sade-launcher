package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.net.Uri

/**
 * Google Play puanı. Kart Google'ındır: yedi iyi günden sonra kendiliğinden istenir, çıkıp çıkmayacağına Google karar verir.
 * Öncesinde "beğendin mi" diye sorulmaz, sonucuna göre bir şey yapılmaz (Play kuralı). Play dışından kurulanlarda hiçbir şey olmaz.
 */
object Puan {
    private const val ARA = 120L * 86_400_000L
    /** Süresini aşmadığı en az 7 gün ya da korumasız kullananda 14 gün; mola ve kısa süre önce sorulmuşluk yok */
    fun vakti(now: Long = System.currentTimeMillis()): Boolean {
        if (!Db.flag("setupDone") || Vicdan.acik && Koruma.acik) return false
        val ilk = Db.flagStr("puanIlk").toLongOrNull() ?: run { Db.setFlagStr("puanIlk", "$now"); return false }
        if (now - (Db.flagStr("puanSon").toLongOrNull() ?: 0L) < ARA) return false
        return now - ilk >= (if (Koruma.acik) 7 else 14) * 86_400_000L && (Koruma.kapali || Db.flagInt("streakVal") >= 7)
    }
    fun dene(a: Activity) { if (!vakti() || SetupActivity.sideloaded(a)) return; Db.setFlagStr("puanSon", "${System.currentTimeMillis()}")
        runCatching { val m = com.google.android.play.core.review.ReviewManagerFactory.create(a); m.requestReviewFlow().addOnSuccessListener { i -> if (!a.isFinishing) runCatching { m.launchReviewFlow(a, i) } } } }
    /** Ayarlar'daki satır: Play sayfası */
    fun sayfa(a: Activity) { val id = "com.sadecetelefon"
        runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).setPackage("com.android.vending")) }
            .onFailure { a.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))) } }
}
