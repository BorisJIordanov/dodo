import XCTest
@testable import Dodo

/// The same expectations as in WordsTest.kt and AddressTest.kt.
final class WordsTests: XCTestCase {

    private let sofia = TimeZone(identifier: "Europe/Sofia")!
    private let noon = ISO8601DateFormatter().date(from: "2027-01-15T12:00:00Z")!

    func testMoneyAndPrices() throws {
        let lots = try Samples.data().lots
        XCTAssertEqual(Words.money(Decimal(string: "1234.5")!), "1234,50 €")
        XCTAssertEqual(Words.price(lots[0]), "2,00 € на час")
        XCTAssertEqual(Words.room(lots[0], staleSince: noon, zone: sofia), "11 от 23 свободни (в 14:00)")
    }

    func testDurations() {
        XCTAssertEqual(Words.duration(from: noon, to: noon - 5), "0 мин")
        XCTAssertEqual(Words.duration(from: noon, to: noon + 59 * 60 + 59), "59 мин")
        XCTAssertEqual(Words.duration(from: noon, to: noon + 7200), "2 ч")
        XCTAssertEqual(Words.duration(from: noon, to: noon + 72 * 60), "1 ч 12 мин")
        XCTAssertEqual(Words.duration(from: noon, to: noon + 26 * 3600), "1 д 2 ч")
    }

    func testHowLongASpotIsKept() throws {
        let booking = try XCTUnwrap(Samples.data(bookings: Samples.booking).bookings.first)
        XCTAssertEqual(Words.held(booking, now: noon, zone: sofia), "Пазим го до 14:30")
        XCTAssertEqual(Words.held(booking, now: noon - 3600, zone: sofia), "Днес, от 13:45 до 14:30")
        XCTAssertEqual(Words.held(booking, now: noon - 86_400, zone: sofia), "Утре, от 13:45 до 14:30")
        XCTAssertEqual(Words.held(booking, now: noon - 3 * 86_400, zone: sofia), "15 януари, от 13:45 до 14:30")
    }

    func testNavigatesToTheEntrance() throws {
        let lots = try Samples.data().lots
        XCTAssertEqual(CarFacts.maps(lots[0])?.absoluteString, "https://maps.apple.com/?daddr=42.6967,23.3215&dirflg=d")
        XCTAssertNil(CarFacts.maps(lots[1]))
    }

    func testAddresses() {
        XCTAssertEqual(Address.read(" dodo.example "), .good("https://dodo.example"))
        XCTAssertEqual(Address.read("https://dodo.example/app/"), .good("https://dodo.example"))
        XCTAssertEqual(Address.read("192.168.1.20:8080"), .good("http://192.168.1.20:8080"))
        XCTAssertEqual(Address.read("http://dodo.example"), .needsHttps)
        XCTAssertEqual(Address.read("http://192.168.1.20.example"), .needsHttps)
        for wrong in ["", "  ", "do do", "ftp://dodo.example", "https://"] {
            XCTAssertEqual(Address.read(wrong), .wrong, wrong)
        }
    }
}
