package com.humam.sade

import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Güncelleme notu ve kısa anket. Cevaplar telefonda durur; kişi gönderirse kendi mesaj ya da e-posta uygulamasından gider. */
class YeniActivity : PageActivity() {
    companion object {
        /** Anket kendiliğinden açılmaz: her akşam ana ekranda tek satır, gönderene ya da "bir daha sorma" diyene kadar */
        fun aksam(saat: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)): Boolean = saat >= 18 && Db.flag("setupDone") && Db.flag("tourSeen") &&
            !Db.flag("anketGitti") && !Db.flag("anketKapat") && Db.flagStr("anketSonra") != Db.today() && !Policy.isSleep(Policy.current().mode)

        /** Bu sürümde gelenler; öncekiler kapalı durur */
        val SON = listOf(
            "Kendi ana ekranını kullanana" to "Altta menü var: Ahiret, Kur'an, Görevler, Pano. Uygulama kaldığın bölümle açılır, sade ekran en sağda durur.",
            "Bahçenle paylaş" to "Ayet, hadis ya da sözü kendi bahçenin üstünde resim olarak gönder. Bahçeni tek başına da paylaşabilirsin.",
            "Ana ekranın başkaysa" to "Uygulama artık saat, namaz vakti, Muhasebe ve bekleyen bildirimlerin olduğu kendi ana sayfasıyla açılır.",
            "Kutular ve kısayollar" to "Ayarlar › Ana ekranına ekle: simge ya da widget. Uygulama simgesine basılı tutunca da bölümler çıkar.",
            "Yanlışlıkla görev bitmez" to "İş yalnız soldaki daireye dokununca biter; daire üç saniyede dolar, o arada yeniden dokunursan vazgeçilir. Yazıya dokunmak menüyü açar.",
            "Görevler sadeleşti" to "Bütün satırlar aynı biçimde. Sekmeler tek satırda yana kayar, Bekleyenler kapalı durur.",
            "Gün, hikâye gibi" to "Akşam raporunun ilk sayfası aynı. Sola kaydır: o günün sayılarından birkaç söz, sonra Ahiret Yolum ve günü tamamlama.",
            "Koruma ve ana ekran ayrı" to "İkisini birden, yalnız birini kullanabilir ya da ikisini de kapatıp yalnız Ahiret Yolum, Kur'an, pano ve görevleri kullanabilirsin. Ayarlar › Koruma ve ana ekran. Eksik olan haftada bir önerilir; kapatabilirsin.",
            "Mola ver" to "Zorlanırsan silme: Ayarlar'ın üst kısmından 1 ya da 7 gün mola ver. Planın durur, sonra kendiliğinden döner.",
            "Bekleme ekranı tek sayfa" to "Sözler artık aynı sayfada; söze dokun, başka bir tane gelsin. Nasıl çalıştığını deneyerek görmek için: Ayarlar › Yardım › Bekleme ekranını dene.",
            "Ramazan planı" to "Ramazan başlarken yatış ve sahur saatlerin sorulur, bayramda eski planına dönersin.",
            "Haftamı paylaş ve widget" to "Muhasebe'nin sonunda haftanın tek sayılık resmi. Kendi ana ekranını kullanana süre ve namaz vakti kutusu.",
            "Ekran okuyucu" to "TalkBack kullananlar için düğmelerin adı ve seçili olanlar okunur.")

