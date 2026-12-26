import SwiftUI
import UIKit

@MainActor
final class Durum: ObservableObject {
    static let ortak = Durum()

    struct Bekleyis: Identifiable {
        let id = UUID()
        let hedef: Hedef
        let tetik: Date
    }

    @Published private(set) var bekleyis: Bekleyis?
    @Published private(set) var hata: String?

    func basla(_ h: Hedef, tetik: Date = Date()) {
        hata = nil
        bekleyis = Bekleyis(hedef: h, tetik: tetik)
    }

    func gorundu(_ b: Bekleyis) {
        let ms = Int(Date().timeIntervalSince(b.tetik) * 1000)
        Kayit.ortak.yaz(b.hedef, .gorundu, "\(ms) ms")
    }

    func vazgec() {
        guard let b = bekleyis else { return }
        Kayit.ortak.yaz(b.hedef, .vazgecti)
        bekleyis = nil
    }

    /// Beklerken başka yere geçen, dönünce kaldığı yerden değil baştan başlar
    func ayrildi() {
        guard let b = bekleyis else { return }
        Kayit.ortak.yaz(b.hedef, .ayrildi)
        bekleyis = nil
    }

    func devam(dakika: Int) async {
        guard let b = bekleyis else { return }
        bekleyis = nil
        Kayit.ortak.izinVer(b.hedef, saniye: TimeInterval(dakika * 60))
        if await UIApplication.shared.open(b.hedef.adres) {
            Kayit.ortak.yaz(b.hedef, .dondu, "\(dakika) dk")
        } else {
            Kayit.ortak.izniKaldir(b.hedef)
            Kayit.ortak.yaz(b.hedef, .donemedi)
            hata = "\(b.hedef.ad) açılamadı. Telefonda yüklü mü?"
        }
    }
}
