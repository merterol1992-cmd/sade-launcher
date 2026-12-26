import LocalAuthentication
import SwiftUI

/// Ortak sayfa: solda geri, altında kayan içerik. Açılınca manzarayı karartır.
struct Sayfa<Ic: View>: View {
    var koyu = 0.72
    var geriAd = "‹ Geri"
    var geri: (() -> Void)?
    @ViewBuilder let ic: () -> Ic
    @EnvironmentObject private var bahce: BahceDurumu

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let geri {
                Button(action: geri) { Text(geriAd).yazi(15, Renk.soluk).frame(minWidth: 72, minHeight: 46, alignment: .leading).contentShape(.rect) }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Geri")
            }
            GeometryReader { g in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) { ic() }
                        .frame(maxWidth: .infinity, minHeight: g.size.height, alignment: .topLeading)
                }
                .scrollIndicators(.hidden)
                .scrollBounceBehavior(.basedOnSize)
            }
        }
        .padding(.horizontal, 24)
        .padding(.bottom, 12)
        // soldan kaydırınca geri: iPhone alışkanlığı
        .overlay(alignment: .leading) {
            if let geri {
                Color.clear.frame(width: 20).contentShape(.rect)
                    .gesture(DragGesture(minimumDistance: 20).onEnded { if $0.translation.width > 60 { geri() } })
                    .accessibilityHidden(true)
            }
        }
        .onAppear { withAnimation(.easeInOut(duration: 1)) { bahce.karartma = koyu } }
        .accessibilityAction(.escape) { geri?() }
    }
}

struct Baslik: View {
    let ad: String
    init(_ ad: String) { self.ad = ad }
    var body: some View { Text(ad).yazi(30, serif: true).accessibilityAddTraits(.isHeader) }
}

struct Cizgi: View { var body: some View { Rectangle().fill(Renk.cizgi).frame(height: 0.7) } }

/// Üstünde ince çizgi olan liste satırı
struct Satir: View {
    let ad: String
    var alt = ""
    var is_: (() -> Void)?

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Cizgi()
            if let is_ {
                Button(action: is_) { ic.contentShape(.rect) }.buttonStyle(.plain)
            } else { ic.accessibilityElement(children: .combine) }
        }
    }

    private var ic: some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(is_ == nil ? ad : ad + "  ›").yazi(19, serif: true)
            if !alt.isEmpty { Text(alt).yazi(14, Renk.soluk) }
        }
        .multilineTextAlignment(.leading)
        .padding(.vertical, 13)
        .frame(maxWidth: .infinity, minHeight: 48, alignment: .leading)
    }
}

/// Altın renkli küçük bağlantılar
struct Bag: View {
    let ad: String
    let is_: () -> Void
    init(_ ad: String, _ is_: @escaping () -> Void) { self.ad = ad; self.is_ = is_ }
    var body: some View {
        Button(action: is_) { Text(ad).yazi(15, Renk.altin).frame(minHeight: 46).contentShape(.rect) }.buttonStyle(.plain)
    }
}

struct Paylas: View {
    let metin: String
    var body: some View { ShareLink(item: metin) { Text("Paylaş").yazi(15, Renk.altin).frame(minHeight: 46).contentShape(.rect) }.buttonStyle(.plain) }
}

/// Boş ve sessiz ekran: eller açık
struct Avuc: View {
    let baslik: String
    let alt: String
    let geri: () -> Void
    let amin: () -> Void
    @EnvironmentObject private var defter: Defter

    var body: some View {
        Sayfa(koyu: 0.84, geri: geri) {
            ZStack {
                Nefes()
                VStack(spacing: 12) {
                    Text(baslik).yazi(28, serif: true)
                    Text(alt).yazi(16, Renk.soluk)
                }
                .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity, minHeight: 380, maxHeight: .infinity)
            SessizDugme(ad: "Âmin") { defter.isle { $0.dua = true }; amin() }
        }
        .ekranAcik()
    }
}

/// Bitince karanlık açılır: ışık yolda ufka yürür, bir çiçek açar
struct Son: View {
    let kapat: () -> Void
    @EnvironmentObject private var bahce: BahceDurumu
    @EnvironmentObject private var defter: Defter

