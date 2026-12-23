package com.dodo.session;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.tariff.PenaltyTariff;
import java.time.Instant;
import java.util.Optional;

/** Corrects the records when a car stands on another spot than the one it was given. */
public final class RelocationService {

    private final ParkingLot lot;
    private final ReservationBook reservations;

    public RelocationService(ParkingLot lot, ReservationBook reservations) {
        this.lot = lot;
        this.reservations = reservations;
    }

    /**
     * Moves the session to the spot the car is really on. A booking for that spot moves to an
     * equivalent one. On someone else's permanent spot the car pays the penalty rate instead.
     *
     * @return the booking that is left without a usable spot, if no equivalent one was free
     */
    public Optional<TemporaryReservation> relocate(ParkingSession session, ParkingSpot actualSpot, Instant now) {
        Optional<Reservation> othersHold = reservations.holdOn(actualSpot, now)
                .filter(hold -> !hold.isHeldBy(session.vehicle()));
        session.moveTo(actualSpot);
        if (othersHold.isEmpty()) {
            return Optional.empty();
        }
        if (othersHold.get() instanceof TemporaryReservation booking) {
            boolean moved = reservations.moveToEquivalentSpot(booking, lot, now).isPresent();
            return moved ? Optional.empty() : Optional.of(booking);
        }
        session.applyPenalty(PenaltyTariff.DEFAULT_MULTIPLIER);
        return Optional.empty();
    }
}
