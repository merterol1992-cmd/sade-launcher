package com.humam.sade

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Kısa tanıtım: uygulamanın neler yaptığı, sayfa sayfa. İstenirse geçilir; Ayarlar'dan yeniden açılır. */
class TourActivity : BaseActivity() {

    private class Slide(val kicker: String, val title: String, val lines: List<Pair<String, String>>, val action: String? = null, val act: ((TourActivity) -> Unit)? = null)

    private val slides = listOf(
        Slide("Hoş geldin", "Telefon seninle çalışsın.", listOf(
            "Sade" to "Ana ekranda sadece saat, namaz vakti ve sık kullandıkların.",
            "Bilinçli" to "Dikkat dağıtan uygulamalar açılmadan önce kısa bir duraklama.",
            "Sana göre" to "Kullanımına bakıp her hafta biraz daha iyiye giden bir plan.")),
        Slide("Ana ekran", "Kaydır, dokun, basılı tut.", listOf(
            "Sağa / sola" to "Sayfalar arasında geç: Ahiret Yolum, Görevler, Bugün, Pano.",
            "Alttaki noktalar" to "Uygulama listesi. Yanındaki + gizli sayfayı ekler.",
            "Yukarı kaydır" to "Uygulama listesi · aşağı kaydır: bildirimler · çift dokun: kilitle (Ayarlar'dan değişir).",
            "Uygulamaya uzun bas" to "Günlük hak, bildirim ayarı ve \"Durumu\": neden açık ya da kapalı olduğu.")),
        Slide("Bekleme ekranı", "Açmadan önce bir nefes.", listOf(
            "Nefes ve niyet" to "Sosyal medya ya da video açarken birkaç saniye bekler, niyetini sorar.",
            "İş / ders" to "\"Dernek işi\" ya da \"Ders\" seçersen o süre günlük hakkından düşmez.",
            "Hak dolunca" to "Kilitlenmez: biraz daha bekleyip kısa ek süre alabilirsin; haftalık kontrolde görünür.",
            "Vazgeçmek" to "En değerli davranış. Uygulama her vazgeçişi sayar.")),
        Slide("Akıllı planlama", "Önce anlar, sonra planlar.", listOf(
            "Sorular" to "Okul/iş saatlerin, uykun, ne zaman sosyal medya istediğin.",
            "Analiz" to "Son 60 güne kadar hangi uygulama, hangi saatte, ne kadar.",
            "Plan" to "Sana özel modlar ve haftalık takvim; her hafta tutarsa bir adım ilerler, zorlanırsan geri çekilir.",
            "Dönem" to "Ramazan, tatil, sınav için geçici saatler."),
            "Planımı kur", { it.startActivity(Intent(it, SmartActivity::class.java)) }),
        Slide("Namaz ve Ahiret Yolum", "Günün ekseni namaz.", listOf(
            "Vakit" to "Ezan bildirimi, vakte 10 dk kala uyarı, \"Kıldın mı?\", kaza sayacı, cuma ve seferîlik.",
            "Namaz modu" to "Vakit girince telefon sadeleşir.",
            "Ahiret Yolum" to "Hasan el-Bennâ'nın 10 tavsiyesi, sabah niyeti, akşam muhasebesi, ezber, hal hatır.",
            "Fikir yakala" to "Aklına gelen fikir kaybolmasın; Ahiret Yolum'da toplanır."),
            "Ahiret Yolum'u aç", { Tips.enablePage(MainActivity.P_YOL); it.toast("Ahiret Yolum açıldı") }),
        Slide("Bugün, Görevler, Pano", "Gerisi düzenli.", listOf(
            "Bugün" to "Bekletilen bildirimler, kullanım özeti, haftalık rapor.",
            "Görevler" to "Saatli hatırlatma, istersen alarm; görev kilidi açılabilir.",
            "Pano" to "Çiz, karala, resim ve not koy. Düzenlemek için iki kez dokun.",
            "Kur'an ve Okuma" to "Ahiret Yolum'un solunda: mushafın ve PDF kitapların. Canın sıkılınca Reels yerine buraya.",
            "Geri bildirim" to "Ayarlar › Geri bildirim: hata ve önerini doğrudan gönder.")),
    )

    private var idx = 0
    private lateinit var body: LinearLayout
    private lateinit var dots: DotsView
    private lateinit var nextBtn: TextView
    private lateinit var skipBtn: TextView
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val M = ViewGroup.LayoutParams.MATCH_PARENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Db.setFlag("tourSeen", true)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(26), dp(20), dp(26), dp(18)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dots = DotsView(this)
        top.addView(dots, LinearLayout.LayoutParams(0, dp(24), 1f).apply { })
        skipBtn = label("Geç", 15f, Look.gray).apply { setPadding(dp(12), dp(6), 0, dp(6)); setOnClickListener { finish() } }
        top.addView(skipBtn)
        root.addView(top)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(28), 0, dp(20)) }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(M, 0, 1f))
        nextBtn = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 17f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Look.accent) }
            setOnClickListener { buzz(); if (idx < slides.size - 1) { idx++; render() } else finish() }
        }
        root.addView(nextBtn, LinearLayout.LayoutParams(M, dp(56)))
        setContentView(root)
        render()
    }

    override fun onBack() { if (idx > 0) { idx--; render() } else finish() }

    private fun render() {
        val s = slides[idx]
        body.removeAllViews(); body.alpha = 0f
        dots.set(slides.size, idx)
        body.addView(label(s.kicker.uppercase(java.util.Locale("tr")), 12f, Look.accent).apply { letterSpacing = 0.14f })
        body.addView(label(s.title, 32f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, dp(8), 0, dp(14)) })
        for ((h, t) in s.lines) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, 0) }
            r.addView(label(h, 17f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
            r.addView(label(t, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(3), 0, 0) })
            body.addView(r)
        }
        if (s.action != null) {
            body.addView(label(s.action + "  ›", 17f, Look.accent).apply {
                setPadding(0, dp(24), 0, dp(8))
                setOnClickListener { buzz(); s.act?.invoke(this@TourActivity) }
            })
        }
        nextBtn.text = if (idx < slides.size - 1) "İleri" else "Başlayalım"
        skipBtn.visibility = if (idx < slides.size - 1) View.VISIBLE else View.INVISIBLE
        body.animate().alpha(1f).setDuration(200).start()
    }
}
