import CoreLocation
import Foundation

/// The answer of /api/me/car-screen.
struct CarScreenData: Decodable, Equatable {
    var parked: [ParkedCar]
    var bookings: [Booking]
    /// Why the driver cannot book: NO_CAR, LIMIT_REACHED or something that a newer server may add.
    var obstacle: String?
    var lots: [Lot]

    func lot(_ id: String) -> Lot? { lots.first { $0.id == id } }

    static func read(_ json: Data) throws -> CarScreenData {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .custom { decoder in
            let text = try decoder.singleValueContainer().decode(String.self)
            // The server sends as many digits after the second as it has, and none for whole seconds.
            let wholeSeconds = text.replacingOccurrences(of: #"\.\d+"#, with: "", options: .regularExpression)
            guard let date = ISO8601DateFormatter().date(from: wholeSeconds) else {
                throw DecodingError.dataCorrupted(.init(codingPath: decoder.codingPath, debugDescription: text))
            }
            return date
        }
        return try decoder.decode(CarScreenData.self, from: json)
    }
}

struct ParkedCar: Decodable, Equatable {
    var id: String
    var plate: String
    var lotId: String
    var lot: String
    var zone: String
    var spot: String
    var status: String
    var pricing: String
    var entryTime: Date
    var amount: Decimal?
    var costSoFar: Decimal?
}

struct Booking: Decodable, Equatable {
    var id: String
    var lotId: String
    var lot: String
    var zone: String
    var spot: String
    var heldFrom: Date
    var heldUntil: Date
}

struct Lot: Decodable, Equatable {
    struct Point: Decodable, Equatable {
        var latitude: Double
        var longitude: Double
    }

    struct Spots: Decodable, Equatable {
        var free: Int
        var total: Int
    }

    struct Price: Decodable, Equatable {
        var type: String
        var rate: Decimal
    }

    var id: String
    var name: String
    var address: String?
    var location: Point?
    var standard: Spots
    var ev: Spots
    var price: Price

    /// Spots with a charger are offered only where there are no others.
    var offered: Spots { standard.total > 0 ? standard : ev }
    var offeredType: String { standard.total > 0 ? "STANDARD" : "EV" }

    /// In a straight line, in metres.
    func distance(from car: CLLocation) -> Double? {
        location.map { CLLocation(latitude: $0.latitude, longitude: $0.longitude).distance(from: car) }
    }
}