        private val E14 = listOf(
            "Uygulamalar nerede?" to "Ana ekranda yukarı çek: uygulamalar, klasörler ve kişi arama. Aşağı çek: bildirimler. Yeni kuranlar bunu ana ekranda yaparak öğrenir; sen de Ayarlar › Yardım › Ana ekranı öğren'den deneyebilirsin.",
            "Gelişim haritası" to "Muhasebe'nin başında: odak, uyku, okuma gibi köşeler yaptıkça uzar. Kesikli çizgi önceki hâlin; yalnız kendinle kıyaslanırsın.",
            "Muhasebe dört sekme" to "Özet, Telefon, Uygulamalar, Kendim. “Böyle giderse” bir yılda ne kadar vaktin gideceğini gösterir.",
            "Akşam raporu kısaldı" to "Bir sayı, birkaç cümle. Ayrıntı isteyene “Muhasebeye bak”.",
            "Görevler sekmeli" to "Özet'te her şey, sekmelerde tek tek gruplar. Eski kart görünümü sayfanın altındaki “Görünüm” satırında.",
            "Görevin durumu" to "Aradın, haber bekliyorsun: işe basılı tut, “Durum yaz” de. Günü gelince iş geri gelir.",
            "Yapılanlar" to "Biten işler gün sonunda ayrı sayfaya geçer, silinmez.",
            "Arayacakların" to "Kişiye saat ver; vakti gelince “Ara” düğmesiyle hatırlatır.",
            "Görev kilidi artık senin seçimin" to "Bugün'e iş eklemek uygulama kapatmaz. İstersen tek bir işe “Bu bitmeden açılmasın” dersin.",
            "Kurulum baştan açılmaz" to "Telefon yeniden başlayınca ya da güç tasarrufundan sonra yalnız kapanan izin sorulur.",
            "Yazılar okunaklı, anlatımlar yeni" to "Silik açıklamalar belirginleşti. Bildirimler, PIN ve yedekleme sayfalarına da “?” geldi.")

        val NOTLAR = E14 + listOf(
            "Kalbine göre sayfalar sadeleşti" to "Her ekranda tek şey var, dokununca sıradaki. İyi hâller de eklendi: huzurlu, sevinçli, umutlu.",
            "Bildirimler toplanıyor" to "Alışveriş, sosyal medya, video, oyun, haber ve e-posta namazlardan sonra tek satırda gelir; mesaj ve banka hemen. Açmak için: Ayarlar › Bildirimler.",
            "Ay hicrî güne göre" to "Ahiret Yolum'da ay akşamla belirir: ay başında hilal, ortasında dolunay, son iki gecesinde görünmez. Bahçe de sadeleşti.",
            "Vakit kilit ekranında" to "Sıradaki vakit ve kalan süre bildirimlerde sessizce durabilir. Açmak için: Ayarlar › Namaz.",
            "Yedekler tek seride" to "Haftada bir alınan yedekte kitapların ve seslerin de var; adı \"-tam\" ile biter. Geri yüklerken listeden tarihine göre seçersin.",
            "Hadisi ve ifadeyi değiştir" to "Bildiğin Arapça ifadeye \"Biliyorum\" de, bir daha gelmez. Hadisi de değiştirebilirsin. Gece okuduğun hadis artık sabah yeniden sorulmaz.",
            "Güneş saate göre yürüyor" to "Ahiret Yolum'da güneş vaktinde doğar, akşam batar, gece ay çıkar. Dere, köşk, çiçekler ve kuşlar ayrı ayrı kapatılabilir: ⚙ › Bahçe ayarları.",
            "Bahçen yenilendi" to "Yaptıkça büyür. Ara uzarsa yavaşça geri çekilir, dönünce toparlanır. Eski günlerin de sayıldı.",
            "Plan dört soruda kurulur" to "Molan ve serbest saatlerin kendiliğinden yazılır; istersen değiştirirsin. Uyku kuralları alışarak başlayabilir. Gerisi Planım › İnce ayar.",
            "Reels artık süreyle sınırlanır" to "Sosyal medya süren 1 saatse yarısı, 30 dakika. Kaç video ettiği yanında yazar. Ayarlar › Kurallar › Bekleme ekranı.",
            "Gün sonu sade" to "Bir sayı, birkaç cümle, yarın için tek öneri. Ahiret Yolum'da ise o gün bahçende açan çiçekler.",
            "Düzgün çalışmıyor mu?" to "Ayarların en üstünde: eksik izinleri bulur, telefonunun kendi ayarlarını sorar, hata raporu gönderir.",
            "İngilizce" to "Ayarlar › Görünüm › Dil.",
            "Ana ekran senin düzeninde" to "Boş yere basılı tut: sürükleyerek yerleştir, çıkar, ekle. Kitap, Kur'an, pano ve kartlar simge ya da canlı kart olarak durur. Sıradaki görev ve hicri tarih de burada.",
            "Saatleri akıllı plan belirler" to "Elle kurulan takvim ve uyku saatleri kalktı. Birkaç soruyla planını kur; plan yoksa sosyal medya, video ve oyun hep beklemeyle açılır.",
            "Mola" to "1 ya da 7 gün: haklar iki katına çıkar. \"Silesim geliyor\" dersen 7 gün tamamen kapanır.",
            "Uyku saati" to "Tarayıcı ve iş uygulamaların kısa süre açılır. Süreyi artırmak ve kural kaldırmak artık yarın başlar.",
            "İşin sosyal medyaysa" to "\"Ben Medyacıyım\" seçeneği modların yanında: seçtiğin uygulamalar iş için açılır, Reels süresi ayrı sayılır.",
            "Ahiret Yolum yenilendi" to "Vakte göre değişen bir bahçe, girişte bir ayet ve \"Ne hâldeyim?\" kartı. Otur, dua et, dinle, düşün, yaz; yaptıkça bahçende çiçek açar. Yıl hedeflerin aya, haftaya, güne iner. Eski sayfa ⚙ menüsünde.",
            "Kitap okuma (PDF ve EPUB)" to "Tam ekranda sayfalar parmağınla kayar ya da kıvrılır. Ortaya dokun: kitapta ara, ayraç koy, kaydırıcıyla sayfaya git, geldiğin yere dön.",
            "Tema yalnız renk değiştirir" to "Dizilişin ve simgelerin yerinde kalır. Yeni Bahçe teması var; simgeler gizliyken baş harf kutusu siyah ya da beyaz olabilir.",
            "Pano" to "Çizgili, kareli ya da kılavuz çizgili zemin; satıra dokun, defter gibi klavyeyle yaz (kalın, başlık, renk, madde). Seçtiğini büyüt, rengini ve kalınlığını değiştir. ⋯ menüsü sadeleşti; panoların sırası da orada. Ezber bandıyla yazının üstünü kapat, dokununca aç. Kalemle yazarken avucun iz bırakmaz.",
            "Yedekleme" to "Eski kurulumların yedeği silinmez, telefondaki yedekler listelenir. İstersen özel yazıların yedekte parolayla kilitlenir.",
            "Veli sayfası" to "PIN'le girilir: uygulamayı kapat, süre koy, uyku saatini ve günleri değiştir, tek seferde kaydet. Bir uygulama için verilen PIN artık başka ayarları açmaz.",
            "Yeni bekleme ekranı" to "Üç adım: dur, niyet et, süre seç.",
            "Kartlar" to "Eşleştirme ve şıklı oyun, yeni hazır desteler, bilemediklerini tur sonunda çalışma.",
            "Kitap, pano, dua" to "Tam ekran okuma, kaldığın yerden devam, yeni silgi, dua defterinde yazma yardımı.",
            "Mazeretli gün" to "Hastalık, yolculuk gibi günler eksik sayılmaz.")

