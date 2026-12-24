import CoreLocation
import Foundation

/// What the car screens show, kept fresh while they are open.
@MainActor
final class Drive {

    /// The entrance hands out a spot while the car waits, so it must show up soon.
    private static let refreshEvery: Duration = .seconds(10)

    private let server: Server
    private let whereIsTheCar: () -> CLLocation?
    /// Nil until the first answer. A car that was inside before that has not just arrived.
    private var knownCars: Set<String>?
    private var following: Task<Void, Never>?

    /// The last answer. It stays while there is no signal, because a spot is needed underground.
    private(set) var data: CarScreenData?
    private(set) var readAt: Date?
    private(set) var problem: ServerError?

    var onChange: () -> Void = {}
    var onArrival: (ParkedCar) -> Void = { _ in }

    init(server: Server, whereIsTheCar: @escaping () -> CLLocation?) {
        self.server = server
        self.whereIsTheCar = whereIsTheCar
    }

    var isLoading: Bool { data == nil && problem == nil }
    /// When the data was true, if it may not be any more.
    var staleSince: Date? { problem == nil ? nil : readAt }

    /// The nearest first when the place of the car is known, otherwise in the server's order.
    var lotsByDistance: [(lot: Lot, distance: Double?)] {
        let car = whereIsTheCar()
        let lots = (data?.lots ?? []).map { lot in (lot: lot, distance: car.flatMap(lot.distance)) }
        return lots.enumerated().sorted { a, b in
            (a.element.distance ?? .infinity, a.offset) < (b.element.distance ?? .infinity, b.offset)
        }.map(\.element)
    }

    func follow() {
        following?.cancel()
        following = Task { [weak self] in
            while !Task.isCancelled {
                await self?.refresh()
                try? await Task.sleep(for: Self.refreshEvery)
            }
        }
    }

    func stop() {
        following?.cancel()
        following = nil
    }

    func refresh() async {
        do {
            let fresh = try await server.carScreen()
            (data, readAt, problem) = (fresh, Date(), nil)
        } catch {
            problem = error as? ServerError ?? .noConnection
            if problem == .signedOut { (data, readAt, knownCars) = (nil, nil, nil) }
        }
        onChange()
        guard problem == nil, let cars = data?.parked else { return }
        let arrived = cars.first { knownCars?.contains($0.id) == false }
        knownCars = Set(cars.map(\.id))
        if let arrived { onArrival(arrived) }
    }

    /// - Returns: the new booking, or nil when somebody else took the last spot or there is no connection
    func bookNow(_ lot: Lot) async -> String? {
        let id = try? await server.bookNow(lot)
        await refresh()
        return id
    }

    /// - Returns: whether it is cancelled
    func cancel(_ bookingId: String) async -> Bool {
        let isCancelled = (try? await server.cancel(bookingId)) != nil
        await refresh()
        return isCancelled
    }
}
