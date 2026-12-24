package com.dodo.driver.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.dodo.driver.ParkedCar
import java.time.Instant
import kotlinx.coroutines.launch

/** Where to park or where the car is. Opens by itself when the entrance lets the car in. */
class ParkedScreen(carContext: CarContext, private val drive: Drive, private val sessionId: String) :
    Screen(carContext) {

    private var car: ParkedCar? = find()

    init {
        lifecycleScope.launch {
            drive.state.collect {
                // Without an answer the last known spot stays.
                if (it.data == null) return@collect
                val found = find()
                if (found == null) {
                    screenManager.popToRoot()
                } else if (found != car) {
                    car = found
                    invalidate()
                }
            }
        }
    }

    private fun find() = drive.state.value.data?.parked?.find { it.id == sessionId }

    override fun onGetTemplate(): Template {
        val parked = car ?: return pane("Паркирана кола", listOf("Няма данни" to Words.problem(drive.state.value.problem)))
        val facts = listOf(
            "Място ${parked.spot}, зона ${parked.zone}" to parked.lot,
            "Престой" to Words.duration(parked.since, Instant.now()),
            "Дотук" to Words.cost(parked),
        )
        return pane("Паркирана кола", facts + listOfNotNull(Words.warning(parked)?.let { "Внимание" to it }))
    }
}
