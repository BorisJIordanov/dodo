package com.dodo.session;

import com.dodo.common.InvalidInputException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.tariff.PenaltyTariff;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Corrects the records when a car stands on another spot than the one it was given. */
@Service
public class RelocationService {

    private final SessionRepository sessions;
    private final ParkingSpotRepository spots;
    private final ReservationBook reservations;

    public RelocationService(SessionRepository sessions, ParkingSpotRepository spots, ReservationBook reservations) {
        this.sessions = sessions;
        this.spots = spots;
        this.reservations = reservations;
    }

    /**
     * Moves the session to the spot the car is really on. A booking for that spot moves to an
     * equivalent one. On someone else's permanent spot the car pays the penalty rate instead.
     *
     * @return the booking that is left without a usable spot, if no equivalent one was free
     */
    @Transactional
    public Optional<TemporaryReservation> relocate(UUID sessionId, UUID actualSpotId, Instant now) {
        ParkingSession session = sessions.lock(sessionId);
        ParkingSpot actualSpot = spots.findById(actualSpotId)
                .orElseThrow(() -> new NotFoundException("Spot", actualSpotId));
        if (!actualSpot.zone().lot().equals(session.spot().zone().lot())) {
            throw new InvalidInputException("The spot is in another parking lot");
        }
        spots.lock(session.spot(), actualSpot);

        Optional<Reservation> othersHold = reservations.holdOn(actualSpot, now)
                .filter(hold -> !hold.isHeldBy(session.vehicle()));
        session.moveTo(actualSpot);
        if (othersHold.isEmpty()) {
            return Optional.empty();
        }
        if (othersHold.get() instanceof TemporaryReservation booking) {
            boolean moved = reservations.moveToEquivalentSpot(booking, now).isPresent();
            return moved ? Optional.empty() : Optional.of(booking);
        }
        session.applyPenalty(PenaltyTariff.DEFAULT_MULTIPLIER);
        return Optional.empty();
    }

    /** An operator has seen that the spot is empty after an uncertain exit. */
    @Transactional
    public void confirmSpotEmpty(UUID sessionId) {
        sessions.lock(sessionId).confirmSpotEmpty();
    }
}
