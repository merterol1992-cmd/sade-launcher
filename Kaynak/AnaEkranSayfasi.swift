import SwiftUI
import WidgetKit

/// Ana ekrandaki araç takımının içeriği ve kurulumu
struct AnaEkranSayfasi: View {
    let kapat: () -> Void
    @State private var liste = Paylasim.ortak.kisayollar
    @State private var ayar = Paylasim.ortak.ayar
    @State private var kisiEkle = false
    @State private var kestirmeEkle = false
    @State private var adDegis: Kisayol?
    @State private var ad = ""
    @State private var numara = ""
    @State private var uyari = ""

    var body: some View {
        Sayfa(koyu: 0.84, geri: kapat) {
            Baslik("Ana ekran")
            Text("iPhone ana ekranı değiştirmeye izin vermiyor. Onun yerine siyah zeminde bu yazılar durur.").yazi(15, Renk.soluk).padding(.top, 6).padding(.bottom, 16)
            onizleme
            if !uyari.isEmpty { Text(uyari).yazi(15, Renk.altin).padding(.top, 12) }

            bolum("Listen (en çok \(Paylasim.enCok))")
            ForEach(Array(liste.enumerated()), id: \.element.id) { i, k in
                Cizgi()
                HStack {
                    Text(k.ad).yazi(19)
                    Spacer()
                    Menu {
                        if i > 0 { Button("Yukarı al") { tasi(i, i - 1) } }
                        if i < liste.count - 1 { Button("Aşağı al") { tasi(i, i + 1) } }
                        Button("Adını değiştir") { ad = k.ad; adDegis = k }
                        if k.tur != .sayfa { Button("Dene") { Task { await Yonlendirici.ortak.ac(k) } } }
                        if liste.count > 1 { Button("Çıkar", role: .destructive) { withAnimation { liste.removeAll { $0.id == k.id } } } }
                    } label: { Text("Düzenle").yazi(15, Renk.altin).frame(minHeight: 48).contentShape(.rect) }
                    .accessibilityLabel("\(k.ad), düzenle")
                }
            }

            bolum("Ekle")
            Satir(ad: "Bir kişi", alt: "Dokununca arar") { ad = ""; numara = ""; kisiEkle = true }
            Satir(ad: "Bir kestirme", alt: "Listede olmayan uygulamalar için: Kestirmeler'de \"Uygulamayı Aç\" kestirmesi yap, adını buraya yaz") { ad = ""; kestirmeEkle = true }
            ForEach(Kisayol.katalog.filter { k in !liste.contains { $0.id == k.id } }) { k in
                Satir(ad: k.ad, alt: Hedef(rawValue: k.id) != nil ? "Önce bekleme ekranı gelir" : "") { ekle(k) }
            }

            bolum("Görünüm")
            anahtar("Saat", $ayar.saat)
            anahtar("Sıradaki namaz vakti", $ayar.vakit)
            anahtar("Yazılar ortada", $ayar.ortada)

            bolum("Kurulum")
            adim(1, "Siyah zemini kaydet, sonra Ayarlar'da Duvar Kâğıdı'ndan seç.")
            ShareLink(item: Self.siyah, preview: SharePreview("Siyah zemin", image: Self.siyah)) { Text("Siyah zemini kaydet").yazi(15, Renk.altin).frame(minHeight: 46).contentShape(.rect) }.buttonStyle(.plain)
            adim(2, "Ana ekranda boş bir yere basılı tut, Düzenle'ye, sonra Araç Takımı Ekle'ye dokun. \"Sadece Telefon\"u ara, büyük boyu ekle.")
            adim(3, "Basılı tutarken alttaki sayfa noktalarına dokun, diğer sayfaların işaretini kaldır. Uygulamaların silinmez, Uygulama Arşivi'nde durur.")
            adim(4, "Telefon ve Kamera'yı alttaki Dock'ta bırak. iPhone bunları araç takımından güvenilir açtırmıyor.")
            Spacer(minLength: 24)
        }
        .onChange(of: liste) { _, y in Paylasim.ortak.kisayollar = y; WidgetCenter.shared.reloadAllTimelines() }
        .onChange(of: ayar) { _, y in Paylasim.ortak.ayar = y; WidgetCenter.shared.reloadAllTimelines() }
        .alert("Bir kişi ekle", isPresented: $kisiEkle) {
            TextField("Adı", text: $ad)
            TextField("Telefon numarası", text: $numara).keyboardType(.phonePad)
            Button("Ekle") { if let k = Kisayol.kisi(ad.trimmingCharacters(in: .whitespaces), numara) { ekle(k) } else { uyari = "Ad ve numara gerekli." } }
            Button("Vazgeç", role: .cancel) {}
        }
        .alert("Bir kestirme ekle", isPresented: $kestirmeEkle) {
            TextField("Kestirmenin adı", text: $ad)
            Button("Ekle") { if let k = Kisayol.kestirme(ad) { ekle(k) } }
            Button("Vazgeç", role: .cancel) {}
        } message: { Text("Kestirmeler uygulamasındaki adıyla aynı olmalı.") }
        .alert("Adını değiştir", isPresented: Binding(get: { adDegis != nil }, set: { if !$0 { adDegis = nil } })) {
            TextField("Ad", text: $ad)
            Button("Kaydet") {
                let t = ad.trimmingCharacters(in: .whitespaces)
                if let k = adDegis, !t.isEmpty, let i = liste.firstIndex(where: { $0.id == k.id }) { liste[i].ad = t }
                adDegis = nil
            }
            Button("Vazgeç", role: .cancel) { adDegis = nil }
        }
    }

