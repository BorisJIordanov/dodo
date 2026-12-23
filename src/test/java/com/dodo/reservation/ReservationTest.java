package com.dodo.reservation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.InvalidInputException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import com.dodo.vehicle.Vehicle;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ReservationTest {

    private static final Instant START = Instant.parse("2027-01-15T10:00:00Z");
    private static final Instant END = START.plus(Duration.ofHours(3));

    private final UserAccount ana = new UserAccount("Ana", "ana@example.com", UserRole.DRIVER);
    private final ParkingSpot spot = new ParkingLot("Center", ZoneId.of("Europe/Sofia")).addZone("A").addSpot("1", SpotType.STANDARD);
    private final TemporaryReservation booking = new TemporaryReservation(ana, spot, START, END);

    @Test
    void bookingHoldsTheSpotFromFifteenMinutesBeforeUntilThirtyAfterTheStart() {
        assertFalse(booking.holdsAt(minutesFromStart(-16)));
        assertTrue(booking.holdsAt(minutesFromStart(-15)));
        assertTrue(booking.holdsAt(minutesFromStart(29)));
        assertFalse(booking.holdsAt(minutesFromStart(30)));
    }

    @Test
    void bookingExpiresOnlyAfterTheNoShowLimit() {
        booking.expireIfNoShow(minutesFromStart(29));
        assertEquals(ReservationStatus.ACTIVE, booking.status());
        booking.expireIfNoShow(minutesFromStart(30));
        assertEquals(ReservationStatus.EXPIRED, booking.status());
    }

    @Test
    void usedBookingNoLongerExpiresOrHolds() {
        booking.use(START);
        booking.expireIfNoShow(minutesFromStart(60));
        assertEquals(ReservationStatus.USED, booking.status());
        assertFalse(booking.holdsAt(START));
    }

    @Test
    void anyCarOfTheHolderCanUseTheReservation() {
        Vehicle first = new Vehicle(new PlateNumber("CB1111AA"));
        Vehicle second = new Vehicle(new PlateNumber("CB2222BB"));
        first.registerOwner(ana);
        assertTrue(booking.isHeldBy(first));
        assertFalse(booking.isHeldBy(second));
        second.registerOwner(ana);
        assertTrue(booking.isHeldBy(second));
    }

    @Test
    void permanentReservationHoldsWithoutAnEnd() {
        PermanentReservation permanent =
                new PermanentReservation(ana, spot, START, null, PermanentBilling.FREE);
        assertFalse(permanent.holdsAt(minutesFromStart(-1)));
        assertTrue(permanent.holdsAt(START.plus(Duration.ofDays(1000))));
        permanent.cancel();
        assertFalse(permanent.holdsAt(START));
    }

    @Test
    void mustEndAfterItStarts() {
        assertThrows(InvalidInputException.class,
                () -> new TemporaryReservation(ana, spot, START, START));
    }

    private static Instant minutesFromStart(int minutes) {
        return START.plus(Duration.ofMinutes(minutes));
    }
}
