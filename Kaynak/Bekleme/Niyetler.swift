import AppIntents
import Foundation

/// Kestirmeler otomasyonu: "Instagram açıldığında" → Araya gir
struct ArayaGir: AppIntent {
    static let title: LocalizedStringResource = "Araya gir"
    static let description = IntentDescription("Seçilen uygulama açılırken bekleme ekranını gösterir.")
    // Geçerli izin varsa arka planda sessizce biter, yoksa uygulamayı öne getirir.
    static var supportedModes: IntentModes { [.background, .foreground(.dynamic)] }

    @Parameter(title: "Uygulama") var hedef: Hedef

    static var parameterSummary: some ParameterSummary { Summary("\(\.$hedef) açılırken araya gir") }

    @MainActor
    func perform() async throws -> some IntentResult {
        let kayit = Kayit.ortak
        if kayit.izinVar(hedef) {
            kayit.yaz(hedef, .sessiz)
            return .result()
        }
        let an = Date()
        kayit.yaz(hedef, .tetik)
        guard systemContext.currentMode.canContinueInForeground else {
            kayit.yaz(hedef, .one, "sistem izin vermedi")
            return .result()
        }
        do {
            try await continueInForeground(alwaysConfirm: false)
            Durum.ortak.basla(hedef, tetik: an)
        } catch {
            kayit.yaz(hedef, .one, error.localizedDescription)
        }
        return .result()
    }
}

/// Kestirmeler otomasyonu: "Instagram kapatıldığında" → Çıkışı yaz
struct CikisiYaz: AppIntent {
    static let title: LocalizedStringResource = "Çıkışı yaz"
    static let description = IntentDescription("Seçilen uygulamadan çıkıldığını kaydeder.")
    static var supportedModes: IntentModes { .background }

    @Parameter(title: "Uygulama") var hedef: Hedef

    static var parameterSummary: some ParameterSummary { Summary("\(\.$hedef) çıkışını yaz") }

    @MainActor
    func perform() async throws -> some IntentResult {
        Kayit.ortak.yaz(hedef, .kapandi)
        return .result()
    }
}