    var body: some View {
        let h = Icerik.ortak.sonra.sirayla(Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 0)
        Sayfa(koyu: 0.12) {
            VStack(spacing: 14) {
                Text("Allah kabul etsin.").yazi(29, serif: true).padding(.top, 60)
                Text("“\(h.metin)”").yazi(17.5, serif: true)
                Text(h.kaynak).yazi(13.5, Renk.soluk)
            }
            .shadow(color: Color(0x07110f, 0.8), radius: 8)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            Spacer(minLength: 200)
            Dugme(ad: "Bahçeye dön", dolu: true, is_: kapat)
            Text("Ya da telefonu bırak.").yazi(15.5, Renk.soluk).frame(maxWidth: .infinity, minHeight: 48)
        }
        .onAppear { bahce.sevin(defter.bugun.cicek) }
    }
}

private struct EkranAcik: ViewModifier {
    func body(content: Content) -> some View {
        content.onAppear { UIApplication.shared.isIdleTimerDisabled = true }.onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }
}
extension View {
    /// Otururken ve dua ederken ekran kendiliğinden kapanmasın
    func ekranAcik() -> some View { modifier(EkranAcik()) }
}

// MARK: - Hâl

struct HalSayfasi: View {
    let hal: Hal
    let git: (Yer) -> Void
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var i = Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 0
    @State private var hadisMi = false
    @State private var alt: Alt?
    private enum Alt { case dua, zikir, istihare }

    var body: some View {
        switch alt {
        case .dua: DuaOku(baslik: hal.ad, dualar: hal.dua, geri: { gec(nil) }, kapat: kapat)
        case .istihare: DuaOku(baslik: "İki rekât namazdan sonra", dualar: [Icerik.ortak.istihare], geri: { gec(nil) }, kapat: kapat)
        case .zikir: if let z = Icerik.ortak.zikir(hal.zikir) { ZikirTek(zikir: z, geri: { gec(nil) }) }
        case nil: ana
        }
    }

    private func gec(_ a: Alt?) { withAnimation(.easeInOut(duration: 0.5)) { alt = a } }

    private var ana: some View {
        Sayfa(koyu: 0.62, geri: kapat) {
            Baslik(hal.ad)
            Group { if hadisMi { hadisGorunumu } else { ayetGorunumu } }.id("\(hadisMi)\(i)").transition(.opacity)
            HStack(spacing: 24) {
                Bag("Başka ayet") { degis { if hadisMi { hadisMi = false } else { i += 1 } } }
                Bag("Hadis") { degis { if hadisMi { i += 1 }; hadisMi = true } }
                Paylas(metin: hadisMi ? "\(hal.hadis.sirayla(i).metin)\n(\(hal.hadis.sirayla(i).kaynak))" : "\(hal.ayet.sirayla(i).meal)\n(\(hal.ayet.sirayla(i).kaynak), meâlen)")
            }
            .padding(.top, 4)
            .padding(.bottom, 6)
            Satir(ad: "Bu hâlin duası") { gec(.dua) }
            Satir(ad: "Bu hâlin zikri") { gec(.zikir) }
            ForEach(hal.yap.filter { $0.iste != "dua" }, id: \.self) { y in Satir(ad: y.ad, is_: gidis(y.iste)) }
            if defter.agirGecti {
                Cizgi()
                Text("Birkaç gündür ağır geçiyor gibi. Bunu yalnız taşıma: güvendiğin biriyle konuş; geçmiyorsa bir uzmana gitmek de tedbirdir.").yazi(16).padding(.vertical, 16)
            }
        }
    }

    /// iPhone'da karşılığı henüz olmayan işler (Kur'an, dinle, hedef, arama) yalnız öneri olarak durur
    private func gidis(_ k: String) -> (() -> Void)? {
        switch k {
        case "otur": return { git(.otur) }
        case "yaz": return { git(.yaz("")) }
        case "dusun": return { git(.dusun) }
        case "istihare": return { gec(.istihare) }
        default: return nil
        }
    }

    private func degis(_ f: @escaping () -> Void) { withAnimation(.easeInOut(duration: 0.45), f) }

