import Foundation

/// Çevrimdışı namaz vakti hesabı. Android'deki PrayerTimes.kt ile aynı yöntem ve aynı temkin dakikaları.
enum NamazVakti {
    static let temkin = [0, -7, 5, 4, 7, 0]

    private static func dsin(_ d: Double) -> Double { sin(d * .pi / 180) }
    private static func dcos(_ d: Double) -> Double { cos(d * .pi / 180) }
    private static func dtan(_ d: Double) -> Double { tan(d * .pi / 180) }
    private static func derece(_ r: Double) -> Double { r * 180 / .pi }
    private static func sar(_ a: Double, _ b: Double) -> Double { a - b * floor(a / b) }

    private static func jul(_ yil: Int, _ ay: Int, _ gun: Int) -> Double {
        var y = yil, m = ay
        if m <= 2 { y -= 1; m += 12 }
        let a = floor(Double(y) / 100)
        let b = 2 - a + floor(a / 4)
        return floor(365.25 * Double(y + 4716)) + floor(30.6001 * Double(m + 1)) + Double(gun) + b - 1524.5
    }

    private static func gunes(_ jd: Double) -> (egim: Double, denklem: Double) {
        let d = jd - 2451545.0
        let g = sar(357.529 + 0.98560028 * d, 360)
        let q = sar(280.459 + 0.98564736 * d, 360)
        let l = sar(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g), 360)
        let e = 23.439 - 0.00000036 * d
        let ra = derece(atan2(dcos(e) * dsin(l), dcos(l))) / 15
        return (derece(asin(dsin(e) * dsin(l))), q / 15 - sar(ra, 24))
    }

    /// Gece yarısından itibaren dakika: imsak, güneş, öğle, ikindi, akşam, yatsı
    static func hesapla(_ gun: Date, enlem: Double, boylam: Double, takvim: Calendar = .current) -> [Int] {
        let b = takvim.dateComponents([.year, .month, .day], from: gun)
        let j = jul(b.year!, b.month!, b.day!) - boylam / (15 * 24)
        let ogle = takvim.date(bySettingHour: 12, minute: 0, second: 0, of: gun) ?? gun
        let dilim = Double(takvim.timeZone.secondsFromGMT(for: ogle)) / 3600

        func gunOrtasi(_ t: Double) -> Double { sar(12 - gunes(j + t / 24).denklem, 24) }
        func aci(_ a: Double, _ t: Double, once: Bool) -> Double {
            let e = gunes(j + t / 24).egim
            let x = min(1, max(-1, (-dsin(a) - dsin(e) * dsin(enlem)) / (dcos(e) * dcos(enlem))))
            let h = derece(acos(x)) / 15
            return gunOrtasi(t) + (once ? -h : h)
        }
        func ikindi(_ t: Double) -> Double {
            let e = gunes(j + t / 24).egim
            return aci(-derece(atan(1 / (1 + dtan(abs(enlem - e))))), t, once: false)
        }
        var t: [Double] = [5, 6, 12, 13, 18, 18]
        for _ in 0..<2 {
            t = [aci(18, t[0], once: true), aci(0.833, t[1], once: true), gunOrtasi(t[2]),
                 ikindi(t[3]), aci(0.833, t[4], once: false), aci(17, t[5], once: false)]
        }
        return (0..<6).map { Int(floor((t[$0] + dilim - boylam / 15) * 60 + 0.5)) + temkin[$0] }
    }
}

/// Günün beş hâli: manzara, soru ve hâl sırası buna göre değişir
enum Vakit: Int, CaseIterable {
    case gece, sabah, ogle, ikindi, aksam

    var ad: String { ["Gece", "Sabah", "Öğle", "İkindi", "Akşam"][rawValue] }

    /// Konum yoksa ortalama saatlerle
    static func hesap(_ dk: Int, _ vakitler: [Int]?) -> Vakit {
        let s = vakitler ?? [330, 420, 780, 960, 1110, 1200]
        if dk < s[0] || dk >= s[5] { return .gece }
        if dk < min(s[1] + 180, s[2]) { return .sabah }
        if dk < s[3] { return .ogle }
        if dk < s[4] - 25 { return .ikindi }
        return .aksam
    }

    static func dakika(_ d: Date = Date(), _ takvim: Calendar = .current) -> Int {
        takvim.component(.hour, from: d) * 60 + takvim.component(.minute, from: d)
    }

