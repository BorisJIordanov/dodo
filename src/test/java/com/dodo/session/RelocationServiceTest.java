package com.dodo.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.ConflictException;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotState;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.tariff.Money;
import com.dodo.vehicle.UserAccount;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RelocationServiceTest extends ParkingFixture {

    private UserAccount ana;
    private UserAccount boss;

    @BeforeEach
    void saveUsers() {
        ana = user("ana");
        boss = user("boss");
    }

    @Test
    void movesTheSessionAndFreesTheOriginalSpot() {
        ParkingSession session = enter(car("CB1111AA"), NOON);
        assertEquals(Optional.empty(), relocate(session, spot3));
        assertEquals(spot3, saved(session).spot());
        assertEquals(SpotState.FREE, stateOf(spot1));
        assertEquals(SpotState.OCCUPIED, stateOf(spot3));
        assertEquals(Money.of("2"), saved(session).requestExit(hours(1)));
    }

    @Test
    void bookingOnTheTakenSpotMovesToTheSpotThatWasFreed() {
        ParkingSession session = enter(car("CB1111AA"), NOON);
        TemporaryReservation booking = book(ana, spot2, NOON, hours(3));
        assertEquals(Optional.empty(), relocate(session, spot2));
        assertEquals(spot1, saved(booking).spot());
    }

    @Test
    void reportsABookingThatCannotBeMoved() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession session = enter(car("CB1111AA"), NOON);
        TemporaryReservation booking = book(ana, spot3, NOON, hours(3));
        givePermanentSpot(user("other"), spot2, PermanentBilling.FREE);
        assertEquals(Optional.of(booking), relocate(session, spot3));
        assertEquals(spot3, saved(booking).spot());
    }

    @Test
    void strangerOnAPermanentSpotPaysThePenaltyAndTheHolderParksNearbyForFree() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession stranger = enter(car("CB1111AA"), NOON);
        relocate(stranger, spot1);
        assertEquals(Money.of("8"), saved(stranger).requestExit(hours(2)));

        ParkingSession holder = enter(carOf(boss, "CB2222BB"), NOON);
        assertEquals(spot2, holder.spot());
        assertTrue(holder.isCovered());
    }

    @Test
    void cannotMoveOntoAnotherParkedCar() {
        ParkingSession first = enter(car("CB1111AA"), NOON);
        ParkingSession second = enter(car("CB2222BB"), NOON);
        assertThrows(ConflictException.class, () -> relocate(first, second.spot()));
        assertEquals(spot1, saved(first).spot());
        assertEquals(SpotState.OCCUPIED, stateOf(spot1));
    }

    private Optional<TemporaryReservation> relocate(ParkingSession session, ParkingSpot actualSpot) {
        return relocation.relocate(session.id(), actualSpot.id(), NOON);
    }
}
