package com.humam.sade

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/** Bir işin durumu: ne zaman ne oldu ("Aradım, haber bekliyorum") */
class Durum(val at: Long, var soz: String)

/** Hedef grubu (Dernek, Okul, Kişisel...) ve içindeki işler. */
class Goal(val id: Long, var name: String, var color: Int = -1) {
    val tasks = mutableListOf<GoalTask>()
}

class GoalTask(
    val id: Long, var text: String, var done: Boolean = false, var remindAt: Long = 0L, var day: String = "",
    var archived: Boolean = false, var doneDay: String = "",
    /** İşin kendi saati (0 = saatsiz) ve kaç dakika önce haber verileceği (-1 = haber yok) */
    var at: Long = 0L, var lead: Int = -1,
    /** Haber verme biçimi: true = alarm (titreşerek çalar), false = bildirim */
    var alarm: Boolean = false,
    /** Başkasını bekleyen iş: geri geleceği gün (yyyyMMdd), "?" günü belli değil, boş beklemiyor */
    var bekle: String = ""
) {
    /** Yazılan durumlar; sonuncusu en yeni */
    val durum = mutableListOf<Durum>()
    /** "Bu bitmeden açılmasın": yalnız kişinin seçtiği iş, yalnız o gün */
    var kilit = false
    val bekliyor: Boolean get() = bekle.isNotEmpty() && !done && !archived
    /** Bugünün işi olarak işaretli mi? */
    val isToday: Boolean get() = day == Db.today()
}

object Goals {
    val groups = mutableListOf<Goal>()
    private var loaded = false
    private var seq = 0L

    fun newId(): Long {
        val t = System.currentTimeMillis()
        seq = if (t > seq) t else seq + 1
        return seq
    }

    fun load(ctx: Context) {
        if (loaded) return
        Db.init(ctx)
        loaded = true
        groups.clear()
        val raw = Db.goalsJson
        if (raw.isEmpty()) {
            groups += Goal(1, "Dernek")
            groups += Goal(2, "Okul")
            groups += Goal(3, "Kişisel").apply {
                // eski "günün 3 işi" kayıtları taşınır
                Db.tasks.filter { it.text.isNotBlank() }.forEach { tasks += GoalTask(newId(), it.text, it.done) }
            }
            save()
            return
        }
        runCatching {
            val a = JSONArray(raw)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val g = Goal(o.getLong("id"), o.getString("n"), o.optInt("c", -1))
                val ta = o.optJSONArray("t") ?: JSONArray()
                for (j in 0 until ta.length()) {
                    val t = ta.getJSONObject(j)
                    g.tasks += GoalTask(t.getLong("id"), t.getString("x"), t.optBoolean("d"), t.optLong("r"), t.optString("day", ""),
                        t.optBoolean("ar"), t.optString("dd", ""), t.optLong("at"), t.optInt("ld", -1), t.optBoolean("al"), t.optString("bk", ""))
                        .apply { kilit = t.optBoolean("kl"); t.optJSONArray("dr")?.let { d -> for (n in 0 until d.length()) d.getJSONObject(n).let { durum += Durum(it.optLong("a"), it.optString("s")) } } }
                }
                groups += g
            }
        }
        // biten işler ertesi gün Yapılanlar'a; eskiden arşivlenmiş bitenler de oraya geçer
        Yapilan.tasi { it.archived }; Yapilan.gunSonu()
    }

    /** Yapmadan kenara konan işler */
    fun archived(): List<Pair<Goal, GoalTask>> = groups.flatMap { g -> g.tasks.filter { it.archived }.map { g to it } }

    fun save() {
        val a = JSONArray()
        for (g in groups) {
            val ta = JSONArray()
            g.tasks.forEach { t ->
                ta.put(JSONObject().put("id", t.id).put("x", t.text).put("d", t.done).put("r", t.remindAt).put("day", t.day).put("ar", t.archived).put("dd", t.doneDay).put("at", t.at).put("ld", t.lead).put("al", t.alarm)
                    .apply { if (t.kilit) put("kl", true); if (t.bekle.isNotEmpty()) put("bk", t.bekle); if (t.durum.isNotEmpty()) put("dr", JSONArray().apply { t.durum.forEach { put(JSONObject().put("a", it.at).put("s", it.soz)) } }) })
            }
            a.put(JSONObject().put("id", g.id).put("n", g.name).put("c", g.color).put("t", ta))
        }
        Db.goalsJson = a.toString()
    }

    fun groupOf(task: GoalTask): Goal? = groups.firstOrNull { task in it.tasks }

    fun find(id: Long): GoalTask? = groups.asSequence().flatMap { it.tasks.asSequence() }.firstOrNull { it.id == id }

    /** Beklediği gün gelen iş Bugün'e döner (telefon o gün açılmadıysa sonraki açılışta) */
    fun uyandir() { Yapilan.gunSonu()
        val b = Db.today(); val l = groups.flatMap { it.tasks }.filter { it.bekliyor && it.bekle != "?" && it.bekle <= b }
        if (l.isEmpty()) return
        l.forEach { it.bekle = ""; it.day = b }; save()
    }
    fun bekleyen(): List<GoalTask> = groups.flatMap { it.tasks }.filter { it.bekliyor }.sortedBy { if (it.bekle == "?") "9" else it.bekle }
    /** İşi beklemeye alır: Bugün'den çıkar, günü gelince sabah dokuzda son durumuyla hatırlatır */
    fun beklet(ctx: Context, t: GoalTask, gun: String) {
        t.bekle = gun; t.day = ""; t.kilit = false; t.done = false; t.at = 0L; t.lead = -1; t.alarm = false
        t.remindAt = if (gun == "?") 0L else runCatching { java.text.SimpleDateFormat("yyyyMMddHH", java.util.Locale.US).parse(gun + "09")!!.time }.getOrDefault(0L)
        save(); Reminders.schedule(ctx, t)
    }
    /** Artık beklemiyor: Bugün'e alınır */
    fun beklemesin(ctx: Context, t: GoalTask) { t.bekle = ""; t.day = Db.today(); t.remindAt = 0L; Reminders.cancel(ctx, t.id); save() }

    /** Bugün işaretli işler. */
    fun today(): List<GoalTask> = uyandir().run { groups.flatMap { it.tasks }.filter { it.isToday && !it.archived } }

    /** Şu an uygulamaları kapalı tutan işler: kişinin kilitledikleri; "Bugünün bütün işleri kilitlesin" açıksa bugünün hepsi */
    fun tutan(ctx: Context): List<GoalTask> { load(ctx); return today().filter { tutuyor(it) } }
    fun tutuyor(t: GoalTask) = t.isToday && !t.done && !t.archived && (t.kilit || Db.featTaskGate)
    const val KILIT = "Kilitli iş"
    /** Engel ekranındaki sebep: hangi iş, kimin kararı */
    fun tutanSebep(l: List<GoalTask>): String = if (l.all { it.kilit }) "Kilitli iş: ${l.joinToString { it.text }}. Bitince açılır; kilidi sen koydun."
        else "Bugünün işleri bitmedi: ${l.size} iş kaldı."

    /** Bugün işaretli ve bitmemiş iş sayısı. */
    fun todayOpen(ctx: Context): Int {
        load(ctx); uyandir()
        return groups.sumOf { g -> g.tasks.count { it.isToday && !it.done && !it.archived } }
    }

    /** Gelecekteki, tamamlanmamış hatırlatıcılar (yakından uzağa). */
    fun upcoming(): List<GoalTask> {
        val now = System.currentTimeMillis()
        return groups.flatMap { it.tasks }.filter { !it.done && !it.archived && !it.bekliyor && it.remindAt > now }.sortedBy { it.remindAt }
    }
}

