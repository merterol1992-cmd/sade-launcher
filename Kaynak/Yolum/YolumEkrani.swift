import SwiftUI

/// Bahçeden açılan sayfalar. Hepsi aynı manzaranın önünde, karartılmış olarak durur.
enum Yer: Equatable {
    case hal(String), otur, dua, dusun, yaz(String), yazdiklarim, zikirlerim, ayar, bekleme, anaEkran
}

/// Ahiret Yolum, tek ekran: girince bir ayet karşılar; sonra bir soru, hâl çarkı, vaktin namazı ve birkaç simge.
/// Dokunulmayınca yazılar çekilir, bahçe kalır, üstünden yatıştıran ayetler geçer.
struct YolumEkrani: View {
    @EnvironmentObject private var defter: Defter
    @EnvironmentObject private var yonlendirici: Yonlendirici
    @StateObject private var bahce = BahceDurumu()
    @Environment(\.scenePhase) private var evre
    @Environment(\.accessibilityVoiceOverEnabled) private var ekranOkuyucu

    @State private var yer: Yer?
    @State private var kapi: Ayet?
    @State private var cekildi = false
    @State private var gecen: Ayet?
    @State private var elleSor = false
    @State private var soruAni: Date?
    @State private var ayrilis: Date?
    @State private var dokunus = 0
    @State private var kart = 0
    @State private var an = Date()
    @State private var kildi: Int?
    @State private var yerSec = false
    @AppStorage("yerSorulmasin") private var yerSorulmasin = false
    private let icerik = Icerik.ortak

    private var soruVar: Bool { elleSor || defter.halSorulsun }

    var body: some View {
        ZStack {
            Bahce(vakit: defter.vakit, gun: defter.cicekler ? defter.doluGun : 0, cicek: defter.cicekler ? defter.bugun.cicek : 0, durum: bahce)
            Color(0x07110f).opacity(bahce.karartma).ignoresSafeArea()
            if let y = yer {
                sayfa(y).transition(.opacity)
            } else if let a = kapi {
                kapiGorunumu(a).transition(.opacity)
            } else if cekildi {
                gecenGorunumu.transition(.opacity)
            } else {
                onYuz.transition(.opacity)
            }
        }
        .environmentObject(bahce)
        .simultaneousGesture(DragGesture(minimumDistance: 0).onChanged { _ in bahce.uyan() }.onEnded { _ in dokunus += 1 }, isEnabled: yer == nil)
        .sheet(isPresented: $yerSec) { YerSecimi() }
        .onAppear(perform: ilkAcilis)
        .onReceive(yonlendirici.$sayfa) { s in
            guard let s else { return }
            kapi = nil; cekildi = false
            ac2(s)
        }
        .onChange(of: evre) { _, y in
            if y == .active { geldi() }
            if y == .background { gitti() }
        }
        .onChange(of: yer) { _, y in if y == nil { withAnimation(.easeInOut(duration: 1)) { bahce.karartma = 0 }; dokunus += 1; an = Date() } }
        .task(id: "\(dokunus)|\(cekildi)|\(kapi == nil)|\(yer == nil)") { await zamanla() }
        .task { while !Task.isCancelled { try? await Task.sleep(for: .seconds(20)); an = Date() } }
    }

    // MARK: Giriş, çıkış, zaman

    private func ilkAcilis() {
        bahce.uyan()
        switch Deneme.ekran {
        case "": if defter.kapiAcilsin() { kapiAc() }
        case "kapi": kapiAc()
        case "sakin": defter.halSoruldu()
        case "gecen": cekildi = true; gecen = icerik.gecen[5]
        case "hal": yer = .hal("daralmis")
        case "otur", "zikir": yer = .otur
        case "dua", "konu": yer = .dua
        case "dusun", "soru": yer = .dusun
        case "yaz": yer = .yaz("")
        case "yazdiklarim": yer = .yazdiklarim
        case "ayar": yer = .ayar
        case "zikirlerim": yer = .zikirlerim
        case "anaekran": yer = .anaEkran
        default: break
        }
        if soruVar { soruAni = Date() }
    }

    private func gitti() {
        if let s = soruAni, Date().timeIntervalSince(s) > 4, soruVar, yer == nil { defter.halSoruldu() }
        ayrilis = Date()
    }

    private func geldi() {
        bahce.uyan(); an = Date()
        guard let a = ayrilis else { return }
        ayrilis = nil
        guard Date().timeIntervalSince(a) > 8, yer == nil else { return }
        elleSor = false; cekildi = false; kildi = nil; soruAni = Date()
        kart = defter.sira("kart")
        if defter.kapiAcilsin() { kapiAc() }
    }

