package com.humam.sade

import android.app.Activity
import java.util.Calendar

/**
 * Kaçan serbest saat: planın bugünkü serbest saati geçti ve o sırada sosyal medya, video, oyun hiç açılmadıysa aynı gün sonra kullanılabilir.
 * Yer değiştirir, artmaz: geçmiş serbest hücre ile şu andan sonrakiler takas edilir; böylece ikinci kez kullanılamaz.
 * İş, güne başlangıç, yatmadan önceki saat ve uykuya taşmaz; ertesi güne kalmaz; günlük haklar değişmez.
 */
object Kacan {
    /** [dk] kaçan toplam, [simdi] şu anda başlatılabilecek en uzun süre, [bos] kaçan hücreler, [neden] şimdi neden olmuyor */
    class Durum(val dk: Int, val simdi: Int, val bos: List<Int>, val neden: String = "")
    private val YOK = Durum(0, 0, emptyList())
    private const val C = BugunPlan.CELL
    /** Yanlışlıkla açıp kapatmak hakkı yakmasın */
    private const val ESIK = 2

    /** [tur]: hücrenin plan türü (Smart.T_*); [acik]: o aralıkta dikkat dağıtıcıda geçen dakika */
    fun hesap(cur: IntArray, base: IntArray, tur: (Int) -> Int, nowMin: Int, acik: (Int, Int) -> Int): Durum {
        val n = (nowMin / C).coerceIn(0, BugunPlan.N - 1)
        // planın serbest saati ya da kişinin bugün oraya kaydırdığı saat; başka vakitler kendiliğinden serbestse hak sayılmaz
        fun hak(i: Int) = BugunPlan.free(cur[i]) && (tur(i) == Smart.T_SOCIAL || !BugunPlan.free(base[i]))
        val bos = ArrayList<Int>(); var i = 0
        while (i < n) {
            if (!hak(i)) { i++; continue }
            var j = i; while (j < BugunPlan.N && hak(j)) j++
            if (j <= n && acik(i * C, j * C) < ESIK) bos += i until j      // süren saat daha kaçmış değildir
            i = j
        }
        if (bos.isEmpty()) return YOK
        val dk = bos.size * C
        if (BugunPlan.free(cur[n])) return Durum(dk, 0, bos, "Şu an zaten serbestsin.")
        var k = n
        while (k < BugunPlan.N && k - n < bos.size && !BugunPlan.free(cur[k]) && tur(k) == Smart.T_OTHER && Db.mode(cur[k])?.let { Policy.isSleep(it) } != true) k++
        val neden = if (k > n) "" else when (tur(n)) { Smart.T_WORK -> "İş ya da ders saatin bitince kullanabilirsin."; Smart.T_MORNING -> "Güne başlangıçtan sonra kullanabilirsin."; else -> "Yatmadan önceki saatte ve uykuda kullanılmaz." }
        return Durum(dk, (k - n) * C, bos, neden)
    }

    /** Kaçan [dk] dakikayı şimdiye alır */
    fun tasi(cur: IntArray, d: Durum, nowMin: Int, dk: Int): IntArray {
        val out = cur.copyOf(); val n = nowMin / C
        for (k in 0 until minOf(dk, d.simdi) / C) { val g = d.bos[k]; out[n + k] = cur[g]; out[g] = cur[n + k] }
        return out
    }

    private fun dakika(c: Calendar) = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    fun durum(a: android.content.Context): Durum {
        if (!Smart.planVar || Vicdan.acik || Policy.current().manual || !Usage.granted(a)) return YOK
        val c = Calendar.getInstance()
        val gun0 = (c.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        fun an(m: Int) = (gun0.clone() as Calendar).apply { add(Calendar.MINUTE, m) }.timeInMillis
        return runCatching {
            val g = Smart.grid(Smart.effectiveProfile(), Policy.dayIndex(c))
            hesap(BugunPlan.current(c), BugunPlan.base(c), { g[it * C] }, dakika(c)) { f, t ->
                (Usage.range(a, an(f), an(t)).perApp.filter { Auto.kindOf(it.key) in intArrayOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME) }.values.sum() / 60_000).toInt() }
        }.getOrDefault(YOK)
    }

    fun ad(d: Durum) = "Kaçan serbest saatin · ${d.dk} dk"

    fun sor(a: Activity, done: () -> Unit) {
        val d = durum(a)
        if (d.dk == 0) { a.toast("Bugün kaçan serbest saat yok"); done(); return }
        if (d.simdi == 0) { Pencere(a).setTitle("${d.dk} dk duruyor").setMessage(d.neden + " Hakkın bu gece biter, yarına kalmaz.").setPositiveButton("Tamam", null).show(); return }
        val s = (listOf(15, 30, 60).filter { it < d.simdi } + d.simdi)
        a.choose("Kaçan serbest saatini kullan\nBugün ${d.dk} dk kullanmadın. Günlük hakların aynı kalır.", s.map { "Şimdi · $it dk" }) { w ->
            val go = {
                val c = Calendar.getInstance(); val y = durum(a)      // pencere açıkken saat ilerlemiş olabilir
                if (y.simdi < C) a.toast("Şu an kullanılamıyor") else {
                    BugunPlan.save(tasi(BugunPlan.current(c), y, dakika(c), s[w])); Db.logInc("kacan"); a.toast("Serbest saatin başladı: ${minOf(s[w], y.simdi)} dk")
                }
                done()
            }
            if (Db.pinOn) a.withParent("Kaçan serbest saat kullanılsın mı?") { go() } else go()
        }
    }
}
