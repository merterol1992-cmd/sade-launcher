package com.humam.sade

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

/** Mod listesi. Dokun: düzenle. Uzun bas: sil. */
class ModesActivity : PageActivity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Modlar", "plan")
        note("Mod, o an hangi uygulamaların engelli ya da bekletmeli olduğunu belirler. Takvim modları saate göre değiştirir; ana ekrandaki mod satırına dokunarak elle de seçebilirsin.")
        list = box()
        space()
        action("+ Yeni mod") {
            ask("Mod adı", "") { n ->
                if (n.isEmpty()) return@ask
                val id = (Db.modes.maxOfOrNull { it.id } ?: 0) + 1
                Db.modes += Mode(id, n)
                Db.saveModes()
                refresh()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        list.removeAllViews()
        val active = Policy.current().mode.id
        val smart = Smart.current != null
        if (smart) {
            list.addView(label("AKILLI PLANIN MODLARI", 12f, Look.accent).apply { letterSpacing = 0.1f; setPadding(0, dp(8), 0, 0) })
            list.addView(label("Plan yönetir; her hafta yeniden yazılır. Gerekçeleri görmek için dokun.", 13f, Look.gray))
            for (m in Db.modes.filter { Smart.isPlanMode(it.id) }) {
                list.addView(label((if (m.id == active) "● " else "") + m.name, 20f, if (m.id == active) Look.accent else Look.fg).apply {
                    setPadding(0, dp(12), 0, 0)
                    setOnClickListener { startActivity(Intent(this@ModesActivity, SmartActivity::class.java)) }
                })
                list.addView(label(m.summary(), 13f, Look.dim).apply { setPadding(0, 0, 0, dp(4)) })
            }
            list.addView(label("KENDİ MODLARIN", 12f, Look.gray).apply { letterSpacing = 0.1f; setPadding(0, dp(24), 0, 0) })
            list.addView(label("Plan sürerken takvimde kullanılmaz; ana ekrandan elle seçebilirsin. Günlük haklar her modda geçerlidir.", 13f, Look.gray))
        }
        for (m in Db.modes.filter { !Smart.isPlanMode(it.id) }) {
            list.addView(label((if (m.id == active) "● " else "") + m.name, 20f, if (m.id == active) Look.accent else Look.fg).apply {
                setPadding(0, dp(12), 0, 0)
                setOnClickListener {
                    startActivity(Intent(this@ModesActivity, ModeEditActivity::class.java).putExtra("id", m.id))
                }
                setOnLongClickListener {
                    if (m.id == 0 || m.id == Db.PRAYER_MODE) { toast("${m.name} modu silinemez"); return@setOnLongClickListener true }
                    slowConfirm("${m.name} silinsin mi?", "Bu modu kullanan takvim dilimleri de silinir.", 10) {
                        Db.modes.remove(m)
                        Db.schedule.removeAll { it.mode == m.id }
                        Db.saveModes(); Db.saveSchedule()
                        FocusService.poke()
                        refresh()
                    }
                    true
                }
            })
            list.addView(label(m.summary(), 13f, Look.dim).apply { setPadding(0, 0, 0, dp(4)) })
        }
        // mod değil, her modda geçerli bir ayar; ama kişi onu burada arıyor
        list.addView(label("İŞİN SOSYAL MEDYAYSA", 12f, Look.gray).apply { letterSpacing = 0.1f; setPadding(0, dp(24), 0, 0) })
        list.addView(label((if (Medya.on) "● " else "") + "Ben Medyacıyım", 20f, if (Medya.on) Look.accent else Look.fg).apply { setPadding(0, dp(12), 0, 0); setOnClickListener { buzz(); Medya.sor(this@ModesActivity) { refresh() } } })
        list.addView(label(Medya.durum(), 13f, Look.dim).apply { setPadding(0, 0, 0, dp(4)) })
    }
}
