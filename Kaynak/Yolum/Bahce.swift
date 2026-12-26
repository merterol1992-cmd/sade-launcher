import SwiftUI

extension Color {
    init(_ h: UInt32, _ a: Double = 1) {
        self.init(.sRGB, red: Double(h >> 16 & 255) / 255, green: Double(h >> 8 & 255) / 255, blue: Double(h & 255) / 255, opacity: a)
    }
}

/// Bir vaktin renkleri: gök, dağlar, yol, ışık ve ışığın yeri
struct Manzara {
    let gok, dag, yol: [UInt32]
    let isik: UInt32
    let ax, ay, ar: CGFloat

    static func of(_ v: Vakit) -> Manzara { hepsi[v.rawValue] }
    private static let hepsi = [
        Manzara(gok: [0x0a1530, 0x1b3152, 0x4a5a74], dag: [0x2b4058, 0x1d3245, 0x142a34], yol: [0x8fa3b0, 0x4c6470], isik: 0xf3dfae, ax: 334, ay: 366, ar: 15),
        Manzara(gok: [0x24416b, 0x8a6a86, 0xf0b183], dag: [0x8a6b80, 0x52586e, 0x2b4a4a], yol: [0xffe2b4, 0xa98f6d], isik: 0xffe0a3, ax: 200, ay: 428, ar: 30),
        Manzara(gok: [0x1b4e69, 0x377786, 0x8fb8a8], dag: [0x558880, 0x34665f, 0x1f4a42], yol: [0xf1e6c4, 0xa69a74], isik: 0xfff3cf, ax: 326, ay: 362, ar: 18),
        Manzara(gok: [0x284262, 0x6f7f86, 0xe3c48d], dag: [0x7d8474, 0x4b6158, 0x244640], yol: [0xffe7b0, 0xa89367], isik: 0xffe6a6, ax: 292, ay: 392, ar: 24),
        Manzara(gok: [0x2a2650, 0x8b4358, 0xee9a5e], dag: [0x84465c, 0x4d3850, 0x24383d], yol: [0xffd19a, 0x8f6b58], isik: 0xffce86, ax: 200, ay: 436, ar: 34)
    ]
}

/// Son noktaya göre çizen kalem: ağaçlar göreli eğrilerle tarif ediliyor
private struct Kalem {
    var p = Path()
    private(set) var x: CGFloat
    private(set) var y: CGFloat
    init(_ x: CGFloat, _ y: CGFloat) { self.x = x; self.y = y; p.move(to: CGPoint(x: x, y: y)) }
    mutating func egri(_ a: CGFloat, _ b: CGFloat, _ c: CGFloat, _ d: CGFloat, _ e: CGFloat, _ f: CGFloat) {
        p.addCurve(to: CGPoint(x: x + e, y: y + f), control1: CGPoint(x: x + a, y: y + b), control2: CGPoint(x: x + c, y: y + d)); x += e; y += f
    }
    mutating func yay(_ a: CGFloat, _ b: CGFloat, _ c: CGFloat, _ d: CGFloat) {
        p.addQuadCurve(to: CGPoint(x: x + c, y: y + d), control: CGPoint(x: x + a, y: y + b)); x += c; y += d
    }
    mutating func duz(_ a: CGFloat, _ b: CGFloat) { x += a; y += b; p.addLine(to: CGPoint(x: x, y: y)) }
}

/// Manzaranın çizim parçaları. Ölçüler 400 x 860'lık bir sahneye göredir (Android'deki Bahce.kt ile aynı).
enum Cizim {
    static let en: CGFloat = 400, boy: CGFloat = 860
    static let koyu: UInt32 = 0x0a1a16
    static let zemin: UInt32 = 0x0f211c

    static func yerlestir(_ c: inout GraphicsContext, _ s: CGSize) {
        let k = max(s.width / en, s.height / boy)
        c.translateBy(x: (s.width - en * k) / 2, y: s.height - boy * k)
        c.scaleBy(x: k, y: k)
    }

