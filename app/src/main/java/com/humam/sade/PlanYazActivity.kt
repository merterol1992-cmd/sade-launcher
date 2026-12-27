package com.humam.sade

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Bu yılki hedefi güne indirme: 1) birkaç soru · 2) yapay zekâya git, cevabı getir · 3) gör, istemediğini çıkar, kur.
 * Kendi görevinde açılır ve her adım saklanır: yapay zekâ uygulamasına gidip dönünce, ana ekrana basılsa da kaldığı yerden sürer.
 */
class PlanYazActivity : BaseActivity() {
    companion object {
        private const val CH = "planDonus"; private const val NID = 7741
        fun open(ctx: Context) = ctx.startActivity(Intent(ctx, PlanYazActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        /** Yapay zekâdayken dönüş yolu: dokununca cevap sayfası */
        private fun donusYolu(c: Context) { if (!Reminders.canNotify(c)) return
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CH, Dil.t("Yarım kalan plan"), NotificationManager.IMPORTANCE_LOW))
            runCatching { nm.notify(NID, Notification.Builder(c, CH).setSmallIcon(R.drawable.ic_bell).setContentTitle(Dil.t("Planın seni bekliyor")).setContentText(Dil.t("Cevabı kopyaladıysan buraya dokun; kendiliğinden gelir."))
                .setContentIntent(PendingIntent.getActivity(c, 7741, Intent(c, PlanYazActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).setAutoCancel(true).build()) }
        }
        private fun donusSil(c: Context) = runCatching { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NID) }
    }
    private var t = Hedef.Taslak()
    private lateinit var bahce: BahceView
    private lateinit var govde: FrameLayout
    private var notEt: EditText? = null
    private val cikan = HashSet<String>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Yol.init(this); val v = Vakit.simdi(); sahneZemin(v)
        bahce = BahceView(this).apply { Avlu.donat(this); goster(v); derin = .78f }; govde = FrameLayout(this)
        setContentView(FrameLayout(this).apply { addView(bahce, FrameLayout.LayoutParams(-1, -1)); addView(govde, FrameLayout.LayoutParams(-1, -1)) })
        t = Hedef.taslak() ?: Hedef.Taslak(); ciz()
    }
    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); sakla(); t = Hedef.taslak() ?: Hedef.Taslak(); ciz() }
    override fun onResume() { super.onResume(); donusSil(this) }
    override fun onPause() { sakla(); super.onPause() }
    private fun sakla() { if (isFinishing) return; notEt?.let { t.not = it.text.toString() }; Hedef.taslakYaz(t) }
    override fun onBack() { if (t.step > 0) { t.step--; if (t.step == 0) t.cevap = ""; Hedef.taslakYaz(t); ciz(); return }; notEt?.let { t.not = it.text.toString() }; Hedef.taslakYaz(t); kapat() }
    private fun kapat() { donusSil(this); finishAndRemoveTask() }

    /** Kopyalanan cevap kendiliğinden gelir (pano yalnız ekran öndeyken okunabilir) */
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has && t.step == 1) YapayZeka.clip(this).let { if (Hedef.cevapMi(it)) al(it) } }
    private fun al(s: String) { t.cevap = s; t.step = 2; cikan.clear(); Hedef.taslakYaz(t); buzz(); ciz() }

    // ---- parçalar
    private fun ciz() {
        notEt = null; val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; isFocusableInTouchMode = true; setPadding(dp(24), dp(6), dp(24), dp(16)) }
        val alt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(4), dp(24), dp(14)) }
        c.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(hz(if (t.step == 0) "‹ Kapat" else "‹ Geri", 15f, Hz.SOFT).apply { minHeight = dp(46); minWidth = dp(72); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); onBack() } }, LinearLayout.LayoutParams(0, -2, 1f)); addView(hz("${t.step + 1} / 3", 14f, Hz.SOFT)) })
        when (t.step) { 0 -> sorular(c, alt); 1 -> bekle(c, alt); else -> onizle(c, alt) }
        govde.removeAllViews(); govde.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(c) }, LinearLayout.LayoutParams(-1, 0, 1f)); addView(alt) }, FrameLayout.LayoutParams(-1, -1))
    }
    private fun bas(c: LinearLayout, s: String) = c.addView(hz(s, 15.5f, Hz.ALTIN).apply { setPadding(0, dp(22), 0, dp(8)) })
    private fun tus(c: LinearLayout, s: String, f: () -> Unit) = c.addView(hz(s, 17f, android.graphics.Color.rgb(33, 23, 10)).apply { gravity = Gravity.CENTER; typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD); setPadding(dp(20), dp(15), dp(20), dp(15)); background = KartPage.round(context, 28, Hz.ALTIN); setOnClickListener { buzz(); f() } }, LinearLayout.LayoutParams(-1, -2))
    private fun baglar(c: LinearLayout, vararg l: Pair<String, () -> Unit>) = c.addView(LinearLayout(this).apply { gravity = Gravity.CENTER; for ((s, f) in l) addView(hz(s, 14.5f, Hz.ALTIN).apply { gravity = Gravity.CENTER; minHeight = dp(46); setPadding(dp(11), 0, dp(11), 0); setOnClickListener { buzz(); f() } }) })
    private fun cipler(c: LinearLayout, l: List<String>, on: (Int) -> Boolean, sec: (Int) -> Unit) { val vs = ArrayList<TextView>(); val s = Sar(this, dp(8))
        fun boya() = vs.forEachIndexed { i, v -> v.setTextColor(if (on(i)) android.graphics.Color.rgb(33, 23, 10) else Hz.INK); v.background = KartPage.round(this, 22, if (on(i)) Hz.ALTIN else 0x550C1A22, if (on(i)) 0 else Hz.KENAR); v.isSelected = on(i) }
        l.forEachIndexed { i, x -> vs += hz(x, 15.5f).apply { setPadding(dp(15), dp(10), dp(15), dp(10)); setOnClickListener { buzz(); sec(i); boya() } }.also { s.addView(it) } }; boya(); c.addView(s, LinearLayout.LayoutParams(-1, -2)) }

    // ---- 1: sorular
    private fun sorular(c: LinearLayout, alt: LinearLayout) {
        c.addView(hz("Planını kuralım", 30f, Hz.INK, true))
        val d = Hedef.komutDallari()
        c.addView(hz(if (d.isEmpty()) "Önce \"Bu yılki hedefim\" sayfasında en az bir dal için hedef seç." else d.joinToString("\n") { "${it.ad}: ${Hedef.al(it.k, "yil")}" }, 16f, Hz.SOFT).apply { setPadding(0, dp(8), 0, 0) })
        bas(c, "Günde ne kadar vaktin var?"); cipler(c, Hedef.SURE.map { "$it dakika" }, { it == t.sure }) { t.sure = it }
        bas(c, "Hangi vakitler uygun?"); cipler(c, Hedef.ZAMAN, { it in t.zaman }) { t.zaman = if (it in t.zaman) t.zaman - it else t.zaman + it }
        bas(c, "Şu an nasılsın?"); cipler(c, Hedef.TEMPO, { it == t.tempo }) { t.tempo = it }
        bas(c, "Bilmesi gereken bir şey (istersen)")
        notEt = EditText(this).apply { background = KartPage.round(context, 14, 0x550C1A22, Hz.KENAR); hint = Dil.c("ör. vardiyalı çalışıyorum, iki küçük çocuğum var"); setHintTextColor(Hz.SOFT); setTextColor(Hz.INK); textSize = 16f * Look.scale; setPadding(dp(14), dp(12), dp(14), dp(12)); minLines = 2; gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; setText(t.not) }; c.addView(notEt, LinearLayout.LayoutParams(-1, -2))
        c.addView(hz("Hedeflerin, okuma ve zikir durumun komuta yazılır. \"Nefsim\", namaz kayıtların ve hâllerin yazılmaz.", 13.5f, Hz.SOFT).apply { setPadding(0, dp(12), 0, 0) })
        if (d.isEmpty()) return
        fun git(sor: Boolean) = YapayZeka.with(this, sor) { p -> ileri(); donusYolu(this); YapayZeka.open(this, p, Hedef.komut(t)) }
        tus(alt, "Yapay zekâya hazırlat") { git(false) }
        baglar(alt, "Uygulama seç" to { git(true) }, "Komutu gör" to { notEt?.let { t.not = it.text.toString() }; Pencere(this).setTitle("Gönderilecek komut").setMessage(Hedef.komut(t)).setNegativeButton("Kapat", null).setPositiveButton("Kopyala") { _, _ -> YapayZeka.copy(this, Hedef.komut(t)); ileri() }.show(); Unit })
    }
    private fun ileri() { notEt?.let { t.not = it.text.toString() }; t.step = 1; t.at = System.currentTimeMillis(); t.cevap = ""; Hedef.taslakYaz(t); ciz() }

    // ---- 2: cevabı getir
    private fun bekle(c: LinearLayout, alt: LinearLayout) {
        c.addView(hz("Cevabı getir", 30f, Hz.INK, true).apply { setPadding(0, 0, 0, dp(10)) })
        for ((n, s, x) in listOf(Triple("1", "Yapıştır", "Komut kopyalandı. Yapay zekâda yazı alanına basılı tut, yapıştır ve gönder. Yazı zaten oradaysa yalnız gönder."), Triple("2", "Cevabı kopyala", "Cevabın altındaki kopyala simgesine dokun."), Triple("3", "Buraya dön", "Bildirimden, son uygulamalardan ya da Ahiret Yolum'dan. Plan kendiliğinden gelir.")))
            c.addView(LinearLayout(this).apply { setPadding(0, dp(12), 0, dp(12)); addView(hz(n, 24f, Hz.ALTIN, true), LinearLayout.LayoutParams(dp(38), -2)); addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(hz(s, 20f, Hz.INK, true)); addView(hz(x, 15f, Hz.SOFT).apply { setPadding(0, dp(3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)) })
        tus(alt, "Kopyaladığım cevabı yapıştır") { val s = YapayZeka.clip(this)
            when { Hedef.cevapMi(s) -> al(s); s.isBlank() -> toast("Kopyalanmış bir şey yok"); Hedef.komutMu(s) -> toast("Panoda hâlâ komut var: önce yapay zekânın cevabını kopyala"); else -> toast("Bu metin bir plan değil. Cevabın tamamını kopyaladığından emin ol") } }
        baglar(alt, "Yapay zekâyı aç" to { YapayZeka.with(this) { p -> donusYolu(this); YapayZeka.open(this, p, Hedef.komut(t)) } }, "Komutu yeniden kopyala" to { YapayZeka.copy(this, Hedef.komut(t)); toast("Komut kopyalandı") })
    }

    // ---- 3: önizleme; dokunulan satır plana girmez
    private fun onizle(c: LinearLayout, alt: LinearLayout) {
        val p = Hedef.plan(t.cevap)
        c.addView(hz("Böyle olsun mu?", 30f, Hz.INK, true)); c.addView(hz("İstemediğine dokun.", 15f, Hz.SOFT))
        fun satir(k: String, ust: String, s: String) = c.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(9), 0, dp(9)); minimumHeight = dp(46); val tv = hz(s, 18f, Hz.INK, true)
            fun boya() { alpha = if (k in cikan) .4f else 1f; tv.paintFlags = if (k in cikan) tv.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG else tv.paintFlags and android.graphics.Paint.STRIKE_THRU_TEXT_FLAG.inv(); contentDescription = Dil.c("$ust: $s" + if (k in cikan) ", çıkarıldı" else "") }
            addView(hz(ust, 13.5f, Hz.SOFT)); addView(tv); boya(); setOnClickListener { buzz(); if (!cikan.add(k)) cikan.remove(k); boya() } })
        bas(c, "Bu ay ve bu hafta")
        for ((k, v) in p.adim) { val ad = Hedef.DALLAR.first { it.k == k }.ad; satir("ay:$k", "$ad · bu ay", v.first); if (v.second.isNotEmpty()) satir("hafta:$k", "$ad · bu hafta", v.second) }
        if (p.kur.isNotEmpty()) { bas(c, "Her gün"); for (x in p.kur) satir("kur:$x", if (Hedef.azaltir(x)) "Şimdikinden az" else if (Hedef.takipte(x)) "Zaten takipte" else "Takibe eklenir", Hedef.anlat(x)) }
        if (p.vakit >= 0 || p.bugun.isNotEmpty()) bas(c, "Hatırlatma ve ilk adım")
        if (p.vakit >= 0) satir("vakit", "Günde bir hatırlatma", "${Hedef.VAKIT[p.vakit]} namazından sonra"); if (p.bugun.isNotEmpty()) satir("bugun", "Bugünün niyeti", p.bugun)
        fun ok(k: String) = k !in cikan
        tus(alt, "Planı kur") {
            val kur = p.kur.filter { ok("kur:$it") }
            val yap = {
                for ((k, v) in p.adim) { if (ok("ay:$k")) Hedef.koy(k, "ay", v.first); if (v.second.isNotEmpty() && ok("hafta:$k")) Hedef.koy(k, "hafta", v.second) }
                kur.forEach { Hedef.kur(it) }; if (p.vakit >= 0 && ok("vakit")) Hedef.vakit = p.vakit; if (p.bugun.isNotEmpty() && ok("bugun")) Yol.edit { it.put("niyet", p.bugun) }
                Hedef.taslakYaz(null); toast("Planın kuruldu. Hayırlı olsun"); kapat(); if (!Avlu.acik) Unit else startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
            if (kur.any { Hedef.azaltir(it) }) withParent("Plan hafiflesin mi?") { yap() } else yap()
        }
        baglar(alt, "Başka bir cevap getir" to { t.step = 1; t.cevap = ""; Hedef.taslakYaz(t); (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("", "")); ciz() })
    }
}
