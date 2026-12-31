package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Keşif ipuçları: kullanıcının henüz açmadığı ya da kullanmadığı özellikleri ana ekranda tek satırla hatırlatır.
 * Günde bir ipucu; dokununca ilgili yere götürür, uzun basınca o ipucu bir daha çıkmaz.
 * Koşulu artık sağlanmayan (özelliği kullanmaya başlanan) ipucu kendiliğinden kaybolur.
 */
object Tips {

    class Tip(val id: String, val text: String, val show: (Context) -> Boolean, val act: (Activity) -> Unit)

    /** Kapalı bir sayfayı açar (özelliği kapalıysa onu da açar) */
    fun enablePage(k: Int) {
        Pages.setHidden(k, false)
        when (k) { MainActivity.P_YOL -> Db.featYol = true; MainActivity.P_TASKS -> Db.featTasks = true; MainActivity.P_KART -> Db.setFlag("featKart", true) }
    }

    fun pageOff(k: Int) = k !in Pages.visibleOrder()

    private fun settings(a: Activity, page: String) =
        a.startActivity(Intent(a, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, page))

    val ALL = listOf(
        Tip("yeni14", "1.4 geldi: neler değişti, kısaca bak",
            { Db.flagStr("duzen") == "eski" }, { a -> a.startActivity(Intent(a, YeniActivity::class.java)) }),
        Tip("smart", "Akıllı planlama: birkaç soru ve kullanımına göre sana özel takvim kurar",
            { Smart.current == null && Usage.granted(it) }, { a -> a.startActivity(Intent(a, SmartActivity::class.java)) }),
        Tip("mola", "Zorlanırsan silme, mola ver: planın durur, hakların 2 katına çıkar",
            { Smart.planVar && !Vicdan.acik && !Db.pinOn && Db.flagStr("molaSon").isEmpty() }, { a -> Vicdan.sor(a) { } }),
        Tip("yol", "Ahiret Yolum: Hasan el-Bennâ'nın 10 tavsiyesi, muhasebe ve ezber takibi. Açmak için dokun",
            { pageOff(MainActivity.P_YOL) }, { a -> enablePage(MainActivity.P_YOL); a.recreate() }),
        Tip("tasks", "Görevler: saatli hatırlatma ve alarmlı iş listesi. Açmak için dokun",
            { pageOff(MainActivity.P_TASKS) }, { a -> enablePage(MainActivity.P_TASKS); a.recreate() }),
        Tip("pano", "Pano: ders programı, hedef, resim ve notlarını ana ekrana koy. Açmak için dokun",
            { pageOff(MainActivity.P_PANO) }, { a -> enablePage(MainActivity.P_PANO); a.recreate() }),
        Tip("kuran", "Kur'an sayfası: mushaf PDF'ini aç, kaldığın yerden oku; hatmin ve günlük okuman takip edilir",
            { Db.flagStr("readerQuran").isEmpty() }, { a -> enablePage(MainActivity.P_KURAN); a.recreate() }),
        Tip("oku", "Canın sıkılınca Reels yerine: Okuma sayfasına PDF kitaplarını ekle, okuduğun sayfalar Ahiret Yolum'a sayılır",
            { Db.flagStr("readerBooks").length < 5 }, { a -> enablePage(MainActivity.P_OKU); a.recreate() }),
        Tip("namaz", "Namaz vakitleri için konumu bir kez al: ezan, \"Kıldın mı?\" ve kaza takibi açılır",
            { !Db.hasLocation }, { a -> settings(a, "prayer") }),
        Tip("people", "Öncelikli kişiler: ailenin ve dernek yönetiminin mesajları hiçbir modda bekletilmesin",
            { Db.flagStr("priorityPeople").isBlank() && NotifService.granted(it) }, { a -> settings(a, "bildirim") }),
        Tip("why", "Bir uygulamaya uzun bas › \"Durumu\": neden açık ya da kapalı olduğunu adım adım gösterir",
            { true }, { a -> a.toast("Uygulama listesinde bir uygulamaya uzun bas") }),
        Tip("fikir", "Aklına gelen fikri kaybetme: yukarı kaydırma ya da çift dokunmaya \"Fikir yakala\" atanabilir",
            { Gestures.action(Gestures.DOUBLE) != Gestures.IDEA && Gestures.action(Gestures.UP) != Gestures.IDEA }, { a -> settings(a, "look") }),
        Tip("ev", "Ana ekranı düzenle: boş yere basılı tut, sürükleyerek yerleştir; kitap, pano ya da kartlarını ekle",
            { Db.favorites.none { it.startsWith("tool:") } }, { a -> (a as? MainActivity)?.duzenAc() }),
        Tip("dene", "Bekleme ekranı ne işe yarar? Yarım dakikada dene",
            { Koruma.acik && !Db.flag("denendi") }, { a -> DeneActivity.open(a) }),
    )

    private fun dismissed(id: String) = Db.flag("tipOff_$id")
    fun dismiss(id: String) = Db.setFlag("tipOff_$id", true)

    fun sifirla() = ALL.forEach { if (Db.flagInt("tipN_${it.id}") > 0) Db.setFlagInt("tipN_${it.id}", 0) }

    /** Bugünün ipucu (yoksa null). Gün boyunca aynı ipucu kalır. */
    fun today(ctx: Context): Tip? {
        if (!Db.flag("tips", true) || !Db.flag("setupDone")) return null
        val day = Db.today()
        val keep = Db.flagStr("tipDay")
        val cur = Db.flagStr("tipId")
        if (keep == day) return ALL.firstOrNull { it.id == cur && !dismissed(it.id) && runCatching { it.show(ctx) }.getOrDefault(false) }
        // üç gün çıkıp dokunulmayan ipucu bir daha gelmez
        val eligible = ALL.filter { !dismissed(it.id) && Db.flagInt("tipN_${it.id}") < 3 && runCatching { it.show(ctx) }.getOrDefault(false) }
        if (eligible.isEmpty()) return null
        // sırayla dolaş: dünkü ipucundan sonrakini seç
        val last = ALL.indexOfFirst { it.id == cur }
        val next = eligible.firstOrNull { it.id == "yeni14" } ?: eligible.firstOrNull { ALL.indexOf(it) > last } ?: eligible.first()
        Db.setFlagStr("tipDay", day); Db.setFlagStr("tipId", next.id); Db.setFlagInt("tipN_${next.id}", Db.flagInt("tipN_${next.id}") + 1)
        return next
    }
}
