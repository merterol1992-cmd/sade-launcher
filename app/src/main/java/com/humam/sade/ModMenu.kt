package com.humam.sade

import android.app.Activity
import android.content.Intent

object ModMenu {
    /**
     * Mod değiştirme (ana ekranın durum satırı ve Planım sayfası). Daha sıkı moda geçmek anında olur;
     * daha serbest moda geçmek her zaman 30 sn bekletir
     * veya PIN ister; plana dönmek beklemez — ayarlardaki "geri sayım" seçeneğinden bağımsız.
     */
    fun ac(a: Activity, done: () -> Unit) {
        val modes = Db.modes.filter { !Smart.isPlanMode(it.id) }
        val now = Policy.current()
        if (Db.silenceActive) {
            val name = now.mode.name
            val opts = mutableListOf("$name bitsin")
            if (Db.silenceSohbet) opts.add(0, "Kürsü ekranı")
            a.choose("$name · ${Policy.untilText(Db.silenceUntil)}", opts) { w ->
                if (opts[w] == "Kürsü ekranı") a.startActivity(Intent(a, SohbetActivity::class.java))
                else if (Db.pinOn) a.looseConfirm("$name bitsin mi?", "Takvimdeki moda dönülecek.", 10) { Policy.endSilence(); done() }
                else { Policy.endSilence(); done() }
            }
            return
        }
        val kacan = Kacan.durum(a)
        val items = modes.map { if (it.id == now.mode.id) "● ${it.name}" else it.name } +
            (if (now.manual) listOf("Plana dön") else emptyList()) + listOf("Sessizlik…", "Sohbet…", "Ben Medyacıyım" + (if (Medya.on) " · açık" else "…")) +
            (if (kacan.dk > 0) listOf(Kacan.ad(kacan)) else emptyList())
        a.choose((if (Smart.current != null) "Mod · plan şu an: ${Policy.scheduled().mode.name}" else "Mod") +
            "\nSerbest: modlar kalkar, günlük haklar sürer", items) { w ->
            val extra = w - modes.size - (if (now.manual) 1 else 0)
            if (extra == 3) { Kacan.sor(a) { done() }; return@choose }
            if (extra == 2) { Medya.sor(a) { FocusService.poke(); done() }; return@choose }
            if (extra >= 0) {
                val sohbet = extra == 1
                val durs = intArrayOf(30, 60, 90, 120, 180)
                a.choose(if (sohbet) "Sohbet ne kadar?" else "Sessizlik ne kadar?", durs.map { if (it < 60) "$it dk" else if (it % 60 == 0) "${it / 60} saat" else "${it / 60} sa ${it % 60} dk" }) { d ->
                    Kapi.freeStop()
                    Policy.startSilence(durs[d], sohbet)
                    done()
                    if (sohbet) a.startActivity(Intent(a, SohbetActivity::class.java))
                }
                return@choose
            }
            if (w == modes.size) {
                val target = Policy.scheduled()
                val doIt = { Kapi.freeStop(); Db.overrideMode = -1; Plan.closeLoosen(); FocusService.poke(); done() }
                // plana dönmek kişinin en doğal hakkı: beklemez, sebep sorulmaz (yalnız veli PIN'i sorar)
                if (Db.pinOn && Policy.strictness(target.mode) < Policy.strictness(now.mode))
                    askReason(a, now.mode.name, target.mode.name, target.until ?: (System.currentTimeMillis() + 3_600_000L)) { doIt() }
                else doIt()
                return@choose
            }
            val m = modes[w]
            if (m.id == now.mode.id) return@choose
            val loosening = Policy.strictness(m) < Policy.strictness(now.mode)
            fun set(minutes: Int, counted: Boolean) {
                val t0 = System.currentTimeMillis()
                var until = t0 + minutes * 60_000L
                // gevşek mod uyku dilimine taşmaz: uyku başlayınca biter
                if (loosening && counted) Kapi.nextSleep(t0 + 60_000L, until)?.let { until = it; a.toast("Uyku ${PrayerTimes.hhmm(java.util.Calendar.getInstance().apply { timeInMillis = it }.let { c -> c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE) })}'te başlıyor; o zamana kadar") }
                if (loosening) Kapi.freeStart(until) else Kapi.freeStop()
                Db.overrideMode = m.id
                Db.overrideUntil = until
                FocusService.poke(); done()
            }
            // uyku diliminde: Dengeli/Kararlı'da yok, Yumuşak'ta gecede bir kez 15 dk
            if (loosening && Kapi.sleepNow()) {
                Kapi.nightFree(a) { mins -> Plan.logLoosen(now.mode.name, m.name, 4, System.currentTimeMillis() + mins * 60_000L); set(mins, false) }
                return@choose
            }
            // günlük Serbest bütçesi
            val left = if (loosening) Kapi.freeLeft() else Int.MAX_VALUE
            if (loosening && left <= 0) {
                Pencere(a).setTitle("Bugünkü Serbest süren bitti")
                    .setMessage("${Kapi.NAMES[Kapi.tempo]} tempoda günde ${Kapi.budget()} dk Serbest moda geçebilirsin; bugünkü süre doldu. Planın kendi serbest saatleri ayrı. Gerçekten gerekiyorsa uygulamanın bekleme ekranında \"Acil işim var · 5 dk\" var.")
                    .setPositiveButton("Tamam", null).show()
                return@choose
            }
            val durs = if (loosening) listOf(15, 30, 60, 90, 120).filter { it <= left }.ifEmpty { listOf(left) }.takeLast(4) else listOf(30, 60, 120, 240)
            val title = "${m.name} ne kadar?" + if (loosening) "\nBugün Serbest için $left dk kaldı" else ""
            a.choose(title, durs.map { if (it < 60) "$it dk" else if (it % 60 == 0) "${it / 60} saat" else "${it / 60} sa ${it % 60} dk" }) { d ->
                if (loosening) askReason(a, now.mode.name, m.name, System.currentTimeMillis() + durs[d] * 60_000L) { set(durs[d], true) }
                else set(durs[d], false)
            }
        }
    }

