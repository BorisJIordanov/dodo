import Foundation

/// One line in the list. Kept apart from CarPlay's own classes, which cannot be compared or tested.
struct CarRow: Equatable {
    enum Group: String, CaseIterable {
        case cars = "Паркирана кола"
        case bookings = "Резервации"
        case lots = "Паркинги"

        var symbol: String {
            switch self {
            case .cars: return "car.fill"
            case .bookings: return "clock.fill"
            case .lots: return "parkingsign.circle.fill"
            }
        }
    }

    var group: Group
    var id: String
    var title: String
    var text: String

    /// The driver's own things first, then the lots.
    @MainActor
    static func all(_ drive: Drive, now: Date) -> [CarRow] {
        guard let data = drive.data else { return [] }
        let cars = data.parked.map { car in
            CarRow(group: .cars, id: car.id, title: "Място \(car.spot), зона \(car.zone)",
                   text: "\(Words.duration(from: car.entryTime, to: now)), \(Words.cost(car))")
        }
        let bookings = data.bookings.map { booking in
            CarRow(group: .bookings, id: booking.id, title: "Място \(booking.spot), зона \(booking.zone)",
                   text: Words.held(booking, now: now))
        }
        let lots = drive.lotsByDistance.map { lot, distance in
            CarRow(group: .lots, id: lot.id, title: lot.name,
                   text: [distance.map(Words.distance), Words.room(lot, staleSince: drive.staleSince), Words.price(lot)]
                       .compactMap { $0 }.joined(separator: " · "))
        }
        return cars + bookings + lots
    }
}

struct CarFact: Equatable {
    var name: String
    var value: String
}

enum CarFacts {

    static func of(_ car: ParkedCar, now: Date) -> [CarFact] {
        [
            CarFact(name: "Място \(car.spot), зона \(car.zone)", value: car.lot),
            CarFact(name: "Престой", value: Words.duration(from: car.entryTime, to: now)),
            CarFact(name: "Дотук", value: Words.cost(car)),
        ] + (Words.warning(car).map { [CarFact(name: "Внимание", value: $0)] } ?? [])
    }

    static func of(_ booking: Booking, now: Date) -> [CarFact] {
        [
            CarFact(name: "Място \(booking.spot), зона \(booking.zone)", value: booking.lot),
            CarFact(name: "Кога", value: Words.held(booking, now: now)),
        ]
    }

    static func of(_ lot: Lot, obstacle: String?, staleSince: Date?) -> [CarFact] {
        [
            CarFact(name: "Свободно", value: Words.room(lot, staleSince: staleSince)),
            CarFact(name: "Цена", value: Words.price(lot)),
            CarFact(name: "Резервация", value: Words.booking(lot, obstacle: obstacle)),
            CarFact(name: "Адрес", value: lot.address ?? "Не е посочен"),
        ]
    }

    /// Apple Maps with the way to the entrance. Nil when nobody has said where the lot is.
    static func maps(_ lot: Lot) -> URL? {
        guard let destination = lot.location.map({ "\($0.latitude),\($0.longitude)" }) ?? lot.address else { return nil }
        var url = URLComponents(string: "https://maps.apple.com/")!
        url.queryItems = [URLQueryItem(name: "daddr", value: destination), URLQueryItem(name: "dirflg", value: "d")]
        return url.url
    }
}
