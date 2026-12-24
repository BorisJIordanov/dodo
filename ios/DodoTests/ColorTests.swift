import UIKit
import XCTest

final class ColorTests: XCTestCase {

    /// In the asset file an alpha of "1" can mean 1 of 255, which nobody notices until a button is missing.
    func testTheSignColorCanBeSeen() throws {
        let color = try XCTUnwrap(UIColor(named: "Sign"))
        XCTAssertEqual(color.cgColor.alpha, 1)
    }
}
