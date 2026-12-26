import Foundation

struct Ayet: Codable, Hashable {
    let ar, meal, kaynak, aciklama: String
}

struct Hadis: Codable, Hashable {
    let metin, kaynak: String
}

struct Yapilacak: Codable, Hashable {
    let ad, iste: String
}

struct DuaMetni: Codable, Hashable {
    let ad, ar, okunus, anlam, kaynak: String
}

struct Zikir: Codable, Hashable {
    let ad, ar, anlam, kaynak, soyle: String
    let hedef: Int
}

struct Hal: Codable, Hashable, Identifiable {
    let k, ad: String
    let ayet: [Ayet]
    let hadis: [Hadis]
    let yap: [Yapilacak]
    let dua: [DuaMetni]
    let zikir: String
    var id: String { k }
}

struct Tefekkur: Codable, Hashable, Identifiable {
    let k, ad: String
    let soru: [String]
    let ayet: Ayet?
    let hadis: Hadis?
    var id: String { k }
}

struct DuaKonusu: Codable, Hashable, Identifiable {
    let ad, soz, okunus, anlam, kaynak: String
    let dua: [DuaMetni]
    var id: String { ad }
}

/// Bütün metinler Android kaynağından Araclar/icerik_uret.py ile üretilir, burada elle değiştirilmez.
struct Icerik: Codable {
    let kapi, gecen: [Ayet]
    let hal: [Hal]
    let soru, once: [[String]]
    let dusun: [String]
    let tefekkur: [Tefekkur]
    let konu: [DuaKonusu]
    let istihare: DuaMetni
    let zikirler: [Zikir]
    let sonra: [Hadis]
    let kart: [String]

    static let ortak: Icerik = {
        let u = Bundle.main.url(forResource: "icerik", withExtension: "json")!
        return try! JSONDecoder().decode(Icerik.self, from: Data(contentsOf: u))
    }()

    func hal(_ k: String) -> Hal? { hal.first { $0.k == k } }
    func zikir(_ ad: String) -> Zikir? { zikirler.first { $0.ad == ad } }

    /// O vaktin en olası hâlleri önce gelir
    func haller(_ v: Vakit) -> [Hal] {
        let o = once[v.rawValue]
        return o.compactMap(hal) + hal.filter { !o.contains($0.k) }
    }
}

extension Array {
    /// Sırayla döner: son elemandan sonra baştan başlar
    func sirayla(_ i: Int) -> Element { self[((i % count) + count) % count] }
}
