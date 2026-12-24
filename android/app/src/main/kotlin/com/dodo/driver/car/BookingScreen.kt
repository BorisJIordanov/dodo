package com.dodo.driver.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.dodo.driver.Booking
import java.time.Instant
import kotlinx.coroutines.launch

/** A spot that waits for the driver. Closes when the car arrives or the time runs out. */
class BookingScreen(carContext: CarContext, private val drive: Drive, private val bookingId: String) :
    Screen(carContext) {

    private var booking: Booking? = find()

    init {
        lifecycleScope.launch {
            drive.state.collect {
                if (it.data == null) return@collect
                val found = find()
                if (found == null) {
                    screenManager.popToRoot()
                } else if (found != booking) {
                    booking = found
                    invalidate()
                }
            }
        }
    }

    private fun find() = drive.state.value.data?.bookings?.find { it.id == bookingId }

    override fun onGetTemplate(): Template {
        val kept = booking ?: return pane("Резервация", listOf("Няма данни" to Words.problem(drive.state.value.problem)))
        val place = drive.state.value.data?.lot(kept.lotId)?.let(::navigationTo)
        return pane("Резервация", listOf(
            "Място ${kept.spot}, зона ${kept.zone}" to kept.lot,
            "Кога" to Words.held(kept, Instant.now()),
        ), buildList<Action> {
            place?.let { add(action("Навигация", isMain = true) { navigate(it) }) }
            add(action("Откажи") { screenManager.push(CancelScreen(carContext, drive, kept)) })
        })
    }
}

/** Asks once more, because a cancelled booking cannot be brought back. */
class CancelScreen(carContext: CarContext, private val drive: Drive, private val booking: Booking) :
    Screen(carContext) {

    // The same as in pane().
    @Suppress("DEPRECATION")
    override fun onGetTemplate(): Template =
        MessageTemplate.Builder("Да откажем ли място ${booking.spot}? То ще бъде дадено на друг.")
            .setTitle("Отказ на резервация")
            .setHeaderAction(Action.BACK)
            .addAction(action("Да, откажи") { cancel() })
            .addAction(action("Не") { screenManager.pop() })
            .build()

    private fun cancel() {
        toast("Отказваме…")
        lifecycleScope.launch {
            val isCancelled = drive.cancel(booking.id)
            toast(if (isCancelled) "Резервацията е отказана" else "Не успяхме да откажем резервацията")
            // When the booking is gone, its screen leaves together with this one.
            drive.refresh()
            screenManager.popToRoot()
        }
    }
}