    /// İçinde bulunulan farz (0 sabah … 4 yatsı); güneşle öğle arasında yok
    static func farz(_ dk: Int, _ t: [Int]) -> Int? {
        if dk < t[0] || dk >= t[5] { return 4 }
        if dk < t[1] { return 0 }
        if dk < t[2] { return nil }
        if dk < t[3] { return 1 }
        if dk < t[4] { return 2 }
        return 3
    }

    /// "İkindiye 40 dk"
    static func siradaki(_ dk: Int, _ t: [Int]) -> String {
        let l = [(0, "İmsaka"), (2, "Öğleye"), (3, "İkindiye"), (4, "Akşama"), (5, "Yatsıya")]
        let (k, ad) = l.first { t[$0.0] > dk } ?? l[0]
        let d = ((t[k] - dk) % 1440 + 1440) % 1440
        if d < 60 { return "\(ad) \(d) dk" }
        return d % 60 == 0 ? "\(ad) \(d / 60) sa" : "\(ad) \(d / 60) sa \(d % 60) dk"
    }
}

struct Il: Hashable, Identifiable {
    let ad: String
    let enlem, boylam: Double
    var id: String { ad }

    /// İl merkezleri. Vakit hesabı için iki basamak yeter: fark yarım dakikanın altında kalır.
    static let hepsi: [Il] = """
    Adana 37.00 35.32;Adıyaman 37.76 38.28;Afyonkarahisar 38.76 30.54;Ağrı 39.72 43.05;Aksaray 38.37 34.03;Amasya 40.65 35.83;Ankara 39.93 32.86;Antalya 36.89 30.71;Ardahan 41.11 42.70;Artvin 41.18 41.82
    Aydın 37.85 27.84;Balıkesir 39.65 27.88;Bartın 41.64 32.34;Batman 37.89 41.13;Bayburt 40.26 40.23;Bilecik 40.14 29.98;Bingöl 38.88 40.50;Bitlis 38.40 42.11;Bolu 40.73 31.61;Burdur 37.72 30.29
    Bursa 40.18 29.06;Çanakkale 40.15 26.41;Çankırı 40.60 33.62;Çorum 40.55 34.95;Denizli 37.78 29.09;Diyarbakır 37.91 40.23;Düzce 40.84 31.16;Edirne 41.68 26.56;Elazığ 38.67 39.22;Erzincan 39.75 39.49
    Erzurum 39.90 41.27;Eskişehir 39.78 30.52;Gaziantep 37.07 37.38;Giresun 40.91 38.39;Gümüşhane 40.46 39.48;Hakkâri 37.57 43.74;Hatay 36.20 36.16;Iğdır 39.92 44.05;Isparta 37.76 30.55;İstanbul 41.01 28.98
    İzmir 38.42 27.14;Kahramanmaraş 37.58 36.93;Karabük 41.20 32.62;Karaman 37.18 33.22;Kars 40.60 43.10;Kastamonu 41.38 33.78;Kayseri 38.72 35.49;Kilis 36.72 37.12;Kırıkkale 39.85 33.51;Kırklareli 41.74 27.22
    Kırşehir 39.15 34.16;Kocaeli 40.77 29.92;Konya 37.87 32.48;Kütahya 39.42 29.98;Malatya 38.35 38.31;Manisa 38.61 27.43;Mardin 37.31 40.74;Mersin 36.80 34.63;Muğla 37.22 28.36;Muş 38.74 41.49
    Nevşehir 38.62 34.71;Niğde 37.97 34.68;Ordu 40.98 37.88;Osmaniye 37.07 36.25;Rize 41.02 40.52;Sakarya 40.77 30.40;Samsun 41.29 36.33;Siirt 37.93 41.94;Sinop 42.03 35.15;Sivas 39.75 37.02
    Şanlıurfa 37.17 38.79;Şırnak 37.52 42.46;Tekirdağ 40.98 27.51;Tokat 40.31 36.55;Trabzon 41.00 39.72;Tunceli 39.11 39.55;Uşak 38.68 29.41;Van 38.49 43.38;Yalova 40.65 29.27;Yozgat 39.82 34.81;Zonguldak 41.45 31.79
    """
    .split(whereSeparator: { $0 == ";" || $0 == "\n" })
    .map { let p = $0.split(separator: " "); return Il(ad: String(p[0]), enlem: Double(p[1])!, boylam: Double(p[2])!) }
}
