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
        val planned = Smart.current != null
        note(if (planned) "Bu takvimi Akıllı plan yönetiyor. Değiştirmek için Planım › Soruları yeniden yanıtla; elle düzenlemek için planı durdur (plan öncesi takvimin geri gelir)."
             else "Dilime dokun: düzenle · uzun bas: sil. Hiçbir dilime girmeyen saatler Serbest moddur. Çakışmada üstteki dilim geçerlidir.")
        list = box()
        space()
        if (planned) action("Planımı aç  ›") { startActivity(android.content.Intent(this, SmartActivity::class.java)) }
        else action("+ Yeni dilim") { edit(null) }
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
            val planned = Smart.current != null
            list.addView(label("${PrayerTimes.hhmm(s.start)}–${PrayerTimes.hhmmEnd(s.end)}  $modeName", 19f).apply {
                setPadding(0, dp(12), 0, 0)
                setOnClickListener { if (planned) startActivity(android.content.Intent(this@ScheduleActivity, SmartActivity::class.java)) else edit(s) }
                if (!planned) setOnLongClickListener {
                    val del = { Db.schedule.remove(s); Db.saveSchedule(); FocusService.poke(); refresh() }
                    val msg = "${s.daysText()} ${PrayerTimes.hhmm(s.start)}–${PrayerTimes.hhmmEnd(s.end)} $modeName"
                    if (Policy.current().mode.id == s.mode) Kapi.instant(this@ScheduleActivity, "Etkin dilim silinsin mi?", msg) { del() }
                    else slowConfirm("Dilim silinsin mi?", msg, 15) { del() }
                    true
                }
            })
            list.addView(label(s.daysText(), 13f, Look.dim))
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
                            val looser = loosen && Policy.strictness(modes[mi]) < Policy.strictness(Policy.current().mode)
                            if (looser) Kapi.instant(this@ScheduleActivity, "Etkin dilimi gevşetiyorsun", "Şu an geçerli olan kısıt gevşeyecek.") { doIt() } else doIt()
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