    private var onizleme: some View {
        let an = Cizelge.uret(Defter.ortak.simdi(), kisayollar: liste, ayar: ayar, yer: Paylasim.ortak.yer)[0]
        return TakimGorunumu(an: an, boy: .buyuk)
            .allowsHitTesting(false)
            .padding(18)
            .frame(maxWidth: .infinity).frame(height: 360)
            .background(.black, in: .rect(cornerRadius: 26))
            .overlay { RoundedRectangle(cornerRadius: 26).strokeBorder(Renk.cizgi) }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Önizleme: " + liste.map(\.ad).joined(separator: ", "))
    }

    private static let siyah: Image = {
        let b = UIGraphicsImageRendererFormat(); b.scale = 1; b.opaque = true
        return Image(uiImage: UIGraphicsImageRenderer(size: CGSize(width: 1320, height: 2868), format: b).image { c in UIColor.black.setFill(); c.fill(CGRect(x: 0, y: 0, width: 1320, height: 2868)) })
    }()

    private func bolum(_ s: String) -> some View { Text(s).yazi(15.5, Renk.altin).padding(.top, 26).padding(.bottom, 6).accessibilityAddTraits(.isHeader) }
    private func adim(_ n: Int, _ s: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) { Text("\(n)").yazi(16, Renk.altin); Text(s).yazi(16) }.padding(.vertical, 8).accessibilityElement(children: .combine)
    }
    private func anahtar(_ s: String, _ b: Binding<Bool>) -> some View {
        VStack(spacing: 0) { Cizgi(); Toggle(isOn: b) { Text(s).yazi(18.5) }.tint(Color(0xb98a45)).padding(.vertical, 12) }
    }
    private func tasi(_ a: Int, _ b: Int) { withAnimation { liste.swapAt(a, b) } }
    private func ekle(_ k: Kisayol) {
        if liste.contains(where: { $0.id == k.id }) { uyari = "\(k.ad) zaten listende."; return }
        if liste.count >= Paylasim.enCok { uyari = "En çok \(Paylasim.enCok) satır. Önce birini çıkar."; return }
        uyari = ""
        withAnimation { liste.append(k) }
    }
}