/** Hatırlatıcılar: AlarmManager ile kurulur, telefon yeniden başlarsa yeniden kurulur. */
object Reminders {
    /** Yeni kanal: titreşimli (eski "reminders" kanalının titreşim ayarı sonradan değiştirilemez) */
    private const val CHANNEL = "reminders_v2"

    private fun pi(ctx: Context, id: Long, text: String?): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id)
        if (text != null) i.putExtra("text", text)
        return PendingIntent.getBroadcast(
            ctx, (id % Int.MAX_VALUE).toInt(), i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun schedule(ctx: Context, t: GoalTask) {
        cancel(ctx, t.id)
        if (t.done || t.remindAt <= System.currentTimeMillis()) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val p = pi(ctx, t.id, t.text)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (t.alarm && exact) {
            // alarm saati gibi kurulur: en güvenilir yol (Doze ve üretici kısıtları çalmasını engellemez)
            val show = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TASKS),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            try { am.setAlarmClock(AlarmManager.AlarmClockInfo(t.remindAt, show), p); return } catch (_: SecurityException) { }
        }
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.remindAt, p)
            else am.setWindow(AlarmManager.RTC_WAKEUP, t.remindAt, 5 * 60_000L, p)
        } catch (_: SecurityException) {
            am.setWindow(AlarmManager.RTC_WAKEUP, t.remindAt, 5 * 60_000L, p)
        }
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pi(ctx, id, null))
    }

    fun rescheduleAll(ctx: Context) {
        Goals.load(ctx)
        Goals.groups.flatMap { it.tasks }.forEach { schedule(ctx, it) }; AraHatirla.hepsiniKur(ctx)
    }

    /** Telefon kapalıyken vakti geçen hatırlatmalar (son 12 saat) açılınca bildirilir; eskiden sessizce kayboluyordu */
    fun missed(tasks: List<GoalTask>, now: Long, offSince: Long): List<GoalTask> =
        tasks.filter { !it.done && it.remindAt in maxOf(offSince, now - 12 * 3_600_000L)..now }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun kanal(ctx: Context): String { channel(ctx); return CHANNEL }
    private fun channel(ctx: Context): NotificationManager {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, Dil.t("Görev hatırlatıcıları"), NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                }
            )
            runCatching { nm.deleteNotificationChannel("reminders") }
        }
        return nm
    }

    fun focusOff(ctx: Context) {
        val open = PendingIntent.getActivity(ctx, 84, Intent(ctx, SetupActivity::class.java).putExtra(SetupActivity.ONE, "a11y").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_bell).setContentTitle(Dil.t("Kurallar çalışmıyor"))
            .setContentText(Dil.t("Odak servisi kapalı. Açmak için dokun.")).setContentIntent(open).setAutoCancel(true).build()
        try { channel(ctx).notify(7820, n) } catch (_: SecurityException) { }
    }

    /** Telefon ana ekranı ya da odak servisini kapatmış: ayarlar durur, dokununca yalnız onlar açılır */
    fun izinKapandi(ctx: Context, ids: List<String>) {
        val open = PendingIntent.getActivity(ctx, 85, Perms.ac(ctx, ids), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_bell).setContentTitle(Dil.t("Sadece Telefon kapatılmış")).setContentText(Dil.t("Ayarların duruyor. Yeniden açmak için dokun.")).setContentIntent(open).setAutoCancel(true).build()
        try { channel(ctx).notify(7821, n) } catch (_: SecurityException) { }
    }

    fun show(ctx: Context, id: Long, text: String) {
        val nm = channel(ctx)
        Goals.load(ctx)
        val task = Goals.find(id)
        val group = task?.let { Goals.groupOf(it)?.name } ?: "Sadece Telefon"
        // saatli işte: "20:00 · Toplantı" ve "30 dk sonra"
        val title = if (task != null && task.at > 0)
            java.text.SimpleDateFormat("HH:mm", Dil.yerel).format(java.util.Date(task.at)) + " · " + text else text
        val sub = if (task != null && task.at > 0) {
            val m = ((task.at - System.currentTimeMillis() + 30_000) / 60_000).toInt()
            (if (m <= 0) "Şimdi" else if (m < 60) "$m dk sonra" else "${m / 60} sa ${if (m % 60 > 0) "${m % 60} dk " else ""}sonra") + " · " + group
        } else task?.durum?.lastOrNull()?.soz?.let { "$it · $group" } ?: group
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TASKS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t(title))
            .setContentText(Dil.t(sub))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        try { nm.notify((id % Int.MAX_VALUE).toInt(), n) } catch (_: SecurityException) { }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        val text = intent.getStringExtra("text") ?: return
        Db.init(ctx); Goals.load(ctx)
        val t = Goals.find(id)
        if (t != null && t.alarm) {
            // Elle açılmış Sessizlik/Sohbet: alarm çalmaz, tek kısa titreşim + bildirim
            if (Db.silenceActive) { Reminders.show(ctx, id, text); TaskAlarm.tap(ctx); return }
            // Namaz vaktinin ilk dakikaları: namazdan sonraya kaydır
            val cur = Policy.scheduled()
            if (cur.mode.id == Db.PRAYER_MODE && cur.until != null && cur.until > System.currentTimeMillis()) {
                t.remindAt = cur.until + 60_000L; Goals.save(); Reminders.schedule(ctx, t); return
            }
            TaskAlarm.ring(ctx, id, text)
            return
        }
        Reminders.show(ctx, id, text)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.MY_PACKAGE_REPLACED") {
            Db.init(ctx)
            Reminders.rescheduleAll(ctx)
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) runCatching {
                val now = System.currentTimeMillis()
                // son açık olduğu an: günlük servisin yazdığı değer yoksa son 12 saat
                val off = Db.flagStr("aliveAt").toLongOrNull() ?: 0L
                Reminders.missed(Goals.groups.flatMap { it.tasks }, now, off).forEach { Reminders.show(ctx, it.id, it.text) }; AraHatirla.hepsiniKur(ctx, off)
            }
            Koruma.kur(ctx)
            Yol.init(ctx); runCatching { VakitBildirim.kur(ctx, true) }
            Yol.scheduleEzan(ctx)
            // yeniden başlatma ya da güncelleme sonrası Odak servisi kapalı kaldıysa haber ver: kurallar sessizce durmasın
            if (!Perms.kapananBildir(ctx) && Db.flag("setupDone") && Koruma.acik && !Perms.focusEnabledInSettings(ctx)) Reminders.focusOff(ctx)
        }
        // saat dilimi ya da saat elle değişti: ezan ve hatırlatmalar yeniden kurulur
        if (intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED) {
            Db.init(ctx); Yol.init(ctx); Reminders.rescheduleAll(ctx); runCatching { VakitBildirim.kur(ctx, true) }; Yol.scheduleEzan(ctx)
        }
    }
}
