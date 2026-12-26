import XCTest

/// Uygulamayı gerçekten dokunarak gezer
final class YolumGezinti: XCTestCase {
    private var app: XCUIApplication!

    override func setUp() { continueAfterFailure = false }

    private func ac(_ a: String...) {
        app = XCUIApplication()
        app.launchArguments = a
        app.launch()
    }

    private func bekle(_ e: XCUIElement, _ sn: TimeInterval = 12, not: String = "", satir: UInt = #line) {
        XCTAssertTrue(e.waitForExistence(timeout: sn), not.isEmpty ? "\(e)" : not, line: satir)
    }
    private func yazi(_ s: String) -> XCUIElement { app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", s)).firstMatch }
    private func dugme(_ s: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", s)).firstMatch }

    func testKapidanHaleVeGeriye() {
        ac("-ekran", "kapi", "-saat", "16:30", "-gun", "10")
        bekle(yazi("meâlen"))
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.7)).tap()
        let cark = app.buttons["Hâlin"]
        bekle(cark, not: "karşılayan ayete dokununca çark gelmeli")
        let ilk = cark.value as? String
        cark.swipeUp(velocity: .slow)
        sleep(1)
        XCTAssertNotEqual(cark.value as? String, ilk, "kaydırınca çark dönmeli")
        let secili = cark.value as! String
        cark.tap()
        bekle(app.staticTexts[secili], not: "ortadaki hâl açılmalı")
        dugme("Hadis").tap()
        bekle(yazi("“"))
        dugme("Bu hâlin zikri").tap()
        bekle(dugme("Geri"))
        dugme("Geri").tap()
        bekle(dugme("Bu hâlin duası"))
        dugme("Geri").tap()
        bekle(dugme("Otur"), not: "bahçeye dönmeli")
        XCTAssertFalse(app.buttons["Hâlin"].exists, "aynı vakitte bir daha sorulmaz")
    }

    func testNamazIsaretiVeGeriAl() {
        ac("-ekran", "ana", "-saat", "16:30", "-gun", "10")
        bekle(yazi("İkindiyi kıldın mı?"))
        dugme("Kıldım").tap()
        bekle(yazi("Allah kabul etsin."))
        dugme("Geri al").tap()
        bekle(yazi("İkindiyi kıldın mı?"))
    }

    func testOturZikirDuaSon() {
        ac("-ekran", "ana", "-saat", "14:10")
        bekle(dugme("Otur")); dugme("Otur").tap()
        bekle(app.buttons["5 dakika"]); app.buttons["5 dakika"].tap()
        for i in 0..<3 {
            let alan = app.buttons.matching(NSPredicate(format: "label CONTAINS 'söyledikçe dokun'")).firstMatch
            bekle(alan); alan.tap(); alan.tap()
            dugme(i < 2 ? "Sonrakine geç" : "Duaya geç").tap()
            sleep(1)
        }
        bekle(yazi("Şimdi kendi duan."))
        dugme("Âmin").tap()
        bekle(dugme("Bahçeye dön")); dugme("Bahçeye dön").tap()
        bekle(dugme("Düşün"))
    }

    func testYazSaklaSil() {
        ac("-ekran", "yaz", "-saat", "18:00", "-kilitsiz", "1")
        let alan = app.descendants(matching: .any).matching(NSPredicate(format: "elementType IN {49, 52}")).firstMatch
        bekle(alan); alan.tap()
        let metin = "deneme \(Int.random(in: 1000...9999))"
        alan.typeText(metin)
        dugme("Sakla").tap()
        bekle(dugme("Yaz")); dugme("Yaz").tap()
        bekle(dugme("Yazdıklarım")); dugme("Yazdıklarım").tap()
        let v = yazi(metin).waitForExistence(timeout: 12)
        if !v { print("AGAC \(app.debugDescription)") }
        XCTAssertTrue(v, "saklanan yazı listede olmalı")
        app.buttons["Bu yazıyı sil"].firstMatch.tap()
        bekle(app.buttons["Sil"]); app.buttons["Sil"].tap()
        sleep(1)
        XCTAssertFalse(yazi(metin).exists)
    }

    /// Kilit açılmadan yazılar görünmemeli
    func testYazilarKilitliAcilir() {
        ac("-ekran", "yazdiklarim", "-saat", "18:00")
        sleep(6)
        print("KILIT uygulama: \(app.debugDescription)")
        print("KILIT sistem: \(XCUIApplication(bundleIdentifier: "com.apple.springboard").debugDescription)")
        XCTAssertTrue(dugme("Kilidi aç").exists || app.state != .runningForeground, "telefonun kilidi sorulmalı")
        XCTAssertFalse(app.buttons["Bu yazıyı sil"].exists)
    }

    func testAyardanYerSec() {
        ac("-ekran", "ayar", "-saat", "14:10")
        bekle(dugme("Bulunduğun yer")); dugme("Bulunduğun yer").tap()
        let ara = app.searchFields.firstMatch
        bekle(ara); ara.tap(); ara.typeText("konya")
        bekle(dugme("Konya")); dugme("Konya").tap()
        bekle(yazi("Konya"))
        app.swipeUp()
        bekle(dugme("Bekleme denemesi")); dugme("Bekleme denemesi").tap()
        bekle(yazi("Araya girdi"))
        dugme("‹ Geri").tap()
        bekle(dugme("Otur"))
    }

    func testDokunmayincaYazilarCekilir() {
        ac("-saat", "14:10", "-gun", "45", "-kapiModu", "0")
        let geri = app.buttons["Yazıları geri getir"]
        bekle(geri, 45, not: "ayet kendiliğinden geçmeli, sonra yazılar çekilmeli")
        geri.tap()
        bekle(dugme("Otur"))
    }
}
