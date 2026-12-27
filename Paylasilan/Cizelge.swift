import Foundation

/// Araç takımının bir andaki hâli
struct TakimAni: Equatable {
    struct Siradaki: Equatable { let ad: String; let zaman: Date }
    let date: Date
    /// false: bu an uzun süre ekranda kalabilir; dakika değişince yanlış olacak hiçbir şey yazılmaz
    let taze: Bool
    let kisayollar: [Kisayol]
    let ayar: TakimAyari
    let siradaki: Siradaki?

    /// "1 sa 20 dk"; yalnız taze anlarda
    var kalan: String? {
        guard taze, let s = siradaki else { return nil }
        let d = Int((s.zaman.timeIntervalSince(date) / 60).rounded(.up))
        if d < 60 { return "\(d) dk" }
        return d % 60 == 0 ? "\(d / 60) sa" : "\(d / 60) sa \(d % 60) dk"
    }
}

/// iOS araç takımını istediğimiz an yenilemez. Bu yüzden iki saatlik dakikalar önceden hazırlanır;
/// yenileme gecikirse saat ve kalan süre yanlış durmak yerine kalkar, yalnız vaktin saati kalır.
enum Cizelge {
    static let dakika = 120

    static func siradaki(_ d: Date, _ yer: (enlem: Double, boylam: Double)?, _ t: Calendar) -> TakimAni.Siradaki? {
        guard let y = yer else { return nil }
        for g in 0...1 {
            let gun = t.date(byAdding: .day, value: g, to: d)!, bas = t.startOfDay(for: gun)
            let v = NamazVakti.hesapla(gun, enlem: y.enlem, boylam: y.boylam, takvim: t)
            for (i, ad) in [(0, "İmsak"), (2, "Öğle"), (3, "İkindi"), (4, "Akşam"), (5, "Yatsı")] {
                let z = t.date(byAdding: .minute, value: v[i], to: bas)!
                if z > d { return .init(ad: ad, zaman: z) }
            }
        }
        return nil
    }

    static func uret(_ simdi: Date, kisayollar: [Kisayol], ayar: TakimAyari, yer: (enlem: Double, boylam: Double)?, takvim t: Calendar = .current) -> [TakimAni] {
        let bas = t.dateInterval(of: .minute, for: simdi)!.start
        func an(_ d: Date, _ taze: Bool) -> TakimAni {
            TakimAni(date: d, taze: taze, kisayollar: kisayollar, ayar: ayar, siradaki: ayar.vakit ? siradaki(d, yer, t) : nil)
        }
        var l = (0..<dakika).map { an(bas.addingTimeInterval(Double($0) * 60), true) }
        // yenileme gelmezse: bir gün boyunca yalnız vakit ya da gün değiştikçe
        var d = bas.addingTimeInterval(Double(dakika) * 60)
        let son = d.addingTimeInterval(86_400)
        while d < son {
            let a = an(d, false)
            l.append(a)
            let geceYarisi = t.startOfDay(for: t.date(byAdding: .day, value: 1, to: d)!)
            d = min(a.siradaki?.zaman ?? geceYarisi, geceYarisi)
        }
        return l
    }
}
