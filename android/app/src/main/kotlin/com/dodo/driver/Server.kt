package com.dodo.driver

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Nobody is signed in on this phone, or the server does not accept the phone any more. */
class SignedOutException : Exception()

/** The server answered, but did not do it. */
class RefusedException(val status: Int) : Exception("The server answered $status")

/**
 * Talks to dodo for the phone and the car. The phone holds a long-lived device token and gets a
 * short-lived one with it when needed. Without a connection every call throws an IOException.
 */
class Server(private val memory: Memory) {

    private val renewing = Mutex()

    @Volatile
    private var token: String? = null

    val address: String? get() = memory.address
    val isSignedIn: Boolean get() = memory.deviceToken != null

    /** @param address from [Address.Good] */
    suspend fun signIn(address: String, email: String, password: String) {
        val answer = send(address, "POST", "/api/auth/devices", null, json("email" to email, "password" to password))
        renewing.withLock {
            memory.address = address
            memory.deviceToken = answer.getString("deviceToken")
            token = answer.getString("token")
        }
    }

    /** Works without a connection too. Then the server forgets the phone after 90 days. */
    suspend fun signOut() {
        val address = memory.address
        val deviceToken = memory.deviceToken
        forget()
        if (address == null || deviceToken == null) return
        try {
            send(address, "POST", "/api/auth/devices/sign-out", null, json("deviceToken" to deviceToken))
        } catch (_: IOException) {
        } catch (_: RefusedException) {
        }
    }

    suspend fun carScreen(): CarScreenData = CarScreenData.read(call("GET", "/api/me/car-screen"))

    /**
     * Books the best free spot from this moment. The server picks it and keeps it for [HOLD].
     *
     * @return the id of the booking
     */
    suspend fun bookNow(lot: Lot, now: Instant = Instant.now()): String =
        call("POST", "/api/me/reservations", json("lotId" to lot.id, "type" to lot.offeredType,
            "start" to now.toString(), "end" to now.plus(BOOKED_FOR).toString())).getString("id")

    suspend fun cancel(bookingId: String) {
        call("POST", "/api/me/reservations/$bookingId/cancellation")
    }

    /** A token that the server accepts now. */
    suspend fun freshToken(): String = renew(refused = token)

    private suspend fun call(method: String, path: String, body: JSONObject? = null): JSONObject {
        val address = memory.address ?: throw SignedOutException()
        val current = token ?: renew(refused = null)
        return try {
            send(address, method, path, current, body)
        } catch (error: RefusedException) {
            if (error.status != HttpURLConnection.HTTP_UNAUTHORIZED) throw error
            send(address, method, path, renew(refused = current), body)
        }
    }

    /** @param refused the token that did not work. If another call has already replaced it, there is nothing to do. */
    private suspend fun renew(refused: String?): String = renewing.withLock {
        token?.takeIf { it != refused }?.let { return it }
        val address = memory.address ?: throw SignedOutException()
        val deviceToken = memory.deviceToken ?: throw SignedOutException()
        try {
            send(address, "POST", "/api/auth/devices/token", null, json("deviceToken" to deviceToken))
                .getString("token").also { token = it }
        } catch (error: RefusedException) {
            if (error.status != HttpURLConnection.HTTP_UNAUTHORIZED) throw error
            forget()
            throw SignedOutException()
        }
    }

    private fun forget() {
        memory.deviceToken = null
        token = null
    }

    private suspend fun send(address: String, method: String, path: String, token: String?, body: JSONObject?) =
        withContext(Dispatchers.IO) {
            val connection = URL(address + path).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = TIMEOUT
                connection.readTimeout = TIMEOUT
                // A redirect would carry the token somewhere else.
                connection.instanceFollowRedirects = false
                token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val status = connection.responseCode
                if (status !in 200..299) throw RefusedException(status)
                val text = connection.inputStream.use { it.readBytes().decodeToString() }
                if (text.isEmpty()) JSONObject() else JSONObject(text)
            } catch (error: JSONException) {
                // Something else answers at this address, such as the sign-in page of a hotel Wi-Fi.
                throw IOException("The answer is not from dodo", error)
            } finally {
                connection.disconnect()
            }
        }

    companion object {
        /** The same as in TemporaryReservation.java. */
        val HOLD: Duration = Duration.ofMinutes(30)
        val BOOKED_FOR: Duration = Duration.ofHours(2)
        private const val TIMEOUT = 8_000
    }
}

private fun json(vararg fields: Pair<String, String>) = JSONObject(fields.toMap())
