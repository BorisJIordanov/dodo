package com.dodo.driver.car

import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.Row
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.lifecycle.Lifecycle
import com.dodo.driver.FakeMemory
import com.dodo.driver.Point
import com.dodo.driver.Samples
import com.dodo.driver.Server
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Drives the car screens against a small dodo that knows one driver. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {

    private val web = MockWebServer()
    private val car = TestCarContext.createCarContext(RuntimeEnvironment.getApplication())
    private val screens = car.getCarService(TestScreenManager::class.java)
    private lateinit var drive: Drive
    private lateinit var home: HomeScreen

    @Volatile
    private var parked = ""
    @Volatile
    private var bookings = ""
    @Volatile
    private var obstacle = "null"
    @Volatile
    private var bookingStatus = 201

    @Before
    fun openTheApp() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = when (request.path) {
                    "/api/auth/devices/token" -> """{"token": "t", "expiresAt": "x"}"""
                    "/api/me/car-screen" -> Samples.screen(parked, bookings, obstacle)
                    "/api/me/reservations" -> {
                        if (bookingStatus != 201) return MockResponse().setResponseCode(bookingStatus)
                        bookings = Samples.BOOKING
                        Samples.BOOKING
                    }
                    "/api/me/reservations/b1/cancellation" -> {
                        bookings = ""
                        Samples.BOOKING
                    }
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setBody(body)
            }
        }
        web.start()
        val memory = FakeMemory(web.url("/").toString().removeSuffix("/"), "phone")
        drive = Drive(Server(memory), whereIsTheCar = { Point(42.70, 23.32) })
    }

    @After
    fun stopServer() = web.shutdown()

    private fun start() {
        // Screens that the car shows are started. Without it closing them fails.
        car.lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        home = HomeScreen(car, drive)
        screens.push(home)
        refresh()
    }

    private fun refresh() {
        runBlocking { drive.refresh() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Waits for something that needs an answer from the server. */
    private fun waitFor(what: String, isDone: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (isDone()) return
            Thread.sleep(20)
        }
        throw AssertionError("Did not happen: $what. On screen: ${screens.top.javaClass.simpleName}")
    }

    private fun rows() = (home.onGetTemplate() as PlaceListMapTemplate).itemList!!.items.map { it as Row }
    private fun titles() = rows().map { it.title.toString() }
    private fun Screen.pane() = (onGetTemplate() as PaneTemplate).pane
    private fun Screen.press(title: String) {
        val actions = when (val template = onGetTemplate()) {
            is PaneTemplate -> template.pane.actions
            is MessageTemplate -> template.actions
            else -> emptyList()
        }
        actions.first { it.title.toString() == title }.onClickDelegate!!
            .sendClick(object : androidx.car.app.OnDoneCallback {})
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun loadsThenShowsTheLots() {
        home = HomeScreen(car, drive)
        assertTrue((home.onGetTemplate() as PlaceListMapTemplate).isLoading)
        start()
        assertEquals(listOf("Паркинг Център", "Паркинг Парка"), titles())
        assertEquals("  · 11 от 23 свободни, 2,00 € на час", rows()[0].texts[0].toString())
        assertEquals("Няма места, 8,00 € на ден", rows()[1].texts[0].toString())
    }

    @Test
    fun theDriversOwnThingsComeFirst() {
        parked = Samples.CAR
        bookings = Samples.BOOKING
        start()
        assertEquals(listOf("Колата е на място 05", "Запазено място 12", "Паркинг Център", "Паркинг Парка"), titles())
    }

    @Test
    fun aCarThatWasAlreadyInsideDoesNotOpenByItself() {
        parked = Samples.CAR
        start()
        assertTrue(screens.top is HomeScreen)
    }

    @Test
    fun enteringOpensTheSpotAndLeavingClosesIt() {
        start()
        parked = Samples.CAR
        refresh()
        val spot = screens.top as ParkedScreen
        assertEquals("Място 05, зона A", spot.pane().rows[0].title.toString())
        assertEquals("4,00 €", spot.pane().rows[2].texts[0].toString())
        parked = ""
        refresh()
        assertTrue(screens.top is HomeScreen)
    }

    @Test
    fun theSpotStaysWithoutASignal() {
        start()
        parked = Samples.CAR
        refresh()
        web.shutdown()
        refresh()
        assertEquals("Място 05, зона A", (screens.top as ParkedScreen).pane().rows[0].title.toString())
    }

    @Test
    fun booksAndCancels() {
        start()
        val lot = LotScreen(car, drive, "l1")
        screens.push(lot)
        lot.press("Запази място")
        waitFor("booked") { screens.top is BookingScreen }
        assertEquals("Място 12, зона B", screens.top.pane().rows[0].title.toString())

        screens.top.press("Откажи")
        assertTrue(screens.top is CancelScreen)
        screens.top.press("Да, откажи")
        waitFor("cancelled") { screens.top is HomeScreen }
        assertEquals(listOf("Паркинг Център", "Паркинг Парка"), titles())
    }

    @Test
    fun staysOnTheLotWhenSomebodyElseWasFaster() {
        start()
        bookingStatus = 409
        val lot = LotScreen(car, drive, "l1")
        screens.push(lot)
        lot.press("Запази място")
        waitFor("a toast") { car.getCarService(androidx.car.app.testing.TestAppManager::class.java)
            .toastsShown.any { it.toString() == "Не успяхме да запазим място" } }
        assertTrue(screens.top is LotScreen)
    }

    @Test
    fun offersOnlyWhatIsPossible() {
        obstacle = "\"LIMIT_REACHED\""
        start()
        assertEquals(listOf("Навигация"), LotScreen(car, drive, "l1").pane().actions.map { it.title.toString() })
        assertTrue(LotScreen(car, drive, "l2").pane().actions.isEmpty())
    }

    @Test
    fun navigatesToTheEntrance() {
        start()
        LotScreen(car, drive, "l1").press("Навигация")
        val sent = car.startCarAppIntents.single()
        assertEquals(CarContext.ACTION_NAVIGATE, sent.action)
        assertEquals("geo:42.6967,23.3215", sent.data.toString())
    }

    @Test
    fun saysWhatToDoWhenNobodyIsSignedIn() {
        drive = Drive(Server(FakeMemory()), whereIsTheCar = { null })
        start()
        val list = (home.onGetTemplate() as PlaceListMapTemplate).itemList!!
        assertEquals("Влезте в dodo на телефона, когато спрете", list.noItemsMessage.toString())
        assertNull(drive.state.value.data)
    }
}
