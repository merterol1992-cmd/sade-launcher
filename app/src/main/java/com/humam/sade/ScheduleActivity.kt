package com.humam.sade

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.LinearLayout

/**
 * Haftalık takvim. Her dilim: günler + başlangıç–bitiş + mod.
 * Bitiş başlangıçtan küçükse dilim gece yarısını geçer (ör. 22:00–07:00).
 * Üst üste binen dilimlerde listedeki ilk dilim geçerlidir.
 */
class ScheduleActivity : PageActivity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Takvim")
        note("Dilime dokun: düzenle · uzun bas: sil. Hiçbir dilime girmeyen saatler Serbest moddur. Çakışmada üstteki dilim geçerlidir.")
        list = box()
        space()
        action("+ Yeni dilim") { edit(null) }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        list.removeAllViews()
        if (Db.schedule.isEmpty()) list.addView(label("Takvim boş — her zaman Serbest.", 15f, Look.dim))
        for (s in Db.schedule) {
            val modeName = Db.mode(s.mode)?.name ?: "?"
            list.addView(label("${PrayerTimes.hhmm(s.start)}–${PrayerTimes.hhmm(s.end)}  $modeName", 19f).apply {
                setPadding(0, dp(12), 0, 0)
                setOnClickListener { edit(s) }
                setOnLongClickListener {
                    slowConfirm("Dilim silinsin mi?", "${s.daysText()} ${PrayerTimes.hhmm(s.start)}–${PrayerTimes.hhmm(s.end)} $modeName", 15) {
                        Db.schedule.remove(s); Db.saveSchedule(); FocusService.poke(); refresh()
                    }
                    true
                }
            })
            list.addView(label(s.daysText(), 13f, Look.dim))
        }
        // kademeli planın koyduğu saat pencereleri (modlardan bağımsız, kategori bazlı)
        val wins = Plan.windows()
        if (Plan.active) {
            list.addView(label("Kademeli plan", 13f, Look.accent).apply { setPadding(0, dp(24), 0, 0) })
            if (Plan.nightNow > 0) list.addView(label("Gece sınırı: ${Plan.hhmm(Plan.nightNow)} sonrası Uyku", 15f).apply { setPadding(0, dp(8), 0, 0) })
            if (wins.isEmpty()) list.addView(label("Riskli saat penceresi yok (veri yetersiz ya da kullanım dağınık).", 13f, Look.dim).apply { setPadding(0, dp(8), 0, 0) })
            for (aw in wins) {
                list.addView(label("${Auto.kindName(aw.w.kind)} · ${if (aw.act == 2) "kapalı" else "bekleme"}  ${aw.w.text()}", 15f).apply {
                    setPadding(0, dp(8), 0, 0)
                    setOnClickListener { startActivity(android.content.Intent(this@ScheduleActivity, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "plan")) }
                })
            }
            list.addView(label("Bu pencereler modu değiştirmez; yalnızca o kategoriye, o saatlerde uygulanır.", 12f, Look.dim))
        }
    }

    /** Sırasıyla: günler → başlangıç → bitiş → mod. existing null ise yeni dilim. */
    private fun edit(existing: Slot?) {
        val checked = BooleanArray(7) { existing?.has(it) ?: (it < 5) }
        AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle("Günler")
            .setMultiChoiceItems(arrayOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar"), checked) { _, w, c -> checked[w] = c }
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("İleri") { _, _ ->
                var days = 0
                for (i in 0 until 7) if (checked[i]) days = days or (1 shl i)
                if (days == 0) { toast("En az bir gün seç"); return@setPositiveButton }
                pickTime("Başlangıç", existing?.start ?: 9 * 60) { start ->
                    pickTime("Bitiş", existing?.end ?: 12 * 60) { end ->
                        if (start == end) { toast("Başlangıç ve bitiş aynı olamaz"); return@pickTime }
                        val modes = Db.modes.toList()
                        choose("Mod", modes.map { it.name }) { mi ->
                            val loosen = existing != null && Policy.current().mode.id == existing.mode
                            val doIt = {
                                if (existing != null) {
                                    existing.days = days; existing.start = start; existing.end = end; existing.mode = modes[mi].id
                                } else {
                                    Db.schedule += Slot(days, start, end, modes[mi].id)
                                }
                                Db.saveSchedule(); FocusService.poke(); refresh()
                            }
                            if (loosen) slowConfirm("Etkin dilimi değiştiriyorsun", "Şu an geçerli olan kısıt değişecek.", 15, quick = true) { doIt() } else doIt()
                        }
                    }
                }
            }
            .show()
    }

    private fun pickTime(title: String, initial: Int, onPick: (Int) -> Unit) {
        val d = TimePickerDialog(this, Look.dialogTheme, { _, h, m -> onPick(h * 60 + m) }, initial / 60, initial % 60, true)
        d.setTitle(title)
        d.show()
    }
}
