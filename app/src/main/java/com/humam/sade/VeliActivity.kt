package com.humam.sade

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Velinin bir uygulamaya koyduğu tek kural. Artı sayı: günde o kadar dakika */
object VeliKural {
    const val YOK = 0
    const val BEKLE = -1
    const val KAPALI = -2
    val SECENEK = intArrayOf(YOK, BEKLE, 15, 30, 60, 120, KAPALI)

    fun durum(pkg: String): Int = Db.cfg(pkg).let { c -> if (c.block) KAPALI else if (c.limit > 0) c.limit else if (c.friction) BEKLE else YOK }
    fun ad(v: Int): String = when (v) { YOK -> "ek kural yok"; BEKLE -> "beklemeli"; KAPALI -> "tamamen kapalı"; else -> "günde $v dk" }

    /** Hemen geçerli; yarına bekleyen değişiklik ve önceden verilmiş kısa izin de silinir */
    fun yaz(pkg: String, v: Int) {
        for (t in listOf("appLim", "appFr", "appBl")) Bekleyen.sil(t, pkg)
        Db.edit(pkg) { it.block = v == KAPALI; it.limit = v.coerceAtLeast(0); it.friction = v == BEKLE }
        Db.setGrant(pkg, 0L)
    }

    class Degisen(val ad: String, val eski: String, val yeni: String) { override fun toString() = "$ad: $eski → $yeni" }

    /** Sayfadaki taslak: Kaydet'e kadar hiçbir şey uygulanmaz */
    class Taslak {
        val uyg = LinkedHashMap<String, Int>()
        val gun = HashMap<Int, Int>()
        var yat = -1; var kalk = -1

        private val uykuDegisti get() = yat >= 0 && Smart.profile.let { it.sleep != yat || it.wake != kalk }
        fun degisenler(ad: (String) -> String): List<Degisen> {
            val out = ArrayList<Degisen>()
            if (uykuDegisti) Smart.profile.let { out += Degisen("Uyku", "${Smart.hh(it.sleep)}–${Smart.hh(it.wake)}", "${Smart.hh(yat)}–${Smart.hh(kalk)}") }
            for (k in Veli.ASK) gun[k]?.takeIf { it != Db.catDays(k) }?.let { out += Degisen(Auto.kindName(k), Veli.daysText(Db.catDays(k)), Veli.daysText(it)) }
            for ((p, v) in uyg) if (v != durum(p)) out += Degisen(ad(p), ad(durum(p)), ad(v))
            return out
        }
        private fun ad(v: Int) = VeliKural.ad(v)

        /** Kuralları yazar. Uyku saati değiştiyse true: plan arka planda yeniden kurulmalı */
        fun uygula(): Boolean {
            for ((p, v) in uyg) if (v != durum(p)) yaz(p, v)
            for ((k, m) in gun) if (m != Db.catDays(k)) { Db.setCatDays(k, m); Veli.setAsked(k) }
            if (!uykuDegisti) return false
            Smart.profile = Smart.profile.also { it.sleep = yat; it.wake = kalk }
            BugunPlan.clear(); Db.setFlagStr("bpFrozen", "")
            return true
        }
    }
}

