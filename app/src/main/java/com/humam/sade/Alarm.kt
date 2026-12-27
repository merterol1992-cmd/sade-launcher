package com.humam.sade

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Görev alarmı: sadece titreşim (ses yok). Alarm kanalından titrer, böylece Xiaomi'de yutulmaz.
 * 2 dk titreşim (darbelerle) · 1 dk ara · 2 dk titreşim; sonra susar ve bildirim olarak kalır.
 * Tamam / Tamam, iş bitti / 10 dk ertele.
 */
object TaskAlarm {
    private const val CH = "task_alarm"
    const val NID_BASE = 900_000

    private fun vibrator(ctx: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    /** 2 dk: 0,8 sn titreşim + 0,6 sn ara; 1 dk sessiz; tekrar 2 dk. */
    private fun pattern(): LongArray {
        val l = ArrayList<Long>()
        l += 0L
        fun burst() { repeat(86) { l += 800L; l += 600L } } // ~120 sn
        burst()
        l[l.size - 1] = 60_000L                              // 1 dk ara
        burst()
        return l.toLongArray()
    }

    fun vibrate(ctx: Context) {
        val v = vibrator(ctx)
        if (!v.hasVibrator()) return
        val e = VibrationEffect.createWaveform(pattern(), -1)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") v.vibrate(e, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
        }
    }

    /** Tek kısa titreşim (Sessizlik/Sohbet sırasında). */
    fun tap(ctx: Context) {
        val v = vibrator(ctx)
        runCatching {
            val e = VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE)
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else v.vibrate(e)
        }
    }

    fun stop(ctx: Context) = runCatching { vibrator(ctx).cancel() }

    private fun action(ctx: Context, act: String, id: Long, req: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, req, Intent(ctx, AlarmActionReceiver::class.java).setAction(act).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Alarmı başlatır: tam ekran (izin varsa) + titreşim. */
    fun ring(ctx: Context, id: Long, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH, Dil.t("Görev alarmları"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false) // titreşimi uygulama kendisi alarm kanalından verir
            setBypassDnd(true)
        })
        Goals.load(ctx)
        val t = Goals.find(id)
        val title = (t?.at?.takeIf { it > 0 }?.let { SimpleDateFormat("HH:mm", Dil.yerel).format(Date(it)) + " · " } ?: "") + text
        val nid = NID_BASE + (id % 90_000).toInt()
        val full = PendingIntent.getActivity(ctx, nid,
            Intent(ctx, AlarmActivity::class.java).putExtra("id", id).putExtra("text", title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t(title))
            .setContentText(Dil.t(Goals.find(id)?.let { Goals.groupOf(it)?.name } ?: "Görev"))
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setOngoing(true)
            .setDeleteIntent(action(ctx, "ok", id, nid + 3))
            .addAction(Notification.Action.Builder(null, Dil.t("Tamam"), action(ctx, "ok", id, nid)).build())
            .addAction(Notification.Action.Builder(null, Dil.t("İş bitti"), action(ctx, "done", id, nid + 1)).build())
            .addAction(Notification.Action.Builder(null, Dil.t("10 dk ertele"), action(ctx, "snooze", id, nid + 2)).build())
            .build()
        try { nm.notify(nid, n) } catch (_: SecurityException) { }
        vibrate(ctx)
    }

    fun handle(ctx: Context, act: String?, id: Long) {
        stop(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NID_BASE + (id % 90_000).toInt())
        Db.init(ctx); Goals.load(ctx)
        val t = Goals.find(id) ?: return
        when (act) {
            "done" -> { t.done = true; t.doneDay = Db.today(); Goals.save() }
            "snooze" -> { t.remindAt = System.currentTimeMillis() + 10 * 60_000L; Goals.save(); Reminders.schedule(ctx, t) }
        }
    }

    fun canFullScreen(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
}

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = TaskAlarm.handle(ctx, intent.action, intent.getLongExtra("id", 0L))
}

/** Kilit ekranının üstünde açılan sade alarm ekranı. */
class AlarmActivity : BaseActivity() {
    private var taskId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        taskId = intent.getLongExtra("id", 0L)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
        }
        setContentView(col)
        col.addView(label("Görev", 14f, Look.gray).apply { letterSpacing = 0.15f; gravity = Gravity.CENTER })
        col.addView(label(intent.getStringExtra("text") ?: "", 34f).apply {
            typeface = Look.thin; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(48))
        })
        fun btn(t: String, color: Int, act: String) = MetinView(this).apply {
            text = t; textSize = 20f; setTextColor(color); gravity = Gravity.CENTER
            background = cardBg(20)
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setOnClickListener { TaskAlarm.handle(this@AlarmActivity, act, taskId); finish() }
        }
        val lp = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) } }
        col.addView(btn("Tamam", Look.fg, "ok"), lp())
        col.addView(btn("Tamam, iş bitti", Look.accent, "done"), lp())
        col.addView(btn("10 dk ertele", Look.gray, "snooze"), lp())
    }

    override fun onBack() { /* bir düğmeyle kapatılır */ }
}
