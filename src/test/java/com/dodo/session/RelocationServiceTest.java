package com.dodo.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.lot.SpotState;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.tariff.Money;
import com.dodo.vehicle.UserAccount;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RelocationServiceTest extends ParkingFixture {

    private final UserAccount ana = user("ana");
    private final UserAccount boss = user("boss");

    @Test
    void movesTheSessionAndFreesTheOriginalSpot() {
        ParkingSession session = enter(car("CB1111AA"), NOON);
        assertEquals(Optional.empty(), relocation.relocate(session, spot3, NOON));
        assertEquals(spot3, session.spot());
        assertEquals(SpotState.FREE, spot1.state());
        assertEquals(SpotState.OCCUPIED, spot3.state());
        assertEquals(Money.of("2"), session.requestExit(hours(1)));
    }

    @Test
    void bookingOnTheTakenSpotMovesToTheSpotThatWasFreed() {
        ParkingSession session = enter(car("CB1111AA"), NOON);
        TemporaryReservation booking = new TemporaryReservation(ana, spot2, NOON, hours(3));
        reservations.add(booking);
        assertEquals(Optional.empty(), relocation.relocate(session, spot2, NOON));
        assertEquals(spot1, booking.spot());
    }

    @Test
    void reportsABookingThatCannotBeMoved() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession session = enter(car("CB1111AA"), NOON);
        TemporaryReservation booking = new TemporaryReservation(ana, spot3, NOON, hours(3));
        reservations.add(booking);
        givePermanentSpot(user("other"), spot2, PermanentBilling.FREE);
        assertEquals(Optional.of(booking), relocation.relocate(session, spot3, NOON));
    }

    @Test
    void strangerOnAPermanentSpotPaysThePenaltyAndTheHolderParksNearbyForFree() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession stranger = enter(car("CB1111AA"), NOON);
        relocation.relocate(stranger, spot1, NOON);
        assertEquals(Money.of("8"), stranger.requestExit(hours(2)));

        ParkingSession holder = enter(carOf(boss, "CB2222BB"), NOON);
        assertEquals(spot2, holder.spot());
        assertTrue(holder.isCovered());
    }

    @Test
    void cannotMoveOntoAnotherParkedCar() {
        ParkingSession first = enter(car("CB1111AA"), NOON);
        ParkingSession second = enter(car("CB2222BB"), NOON);
        assertThrows(IllegalStateException.class, () -> relocation.relocate(first, second.spot(), NOON));
        assertEquals(spot1, first.spot());
        assertEquals(SpotState.OCCUPIED, spot1.state());
    }
}
