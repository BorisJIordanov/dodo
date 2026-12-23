package com.dodo.session;

import com.dodo.common.ConflictException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.lot.SpotType;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.subscription.SubscriptionRepository;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffPlanRepository;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import com.dodo.vehicle.Vehicle;
import com.dodo.vehicle.VehicleRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Lets a car in: picks its spot, picks its price and starts the session. */
@Service
public class EntryService {

    private final ParkingLotRepository lots;
    private final ParkingSpotRepository spots;
    private final VehicleRepository vehicles;
    private final UserAccountRepository users;
    private final ReservationBook reservations;
    private final SubscriptionRepository subscriptions;
    private final TariffPlanRepository tariffs;
    private final SessionRepository sessions;
    private final BarrierController barrier;
    private final TransactionTemplate transaction;

    public EntryService(ParkingLotRepository lots, ParkingSpotRepository spots, VehicleRepository vehicles,
            UserAccountRepository users, ReservationBook reservations, SubscriptionRepository subscriptions,
            TariffPlanRepository tariffs, SessionRepository sessions, BarrierController barrier,
            TransactionTemplate transaction) {
        this.lots = lots;
        this.spots = spots;
        this.vehicles = vehicles;
        this.users = users;
        this.reservations = reservations;
        this.subscriptions = subscriptions;
        this.tariffs = tariffs;
        this.sessions = sessions;
        this.barrier = barrier;
        this.transaction = transaction;
    }

    /**
     * The barrier opens only after the session is saved, so this must not run inside a transaction.
     *
     * @param type the kind of spot to look for when the vehicle has no reservation
     */
    @Transactional(propagation = Propagation.NEVER)
    public ParkingSession enter(UUID lotId, PlateNumber plate, SpotType type, Instant now) {
        ParkingSession session = transaction.execute(status -> startSession(lotId, plate, type, now));
        barrier.openEntry();
        return session;
    }

    private ParkingSession startSession(UUID lotId, PlateNumber plate, SpotType type, Instant now) {
        if (sessions.isInside(plate)) {
            throw new ConflictException("Vehicle " + plate + " is already inside");
        }
        ParkingLot lot = lots.findById(lotId)
                .orElseThrow(() -> new NotFoundException("Parking lot", lotId));
        TariffPlan prices = tariffs.findByLot(lot)
                .orElseThrow(() -> new ConflictException(lot.name() + " has no tariff yet"));
        Vehicle vehicle = vehicles.findByPlate(plate).orElseGet(() -> vehicles.save(new Vehicle(plate)));
        reservations.expireNoShows(lot, now);

        Optional<Reservation> reservation = reservations.holdFor(vehicle, lot, now);
        boolean covered = isCovered(vehicle, lot, reservation, now);
        ParkingSpot spot = reservation.isPresent()
                ? spotFor(reservation.get(), lot, now)
                : lockFirstFree(lot, type, null, now);

        spot.occupy(vehicle, reservations.holdOn(spot, now));
        if (reservation.orElse(null) instanceof TemporaryReservation booking) {
            booking.use(now);
        }
        return sessions.save(new ParkingSession(vehicle, spot, prices.versionAt(now), covered, now));
    }

    /** The reserved spot, or the nearest replacement when another car is standing on it. */
    private ParkingSpot spotFor(Reservation reservation, ParkingLot lot, Instant now) {
        ParkingSpot reserved = reservation.spot();
        spots.lock(reserved);
        if (reserved.isFree()) {
            return reserved;
        }
        if (reservation instanceof TemporaryReservation booking) {
            return reservations.moveToEquivalentSpot(booking, now).orElseThrow(NoFreeSpotException::new);
        }
        return lockFirstFree(lot, reserved.type(), reserved.zone().id(), now);
    }

    private ParkingSpot lockFirstFree(ParkingLot lot, SpotType type, UUID preferredZoneId, Instant now) {
        return spots.lockFree(lot.id(), type, reservations.heldSpotIds(lot, now), preferredZoneId, Limit.of(1))
                .stream()
                .findFirst()
                .orElseThrow(NoFreeSpotException::new);
    }

    /** A user's subscription or free spot pays for one car at a time. */
    private boolean isCovered(Vehicle vehicle, ParkingLot lot, Optional<Reservation> reservation, Instant now) {
        if (vehicle.owner().isEmpty()) {
            return false;
        }
        // Two cars of one owner may arrive at two entrances. The second waits here for the first.
        UserAccount owner = users.lock(vehicle.owner().get().id()).orElseThrow();
        boolean parksForFree = reservation.orElse(null) instanceof PermanentReservation permanent
                && permanent.billing() == PermanentBilling.FREE;
        return !sessions.hasCoveredCarInside(owner, lot)
                && (parksForFree || subscriptions.covers(owner, lot, lot.localDate(now)));
    }
}
