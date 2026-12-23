package com.dodo.session;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.subscription.SubscriptionBook;
import com.dodo.subscription.SubscriptionTariff;
import com.dodo.tariff.Tariff;
import com.dodo.tariff.TariffPlan;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.Vehicle;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Lets a car in: picks its spot, picks its tariff and starts the session. */
public final class EntryService {

    private final ParkingLot lot;
    private final ReservationBook reservations;
    private final SubscriptionBook subscriptions;
    private final TariffPlan tariffs;
    private final SessionRegistry sessions;
    private final BarrierController barrier;

    public EntryService(ParkingLot lot, ReservationBook reservations, SubscriptionBook subscriptions,
            TariffPlan tariffs, SessionRegistry sessions, BarrierController barrier) {
        this.lot = lot;
        this.reservations = reservations;
        this.subscriptions = subscriptions;
        this.tariffs = tariffs;
        this.sessions = sessions;
        this.barrier = barrier;
    }

    /** @param type the kind of spot to look for when the vehicle has no reservation */
    public ParkingSession enter(Vehicle vehicle, SpotType type, Instant now) {
        sessions.requireNoOpenSession(vehicle);
        reservations.expireNoShows(now);

        Optional<Reservation> reservation = reservations.holdFor(vehicle, now);
        Tariff tariff = isCovered(vehicle, reservation, now) ? new SubscriptionTariff() : tariffs.tariffAt(now);
        ParkingSpot spot = reservation.isPresent()
                ? spotFor(reservation.get(), now)
                : firstFree(lot.spots(), type, now);

        spot.occupy(vehicle, reservations.holdOn(spot, now));
        if (reservation.orElse(null) instanceof TemporaryReservation booking) {
            booking.use(now);
        }
        ParkingSession session = new ParkingSession(vehicle, spot, tariff, now);
        sessions.add(session);
        barrier.openEntry();
        return session;
    }

    /** The reserved spot, or the nearest replacement when another car is standing on it. */
    private ParkingSpot spotFor(Reservation reservation, Instant now) {
        ParkingSpot reserved = reservation.spot();
        if (reserved.isFree()) {
            return reserved;
        }
        return switch (reservation) {
            case TemporaryReservation booking ->
                    reservations.moveToEquivalentSpot(booking, lot, now).orElseThrow(NoFreeSpotException::new);
            case PermanentReservation permanent -> firstFree(lot.spotsNearestTo(reserved), reserved.type(), now);
        };
    }

    private ParkingSpot firstFree(List<ParkingSpot> spots, SpotType type, Instant now) {
        return spots.stream()
                .filter(spot -> spot.type() == type && spot.isFree() && reservations.holdOn(spot, now).isEmpty())
                .findFirst()
                .orElseThrow(NoFreeSpotException::new);
    }

    /** A user's subscription or free spot pays for one car at a time. */
    private boolean isCovered(Vehicle vehicle, Optional<Reservation> reservation, Instant now) {
        if (vehicle.owner().isEmpty()) {
            return false;
        }
        UserAccount owner = vehicle.owner().get();
        boolean alreadyUsed = sessions.openSessions().stream()
                .anyMatch(session -> session.isCovered() && session.vehicle().isOwnedBy(owner));
        boolean parksForFree = reservation.orElse(null) instanceof PermanentReservation permanent
                && permanent.billing() == PermanentBilling.FREE;
        return !alreadyUsed && (parksForFree || subscriptions.hasActive(owner, lot.localDate(now)));
    }
}