    private var ayetGorunumu: some View {
        let a = hal.ayet.sirayla(i)
        return VStack(alignment: .leading, spacing: 6) {
            Arapca(metin: a.ar).padding(.top, 12)
            Text(a.meal).yazi(22, serif: true)
            Text("\(a.kaynak) · meâlen").yazi(13.5, Renk.soluk)
            if !a.aciklama.isEmpty { Text(a.aciklama).yazi(14.5, Renk.soluk) }
        }
    }

    private var hadisGorunumu: some View {
        let h = hal.hadis.sirayla(i)
        return VStack(alignment: .leading, spacing: 6) {
            Text("“\(h.metin)”").yazi(21, serif: true).padding(.top, 14)
            Text(h.kaynak).yazi(13.5, Renk.soluk)
        }
    }
}

// MARK: - Dua

/// Kaynaklı dualar, tek tek
struct DuaOku: View {
    let baslik: String
    let dualar: [DuaMetni]
    let geri: () -> Void
    let kapat: () -> Void
    @State private var i = 0
    @State private var adim = 0

    var body: some View {
        switch adim {
        case 1: Avuc(baslik: "Söyle.", alt: "Acele yok.", geri: { gec(0) }, amin: { gec(2) })
        case 2: Son(kapat: kapat)
        default: oku
        }
    }
    private func gec(_ n: Int) { withAnimation(.easeInOut(duration: 0.6)) { adim = n } }

    private var oku: some View {
        let d = dualar.sirayla(i)
        return Sayfa(koyu: 0.74, geri: geri) {
            Text(baslik).yazi(15, Renk.altin)
            VStack(alignment: .leading, spacing: 8) {
                Text(d.ad).yazi(26, serif: true).padding(.top, 6)
                if !d.ar.isEmpty { Arapca(metin: d.ar).padding(.vertical, 6) }
                if !d.okunus.isEmpty { Text(d.okunus).yazi(18.5, serif: true) }
                Text(d.anlam).yazi(16, Renk.soluk)
                Text(d.kaynak).yazi(13.5, Renk.soluk)
            }
            .id(i).transition(.opacity)
            HStack(spacing: 24) {
                if dualar.count > 1 { Bag("Başka dua") { withAnimation(.easeInOut(duration: 0.45)) { i += 1 } } }
                Paylas(metin: [d.ar, d.okunus, d.anlam, "(\(d.kaynak))"].filter { !$0.isEmpty }.joined(separator: "\n\n"))
            }
            Spacer(minLength: 24)
            Dugme(ad: "Ellerini aç", dolu: true) { gec(1) }
        }
    }
}

struct DuaSayfasi: View {
    let kapat: () -> Void
    @State private var konu: DuaKonusu? = Deneme.ekran == "konu" ? Icerik.ortak.konu[0] : nil
    @State private var baska = false
    @State private var adim = 0

    var body: some View {
        if let k = konu {
            if baska { DuaOku(baslik: k.ad, dualar: k.dua, geri: { gec { baska = false } }, kapat: kapat) }
            else if adim == 1 { Avuc(baslik: "Söyle.", alt: "Hangi dilde, nasıl söylersen söyle; O duyuyor.", geri: { gec { adim = 0 } }, amin: { gec { adim = 2 } }) }
            else if adim == 2 { Son(kapat: kapat) }
            else { konuSayfasi(k) }
        } else {
            Sayfa(koyu: 0.66, geri: kapat) {
                Baslik("Kalbini aç")
                Text("Ne için geldin?").yazi(16, Renk.soluk).padding(.top, 6).padding(.bottom, 12)
                ForEach(Icerik.ortak.konu) { k in Satir(ad: k.ad) { gec { konu = k } } }
            }
        }
    }
    private func gec(_ f: () -> Void) { withAnimation(.easeInOut(duration: 0.5), f) }

