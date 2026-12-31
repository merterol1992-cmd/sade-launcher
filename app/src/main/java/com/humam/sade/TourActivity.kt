package com.humam.sade

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Uygulama turu: her özellik bir sayfa. Üstte başlık ve vaat, ortada ekranın küçük bir canlandırması,
 * altta "ne işe yarar" maddeleri ve gerçek yere götüren düğme. İlk sayfa içindekiler menüsüdür.
 */
class TourActivity : BaseActivity() {

    /** Ekran canlandırmasının parçaları */
    private sealed class M {
        class Title(val t: String) : M()
        class Small(val t: String) : M()
        class Chips(val items: List<String>, val sel: Set<Int> = emptySet()) : M()
        class Row(val l: String, val r: String, val accent: Boolean = false) : M()
        class Card(val head: String, val body: String) : M()
        class Bar(val label: String, val frac: Float) : M()
        class Ring(val center: String, val under: String) : M()
        class Btn(val t: String) : M()
        class Search(val q: String) : M()
    }

    private class Sec(
        val icon: String, val name: String, val title: String, val promise: String,
        val mock: List<M>, val points: List<Pair<String, String>>,
        val action: String? = null, val act: ((TourActivity) -> Unit)? = null)

    /** İlk kurulumdaki kısa tanıtım: izinlerden önce 4 ekran (ana ekran, bekleme, kısa video, gizlilik) */
    private val short by lazy { intent.getBooleanExtra(SHORT, false) }
    private val fresh by lazy { intent.getBooleanExtra(NEW, false) }
    private val secs by lazy { when { fresh -> allSecs.filter { it.name in NEW_SECS }; short -> listOf(0, 3, 5, allSecs.size - 1).map { allSecs[it] }; else -> allSecs } }

