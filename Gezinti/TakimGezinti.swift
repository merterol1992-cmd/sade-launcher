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

    private func link(_ s: String) { app.open(URL(string: "sadecetelefon://ac/" + s)!) }

    func testSatirUygulamayiAcar() {
        for (k, p) in [("mesajlar", "com.apple.MobileSMS"), ("takvim", "com.apple.mobilecal"), ("harita", "com.apple.Maps"), ("fotograf", "com.apple.mobileslideshow"), ("animsatici", "com.apple.reminders"), ("dosyalar", "com.apple.DocumentsApp")] {
            let o = XCUIApplication(bundleIdentifier: p)
            link(k)
            let v = o.wait(for: .runningForeground, timeout: 25)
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

    func testTakimEklenirVeCalisir() {
        app.launchArguments = ["-ekran", "ana", "-saat", "14:10"]
        app.launch()
        XCUIDevice.shared.press(.home)
        sleep(2)
        sb.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72)).press(forDuration: 2.5)
        sleep(1)
        goruntu("takim1")
        if sb.buttons["Edit"].waitForExistence(timeout: 5) { sb.buttons["Edit"].tap() }
        let ekle = sb.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'Add Widget'")).firstMatch
        XCTAssertTrue(ekle.waitForExistence(timeout: 8), sb.debugDescription)
        ekle.tap()
        let ara = sb.searchFields.firstMatch
        XCTAssertTrue(ara.waitForExistence(timeout: 10), sb.debugDescription)
        ara.tap(); ara.typeText("Sadece")
        sleep(3)
        goruntu("takim2")
        let sonuc = sb.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Sadece Telefon' AND elementType IN {9, 75, 48}")).firstMatch
        XCTAssertTrue(sonuc.waitForExistence(timeout: 8), sb.debugDescription)
        sonuc.tap()
        sleep(4)
        goruntu("takim3")
        let koy = sb.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'Add Widget'")).firstMatch
        XCTAssertTrue(koy.waitForExistence(timeout: 8), sb.debugDescription)
        koy.tap()
        sleep(3)
        XCUIDevice.shared.press(.home)
        sleep(4)
        goruntu("takim4")
        let satir = sb.descendants(matching: .any).matching(NSPredicate(format: "label == 'Takvim'")).firstMatch
        XCTAssertTrue(satir.waitForExistence(timeout: 10), sb.debugDescription)
        satir.tap()
        XCTAssertTrue(XCUIApplication(bundleIdentifier: "com.apple.mobilecal").wait(for: .runningForeground, timeout: 25), "araç takımındaki satır Takvim'i açmalı")
    }
}