    private static func yol(_ bas: (CGFloat, CGFloat), _ e: [[CGFloat]]) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: bas.0, y: bas.1))
        for k in e {
            if k.count == 2 { p.addLine(to: CGPoint(x: k[0], y: k[1])) }
            else { p.addCurve(to: CGPoint(x: k[4], y: k[5]), control1: CGPoint(x: k[0], y: k[1]), control2: CGPoint(x: k[2], y: k[3])) }
        }
        return p
    }

    private static let dag1 = yol((-400, 420), [[-250, 370, -120, 420, -20, 392], [60, 366, 95, 372, 150, 402], [200, 428, 240, 430, 280, 394], [320, 366, 370, 364, 420, 400], [520, 430, 640, 390, 800, 420], [800, 510], [-400, 510]])
    private static let dag2 = yol((-400, 460), [[-200, 420, -60, 440, 30, 428], [90, 422, 140, 452, 200, 454], [260, 456, 310, 414, 390, 424], [480, 434, 620, 434, 800, 454], [800, 520], [-400, 520]])
    private static let ova = yol((-400, 482), [[-160, 452, 60, 462, 200, 464], [340, 466, 560, 450, 800, 484], [800, 900], [-400, 900]])
    private static let patika = yol((197, 464), [[214, 484, 236, 494, 214, 514], [192, 534, 120, 552, 142, 592], [164, 632, 312, 640, 262, 710], [212, 780, 90, 790, 60, 880], [340, 880], [330, 800, 372, 760, 356, 690], [340, 620, 214, 610, 208, 574], [202, 538, 262, 530, 246, 498], [238, 482, 210, 474, 203, 464]])
    private static let dere = yol((112, 478), [[92, 500, 122, 520, 96, 544], [66, 572, 96, 610, 62, 646], [36, 676, 48, 720, -20, 760]])
    private static let orta = yol((200, 860), [[210, 780, 292, 760, 309, 700], [326, 630, 190, 621, 175, 583], [161, 545, 238, 522, 230, 506], [226, 488, 212, 479, 200, 464]])

    private static func ornekle(_ p: Path) -> [CGPoint] {
        (0...160).map { i in i == 0 ? p.trimmedPath(from: 0, to: 0.0001).currentPoint ?? .zero : p.trimmedPath(from: 0, to: CGFloat(i) / 160).currentPoint ?? .zero }
    }
    static let dereNokta = ornekle(dere)
    static let yolNokta = ornekle(orta)
    static func nokta(_ l: [CGPoint], _ s: Double) -> CGPoint { l[min(160, max(0, Int((s * 160).rounded())))] }

    static func daire(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r)) }

    static func hale(_ c: GraphicsContext, _ x: CGFloat, _ y: CGFloat, _ r: CGFloat, _ renk: UInt32, _ a: Double) {
        let g = Gradient(stops: [.init(color: Color(renk, a), location: 0), .init(color: Color(renk, a / 3), location: 0.42), .init(color: Color(renk, 0), location: 1)])
        c.fill(daire(x, y, r), with: .radialGradient(g, center: CGPoint(x: x, y: y), startRadius: 0, endRadius: r))
    }

    static func selvi(_ c: GraphicsContext, _ x: CGFloat, _ y: CGFloat, _ b: CGFloat, _ r: UInt32) {
        var k = Kalem(x, y - b)
        k.egri(b * 0.13, b * 0.3, b * 0.17, b * 0.62, b * 0.05, b * 0.93)
        k.duz(0, b * 0.07); k.duz(-b * 0.1, 0); k.duz(0, -b * 0.07)
        k.egri(-b * 0.12, -b * 0.31, -b * 0.08, -b * 0.63, b * 0.05, -b * 0.93)
        c.fill(k.p, with: .color(Color(r)))
    }

    private static let dallar: [(CGFloat, CGFloat)] = [(-0.42, 0.12), (-0.36, -0.12), (-0.14, -0.27), (0.12, -0.27), (0.34, -0.12), (0.42, 0.13)]
    static func hurma(_ c: GraphicsContext, _ x: CGFloat, _ y: CGFloat, _ b: CGFloat, _ r: UInt32) {
        var g = Kalem(x, y)
        g.yay(b * 0.1, -b * 0.5, -b * 0.02, -b * 0.92)
        c.stroke(g.p, with: .color(Color(r)), style: StrokeStyle(lineWidth: b * 0.06, lineCap: .round))
        for (dx, dy) in dallar {
            var k = Kalem(x - b * 0.02, y - b * 0.92)
            k.yay(b * dx * 0.55, b * (dy - 0.26), b * dx, b * dy)
            k.yay(-b * dx * 0.4, b * (-dy * 0.4 - 0.06), -b * dx, -b * dy)
            c.fill(k.p, with: .color(Color(r)))
        }
    }

    static func nar(_ c: GraphicsContext, _ x: CGFloat, _ y: CGFloat, _ b: CGFloat, _ r: UInt32) {
        var g = Kalem(x, y)
        g.duz(0, -b * 0.5)
        c.stroke(g.p, with: .color(Color(r)), style: StrokeStyle(lineWidth: b * 0.07, lineCap: .round))
        var k = Kalem(x - b * 0.38, y - b * 0.5)
        k.egri(-b * 0.1, -b * 0.3, b * 0.18, -b * 0.5, b * 0.38, -b * 0.45)
        k.egri(b * 0.24, -b * 0.05, b * 0.46, b * 0.2, b * 0.38, b * 0.45)
        k.egri(-b * 0.1, b * 0.2, -b * 0.66, b * 0.2, -b * 0.76, 0)
        c.fill(k.p, with: .color(Color(r)))
        for (mx, my) in [(-0.18, -0.6), (0.12, -0.74), (0.2, -0.5), (-0.03, -0.48)] as [(CGFloat, CGFloat)] {
            c.fill(daire(x + b * mx, y + b * my, b * 0.045), with: .color(Color(0xd9694f)))
        }
    }

    private static let fidanYeri: [(CGFloat, CGFloat)] = [(188, 486), (256, 506), (178, 522), (262, 540), (128, 566), (226, 578), (118, 606), (262, 612), (176, 640), (318, 636), (212, 672), (368, 668)]

    /// Durağan katman: yalnız vakit ya da fidan sayısı değişince yeniden çizilir
    static func sabit(_ c: GraphicsContext, _ v: Vakit, fidan: Int, dereVar: Bool) {
        let r = Manzara.of(v)
        func dikey(_ y0: CGFloat, _ y1: CGFloat, _ s: [(Color, CGFloat)]) -> GraphicsContext.Shading {
            .linearGradient(Gradient(stops: s.map { .init(color: $0.0, location: $0.1) }), startPoint: CGPoint(x: 0, y: y0), endPoint: CGPoint(x: 0, y: y1))
        }
        c.fill(Path(CGRect(x: -400, y: -900, width: 1200, height: 1420)), with: dikey(-300, 470, [(Color(r.gok[0]), 0), (Color(r.gok[0]), 0.36), (Color(r.gok[1]), 0.72), (Color(r.gok[2]), 1)]))
        if v == .gece {
            for i in 0..<60 {
                let x = (CGFloat(i) * 137.5).truncatingRemainder(dividingBy: 400), y = (CGFloat(i * i) * 13.7).truncatingRemainder(dividingBy: 330)
                c.fill(daire(x, y, 0.5 + CGFloat(i % 5) * 0.2), with: .color(.white.opacity(Double(90 + (i % 4) * 34) / 255)))
            }
        }
        hale(c, r.ax, r.ay, r.ar * 4, r.isik, 0.745)
        if v == .gece {
            c.fill(daire(r.ax, r.ay, r.ar).subtracting(daire(r.ax + r.ar * 0.55, r.ay - r.ar * 0.35, r.ar * 0.92)), with: .color(Color(r.isik)))
        } else {
            c.fill(daire(r.ax, r.ay, r.ar), with: .color(Color(r.isik)))
        }
        c.fill(dag1, with: .color(Color(r.dag[0])))
        c.fill(dag2, with: .color(Color(r.dag[1])))
        hale(c, 200, 456, 70, r.isik, 0.59)
        c.fill(ova, with: dikey(460, 700, [(Color(r.dag[2]), 0), (Color(zemin), 1)]))
        c.fill(patika, with: dikey(464, 790, [(Color(r.yol[0]), 0), (Color(r.yol[1], 0.745), 0.36), (Color(r.yol[1], 0), 1)]))
        if dereVar {
            let g = v == .gece
            c.stroke(dere, with: .color(Color(0x96c8d6, g ? 0.31 : 0.53)), style: StrokeStyle(lineWidth: 7, lineCap: .round))
            c.stroke(dere, with: .color(Color(0x96c8d6, g ? 0.11 : 0.18)), style: StrokeStyle(lineWidth: 13, lineCap: .round))
        }
        for (x, y, b) in [(168, 466, 26), (180, 465, 32), (222, 465, 30), (234, 466, 24)] as [(CGFloat, CGFloat, CGFloat)] { selvi(c, x, y, b, r.dag[2]) }
        hurma(c, 150, 470, 34, r.dag[2])
        hurma(c, 252, 469, 38, r.dag[2])
        for i in 0..<min(fidan, fidanYeri.count) {
            let (x, y) = fidanYeri[i], b = 13 + CGFloat(i) * 1.9
            if i % 3 == 1 { nar(c, x, y, b * 1.25, koyu) } else { selvi(c, x, y, b * 1.3, koyu) }
        }
    }

    // MARK: Hareketli katman

    private static let cicekYeri: [(CGFloat, CGFloat)] = [(236, 700), (372, 712), (196, 668), (344, 640), (170, 632), (300, 612), (134, 616), (246, 588), (122, 584), (224, 560), (150, 552), (262, 520)]
    private static let cicekRengi: [UInt32] = [0xfff4de, 0xf4bea0, 0xf0c987, 0xdecdf0]

    private static func dalga(_ t: Double, _ sn: Double, _ faz: Double = 0) -> Double { sin((t / sn + faz) * 2 * .pi) }

    private static func cicek(_ c: GraphicsContext, _ i: Int, _ b: Double, _ t: Double) {
        guard b > 0 else { return }
        let (x, y) = cicekYeri[i], s = (y - 440) / 270 * 5.2 * b, e = CGFloat(dalga(t, 8, Double(i) * 0.19) * 1.2)
        let renk = cicekRengi[i % 4]
        var sap = Path()
        sap.move(to: CGPoint(x: x, y: y + s * 3.2)); sap.addLine(to: CGPoint(x: x + e, y: y))
        c.stroke(sap, with: .color(Color(0x2e5c46)), lineWidth: s * 0.28)
        c.fill(daire(x + e, y, s * 3.2), with: .color(Color(renk, 0.09)))
        c.fill(daire(x + e, y, s * 2), with: .color(Color(renk, 0.09)))
        for k in 0..<5 {
            let a = Double(k) * 72 * .pi / 180 - .pi / 2
            c.fill(daire(x + e + CGFloat(cos(a)) * s * 0.8, y + CGFloat(sin(a)) * s * 0.8, s * 0.62), with: .color(Color(renk)))
        }
        c.fill(daire(x + e, y, s * 0.42), with: .color(Color(0xc4783c)))
    }

    private static func agac(_ c: GraphicsContext, _ x: CGFloat, _ y: CGFloat, _ d: Double, _ f: (GraphicsContext) -> Void) {
        var k = c
        k.translateBy(x: x, y: y); k.rotate(by: .degrees(d)); k.translateBy(x: -x, y: -y)
        f(k)
    }

    static func canli(_ c: GraphicsContext, _ v: Vakit, t: Double, cicekSayisi: Int, acan: Int, acilis: Double, yuruyus: Double, kus: Bool, dereVar: Bool) {
        let r = Manzara.of(v)
        // ufuktaki ışık nefes alır, yaptıkça güçlenir
        let n = 0.5 + 0.5 * dalga(t, 11), guc = 1 + Double(cicekSayisi) * 0.09
        c.fill(daire(200, 456, 104), with: .radialGradient(Gradient(colors: [Color(r.isik, min(0.86, (36 + 60 * n) * guc / 255)), Color(r.isik, 0)]), center: CGPoint(x: 200, y: 456), startRadius: 0, endRadius: 104))
        if v == .gece {
            for i in 0..<16 {
                let x = (CGFloat(i) * 91.7 + 30).truncatingRemainder(dividingBy: 400), y = (CGFloat(i) * 53.3 + 24).truncatingRemainder(dividingBy: 340)
                c.fill(daire(x, y, 1.1 + CGFloat(i % 3) * 0.3), with: .color(.white.opacity((70 + 150 * (0.5 + 0.5 * dalga(t, 5 + Double(i % 5), Double(i) * 0.37))) / 255)))
            }
        } else {
            for i in 0..<3 {
                let x = CGFloat((t * (1.6 + Double(i) * 0.5) + Double(i) * 190).truncatingRemainder(dividingBy: 640) - 120), y = 292 + CGFloat(i) * 34
                let renk = GraphicsContext.Shading.color(Color(0xfffaee, Double(26 + i * 5) / 255))
                c.fill(Path(roundedRect: CGRect(x: x - 62, y: y, width: 124, height: 9), cornerRadius: 4.5), with: renk)
                c.fill(Path(roundedRect: CGRect(x: x - 34, y: y - 7, width: 72, height: 10), cornerRadius: 5), with: renk)
            }
        }
        agac(c, 66, 560, dalga(t, 9) * 0.7) { hurma($0, 66, 560, 120, koyu) }
        agac(c, 28, 566, dalga(t, 10, 0.2) * 0.45) { selvi($0, 28, 566, 112, koyu) }
        agac(c, 6, 572, dalga(t, 10, 0.3) * 0.45) { selvi($0, 6, 572, 90, koyu) }
        agac(c, 330, 590, dalga(t, 11, 0.5) * 0.4) { nar($0, 330, 590, 96, koyu) }
        agac(c, 378, 582, dalga(t, 9.5, 0.7) * 0.45) { selvi($0, 378, 582, 130, koyu) }
        if dereVar {
            for i in 0..<9 {
                let s = (t / 26 + Double(i) / 9).truncatingRemainder(dividingBy: 1), p = nokta(dereNokta, s)
                c.fill(daire(p.x, p.y, 1.2), with: .color(.white.opacity(0.47 * sin(s * .pi))))
            }
        }
        if kus && v != .gece {
            for i in 0..<3 {
                let x = CGFloat((t * 7 + Double(i) * 17).truncatingRemainder(dividingBy: 620) - 100), y = 330 + CGFloat(i % 2) * 11 + CGFloat(dalga(t, 9, Double(i) * 0.3) * 6), k = CGFloat(3.4 + 2.2 * dalga(t, 1.5, Double(i) * 0.3))
                var p = Path()
                p.move(to: CGPoint(x: x - 6.5, y: y - k)); p.addLine(to: CGPoint(x: x, y: y)); p.addLine(to: CGPoint(x: x + 6.5, y: y - k))
                c.stroke(p, with: .color(Color(koyu, 0.745)), style: StrokeStyle(lineWidth: 1.5, lineCap: .round))
            }
        }
        for i in 0..<min(cicekSayisi, cicekYeri.count) {
            let a = min(1, max(0, acilis))
            cicek(c, i, i == acan ? a * a * (3 - 2 * a) : 1, t)
        }
        // bitince ışık yolda ufka yürür
        if (0...1).contains(yuruyus) {
            for i in 0..<26 {
                let s = yuruyus * 1.25 - Double(i) * 0.009
                guard (0...1).contains(s) else { continue }
                let p = nokta(yolNokta, s), b = 1 - Double(i) / 26, br = 1 + (p.y - 464) / 400 * 7
                c.fill(daire(p.x, p.y, br * 3.2), with: .color(Color(r.isik, 0.235 * b)))
                c.fill(daire(p.x, p.y, br * 0.8), with: .color(Color(r.isik, 0.82 * b)))
            }
        }
        // yoldan yükselen ışık zerreleri
        for i in 0..<14 {
            let s = (t / (17 + Double(i % 5) * 2) + Double(i) * 0.173).truncatingRemainder(dividingBy: 1)
            let x = 200 + CGFloat(i * 47 % 260 - 130) * CGFloat(1 - s * 0.35) + CGFloat(dalga(t, 13, Double(i) * 0.21) * 9)
            c.fill(daire(x, 700 - CGFloat(s) * 260, 1.1 + CGFloat(i % 3) * 0.5), with: .color(Color(r.isik, 0.59 * sin(s * .pi))))
        }
    }
}

