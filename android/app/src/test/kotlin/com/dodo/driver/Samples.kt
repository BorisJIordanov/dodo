package com.dodo.driver

import org.json.JSONObject

class FakeMemory(override var address: String? = null, override var deviceToken: String? = null) : Memory

/** Answers of the real server, shortened. */
object Samples {

    const val CAR = """{"id": "s1", "plate": "CB4417KT", "lotId": "l1", "lot": "Паркинг Център", "spotId": "p5",
        "zone": "A", "spot": "05", "status": "ACTIVE", "pricing": "NORMAL", "entryTime": "2027-01-15T12:00:00Z",
        "exitTime": null, "amount": null, "costSoFar": 4.00, "spotCheckPending": false}"""

    const val BOOKING = """{"id": "b1", "lotId": "l1", "lot": "Паркинг Център", "zone": "B", "spot": "12",
        "start": "2027-01-15T12:00:00Z", "end": "2027-01-15T14:00:00Z",
        "heldFrom": "2027-01-15T11:45:00Z", "heldUntil": "2027-01-15T12:30:00Z"}"""

    const val CENTER = """{"id": "l1", "name": "Паркинг Център", "address": "ул. Примерна 1, София",
        "location": {"latitude": 42.6967, "longitude": 23.3215}, "standard": {"free": 11, "total": 23},
        "ev": {"free": 1, "total": 4}, "price": {"type": "HOURLY", "rate": 2.00, "nextChange": null}}"""

    const val PARK = """{"id": "l2", "name": "Паркинг Парка", "address": null, "location": null,
        "standard": {"free": 0, "total": 10}, "ev": {"free": 2, "total": 2},
        "price": {"type": "DAILY", "rate": 8.00, "nextChange": null}}"""

    fun screen(cars: String = "", bookings: String = "", obstacle: String = "null", lots: String = "$CENTER, $PARK") =
        """{"parked": [$cars], "bookings": [$bookings], "obstacle": $obstacle, "lots": [$lots]}"""

    fun data(cars: String = "", bookings: String = "", obstacle: String = "null") =
        CarScreenData.read(JSONObject(screen(cars, bookings, obstacle)))
}
