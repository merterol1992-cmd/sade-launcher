import SwiftUI

enum Renk {
    static let yazi = Color(0xf6efe2)
    static let soluk = Color(0xd3cdbf)
    static let altin = Color(0xf0c987)
    static let koyu = Color(0x21170a)
    static let cizgi = Color(0xf6efe2, 0.22)
    static let kenar = Color(0xf6efe2, 0.44)
    static let kart = Color(0x0a161e, 0.5)
}

extension View {
    /// Telefonun yazı boyutu ayarıyla büyüyen yazı
    func yazi(_ boy: CGFloat, _ renk: Color = Renk.yazi, serif: Bool = false, kalin: Bool = false) -> some View {
        modifier(YaziBoyu(boy: boy, renk: renk, serif: serif, kalin: kalin))
    }
}

private struct YaziBoyu: ViewModifier {
    @ScaledMetric(relativeTo: .body) private var olcek: CGFloat = 1
    let boy: CGFloat
    let renk: Color
    let serif, kalin: Bool
    func body(content: Content) -> some View {
        content.font(.system(size: boy * olcek, weight: kalin ? .semibold : .regular, design: serif ? .serif : .default)).foregroundStyle(renk)
    }
}

/// Harekeli Arapça: uygulamanın kendi mushaf yazısıyla. Uzun metin küçülür.
struct Arapca: View {
    let metin: String
    var enBuyuk: CGFloat = 28
    var ortada = false
    @ScaledMetric(relativeTo: .body) private var olcek: CGFloat = 1

    private var boy: CGFloat {
        let n = metin.unicodeScalars.filter { $0.properties.isAlphabetic && !$0.properties.isDiacritic }.count
        if n > 70 { return min(21, enBuyuk) }
        if n > 40 { return min(23, enBuyuk) }
        return n > 26 ? min(25, enBuyuk) : enBuyuk
    }

    var body: some View {
        Text(metin)
            .font(.custom("AmiriQuran-Regular", fixedSize: boy * olcek))
            .foregroundStyle(Renk.yazi)
            .multilineTextAlignment(ortada ? .center : .leading)
            .lineSpacing(2)
            .frame(maxWidth: .infinity, alignment: ortada ? .center : .leading)
            .environment(\.layoutDirection, .rightToLeft)
            .environment(\.locale, Locale(identifier: "ar"))
            .fixedSize(horizontal: false, vertical: true)
    }
}

/// Ana iş düğmesi (dolu) ya da ince kenarlı düğme
struct Dugme: View {
    let ad: String
    var dolu = false
    let is_: () -> Void

    var body: some View {
        Button(action: is_) {
            Text(ad)
                .yazi(17, dolu ? Renk.koyu : Renk.yazi, kalin: dolu)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 20)
                .padding(.vertical, 14)
                .frame(maxWidth: .infinity, minHeight: 52)
                .background(dolu ? Renk.altin : .clear, in: .capsule)
                .overlay { if !dolu { Capsule().strokeBorder(Renk.cizgi) } }
                .contentShape(.capsule)
        }
        .buttonStyle(.plain)
    }
}

/// Yalnız yazı: ikinci derecedeki iş
struct SessizDugme: View {
    let ad: String
    let is_: () -> Void

    var body: some View {
        Button(action: is_) {
            Text(ad).yazi(15.5, Renk.soluk).multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 48).contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}