/// Bahçenin o anki hâli. Dokununca uyanır, iki dakika dokunulmayınca durur (pil).
@MainActor
final class BahceDurumu: ObservableObject {
    @Published private(set) var uyanik = true
    @Published private(set) var acan = -1
    /// 0…1: açılan sayfa manzarayı ne kadar karartsın
    @Published var karartma = 0.0
    private(set) var acilisAni = Date.distantPast
    private(set) var yuruyusAni = Date.distantPast
    private var uyku: Task<Void, Never>?
    static let bas = Date()

    func uyan() {
        if !uyanik { uyanik = true }
        uyku?.cancel()
        uyku = Task { [weak self] in
            try? await Task.sleep(for: .seconds(120))
            if !Task.isCancelled { self?.uyanik = false }
        }
    }

    /// Yapılan bir işten sonra: yeni çiçek açar, ışık ufka yürür
    func sevin(_ cicek: Int) {
        acilisAni = Date(); yuruyusAni = Date()
        acan = min(cicek, 12) - 1
        uyan()
    }
}

struct Bahce: View {
    let vakit: Vakit
    let gun: Int
    let cicek: Int
    @ObservedObject var durum: BahceDurumu
    @Environment(\.accessibilityReduceMotion) private var azHareket
    @Environment(\.scenePhase) private var evre

