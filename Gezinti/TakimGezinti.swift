import XCTest

/// Ana ekran satırlarının gerçekten açtığını ve araç takımının eklenebildiğini dener
final class TakimGezinti: XCTestCase {
    private let app = XCUIApplication()
    private let sb = XCUIApplication(bundleIdentifier: "com.apple.springboard")
    override func setUp() { continueAfterFailure = false }

    private func goruntu(_ ad: String) {
        let g = XCUIScreen.main.screenshot().image, w: CGFloat = 460
        let k = UIGraphicsImageRenderer(size: CGSize(width: w, height: w * g.size.height / g.size.width), format: { let f = UIGraphicsImageRendererFormat(); f.scale = 1; return f }()).image { _ in g.draw(in: CGRect(x: 0, y: 0, width: w, height: w * g.size.height / g.size.width)) }
        let b = k.jpegData(compressionQuality: 0.6)!.base64EncodedString(options: .lineLength76Characters)
        print("EKRAN \(ad)\n" + b.split(whereSeparator: \.isNewline).map { "EKB " + $0 }.joined(separator: "\n") + "\n")
    }

    private func agac() -> String {
        for l in sb.debugDescription.split(separator: "\n") where l.contains("label:") { print("AGAC " + l.trimmingCharacters(in: .whitespaces).prefix(170)) }
        goruntu("hata")
        return "ağaç günlükte"
    }

    private func link(_ s: String) { app.open(URL(string: "sadecetelefon://ac/" + s)!) }

    func testSatirUygulamayiAcar() {
        for (k, p) in [("mesajlar", "com.apple.MobileSMS"), ("takvim", "com.apple.mobilecal"), ("harita", "com.apple.Maps"), ("fotograf", "com.apple.mobileslideshow"), ("animsatici", "com.apple.reminders"), ("dosyalar", "com.apple.DocumentsApp")] {
            let o = XCUIApplication(bundleIdentifier: p)
            link(k)
            // iOS ilk seferde "Sadece Telefon ... açmak istiyor" diye sorar
            let izin = sb.buttons["Open"].firstMatch
            let soruldu = izin.waitForExistence(timeout: 8)
            goruntu("acilis_" + k)
            if soruldu { izin.tap() }
            let v = o.wait(for: .runningForeground, timeout: 20)
            print("SORU \(k): \(soruldu)")
            print("ACILIS \(k): \(v)")
            if k == "mesajlar" || k == "takvim" { XCTAssertTrue(v, "\(k) açılmalı") }
            o.terminate()
        }
    }

    func testDikkatDagitanBekletir() {
        link("instagram")
        XCTAssertTrue(app.staticTexts["Ne için açıyorsun?"].waitForExistence(timeout: 20))
        app.buttons["Vazgeçtim"].tap()
        XCTAssertFalse(app.staticTexts["Ne için açıyorsun?"].waitForExistence(timeout: 2))
    }

    func testYukluOlmayanSoylenir() {
        link("spotify")
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS 'yüklü olmayabilir'")).firstMatch.waitForExistence(timeout: 20))
        app.buttons["Kapat"].tap()
    }

    /// GitHub'ın Intel makinesinde "Ekle"den sonra simülatörün ana ekranı yeniden başlıyor (27 Aralık 2026).
    /// TEST_RUNNER_TAKIM=1 ile, tercihen Apple işlemcili Mac'te koşulur.
    func testTakimEklenirVeCalisir() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.environment["TAKIM"] == "1", "yalnız istenince")
        app.launchArguments = ["-ekran", "ana", "-saat", "14:10"]
        app.launch()
        XCUIDevice.shared.press(.home)
        sleep(2)
        sb.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72)).press(forDuration: 2.5)
        // yavaş makinede düzenleme modu beklerken kapanıyor: araya iş sokulmaz
        let duzenle = sb.buttons["Edit"].firstMatch
        XCTAssertTrue(duzenle.waitForExistence(timeout: 6), agac())
        duzenle.tap()
        let ekle = sb.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[c] 'Add Widget'")).firstMatch
        XCTAssertTrue(ekle.waitForExistence(timeout: 8), agac())
        ekle.tap()
        let ara = sb.searchFields.firstMatch
        XCTAssertTrue(ara.waitForExistence(timeout: 10), agac())
        ara.tap(); ara.typeText("Sadece")
        sleep(3)
        let sonuc = sb.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Sadece Telefon' AND elementType IN {9, 75, 48}")).firstMatch
        XCTAssertTrue(sonuc.waitForExistence(timeout: 8), agac())
        sonuc.tap()
        sleep(3)
        let koy = sb.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'Add Widget'")).firstMatch
        XCTAssertTrue(koy.waitForExistence(timeout: 8), agac())
        koy.tap()
        sleep(3)
        XCUIDevice.shared.press(.home)
        sleep(6)
        let satir = sb.descendants(matching: .any).matching(NSPredicate(format: "label == 'Takvim'")).firstMatch
        // araç takımı, eklemenin başladığı sayfada durur
        for _ in 0..<4 where !(satir.waitForExistence(timeout: 8) && satir.isHittable) { sb.swipeLeft(); sleep(2) }
        goruntu("takim4")
        XCTAssertTrue(satir.exists && satir.isHittable, agac())
        satir.tap()
        XCTAssertTrue(XCUIApplication(bundleIdentifier: "com.apple.mobilecal").wait(for: .runningForeground, timeout: 25), "araç takımındaki satır Takvim'i açmalı")
    }
}
