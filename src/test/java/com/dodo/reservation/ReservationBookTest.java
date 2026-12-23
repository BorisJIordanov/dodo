package com.dodo.reservation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.lot.Zone;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReservationBookTest {

    private static final Instant NOON = Instant.parse("2027-01-15T12:00:00Z");

    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    private final Zone zone = lot.addZone("A");
    private final ParkingSpot a1 = zone.addSpot("1", SpotType.STANDARD);
    private final ParkingSpot a2 = zone.addSpot("2", SpotType.EV);
    private final ParkingSpot a3 = zone.addSpot("3", SpotType.STANDARD);
    private final UserAccount ana = new UserAccount("Ana", "ana@example.com", UserRole.DRIVER);
    private final UserAccount boss = new UserAccount("Boss", "boss@example.com", UserRole.DRIVER);
    private final ReservationBook book = new ReservationBook();

    @Test
    void rejectsOverlappingReservationsForTheSameSpot() {
        book.add(booking(a1, 0, 2));
        assertThrows(IllegalStateException.class, () -> book.add(booking(a1, 1, 3)));
        book.add(booking(a1, 2, 4));
        book.add(booking(a3, 1, 3));
    }

    @Test
    void permanentReservationBlocksAllLaterBookings() {
        book.add(permanent(a1));
        assertThrows(IllegalStateException.class, () -> book.add(booking(a1, 1000, 1001)));
    }

    @Test
    void cancelledReservationFreesThePeriod() {
        TemporaryReservation cancelled = booking(a1, 0, 2);
        book.add(cancelled);
        cancelled.cancel();
        book.add(booking(a1, 0, 2));
    }

    @Test
    void movesABookingToAFreeSpotOfTheSameType() {
        TemporaryReservation booking = booking(a1, 0, 2);
        book.add(booking);
        assertEquals(Optional.of(a3), book.moveToEquivalentSpot(booking, lot, NOON));
        assertEquals(a3, booking.spot());
    }

    @Test
    void neverMovesABookingOntoAPermanentSpot() {
        TemporaryReservation booking = booking(a1, 0, 2);
        book.add(booking);
        book.add(permanent(a3));
        assertEquals(Optional.empty(), book.moveToEquivalentSpot(booking, lot, NOON));
        assertEquals(a1, booking.spot());
    }

    @Test
    void neverMovesABookingOntoALaterBooking() {
        TemporaryReservation booking = booking(a1, 0, 3);
        book.add(booking);
        book.add(booking(a3, 2, 4));
        assertEquals(Optional.empty(), book.moveToEquivalentSpot(booking, lot, NOON));
    }

    private TemporaryReservation booking(ParkingSpot spot, int fromHour, int toHour) {
        return new TemporaryReservation(ana, spot,
                NOON.plus(Duration.ofHours(fromHour)), NOON.plus(Duration.ofHours(toHour)));
    }

    private PermanentReservation permanent(ParkingSpot spot) {
        return new PermanentReservation(boss, spot, NOON, null, PermanentBilling.FREE);
    }
}