    var body: some View {
        ZStack {
            Canvas { c, s in
                var c = c
                Cizim.yerlestir(&c, s)
                Cizim.sabit(c, vakit, fidan: gun / 5, dereVar: gun >= 40)
            }
            .id(vakit)
            .transition(.opacity)
            TimelineView(.animation(minimumInterval: 1 / 24, paused: azHareket || !durum.uyanik || evre != .active)) { z in
                Canvas { c, s in
                    var c = c
                    Cizim.yerlestir(&c, s)
                    Cizim.canli(c, vakit, t: z.date.timeIntervalSince(BahceDurumu.bas) + 40, cicekSayisi: cicek, acan: azHareket ? -1 : durum.acan,
                                acilis: (z.date.timeIntervalSince(durum.acilisAni) - 1.6) / 2.4, yuruyus: z.date.timeIntervalSince(durum.yuruyusAni) / 5.2,
                                kus: gun >= 15, dereVar: gun >= 40)
                }
            }
        }
        .animation(.easeInOut(duration: 2.6), value: vakit)
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}

/// Nefes alan ışık: on saniyede bir al ver. Dokununca bir an parlar.
struct Nefes: View {
    var vurus = Date.distantPast
    @Environment(\.accessibilityReduceMotion) private var azHareket

    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 24, paused: azHareket)) { z in
            Canvas { c, s in
                let t = z.date.timeIntervalSince(BahceDurumu.bas)
                let n = 0.5 - 0.5 * cos(t / 10 * 2 * .pi), v = min(1, max(0, 1 - z.date.timeIntervalSince(vurus) / 0.7))
                let r = min(s.width, s.height) * (0.34 + 0.13 * n + 0.05 * v), a = (70 + 50 * n + 70 * v) / 255
                Cizim.hale(c, s.width / 2, s.height / 2, r, 0xf0c987, a)
            }
        }
        .accessibilityHidden(true)
    }
}