    /**
     * Daha serbest bir moda geçerken: önce sebep (iş, ders, iletişim cezasız; dinlenme ve
     * "dayanamadım" plana gevşetme sayılır), sonra 30 sn bekleme / PIN.
     */
    private fun askReason(a: Activity, from: String, to: String, until: Long, go: () -> Unit) {
        a.choose("$to moduna neden geçiyorsun?", Plan.REASONS.toList()) { r ->
            // tempoya göre: Yumuşak 30 sn, Dengeli 45/90, Kararlı 60→120→240 + sebep, günde 3 (iş/ders/iletişim sayılmaz)
            Kapi.instant(a, "$to moduna geç", "Şu anki $from modundan daha serbest bir moda geçiyorsun. Haftalık raporda bu süre ve açtığın uygulamalar görünecek.", counted = Plan.counts(r)) {
                Plan.logLoosen(from, to, r, until); go()
            }
        }
    }

    /** Alt menüdeki "Planım": plan varsa sayfası; yoksa ya da koruma kapalıysa ne yapılabileceği */
    fun planim(a: Activity, done: () -> Unit) {
        val plan = { a.startActivity(Intent(a, SmartActivity::class.java)) }
        when {
            Koruma.kapali -> a.choose("Koruma kapalı\nPlan ve modlar şu an çalışmıyor.", listOf("Korumayı aç", if (Smart.current != null) "Planıma bak" else "Plan kur")) { if (it == 0) Koruma.ac(a, "koruma") else plan() }
            Smart.current != null -> plan()
            else -> a.choose("Planın yok\nŞu an: ${Policy.current().mode.name}", listOf("Planımı kur", "Mod değiştir")) { if (it == 0) plan() else ac(a, done) }
        }
    }
}
