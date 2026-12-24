import Foundation
@testable import Dodo

final class FakeMemory: Memory {
    var address: String?
    var deviceToken: String?

    init(address: String? = nil, deviceToken: String? = nil) {
        self.address = address
        self.deviceToken = deviceToken
    }
}

/// Answers of the real server, shortened.
enum Samples {
    static let car = """
        {"id": "s1", "plate": "CB4417KT", "lotId": "l1", "lot": "Паркинг Център", "spotId": "p5", "zone": "A",
        "spot": "05", "status": "ACTIVE", "pricing": "NORMAL", "entryTime": "2027-01-15T12:00:00.123456Z",
        "exitTime": null, "amount": null, "costSoFar": 4.00, "spotCheckPending": false}
        """
    static let booking = """
        {"id": "b1", "lotId": "l1", "lot": "Паркинг Център", "zone": "B", "spot": "12",
        "start": "2027-01-15T12:00:00Z", "end": "2027-01-15T14:00:00Z",
        "heldFrom": "2027-01-15T11:45:00Z", "heldUntil": "2027-01-15T12:30:00Z"}
        """
    static let lots = """
        {"id": "l1", "name": "Паркинг Център", "address": "ул. Примерна 1, София",
        "location": {"latitude": 42.6967, "longitude": 23.3215}, "standard": {"free": 11, "total": 23},
        "ev": {"free": 1, "total": 4}, "price": {"type": "HOURLY", "rate": 2.00, "nextChange": null}},
        {"id": "l2", "name": "Паркинг Парка", "address": null, "location": null,
        "standard": {"free": 0, "total": 10}, "ev": {"free": 2, "total": 2},
        "price": {"type": "DAILY", "rate": 8.00, "nextChange": null}}
        """

    static func screen(cars: String = "", bookings: String = "") -> String {
        "{\"parked\": [\(cars)], \"bookings\": [\(bookings)], \"obstacle\": null, \"lots\": [\(lots)]}"
    }

    static func data(cars: String = "", bookings: String = "") throws -> CarScreenData {
        try .read(Data(screen(cars: cars, bookings: bookings).utf8))
    }
}

/// Plays dodo without a network.
final class FakeDodo: URLProtocol {
    /// Which token dodo accepts at the moment. Every renewal gives the next one.
    nonisolated(unsafe) static var valid = 1
    nonisolated(unsafe) static var knowsPhone = true
    nonisolated(unsafe) static var isReachable = true
    nonisolated(unsafe) static var cars = ""
    nonisolated(unsafe) static var bookings = ""
    nonisolated(unsafe) static var renewals = 0
    private static let lock = NSLock()

    static func reset() {
        (valid, knowsPhone, isReachable, cars, bookings, renewals) = (1, true, true, "", "", 0)
    }

    static var configuration: URLSessionConfiguration {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [FakeDodo.self]
        return configuration
    }

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        Self.lock.lock()
        let answer = answer()
        Self.lock.unlock()
        guard let (status, body) = answer else {
            client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet))
            return
        }
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data(body.utf8))
        client?.urlProtocolDidFinishLoading(self)
    }

    private func answer() -> (Int, String)? {
        guard Self.isReachable else { return nil }
        switch request.url!.path {
        case "/api/auth/devices":
            return (201, "{\"deviceToken\": \"phone\", \"token\": \"t\(Self.valid)\"}")
        case "/api/auth/devices/token":
            guard Self.knowsPhone else { return (401, "{}") }
            Self.valid += 1
            Self.renewals += 1
            return (200, "{\"token\": \"t\(Self.valid)\"}")
        case "/api/auth/devices/sign-out":
            return (204, "")
        default:
            guard request.value(forHTTPHeaderField: "Authorization") == "Bearer t\(Self.valid)" else { return (401, "{}") }
        }
        switch request.url!.path {
        case "/api/me/car-screen":
            return (200, Samples.screen(cars: Self.cars, bookings: Self.bookings))
        case "/api/me/reservations":
            Self.bookings = Samples.booking
            return (201, Samples.booking)
        default:
            return (409, "{\"detail\": \"No\"}")
        }
    }
}
