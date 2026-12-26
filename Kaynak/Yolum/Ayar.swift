import CoreLocation
import SwiftUI

struct AyarSayfasi: View {
    let git: (Yer) -> Void
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var yerSec = false

    var body: some View {
        Sayfa(koyu: 0.76, geri: kapat) {
            Baslik("Ayarlar").padding(.bottom, 8)
            Satir(ad: "Ana ekran", alt: "Yalnız seçtiğin uygulamalar, yazıyla") { git(.anaEkran) }
            Satir(ad: "Bulunduğun yer", alt: defter.yerAdi.isEmpty ? "Seçilmedi; vakitler yaklaşık saatlere göre" : defter.yerAdi) { yerSec = true }
            if let t = defter.vakitler() {
                HStack {
                    ForEach(Array(zip(["İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı"], t)), id: \.0) { ad, dk in
                        VStack(spacing: 2) {
                            Text(ad).yazi(12, Renk.soluk)
                            Text(String(format: "%02d:%02d", dk / 60 % 24, dk % 60)).yazi(15).monospacedDigit()
                        }
                        .lineLimit(1).minimumScaleFactor(0.7).frame(maxWidth: .infinity).accessibilityElement(children: .combine)
                    }
                }
                .padding(.bottom, 6)
                Text("Hesapla bulunur; Diyanet takviminden bir iki dakika farklı olabilir.").yazi(13, Renk.soluk).padding(.bottom, 14)
            }
            anahtar("Namaz", "Vaktin sorusu ve kalan süre", $defter.namazSor)
            secim("Karşılayan ayet", $defter.kapiModu, Defter.KapiModu.allCases, \.ad)
            secim("Hâlimi sor", $defter.halSor, Defter.HalSor.allCases, \.ad)
            anahtar("Yazılar kendiliğinden çekilsin", "Sekiz saniye dokunmayınca. Boş yere dokunmak da çeker", $defter.yaziCekilsin)
            anahtar("Geçen ayetler", "Yazılar çekilince bahçenin üstünden", $defter.ayetGecsin)
            anahtar("Günün çiçekleri", "Yaptıkça açan çiçekler, kuşlar, dere", $defter.cicekler)
            Satir(ad: "Zikirlerim") { git(.zikirlerim) }
            Satir(ad: "Yazdıklarım") { git(.yazdiklarim) }
            Satir(ad: "Bekleme denemesi", alt: "Instagram açılırken araya girme") { git(.bekleme) }
            Text("Bütün kayıtların yalnız bu telefonda durur, hiçbir yere gönderilmez.").yazi(13.5, Renk.soluk).padding(.vertical, 16)
        }
        .sheet(isPresented: $yerSec) { YerSecimi() }
    }

    private func anahtar(_ ad: String, _ alt: String, _ b: Binding<Bool>) -> some View {
        VStack(spacing: 0) {
            Cizgi()
            Toggle(isOn: b) {
                VStack(alignment: .leading, spacing: 3) { Text(ad).yazi(18.5, serif: true); Text(alt).yazi(14, Renk.soluk) }
            }
            .tint(Color(0xb98a45))
            .padding(.vertical, 12)
        }
    }

    private func secim<T: Hashable & Identifiable>(_ ad: String, _ b: Binding<T>, _ l: [T], _ yazi: KeyPath<T, String>) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Cizgi()
            Menu {
                Picker(ad, selection: b) { ForEach(l) { Text($0[keyPath: yazi]).tag($0) } }
            } label: {
                VStack(alignment: .leading, spacing: 3) { Text(ad + "  ›").yazi(18.5, serif: true); Text(b.wrappedValue[keyPath: yazi]).yazi(14, Renk.soluk) }
                    .padding(.vertical, 12).frame(maxWidth: .infinity, alignment: .leading).contentShape(.rect)
            }
        }
    }
}

/// Konumu bir kez, yaklaşık olarak alır
@MainActor
final class YerBulucu: NSObject, ObservableObject, @preconcurrency CLLocationManagerDelegate {
    @Published var durum = ""
    var bulundu: ((Double, Double) -> Void)?
    private let y = CLLocationManager()
    private var istendi = false

    override init() {
        super.init()
        y.delegate = self
        y.desiredAccuracy = kCLLocationAccuracyReduced
    }

    func bul() {
        istendi = true
        switch y.authorizationStatus {
        case .notDetermined: y.requestWhenInUseAuthorization()
        case .denied, .restricted: durum = "Konum izni kapalı. Aşağıdan ilini seçebilirsin."
        default: durum = "Bulunuyor…"; y.requestLocation()
        }
    }

    func locationManagerDidChangeAuthorization(_ m: CLLocationManager) { if istendi, m.authorizationStatus != .notDetermined { bul() } }
    func locationManager(_ m: CLLocationManager, didUpdateLocations l: [CLLocation]) {
        guard let k = l.last?.coordinate else { return }
        istendi = false
        bulundu?(k.latitude, k.longitude)
    }
    func locationManager(_ m: CLLocationManager, didFailWithError e: Error) { durum = "Konum bulunamadı. Aşağıdan ilini seçebilirsin." }
}

struct YerSecimi: View {
    @EnvironmentObject private var defter: Defter
    @Environment(\.dismiss) private var kapat
    @StateObject private var bulucu = YerBulucu()
    @State private var ara = ""

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button { bulucu.bul() } label: { Label("Bulunduğum yeri kullan", systemImage: "location") }
                } footer: { Text(bulucu.durum.isEmpty ? "Yaklaşık konum yeter; telefondan dışarı çıkmaz." : bulucu.durum) }
                Section {
                    ForEach(Il.hepsi.filter { ara.isEmpty || $0.ad.range(of: ara, options: [.caseInsensitive, .diacriticInsensitive], locale: Locale(identifier: "tr_TR")) != nil }) { il in
                        Button { defter.yerSec(il.ad, il.enlem, il.boylam); kapat() } label: {
                            HStack { Text(il.ad); Spacer(); if il.ad == defter.yerAdi { Image(systemName: "checkmark").foregroundStyle(Renk.altin) } }.contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .searchable(text: $ara, placement: .navigationBarDrawer(displayMode: .always), prompt: "İl ara")
            .navigationTitle("Bulunduğun yer")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Kapat") { kapat() } } }
        }
        .preferredColorScheme(.dark)
        .tint(Renk.altin)
        .onAppear { bulucu.bulundu = { e, b in defter.yerSec("Bulunduğum yer", e, b); kapat() } }
    }
}
