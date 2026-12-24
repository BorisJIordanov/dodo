import CoreLocation
import XCTest
@testable import Dodo

final class ServerTests: XCTestCase {

    private let memory = FakeMemory()
    private lazy var server = Server(memory: memory, configuration: FakeDodo.configuration)

    override func setUp() async throws {
        FakeDodo.reset()
        try await server.signIn(address: "https://dodo.example", email: "ana@dodo.example", password: "secret")
    }

    func testSignsInAndReadsTheScreen() async throws {
        FakeDodo.cars = Samples.car
        XCTAssertEqual(memory.deviceToken, "phone")
        let screen = try await server.carScreen()
        XCTAssertEqual(screen.parked.first?.spot, "05")
        XCTAssertEqual(screen.parked.first?.costSoFar, 4)
        XCTAssertEqual(screen.lots[0].location?.latitude, 42.6967)
        XCTAssertNil(screen.lots[1].location)
    }

    func testRenewsAnExpiredTokenOnceForAllCalls() async throws {
        FakeDodo.valid = 5
        try await withThrowingTaskGroup(of: CarScreenData.self) { calls in
            for _ in 0..<4 { calls.addTask { [server] in try await server.carScreen() } }
            try await calls.waitForAll()
        }
        XCTAssertEqual(FakeDodo.renewals, 1)
    }

    func testSignsOutWhenTheServerForgetsThePhone() async {
        FakeDodo.valid = 5
        FakeDodo.knowsPhone = false
        await expect(.signedOut) { try await self.server.carScreen() }
        XCTAssertNil(memory.deviceToken)
        await expect(.signedOut) { try await self.server.carScreen() }
    }

    func testARefusalOrNoConnectionIsNotASignOut() async {
        await expect(.refused(409)) { try await self.server.cancel("b1") }
        FakeDodo.isReachable = false
        await expect(.noConnection) { try await self.server.carScreen() }
        XCTAssertEqual(memory.deviceToken, "phone")
    }

    func testSigningOutForgetsThePhoneEvenWithoutAConnection() async {
        FakeDodo.isReachable = false
        await server.signOut()
        XCTAssertNil(memory.deviceToken)
        XCTAssertEqual(memory.address, "https://dodo.example")
    }

    private func expect<T>(_ expected: ServerError, _ action: () async throws -> T) async {
        do {
            _ = try await action()
            XCTFail("Should have failed with \(expected)")
        } catch {
            XCTAssertEqual(error as? ServerError, expected)
        }
    }
}

@MainActor
final class DriveTests: XCTestCase {

    private func drive(at car: CLLocation? = nil) -> Drive {
        FakeDodo.reset()
        let server = Server(memory: FakeMemory(address: "https://dodo.example", deviceToken: "phone"),
                            configuration: FakeDodo.configuration)
        return Drive(server: server, whereIsTheCar: { car })
    }

    func testNoticesACarThatEntersButNotOneThatWasInside() async {
        let drive = drive()
        var arrivals: [String] = []
        drive.onArrival = { arrivals.append($0.spot) }
        FakeDodo.cars = Samples.car
        await drive.refresh()
        XCTAssertEqual(arrivals, [])
        FakeDodo.cars = ""
        await drive.refresh()
        FakeDodo.cars = Samples.car
        await drive.refresh()
        await drive.refresh()
        XCTAssertEqual(arrivals, ["05"])
    }

    func testKeepsTheSpotWithoutASignal() async {
        let drive = drive()
        FakeDodo.cars = Samples.car
        await drive.refresh()
        FakeDodo.isReachable = false
        await drive.refresh()
        XCTAssertEqual(drive.data?.parked.first?.spot, "05")
        XCTAssertNotNil(drive.staleSince)
    }

    func testTheDriversOwnThingsComeFirst() async {
        let drive = drive(at: CLLocation(latitude: 42.70, longitude: 23.32))
        FakeDodo.cars = Samples.car
        let id = await drive.bookNow(Lot(id: "l1", name: "", standard: .init(free: 1, total: 1),
                                         ev: .init(free: 0, total: 0), price: .init(type: "HOURLY", rate: 2)))
        XCTAssertEqual(id, "b1")
        let rows = CarRow.all(drive, now: Date())
        XCTAssertEqual(rows.map(\.title), ["Място 05, зона A", "Място 12, зона B", "Паркинг Център", "Паркинг Парка"])
        XCTAssertEqual(rows[2].text, "400 м · 11 от 23 свободни · 2,00 € на час")
        XCTAssertEqual(rows[3].text, "Няма места · 8,00 € на ден")
    }
}
