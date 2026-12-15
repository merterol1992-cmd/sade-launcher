package com.humam.sade

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Play'de yeni sürüm var mı: ana ekranda tek satır. Yalnız Play'den kurulanlarda çalışır
 * (GitHub APK'sında Play bilgi vermez, satır hiç çıkmaz). İndirme ve kurulumu Play yapar.
 */
object Update {
    @Volatile var available = false
        private set
    private var info: AppUpdateInfo? = null
    private var checkedAt = 0L

    fun check(ctx: Context, onChange: () -> Unit) {
        val now = System.currentTimeMillis()
        if (now - checkedAt < 3 * 3_600_000L) return
        checkedAt = now
        runCatching {
            AppUpdateManagerFactory.create(ctx.applicationContext).appUpdateInfo
                .addOnSuccessListener { i ->
                    info = i
                    val was = available
                    available = (i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                        i.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) &&
                        i.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                    if (was != available) onChange()
                }
                .addOnFailureListener { available = false }
        }
    }

    fun start(a: Activity) {
        val i = info
        if (i == null || !available) { a.toast("Güncelleme bilgisi alınamadı; Play Store'dan bakabilirsin"); return }
        runCatching {
            AppUpdateManagerFactory.create(a.applicationContext)
                .startUpdateFlowForResult(i, a, AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE), 77)
        }.onFailure { a.toast("Play güncelleme ekranı açılamadı") }
    }
}
