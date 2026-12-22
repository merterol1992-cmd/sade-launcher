package com.humam.sade

/**
 * Bekleme ekranı işe yarıyor mu: uygulama uygulama vazgeçme oranı (son 14 gün).
 * Bekleme süresi ezbere uzamaz: çoğu kez vazgeçiliyorsa kısa süre yetiyor, hiç vazgeçilmiyorsa uzatmak yalnız kızdırıyor.
 */
object Etki {
    fun cancel(pkg: String) = Db.logInc("gv:$pkg")
    fun enter(pkg: String) = Db.logInc("gg:$pkg")

    class Oran(val cancel: Int, val enter: Int) { val n get() = cancel + enter; val pct get() = if (n == 0) 0 else cancel * 100 / n }
    fun of(pkg: String, days: Int = 14) = Oran(Reels.sum("gv:$pkg", days), Reels.sum("gg:$pkg", days))

    /** Gün içinde her açılışta beklemeye eklenen saniye */
    fun step(o: Oran): Int = if (o.n < 10) 5 else if (o.pct >= 50 || o.pct < 10 && o.n >= 20) 0 else 5
    fun step(pkg: String) = step(of(pkg))

    /** Yeterince denendi ve neredeyse hiç durdurmadı: başka bir önlem gerek */
    fun useless(o: Oran) = o.n >= 20 && o.pct < 10
}
