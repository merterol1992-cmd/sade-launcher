package com.humam.sade

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

/** Mod listesi. Dokun: düzenle. Uzun bas: sil. */
class ModesActivity : PageActivity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Modlar")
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
        for (m in Db.modes) {
            list.addView(label((if (m.id == active) "● " else "") + m.name, 20f).apply {
                setPadding(0, dp(12), 0, 0)
                setOnClickListener {
                    startActivity(Intent(this@ModesActivity, ModeEditActivity::class.java).putExtra("id", m.id))
                }
                setOnLongClickListener {
                    if (m.id == 0) { toast("Serbest mod silinemez"); return@setOnLongClickListener true }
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
    }
}
