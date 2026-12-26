import XCTest
@testable import SadeceTelefonDeneme

@MainActor
final class YolumTest: XCTestCase {
    private var depo: UserDefaults!
    private var klasor: URL!
    private var defter: Defter!
    private var saat = Date()

    override func setUp() async throws {
        depo = UserDefaults(suiteName: "yolum")!
        depo.removePersistentDomain(forName: "yolum")
        klasor = URL.temporaryDirectory.appending(path: UUID().uuidString)
        defter = Defter(depo, klasor: klasor)
        defter.simdi = { [unowned self] in self.saat }
        saat = gun(2026, 12, 26, 12)
    }

    private func gun(_ y: Int, _ a: Int, _ g: Int, _ s: Int = 12, _ d: Int = 0) -> Date {
        Calendar.current.date(from: DateComponents(year: y, month: a, day: g, hour: s, minute: d))!
    }

    /// Kıyas değerleri Android'deki hesabın aynısından
    func testNamazVakitleriAndroidleAyni() {
        var t = Calendar(identifier: .gregorian)
        t.timeZone = TimeZone(identifier: "Europe/Istanbul")!
        func v(_ y: Int, _ a: Int, _ g: Int, _ e: Double, _ b: Double) -> [Int] {
            NamazVakti.hesapla(t.date(from: DateComponents(year: y, month: a, day: g, hour: 9))!, enlem: e, boylam: b, takvim: t)
        }
        XCTAssertEqual(v(2026, 12, 26, 41.01, 28.98), [408, 501, 790, 928, 1069, 1155])
        XCTAssertEqual(v(2027, 6, 21, 37.87, 32.48), [213, 321, 777, 1010, 1223, 1323])
        XCTAssertEqual(v(2027, 2, 8, 39.93, 32.86), [378, 463, 788, 956, 1103, 1182])
    }

    func testVakitler() {
        let t = [409, 501, 791, 938, 1061, 1149]
        XCTAssertEqual([60, 420, 800, 950, 1070, 1200].map { Vakit.hesap($0, t) }, [.gece, .sabah, .ogle, .ikindi, .aksam, .gece])
        XCTAssertEqual([100, 450, 600, 800, 1000, 1100, 1300].map { Vakit.farz($0, t) }, [4, 0, nil, 1, 2, 3, 4])
        XCTAssertEqual(Vakit.siradaki(898, t), "İkindiye 40 dk")
        XCTAssertEqual(Vakit.siradaki(1200, t), "İmsaka 10 sa 49 dk")
    }

    func testIller() {
        XCTAssertEqual(Il.hepsi.count, 81)
        XCTAssertEqual(Set(Il.hepsi.map(\.ad)).count, 81)
        for i in Il.hepsi { XCTAssertTrue((35.8...42.2).contains(i.enlem) && (25.6...44.9).contains(i.boylam), i.ad) }
    }

    func testIcerik() {
        let c = Icerik.ortak
        XCTAssertGreaterThanOrEqual(c.kapi.count + c.gecen.count, 35)
        for v in Vakit.allCases { XCTAssertEqual(Set(c.haller(v).map(\.k)).count, c.hal.count) }
        for h in c.hal {
            XCTAssertNotNil(c.zikir(h.zikir), h.ad)
            XCTAssertFalse(h.dua.isEmpty, h.ad)
            XCTAssertTrue(h.hadis.allSatisfy { !$0.kaynak.isEmpty } && h.dua.allSatisfy { !$0.kaynak.isEmpty && !$0.ar.isEmpty }, h.ad)
        }
        for t in c.tefekkur { XCTAssertTrue(t.ayet != nil || t.hadis != nil, t.ad) }
        for z in defter.zikirler { XCTAssertNotNil(c.zikir(z.ad), z.ad) }
        XCTAssertNotNil(UIFont(name: "AmiriQuran-Regular", size: 20), "mushaf yazısı yüklenmeli")
    }

    func testGunImsaklaDoner() {
        saat = gun(2026, 12, 26, 3)
        XCTAssertEqual(defter.gunAnahtari(), "20261225")
        saat = gun(2026, 12, 26, 5)
        XCTAssertEqual(defter.gunAnahtari(), "20261226")
        defter.yerSec("İstanbul", 41.01, 28.98)
        let imsak = defter.vakitler()![0]
        saat = gun(2026, 12, 26, 0, imsak - 1)
        XCTAssertEqual(defter.gunAnahtari(), "20261225", "imsaktan bir dakika önce")
        saat = gun(2026, 12, 26, 0, imsak)
        XCTAssertEqual(defter.gunAnahtari(), "20261226")
    }

    func testBahceBuyurSolmaz() {
        defter.isle { $0.dua = true }
        XCTAssertEqual(defter.doluGun, 0, "bugün henüz sayılmaz")
        saat = gun(2026, 12, 27)
        XCTAssertEqual(defter.doluGun, 1)
        saat = gun(2027, 3, 1)
        XCTAssertEqual(defter.doluGun, 1, "kaçan gün eksiltmez")
        defter.isle { $0.namaz = [0, 1]; $0.zikir["Salavat"] = 3 }
        XCTAssertEqual(defter.bugun.cicek, 3)
        XCTAssertEqual(Defter(depo, klasor: klasor).gunler.count, 2, "kayıt kalıcı")
    }

    func testHalSorusuSikligi() {
        XCTAssertEqual(defter.halSor, .herVakit)
        XCTAssertTrue(defter.halSorulsun)
        defter.halSoruldu()
        XCTAssertFalse(defter.halSorulsun)
        saat = gun(2026, 12, 26, 17)
        XCTAssertTrue(defter.halSorulsun, "yeni vakitte yeniden")
        defter.halSor = .gundeBir
        XCTAssertFalse(defter.halSorulsun)
        saat = gun(2026, 12, 27)
        XCTAssertTrue(defter.halSorulsun)
        defter.halSor = .hic
        XCTAssertFalse(defter.halSorulsun)
    }

    func testAgirGunler() {
        for g in 20...23 { saat = gun(2026, 12, g); defter.isle { $0.hal = "uzgun" } }
        XCTAssertTrue(defter.agirGecti)
        saat = gun(2026, 12, 30)
        XCTAssertFalse(defter.agirGecti)
    }

    func testYazilar() {
        XCTAssertTrue(defter.sakla("bir", soru: ""))
        XCTAssertTrue(defter.sakla("iki", soru: "Soru?"))
        let d = Defter(depo, klasor: klasor)
        XCTAssertTrue(d.yazilariOku())
        XCTAssertEqual(d.yazilar.map(\.metin), ["bir", "iki"])
        d.sil(d.yazilar[0])
        XCTAssertTrue(defter.yazilariOku())
        XCTAssertEqual(defter.yazilar.map(\.metin), ["iki"])
    }

    func testBozukDosyaninUstuneYazilmaz() throws {
        try FileManager.default.createDirectory(at: klasor, withIntermediateDirectories: true)
        let f = klasor.appending(path: "yazilar.json")
        try Data("bozuk".utf8).write(to: f)
        XCTAssertFalse(defter.sakla("yeni", soru: ""))
        XCTAssertEqual(try Data(contentsOf: f), Data("bozuk".utf8))
    }
}
