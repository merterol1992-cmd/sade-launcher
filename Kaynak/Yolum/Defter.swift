import Foundation
import WidgetKit

/// Bir günde yapılanlar. Sayı olarak hiçbir yerde gösterilmez, bahçede çiçek olur.
struct GunKaydi: Codable, Equatable {
    var namaz: Set<Int> = []
    var zikir: [String: Int] = [:]
    var dua = false
    var tefekkur = false
    var yazdi = false
    var hal = ""

    var cicek: Int { namaz.count + [zikir.values.contains { $0 > 0 }, dua, tefekkur, yazdi].filter { $0 }.count }
}

struct Yazi: Codable, Identifiable, Equatable {
    var id = UUID()
    let gun: Date
    let soru: String
    let metin: String
}

struct ZikirHedefi: Codable, Identifiable, Hashable {
    let ad: String
    var hedef: Int
    var id: String { ad }
}

/// Ahiret Yolum'un kaydı ve ayarları. Yalnız telefonda durur.
@MainActor
final class Defter: ObservableObject {
    static let ortak = Defter(.standard, klasor: URL.applicationSupportDirectory)

    enum HalSor: Int, CaseIterable, Identifiable {
        case herGiris, herVakit, gundeUc, gundeBir, hic
        var id: Int { rawValue }
        var ad: String { ["Sayfaya her girişte", "Her vakit bir kez", "Günde en çok üç kez", "Günde bir kez", "Hiç sorma"][rawValue] }
    }

    enum KapiModu: Int, CaseIterable, Identifiable {
        case herGiris, gundeBir, kapali
        var id: Int { rawValue }
        var ad: String { ["Sayfaya her girişte", "Günde bir kez", "Kapalı"][rawValue] }
    }

    private let depo: UserDefaults
    private let klasor: URL
    /// Testlerde saat ileri alınabilsin
    var simdi: () -> Date = { Date() }

    @Published private(set) var gunler: [String: GunKaydi] { didSet { yaz("gunler", gunler) } }
    @Published var zikirler: [ZikirHedefi] { didSet { yaz("zikirler", zikirler) } }
    @Published private(set) var yazilar: [Yazi] = []
    @Published var yerAdi: String { didSet { depo.set(yerAdi, forKey: "yerAdi") } }
    @Published private(set) var enlem: Double?
    @Published private(set) var boylam: Double?
    @Published var namazSor: Bool { didSet { depo.set(namazSor, forKey: "namazSor") } }
    @Published var yaziCekilsin: Bool { didSet { depo.set(yaziCekilsin, forKey: "yaziCekilsin") } }
    @Published var ayetGecsin: Bool { didSet { depo.set(ayetGecsin, forKey: "ayetGecsin") } }
    @Published var cicekler: Bool { didSet { depo.set(cicekler, forKey: "cicekler") } }
    @Published var halSor: HalSor { didSet { depo.set(halSor.rawValue, forKey: "halSor") } }
    @Published var kapiModu: KapiModu { didSet { depo.set(kapiModu.rawValue, forKey: "kapiModu") } }

    init(_ depo: UserDefaults, klasor: URL) {
        self.depo = depo
        self.klasor = klasor
        func oku<T: Decodable>(_ k: String, _ t: T.Type) -> T? { depo.data(forKey: k).flatMap { try? JSONDecoder().decode(t, from: $0) } }
        func acik(_ k: String) -> Bool { depo.object(forKey: k) == nil || depo.bool(forKey: k) }
        gunler = oku("gunler", [String: GunKaydi].self) ?? [:]
        zikirler = oku("zikirler", [ZikirHedefi].self) ?? ["Estağfirullah", "Sübhanallahi ve bihamdihî", "Salavat"].map { ZikirHedefi(ad: $0, hedef: 100) }
        yerAdi = depo.string(forKey: "yerAdi") ?? ""
        enlem = depo.object(forKey: "enlem") as? Double
        boylam = depo.object(forKey: "boylam") as? Double
        namazSor = acik("namazSor")
        yaziCekilsin = acik("yaziCekilsin")
        ayetGecsin = acik("ayetGecsin")
        cicekler = acik("cicekler")
        halSor = depo.object(forKey: "halSor") == nil ? .herVakit : HalSor(rawValue: depo.integer(forKey: "halSor")) ?? .herVakit
        kapiModu = KapiModu(rawValue: depo.integer(forKey: "kapiModu")) ?? .herGiris
    }

    private func yaz<T: Encodable>(_ k: String, _ v: T) {
        if let d = try? JSONEncoder().encode(v) { depo.set(d, forKey: k) }
    }

    // MARK: Yer ve vakit

    func yerSec(_ ad: String, _ e: Double, _ b: Double) {
        enlem = e; boylam = b; yerAdi = ad
        depo.set(e, forKey: "enlem"); depo.set(b, forKey: "boylam")
        guard depo == .standard else { return }     // testler araç takımını etkilemesin
        Paylasim.ortak.yer = (e, b)
        WidgetCenter.shared.reloadAllTimelines()
    }

    func vakitler(_ d: Date? = nil) -> [Int]? {
        guard let e = enlem, let b = boylam else { return nil }
        return NamazVakti.hesapla(d ?? simdi(), enlem: e, boylam: b)
    }

