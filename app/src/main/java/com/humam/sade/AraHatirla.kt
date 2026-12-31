package com.humam.sade

import android.app.Activity
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Arayacaklarım ve Hal hatır'daki kişiye saat: vakti gelince bildirim gelir, içinden doğrudan aranır.
 * Anahtar: "c:<id>" bir kez aranacak, "p:<ad>" hal hatır listesindeki kişi.
 */
object AraHatirla {
    const val ERTELE = 60 * 60_000L
    fun anahtar(c: Arama.Call) = "c:${c.id}"
    fun anahtar(p: Yol.Person) = "p:${p.name}"

    private fun oku() = runCatching { JSONObject(Db.flagStr("araSaat").ifEmpty { "{}" }) }.getOrDefault(JSONObject())
    fun saat(k: String): Long = oku().optLong(k)
    private fun yaz(k: String, at: Long) { val o = oku(); if (at > 0) o.put(k, at) else o.remove(k); Db.setFlagStr("araSaat", o.toString()) }

    private fun kimlik(k: String) = 0x2A000000 or (k.hashCode() and 0xFFFFFF)
    private fun niyet(ctx: Context, k: String, is_: String): PendingIntent = PendingIntent.getBroadcast(ctx, kimlik(k), Intent(ctx, AraReceiver::class.java).setAction("com.humam.sade.ARA_$is_").putExtra("k", k),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun kur(ctx: Context, k: String, at: Long) { val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager; val p = niyet(ctx, k, "CAL"); am.cancel(p); if (at <= System.currentTimeMillis()) return
        try { if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) else am.setWindow(AlarmManager.RTC_WAKEUP, at, 5 * 60_000L, p) }
        catch (_: SecurityException) { am.setWindow(AlarmManager.RTC_WAKEUP, at, 5 * 60_000L, p) } }
    fun koy(ctx: Context, k: String, at: Long) { yaz(k, at); kur(ctx, k, at) }
    /** Arandı, silindi ya da vazgeçildi: saat, kurulu alarm ve duran bildirim birlikte kalkar */
    fun kaldir(ctx: Context, k: String) { yaz(k, 0L); kur(ctx, k, 0L); (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(kimlik(k)) }
    /** Kişinin adı değişti: saati yeni ada geçer */
    fun tasi(ctx: Context, eski: String, yeni: String) { if (eski == yeni) return; val at = saat(eski); if (at == 0L) return; kaldir(ctx, eski); koy(ctx, yeni, at) }
    /** Telefon açılınca ya da saat değişince yeniden kurulur; [kapali] verilirse telefon kapalıyken vakti geçenler hemen bildirilir */
    fun hepsiniKur(ctx: Context, kapali: Long = -1L) { val o = oku(); val simdi = System.currentTimeMillis()
        for (k in o.keys().asSequence().toList()) { val at = o.optLong(k); if (at > simdi) kur(ctx, k, at) else if (kapali >= 0 && at in maxOf(kapali, simdi - 12 * 3_600_000L)..simdi) goster(ctx, k) } }

    /** Listede kişinin yanında: "bugün 18:30". Dünden kalan saat artık yazılmaz */
    fun yazi(k: String): String { val at = saat(k); if (at == 0L) return ""; val f = SimpleDateFormat("yyyyMMdd", Locale.US); val g = f.format(Date(at)); if (g < f.format(Date())) return ""
        return "${Dil.t(Arama.dayLabel(g))} ${SimpleDateFormat("HH:mm", Dil.yerel).format(Date(at))}" }
    fun geldi(k: String): Boolean = yazi(k).isNotEmpty() && saat(k) <= System.currentTimeMillis()

    private class Kim(val ad: String, val tel: String, val alt: String)
    private fun kim(ctx: Context, k: String): Kim? = if (k.startsWith("c:")) Arama.calls().firstOrNull { anahtar(it) == k }?.let { Kim(it.name, it.phone, it.note.ifBlank { "Arayacaktın" }) }
        else { Yol.init(ctx); Yol.people().firstOrNull { anahtar(it) == k }?.let { val d = Yol.daysSince(it); Kim(it.name, it.phone, listOf("Halini soracaktın", if (d > 0) "$d gündür görüşmediniz" else "").filter { x -> x.isNotEmpty() }.joinToString(" · ")) } }

    fun goster(ctx: Context, k: String) { val x = kim(ctx, k) ?: return kaldir(ctx, k); val id = kimlik(k)
        fun ekran(i: Intent, n: Int) = PendingIntent.getActivity(ctx, id + n, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, Reminders.kanal(ctx)).setSmallIcon(R.drawable.ic_bell).setContentTitle(x.ad).setContentText(Dil.t(x.alt)).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(ekran(Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_TASKS), 1))
        val tel = x.tel.filter { it.isDigit() || it == '+' }
        if (tel.isNotEmpty()) n.addAction(Notification.Action.Builder(null, Dil.t("Ara"), ekran(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$tel")), 2)).build())
        n.addAction(Notification.Action.Builder(null, Dil.t("Görüştüm"), niyet(ctx, k, "TAMAM")).build()).addAction(Notification.Action.Builder(null, Dil.t("1 saat sonra"), niyet(ctx, k, "ERTELE")).build())
        try { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, n.build()) } catch (_: SecurityException) { } }

    /** Bildirimden: görüşüldü. Bir kez aranacak listeden düşer, hal hatırda süre yeniden başlar */
    fun gorustum(ctx: Context, k: String, say: Boolean = true) { if (say) Db.logInc("bag"); if (k.startsWith("c:")) Arama.saveCalls(Arama.calls().filter { anahtar(it) != k })
        else { Yol.init(ctx); val l = Yol.people(); l.firstOrNull { anahtar(it) == k }?.last = Yol.dayKey(); Yol.savePeople(l) }
        kaldir(ctx, k) }

    // ---- saat seçme
    private fun varsayilan() = (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(23) * 60
    /** Kişinin menüsünden: önce gün, sonra saat */
    fun sor(a: Activity, k: String, bitti: (Long) -> Unit) { izin(a); val eski = saat(k)
        fun saatte(c: Calendar) = a.saatSec("Saat kaçta hatırlatayım?", if (eski > 0) Calendar.getInstance().apply { timeInMillis = eski }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) } else varsayilan()) { v ->
            c.set(Calendar.HOUR_OF_DAY, v / 60); c.set(Calendar.MINUTE, v % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            if (c.timeInMillis <= System.currentTimeMillis()) { a.toast("Geçmiş bir saat seçtin"); return@saatSec }
            tamam(a, k, c.timeInMillis); bitti(c.timeInMillis) }
        val s = mutableListOf<Pair<String, () -> Unit>>("Bir saat sonra" to { val at = System.currentTimeMillis() + ERTELE; tamam(a, k, at); bitti(at) },
            "Bugün" to { saatte(Calendar.getInstance()) }, "Yarın" to { saatte(Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }) },
            "Başka gün…" to { val n = Calendar.getInstance(); DatePickerDialog(a, Look.dialogTheme, { _, y, m, d -> saatte(Calendar.getInstance().apply { set(y, m, d) }) }, n.get(Calendar.YEAR), n.get(Calendar.MONTH), n.get(Calendar.DAY_OF_MONTH)).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show() })
        if (eski > 0) s += "Hatırlatmayı kaldır" to { kaldir(a, k); bitti(0L) }
        a.choose("Ne zaman hatırlatayım?", s.map { it.first }) { s[it].second() } }
    fun izin(a: Activity) { if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(a)) a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9) }
    fun tamam(a: Activity, k: String, at: Long) { koy(a, k, at); a.toast("Hatırlatıcı: ${yazi(k)}") }
}

class AraReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { val k = i.getStringExtra("k") ?: return; Db.init(ctx)
        when (i.action?.substringAfterLast('_')) {
            "TAMAM" -> AraHatirla.gorustum(ctx, k)
            "ERTELE" -> { AraHatirla.kaldir(ctx, k); AraHatirla.koy(ctx, k, System.currentTimeMillis() + AraHatirla.ERTELE) }
            else -> { // namaz vaktinin ilk dakikalarında aratmaz: namazdan sonraya kayar
                val s = runCatching { Policy.scheduled() }.getOrNull(); val son = s?.until
                if (s != null && s.mode.id == Db.PRAYER_MODE && son != null && son > System.currentTimeMillis()) AraHatirla.koy(ctx, k, son + 60_000L) else AraHatirla.goster(ctx, k) } } }
}
