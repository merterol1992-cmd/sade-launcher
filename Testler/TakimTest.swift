import XCTest
@testable import SadeceTelefonDeneme

@MainActor
final class TakimTest: XCTestCase {
    private var t = Calendar(identifier: .gregorian)
    private let yer = (enlem: 41.01, boylam: 28.98)

    override func setUp() async throws { t.timeZone = TimeZone(identifier: "Europe/Istanbul")! }
    private func an(_ g: Int, _ s: Int, _ d: Int, _ sn: Int = 0) -> Date { t.date(from: DateComponents(year: 2026, month: 12, day: g, hour: s, minute: d, second: sn))! }

    func testDakikaDakikaSaat() {
        let l = Cizelge.uret(an(26, 14, 10, 37), kisayollar: Kisayol.ilk, ayar: TakimAyari(), yer: yer, takvim: t)
        XCTAssertEqual(l[0].date, an(26, 14, 10), "tam dakikaya oturur")
        XCTAssertEqual(l[0].siradaki, .init(ad: "İkindi", zaman: an(26, 15, 28)))
        XCTAssertEqual(l[0].kalan, "1 sa 18 dk")
        XCTAssertEqual(l[78].siradaki?.ad, "Akşam", "vakit girince sıradakine geçer")
        for i in 1..<Cizelge.dakika { XCTAssertEqual(l[i].date.timeIntervalSince(l[i - 1].date), 60) }
    }

    /// iOS yenilemeyi geciktirirse yanlış saat durmamalı
    func testYenilemeGelmezseYanlisSaatKalmaz() {
        let l = Cizelge.uret(an(26, 14, 10), kisayollar: [], ayar: TakimAyari(), yer: yer, takvim: t), gec = l.dropFirst(Cizelge.dakika)
        XCTAssertFalse(gec.isEmpty)
        XCTAssertTrue(gec.allSatisfy { !$0.taze && $0.kalan == nil })
        XCTAssertTrue(zip(l, l.dropFirst()).allSatisfy { $0.date < $1.date })
        XCTAssertGreaterThan(l.last!.date, an(27, 12, 0))
        for a in gec { XCTAssertEqual(a.siradaki, Cizelge.siradaki(a.date, yer, t)) }
    }

    func testGeceYarisindanSonraErtesiGun() {
        XCTAssertEqual(Cizelge.siradaki(an(26, 23, 0), yer, t)?.ad, "İmsak")
        XCTAssertEqual(t.component(.day, from: Cizelge.siradaki(an(26, 23, 0), yer, t)!.zaman), 27)
        XCTAssertNil(Cizelge.siradaki(an(26, 23, 0), nil, t))
    }

    func testYonlendirme() {
        let ozel = Kisayol.kestirme("Banka & İşler")!, kisi = Kisayol.kisi("Annem", "+90 (555) 111 22 33")!
        let l = Kisayol.ilk + [ozel, kisi]
        func k(_ s: String, izin: Bool = false) -> Yonlendirici.Karar { Yonlendirici.karar(URL(string: s)!, l) { _ in izin } }
        XCTAssertEqual(k("sadecetelefon://ac/yolum"), .sayfa("yolum"))
        XCTAssertEqual(k("sadecetelefon://ac/instagram"), .beklet(.instagram), "dikkat dağıtan önce bekletir")
        if case .ac(let a) = k("sadecetelefon://ac/instagram", izin: true) { XCTAssertEqual(a.adres, "instagram://") } else { XCTFail("izin varken doğrudan açılmalı") }
        XCTAssertEqual(k("sadecetelefon://ac/olmayan"), .yok)
        XCTAssertEqual(k("baska://ac/yolum"), .yok)
        for s in l where s.tur != .sayfa { XCTAssertEqual(Yonlendirici.karar(s.gecis, l) { _ in true }, .ac(s), s.ad) }
        XCTAssertEqual(kisi.adres, "tel:+905551112233")
        XCTAssertNil(Kisayol.kisi("Annem", "yok"))
    }

    func testKatalog() {
        XCTAssertEqual(Set(Kisayol.katalog.map(\.id)).count, Kisayol.katalog.count)
        for k in Kisayol.katalog where k.tur != .sayfa { XCTAssertNotNil(URL(string: k.adres)?.scheme, k.ad) }
        for h in Hedef.allCases { XCTAssertTrue(Kisayol.katalog.contains { $0.id == h.rawValue }, h.ad) }
        XCTAssertEqual(Kisayol.ilk.count, 6)
    }

    func testKayitPaylasilir() {
        let d = UserDefaults(suiteName: "takim")!
        d.removePersistentDomain(forName: "takim")
        let p = Paylasim(d)
        XCTAssertEqual(p.kisayollar, Kisayol.ilk)
        p.kisayollar = [Kisayol.ilk[1]]
        p.yer = yer
        XCTAssertEqual(Paylasim(d).kisayollar.map(\.id), ["whatsapp"])
        XCTAssertEqual(Paylasim(d).yer?.enlem, 41.01)
    }
}