    var vakit: Vakit { Vakit.hesap(Vakit.dakika(simdi()), vakitler()) }
    var farz: Int? { vakitler().flatMap { Vakit.farz(Vakit.dakika(simdi()), $0) } }

    // MARK: Gün

    /// Gün imsakla döner; konum yoksa 04:00'te
    func gunAnahtari(_ once: Int = 0) -> String {
        let t = Calendar.current
        var d = simdi()
        if Vakit.dakika(d) < (vakitler(d)?[0] ?? 240) { d = t.date(byAdding: .day, value: -1, to: d)! }
        d = t.date(byAdding: .day, value: -once, to: d)!
        let b = t.dateComponents([.year, .month, .day], from: d)
        return String(format: "%04d%02d%02d", b.year!, b.month!, b.day!)
    }

    var bugun: GunKaydi { gunler[gunAnahtari()] ?? GunKaydi() }

    func isle(_ f: (inout GunKaydi) -> Void) {
        let k = gunAnahtari()
        var g = gunler[k] ?? GunKaydi()
        f(&g)
        gunler[k] = g
    }

    /// Bahçeyi besleyen günler: dolu geçen her gün sayılır, kaçan gün eksiltmez
    var doluGun: Int { let b = gunAnahtari(); return gunler.filter { $0.key != b && $0.value.cicek > 0 }.count }

    private static let agirlar: Set = ["daralmis", "huzursuz", "uzgun", "kaygili", "yalniz", "pisman"]
    /// Son yedi günün en az dördü ağır geçtiyse
    var agirGecti: Bool { (0..<7).filter { Self.agirlar.contains(gunler[gunAnahtari($0)]?.hal ?? "") }.count >= 4 }

    // MARK: Hâl sorusu ve karşılayan ayet

    private var sorulan: [Int] {
        let p = (depo.string(forKey: "halSorulan") ?? "").split(separator: "|")
        return p.count == 2 && p[0] == gunAnahtari() ? p[1].split(separator: ",").compactMap { Int($0) } : []
    }

    var halSorulsun: Bool {
        let l = sorulan, v = vakit.rawValue
        switch halSor {
        case .herGiris: return true
        case .herVakit: return !l.contains(v)
        case .gundeUc: return !l.contains(v) && l.count < 3
        case .gundeBir: return l.isEmpty
        case .hic: return false
        }
    }

    func halSoruldu() {
        let l = sorulan, v = vakit.rawValue
        if !l.contains(v) { depo.set("\(gunAnahtari())|\((l + [v]).map(String.init).joined(separator: ","))", forKey: "halSorulan") }
    }

    /// Her çağrıda bir artan sayaç: içerik sırayla gelsin
    func sira(_ k: String) -> Int {
        let n = depo.integer(forKey: "sira_" + k)
        depo.set((n + 1) % 100_000, forKey: "sira_" + k)
        return n
    }

    func kapiAcilsin() -> Bool {
        switch kapiModu {
        case .herGiris: return true
        case .gundeBir: return depo.string(forKey: "kapiGun") != gunAnahtari()
        case .kapali: return false
        }
    }

    func kapiAcildi() { depo.set(gunAnahtari(), forKey: "kapiGun") }

    // MARK: Yazılar

    private var yaziDosyasi: URL { klasor.appending(path: "yazilar.json") }

    /// Dosya var ama okunamıyorsa false: üstüne yazıp eskileri kaybetmeyelim
    @discardableResult
    func yazilariOku() -> Bool {
        guard FileManager.default.fileExists(atPath: yaziDosyasi.path) else { yazilar = []; return true }
        guard let d = try? Data(contentsOf: yaziDosyasi), let l = try? JSONDecoder().decode([Yazi].self, from: d) else { return false }
        yazilar = l
        return true
    }

    /// Dosya, telefon kilitliyken okunamayacak biçimde şifreli durur
    @discardableResult
    private func yazilariYaz(_ l: [Yazi]) -> Bool {
        do {
            try FileManager.default.createDirectory(at: klasor, withIntermediateDirectories: true)
            try JSONEncoder().encode(l).write(to: yaziDosyasi, options: [.atomic, .completeFileProtection])
            yazilar = l
            return true
        } catch { return false }
    }

    func sakla(_ metin: String, soru: String) -> Bool {
        guard yazilariOku(), yazilariYaz(yazilar + [Yazi(gun: simdi(), soru: soru, metin: metin)]) else { return false }
        isle { $0.yazdi = true }
        return true
    }

    func sil(_ y: Yazi) { yazilariYaz(yazilar.filter { $0.id != y.id }) }

    var taslak: String {
        get { depo.string(forKey: "taslak") ?? "" }
        set { depo.set(newValue, forKey: "taslak") }
    }

    #if DEBUG
    func tohumla(gun: Int, cicek: Int) {
        var l: [String: GunKaydi] = [:]
        if gun > 0 { for i in 1...gun { l[gunAnahtari(i)] = GunKaydi(dua: true) } }
        if cicek > 0 { l[gunAnahtari()] = GunKaydi(namaz: Set(0..<min(cicek, 5)), dua: cicek > 5, tefekkur: cicek > 6) }
        gunler = l
    }
    #endif
}
