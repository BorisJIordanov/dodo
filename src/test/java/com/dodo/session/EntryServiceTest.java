package com.dodo.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.ReservationStatus;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.subscription.Subscription;
import com.dodo.tariff.HourlyTariff;
import com.dodo.tariff.Money;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.Vehicle;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EntryServiceTest extends ParkingFixture {

    private final UserAccount ana = user("ana");
    private final UserAccount boss = user("boss");

    @Test
    void walkInGetsTheFirstUnreservedSpot() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession session = enter(car("CB1111AA"), NOON);
        assertEquals(spot2, session.spot());
        assertEquals(1, barrier.entries);
    }

    @Test
    void lotIsFullWhenOnlyReservedSpotsAreLeft() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        enter(car("CB1111AA"), NOON);
        enter(car("CB2222BB"), NOON);
        assertThrows(NoFreeSpotException.class, () -> enter(car("CB3333CC"), NOON));
        assertEquals(2, barrier.entries);
    }

    @Test
    void sameCarCannotEnterTwice() {
        enter(car("CB1111AA"), NOON);
        assertThrows(IllegalStateException.class, () -> enter(car("CB1111AA"), hours(1)));
    }

    @Test
    void bookingHolderGetsTheReservedSpot() {
        TemporaryReservation booking = new TemporaryReservation(ana, spot2, NOON, hours(3));
        reservations.add(booking);
        assertEquals(spot2, enter(carOf(ana, "CB1111AA"), NOON).spot());
        assertEquals(ReservationStatus.USED, booking.status());
    }

    @Test
    void bookingMovesWhenItsSpotIsStillTaken() {
        TemporaryReservation booking = new TemporaryReservation(ana, spot1, hours(2), hours(5));
        reservations.add(booking);
        enter(car("CB1111AA"), NOON);
        assertEquals(spot2, enter(carOf(ana, "CB2222BB"), hours(2)).spot());
        assertEquals(spot2, booking.spot());
        assertEquals(ReservationStatus.USED, booking.status());
    }

    @Test
    void bossParksForFreeButOnlyWithOneCarAtATime() {
        givePermanentSpot(boss, spot3, PermanentBilling.FREE);
        ParkingSession first = enter(carOf(boss, "CB1111AA"), NOON);
        ParkingSession second = enter(carOf(boss, "CB2222BB"), NOON);
        assertEquals(spot3, first.spot());
        assertTrue(first.isCovered());
        assertEquals(spot1, second.spot());
        assertFalse(second.isCovered());
    }

    @Test
    void payingSpotHolderNeedsAnActiveSubscription() {
        givePermanentSpot(ana, spot3, PermanentBilling.SUBSCRIPTION);
        Vehicle vehicle = carOf(ana, "CB1111AA");
        ParkingSession session = enter(vehicle, NOON);
        assertEquals(spot3, session.spot());
        assertFalse(session.isCovered());
    }

    @Test
    void subscriberIsCoveredOnAnySpot() {
        subscriptions.add(Subscription.monthly(ana, LocalDate.of(2027, 1, 1), 1));
        ParkingSession session = enter(carOf(ana, "CB1111AA"), NOON);
        assertEquals(spot1, session.spot());
        assertTrue(session.isCovered());
    }

    @Test
    void carAlreadyInsideKeepsItsPriceAfterAChange() {
        tariffs.scheduleChange(hours(1), new HourlyTariff(Money.of("5")), NOON);
        ParkingSession before = enter(car("CB1111AA"), NOON);
        ParkingSession after = enter(car("CB2222BB"), hours(1));
        assertEquals(Money.of("6"), before.requestExit(hours(3)));
        assertEquals(Money.of("10"), after.requestExit(hours(3)));
    }
}
