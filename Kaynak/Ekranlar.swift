import SwiftUI

enum Renk {
    static let yazi = Color(red: 246 / 255, green: 239 / 255, blue: 226 / 255)
    static let soluk = Color(red: 185 / 255, green: 180 / 255, blue: 168 / 255)
    static let altin = Color(red: 240 / 255, green: 201 / 255, blue: 135 / 255)
    static let koyu = Color(red: 42 / 255, green: 31 / 255, blue: 12 / 255)
    static let cizgi = Color(red: 74 / 255, green: 71 / 255, blue: 64 / 255)
}

@main
struct SadeceTelefonDeneme: App {
    @StateObject private var durum = Durum.ortak
    @Environment(\.scenePhase) private var evre

    var body: some Scene {
        WindowGroup {
            ZStack {
                Color.black.ignoresSafeArea()
                if let b = durum.bekleyis {
                    BeklemeEkrani(bekleyis: b).id(b.id)
                } else {
                    SonucEkrani()
                }
            }
            .foregroundStyle(Renk.yazi)
            .environmentObject(durum)
            .preferredColorScheme(.dark)
        }
        .onChange(of: evre) { _, yeni in
            if yeni == .background { durum.ayrildi() }
        }
    }
}

struct Dugme: View {
    let yazi: String
    var dolu = false
    let is_: () -> Void

    var body: some View {
        Button(action: is_) {
            Text(yazi)
                .font(.body.weight(dolu ? .medium : .regular))
                .frame(maxWidth: .infinity, minHeight: 52)
                .foregroundStyle(dolu ? Renk.koyu : Renk.yazi)
                .background(dolu ? Renk.altin : .clear, in: .rect(cornerRadius: 14))
                .overlay { RoundedRectangle(cornerRadius: 14).strokeBorder(dolu ? .clear : Renk.cizgi) }
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

struct BeklemeEkrani: View {
    static let sure = 12
    let bekleyis: Durum.Bekleyis
    @EnvironmentObject private var durum: Durum
    @State private var kalan = BeklemeEkrani.sure

    var body: some View {
        VStack(spacing: 0) {
            Text("\(bekleyis.hedef.ad) açılıyor")
                .foregroundStyle(Renk.soluk)
                .padding(.top, 40)
            Spacer()
            ZStack {
                Circle().stroke(Renk.cizgi, lineWidth: 2)
                Circle()
                    .trim(from: 0, to: CGFloat(kalan) / CGFloat(Self.sure))
                    .stroke(Renk.altin, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .animation(.linear(duration: 1), value: kalan)
                if kalan > 0 {
                    Text("\(kalan)").font(.system(size: 54, weight: .light)).monospacedDigit()
                } else {
                    Image(systemName: "checkmark").font(.system(size: 36, weight: .light))
                }
            }
            .frame(width: 168, height: 168)
            Text("Ne için açıyorsun?")
                .font(.title2)
                .padding(.top, 36)
            Spacer()
            VStack(spacing: 12) {
                if kalan == 0 {
                    Dugme(yazi: "Mesaj bakacağım, 3 dakika") { Task { await durum.devam(dakika: 3) } }
                    Dugme(yazi: "10 dakika gir") { Task { await durum.devam(dakika: 10) } }
                }
                Dugme(yazi: "Vazgeçtim", dolu: true) { durum.vazgec() }
            }
            .padding(.bottom, 24)
        }
        .padding(.horizontal, 24)
        .onAppear { durum.gorundu(bekleyis) }
        .task {
            while kalan > 0 {
                do { try await Task.sleep(for: .seconds(1)) } catch { return }
                kalan -= 1
            }
        }
    }
}

struct SonucEkrani: View {
    @EnvironmentObject private var durum: Durum
    @Environment(\.scenePhase) private var evre
    @State private var olaylar: [Olay] = []
    @State private var silinsinMi = false
    private let kayit = Kayit.ortak

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 28) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Bekleme denemesi").font(.largeTitle)
                    Text("Instagram'ı aç, bekle, geri dön. Sonuç burada birikir.").foregroundStyle(Renk.soluk)
                }
                if let h = durum.hata { Text(h).foregroundStyle(Renk.altin) }

                VStack(spacing: 0) {
                    satir("Araya girdi", "\(kayit.say(.gorundu)) / \(kayit.say(.tetik))")
                    satir("Uygulamaya dönebildi", "\(kayit.say(.dondu)) / \(kayit.say(.dondu) + kayit.say(.donemedi))")
                    satir("Döngüye girdi", "\(kayit.donguSayisi)")
                    satir("Vazgeçti", "\(kayit.say(.vazgecti))")
                    satir("Instagram'da geçen", "\(Int(kayit.sure(.instagram) / 60)) dk")
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("Kurulum").font(.title3)
                    Text("""
                    1. Kestirmeler uygulamasında Otomasyon sekmesini aç, yeni otomasyon ekle.
                    2. Uygulama'yı ve yalnız Instagram'ı seç.
                    3. "Açıldığında" ve "Hemen Çalıştır" seçili olsun.
                    4. Eylem olarak "Araya gir"i bul, Uygulama kısmında Instagram'ı seç.
                    5. Aynısını "Kapatıldığında" ve "Çıkışı yaz" ile tekrarla.
                    """)
                    .foregroundStyle(Renk.soluk)
                }

                if !olaylar.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Son olaylar").font(.title3)
                        ForEach(olaylar.suffix(12).reversed()) { o in
                            HStack(alignment: .firstTextBaseline) {
                                Text(o.zaman, format: .dateTime.hour().minute().second())
                                    .monospacedDigit().foregroundStyle(Renk.soluk)
                                Text("\(o.hedef.ad): \(aciklama(o))")
                            }
                            .font(.footnote)
                        }
                    }
                    ShareLink(item: kayit.rapor) {
                        Text("Sonucu paylaş")
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .foregroundStyle(Renk.koyu)
                            .background(Renk.altin, in: .rect(cornerRadius: 14))
                    }
                    Dugme(yazi: "Kayıtları sil") { silinsinMi = true }
                }
                Dugme(yazi: "Bekleme ekranını göster") { durum.basla(.instagram) }
            }
            .padding(24)
        }
        .onAppear(perform: yenile)
        .onChange(of: evre) { _, _ in yenile() }
        .confirmationDialog("Bütün deneme kayıtları silinsin mi?", isPresented: $silinsinMi, titleVisibility: .visible) {
            Button("Sil", role: .destructive) { kayit.temizle(); yenile() }
        }
    }

    private func yenile() { olaylar = kayit.olaylar }

    private func satir(_ ad: String, _ deger: String) -> some View {
        HStack {
            Text(ad)
            Spacer()
            Text(deger).monospacedDigit().foregroundStyle(Renk.altin)
        }
        .padding(.vertical, 13)
        .overlay(alignment: .bottom) { Rectangle().fill(Renk.cizgi).frame(height: 0.5) }
    }

    private func aciklama(_ o: Olay) -> String {
        switch o.tur {
        case .tetik: return "otomasyon çalıştı"
        case .sessiz: return "izin vardı, araya girilmedi"
        case .gorundu: return "bekleme göründü (\(o.ayrinti))"
        case .one: return "öne geçilemedi: \(o.ayrinti)"
        case .vazgecti: return "vazgeçti"
        case .ayrildi: return "beklemeden ayrıldı"
        case .dondu: return "geri dönüldü (\(o.ayrinti))"
        case .donemedi: return "açılamadı"
        case .kapandi: return "çıkıldı"
        }
    }
}
