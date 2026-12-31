package com.humam.sade

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout

/** Bildirim düzeni: raflar üç bölümde (hemen · sonra · susanlar); rafa dokununca yeri değişir, içindeki tek uygulama ayrılabilir */
class NotifRulesActivity : PageActivity() {
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); title("Bildirim düzeni", "bildirim"); body = box() }
    override fun onResume() { super.onResume(); render() }

    private fun satir(ad: String, alt: String, f: () -> Unit) = body.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(54); setPadding(0, dp(7), 0, dp(7))
        addView(label(ad, 17f)); if (alt.isNotEmpty()) addView(label("", 13f, Look.gray).apply { text = alt; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) }); setOnClickListener { buzz(); f() } })
    private fun bas(t: String) = body.addView(label(t.uppercase(java.util.Locale("tr")), 12f, Look.gray).apply { letterSpacing = 0.15f; setPadding(0, dp(26), 0, dp(4)) })

    private fun render() {
        body.removeAllViews(); val acik = Toplu.acik
        satir("Bildirimler toplansın: ${(Toplu.KIP.firstOrNull { it.first == Toplu.kip } ?: Toplu.KIP[3]).second}  ›", "") { choose("Toplananlar ne zaman gelsin?\nHiçbiri silinmez; istediğin an Bildirimler sayfasından bakabilirsin.", Toplu.KIP.map { it.second }) { w -> val k = Toplu.KIP[w].first
            if (k == "yok") Toplu.kip = k else { Toplu.ac(this); Toplu.kip = k }; NotifService.birak(); render() } }
        if (acik && !NotifService.granted(this)) body.addView(label("Bildirim erişimi kapalı, toplama çalışmıyor. Aç  ›", 15f, Look.red).apply { setPadding(0, dp(8), 0, dp(8)); setOnClickListener { Perms.openNotifAccess(this@NotifRulesActivity) } })
        else if (acik && !Reminders.canNotify(this)) body.addView(label("Bildirim izni kapalı: haber veremeyeceğim için hiçbirini bekletmiyorum. Aç  ›", 15f, Look.red).apply { setPadding(0, dp(8), 0, dp(8)); setOnClickListener { Toplu.ac(this@NotifRulesActivity) } })
        val apps = Apps.cache.ifEmpty { Apps.load(this) }.filter { !it.work }.distinctBy { it.pkg }
        if (acik) {
            satir("WhatsApp grupları: ${if (Toplu.grup) "toplansın" else "hemen gelsin"}  ›", "Kişilerden gelen mesajlar hep hemen gelir") { Toplu.grup = !Toplu.grup; NotifService.birak(); render() }
            val raflar = apps.groupBy { Toplu.raf(it.pkg) }
            for ((k, ad) in listOf(Toplu.SONRA to if (Toplu.kip == "namaz") "Namazlardan sonra" else "Toplananlar", Toplu.SUS to "Susanlar", Toplu.HEMEN to "Hemen gelir")) {
                val l = raflar.entries.filter { Toplu.rafKova(it.key) == k }.sortedBy { Raf.AD.keys.indexOf(it.key) }; if (l.isEmpty()) continue
                bas(ad); for ((r, x) in l) satir(Dil.t(Toplu.rafAdi(r)), x.joinToString(", ") { it.label }) { rafSor(r, x) } }
        }
        val ayri = apps.filter { Db.cfg(it.pkg).notif != 0 || (acik && Db.flagInt("tk_${it.pkg}") > 0) }
        if (ayri.isNotEmpty()) { bas("Ayrı tutulan uygulamalar"); for (e in ayri) satir(e.label, Dil.t(Toplu.adi(e.pkg))) { Toplu.sor(this, e.pkg, e.label) { render() } } }
        if (!acik) { bas("Uygulamalar"); for (e in apps) if (e !in ayri) satir(e.label, "") { Toplu.sor(this, e.pkg, e.label) { render() } } }
        body.addView(label("Arama ve SMS'e hiç dokunulmaz. Kargo, kurye ve doğrulama kodu gibi bildirimler beklemez. Bekletilen bildirim gelirken telefon bir an ses çıkarabilir; hiç duymak istemediğini telefonun kendi ayarından kapat.", 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(24), 0, dp(20)) })
    }

    private fun rafSor(r: String, l: List<AppEntry>) = choose(Toplu.rafAdi(r), Toplu.ADLAR.take(3) + "İçindeki tek bir uygulamayı ayır…") { w ->
        if (w < 3) { Toplu.rafYaz(r, listOf(Toplu.HEMEN, Toplu.SONRA, Toplu.SUS)[w]); render() }
        else choose("Hangi uygulama?", l.map { it.label }) { i -> Toplu.sor(this, l[i].pkg, l[i].label) { render() } } }
}