    private val allSecs = listOf(
        Sec("◐", "Ana ekran", "Telefonun yeniden sade.", "Açtığında seni karşılayan şey bir vitrin değil; saat, namaz vakti ve gerçekten kullandıkların.",
            listOf(M.Small("17:06 · Akşama 36 dk"), M.Title("Telefon"), M.Title("Mesajlar"), M.Title("Kur'an"), M.Card("Söz", "Ameller ancak niyetlere göredir.")),
            listOf("Sayfalar" to "Sağa sola kaydır: Ahiret Yolum, Görevler, Bugün, Pano, Kur'an ve Okuma.",
                "Hareketler" to "Yukarı çek: bütün uygulamalar, klasörler ve kişi arama. Aşağı çek: bildirimler. Çift dokun: kilit. Hepsi Ayarlar'dan değişir.",
                "Uzun bas" to "Bir uygulamaya basılı tut: günlük hakkı, bildirimi ve neden açık ya da kapalı olduğu.")),
        Sec("⌕", "Arama", "Yaz, ulaş.", "Tek kutudan uygulama, kişi ve Google. Rehber telefonda kalır; uygulamanın internet izni yok.",
            listOf(M.Search("ahm"), M.Small("UYGULAMALAR"), M.Row("Ahiret Yolum", ""), M.Small("KİŞİLER"), M.Row("Ahmet Yılmaz", "Ara · Mesaj · WhatsApp", true), M.Row("Google'da ara: “ahm”", "", true)),
            listOf("Kişiler" to "Adın ya da numaranın birkaç harfi yeter: ara, mesaj at, WhatsApp'tan yaz.",
                "Akıllı açma" to "Tek uygulama kalınca kendiliğinden açılır; bir kişi de eşleşiyorsa seni bekler.",
                "Türkçe" to "“sukru” yazsan da Şükrü'yü bulur.")),
        Sec("◑", "Modlar", "Her saatin bir kıvamı var.", "Odak, iş/ders, serbest, uyku, namaz. Telefon saatine göre kendiliğinden değişir.",
            listOf(M.Chips(listOf("Odak", "İş/Ders", "Serbest", "Uyku"), setOf(0)), M.Row("08:00 – 12:30", "Odak"), M.Row("12:30 – 13:30", "Serbest"), M.Row("Ezan vakti", "Namaz", true), M.Row("23:00 – 06:00", "Uyku")),
            listOf("Odak" to "Dikkat dağıtanlar kapalı; iş ve iletişim açık.",
                "Namaz modu" to "Vakit girince telefon sadeleşir, sonra kendiliğinden döner.",
                "Gevşetmek zor" to "Kuralı gevşetmek tempona göre 30–60 saniye bekletir; sıkılaştırmak anında.",
                "Serbest bütçesi" to "Elle Serbest moda geçiş günde 30–90 dakika; bitince yalnız acil açılır."),
            "Modları aç", { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "limits")) }),
        Sec("○", "Bekleme ekranı", "Açmadan önce bir nefes.", "Sosyal medya ya da video açmadan önce birkaç saniye. Çoğu zaman o birkaç saniye yeter.",
            listOf(M.Ring("nefes al", "Sübhânallah · 12"), M.Chips(listOf("Kart tekrarı", "Kitaba devam")), M.Btn("Vazgeç"), M.Small("Devam etmek istiyor musun?")),
            listOf("Üç adım" to "Önce dur, sonra niyetini söyle, sonra süreyi seç. Her adım ayrı sayfadadır.",
                "Niyet" to "Ne için açtığını sorar; “iş / ders” dersen günlük hakkından düşmez.",
                "Zikir" to "Halkaya dokundukça zikir sayılır. Beklemek ibadete döner.",
                "Yan sayfa" to "Sola kaydır: nasihat, kendi “neden”in ve kaldığın oturum.",
                "Kendini ayarlar" to "Bir uygulamada sık vazgeçiyorsan bekleme uzamaz; hiç vazgeçmiyorsan bunu söyler, başka önlem önerir.",
                "Vazgeçmek" to "En değerli düğme. Her vazgeçiş sayılır ve rapora girer."),
            "Bekleme ekranı ayarları", { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "gate")) }),
        Sec("◆", "Kilit ekranı", "Hak doldu. Kazanabilirsin.", "Sınır bitince kapı kapanır ama duvar olmaz: zikirle ya da Kur'an'la süre kazanırsın.",
            listOf(M.Title("Bugünlük bu kadar"), M.Small("Bugün 4. deneme"), M.Card("Nasihat", "Vakit kılıç gibidir; sen onu kesmezsen o seni keser."), M.Btn("33 zikir · 15 dk"), M.Row("1 sayfa Kur'an", "15 dk", true), M.Row("Acil", "5 dk")),
            listOf("Kazanmak" to "33 zikir ya da 1 sayfa Kur'an: 15 dakika. Günde en çok 3 kez.",
                "Acil" to "Gerçekten gerekiyorsa 5 dakika; 30 saniye bekletir, günde 2 kez.",
                "Uyku ve namaz" to "Bu saatlerde yalnızca acil açılır.")),
        Sec("▶", "Kısa video kontrolü", "Sonsuz kaydırmaya bir son.", "Reels, Shorts, TikTok ve X videolarını tek tek sayar; sınırı geçince haber verir.",
            listOf(M.Small("Bugün"), M.Bar("Instagram Reels · 34", 0.7f), M.Bar("YouTube Shorts · 12", 0.25f), M.Bar("TikTok · 0", 0f), M.Card("Uyarı", "30 video izledin. Burada bırakalım mı?")),
            listOf("Sayar" to "Her kaydırılan video sayılır; uygulamanın geri kalanına dokunmaz.",
                "Odakta çıkarır" to "Odak ya da iş saatinde kısa videoya girersen nazikçe dışarı alır.",
                "Kendini ayarlar" to "Haftalık kullanımına göre sınır kendiliğinden yükselir ya da iner.",
                "Neden" to "Türkiye'de kısa videoya haftada ortalama 8 sa 13 dk gidiyor (dünya 6 sa 39 dk); Reels'lerin yüzde 60'tan fazlası ilk 3 saniyede kaydırılıyor. (Digital 2026; Socialinsider 2026)")),
        Sec("✦", "Akıllı planlama", "Önce anlar, sonra planlar.", "Birkaç soru ve son haftaların kullanımı. Ortaya sana özel bir takvim çıkar ve her hafta biraz iyileşir.",
            listOf(M.Small("Uyandığında ilk ne yapıyorsun?"), M.Chips(listOf("Telefona bakarım", "Namaz", "Kahvaltı"), setOf(1)), M.Bar("En zor saatin · 22:00", 0.8f), M.Card("Planın", "Hafta içi 08–12 odak · 22:30 sonrası uyku")),
            listOf("Sorular" to "Okul/iş saatlerin, molaların, uykun, kendi seçtiğin serbest saatler. Gece çalışan ve vardiyalı düzen de var.",
                "Analiz" to "Hangi uygulama, hangi saatte, ne kadar. Telefonun içinde, dışarı çıkmaz.",
                "Haftalık uyum" to "Tutarsa bir adım ileri, zorlandıysan bir adım geri. Neyi neden gevşettiğini de gösterir.",
                "Bugün farklıysa" to "Yalnız bugün için saatleri kaydır; serbest süre artmaz, yarın normale döner.",
                "Dönemler" to "Sınav haftası, hastalık, Ramazan: birkaç günlük geçici plan."),
            "Planımı kur", { it.startActivity(Intent(it, SmartActivity::class.java)) }),
        Sec("☽", "Tempo ve gece", "Sakin anda verdiğin söz.", "Yumuşak, Dengeli ya da Kararlı. Dürtü anında kendini zor bırakan kapılar; gece ise en sağlam saat.",
            listOf(M.Chips(listOf("Yumuşak", "Dengeli", "Kararlı"), setOf(2)), M.Row("Serbest moda geçiş", "60 → 120 → 240 sn"), M.Row("Planı durdurmak", "24 saat sonra", true), M.Row("Uyku saatinde", "Serbest yok"), M.Card("Bekleyen istek", "Dün planı durdurmak istedin. Hâlâ istiyor musun?")),
            listOf("Kararlı" to "Gevşetince sebebini yazarsın, günde en çok 3 kez. Planı gevşetmek 24 saat sonra, yeniden onaylarsan.",
                "Gece" to "Uyku saatinde Serbest mod yok, mesajlaşma sabaha bekler. Arama ve rehber her zaman açık.",
                "Acil durum" to "Gerçekten gerekirse ayda 2 hak: planı değiştirmez, birkaç saat askıya alır.",
                "Ayar, yenilgi değil" to "Ağır gelirse haftalık kontrolde bir alt tempo önerilir."),
            "Tempomu seç", { it.startActivity(Intent(it, SmartActivity::class.java)) }),
        Sec("✉", "Akıllı bildirimler", "Doğru zamanda tek cümle.", "Ne zaman zorlandığını bilir ve o saatten önce hatırlatır. Hangi sözün sana işlediğini de öğrenir.",
            listOf(M.Card("Sabah", "Bugünün niyeti: Güne telefonsuz başlamak. Bismillah."), M.Card("21:45", "Genelde bu saatte kayıyorsun. Bu akşam erken bırakalım mı?"), M.Card("Serbest mod · 23 dk", "37 dk kaldı · “Vaktimi Allah'a ayırmak istiyorum.”"), M.Card("Uykuya 20 dk", "Telefonu başka odada şarja koy.")),
            listOf("Zor saatten önce" to "En çok kaydırdığın saatten 15 dakika önce haber verir.",
                "Serbest modda" to "Geçen ve kalan süre bildirim çubuğunda; 20 dakikada bir hatırlatma, sabah dünün özeti.",
                "Uykuya yaklaşırken" to "Telefonu bırakma hatırlatması; uyku başlarken bir cümle.",
                "Öğrenir" to "Hangi uyarıdan sonra gerçekten bıraktığını ölçer; işe yarayanı daha çok kullanır.",
                "Vakur" to "Samimi ama ağırbaşlı; bıktırmaz, susmayı da bilir."),
            "Bildirim ayarları", { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "bildirim")) }),
        Sec("☑", "Görevler ve Bugün", "Önce yapılacak olan.", "Görevlerin, hatırlatmaların ve günün listesi. İstersen önce görevi bitir, sonra sosyal medya.",
            listOf(M.Small("BUGÜN"), M.Row("Kur'an 2 sayfa", "kilit", true), M.Row("Sabah zikirleri", "✓"), M.Row("Dernek toplantısı · 18:00", "alarm"), M.Small("FİKİR KUTUSU · 3")),
            listOf("Kilitli görev" to "Ahiret Yolum'dan bir maddeyi seç: o bitmeden sosyal medya açılmaz.",
                "Hatırlatma" to "Saatli görev, istersen alarm.",
                "Fikir kutusu" to "Aklına geleni tek dokunuşla yakala; sonra ayıkla.")),
        Sec("☾", "Ahiret Yolum", "Günün ekseni namaz.", "Girişte bir ayet karşılar, sonra bahçen açılır. Yaptıkça büyür; ara verince dinlenir, dönünce toparlanır.",
            listOf(M.Title("Ne hâldeyim?"), M.Chips(listOf("Şükür dolu", "Yorgun", "Daralmış"), setOf(1)), M.Row("Yatsıyı kıldın mı?", "Kıldım", true), M.Chips(listOf("Düşün", "Yaz", "Dinle", "Hedefim")), M.Chips(listOf("Otur", "Dua", "Kur'an", "Diğer"))),
            listOf("Hâlin" to "Çarktan hâlini seç: ona uygun ayet, dua, zikir ve küçük bir iş gelir.",
                "Boş yere dokun" to "Yazılar çekilir, bahçe kalır; ayetler yavaş yavaş geçer.",
                "Hedefim" to "Yıllık hedefin aya, haftaya ve güne iner.",
                "Klasik sayfa" to "Listeli görünümü istersen ⚙ menüsünden geçersin; kayıtların ikisinde de aynıdır.",
                "Namaz" to "Farz, sünnet, tesbihat. Vakti geçen işaretlenmemiş namaz kazaya yazılır.",
                "Sırayla" to "Bir amel oturunca sıradakini önerir, zorlanırsan hafifletir; onayın olmadan hiçbir şey değişmez.",
                "Kur'an ve dua" to "Sayfa hedefi, seri, sabah-akşam zikirleri, içten dua, Cuma Kehf.",
                "On Tavsiye" to "Hasan el-Bennâ'nın tavsiyeleri; her hafta biri, akşam sorusuyla.",
                "Niyet ve muhasebe" to "Sabah tek niyet, akşam dört dokunuşluk hesap.",
                "Günün hadisi ve Arapçası" to "Her gün karışık bir hadis ve günlük hayatta söylenecek bir Arapça ifade: ne zaman söyleneceği ve kelime kelime anlamıyla.",
                "Listeler" to "Hadis, Arapça ve ana ekran sözlerine kendin ekle; yapay zekâya toplu hazırlat, içe ve dışa aktar."),
            "Ahiret Yolum'u aç", { it.openPage(MainActivity.P_YOL) }),
        Sec("◷", "Namaz vakti", "Ezanı duy, cemaate yetiş.", "Vakit girince haber verir, cemaati hatırlatır; kıldın mı diye ancak bir süre sonra sorar.",
            listOf(M.Card("Öğle ezanı · 13:01", "Cemaatle kılınan namaz yirmi yedi derece daha faziletlidir."), M.Row("Vakte 10 dk", "uyarı"), M.Row("Namaz modu", "açık", true)),
            listOf("Ezan" to "Bildirimde cemaat tavsiyesi; vakit girer girmez soru sormaz.",
                "Namaz modu" to "Vakit boyunca telefon sadeleşir.",
                "Cuma ve sefer" to "Cuma ve seferîlik hesaba katılır."),
            "Namaz ayarları", { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "prayer")) }),
        Sec("✧", "Kur'an ve Okuma", "Reels yerine bir sayfa.", "Mushaf, meal ve kendi PDF kitapların. Canın sıkıldığında elinin altında.",
            listOf(M.Title("Kaldığın yerden devam et"), M.Small("Bakara · sayfa 21"), M.Chips(listOf("Mushaf", "Meal", "Kitaplar"), setOf(0)), M.Bar("Hatim · %4", 0.04f)),
            listOf("Tek dokunuş" to "Açınca kaldığın sayfa; ara, sure, cüz, favori.",
                "Sayılır" to "Ayracı ilerletince ya da “Okudum” deyince sayfalar Ahiret Yolum'a ve seriye işlenir.",
                "Kitaplar" to "PDF ve EPUB kitaplarını ekle; nerede kaldığını hatırlar.",
                "Tam ekran" to "PDF'te sayfaları parmağınla sağa sola çevir. Ortaya dokununca arama, ayraç ve sayfa kaydırıcısı gelir.",
                "Kalemle not" to "PDF sayfasının üstüne parmakla yaz, altını çiz; notlar sayfada kalır.",
                "Hatim planı" to "Bitiş tarihini seç; günde kaç sayfa okuman gerektiğini hesaplar."),
            "Kur'an'ı aç", { it.openPage(MainActivity.P_KURAN) }),
        Sec("▦", "Kartlar", "Unutmadan öğren.", "Aralıklı tekrar: iyi bildiğin kart seyrek, bilemediğin yarın yine gelir. Günde birkaç dakika yeter.",
            listOf(M.Row("Bugün tekrar", "14 kart", true), M.Chips(listOf("Karışık çalış", "Bilemediklerim · 6"), setOf(0)), M.Small("HAZIR DESTELER"), M.Row("Günlük Arapça", "61"), M.Row("Siyer · Sahabe · İbretler", "27 · 21 · 20")),
            listOf("Hazır desteler" to "Günlük Arapça, Kur'an'dan Arapça, hadisler, siyer, sahabe, İslam tarihinden ibretler, peygamberler, Esmâ-ül Hüsnâ, tecvid, matematik, İngilizce. Eklemeden önce önizlersin.",
                "Karışık çalış" to "Seçtiğin desteler büyüklükleri oranında karışık gelir. Bugünlük bitse de istediğin kadar çalışırsın.",
                "Bilemediklerim" to "Bilemediğin kartlar ayrı toplanır, aynı turda art arda sorulmaz; oyunla çalışılır: eşleştir, doğrusunu seç, şıksız hatırla. Başka bir gün bilince listeden çıkar.",
                "Yapay zekâ ile" to "Konuyu yaz, uygulama hazır komutu verir; yüzlerce kartı tek seferde içe aktarırsın.",
                "Arşiv" to "Şimdilik ilgilenmediğin desteyi arşivle; tekrar günleri donar, geri alınca kaldığı yerden."),
            "Kartları aç", { it.openPage(MainActivity.P_KART) }),
        Sec("✎", "Pano", "Telefonda defter.", "Parmakla yaz, çiz, anlat. Öğretmenin tahtası, öğrencinin defteri.",
            listOf(M.Card("Yazma alanı", "Büyük yaz, panoya küçük yerleşsin. ‹ › yarım kutu kayar."), M.Chips(listOf("Kalem", "Şekil", "Boya", "Seç"), setOf(0)), M.Row("Pano boyu", "A4 · A3 · Sonsuz"), M.Btn("Resim olarak kaydet")),
            listOf("Yazma alanı" to "Alttaki büyüteçte rahatça yaz; yazdığın panoya küçülerek yerleşir. Telefonun küçük ekranında defter gibi yazmanın yolu bu.",
                "Araç çubuğu" to "≡ tutamaçtan basılı tutup sürükle; kenara yaklaşınca oraya oturur, ortada bırakırsan yüzer.",
                "Şekil ve boya" to "Ok, üçgen, yıldız, daire, kare. Boya kovası çizgilerle çevrili alanı bulup boyar. 30 renk.",
                "Seç" to "Çevresini çizerek seç: taşı, büyüt, rengini ve kalınlığını değiştir, kopyala, sil ya da Google Lens ile yazıya çevir.",
                "Ezber bandı" to "Yazının üstünü kapat, söyle, dokunup aç.",
                "Zemin" to "Çizgili, kareli ya da güzel yazı için kılavuz çizgili; yazdırınca da çıkar.",
                "Kaydet ve yazdır" to "A4, A3 ya da sınırsız pano; resim olarak kaydet ya da yazdır. İki parmakla yakınlaştır."),
            "Panoyu aç", { it.openPage(MainActivity.P_PANO) }),
        Sec("⚖", "Muhasebe", "Telefonun nereye gidiyor?", "Gün, hafta, ay. Kaç saat değil, hangi saatte, neye ve neden: kendini hesaba çekmenin aracı.",
            listOf(M.Chips(listOf("Gün", "Hafta", "Ay"), setOf(1)), M.Title("2 sa 40 dk"), M.Small("Önceki haftaya göre %18 az ↓"), M.Bar("Sosyal medya · %34", 0.34f), M.Card("Bir sorum var", "Bu hafta nasıl gidiyor?")),
            listOf("Kıyas" to "Bugünü önceki günlerin aynı saatiyle, haftayı geçen haftayla karşılaştırır. Veri azsa bunu söyler.",
                "Halka ve saatler" to "Zamanın hangi türe gittiği, en yoğun saat, gece kullanımı, en çok kullanılanlar.",
                "Konuşma" to "Arka arkaya esnetirsen ya da pazar akşamı sorar: iyi mi gidiyor, zorlanıyor musun? Sıkılırsan yapacak bir şey önerir.",
                "Gevşetme" to "Bir kural çok sıkıyorsa birlikte gevşetiriz: 10 saniye bekleme, onay, ertesi gün başlar.",
                "Kayıt" to "Her günün özeti telefonda saklanır; aylar sonra da kıyaslanır. İnternete gitmez."),
            "Muhasebeyi aç", { it.startActivity(Intent(it, MuhasebeActivity::class.java)) }),
        Sec("☰", "Düzenle", "Her sayfa senin düzeninde.", "Bugün, Görevler, Kartlar ve Muhasebe'de sağ üstte Düzenle; Ahiret Yolum'da ⋯ menüsünde.",
            listOf(M.Row("☑  Bildirimler", "≡"), M.Row("☑  Toplam süre · 7 gün", "⚙ ✕ ≡", true), M.Row("☐  Seri", "≡"), M.Btn("+ Gösterge ekle")),
            listOf("Göster, gizle, sırala" to "İşaretle ya da kaldır; ≡ satırından tutup kaydır.",
                "Gösterge ekle" to "Muhasebe'deki göstergeleri istediğin sayfaya koy: bugün, 7 ya da 30 gün. Yarım boydakiler yan yana durur.",
                "Kısayol" to "Bir bölüme basılı tut: yukarı al, aşağı al, gizle."),
            "Bugün'ü aç", { it.openPage(MainActivity.P_TODAY) }),
        Sec("◎", "Hikâyem", "Günün, bir hikâye gibi.", "Her akşam günün kısa bir özeti: ekran süren, namazların ve yarın için tek niyet. Ayrıntısı Muhasebe'de.",
            listOf(M.Small("Dün · 7 Aralık"), M.Title("2 sa 10 dk"), M.Small("Önceki günden 25 dk az"), M.Row("Akşam", "Kıldım · Kılamadım", true), M.Card("Yarın", "Niyetin: Daha erken yatmak")),
            listOf("Kısa" to "Bir sayı, birkaç cümle, en çok bir öneri.",
                "Muhasebeye bak" to "Merak edersen o günün bütün ayrıntısı tek dokunuşta.",
                "Tamamlarsın" to "Kılınan namazı, yapılan ameli oradan işaretlersin.",
                "Niyet" to "Seçtiğin niyet Ahiret Yolum'a geçer, sabah hatırlatılır."),
            "Hikâyemi aç", { it.startActivity(Intent(it, StoryActivity::class.java)) }),
        Sec("▤", "Rapor ve başarılar", "Gidişatı gör.", "Haftalık rapor, eğilimler ve telefon alışkanlığındaki başarılarla açılan renkler. İbadet rozetle ölçülmez.",
            listOf(M.Bar("Ekran süresi · −%18", 0.6f), M.Bar("Vazgeçişler · 23", 0.45f), M.Chips(listOf("İrade", "Bir hafta", "Kısa videosuz gün"), setOf(0))),
            listOf("Haftalık" to "Hangi gün, hangi saat, hangi uygulama.",
                "Rozetler" to "Vazgeçişler ve sade günler; Altın, Zümrüt, Gece mavisi, Gül renkleri açılır."),
            "Raporu aç", { it.startActivity(Intent(it, RaporActivity::class.java)) }),
        Sec("❀", "Tema ve özel tasarım", "Senin telefonun, senin rengin.", "Hazır temalar ve kartlara dokunarak boyadığın özel tasarım modu.",
            listOf(M.Chips(listOf("Gece", "Bahar", "Bahar açık"), setOf(1)), M.Card("Özel tasarım", "Karta dokun, rengi değişsin. Bitince kaydedilir."), M.Chips(listOf("Mavi", "Yeşil", "Gül", "Altın"), setOf(2))),
            listOf("Temalar" to "Koyu, açık, pastel Bahar.",
                "Özel tasarım" to "Her karta ayrı renk; yedeklemeye girer."),
            "Temayı aç", { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "look")) }),
        Sec("⛨", "Gizlilik ve yedek", "Verin sende kalır.", "Uygulamanın internet izni yok. Ne kullanımın, ne rehberin, ne notların dışarı çıkar.",
            listOf(M.Row("İnternet izni", "yok", true), M.Row("Son yedek", "bugün"), M.Row("Kitaplar", "ayrı dosyada"), M.Btn("Şimdi yedekle")),
            listOf("Yerel" to "Her şey telefonda hesaplanır.",
                "Yedek" to "Her gün kendiliğinden: ayarlar, plan, sayfa düzenlerin, Ahiret Yolum, kartların, panoların, PDF notların, muhasebe geçmişin ve okuma yerlerin. Kitap PDF'leri değiştikçe ayrı bir dosyada; yeni telefona taşınır."),
            "Yedekleme", { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, "backup")) }),
    )

    private lateinit var pager: HPager
    private lateinit var nextBtn: TextView
    private lateinit var backBtn: TextView
    private val tones = intArrayOf(0xFF6FA8F5.toInt(), 0xFF7FC8A9.toInt(), 0xFFE6A86B.toInt(), 0xFFC99BE6.toInt(), 0xFFE68A9B.toInt(), 0xFF8FD0D6.toInt())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Db.setFlag("tourSeen", true)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; rootBg() }
        pager = HPager(this)
        pager.add(if (fresh) newIntro() else if (short) shortIntro() else menuPage())
        secs.forEachIndexed { i, s -> pager.add(secPage(i, s)) }
        pager.add(if (short || fresh) shortEnd() else endPage())
        root.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(22), dp(6), dp(22), dp(16)) }
        backBtn = label("‹ Menü", 15f, Look.gray).apply { setPadding(0, dp(12), dp(16), dp(12)); setOnClickListener { buzz(); pager.go(0) } }
        bar.addView(backBtn, LinearLayout.LayoutParams(0, -2, 1f))
        nextBtn = MetinView(this).apply {
            gravity = Gravity.CENTER; textSize = 16f * Look.scale; typeface = Typeface.create(Look.font, Typeface.BOLD)
            setTextColor(Color.WHITE); setPadding(dp(26), 0, dp(26), 0)
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Look.accent) }
            setOnClickListener { buzz(); if (pager.page < secs.size + 1) pager.go(pager.page + 1) else finish() }
        }
        bar.addView(nextBtn, LinearLayout.LayoutParams(-2, dp(48)))
        root.addView(bar)
        setContentView(root)
        pager.onPage = { update() }
        update()
    }

    override fun onBack() { if (pager.page > 0) pager.go(pager.page - 1) else finish() }

    private fun update() {
        val p = pager.page
        if (short) {
            nextBtn.text = when (p) { 0 -> "Göster  ›"; secs.size + 1 -> "İzinlere geç  ›"; else -> "İleri  ›" }
            backBtn.text = if (p == 0) "Geç" else "‹ Geri"
            backBtn.setOnClickListener { buzz(); if (pager.page == 0) finish() else pager.go(pager.page - 1) }
            return
        }
        nextBtn.text = when (p) { 0 -> "Tura başla  ›"; secs.size + 1 -> "Başlayalım"; else -> "İleri  ›" }
        backBtn.text = if (p == 0) "Kapat" else "‹ Menü"
        backBtn.setOnClickListener { buzz(); if (pager.page == 0) finish() else pager.go(0) }
    }

    private fun tone(i: Int) = tones[i % tones.size]

    private fun scroll(inner: LinearLayout) = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false; isFillViewport = true
        addView(inner)
    }

    private fun bold(t: String, size: Float, color: Int = Look.fg) = label(t, size, color).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) }

    // ------------------------------------------------------------------ menü

    private fun menuPage(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(34), dp(24), dp(40)) }
        col.addView(label("SADECE TELEFON", 12f, Look.accent).apply { letterSpacing = 0.2f })
        col.addView(bold("Telefon seninle çalışsın.", 32f).apply { setPadding(0, dp(8), 0, dp(8)); setLineSpacing(0f, 1.1f) })
        col.addView(label("Dikkatini koruyan, namazını hatırlatan, vaktini bereketlendiren bir ana ekran. Neler yaptığını sayfa sayfa gez ya da merak ettiğine dokun.", 15f, Look.gray).apply { setLineSpacing(0f, 1.35f) })
        col.addView(label("İÇİNDEKİLER", 11f, Look.dim).apply { letterSpacing = 0.18f; setPadding(0, dp(26), 0, dp(6)) })
        secs.forEachIndexed { i, s ->
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10))
                addView(label(s.icon, 18f, tone(i)).apply {
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(withAlpha(tone(i), 40)) }
                }, LinearLayout.LayoutParams(dp(40), dp(40)))
                addView(LinearLayout(this@TourActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
                    addView(bold(s.name, 16f))
                    addView(label(s.title, 13f, Look.gray))
                }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(label("›", 20f, Look.dim))
                setOnClickListener { buzz(); pager.go(i + 1) }
            })
        }
        return scroll(col)
    }

    // ------------------------------------------------------------------ özellik sayfası

    private fun secPage(i: Int, s: Sec): View {
        val c = tone(i)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(30), dp(24), dp(48))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(withAlpha(c, 38), Look.bg, Look.bg))
        }
        col.addView(label("${i + 1} / ${secs.size} · ${s.name.uppercase(java.util.Locale("tr"))}", 11.5f, c).apply { letterSpacing = 0.16f })
        col.addView(bold(s.title, 30f).apply { setPadding(0, dp(8), 0, dp(8)); setLineSpacing(0f, 1.1f) })
        col.addView(label(s.promise, 15f, Look.gray).apply { setLineSpacing(0f, 1.35f) })
        col.addView(phone(s.mock, c), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22); leftMargin = dp(18); rightMargin = dp(18) })
        col.addView(label("NE İŞE YARAR", 11f, Look.dim).apply { letterSpacing = 0.18f; setPadding(0, dp(24), 0, dp(2)) })
        for ((h, t) in s.points) {
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0)
                addView(View(this@TourActivity).apply { background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(c) } },
                    LinearLayout.LayoutParams(dp(3), -1).apply { rightMargin = dp(12) })
                addView(LinearLayout(this@TourActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(bold(h, 16f))
                    addView(label(t, 14.5f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, dp(2), 0, 0) })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            })
        }
        if (s.action != null) {
            col.addView(label(s.action + "  ›", 15f, c).apply {
                typeface = Typeface.create(Look.font, Typeface.BOLD); gravity = Gravity.CENTER
                setPadding(dp(18), dp(12), dp(18), dp(12))
                background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(0); setStroke(dp(1), c) }
                setOnClickListener { buzz(); s.act?.invoke(this@TourActivity) }
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(24) })
        }
        return scroll(col)
    }

    /** Telefon çerçevesi içinde küçük ekran canlandırması */
    private fun phone(items: List<M>, c: Int): View {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(18))
            background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(Look.card); setStroke(dp(2), withAlpha(c, 110)) }
            elevation = dp(6).toFloat()
        }
        // çentik
        screen.addView(FrameLayout(this).apply {
            addView(View(this@TourActivity).apply { background = GradientDrawable().apply { cornerRadius = dp(3).toFloat(); setColor(Look.dim) } },
                FrameLayout.LayoutParams(dp(46), dp(5), Gravity.CENTER))
        }, LinearLayout.LayoutParams(-1, dp(12)).apply { bottomMargin = dp(8) })
        for (m in items) screen.addView(mockView(m, c), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        return screen
    }

    private fun mockView(m: M, c: Int): View = when (m) {
        is M.Title -> bold(m.t, 18f)
        is M.Small -> label(m.t, 11.5f, Look.gray).apply { letterSpacing = 0.04f }
        is M.Row -> LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(3), 0, dp(3))
            addView(label(m.l, 14f, if (m.accent && m.r.isEmpty()) c else Look.fg), LinearLayout.LayoutParams(0, -2, 1f))
            if (m.r.isNotEmpty()) addView(label(m.r, 12f, if (m.accent) c else Look.gray))
        }
        is M.Chips -> android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(this@TourActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                m.items.forEachIndexed { k, t ->
                    val on = k in m.sel
                    addView(label(t, 12.5f, if (on) Look.bg else Look.fg).apply {
                        setPadding(dp(12), dp(6), dp(12), dp(6))
                        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); if (on) setColor(c) else { setColor(0); setStroke(dp(1), Look.dim) } }
                    }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(6) })
                }
            })
        }
        is M.Card -> LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(withAlpha(c, 34)) }
            addView(label(m.head.uppercase(java.util.Locale("tr")), 10.5f, c).apply { letterSpacing = 0.12f })
            addView(label(m.body, 13.5f).apply { setLineSpacing(0f, 1.25f); setPadding(0, dp(3), 0, 0) })
        }
        is M.Bar -> LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(m.label, 12.5f, Look.fg))
            addView(LinearLayout(this@TourActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                background = GradientDrawable().apply { cornerRadius = dp(4).toFloat(); setColor(Look.dim) }
                val f = m.frac.coerceIn(0f, 1f)
                if (f > 0f) addView(View(this@TourActivity).apply { background = GradientDrawable().apply { cornerRadius = dp(4).toFloat(); setColor(c) } },
                    LinearLayout.LayoutParams(0, -1, f))
                if (f < 1f) addView(View(this@TourActivity), LinearLayout.LayoutParams(0, -1, 1f - f))
            }, LinearLayout.LayoutParams(-1, dp(7)).apply { topMargin = dp(4) })
        }
        is M.Ring -> LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6), 0, dp(4))
            addView(label(m.center, 14f, c).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(withAlpha(c, 26)); setStroke(dp(4), c) }
            }, LinearLayout.LayoutParams(dp(104), dp(104)))
            addView(label(m.under, 12f, Look.gray).apply { setPadding(0, dp(6), 0, 0) })
        }
        is M.Btn -> label(m.t, 14f, Look.bg).apply {
            gravity = Gravity.CENTER; typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, dp(9), 0, dp(9))
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(c) }
        }
        is M.Search -> LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(Look.bg) }
            addView(label("⌕  ", 14f, Look.gray))
            addView(label(m.q + "▏", 14f))
        }
    }

    // ------------------------------------------------------------------ son

    private fun shortIntro(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(28), dp(40), dp(28), dp(40)) }
        col.addView(label("DÖRT EKRANDA", 12f, Look.accent).apply { letterSpacing = 0.2f })
        col.addView(bold("Sadece Telefon ne yapar?", 30f).apply { setPadding(0, dp(10), 0, dp(12)); setLineSpacing(0f, 1.1f) })
        col.addView(label("İzin istemeden önce neye yaradığını görelim: sade ana ekran, açmadan önce bir nefes, kısa videoya sınır. Verin de telefonda kalır.", 15f, Look.gray).apply { setLineSpacing(0f, 1.35f) })
        return scroll(col)
    }

    private fun newIntro(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(28), dp(40), dp(28), dp(40)) }
        col.addView(label("YENİLER", 12f, Look.accent).apply { letterSpacing = 0.2f })
        col.addView(bold("Sadece Telefon büyüdü.", 30f).apply { setPadding(0, dp(10), 0, dp(12)); setLineSpacing(0f, 1.1f) })
        col.addView(label("Kartlarla öğrenme, telefonda defter gibi yazılan Pano, kendini hesaba çektiğin Muhasebe ve her sayfayı kendine göre düzenleme. Dört ekranda bakalım.", 15f, Look.gray).apply { setLineSpacing(0f, 1.3f) })
        return scroll(col)
    }

    private fun shortEnd(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(28), dp(40), dp(28), dp(40)) }
        if (fresh) {
            col.addView(label("HEPSİ BU KADAR", 12f, Look.accent).apply { letterSpacing = 0.2f })
            col.addView(bold("Bismillah.", 30f).apply { setPadding(0, dp(10), 0, dp(12)) })
            col.addView(label("Tanıtımın tamamı her zaman Ayarlar › Uygulama turu'nda. Bir sorun olursa Ayarlar › Hata bildir.", 15f, Look.gray).apply { setLineSpacing(0f, 1.35f) })
            return scroll(col)
        }
        col.addView(label("ŞİMDİ İZİNLER", 12f, Look.accent).apply { letterSpacing = 0.2f })
        col.addView(bold("Bunların çalışması için birkaç izin gerekiyor.", 28f).apply { setPadding(0, dp(10), 0, dp(12)); setLineSpacing(0f, 1.1f) })
        col.addView(label("Her adımda neden istediğimizi yazıyor. Sonra birkaç soruyla sana özel planı kuracağız.\n\nTanıtımın tamamı: Ayarlar › Uygulama turu.", 15f, Look.gray).apply { setLineSpacing(0f, 1.35f) })
        return scroll(col)
    }

    companion object {
        const val SHORT = "short"
        /** Güncellemeden sonra bir kez: yalnız yeni bölümler */
        const val NEW = "yeni"
        val NEW_SECS = setOf("Kartlar", "Pano", "Muhasebe", "Düzenle")
    }

    private fun endPage(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(28), dp(40), dp(28), dp(40)) }
        col.addView(label("BİSMİLLAH", 12f, Look.accent).apply { letterSpacing = 0.2f })
        col.addView(bold("Telefon bir araç. Yol senin.", 30f).apply { setPadding(0, dp(10), 0, dp(12)); setLineSpacing(0f, 1.1f) })
        col.addView(label("En güzel başlangıç: birkaç soruya cevap ver, sana özel planı kuralım. İki dakika sürer, her hafta seninle birlikte iyileşir.", 15f, Look.gray).apply { setLineSpacing(0f, 1.35f) })
        col.addView(label("Planımı kur  ›", 16f, Look.accent).apply {
            typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, dp(26), 0, dp(8))
            setOnClickListener { buzz(); Db.setFlag("smartOffered", true); startActivity(Intent(this@TourActivity, SmartActivity::class.java)); finish() }
        })
        col.addView(label("Turu istediğin zaman Ayarlar › Tanıtım'dan yeniden açabilirsin.", 13f, Look.dim).apply { setPadding(0, dp(18), 0, 0) })
        return scroll(col)
    }

    private fun openPage(k: Int) {
        Tips.enablePage(k)
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, k).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    private fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
}
