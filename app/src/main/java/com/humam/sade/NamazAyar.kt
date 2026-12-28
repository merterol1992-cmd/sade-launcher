package com.humam.sade

import android.app.Activity
import android.content.Intent

/** Namaz başlığındaki ⚙: en çok aranan ayarlar tek menüde; geri kalanı ayar sayfasında. */
object NamazAyar {
    private fun ac(b: Boolean) = if (b) "açık" else "kapalı"

    fun menu(a: Activity, done: () -> Unit) {
        val oto = Yol.kazaMode != 2; val gor = Yol.flag("kazaGoster", true)
        val acts = listOf<Pair<String, () -> Unit>>(
            "Kaza kendiliğinden yazılsın: ${ac(oto)}" to { if (oto) kapat(a, done) else { ac(); a.toast("Yarından itibaren işaretlenmeyen vakit kazaya yazılır"); done() } },
            "Kaza sayacı: ${if (gor) "görünüyor" else "gizli"}" to { Yol.setFlag("kazaGoster", !gor); done() },
            "Mazeretli gün" to { mazeret(a, done) },
            "\"Kıldın mı?\" diye sor: ${ac(Db.flag("namazAsk", true))}" to { Db.setFlag("namazAsk", !Db.flag("namazAsk", true)); done() },
            "Ezan bildirimi: ${ac(Yol.flag("ezan", true))}" to { Yol.setFlag("ezan", !Yol.flag("ezan", true)); Yol.scheduleEzan(a); done() },
            "Sıradaki vakit kilit ekranında: ${ac(VakitBildirim.acik)}" to { if (!VakitBildirim.acik && (!Db.hasLocation || !Reminders.canNotify(a))) a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "prayer")) else { VakitBildirim.acik = !VakitBildirim.acik; VakitBildirim.kur(a, true); done() } },
            "Bütün namaz ayarları  ›" to { a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "prayer")) })
        a.choose("Namaz ayarları", acts.map { it.first }) { acts[it].second() }
    }

    /** Yeniden açılınca geçmiş günler kazaya yazılmasın: yarından başlar */
    fun ac(mode: Int = 0) { Db.setFlagInt("kazaMode", mode); Db.setFlagStr("kazaAutoFrom", Yol.dayKey(-1)) }

    /** Kendiliğinden yazmayı kapat; uygulamanın yazdıklarını silmek kişinin seçimi. Elle eklenenlere dokunulmaz. */
    fun kapat(a: Activity, done: () -> Unit) {
        Db.setFlagInt("kazaMode", 2); Db.setFlagInt("kazaNew", 0); done()
        val n = Yol.autoCount()
        if (n == 0) { a.toast("Artık kendiliğinden yazılmaz"); return }
        Pencere(a).setTitle("Kendiliğinden yazılan $n vakit silinsin mi?").setMessage("Artık yeni kaza yazılmayacak. Uygulamanın daha önce yazdıklarını silebilirsin; elle eklediklerin sayaçta kalır.")
            .setNegativeButton("Kalsın", null).setPositiveButton("Sil") { _, _ -> Yol.clearAuto(); a.toast("$n vakit silindi"); done() }.show()
    }

    fun mazeret(a: Activity, done: () -> Unit) {
        if (Mazeret.active) {
            val n = Mazeret.dayNo()
            a.choose("Mazeretli gün · $n. gün\nNamaz sorulmaz, kazaya yazılmaz. Dua, zikir ve salavat serbest; Kur'an okumak mezhebe göre değişir. Bitince gusledip içinde bulunduğun vakitten başla." +
                if (n > Mazeret.limit) "\n${Mazeret.limit} gün geçti (Hanefî'de en uzun süre). Bittiyse \"Bitti\"ye bas; emin değilsen bir hocaya sor." else "",
                listOf("Bitti", "Sürüyor")) { if (it == 0) { Mazeret.end(); a.toast("Kaydedildi") }; done() }
        } else Mazeret.askStart(a, done)
    }
}
