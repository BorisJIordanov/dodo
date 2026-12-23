package com.dodo.reservation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.lot.ParkingSpot;
import com.dodo.session.ParkingFixture;
import com.dodo.vehicle.UserAccount;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class ReservationBookTest extends ParkingFixture {

    @Autowired
    private ReservationRepository repository;
    private UserAccount ana;
    private UserAccount boss;

    @BeforeEach
    void saveUsers() {
        ana = user("ana");
        boss = user("boss");
    }

    @Test
    void rejectsOverlappingReservationsForTheSameSpot() {
        book(ana, spot1, NOON, hours(2));
        assertThrows(DataIntegrityViolationException.class, () -> book(boss, spot1, hours(1), hours(3)));
        assertDoesNotThrow(() -> book(boss, spot1, hours(2), hours(4)));
        assertDoesNotThrow(() -> book(boss, spot3, hours(1), hours(3)));
    }

    @Test
    void cancelledReservationFreesThePeriod() {
        TemporaryReservation booking = book(ana, spot1, NOON, hours(2));
        transaction.executeWithoutResult(status -> repository.findById(booking.id()).orElseThrow().cancel());
        assertDoesNotThrow(() -> book(boss, spot1, NOON, hours(2)));
    }

    @Test
    void movesABookingToTheFirstSpotNobodyElseClaims() {
        TemporaryReservation booking = book(ana, spot1, NOON, hours(3));
        book(boss, spot2, hours(2), hours(4));
        assertEquals(Optional.of(spot3), move(booking));
        assertEquals(spot3, saved(booking).spot());
    }

    @Test
    void neverMovesABookingOntoAPermanentSpot() {
        TemporaryReservation booking = book(ana, spot1, NOON, hours(2));
        givePermanentSpot(boss, spot2, PermanentBilling.FREE);
        givePermanentSpot(user("other"), spot3, PermanentBilling.SUBSCRIPTION);
        assertEquals(Optional.empty(), move(booking));
        assertEquals(spot1, saved(booking).spot());
    }

    private Optional<ParkingSpot> move(TemporaryReservation booking) {
        return transaction.execute(status -> reservations.moveToEquivalentSpot(
                (TemporaryReservation) repository.findById(booking.id()).orElseThrow(), NOON));
    }
}
