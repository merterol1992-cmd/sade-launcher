import Foundation

/// Denemenin ölçtüğü her olay. Yalnız telefonda durur, hiçbir yere gönderilmez.
struct Olay: Codable, Identifiable {
    enum Tur: String, Codable {
        case tetik      // otomasyon çalıştı, bekleme gösterilecek
        case sessiz     // geçerli izin vardı, araya girilmedi (döngünün kırıldığı yer)
        case gorundu    // bekleme ekranı göründü
        case one        // öne geçilemedi
        case vazgecti
        case ayrildi    // beklerken başka yere geçti
        case dondu      // hedef uygulama açıldı
        case donemedi   // hedef uygulama açılamadı
        case kapandi    // hedef uygulamadan çıkıldı
    }
    var id = UUID()
    let zaman: Date
    let hedef: Hedef
    let tur: Tur
    var ayrinti = ""
}

/// Olay listesi ve süreli geçiş izinleri. Saat dışarıdan verilir ki testlerde ileri alınabilsin.
final class Kayit {
    static let ortak = Kayit(.standard)
    private let depo: UserDefaults
    init(_ depo: UserDefaults) { self.depo = depo }

    // MARK: Geçiş izni

    /// Hedefe dönmeden hemen önce yazılır. Böylece dönüşün yeniden tetiklediği otomasyon araya girmez.
    func izinVer(_ h: Hedef, saniye: TimeInterval, simdi: Date = Date()) {
        depo.set(simdi.addingTimeInterval(saniye).timeIntervalSince1970, forKey: "izin_" + h.rawValue)
    }

    func izinVar(_ h: Hedef, simdi: Date = Date()) -> Bool {
        depo.double(forKey: "izin_" + h.rawValue) > simdi.timeIntervalSince1970
    }

    func izniKaldir(_ h: Hedef) { depo.removeObject(forKey: "izin_" + h.rawValue) }

    // MARK: Olaylar

    var olaylar: [Olay] {
        guard let d = depo.data(forKey: "olaylar") else { return [] }
        return (try? JSONDecoder().decode([Olay].self, from: d)) ?? []
    }

    func yaz(_ h: Hedef, _ t: Olay.Tur, _ ayrinti: String = "", simdi: Date = Date()) {
        var l = olaylar
        l.append(Olay(zaman: simdi, hedef: h, tur: t, ayrinti: ayrinti))
        depo.set(try? JSONEncoder().encode(Array(l.suffix(500))), forKey: "olaylar")
    }

    func temizle() {
        depo.removeObject(forKey: "olaylar")
        Hedef.allCases.forEach(izniKaldir)
    }

    // MARK: Sonuç

    /// Döngü: dönüşten sonraki 10 saniyede bekleme ekranının yeniden tetiklenmesi
    var donguSayisi: Int {
        let l = olaylar
        return l.indices.filter { i in
            l[i].tur == .dondu && l[(i + 1)...].contains {
                $0.hedef == l[i].hedef && $0.tur == .tetik && $0.zaman.timeIntervalSince(l[i].zaman) < 10
            }
        }.count
    }

    /// Açılış ve kapanış eşleşmelerinden dakika hesabı: Muhasebe'nin iPhone'da mümkün olup olmadığını gösterir
    func sure(_ h: Hedef) -> TimeInterval {
        var toplam: TimeInterval = 0
        var acilis: Date?
        for o in olaylar where o.hedef == h {
            switch o.tur {
            case .dondu, .sessiz: if acilis == nil { acilis = o.zaman }
            case .kapandi: if let a = acilis { toplam += o.zaman.timeIntervalSince(a) }; acilis = nil
            case .tetik: acilis = nil
            default: break
            }
        }
        return toplam
    }

    func say(_ t: Olay.Tur) -> Int { olaylar.filter { $0.tur == t }.count }

    var rapor: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "tr_TR")
        f.dateFormat = "dd.MM HH:mm:ss.SSS"
        return olaylar.map { "\(f.string(from: $0.zaman)) \($0.hedef.ad) \($0.tur.rawValue) \($0.ayrinti)" }
            .joined(separator: "\n")
    }
}
