import CoreLocation
import Foundation

/// Signs the driver in, once for the phone and the car. Then shows the drivers' web app.
@MainActor
final class PhoneModel: ObservableObject {

    enum Screen: Equatable {
        case opening, signIn, app(Page), offline
    }

    /// - Note: a new id makes the web app start again.
    struct Page: Equatable {
        let id = UUID()
        var address: String
        /// Nil without a connection. The web app still has the last data and its own token.
        var token: String?
    }

    @Published private(set) var screen = Screen.opening
    private let server: Server
    private let locations = CLLocationManager()

    init(server: Server) {
        self.server = server
    }

    func open() async {
        guard let address = await server.address, await server.isSignedIn else {
            screen = .signIn
            return
        }
        do {
            screen = .app(Page(address: address, token: try await server.freshToken()))
        } catch ServerError.signedOut {
            screen = .signIn
        } catch {
            screen = .app(Page(address: address, token: nil))
        }
    }

    var lastAddress: String {
        get async { await server.address ?? "" }
    }

    /// - Returns: what went wrong, or nil
    func signIn(address typed: String, email: String, password: String) async -> String? {
        let address: String
        switch Address.read(typed) {
        case .good(let url): address = url
        case .wrong: return "Адресът не е верен. Пример: https://dodo.example"
        case .needsHttps: return "Адрес извън домашната мрежа трябва да започва с https."
        }
        do {
            try await server.signIn(address: address, email: email.trimmingCharacters(in: .whitespaces), password: password)
        } catch ServerError.noConnection {
            return "Няма връзка с dodo. Проверете адреса и мрежата."
        } catch ServerError.refused(401) {
            return "Грешен имейл или парола."
        } catch ServerError.refused(409) {
            return "Този профил е за служител. Приложението е за шофьори."
        } catch {
            return "Нещо се обърка. Опитайте пак след малко."
        }
        // For putting the nearest lots first. Everything works without it.
        locations.requestWhenInUseAuthorization()
        await open()
        return nil
    }

    /// Messages from the web app. See app.js.
    func hear(_ message: WebApp.Message) {
        switch message {
        case .signedOut:
            screen = .signIn
            Task { await server.signOut() }
        case .expired:
            Task { await open() }
        case .didNotOpen:
            screen = .offline
        }
    }
}
