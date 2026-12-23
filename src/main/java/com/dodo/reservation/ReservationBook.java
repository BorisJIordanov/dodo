package com.dodo.reservation;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.vehicle.Vehicle;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Decides which spots are kept for whom. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ReservationBook {

    private final ReservationRepository reservations;
    private final ParkingSpotRepository spots;

    public ReservationBook(ReservationRepository reservations, ParkingSpotRepository spots) {
        this.reservations = reservations;
        this.spots = spots;
    }

    /** Saves the reservation. The database refuses it if it overlaps another one for the same spot. */
    @Transactional
    public Reservation add(Reservation reservation) {
        return reservations.saveAndFlush(reservation);
    }

    /** The reservation that keeps this spot right now. */
    public Optional<Reservation> holdOn(ParkingSpot spot, Instant now) {
        return holds(spot.zone().lot(), now).stream()
                .filter(reservation -> reservation.spot().equals(spot))
                .findFirst();
    }

    /** The reservation this vehicle can use right now. A permanent one comes first. */
    public Optional<Reservation> holdFor(Vehicle vehicle, ParkingLot lot, Instant now) {
        List<Reservation> usable = holds(lot, now).stream()
                .filter(reservation -> reservation.isHeldBy(vehicle))
                .toList();
        return usable.stream()
                .filter(PermanentReservation.class::isInstance)
                .findFirst()
                .or(() -> usable.stream().findFirst());
    }

    /** The spots that cannot be given to a car without a reservation right now. */
    public Set<UUID> heldSpotIds(ParkingLot lot, Instant now) {
        return holds(lot, now).stream()
                .map(reservation -> reservation.spot().id())
                .collect(Collectors.toCollection(HashSet::new));
    }

    /**
     * Moves a booking to the nearest free, unreserved spot of the same type.
     *
     * @return the new spot, or empty if there is none and the booking stays where it was
     */
    public Optional<ParkingSpot> moveToEquivalentSpot(TemporaryReservation booking, Instant now) {
        ParkingSpot original = booking.spot();
        ParkingLot lot = original.zone().lot();
        Set<UUID> excluded = heldSpotIds(lot, now);
        excluded.add(original.id());
        excluded.addAll(reservations.findSpotIdsClaimedByOthers(
                lot.id(), booking.id(), booking.start(), booking.end().orElseThrow()));
        Optional<ParkingSpot> replacement = spots
                .lockFree(lot.id(), original.type(), excluded, original.zone().id(), Limit.of(1))
                .stream()
                .findFirst();
        replacement.ifPresent(booking::changeSpot);
        return replacement;
    }

    public void expireNoShows(ParkingLot lot, Instant now) {
        for (Reservation reservation : reservations.findActiveStartingBy(lot.id(), now)) {
            if (reservation instanceof TemporaryReservation booking) {
                booking.expireIfNoShow(now);
            }
        }
    }

    private List<Reservation> holds(ParkingLot lot, Instant now) {
        return reservations.findActiveStartingBy(lot.id(), now.plus(TemporaryReservation.HELD_BEFORE_START)).stream()
                .filter(reservation -> reservation.holdsAt(now))
                .toList();
    }
}