        class Soru(val k: String, val soru: String, val sik: List<String>)
        val SORULAR = listOf(
            Soru("kural", "Kurallar düzgün çalışıyor mu?", listOf("Evet", "Bazen atlıyor", "Sık sık kapanıyor")),
            Soru("hiz", "Telefonda yavaşlama, ısınma ya da pil sorunu oldu mu?", listOf("Olmadı", "Biraz", "Belirgin")),
            Soru("sert", "Kısıtlar nasıl geliyor?", listOf("Hafif", "Yerinde", "Ağır")),
            Soru("kolay", "Aradığını bulabiliyor musun?", listOf("Kolayca", "Bazen zor", "Çoğu zaman zor")),
            Soru("fayda", "En çok ne işine yarıyor?", listOf("Bekleme ve plan", "Ahiret Yolum", "Kartlar", "Kitap ve pano", "Muhasebe", "Hiçbiri")))

        fun cevap(k: String): Int = Db.flagInt("anket_$k") - 1
        /** Gönderilecek metin; hiç cevap yoksa null */
        fun metin(serbest: String, bilgi: String): String? {
            val l = SORULAR.mapNotNull { s -> s.sik.getOrNull(cevap(s.k))?.let { "${s.soru}\n→ $it" } }
            if (l.isEmpty() && serbest.isBlank()) return null
            return "Sadece Telefon · kısa anket\n\n" + l.joinToString("\n\n") + (if (serbest.isBlank()) "" else "\n\nBir şeyi değiştirsem:\n→ ${serbest.trim()}") + "\n\n$bilgi"
        }
    }

    private lateinit var serbest: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title("Yenilikler")
        fun yaz(k: LinearLayout, l: List<Pair<String, String>>) = l.forEach { (b, m) ->
            k.addView(label(b, 17f).apply { setPadding(0, dp(14), 0, dp(2)) })
            k.addView(label(m, 14f, Look.gray).apply { setLineSpacing(0f, 1.2f) })
        }
        yaz(col, SON)
        val eski = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }
        lateinit var ac: TextView
        ac = action("Önceki yenilikler  ›", 15f, Look.accent) { if (eski.childCount == 0) yaz(eski, NOTLAR); eski.visibility = android.view.View.VISIBLE; ac.visibility = android.view.View.GONE }
        col.addView(eski)
        action("Nasıl kullanılır? Hareketli anlatım  ›", 15f, Look.accent) { AnlatimActivity.open(this, null) }

        section("Kısa anket")
        col.addView(label("Dokunarak cevapla; istediğini boş bırak. Bir soruya cevap da yeter.", 14f, Look.gray))
        SORULAR.forEach { soruCiz(it) }
        col.addView(label("Bir şeyi değiştirsen ne olurdu?", 16f).apply { setPadding(0, dp(20), 0, dp(6)) })
        serbest = styleField(EditText(this)).apply {
            hint = Dil.t("Kısaca yaz"); setText(Db.flagStr("anketNot")); textSize = 16f * Look.scale
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; minLines = 2
        }
        col.addView(serbest)
        space(18)
        gonderTusu("WhatsApp ile gönder", true) { yolla(false) }
        gonderTusu("E-posta ile gönder", false) { yolla(true) }
        col.addView(label("Mesaj uygulaman hazır metinle açılır; göndermeden görür ve değiştirirsin. Yanına yalnız sürüm ve telefon modeli eklenir, kullanım verin gitmez.", 13f, Look.gray).apply { setLineSpacing(0f, 1.2f); setPadding(0, dp(10), 0, 0) })
    }

    override fun onPause() { super.onPause(); if (::serbest.isInitialized) Db.setFlagStr("anketNot", serbest.text.toString()) }

    private fun yolla(eposta: Boolean) {
        val m = metin(serbest.text.toString(), Feedback.kisaBilgi(this)) ?: run { toast("Önce bir soruya cevap ver"); return }
        if (Feedback.gonder(this, m, eposta)) Db.setFlag("anketGitti", true)
    }

    private fun gonderTusu(t: String, dolu: Boolean, f: () -> Unit) = col.addView(label(t, 16f, if (dolu) Look.bg else Look.fg).apply {
        gravity = android.view.Gravity.CENTER; setPadding(dp(16), dp(14), dp(16), dp(14))
        background = if (dolu) android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(if (Look.colored) Look.accent else Look.fg) } else cardBg(16)
        setOnClickListener { buzz(); f() }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

    /** Şıklar alt alta: uzun yazı da büyük yazı da sığar */
    private fun soruCiz(s: Soru) {
        col.addView(label(s.soru, 16f).apply { setPadding(0, dp(20), 0, dp(4)) })
        val l = ArrayList<TextView>()
        fun yaz() = l.forEachIndexed { i, tv -> val on = cevap(s.k) == i
            tv.text = (if (on) "●  " else "○  ") + s.sik[i]; tv.setTextColor(if (on) Look.accent else Look.fg); tv.contentDescription = Dil.c(s.sik[i] + if (on) ", seçili" else "") }
        s.sik.forEachIndexed { i, _ ->
            val tv = label("", 15.5f).apply { setPadding(dp(4), dp(9), 0, dp(9)); setOnClickListener { buzz(); Db.setFlagInt("anket_${s.k}", if (cevap(s.k) == i) 0 else i + 1); yaz() } }
            l += tv; col.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        yaz()
    }
}
