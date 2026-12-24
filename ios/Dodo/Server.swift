import Foundation

enum ServerError: Error, Equatable {
    /// Nobody is signed in on this phone, or the server does not accept the phone any more.
    case signedOut
    case noConnection
    /// The server answered, but did not do it.
    case refused(Int)
}

/// Talks to dodo for the phone and the car. The phone holds a long-lived device token and gets a
/// short-lived one with it when needed.
actor Server {

    /// The same as in TemporaryReservation.java.
    static let holdMinutes = 30
    private static let bookedFor: TimeInterval = 2 * 60 * 60

    static let shared = Server(memory: PhoneMemory())

    private let memory: Memory
    private let web: URLSession
    private var token: String?
    private var renewal: Task<String, Error>?

    init(memory: Memory, configuration: URLSessionConfiguration = .ephemeral) {
        self.memory = memory
        configuration.timeoutIntervalForRequest = 8
        // A redirect would carry the token somewhere else.
        web = URLSession(configuration: configuration, delegate: NoRedirects(), delegateQueue: nil)
    }

    var address: String? { memory.address }
    var isSignedIn: Bool { memory.deviceToken != nil }

    /// - Parameter address: from `Address.good`
    func signIn(address: String, email: String, password: String) async throws {
        struct Answer: Decodable {
            var deviceToken: String
            var token: String
        }
        let answer: Answer = try decode(await send(address, "POST", "/api/auth/devices", nil,
                                                   ["email": email, "password": password]))
        memory.address = address
        memory.deviceToken = answer.deviceToken
        token = answer.token
    }

    /// Works without a connection too. Then the server forgets the phone after 90 days.
    func signOut() async {
        guard let address = memory.address, let deviceToken = memory.deviceToken else { return }
        forget()
        _ = try? await send(address, "POST", "/api/auth/devices/sign-out", nil, ["deviceToken": deviceToken])
    }

    func carScreen() async throws -> CarScreenData {
        let answer = try await call("GET", "/api/me/car-screen")
        do {
            return try CarScreenData.read(answer)
        } catch {
            throw ServerError.noConnection
        }
    }

    /// Books the best free spot from this moment. The server picks it and keeps it for `holdMinutes`.
    ///
    /// - Returns: the id of the booking
    func bookNow(_ lot: Lot, now: Date = Date()) async throws -> String {
        struct Answer: Decodable {
            var id: String
        }
        let time = ISO8601DateFormatter()
        let answer: Answer = try decode(await call("POST", "/api/me/reservations", [
            "lotId": lot.id, "type": lot.offeredType,
            "start": time.string(from: now), "end": time.string(from: now.addingTimeInterval(Self.bookedFor)),
        ]))
        return answer.id
    }

    func cancel(_ bookingId: String) async throws {
        _ = try await call("POST", "/api/me/reservations/\(bookingId)/cancellation")
    }

    /// A token that the server accepts now.
    func freshToken() async throws -> String {
        try await renew(refused: token)
    }

    private func call(_ method: String, _ path: String, _ body: [String: String]? = nil) async throws -> Data {
        guard let address = memory.address else { throw ServerError.signedOut }
        let current: String
        if let token { current = token } else { current = try await renew(refused: nil) }
        do {
            return try await send(address, method, path, current, body)
        } catch ServerError.refused(401) {
            return try await send(address, method, path, renew(refused: current), body)
        }
    }

    /// - Parameter refused: the token that did not work. If another call has already replaced it, there is nothing to do.
    private func renew(refused: String?) async throws -> String {
        if let token, token != refused { return token }
        if let renewal { return try await renewal.value }
        guard let address = memory.address, let deviceToken = memory.deviceToken else { throw ServerError.signedOut }
        let task = Task {
            struct Answer: Decodable {
                var token: String
            }
            defer { renewal = nil }
            do {
                let answer: Answer = try decode(await send(address, "POST", "/api/auth/devices/token", nil,
                                                           ["deviceToken": deviceToken]))
                // Somebody may have signed out meanwhile.
                guard memory.deviceToken == deviceToken else { throw ServerError.signedOut }
                token = answer.token
                return answer.token
            } catch ServerError.refused(401) {
                if memory.deviceToken == deviceToken { forget() }
                throw ServerError.signedOut
            }
        }
        renewal = task
        return try await task.value
    }

    private func forget() {
        memory.deviceToken = nil
        token = nil
    }

    private func send(_ address: String, _ method: String, _ path: String, _ token: String?,
                      _ body: [String: String]?) async throws -> Data {
        guard let url = URL(string: address + path) else { throw ServerError.noConnection }
        var request = URLRequest(url: url)
        request.httpMethod = method
        if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let body {
            request.httpBody = try JSONEncoder().encode(body)
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await web.data(for: request)
        } catch {
            throw ServerError.noConnection
        }
        guard let status = (response as? HTTPURLResponse)?.statusCode else { throw ServerError.noConnection }
        guard (200..<300).contains(status) else { throw ServerError.refused(status) }
        return data
    }

    /// Something else may answer at this address, such as the sign-in page of a hotel Wi-Fi.
    private func decode<T: Decodable>(_ data: Data) throws -> T {
        do {
            return try JSONDecoder().decode(T.self, from: data)
        } catch {
            throw ServerError.noConnection
        }
    }
}

private final class NoRedirects: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest) async -> URLRequest? {
        nil
    }
}
