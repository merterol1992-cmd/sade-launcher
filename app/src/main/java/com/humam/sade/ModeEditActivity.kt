package com.humam.sade

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Bir modun düzenlenmesi. Uygulamaya dokundukça durum döner:
 * serbest → bekletmeli → engelli → serbest.
 * Kısıtı gevşetmek (engelliden serbeste) bu mod şu an etkinse bekletmeli onay ister.
 */
class ModeEditActivity : PageActivity() {
    private lateinit var mode: Mode
    private lateinit var appsBox: LinearLayout
    private lateinit var nameTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val m = Db.mode(intent.getIntExtra("id", -1))
        if (m == null) { finish(); return }
        mode = m

        nameTv = label(m.name, 30f).apply {
            typeface = Look.thin
            setOnClickListener {
                ask("Mod adı", mode.name) { n ->
                    if (n.isNotEmpty()) { mode.name = n; Db.saveModes(); nameTv.text = n }
                }
            }
        }
        col.addView(nameTv)
        note("İsme dokunarak değiştirebilirsin.")

        section("Bu modda")
        toggle("Bildirimleri beklet (öncelikliler hariç)", m.mute) { mode.mute = it; save() }
        toggle("Rahatsız Etmeyin'i aç", m.dnd) {
            mode.dnd = it; save()
            if (it && !SystemCtl.canDnd(this)) toast("Ayarlar › Kurulum › Rahatsız Etmeyin erişimi gerekli")
        }
        toggle("Ekranı gri tona al", m.gray) {
            mode.gray = it; save()
            if (it && !SystemCtl.canGray(this)) toast("Gri ton izni yok (Ayarlar › Görünüm)")
        }

        section("Uygulamalar  (dokun: serbest › bekletmeli › engelli)")
        appsBox = box()
    }

    override fun onResume() {
        super.onResume()
        if (::appsBox.isInitialized) refreshApps()
    }

    private fun save() {
        Db.saveModes()
        FocusService.poke()
    }

    private fun state(pkg: String): Int = when (pkg) {
        in mode.block -> 2
        in mode.friction -> 1
        else -> 0
    }

    private fun refreshApps() {
        appsBox.removeAllViews()
        val apps = Apps.cache.ifEmpty { Apps.load(this) }
            .filter { !it.work }
            .distinctBy { it.pkg }
            .sortedBy { -state(it.pkg) } // kısıtlılar üstte
        for (e in apps) {
            val tv = label("", 18f)
            tv.setPadding(0, dp(9), 0, dp(9))
            fun paint() {
                when (state(e.pkg)) {
                    2 -> { tv.text = "${e.label}   — engelli"; tv.setTextColor(Look.fg) }
                    1 -> { tv.text = "${e.label}   — bekletmeli"; tv.setTextColor(Look.fg) }
                    else -> { tv.text = e.label; tv.setTextColor(Look.dim) }
                }
            }
            paint()
            tv.setOnClickListener {
                val s = state(e.pkg)
                val next = (s + 1) % 3
                val doIt = {
                    mode.block.remove(e.pkg); mode.friction.remove(e.pkg)
                    when (next) { 1 -> mode.friction.add(e.pkg); 2 -> mode.block.add(e.pkg) }
                    save(); paint()
                }
                val activeNow = Policy.current().mode.id == mode.id
                // döngü: 0 serbest → 1 bekletmeli → 2 engelli → 0; 1→2 sıkılaştırır, 2→0 ve (geri sayılırsa) gevşetir
                if (activeNow && s != 0 && next == 0) looseConfirm(e.label, "Şu an etkin moddaki kısıtı kaldırıyorsun.") { doIt() }
                else doIt()
            }
            appsBox.addView(tv)
        }
    }
}
