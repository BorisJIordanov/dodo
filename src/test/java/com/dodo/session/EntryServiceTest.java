package com.dodo.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.ConflictException;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotState;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.ReservationStatus;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.subscription.Subscription;
import com.dodo.subscription.SubscriptionRepository;
import com.dodo.tariff.Money;
import com.dodo.vehicle.UserAccount;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class EntryServiceTest extends ParkingFixture {

    @Autowired
    private SubscriptionRepository subscriptions;
    private UserAccount ana;
    private UserAccount boss;

    @BeforeEach
    void saveUsers() {
        ana = user("ana");
        boss = user("boss");
    }

    @Test
    void walkInGetsTheFirstUnreservedSpot() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession session = saved(enter(car("CB1111AA"), NOON));
        assertEquals(spot2, session.spot());
        assertEquals(SpotState.OCCUPIED, stateOf(spot2));
        assertEquals(1, barrier.entries());
    }

    @Test
    void lotIsFullWhenOnlyReservedSpotsAreLeft() {
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        enter(car("CB1111AA"), NOON);
        enter(car("CB2222BB"), NOON);
        assertThrows(NoFreeSpotException.class, () -> enter(car("CB3333CC"), NOON));
        assertEquals(2, barrier.entries());
    }

    @Test
    void sameCarCannotEnterTwice() {
        enter(car("CB1111AA"), NOON);
        assertThrows(ConflictException.class, () -> enter(car("CB1111AA"), hours(1)));
    }

    @Test
    void bookingHolderGetsTheReservedSpot() {
        TemporaryReservation booking = book(ana, spot2, NOON, hours(3));
        assertEquals(spot2, enter(carOf(ana, "CB1111AA"), NOON).spot());
        assertEquals(ReservationStatus.USED, saved(booking).status());
    }

    @Test
    void lateBookingHolderIsTreatedAsAWalkIn() {
        TemporaryReservation booking = book(ana, spot2, NOON, hours(3));
        assertEquals(spot1, enter(carOf(ana, "CB1111AA"), hours(1)).spot());
        assertEquals(ReservationStatus.EXPIRED, saved(booking).status());
    }

    @Test
    void bookingMovesWhenItsSpotIsStillTaken() {
        TemporaryReservation booking = book(ana, spot1, hours(2), hours(5));
        enter(car("CB1111AA"), NOON);
        assertEquals(spot2, enter(carOf(ana, "CB2222BB"), hours(2)).spot());
        assertEquals(spot2, saved(booking).spot());
        assertEquals(ReservationStatus.USED, saved(booking).status());
    }

    @Test
    void bossParksForFreeButOnlyWithOneCarAtATime() {
        givePermanentSpot(boss, spot3, PermanentBilling.FREE);
        ParkingSession first = enter(carOf(boss, "CB1111AA"), NOON);
        ParkingSession second = enter(carOf(boss, "CB2222BB"), NOON);
        assertEquals(spot3, first.spot());
        assertTrue(saved(first).isCovered());
        assertEquals(spot1, second.spot());
        assertFalse(saved(second).isCovered());
    }

    @Test
    void bossWhoseSpotIsTakenGetsAFreeSpotInTheSameZoneFirst() {
        ParkingSpot inZoneB = addSpot("B", "1");
        givePermanentSpot(boss, inZoneB, PermanentBilling.FREE);
        ParkingSpot neighbour = addSpot("B", "2");
        relocation.relocate(enter(car("CB1111AA"), NOON).id(), inZoneB.id(), NOON);
        assertEquals(neighbour, enter(carOf(boss, "CB2222BB"), NOON).spot());
    }

    @Test
    void payingSpotHolderNeedsAnActiveSubscription() {
        givePermanentSpot(ana, spot3, PermanentBilling.SUBSCRIPTION);
        ParkingSession session = enter(carOf(ana, "CB1111AA"), NOON);
        assertEquals(spot3, session.spot());
        assertFalse(session.isCovered());
    }

    @Test
    void subscriberIsCoveredOnAnySpot() {
        subscriptions.save(Subscription.monthly(ana, lot, LocalDate.of(2027, 1, 1), 1));
        ParkingSession session = enter(carOf(ana, "CB1111AA"), NOON);
        assertEquals(spot1, session.spot());
        assertTrue(session.isCovered());
    }

    @Test
    void subscriptionEndsOnItsLastDay() {
        subscriptions.save(Subscription.monthly(ana, lot, LocalDate.of(2026, 12, 15), 1));
        assertFalse(enter(carOf(ana, "CB1111AA"), NOON).isCovered());
    }

    @Test
    void carAlreadyInsideKeepsItsPriceAfterAChange() {
        changePrice(hours(1), Money.of("5"), NOON);
        ParkingSession before = saved(enter(car("CB1111AA"), NOON));
        ParkingSession after = saved(enter(car("CB2222BB"), hours(1)));
        assertEquals(Money.of("6"), before.requestExit(hours(3)));
        assertEquals(Money.of("10"), after.requestExit(hours(3)));
    }
}
