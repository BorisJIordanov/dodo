package com.dodo.driver.car

import com.dodo.driver.Obstacle
import com.dodo.driver.Samples
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WordsTest {

    private val sofia = ZoneId.of("Europe/Sofia")
    private val noon = Instant.parse("2027-01-15T12:00:00Z")
    private val center = Samples.data().lots[0]
    private val park = Samples.data().lots[1]

    @Test
    fun moneyAndPrices() {
        assertEquals("1234,50 €", Words.money(BigDecimal("1234.5")))
        assertEquals("2,00 € на час", Words.price(center))
        assertEquals("8,00 € на ден", Words.price(park))
    }

    @Test
    fun roomInALot() {
        assertEquals("11 от 23 свободни", Words.room(center, null))
        assertEquals("11 от 23 свободни (в 14:00)", Words.room(center, noon, sofia))
        assertEquals("Няма места", Words.room(park, null))
    }

    @Test
    fun durations() {
        assertEquals("0 мин", Words.duration(noon, noon.minusSeconds(5)))
        assertEquals("59 мин", Words.duration(noon, noon.plusSeconds(59 * 60 + 59)))
        assertEquals("2 ч", Words.duration(noon, noon.plusSeconds(7200)))
        assertEquals("1 ч 12 мин", Words.duration(noon, noon.plusSeconds(72 * 60)))
        assertEquals("1 д 2 ч", Words.duration(noon, noon.plusSeconds(26 * 3600)))
    }

    @Test
    fun howLongASpotIsKept() {
        val booking = Samples.data(bookings = Samples.BOOKING).bookings.single()
        assertEquals("Пазим го до 14:30", Words.held(booking, noon, sofia))
        assertEquals("Днес, от 13:45 до 14:30", Words.held(booking, noon.minusSeconds(3600), sofia))
        assertEquals("Утре, от 13:45 до 14:30", Words.held(booking, noon.minusSeconds(86_400), sofia))
        assertEquals("15 януари, от 13:45 до 14:30", Words.held(booking, noon.minusSeconds(3 * 86_400), sofia))
    }

    @Test
    fun saysWhyThereIsNoBooking() {
        assertEquals("Пазим мястото 30 минути, безплатно", Words.booking(center, null))
        assertEquals("Няма какво да запазим сега", Words.booking(park, null))
        assertEquals("Вече имате 3 резервации", Words.booking(center, Obstacle.LIMIT_REACHED))
    }
}
