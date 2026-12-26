import SwiftUI
import UIKit

/// Araç takımından gelen dokunuşu asıl uygulamaya götürür. Dikkat dağıtanlarda önce bekleme ekranı açılır.
@MainActor
final class Yonlendirici: ObservableObject {
    static let ortak = Yonlendirici()
    enum Karar: Equatable { case ac(Kisayol), beklet(Hedef), sayfa(String), yok }

    @Published private(set) var acilan: Kisayol?
    @Published private(set) var olmadi = false
    /// Uygulamanın kendi içinde açılacak sayfa
    @Published var sayfa: String?

    static func karar(_ u: URL, _ l: [Kisayol], izinVar: (Hedef) -> Bool) -> Karar {
        guard let k = Kisayol.kimlik(u) else { return .yok }
        // satır listeden yeni çıkarılmış, araç takımı henüz yenilenmemiş olabilir
        guard let s = l.first(where: { $0.id == k }) ?? Kisayol.katalog.first(where: { $0.id == k }) else { return .yok }
        if s.tur == .sayfa { return .sayfa(s.id) }
        if let h = Hedef(rawValue: s.id), !izinVar(h) { return .beklet(h) }
        return .ac(s)
    }

    func gel(_ u: URL) {
        switch Self.karar(u, Paylasim.ortak.kisayollar, izinVar: { Kayit.ortak.izinVar($0) }) {
        case .ac(let k): Task { await ac(k) }
        case .beklet(let h):
            Kayit.ortak.yaz(h, .tetik, "ana ekran")
            Durum.ortak.basla(h)
        case .sayfa(let s): sayfa = s
        case .yok: break
        }
    }

    func ac(_ k: Kisayol) async {
        guard let u = URL(string: k.adres) else { return }
        olmadi = false
        acilan = k
        if !(await UIApplication.shared.open(u)) { olmadi = true }
    }

    func bitir() { acilan = nil; olmadi = false }
}

/// Geçiş anı: siyah zeminde yalnız uygulamanın adı
struct GecisEkrani: View {
    let kisayol: Kisayol
    @EnvironmentObject private var y: Yonlendirici

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            VStack(spacing: 14) {
                Text(kisayol.ad).yazi(28)
                if y.olmadi {
                    Text(kisayol.tur == .uygulama ? "Açılamadı. Telefonunda yüklü olmayabilir." : "Açılamadı.").yazi(16, Renk.soluk)
                    Dugme(ad: "Kapat") { y.bitir() }.padding(.top, 20)
                }
            }
            .multilineTextAlignment(.center)
            .padding(.horizontal, 32)
        }
    }
}
