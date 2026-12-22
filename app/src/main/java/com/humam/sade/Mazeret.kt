package com.humam.sade

import android.app.Activity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Mazeretli günler (âdet, lohusalık): o günlerin namazı sorulmaz, kazaya yazılmaz, seriyi ve oranları bozmaz.
 * Kural: vaktin SONUNDA mazeret sürüyorsa o vakit düşer; mazeret vakit çıkmadan bittiyse o vakit kılınır (Hanefî).
 * Kayıt gün kaydında "m0..m4" (mazeretli vakit). Yalnız namaz ayarlarından (⚙) açılır; sayfada, bildirimde ve paylaşılan
 * karnede adı geçmez: telefonu eline alan anlamasın.
 */
object Mazeret {
    private val from: Long get() = Db.flagStr("mazeretFrom").toLongOrNull() ?: 0L
    val active get() = from > 0L
    private val lohusa get() = Db.flag("mazeretLohusa")
    /** En uzun süre (Hanefî): âdet 10, lohusalık 40 gün */
    val limit get() = if (lohusa) 40 else 10

    private fun fmt() = SimpleDateFormat("yyyyMMdd", Locale.US)

    /** Vaktin çıktığı an */
    internal fun endMs(key: String, i: Int): Long {
        val c = Calendar.getInstance().apply { time = fmt().parse(key)!! }
        fun at(d: Calendar, min: Int) = (d.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60) }.timeInMillis
        val next = (c.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        if (!Db.hasLocation) return at(next, 4 * 60)
        return if (i == 4) at(next, PrayerTimes.compute(next, Db.lat, Db.lon, Db.offsets)[0])
        else at(c, PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)[intArrayOf(1, 3, 4, 5)[i]])
    }

    fun start(at: Long, lohusalik: Boolean) {
        Db.setFlag("mazeretLohusa", lohusalik); Db.setFlagStr("mazeretFrom", at.toString()); Db.setFlagStr("mazeretSync", "")
        sync()
    }

    /** Başlangıçtan bugüne mazeretli vakitleri işler; o vakitlere yazılmış kaza geri alınır. Günde bir kez yeter. */
    fun sync() {
        val f = from
        if (f <= 0L || Db.flagStr("mazeretSync") == Yol.dayKey()) return
        for (off in 0..60) {
            val key = Yol.dayKey(off)
            val hit = (0..4).filter { endMs(key, it) > f }
            if (hit.isEmpty()) break
            mark(key, hit)
        }
        Db.setFlagStr("mazeretSync", Yol.dayKey())
    }

    /** Vakitleri mazeretli yazar; kazaya yazılmışsa geri alır */
    private fun mark(key: String, idx: List<Int>) {
        var undo = 0
        Yol.edit(key) { o -> for (i in idx) if (!o.optBoolean("f$i")) { o.put("m$i", true); if (o.optBoolean("q$i")) { o.remove("q$i"); o.remove("qa$i"); undo++ } } }
        if (undo > 0) Db.setFlagInt("kaza", (Db.flagInt("kaza") - undo).coerceAtLeast(0))
    }

    /** Geçmiş, bitmiş günler: ago gün önce başladı, days gün sürdü (bugün dahil edilmez) */
    fun past(ago: Int, days: Int) { for (off in ago downTo maxOf(1, ago - days + 1)) mark(Yol.dayKey(off), (0..4).toList()) }

    /** Bitti: çıkmamış vakitler (içinde bulunulan dahil) yeniden kılınacak olur */
    fun end(now: Long = System.currentTimeMillis()) {
        sync()
        val key = Yol.dayKey()
        Yol.edit(key) { o -> for (i in 0..4) if (o.optBoolean("m$i") && endMs(key, i) > now) o.remove("m$i") }
        Db.setFlagStr("mazeretFrom", ""); Db.setFlagStr("mazeretSync", "")
    }

    fun dayNo(): Int = ((System.currentTimeMillis() - from) / 86_400_000L).toInt() + 1
    fun count(o: org.json.JSONObject) = (0..4).count { o.optBoolean("m$it") }

    private val BASLA = listOf("Şimdi", "Bugün, sabahtan beri", "Dün", "2 gün önce", "3 gün önce", "4 gün önce", "5 gün önce")
    fun askStart(a: Activity, done: () -> Unit) = a.choose("Mazeretli gün ne zaman başladı?\nNamaz sorulmaz ve kazaya yazılmaz; yazılmışsa silinir. Ramazan orucu ise sonra kaza edilir. (Buhârî, Hayz 20; Müslim, Hayz 67-69)",
        BASLA + listOf("Lohusalık: bugün başladı", "Geçmişte kaldı, işaretlemeyi unuttum")) { w ->
        val today = Gun.startMs()
        fun ok() { a.toast("Kaydedildi"); done() }
        when {
            w == 0 -> { start(System.currentTimeMillis(), false); ok() }
            w < BASLA.size -> { start(today - (w - 1) * 86_400_000L, false); ok() }
            w == BASLA.size -> { start(today, true); ok() }
            else -> a.stepper("Kaç gün önce başladı?", "Son 40 güne kadar", 7, 1, 40, "İleri") { ago ->
                a.stepper("Kaç gün sürdü?", "O günlere yazılan kaza da silinir", minOf(6, ago), 1, minOf(40, ago), "Kaydet") { d -> past(ago, d); ok() } }
        }
    }
}