    private func konuSayfasi(_ k: DuaKonusu) -> some View {
        Sayfa(koyu: 0.74, geri: { gec { konu = nil } }) {
            Text(k.ad).yazi(16, Renk.altin)
            Text(k.soz).yazi(27, serif: true).padding(.top, 10).padding(.bottom, 22)
            Cizgi()
            VStack(alignment: .leading, spacing: 8) {
                if !k.okunus.isEmpty { Text(k.okunus).yazi(19, serif: true) }
                Text(k.anlam).yazi(16, Renk.soluk)
                Text(k.kaynak).yazi(13.5, Renk.soluk)
            }
            .padding(.vertical, 16)
            HStack(spacing: 24) {
                if !k.dua.isEmpty { Bag("Başka dualar (\(k.dua.count))") { gec { baska = true } } }
                if !k.okunus.isEmpty { Paylas(metin: "\(k.okunus)\n\n\(k.anlam)\n(\(k.kaynak))") }
            }
            Spacer(minLength: 24)
            Dugme(ad: "Ellerini aç", dolu: true) { gec { adim = 1 } }
            SessizDugme(ad: "Başka bir şey için") { gec { konu = nil } }
        }
    }
}

// MARK: - Otur ve zikir

/// Söyledikçe dokunulan alan
struct ZikirAlani: View {
    let zikir: Zikir?
    let ad: String
    let not: String
    let dokun: () -> Void
    @State private var vurus = Date.distantPast
    @State private var sayi = 0

    var body: some View {
        Button { vurus = Date(); sayi += 1; dokun() } label: {
            ZStack {
                Nefes(vurus: vurus)
                VStack(spacing: 10) {
                    if let z = zikir { Arapca(metin: z.ar, enBuyuk: 36, ortada: true) }
                    Text(zikir?.soyle ?? ad).yazi(23, serif: true)
                    if let z = zikir { Text(z.anlam).yazi(15.5, Renk.soluk) }
                    Text(not).yazi(14, Renk.soluk).padding(.top, 10)
                }
                .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity, minHeight: 400, maxHeight: .infinity)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.impact(weight: .light), trigger: sayi)
        .accessibilityLabel("\(ad), söyledikçe dokun")
    }
}

struct ZikirTek: View {
    let zikir: Zikir
    let geri: () -> Void
    @EnvironmentObject private var defter: Defter

    var body: some View {
        Sayfa(koyu: 0.8, geri: geri) {
            ZikirAlani(zikir: zikir, ad: zikir.ad, not: "söyledikçe dokun") { defter.isle { $0.zikir[zikir.ad, default: 0] += 1 } }
            Text(zikir.kaynak).yazi(13, Renk.soluk).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.bottom, 8)
            if defter.zikirler.contains(where: { $0.ad == zikir.ad }) {
                Text("Günlük zikrinde").yazi(15.5, Renk.soluk).frame(maxWidth: .infinity, minHeight: 48)
            } else {
                Dugme(ad: "Günlük zikrime ekle (\(zikir.hedef))", dolu: true) { withAnimation { defter.zikirler.append(ZikirHedefi(ad: zikir.ad, hedef: zikir.hedef)) } }
            }
        }
    }
}

struct OturSayfasi: View {
    let git: (Yer) -> Void
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var adim: Adim = Deneme.ekran == "zikir" ? .zikir(0) : .sec
    @State private var bitis = Date.distantFuture
    @State private var doldu = false
    @State private var hedefler = 0
    private enum Adim: Equatable { case sec, zikir(Int), dua, son }

    var body: some View {
        Group {
            switch adim {
            case .sec: sec
            case .zikir(let i): zikir(i)
            case .dua: Avuc(baslik: "Şimdi kendi duan.", alt: "Kendi dilinle. Ailen, dostların, sana dua et diyenler, ümmet. Ellerini aç.", geri: kapat, amin: { gec(.son) })
            case .son: Son(kapat: kapat)
            }
        }
        .sensoryFeedback(.success, trigger: hedefler)
        .sensoryFeedback(.warning, trigger: doldu)
        .task(id: bitis) {
            guard bitis != .distantFuture else { return }
            try? await Task.sleep(for: .seconds(max(0, bitis.timeIntervalSinceNow)))
            if !Task.isCancelled { withAnimation { doldu = true } }
        }
    }
    private func gec(_ a: Adim) { withAnimation(.easeInOut(duration: 0.6)) { adim = a } }

