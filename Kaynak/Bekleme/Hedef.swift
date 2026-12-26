import AppIntents
import Foundation

/// Denemede önünde durulacak uygulamalar. Geri dönüş, uygulamanın kendi bağlantı adresiyle yapılır.
enum Hedef: String, AppEnum, CaseIterable, Codable {
    case instagram, youtube, tiktok, x

    static var typeDisplayRepresentation: TypeDisplayRepresentation = "Uygulama"
    static var caseDisplayRepresentations: [Hedef: DisplayRepresentation] = [
        .instagram: "Instagram",
        .youtube: "YouTube",
        .tiktok: "TikTok",
        .x: "X"
    ]

    var ad: String {
        switch self {
        case .instagram: return "Instagram"
        case .youtube: return "YouTube"
        case .tiktok: return "TikTok"
        case .x: return "X"
        }
    }

    var adres: URL {
        switch self {
        case .instagram: return URL(string: "instagram://")!
        case .youtube: return URL(string: "youtube://")!
        case .tiktok: return URL(string: "tiktok://")!
        case .x: return URL(string: "twitter://")!
        }
    }
}
