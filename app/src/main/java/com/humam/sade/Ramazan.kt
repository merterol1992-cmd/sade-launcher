package com.humam.sade

import android.app.Activity
import android.content.Context
import java.util.Calendar

/** Ramazan: uyku saatleri imsaka ve yatsıya göre kurulur, bayramda kendiliğinden eski plana dönülür. İlk akşam sorulur. */
object Ramazan {
    const val SAHUR = 45; const val TERAVIH = 90
    val icinde: Boolean get() = runCatching { Yol.hijri().second == 8 }.getOrDefault(false)
    /** Bugünden bayrama kalan gün (bugün dahil); arefe akşamı ertesi günden sayılır */
    fun kalan(): Int { val bas = if (icinde) 0 else 1; var n = 0; while (n < 31 && Yol.hijri(bas + n).second == 8) n++; return if (n == 0) 0 else n + bas }
    /** Yatış ve kalkış: en erken imsaktan [SAHUR] dk önce kalkış, en geç yatsıdan [TERAVIH] dk sonra yatış; çeyrek saate yuvarlanır */
    fun saatler(gun: Int = kalan()): Pair<Int, Int> { if (!Db.hasLocation) return 23 * 60 + 30 to 4 * 60 + 30
        var imsak = 1440; var yatsi = 0; for (i in 0..gun.coerceIn(0, 30) step 3) { val t = PrayerTimes.compute(Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, i) }, Db.lat, Db.lon, Db.offsets); imsak = minOf(imsak, t[0]); yatsi = maxOf(yatsi, t[5]) }
        return ((yatsi + TERAVIH + 14) / 15 * 15) % 1440 to ((imsak - SAHUR) / 15 * 15).coerceAtLeast(0) }
    fun kur(ctx: Context) { val g = kalan(); if (g == 0) return; val (yat, kalk) = saatler(g); Smart.startPeriod(ctx, "Ramazan", kalk, yat, false, g) }

    /** Arefe akşamı ya da Ramazan'ın herhangi bir günü; en çok üç gün sorulur */
    fun sirada(saat: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        if (Smart.current == null || Smart.period != null || Koruma.kapali || !Db.flag("setupDone")) return false
        val yarin = runCatching { Yol.hijri(1).second == 8 }.getOrDefault(false); if (!icinde && !(yarin && saat >= 17)) return false
        val yil = Yol.hijri(1).third; return Db.flagInt("ramKur") != yil && Db.flagStr("ramGun") != Db.today() && Db.flagInt("ramSay_$yil") < 3 }
    fun sor(a: Activity): Boolean { Yol.init(a); if (!sirada()) return false
        val yil = Yol.hijri(1).third; Db.setFlagStr("ramGun", Db.today()); Db.setFlagInt("ramSay_$yil", Db.flagInt("ramSay_$yil") + 1); val (y, k) = saatler()
        Pencere(a).setTitle("Ramazan mübarek olsun").setMessage("Planını Ramazan'a göre kurayım mı?\n\nYatış ${Smart.hh(y)}, sahur için kalkış ${Smart.hh(k)}. Bayramda eski planına kendiliğinden dönersin." + if (Db.hasLocation) "" else "\n\nKonumunu verirsen saatler bulunduğun yere göre hesaplanır.")
            .setPositiveButton("Kur") { _, _ -> a.withParent("Ramazan planı kurulsun mu?") { Db.setFlagInt("ramKur", yil); a.toast("Ramazan planı kuruluyor…"); val c = a.applicationContext
                Thread { runCatching { kur(c) }; a.runOnUiThread { if (!a.isFinishing) { a.toast("Ramazan planın hazır"); (a as? MainActivity)?.izinYenile() } } }.start() } }
            .setNegativeButton("Sonra", null).setNeutralButton("Gerek yok") { _, _ -> Db.setFlagInt("ramKur", yil) }.show(); return true }
}