    private var sec: some View {
        Sayfa(koyu: 0.78, geri: kapat) {
            Spacer(minLength: 20)
            VStack(spacing: 26) {
                Text("Ne kadar kalabilirsin?").yazi(28, serif: true)
                HStack(spacing: 16) {
                    ForEach([5, 10, 20], id: \.self) { d in
                        Button { bitis = Date().addingTimeInterval(Double(d) * 60); doldu = false; gec(.zikir(0)) } label: {
                            VStack(spacing: 0) { Text("\(d)").yazi(25, serif: true); Text("dakika").yazi(13, Renk.soluk) }
                                .frame(width: 88, height: 88)
                                .overlay { Circle().strokeBorder(Renk.kenar) }
                                .contentShape(.circle)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("\(d) dakika")
                    }
                }
                Text("Hedefine varınca ve vaktin dolunca telefon hafifçe titrer.\nBildirim gelmesin istersen Denetim Merkezi'nden Rahatsız Etme'yi aç.").yazi(15, Renk.soluk)
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            Spacer(minLength: 20)
            SessizDugme(ad: "Zikirlerimi düzenle") { git(.zikirlerim) }
        }
    }

    private func zikir(_ i: Int) -> some View {
        let l = defter.zikirler, h = l[min(i, l.count - 1)], son = i >= l.count - 1
        return Sayfa(koyu: 0.8, geriAd: "‹ Bitir", geri: kapat) {
            HStack(spacing: 6) { ForEach(0...l.count, id: \.self) { k in Capsule().fill(k <= i ? Renk.altin : Renk.cizgi).frame(height: 3) } }.accessibilityHidden(true)
            ZikirAlani(zikir: Icerik.ortak.zikir(h.ad), ad: h.ad, not: (defter.bugun.zikir[h.ad] ?? 0) >= h.hedef ? "hedefine vardın; istersen devam et" : "söyledikçe dokun") {
                defter.isle { $0.zikir[h.ad, default: 0] += 1 }
                if defter.bugun.zikir[h.ad] == h.hedef { hedefler += 1 }
            }
            .id(i)
            SessizDugme(ad: doldu ? "Vaktin doldu · istersen kal, istersen geç" : son ? "Duaya geç" : "Sonrakine geç") { gec(son ? .dua : .zikir(i + 1)) }
        }
        .ekranAcik()
    }
}

struct ZikirlerimSayfasi: View {
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var yeni = ""

    var body: some View {
        Sayfa(koyu: 0.76, geri: kapat) {
            Baslik("Zikirlerim").padding(.bottom, 8)
            ForEach(defter.zikirler) { z in
                Cizgi()
                HStack {
                    VStack(alignment: .leading, spacing: 3) { Text(z.ad).yazi(19, serif: true); Text("Günde \(z.hedef)").yazi(14, Renk.soluk) }
                    Spacer()
                    Menu {
                        ForEach([3, 10, 33, 100], id: \.self) { n in Button("Günde \(n)") { degis(z) { $0.hedef = n } } }
                        if defter.zikirler.count > 1 { Button("Listeden çıkar", role: .destructive) { withAnimation { defter.zikirler.removeAll { $0.ad == z.ad } } } }
                    } label: { Text("Değiştir").yazi(15, Renk.altin).frame(minHeight: 48) }
                }
                .padding(.vertical, 8)
            }
            Text("Ekle").yazi(15.5, Renk.altin).padding(.top, 24).padding(.bottom, 6)
            ForEach(Icerik.ortak.zikirler.filter { z in !defter.zikirler.contains { $0.ad == z.ad } }, id: \.ad) { z in
                Satir(ad: z.ad, alt: "\(z.anlam)\n\(z.kaynak)") { withAnimation { defter.zikirler.append(ZikirHedefi(ad: z.ad, hedef: z.hedef)) } }
            }
            Cizgi()
            TextField("", text: $yeni, prompt: Text("Kendi zikrini yaz").foregroundStyle(Renk.soluk))
                .yazi(19, serif: true).submitLabel(.done).frame(minHeight: 52)
                .onSubmit {
                    let t = yeni.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !t.isEmpty, !defter.zikirler.contains(where: { $0.ad == t }) { withAnimation { defter.zikirler.append(ZikirHedefi(ad: t, hedef: 33)) } }
                    yeni = ""
                }
            Text("Sayı hadiste geçiyorsa oradan gelir; geçmiyorsa yalnız öneridir, değiştirebilirsin.").yazi(13.5, Renk.soluk).padding(.vertical, 12)
        }
    }
    private func degis(_ z: ZikirHedefi, _ f: (inout ZikirHedefi) -> Void) { if let i = defter.zikirler.firstIndex(of: z) { f(&defter.zikirler[i]) } }
}

// MARK: - Düşün

struct DusunSayfasi: View {
    let git: (Yer) -> Void
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var konu: Tefekkur? = Deneme.ekran == "soru" ? Icerik.ortak.tefekkur[0] : nil
    @State private var i = 0

    var body: some View {
        if let k = konu { sor(k) } else { liste }
    }

    private var liste: some View {
        let agir = defter.agirGecti
        return Sayfa(koyu: 0.7, geri: kapat) {
            Baslik("Ne düşünelim?").padding(.bottom, 8)
            Satir(ad: "Bana sen sor", alt: "Günün sorusu") {
                let l = Icerik.ortak.dusun.filter { s in !agir || !["Kabre", "ömrün", "Yarın sorulsa"].contains { s.contains($0) } }
                sec(Tefekkur(k: "gun", ad: "Günün sorusu", soru: l, ayet: nil, hadis: nil), Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 0)
            }
            // ağır geçen günlerde ölüm konusu öne çıkmaz
            ForEach(Icerik.ortak.tefekkur.filter { !agir || $0.k != "olum" }) { t in Satir(ad: t.ad) { sec(t, UserDefaults.standard.integer(forKey: "dusun_" + t.k)) } }
        }
    }
    private func sec(_ t: Tefekkur, _ n: Int) { i = n; withAnimation(.easeInOut(duration: 0.5)) { konu = t } }

    private func sor(_ t: Tefekkur) -> some View {
        let p = t.soru.sirayla(i).components(separatedBy: "\n(")
        return Sayfa(koyu: 0.78, geri: { withAnimation(.easeInOut(duration: 0.5)) { konu = nil } }) {
            Text(t.ad).yazi(15.5, Renk.altin)
            VStack(spacing: 6) {
                if let a = t.ayet {
                    Arapca(metin: a.ar, enBuyuk: 26, ortada: true).padding(.top, 10)
                    Text(a.meal).yazi(17, Renk.soluk, serif: true)
                    Text("\(a.kaynak) · meâlen").yazi(13, Renk.soluk)
                }
                if let h = t.hadis {
                    Text("“\(h.metin)”").yazi(17, Renk.soluk, serif: true).padding(.top, 12)
                    Text(h.kaynak).yazi(13, Renk.soluk)
                }
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            Spacer(minLength: 28)
            VStack(spacing: 10) {
                Text(p[0]).yazi(p[0].count > 120 ? 23 : 28, serif: true)
                if p.count > 1 { Text(String(p[1].dropLast())).yazi(13, Renk.soluk) }
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .id(i)
            .transition(.opacity)
            Spacer(minLength: 28)
            Dugme(ad: "Başka soru", dolu: true) {
                withAnimation(.easeInOut(duration: 0.45)) { i += 1 }
                if t.k != "gun" { UserDefaults.standard.set(i % t.soru.count, forKey: "dusun_" + t.k) }
            }
            SessizDugme(ad: "Yazmak istiyorum") { git(.yaz(p[0])) }
        }
        // yarım dakika kalan düşünmüş sayılır; kimse saymaz, bahçede bir çiçek açar
        .task {
            try? await Task.sleep(for: .seconds(30))
            if !Task.isCancelled { defter.isle { $0.tefekkur = true } }
        }
    }
}

// MARK: - Yaz

struct YazSayfasi: View {
    let soru: String
    let git: (Yer) -> Void
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var metin = ""
    @State private var not = "Yalnız bu telefonda durur. Yazıp silmek de olur."
    @State private var soluk = false
    @FocusState private var yaziyor: Bool

    var body: some View {
        Sayfa(koyu: 0.72, geri: kapat) {
            Text(soru.isEmpty ? "Rabbine yaz" : soru).yazi(soru.isEmpty ? 30 : 23, serif: true)
            Text(not).yazi(15, Renk.soluk).padding(.top, 6).padding(.bottom, 12)
            Cizgi()
            TextField("", text: $metin, prompt: Text("Yâ Rabbi…").foregroundStyle(Renk.kenar), axis: .vertical)
                .yazi(20, serif: true).lineSpacing(5).focused($yaziyor).opacity(soluk ? 0 : 1)
                .padding(.vertical, 14)
                .frame(maxWidth: .infinity, minHeight: 160, maxHeight: .infinity, alignment: .topLeading)
                .contentShape(.rect)
                .onTapGesture { yaziyor = true }
            Dugme(ad: "Sakla", dolu: true, is_: sakla)
            SessizDugme(ad: "Sil, içimden çıksın") {
                yaziyor = false
                withAnimation(.easeInOut(duration: 1.4)) { soluk = true } completion: { metin = ""; soluk = false; not = "Silindi. O zaten biliyor." }
            }
            Bag("Yazdıklarım") { git(.yazdiklarim) }.frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.interactively)
        .gizli()
        .onAppear { metin = defter.taslak }
        .onChange(of: metin) { _, y in defter.taslak = y }
    }

    private func sakla() {
        let t = metin.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { not = "Önce bir cümle yaz."; return }
        guard defter.sakla(t, soru: soru) else { not = "Saklanamadı. Yazın burada duruyor, biraz sonra yeniden dene."; return }
        metin = ""
        kapat()
    }
}

struct YazdiklarimSayfasi: View {
    let git: (Yer) -> Void
    let kapat: () -> Void
    @EnvironmentObject private var defter: Defter
    @State private var acik = false
    @State private var not = ""
    @State private var silinecek: Yazi?

    var body: some View {
        Sayfa(koyu: 0.76, geri: kapat) {
            Baslik("Yazdıklarım").padding(.bottom, 10)
            if !acik {
                Spacer(minLength: 40)
                Text(not.isEmpty ? "Kilitli." : not).yazi(22, Renk.soluk, serif: true).multilineTextAlignment(.center).frame(maxWidth: .infinity)
                Spacer(minLength: 40)
                Dugme(ad: "Kilidi aç", dolu: true) { Task { await kilitAc() } }
            } else {
                if defter.yazilar.isEmpty { Text("Henüz bir şey saklamadın.").yazi(16, Renk.soluk) }
                ForEach(defter.yazilar.reversed()) { y in
                    Cizgi()
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(y.gun.formatted(.dateTime.day().month(.wide).year().locale(Locale(identifier: "tr_TR")))).yazi(13.5, Renk.altin)
                            if !y.soru.isEmpty { Text(y.soru).yazi(14.5, Renk.soluk) }
                            Text(y.metin).yazi(18, serif: true).textSelection(.enabled)
                        }
                        Spacer()
                        Button { silinecek = y } label: { Image(systemName: "trash").foregroundStyle(Renk.soluk).frame(width: 44, height: 44).contentShape(.rect) }
                            .buttonStyle(.plain).accessibilityLabel("Bu yazıyı sil")
                    }
                    .padding(.vertical, 12)
                }
                Spacer(minLength: 20)
                SessizDugme(ad: "Yeni yaz") { git(.yaz("")) }
            }
        }
        .gizli()
        .task { await kilitAc() }
        .confirmationDialog("Bu yazı silinsin mi?", isPresented: Binding(get: { silinecek != nil }, set: { if !$0 { silinecek = nil } }), titleVisibility: .visible) {
            Button("Sil", role: .destructive) { if let y = silinecek { withAnimation { defter.sil(y) } }; silinecek = nil }
        }
    }

    /// Yazılar telefonun kendi kilidiyle (Face ID ya da şifre) açılır. Telefonda kilit yoksa sorulmaz.
    private func kilitAc() async {
        let c = LAContext()
        c.localizedCancelTitle = "Vazgeç"
        if !Deneme.kilitsiz, c.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) {
            guard (try? await c.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: "Yazdıklarını yalnız sen açabilesin")) == true else { return }
        }
        if defter.yazilariOku() { withAnimation { acik = true } } else { not = "Yazılar şu an okunamadı. Telefonu kilitleyip aç, yeniden dene." }
    }
}

private struct Gizli: ViewModifier {
    @Environment(\.scenePhase) private var evre
    func body(content: Content) -> some View {
        content.overlay { if evre != .active { Color(0x0b1916).ignoresSafeArea() } }
    }
}
private extension View {
    /// Uygulamalar arası geçiş resminde yazılar görünmesin
    func gizli() -> some View { modifier(Gizli()) }
}
