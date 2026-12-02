package com.humam.sade

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings

/** Gri ton ve Rahatsız Etmeyin kontrolü. */
object SystemCtl {

    /**
     * Sistem gri tonu (renk düzeltme › monokrom).
     * WRITE_SECURE_SETTINGS gerekir; bir kez bilgisayardan verilir:
     * adb shell pm grant com.humam.sade android.permission.WRITE_SECURE_SETTINGS
     */
    fun canGray(ctx: Context): Boolean =
        ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    @Volatile private var lastGray: Boolean? = null

    fun setGray(ctx: Context, on: Boolean): Boolean {
        if (!canGray(ctx)) return false
        if (lastGray == on) return true
        return try {
            val cr = ctx.contentResolver
            if (on) Settings.Secure.putInt(cr, "accessibility_display_daltonizer", 0)
            Settings.Secure.putInt(cr, "accessibility_display_daltonizer_enabled", if (on) 1 else 0)
            lastGray = on
            true
        } catch (_: Exception) {
            false
        }
    }

    fun canDnd(ctx: Context): Boolean =
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted

    /** Mod değişince çağrılır: DND'yi yalnızca kendimiz açtıysak kapatırız. */
    fun applyDnd(ctx: Context, want: Boolean) {
        if (!canDnd(ctx)) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            if (want && nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                Db.dndByUs = true
            } else if (!want && Db.dndByUs) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                Db.dndByUs = false
            }
        } catch (_: Exception) {
        }
    }
}
