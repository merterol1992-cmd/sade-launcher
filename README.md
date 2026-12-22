# Sadece Telefon — telefon yine sadece bir telefon olsun

Telefonu daha az ve bilinçli kullanmak için: ikon yok, renk yok, sonsuz kaydırmaya sürtünme var.
İnternet izni yok; hiçbir veri telefondan çıkmaz.

## Kurulum

1. **Releases** sayfasından en son `Sade-N.apk` dosyasını telefona indir ve kur
   (tarayıcıya "bilinmeyen uygulamaları yükleme" izni vermen istenir).
2. Sade'yi aç, ekrana **uzun bas › Ayarlar › İzinler** ve sırayla ver:

| İzin | Ne için | Zorunlu mu |
|---|---|---|
| Varsayılan ana ekran | Sade ana ekranın olur | Evet |
| Odak servisi (Erişilebilirlik) | Engelleme, süre dolunca çıkarma, ilerleme çubuğu, gri ton, çift dokunuşla kilit | Kısıtlar için evet |
| Kullanım erişimi | Ekran süresi, günlük limit | Limit için evet |
| Bildirim erişimi | Bildirim bekletme | Filtre için evet |
| Rahatsız Etmeyin erişimi | Uyku/odak modunda sistem sessizliği | İsteğe bağlı |
| Gri ton (WRITE_SECURE_SETTINGS) | Ekranı siyah-beyaz yapma | İsteğe bağlı, adb gerekir |

**Android 13+ notu:** Mağaza dışından kurulan uygulamalarda Erişilebilirlik ve Bildirim erişimi gri görünür.
Çözüm: Ayarlar › Uygulamalar › Sade › sağ üst ⋮ › **Kısıtlanmış ayarlara izin ver**, sonra tekrar aç.

**Gri ton izni (tek seferlik, bilgisayardan):**
```
adb shell pm grant com.humam.sade android.permission.WRITE_SECURE_SETTINGS
```
Bilgisayar yoksa: Ayarlar › Erişilebilirlik › Renk düzeltme › Gri tonlama (sistem kısayolu).

**Gezinme tuşları:** Android'in kendi hareketle gezinmesini aç
(Sistem › Hareketler › Sistem gezinmesi; Samsung: Ekran › Gezinme çubuğu › Kaydırma hareketleri).
Kenardan içe kaydır = geri, alttan yukarı = ana ekran, alttan yukarı kaydırıp bekle = son uygulamalar.

## Kullanım

| Hareket | Sonuç |
|---|---|
| Yukarı kaydır | Uygulama listesi + arama (tek sonuç kalınca otomatik açılır) |
| Aşağı kaydır | Bildirim paneli |
| Çift dokun | Kilitle |
| Boş alana uzun bas | Ayarlar |
| Uygulamaya uzun bas | Favori, isim, klasör, günlük limit, bekleme ekranı, engel, gri ton, bildirim davranışı, gizle |
| Mod satırına dokun | Modu elle değiştir (gevşetmek 20 sn bekletir) |
| Ekran süresi satırına dokun | Bugünkü kullanım |
| "N bildirim bekliyor" | Bekletilen bildirimler |
| Ayet/hadise dokun | Sonrakini göster |

## Kısıt mantığı

- **Mod:** O an hangi uygulamaların *engelli* ya da *bekletmeli* olduğunu, bildirimlerin bekletilip bekletilmeyeceğini,
  Rahatsız Etmeyin ve gri tonu belirler. Varsayılan modlar: Serbest, Sosyal medya engelli, Odak, Sınırlı kullanım, Uyku.
- **Takvim:** Haftanın günleri ve saatlerine göre mod. Örnek program yüklü gelir (08–12 sosyal medya engelli,
  13–17 odak, 17–20 sınırlı, 22–07 uyku); uygulamaları modlara sen atarsın.
- **Bekleme ekranı:** Geri sayım (varsayılan 15 sn, gün içinde her açılışta +5 sn, en fazla 90 sn), sonra 2/5/15 dk oturum.
  Süre dolunca uygulamadan çıkarılırsın.
- **Günlük limit:** Dolunca o gün açılmaz.
- **Gevşetmek sürtünmeli:** Engeli, limiti, takvim dilimini kaldırmak 15–30 sn bekletir. Sıkılaştırmak anında olur.
- Varsayılan telefon ve SMS uygulamasının bildirimleri, sen aksini seçmedikçe asla bekletilmez. Aramalar hiç etkilenmez.

## Bilinen sınırlar

- Bu bir irade aracıdır, kilit değildir: Erişilebilirlik servisini kapatarak veya Sade'yi kaldırarak her şey aşılır.
- Instagram içindeki Reels gibi *uygulama içi bölümler* ayrıca engellenemez; uygulamanın tamamı kısıtlanır.
- Bildirim filtresi bildirimi kaldırır ama sesi/titreşimi kaldırmadan önce çalabilir. Tam sessizlik için modda
  "Rahatsız Etmeyin" de açık olsun.
- Bekletilen bildirimler bellekte tutulur; telefon yeniden başlarsa liste sıfırlanır.
- Namaz vakitleri çevrimdışı hesaplanır (İmsak 18°, Yatsı 17°, asr-ı evvel, Diyanet temkinleri). Diyanet takviminden
  0–2 dk sapabilir; Ayarlar'dan temkin düzeltilebilir.
- Varsayılan ayet/hadis listesinde kaynaklar kitap/bölüm düzeyinde verildi; Ayarlar'dan kendi listeni yazabilirsin.

## Derleme

GitHub Actions her `main` push'unda imzalı APK derler ve Release olarak yayınlar.
Yerelde: Android Studio ile aç, *Run*. Gradle 8.7+, JDK 17.
İmza anahtarı (`app/sade.keystore`) depoda; böylece her sürüm öncekinin üstüne kurulur ve ayarlar korunur.

## Lisans

GNU General Public License v3.0 (GPL-3.0). Kodu kullanan, değiştiren ve dağıtan herkes kendi sürümünü de aynı lisansla açık kaynak yapmak zorundadır. Ayrıntı: `LICENSE`.

## İmza anahtarı

İmza anahtarı ve şifreleri depoda tutulmaz; derleme GitHub Secrets'tan (`SIGN_KEYSTORE_B64`, `SIGN_STORE_PASS`, `SIGN_KEY_ALIAS`, `SIGN_KEY_PASS`) okur.
