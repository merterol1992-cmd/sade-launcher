import XCTest

/// Ekranın küçük bir görüntüsünü günlüğe yazar
func goruntu(_ ad: String) {
    let g = XCUIScreen.main.screenshot().image, w: CGFloat = 460
    let k = UIGraphicsImageRenderer(size: CGSize(width: w, height: w * g.size.height / g.size.width), format: { let f = UIGraphicsImageRendererFormat(); f.scale = 1; return f }()).image { _ in g.draw(in: CGRect(x: 0, y: 0, width: w, height: w * g.size.height / g.size.width)) }
    let b = k.jpegData(compressionQuality: 0.6)!.base64EncodedString(options: .lineLength76Characters)
    print("EKRAN \(ad)\n" + b.split(whereSeparator: \.isNewline).map { "EKB " + $0 }.joined(separator: "\n") + "\n")
}