    private func kapiAc() {
        // ağır geçen günlerde uyaran değil, yatıştıran ayet karşılar
        let l = defter.agirGecti ? icerik.gecen : icerik.kapi
        withAnimation(.easeIn(duration: 1)) { kapi = l.sirayla(defter.sira("kapi")) }
    }

    private func kapiyiGec() {
        defter.kapiAcildi()
        soruAni = Date()
        withAnimation(.easeInOut(duration: 0.8)) { kapi = nil }
    }

    /// Dokunuştan sonra işler: kapı kendiliğinden açılır, yazılar çekilir, ayetler geçer. Ekran okuyucu açıkken beklemez.
    private func zamanla() async {
        guard yer == nil, !ekranOkuyucu, Deneme.ekran.isEmpty else { return }
        if kapi != nil {
            try? await Task.sleep(for: .seconds(7))
            if !Task.isCancelled { kapiyiGec() }
        } else if !cekildi {
            guard defter.yaziCekilsin else { return }
            try? await Task.sleep(for: .seconds(8))
            if !Task.isCancelled, !yerSec { cek() }
        } else if defter.ayetGecsin {
            try? await Task.sleep(for: .seconds(1.2))
            for _ in 0..<15 {
                if Task.isCancelled { return }
                withAnimation(.easeInOut(duration: 1.5)) { gecen = nil }
                try? await Task.sleep(for: .seconds(1.6))
                if Task.isCancelled { return }
                withAnimation(.easeInOut(duration: 1.9)) { gecen = icerik.gecen.sirayla(defter.sira("gecen")) }
                try? await Task.sleep(for: .seconds(10.5))
            }
        }
    }

    private func cek() { gecen = nil; withAnimation(.easeInOut(duration: 0.9)) { cekildi = true } }
    private func ac(_ y: Yer) { withAnimation(.easeInOut(duration: 0.6)) { yer = y } }
    /// Ana ekrandaki satırdan gelen istek
    private func ac2(_ s: String) {
        withAnimation(.easeInOut(duration: 0.4)) { yer = s == "otur" ? .otur : nil }
        Task { yonlendirici.sayfa = nil }
    }
    private func kapat() { withAnimation(.easeInOut(duration: 0.6)) { yer = nil } }

    @ViewBuilder private func sayfa(_ y: Yer) -> some View {
        switch y {
        case .hal(let k): HalSayfasi(hal: icerik.hal(k) ?? icerik.hal[0], git: ac, kapat: kapat)
        case .otur: OturSayfasi(git: ac, kapat: kapat)
        case .dua: DuaSayfasi(kapat: kapat)
        case .dusun: DusunSayfasi(git: ac, kapat: kapat)
        case .yaz(let s): YazSayfasi(soru: s, git: ac, kapat: kapat)
        case .yazdiklarim: YazdiklarimSayfasi(git: ac, kapat: kapat)
        case .zikirlerim: ZikirlerimSayfasi(kapat: kapat)
        case .ayar: AyarSayfasi(git: ac, kapat: kapat)
        case .bekleme: SonucEkrani(kapat: kapat)
        case .anaEkran: AnaEkranSayfasi(kapat: kapat)
        }
    }

    // MARK: Karşılayan ve geçen ayetler

    private func ayetGorunumu(_ a: Ayet, _ ar: CGFloat, _ meal: CGFloat) -> some View {
        VStack(spacing: 12) {
            Arapca(metin: a.ar, enBuyuk: ar, ortada: true)
            Text(a.meal.replacingOccurrences(of: "\n", with: " ")).yazi(meal, serif: true).multilineTextAlignment(.center)
            Text("\(a.kaynak) · meâlen").yazi(13.5)
        }
        .shadow(color: Color(0x07110f, 0.9), radius: 6)
        .shadow(color: Color(0x07110f, 0.6), radius: 14)
        .accessibilityElement(children: .combine)
    }

    private func kapiGorunumu(_ a: Ayet) -> some View {
        VStack { ayetGorunumu(a, 33, 24).padding(.top, 48); Spacer() }
            .padding(.horizontal, 26)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(.rect)
            .onTapGesture(perform: kapiyiGec)
            .accessibilityAction(named: "Devam et", kapiyiGec)
    }

    private var gecenGorunumu: some View {
        VStack {
            if let a = gecen { ayetGorunumu(a, 30, 21).id(a).padding(.top, 96).transition(.opacity) }
            Spacer()
        }
        .padding(.horizontal, 30)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .contentShape(.rect)
        .onTapGesture { withAnimation(.easeInOut(duration: 0.5)) { cekildi = false } }
        .accessibilityLabel("Yazıları geri getir")
        .accessibilityAddTraits(.isButton)
    }

    // MARK: Ön yüz

