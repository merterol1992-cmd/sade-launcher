import SwiftUI

@main
struct SadeceTelefon: App {
    @StateObject private var durum = Durum.ortak
    @StateObject private var yonlendirici = Yonlendirici.ortak
    @Environment(\.scenePhase) private var evre

    init() {
        #if DEBUG
        Deneme.hazirla()
        #endif
    }

    var body: some Scene {
        WindowGroup {
            ZStack {
                YolumEkrani()
                if let b = durum.bekleyis {
                    BeklemeEkrani(bekleyis: b).id(b.id).background(.black).transition(.opacity)
                }
            }
            .overlay { if let k = yonlendirici.acilan { GecisEkrani(kisayol: k) } }
            .onOpenURL { yonlendirici.gel($0) }
            .environmentObject(yonlendirici)
            .foregroundStyle(Renk.yazi)
            .tint(Renk.altin)
            .environmentObject(durum)
            .environmentObject(Defter.ortak)
            .preferredColorScheme(.dark)
            .dynamicTypeSize(...DynamicTypeSize.accessibility2)
        }
        .onChange(of: evre) { _, yeni in
            if yeni == .background { durum.ayrildi(); yonlendirici.bitir() }
        }
    }
}

/// Yalnız geliştirme derlemesinde: ekran görüntüsü almak için saat, yer ve sayfa dışarıdan verilir
/// (örnek: -ekran hal -saat 13:20 -gun 45). Yayın derlemesinde yoktur.
enum Deneme {
    static var ekran: String {
        #if DEBUG
        UserDefaults.standard.string(forKey: "ekran") ?? ""
        #else
        ""
        #endif
    }

    /// Simülatörde şifre penceresi testleri durdurmasın
    static var kilitsiz: Bool {
        #if DEBUG
        UserDefaults.standard.bool(forKey: "kilitsiz")
        #else
        false
        #endif
    }

    #if DEBUG
    @MainActor static func hazirla() {
        let u = UserDefaults.standard, d = Defter.ortak
        guard let s = u.string(forKey: "saat") else { return }
        let p = s.split(separator: ":").compactMap { Int($0) }
        d.simdi = { Calendar.current.date(bySettingHour: p[0], minute: p[1], second: 0, of: Date())! }
        d.yerSec("İstanbul", 41.01, 28.98)
        d.tohumla(gun: u.integer(forKey: "gun"), cicek: u.integer(forKey: "cicek"))
    }
    #endif
}
