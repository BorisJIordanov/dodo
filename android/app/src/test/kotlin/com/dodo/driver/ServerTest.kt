package com.dodo.driver

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ServerTest {

    private val web = MockWebServer()
    private val memory = FakeMemory()
    private val server = Server(memory)

    /** Which token dodo accepts at the moment. Every renewal gives the next one. */
    @Volatile
    private var valid = 1
    @Volatile
    private var knowsPhone = true

    @Before
    fun startServer() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/auth/devices" -> json(201, """{"deviceToken": "phone", "token": "t$valid", "expiresAt": "x"}""")
                "/api/auth/devices/token" ->
                    if (knowsPhone) json(200, """{"token": "t${++valid}", "expiresAt": "x"}""") else json(401, "{}")
                "/api/auth/devices/sign-out" -> MockResponse().setResponseCode(204)
                else -> when {
                    request.getHeader("Authorization") != "Bearer t$valid" -> MockResponse().setResponseCode(401)
                    request.path == "/api/me/car-screen" -> json(200, Samples.screen(Samples.CAR, Samples.BOOKING))
                    request.path == "/api/me/reservations" -> json(201, Samples.BOOKING)
                    else -> json(409, """{"detail": "No"}""")
                }
            }
        }
        web.start()
    }

    @After
    fun stopServer() = web.shutdown()

    private fun json(status: Int, body: String) = MockResponse().setResponseCode(status).setBody(body)

    private suspend fun signIn() = server.signIn(web.url("/").toString().removeSuffix("/"), "ana@dodo.example", "secret")

    @Test
    fun signsInAndReadsTheScreen() = runBlocking {
        signIn()
        assertEquals("phone", memory.deviceToken)
        val screen = server.carScreen()
        assertEquals("05", screen.parked.single().spot)
        assertEquals(0, java.math.BigDecimal("4").compareTo(screen.parked.single().cost))
        assertEquals(Instant.parse("2027-01-15T12:30:00Z"), screen.bookings.single().heldUntil)
        assertEquals(Point(42.6967, 23.3215), screen.lots[0].location)
        assertNull(screen.lots[1].location)
    }

    @Test
    fun renewsAnExpiredTokenOnceForAllCalls() = runBlocking {
        signIn()
        valid = 5
        List(4) { async { server.carScreen() } }.awaitAll()
        assertEquals("only one renewal", 6, valid)
    }

    @Test
    fun signsOutWhenTheServerForgetsThePhone() {
        runBlocking { signIn() }
        valid = 5
        knowsPhone = false
        assertThrows(SignedOutException::class.java) { runBlocking { server.carScreen() } }
        assertNull(memory.deviceToken)
        assertThrows(SignedOutException::class.java) { runBlocking { server.carScreen() } }
    }

    @Test
    fun aRefusalIsNotASignOut() {
        runBlocking { signIn() }
        val refusal = assertThrows(RefusedException::class.java) { runBlocking { server.cancel("b1") } }
        assertEquals(409, refusal.status)
        assertEquals("phone", memory.deviceToken)
    }

    @Test
    fun booksTheBestSpotFromNowForTwoHours() = runBlocking {
        signIn()
        val lot = server.carScreen().lots[0]
        assertEquals("b1", server.bookNow(lot, Instant.parse("2027-01-15T12:00:00Z")))
        repeat(2) { web.takeRequest() }
        val sent = JSONObject(web.takeRequest().body.readUtf8())
        assertEquals("STANDARD", sent.getString("type"))
        assertEquals("2027-01-15T14:00:00Z", sent.getString("end"))
    }

    @Test
    fun losingTheConnectionKeepsThePhoneSignedIn() {
        runBlocking { signIn() }
        web.shutdown()
        assertThrows(IOException::class.java) { runBlocking { server.carScreen() } }
        assertEquals("phone", memory.deviceToken)
    }

    @Test
    fun somethingElseAtTheAddressIsLikeNoConnection() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody("<html>Hotel Wi-Fi</html>")
        }
        assertThrows(IOException::class.java) { runBlocking { signIn() } }
        assertNull(memory.deviceToken)
    }
}
