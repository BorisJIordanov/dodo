package com.dodo.driver

import java.math.BigDecimal
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** The answer of /api/me/car-screen. */
data class CarScreenData(
    val parked: List<ParkedCar>,
    val bookings: List<Booking>,
    val obstacle: Obstacle?,
    val lots: List<Lot>,
) {
    fun lot(id: String): Lot? = lots.find { it.id == id }

    companion object {
        fun read(json: JSONObject) = CarScreenData(
            parked = json.getJSONArray("parked").map(ParkedCar::read),
            bookings = json.getJSONArray("bookings").map(Booking::read),
            obstacle = json.text("obstacle")?.let { name -> Obstacle.entries.find { it.name == name } ?: Obstacle.OTHER },
            lots = json.getJSONArray("lots").map(Lot::read),
        )
    }
}

/** Why the driver cannot book. OTHER stands for reasons that a newer server may add. */
enum class Obstacle { NO_CAR, LIMIT_REACHED, OTHER }

/** @param cost null when it is not known */
data class ParkedCar(
    val id: String,
    val plate: String,
    val lotId: String,
    val lot: String,
    val zone: String,
    val spot: String,
    val since: Instant,
    val cost: BigDecimal?,
    val isCovered: Boolean,
    val isPenalty: Boolean,
    val awaitsPayment: Boolean,
) {
    companion object {
        fun read(json: JSONObject) = ParkedCar(
            id = json.getString("id"),
            plate = json.getString("plate"),
            lotId = json.getString("lotId"),
            lot = json.getString("lot"),
            zone = json.getString("zone"),
            spot = json.getString("spot"),
            since = Instant.parse(json.getString("entryTime")),
            cost = json.money("costSoFar") ?: json.money("amount"),
            isCovered = json.text("pricing") == "COVERED",
            isPenalty = json.text("pricing") == "PENALTY",
            awaitsPayment = json.text("status") == "AWAITING_PAYMENT",
        )
    }
}

data class Booking(
    val id: String,
    val lotId: String,
    val lot: String,
    val zone: String,
    val spot: String,
    val heldFrom: Instant,
    val heldUntil: Instant,
) {
    companion object {
        fun read(json: JSONObject) = Booking(
            id = json.getString("id"),
            lotId = json.getString("lotId"),
            lot = json.getString("lot"),
            zone = json.getString("zone"),
            spot = json.getString("spot"),
            heldFrom = Instant.parse(json.getString("heldFrom")),
            heldUntil = Instant.parse(json.getString("heldUntil")),
        )
    }
}

data class Lot(
    val id: String,
    val name: String,
    val address: String?,
    val location: Point?,
    val standard: Spots,
    val ev: Spots,
    val rate: BigDecimal,
    val rateType: String,
) {
    /** Spots with a charger are offered only where there are no others. */
    val offered: Spots get() = if (standard.total > 0) standard else ev
    val offeredType: String get() = if (standard.total > 0) "STANDARD" else "EV"

    companion object {
        fun read(json: JSONObject): Lot {
            val price = json.getJSONObject("price")
            return Lot(
                id = json.getString("id"),
                name = json.getString("name"),
                address = json.text("address"),
                location = json.optJSONObject("location")
                    ?.let { Point(it.getDouble("latitude"), it.getDouble("longitude")) },
                standard = Spots.read(json.getJSONObject("standard")),
                ev = Spots.read(json.getJSONObject("ev")),
                rate = price.money("rate")!!,
                rateType = price.getString("type"),
            )
        }
    }
}

data class Point(val latitude: Double, val longitude: Double)

data class Spots(val free: Int, val total: Int) {
    companion object {
        fun read(json: JSONObject) = Spots(json.getInt("free"), json.getInt("total"))
    }
}

private fun <T> JSONArray.map(read: (JSONObject) -> T): List<T> = List(length()) { read(getJSONObject(it)) }

private fun JSONObject.text(name: String): String? = if (isNull(name)) null else getString(name)

private fun JSONObject.money(name: String): BigDecimal? = if (isNull(name)) null else BigDecimal(get(name).toString())
