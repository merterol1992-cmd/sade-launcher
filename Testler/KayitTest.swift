import XCTest
@testable import SadeceTelefonDeneme

final class KayitTest: XCTestCase {
    private var depo: UserDefaults!
    private var kayit: Kayit!
    private let t0 = Date(timeIntervalSince1970: 1_800_000_000)

    override func setUp() {
        depo = UserDefaults(suiteName: "test")!
        depo.removePersistentDomain(forName: "test")
        kayit = Kayit(depo)
    }

    func testIzinSuresiDolunca() {
        kayit.izinVer(.instagram, saniye: 180, simdi: t0)
        XCTAssertTrue(kayit.izinVar(.instagram, simdi: t0.addingTimeInterval(179)))
        XCTAssertFalse(kayit.izinVar(.instagram, simdi: t0.addingTimeInterval(181)))
        XCTAssertFalse(kayit.izinVar(.youtube, simdi: t0))
    }

    func testDonguYakalanir() {
        kayit.yaz(.instagram, .dondu, simdi: t0)
        kayit.yaz(.instagram, .sessiz, simdi: t0.addingTimeInterval(1))
        XCTAssertEqual(kayit.donguSayisi, 0)
        kayit.yaz(.instagram, .tetik, simdi: t0.addingTimeInterval(2))
        XCTAssertEqual(kayit.donguSayisi, 1)
    }

    func testSureHesabi() {
        kayit.yaz(.instagram, .dondu, simdi: t0)
        kayit.yaz(.instagram, .sessiz, simdi: t0.addingTimeInterval(1))
        kayit.yaz(.instagram, .kapandi, simdi: t0.addingTimeInterval(120))
        kayit.yaz(.instagram, .kapandi, simdi: t0.addingTimeInterval(500))
        XCTAssertEqual(kayit.sure(.instagram), 120, accuracy: 0.01)
    }

    func testBeklerkenGecenSureSayilmaz() {
        kayit.yaz(.instagram, .tetik, simdi: t0)
        kayit.yaz(.instagram, .kapandi, simdi: t0.addingTimeInterval(1))
        XCTAssertEqual(kayit.sure(.instagram), 0)
    }
}