    private var onYuz: some View {
        VStack(spacing: 0) {
            HStack {
                Text(ustYazi).yazi(14.5, Renk.soluk)
                Spacer()
                Button { ac(.ayar) } label: {
                    Image(systemName: "gearshape").font(.system(size: 19)).foregroundStyle(Renk.soluk).frame(width: 48, height: 44).contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Ayarlar")
            }
            if soruVar { soru } else { sakin }
            namazSatiri
            simgeler
        }
        .padding(.horizontal, 22)
        .padding(.bottom, 8)
        .background {
            LinearGradient(stops: [.init(color: Color(0x0b1916, 0.15), location: 0), .init(color: Color(0x0b1916, 0.2), location: 0.55), .init(color: Color(0x0b1916, 0.85), location: 1)], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
                .contentShape(.rect)
                .onTapGesture(perform: cek)
                .accessibilityHidden(true)
        }
    }

    private var ustYazi: String {
        _ = an
        let v = defter.vakit.ad
        guard defter.namazSor, let t = defter.vakitler() else { return v }
        return v + "  ·  " + Vakit.siradaki(Vakit.dakika(defter.simdi()), t)
    }

    private var soru: some View {
        let v = defter.vakit, l = icerik.haller(v)
        return VStack(spacing: 0) {
            Text(icerik.soru[v.rawValue].sirayla(Calendar.current.ordinality(of: .day, in: .year, for: defter.simdi()) ?? 0))
                .yazi(26, serif: true).multilineTextAlignment(.center).padding(.top, 12)
                .allowsHitTesting(false)
            Spacer(minLength: 0)
            Cark(adlar: l.map(\.ad)) { i in
                defter.halSoruldu()
                defter.isle { $0.hal = l[i].k }
                elleSor = false; soruAni = nil
                ac(.hal(l[i].k))
            }
            Spacer(minLength: 0)
        }
    }

    /// Sorulmayan zamanlarda bulutların hizasında küçük bir kart durur; dokununca çark gelir
    private var sakin: some View {
        VStack {
            if defter.halSor != .hic {
                HStack {
                    Button { withAnimation { elleSor = true } } label: {
                        HStack(spacing: 12) {
                            Text(icerik.kart.sirayla(kart)).yazi(23, serif: true)
                            Text("›").yazi(23, Renk.altin)
                        }
                        .padding(.horizontal, 20)
                        .frame(minHeight: 58)
                        .background(Renk.kart, in: .rect(cornerRadius: 20))
                        .overlay { RoundedRectangle(cornerRadius: 20).strokeBorder(Renk.kenar) }
                    }
                    .buttonStyle(.plain)
                    .accessibilityHint("Hâlini seç")
                    Spacer()
                }
                .padding(.top, 104)
            }
            Spacer()
        }
    }

    @ViewBuilder private var namazSatiri: some View {
        if defter.namazSor, defter.vakitler() == nil, !yerSorulmasin {
            satir("Namaz vakitleri için yerini seç", ("Seç", { yerSec = true }), ("Gerek yok", { yerSorulmasin = true }))
        } else if defter.namazSor, let i = defter.farz {
            if kildi == i {
                satir("Allah kabul etsin.", ("Geri al", { defter.isle { $0.namaz.remove(i) }; withAnimation { kildi = nil } }))
            } else if !defter.bugun.namaz.contains(i) {
                satir("\(["Sabahı", "Öğleyi", "İkindiyi", "Akşamı", "Yatsıyı"][i]) kıldın mı?", ("Kıldım", {
                    defter.isle { $0.namaz.insert(i) }
                    withAnimation { kildi = i }
                    bahce.sevin(defter.bugun.cicek)
                }))
            }
        }
    }

    private func satir(_ yazi: String, _ dugmeler: (String, () -> Void)...) -> some View {
        HStack(spacing: 4) {
            Text(yazi).yazi(16)
            Spacer(minLength: 8)
            ForEach(dugmeler.indices, id: \.self) { i in
                Button(action: dugmeler[i].1) {
                    Text(dugmeler[i].0).yazi(16, i == 0 ? Renk.altin : Renk.soluk, kalin: i == 0).padding(.horizontal, 10).frame(minHeight: 48).contentShape(.rect)
                }
                .buttonStyle(.plain)
            }
        }
        .frame(minHeight: 50)
    }

    private var simgeler: some View {
        HStack(spacing: 0) {
            ForEach([("Otur", Simge.Tur.otur, Yer.otur), ("Dua", .dua, .dua), ("Düşün", .dusun, .dusun), ("Yaz", .yaz, .yaz(""))], id: \.0) { ad, tur, y in
                Button { ac(y) } label: {
                    VStack(spacing: 5) { Simge(tur: tur); Text(ad).yazi(13.5, Renk.soluk) }
                        .frame(maxWidth: .infinity, minHeight: 60).contentShape(.rect)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.top, 4)
    }
}
