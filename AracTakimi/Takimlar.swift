import SwiftUI
import WidgetKit

struct Giris: TimelineEntry {
    let an: TakimAni
    var date: Date { an.date }
}

struct Saglayici: TimelineProvider {
    private func uret(_ d: Date = Date()) -> [Giris] {
        let p = Paylasim.ortak
        return Cizelge.uret(d, kisayollar: p.kisayollar, ayar: p.ayar, yer: p.yer).map(Giris.init)
    }
    func placeholder(in context: Context) -> Giris { uret()[0] }
    func getSnapshot(in context: Context, completion: @escaping (Giris) -> Void) { completion(uret()[0]) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<Giris>) -> Void) {
        // çizelge bitmeden yarım saat önce yenisi istenir
        completion(Timeline(entries: uret(), policy: .after(Date().addingTimeInterval(Double(Cizelge.dakika - 30) * 60))))
    }
}

struct UygulamalarTakimi: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "uygulamalar", provider: Saglayici()) { g in UygulamalarIci(an: g.an) }
            .configurationDisplayName("Ana ekranım")
            .description("Yalnız seçtiğin uygulamalar, yazıyla.")
            .supportedFamilies([.systemLarge, .systemMedium])
    }
}

private struct UygulamalarIci: View {
    @Environment(\.widgetFamily) private var aile
    let an: TakimAni
    var body: some View {
        TakimGorunumu(an: an, boy: aile == .systemMedium ? .orta : .buyuk)
            .widgetURL(URL(string: "sadecetelefon://ac/yolum"))
            .containerBackground(.black, for: .widget)
    }
}

struct VakitTakimi: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "vakit", provider: Saglayici()) { g in VakitIci(an: g.an) }
            .configurationDisplayName("Sıradaki vakit")
            .description("Namaz vaktine kalan süre.")
            .supportedFamilies([.systemSmall, .accessoryRectangular, .accessoryCircular, .accessoryInline])
    }
}

private struct VakitIci: View {
    @Environment(\.widgetFamily) private var aile
    let an: TakimAni
    private var saat: String { an.siradaki?.zaman.formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute().locale(Locale(identifier: "tr_TR"))) ?? "" }

    var body: some View {
        ic.widgetURL(URL(string: "sadecetelefon://ac/yolum")).containerBackground(.black, for: .widget)
    }

    @ViewBuilder private var ic: some View {
        if let s = an.siradaki {
            switch aile {
            case .accessoryInline: Text("\(s.ad) \(saat)")
            case .accessoryCircular:
                VStack(spacing: 0) { Text(s.ad).font(.system(size: 12)); Text(saat).font(.system(size: 16, weight: .medium)).monospacedDigit() }.minimumScaleFactor(0.7)
            case .accessoryRectangular:
                VStack(alignment: .leading) { Text("\(s.ad) \(saat)").font(.headline); if let k = an.kalan { Text(k + " kaldı").font(.subheadline) } }.frame(maxWidth: .infinity, alignment: .leading)
            default:
                VStack(alignment: .leading, spacing: 2) {
                    Text(s.ad).font(.system(size: 17)).foregroundStyle(.secondary)
                    Text(saat).font(.system(size: 40, weight: .light)).monospacedDigit().minimumScaleFactor(0.7)
                    if let k = an.kalan { Text(k + " kaldı").font(.system(size: 14)).foregroundStyle(.secondary) }
                }
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            }
        } else if aile == .accessoryInline { Text("Yerini seç") } else {
            Text("Vakit için uygulamada yerini seç").font(.system(size: 14)).minimumScaleFactor(0.6)
        }
    }
}

@main
struct Takimlar: WidgetBundle {
    var body: some Widget {
        UygulamalarTakimi()
        VakitTakimi()
    }
}
