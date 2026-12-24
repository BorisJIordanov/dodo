package com.dodo.driver.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.dodo.driver.Lot
import kotlinx.coroutines.launch

/** One parking lot: is there room, how much is it, keep a spot and go. */
class LotScreen(carContext: CarContext, private val drive: Drive, private val lotId: String) : Screen(carContext) {

    private var booking = false

    init {
        lifecycleScope.launch { drive.state.collect { invalidate() } }
    }

    override fun onGetTemplate(): Template {
        val data = drive.state.value.data
        val lot = data?.lot(lotId) ?: return pane("Паркинг", listOf("Няма данни" to Words.problem(drive.state.value.problem)))
        val canBook = data.obstacle == null && lot.offered.free > 0
        val actions = buildList<Action> {
            if (canBook) add(action("Запази място", isMain = true) { book(lot) })
            navigationTo(lot)?.let { place -> add(action("Навигация", isMain = !canBook) { navigate(place) }) }
        }
        return pane(lot.name, listOf(
            "Свободно" to Words.room(lot, drive.state.value.staleSince),
            "Цена" to Words.price(lot),
            "Резервация" to Words.booking(lot, data.obstacle),
            "Адрес" to (lot.address ?: "Не е посочен"),
        ), actions)
    }

    private fun book(lot: Lot) {
        // A second touch would book a second spot.
        if (booking) return
        booking = true
        toast("Запазваме място…")
        lifecycleScope.launch {
            val id = drive.bookNow(lot)
            booking = false
            when {
                id == null -> toast(failure())
                drive.state.value.data?.bookings?.any { it.id == id } == true ->
                    showOnly(BookingScreen(carContext, drive, id))
                // Booked, but the connection was lost right after that.
                else -> toast("Мястото е запазено")
            }
        }
    }

    private fun failure() = when (drive.state.value.problem) {
        null -> "Не успяхме да запазим място"
        else -> Words.problem(drive.state.value.problem)
    }
}
