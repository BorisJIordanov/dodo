package com.dodo.driver.car

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.repeatOnLifecycle
import com.dodo.driver.CarScreenData
import com.dodo.driver.Lot
import com.dodo.driver.Point
import com.dodo.driver.RefusedException
import com.dodo.driver.Server
import com.dodo.driver.SignedOutException
import java.io.IOException
import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class Problem { SIGNED_OUT, NO_CONNECTION, SERVER }

/** @param data the last answer. It stays while there is no signal, because a spot is needed underground */
data class DriveState(val data: CarScreenData? = null, val readAt: Instant? = null, val problem: Problem? = null) {
    /** When the data was true, if it may not be any more. */
    val staleSince: Instant? get() = readAt.takeIf { problem != null }
}

/** What the car screens show, kept fresh while somebody looks at them. */
class Drive(private val server: Server, private val whereIsTheCar: () -> Point?) {

    private val current = MutableStateFlow(DriveState())
    val state: StateFlow<DriveState> = current.asStateFlow()

    fun follow(lifecycle: Lifecycle) {
        lifecycle.coroutineScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    refresh()
                    delay(REFRESH_EVERY)
                }
            }
        }
    }

    suspend fun refresh() {
        val problem = attempt { current.value = DriveState(server.carScreen(), Instant.now()) } ?: return
        current.value = if (problem == Problem.SIGNED_OUT) DriveState(problem = problem) else current.value.copy(problem = problem)
    }

    /** @return the new booking, or null when somebody else took the last spot or there is no connection */
    suspend fun bookNow(lot: Lot): String? {
        var booking: String? = null
        attempt { booking = server.bookNow(lot) }
        refresh()
        return booking
    }

    /** @return whether it is cancelled. The screens learn it from the next refresh */
    suspend fun cancel(bookingId: String): Boolean = attempt { server.cancel(bookingId) } == null

    /** The nearest first when the place of the car is known, otherwise in the server's order. */
    fun lotsByDistance(): List<Pair<Lot, Double?>> {
        val car = whereIsTheCar()
        return current.value.data?.lots.orEmpty()
            .map { lot -> lot to if (car != null && lot.location != null) kilometres(car, lot.location) else null }
            .sortedBy { (_, distance) -> distance ?: Double.MAX_VALUE }
    }

    private suspend fun attempt(action: suspend () -> Unit): Problem? = try {
        action()
        null
    } catch (_: SignedOutException) {
        Problem.SIGNED_OUT
    } catch (_: IOException) {
        Problem.NO_CONNECTION
    } catch (_: RefusedException) {
        Problem.SERVER
    }

    companion object {
        /** The entrance hands out a spot while the car waits, so it must show up soon. */
        private const val REFRESH_EVERY = 10_000L
    }
}

/** In a straight line. */
fun kilometres(from: Point, to: Point): Double {
    val latitude = Math.toRadians(to.latitude - from.latitude)
    val longitude = Math.toRadians(to.longitude - from.longitude)
    val a = sin(latitude / 2).pow(2) +
        cos(Math.toRadians(from.latitude)) * cos(Math.toRadians(to.latitude)) * sin(longitude / 2).pow(2)
    return 2 * 6371 * asin(sqrt(a))
}
