package com.dodo.driver.car

import android.text.SpannableString
import android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarLocation
import androidx.car.app.model.CarText
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.Metadata
import androidx.car.app.model.Place
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.PlaceMarker
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.dodo.driver.Lot
import java.time.Instant
import kotlinx.coroutines.launch

/**
 * The driver's car and bookings, then the parking lots, next to a map. It is always the same kind of
 * template, because Android Auto closes apps that show more than five different ones in a row.
 */
class HomeScreen(carContext: CarContext, private val drive: Drive) : Screen(carContext) {

    /** Null until the first answer. A car that was inside before that has not just arrived. */
    private var knownCars: Set<String>? = null

    init {
        lifecycleScope.launch {
            drive.state.collect { state ->
                invalidate()
                val cars = state.data?.parked ?: return@collect
                val arrived = cars.find { car -> knownCars?.contains(car.id) == false }
                knownCars = cars.map { it.id }.toSet()
                if (arrived != null) showOnly(ParkedScreen(carContext, drive, arrived.id))
            }
        }
    }

    override fun onGetTemplate(): Template {
        val state = drive.state.value
        val template = PlaceListMapTemplate.Builder()
            .setTitle("dodo")
            .setHeaderAction(Action.APP_ICON)
            .setCurrentLocationEnabled(mayKnowLocation(carContext))
            // With this the host treats every new list as a refresh.
            .setOnContentRefreshListener { lifecycleScope.launch { drive.refresh() } }
        if (state.data == null && state.problem == null) return template.setLoading(true).build()
        val rows = rows(state)
        val list = ItemList.Builder().setNoItemsMessage(Words.problem(state.problem))
        rows.forEach(list::addItem)
        return template.setItemList(list.build()).build()
    }

    private fun rows(state: DriveState): List<Row> {
        val data = state.data ?: return emptyList()
        val now = Instant.now()
        val cars = data.parked.map { car ->
            row("Колата е на място ${car.spot}",
                "Зона ${car.zone}, ${Words.duration(car.since, now)}, ${Words.cost(car)}",
                data.lot(car.lotId), MINE) { ParkedScreen(carContext, drive, car.id) }
        }
        val bookings = data.bookings.map { booking ->
            row("Запазено място ${booking.spot}", Words.held(booking, now), data.lot(booking.lotId), MINE) {
                BookingScreen(carContext, drive, booking.id)
            }
        }
        val lots = drive.lotsByDistance().map { (lot, distance) ->
            row(lot.name, "${Words.room(lot, state.staleSince)}, ${Words.price(lot)}", lot, CarColor.BLUE, distance) {
                LotScreen(carContext, drive, lot.id)
            }
        }
        val limit = carContext.getCarService(ConstraintManager::class.java)
            .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST)
        return (cars + bookings + lots).take(limit)
    }

    private fun row(title: String, text: String, lot: Lot?, color: CarColor, distance: Double? = null,
        next: () -> Screen): Row {
        val row = Row.Builder()
            .setTitle(title)
            .addText(if (distance == null) CarText.create(text) else withDistance(distance, text))
            .setBrowsable(true)
            .setOnClickListener { screenManager.push(next()) }
        lot?.location?.let { point ->
            val marker = PlaceMarker.Builder().setColor(color).build()
            val place = Place.Builder(CarLocation.create(point.latitude, point.longitude)).setMarker(marker).build()
            row.setMetadata(Metadata.Builder().setPlace(place).build())
        }
        return row.build()
    }

    /** The car writes the distance itself, in the driver's units. */
    private fun withDistance(kilometres: Double, text: String): CarText {
        val words = SpannableString("  · $text")
        val distance = Distance.create(kilometres, Distance.UNIT_KILOMETERS_P1)
        words.setSpan(DistanceSpan.create(distance), 0, 1, SPAN_INCLUSIVE_INCLUSIVE)
        return CarText.create(words)
    }

    private companion object {
        val MINE: CarColor = CarColor.YELLOW
    }
}
