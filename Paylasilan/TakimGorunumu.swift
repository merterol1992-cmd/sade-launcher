import SwiftUI

/// Araç takımının çizimi. Uygulamadaki önizleme de aynısını kullanır.
struct TakimGorunumu: View {
    enum Boy { case buyuk, orta }
    let an: TakimAni
    let boy: Boy

    private static let yazi = Color(red: 246 / 255, green: 239 / 255, blue: 226 / 255)
    private static let soluk = Color(red: 176 / 255, green: 171 / 255, blue: 160 / 255)
    private static let tr = Locale(identifier: "tr_TR")

    var body: some View {
        switch boy {
        case .buyuk:
            VStack(alignment: yon, spacing: 0) {
                ust(48)
                Spacer(minLength: 6)
                liste(8)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: an.ayar.ortada ? .center : .leading)
        case .orta:
            HStack(alignment: .center, spacing: 16) {
                VStack(alignment: .leading, spacing: 0) { ust(40) }.frame(maxWidth: .infinity, alignment: .leading)
                liste(4).frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxHeight: .infinity)
        }
    }

    private var yon: HorizontalAlignment { an.ayar.ortada && boy == .buyuk ? .center : .leading }

    @ViewBuilder private func ust(_ p: CGFloat) -> some View {
        if an.ayar.saat, an.taze {
            Text(an.date.formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute().locale(Self.tr)))
                .font(.system(size: p, weight: .light)).monospacedDigit().foregroundStyle(Self.yazi)
        }
        Text(an.date.formatted(.dateTime.day().month(.wide).weekday(.wide).locale(Self.tr)))
            .font(.system(size: 14)).foregroundStyle(Self.soluk)
        if let s = an.siradaki {
            Text("\(s.ad) \(s.zaman.formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute().locale(Self.tr)))" + (an.kalan.map { "  ·  " + $0 } ?? ""))
                .font(.system(size: 14)).foregroundStyle(Self.soluk).padding(.top, 2)
        }
    }

    private func liste(_ n: Int) -> some View {
        let l = an.kisayollar.prefix(n), p: CGFloat = boy == .orta ? 19 : l.count > 6 ? 21 : 24
        return VStack(alignment: yon, spacing: 0) {
            ForEach(l) { k in
                Link(destination: k.gecis) {
                    Text(k.ad).font(.system(size: p)).foregroundStyle(Self.yazi).lineLimit(1).minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity, maxHeight: boy == .orta ? 34 : 44, alignment: an.ayar.ortada && boy == .buyuk ? .center : .leading)
                        .contentShape(.rect)
                }
            }
        }
    }
}
