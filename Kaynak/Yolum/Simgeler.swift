import SwiftUI

/// Android'deki simgelerin aynısı: 24 birimlik karede ince çizgi
struct Simge: View {
    enum Tur { case otur, dua, dusun, yaz }
    let tur: Tur

    var body: some View {
        Canvas { c, s in
            var c = c
            c.scaleBy(x: s.width / 24, y: s.height / 24)
            let renk = GraphicsContext.Shading.color(Renk.yazi), kalem = StrokeStyle(lineWidth: 1.7, lineCap: .round, lineJoin: .round)
            func cizgi(_ l: [(CGFloat, CGFloat)], kapali: Bool = false) {
                var p = Path()
                p.addLines(l.map { CGPoint(x: $0.0, y: $0.1) })
                if kapali { p.closeSubpath() }
                c.stroke(p, with: renk, style: kalem)
            }
            switch tur {
            case .otur:
                for i in 1..<11 {
                    let a = Double.pi * 2 * Double(i) / 11 + .pi / 2
                    c.fill(Cizim.daire(12 + 7.2 * cos(a), 10 + 7.2 * sin(a), 1.25), with: renk)
                }
                c.stroke(Cizim.daire(12, 17.4, 1.7), with: renk, style: kalem)
                cizgi([(12, 19.2), (12, 22.2)])
            case .dua:
                for s in [-1, 1] as [CGFloat] {
                    func n(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: 12 + s * x, y: y) }
                    var p = Path()
                    p.move(to: n(0.9, 20))
                    p.addCurve(to: n(8.8, 6.6), control1: n(5, 19.4), control2: n(8.4, 15.5))
                    p.addCurve(to: n(5.6, 6.6), control1: n(8.4, 4.4), control2: n(6, 4.4))
                    p.addLine(to: n(5.2, 10.4))
                    p.addCurve(to: n(0.9, 13), control1: n(3.8, 10.2), control2: n(1.4, 11))
                    p.closeSubpath()
                    c.stroke(p, with: renk, style: kalem)
                }
            case .dusun:
                var p = Path()
                p.addArc(center: CGPoint(x: 12, y: 9), radius: 6, startAngle: .degrees(122), endAngle: .degrees(418), clockwise: false)
                p.addLine(to: CGPoint(x: 14.8, y: 17.4)); p.addLine(to: CGPoint(x: 9.2, y: 17.4)); p.closeSubpath()
                c.stroke(p, with: renk, style: kalem)
                cizgi([(10, 20.6), (14, 20.6)])
            case .yaz:
                cizgi([(4.5, 16.5), (5.6, 12.4), (15.4, 2.6), (18.9, 6.1), (9.1, 15.9)], kapali: true)
                cizgi([(12.9, 5.1), (16.4, 8.6)])
                cizgi([(4, 21), (20, 21)])
            }
        }
        .frame(width: 26, height: 26)
    }
}
