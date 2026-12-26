import Foundation

/// Ana ekrandaki bir satır
struct Kisayol: Codable, Hashable, Identifiable {
    enum Tur: String, Codable { case uygulama, kisi, kestirme, sayfa }
    let id: String
    var ad: String
    /// Açılacak adres; uygulamanın kendi sayfalarında boş
    let adres: String
    var tur: Tur = .uygulama

    /// Araç takımındaki satıra dokununca bu adresle önce Sadece Telefon açılır, o da asıl uygulamayı açar
    var gecis: URL {
        var c = URLComponents()
        c.scheme = "sadecetelefon"; c.host = "ac"; c.path = "/" + id
        return c.url!
    }

    static func kimlik(_ u: URL) -> String? {
        guard u.scheme == "sadecetelefon", u.host() == "ac" else { return nil }
        let s = u.lastPathComponent
        return s.isEmpty || s == "/" ? nil : s
    }

    static func kisi(_ ad: String, _ numara: String) -> Kisayol? {
        let n = numara.filter { $0.isASCII && ($0.isNumber || $0 == "+") }
        guard n.count >= 3, !ad.isEmpty else { return nil }
        return Kisayol(id: "kisi-" + n.filter(\.isNumber), ad: ad, adres: "tel:" + n, tur: .kisi)
    }

    static func kestirme(_ ad: String) -> Kisayol? {
        let t = ad.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return nil }
        var c = URLComponents(string: "shortcuts://run-shortcut")!
        c.queryItems = [URLQueryItem(name: "name", value: t)]
        // kimlik adres içinde taşınır: harf ve rakam dışı bir şey kalmasın
        let k = t.unicodeScalars.map { String($0.value, radix: 16) }.joined(separator: "x")
        return Kisayol(id: "kestirme-" + k, ad: t, adres: c.url!.absoluteString, tur: .kestirme)
    }

    /// Telefon ve Kamera bilerek yok: iPhone bunları başka uygulamadan güvenilir açtırmıyor, Dock'ta durmalılar.
    static let katalog: [Kisayol] = [
        ("yolum", "Ahiret Yolum", ""), ("otur", "Otur, zikret", ""),
        ("mesajlar", "Mesajlar", "sms:"), ("whatsapp", "WhatsApp", "whatsapp://"), ("telegram", "Telegram", "tg://"),
        ("takvim", "Takvim", "calshow://"), ("notlar", "Notlar", "mobilenotes://"), ("animsatici", "Anımsatıcılar", "x-apple-reminderkit://"),
        ("harita", "Harita", "maps://"), ("googleharita", "Google Haritalar", "comgooglemaps://"),
        ("posta", "Mail", "message://"), ("gmail", "Gmail", "googlegmail://"),
        ("fotograf", "Fotoğraflar", "photos-redirect://"), ("dosyalar", "Dosyalar", "shareddocuments://"), ("drive", "Google Drive", "googledrive://"),
        ("saat", "Saat", "clock-alarm://"), ("hesap", "Hesap Makinesi", "calc://"), ("hava", "Hava Durumu", "weather://"),
        ("muzik", "Müzik", "music://"), ("spotify", "Spotify", "spotify://"), ("chrome", "Chrome", "googlechrome://"),
        ("instagram", "Instagram", "instagram://"), ("youtube", "YouTube", "youtube://"), ("tiktok", "TikTok", "tiktok://"), ("x", "X", "twitter://")
    ].map { Kisayol(id: $0.0, ad: $0.1, adres: $0.2, tur: $0.2.isEmpty ? .sayfa : .uygulama) }

    static let ilk = ["mesajlar", "whatsapp", "takvim", "notlar", "harita", "yolum"].compactMap { k in katalog.first { $0.id == k } }
}

struct TakimAyari: Codable, Equatable {
    var saat = true
    var vakit = true
    var ortada = false
}

/// Uygulama ile araç takımının birlikte okuduğu kayıt
struct Paylasim {
    static let grup = "group.com.sadecetelefon.deneme"
    static let enCok = 8
    static let ortak = Paylasim(UserDefaults(suiteName: grup) ?? .standard)
    let depo: UserDefaults
    init(_ d: UserDefaults) { depo = d }

    private func oku<T: Decodable>(_ k: String, _ t: T.Type) -> T? { depo.data(forKey: k).flatMap { try? JSONDecoder().decode(t, from: $0) } }
    private func yaz<T: Encodable>(_ k: String, _ v: T) { if let d = try? JSONEncoder().encode(v) { depo.set(d, forKey: k) } }

    var kisayollar: [Kisayol] {
        get { oku("kisayollar", [Kisayol].self) ?? Kisayol.ilk }
        nonmutating set { yaz("kisayollar", newValue) }
    }
    var ayar: TakimAyari {
        get { oku("takimAyari", TakimAyari.self) ?? TakimAyari() }
        nonmutating set { yaz("takimAyari", newValue) }
    }
    var yer: (enlem: Double, boylam: Double)? {
        get {
            guard let e = depo.object(forKey: "enlem") as? Double, let b = depo.object(forKey: "boylam") as? Double else { return nil }
            return (e, b)
        }
        nonmutating set { depo.set(newValue?.enlem, forKey: "enlem"); depo.set(newValue?.boylam, forKey: "boylam") }
    }
}
