package com.dodo.driver.car

import com.dodo.driver.Booking
import com.dodo.driver.Lot
import com.dodo.driver.Obstacle
import com.dodo.driver.ParkedCar
import com.dodo.driver.Server
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words on the car screen. Short, because they are read at a glance. */
object Words {

    private val BULGARIAN: Locale = Locale.forLanguageTag("bg-BG")
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", BULGARIAN)
    private val DAY = DateTimeFormatter.ofPattern("d MMMM", BULGARIAN)

    fun money(amount: BigDecimal): String = String.format(BULGARIAN, "%.2f €", amount)

    fun price(lot: Lot): String = money(lot.rate) + when (lot.rateType) {
        "HOURLY" -> " на час"
        "DAILY" -> " на ден"
        "FLAT_RATE" -> " за престой"
        else -> ""
    }

    /** @param staleSince when there is no connection, the time of the last answer */
    fun room(lot: Lot, staleSince: Instant?, zone: ZoneId = ZoneId.systemDefault()): String {
        val room = if (lot.offered.free == 0) "Няма места" else "${lot.offered.free} от ${lot.offered.total} свободни"
        return if (staleSince == null) room else "$room (в ${time(staleSince, zone)})"
    }

    fun duration(from: Instant, to: Instant): String {
        val length = Duration.between(from, to).coerceAtLeast(Duration.ZERO)
        val minutes = length.toMinutes() % 60
        return when {
            length.toDays() > 0 -> "${length.toDays()} д ${length.toHours() % 24} ч"
            length.toHours() == 0L -> "$minutes мин"
            minutes == 0L -> "${length.toHours()} ч"
            else -> "${length.toHours()} ч $minutes мин"
        }
    }

    fun time(moment: Instant, zone: ZoneId = ZoneId.systemDefault()): String = TIME.format(moment.atZone(zone))

    fun held(booking: Booking, now: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val until = time(booking.heldUntil, zone)
        if (!booking.heldFrom.isAfter(now)) return "Пазим го до $until"
        val day = booking.heldFrom.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        val name = when (day) {
            today -> "Днес"
            today.plusDays(1) -> "Утре"
            else -> DAY.format(day)
        }
        return "$name, от ${time(booking.heldFrom, zone)} до $until"
    }

    fun cost(car: ParkedCar): String = when {
        car.isCovered -> "Покрито"
        car.cost == null -> "Още не е известно"
        else -> money(car.cost)
    }

    /** At most one thing at a time, the one that keeps the car inside first. */
    fun warning(car: ParkedCar): String? = when {
        car.awaitsPayment -> "Плащането не е завършило. Обърнете се към оператора."
        car.isPenalty -> "Мястото е запазено за друг. Обърнете се към оператора."
        else -> null
    }

    fun booking(lot: Lot, obstacle: Obstacle?): String = when {
        obstacle == Obstacle.NO_CAR -> "Първо операторът трябва да регистрира колата ви"
        obstacle == Obstacle.LIMIT_REACHED -> "Вече имате 3 резервации"
        obstacle != null -> "Не е възможно в момента"
        lot.offered.free == 0 -> "Няма какво да запазим сега"
        else -> "Пазим мястото ${Server.HOLD.toMinutes()} минути, безплатно"
    }

    fun problem(problem: Problem?): String = when (problem) {
        Problem.SIGNED_OUT -> "Влезте в dodo на телефона, когато спрете"
        Problem.NO_CONNECTION -> "Няма връзка"
        Problem.SERVER -> "dodo не отговаря в момента"
        null -> "Още няма паркинги"
    }
}
