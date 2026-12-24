import Foundation

enum Address: Equatable {
    case good(String)
    case wrong
    /// A password would travel unprotected over the internet.
    case needsHttps

    /// Accepts what people type: with or without https, and with a page at the end.
    static func read(_ typed: String) -> Address {
        let text = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        let hasScheme = text.contains("://")
        guard !text.contains(where: \.isWhitespace),
              let parts = URLComponents(string: hasScheme ? text : "https://\(text)"),
              let host = parts.host, !host.isEmpty else { return .wrong }
        let isHome = isHomeNetwork(host)
        let scheme = hasScheme ? parts.scheme?.lowercased() : (isHome ? "http" : "https")
        guard let scheme, scheme == "http" || scheme == "https" else { return .wrong }
        if scheme == "http" && !isHome { return .needsHttps }
        return .good("\(scheme)://\(host)" + (parts.port.map { ":\($0)" } ?? ""))
    }

    private static func isHomeNetwork(_ host: String) -> Bool {
        host == "localhost" || host.hasSuffix(".local") || host.range(
            of: #"^((127|10)(\.\d{1,3}){3}|192\.168(\.\d{1,3}){2}|172\.(1[6-9]|2\d|3[01])(\.\d{1,3}){2})$"#,
            options: .regularExpression) != nil
    }
}
