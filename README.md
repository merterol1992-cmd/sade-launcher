# Sadece Telefon

**Telefonunu bırakmana yardım eden sade ana ekran. Ücretsiz, reklamsız, internetsiz.**

Android 8.0 ve üstü. Türkçe ve İngilizce. Uygulamanın internet izni yoktur; hiçbir veri telefondan çıkmaz.
İDADER Teknoloji Merkezi tarafından geliştirilir.

## Ne yapar

| | |
|---|---|
| **Koruma** | Oyalayan uygulamalar açılmadan önce birkaç saniye bekletir, niyetini ve süreni sorar. Günlük süre, akıllı plan, uyku ve namaz saatleri. |
| **Sade ana ekran** | İkonsuz, sakin bir ekran: saat, namaz vakti, gerçekten kullandıkların. |
| **Kısa video** | Reels, Shorts ve TikTok'u ayrıca sayar ve sınırlar; uygulamanın geri kalanına dokunmaz. |
| **Ahiret Yolum** | Namaz, Kur'an, zikir, dua, ezber ve günlük muhasebe. |
| **İçindekiler** | Kur'an ve meal, kitap okuma (PDF, EPUB), tekrar kartları, pano, görevler. |

Kurulumda seçilir: koruma ve ana ekran birlikte (önerilen), yalnız biri ya da ikisi de olmadan (yalnız Ahiret Yolum, Kur'an, pano, görevler).

## Kurulum

Play Store'da ya da **Releases** sayfasındaki `SadeceTelefon-….apk` ile. Uygulama açılınca kurulum adım adım götürür.

Mağaza dışından kurulan uygulamalarda Android 13 ve üstü, Erişilebilirlik iznini kilitli getirir:
Ayarlar › Uygulamalar › Sadece Telefon › ⋮ › **Kısıtlanmış ayarlara izin ver**.

| İzin | Ne için |
|---|---|
| Erişilebilirlik (Odak servisi) | Öndeki uygulamayı görüp bekleme ekranını ve süreyi uygulamak, kısa videoları saymak |
| Kullanım erişimi | Ekran süresi, günlük haklar, raporlar |
| Pil kısıtlaması yok | Kuralların arka planda durmaması |
| Bildirim okuma (isteğe bağlı) | Odak, uyku ve namazda bildirimleri bekletmek |
| Yaklaşık konum (isteğe bağlı) | Namaz vakitleri; bir kez alınır, telefonda kalır |

Yazılar, mesajlar ve şifreler okunmaz.

## Bilinen sınırlar

- Bu bir irade aracıdır, kilit değildir. İzinleri kapatan ya da uygulamayı silen kuralları aşar. (Aileler için PIN ve veli sayfası var.)
- Xiaomi, Samsung, Oppo, Vivo ve Huawei uygulamaları arka planda kendisi durdurabilir. Ayarlar › **Düzgün çalışmıyor mu?** telefonuna göre ne yapılacağını söyler.
- Instagram, YouTube gibi uygulamalar ekran yapısını değiştirince kısa video sayımı bir güncellemeye kadar aksayabilir.
- Namaz vakitleri telefonda hesaplanır; Diyanet takviminden birkaç dakika sapabilir. Ayarlar'dan düzeltilir. Hicrî gün de bir gün farklı olabilir.

## Geliştirme

- Kotlin, tek modül, arayüz kodla kurulur. Çalışma anında yalnız Google Play'in güncelleme ve puan kitaplıkları kullanılır; ikisi de internet izni eklemez.
- `./gradlew assembleRelease` (JDK 17). İmza anahtarları depoda **yoktur**; GitHub Actions gizli değerlerinden okunur.
- `main` dalına her gönderimde testler çalışır, imzalı APK ve AAB yayımlanır.
- Çeviri: `tools/dil.py` eksik metinleri bulur, `app/src/main/assets/dil/en/metin` altına yazılır. Çevrilmemiş metin varsa derleme durur.

Hata ve öneri: merterol1992@gmail.com ya da uygulamada Ayarlar › Yardım › Hata bildir.

## Lisans

GPL-3.0. Kodu değiştirip dağıtan kendi sürümünü de aynı lisansla açık tutar. Ayrıntı: `LICENSE`.