/** Veli sayfası: PIN'le girilir, şu anki kurallar görünür, değiştirilir; Kaydet'te hepsi birden geçerli olur. */
class VeliActivity : PageActivity() {
    private val t = VeliKural.Taslak()
    private lateinit var kaydet: TextView
    private lateinit var kok: LinearLayout
    private var hepsi = false
    private var soruyor = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Db.pinOn) { finish(); return }
        (scroller.parent as? ViewGroup)?.removeView(scroller)
        kok = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kok.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))
        kaydet = label("", 17f, Look.bg).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(16), dp(12), dp(16)); setOnClickListener { buzz(); sor() } }
        kok.addView(kaydet, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(20), dp(8), dp(20), dp(14)) })
        setContentView(kok)
        kur()
    }

    /** Ekran kapanıp açıldıysa ya da süre dolduysa yeniden PIN ister */
    override fun onResume() {
        super.onResume()
        if (isFinishing || !::kok.isInitialized) return
        if (Veli.parentNow()) { kok.visibility = View.VISIBLE; return }
        kok.visibility = View.INVISIBLE
        if (soruyor) return
        soruyor = true
        withParent("Veli sayfası", onCancel = { soruyor = false; finish() }) { soruyor = false; kok.visibility = View.VISIBLE }
    }

    override fun onDestroy() { if (isFinishing) Veli.kapat(); super.onDestroy() }

    override fun onBack() {
        if (!::kok.isInitialized || !Veli.parentNow() || liste().isEmpty()) { finish(); return }
        Pencere(this).setTitle("Kaydedilmedi").setMessage("Yaptığın değişiklikler geçerli olmayacak.")
            .setNegativeButton("Kaydetmeden çık") { _, _ -> finish() }.setPositiveButton("Düzenlemeye dön", null).show()
    }

    private fun liste() = t.degisenler { Apps.labelOf(this, it) }

    private fun kur() {
        val y = scroller.scrollY
        col.removeAllViews()
        title("Veli sayfası", "pin")
        col.addView(label("Şu anki kurallar aşağıda. Değiştirmek istediğine dokun; Kaydet deyince hemen geçerli olur.", 14f, Look.gray).apply { setLineSpacing(0f, 1.2f) })

        val p = Smart.profile
        if (Smart.current != null) {
            section("Uyku saati")
            if (Smart.period != null || p.shift == 2) note(if (p.shift == 2) "Uyku saati vardiyaya göre değişiyor; planın tamamından düzenlenir." else "Şu an geçici bir dönem açık; uyku saati dönem bitince buradan değişir.")
            else {
                val a = if (t.yat >= 0) t.yat else p.sleep; val b = if (t.yat >= 0) t.kalk else p.wake
                satir("Yatış – kalkış", "${Smart.hh(p.sleep)}–${Smart.hh(p.wake)}", "${Smart.hh(a)}–${Smart.hh(b)}") {
                    saatAralik("Uyku saati", "Yatış", a, "Kalkış", b) { x, z -> t.yat = x; t.kalk = z; kur() }
                }
            }
        }

        section("Hangi günler açık")
        for (k in Veli.ASK) {
            col.addView(label(Auto.kindName(k), 16f).apply { setPadding(0, dp(10), 0, 0) })
            col.addView(dayChips(t.gun[k] ?: Db.catDays(k)) { m -> t.gun[k] = m; tus() })
        }

        section("Uygulamalar")
        val all = Apps.cache.distinctBy { it.pkg }.filter { it.pkg != packageName && !Auto.isPhoneComm(it.pkg) }.sortedBy { it.label.lowercase(java.util.Locale("tr")) }
        val (on, diger) = all.partition { Auto.kindOf(it.pkg) != Auto.NONE || VeliKural.durum(it.pkg) != VeliKural.YOK || t.uyg.containsKey(it.pkg) }
        for (e in on) uygulama(e)
        if (hepsi) for (e in diger) uygulama(e)
        else if (diger.isNotEmpty()) action("Diğer uygulamalar (${diger.size})  ›", 16f, Look.accent) { hepsi = true; kur() }
        note("\"Ek kural yok\": yalnız plan ve gün kuralları geçerli. Süre dolunca ya da uygulama kapalıyken yalnız sen PIN'le açabilirsin. Telefon ve rehber listede yok; onlar hep açık.")

        section("Plan")
        action("Planın tamamını düzenle  ›", 16f, Look.accent) {
            if (liste().isNotEmpty()) toast("Önce buradaki değişiklikleri kaydet") else startActivity(android.content.Intent(this, SmartActivity::class.java))
        }
        tus()
        scroller.post { scroller.scrollTo(0, y) }
    }

    private fun uygulama(e: AppEntry) {
        val eski = VeliKural.durum(e.pkg); val yeni = t.uyg[e.pkg] ?: eski
        satir(e.label, VeliKural.ad(eski), VeliKural.ad(yeni)) {
            val o = (VeliKural.SECENEK.toList() + eski).distinct()
            choose("${e.label}\nŞu an: ${VeliKural.ad(eski)}", o.map { v -> (if (v == yeni) "✓ " else "") + when (v) { VeliKural.YOK -> "Ek kural yok"; VeliKural.BEKLE -> "Her açılışta beklemeli"; VeliKural.KAPALI -> "Tamamen kapalı"; else -> "Günde $v dk" } }) { w ->
                if (o[w] == eski) t.uyg.remove(e.pkg) else t.uyg[e.pkg] = o[w]
                kur()
            }
        }
    }

    private fun satir(ad: String, eski: String, yeni: String, tik: () -> Unit) {
        val d = eski != yeni
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(10))
            addView(label(ad, 17f))
            addView(label(if (d) "$eski  →  $yeni" else eski, 14f, if (d) Look.accent else Look.gray))
            setOnClickListener { buzz(); tik() }
        })
    }

    private fun tus() {
        val n = liste().size
        kaydet.text = if (n == 0) "Değişiklik yok · Çık" else "$n değişikliği kaydet"
        kaydet.setTextColor(if (n == 0) Look.gray else Look.bg)
        kaydet.background = KartPage.round(this, 18, if (n == 0) 0 else Look.accent, if (n == 0) Look.dim else Look.accent)
    }

    private fun sor() {
        val l = liste()
        if (l.isEmpty()) { finish(); return }
        Pencere(this).setTitle("Böyle olacak").setMessage(l.joinToString("\n\n") { "${it.ad}\n${it.eski}  →  ${it.yeni}" })
            .setNegativeButton("Düzenlemeye dön", null).setPositiveButton("Kaydet ve çık") { _, _ -> bitir(l) }.show()
    }

    private fun bitir(l: List<VeliKural.Degisen>) {
        l.asReversed().forEach { Db.logVeli("Kural · $it") }
        val plan = t.uygula()
        FocusService.poke()
        val app: Context = applicationContext
        if (plan) Thread {
            val ok = runCatching { Smart.rebuild(app) }.isSuccess
            android.os.Handler(android.os.Looper.getMainLooper()).post { FocusService.poke(); if (!ok) android.widget.Toast.makeText(app, Dil.t("Uyku saati plana işlenemedi, yeniden dene"), android.widget.Toast.LENGTH_LONG).show() }
        }.start()
        toast("Kaydedildi"); finish()
    }
}
