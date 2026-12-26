import SwiftUI

/// Dikey hâl çarkı: ortadaki seçilir, üstündekiler ve altındakiler siliktir. Döner, başı sonu yoktur.
struct Cark: View {
    let adlar: [String]
    let sec: (Int) -> Void
    @State private var yer = 0.0
    @State private var bas: Double?
    private static let ara: CGFloat = 52

    private var secili: Int { let n = adlar.count; return ((Int(yer.rounded()) % n) + n) % n }

    var body: some View {
        CarkCizimi(yer: yer, adlar: adlar, ara: Self.ara)
            .contentShape(.rect)
            .gesture(
                DragGesture(minimumDistance: 8)
                    .onChanged { d in
                        if bas == nil { bas = yer }
                        yer = bas! - d.translation.height / Self.ara
                    }
                    .onEnded { d in
                        let itme = min(3, max(-3, (d.translation.height - d.predictedEndTranslation.height) / Self.ara * 0.5))
                        withAnimation(.spring(duration: 0.4, bounce: 0.1)) { yer = (yer + itme).rounded() }
                        bas = nil
                    }
            )
            .onTapGesture { p in
                let f = ((p.y - 125) / Self.ara).rounded()
                if f == 0 { sec(secili) } else { withAnimation(.spring(duration: 0.35, bounce: 0)) { yer = yer.rounded() + min(2, max(-2, f)) } }
            }
            .frame(width: 270, height: 250)
            .sensoryFeedback(.selection, trigger: Int(yer.rounded()))
            .accessibilityElement()
            .accessibilityLabel("Hâlin")
            .accessibilityValue(adlar[secili])
            .accessibilityHint("Seçmek için çift dokun")
            .accessibilityAddTraits(.isButton)
            .accessibilityAdjustableAction { yer = yer.rounded() + ($0 == .increment ? 1 : -1) }
            .accessibilityAction { sec(secili) }
    }
}

private struct CarkCizimi: View, @preconcurrency Animatable {
    var yer: Double
    let adlar: [String]
    let ara: CGFloat
    var animatableData: Double { get { yer } set { yer = newValue } }

    var body: some View {
        let m = Int(yer.rounded())
        ZStack {
            Capsule().fill(Color(0x0c1a22, 0.3)).overlay(Capsule().strokeBorder(Renk.kenar)).frame(width: 254, height: ara * 1.24)
            ForEach(m - 2...m + 2, id: \.self) { i in
                let d = Double(i) - yer, u = abs(d), t = max(0, 1 - u), y = t * t * (3 - 2 * t)
                Text(adlar[((i % adlar.count) + adlar.count) % adlar.count])
                    .font(.system(size: 20 + 14 * y, design: .serif))
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .foregroundStyle(Renk.yazi)
                    .opacity(u <= 1 ? 1 - 0.45 * u : max(0, 0.55 - 0.42 * (u - 1)))
                    .frame(width: 240)
                    .offset(y: d * ara * (1 + 0.12 * t))
            }
        }
        .frame(width: 270, height: 250)
        .shadow(color: .black.opacity(0.35), radius: 5)
    }
}
