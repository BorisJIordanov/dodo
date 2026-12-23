package com.dodo.reservation;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.vehicle.Vehicle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** All reservations of a lot. Keeps two of them from claiming the same spot at the same time. */
public final class ReservationBook {

    private final List<Reservation> reservations = new ArrayList<>();

    public void add(Reservation reservation) {
        if (reservations.stream().anyMatch(reservation::conflictsWith)) {
            throw new IllegalStateException(
                    "Spot " + reservation.spot().code() + " is already reserved for that period");
        }
        reservations.add(reservation);
    }

    /** The reservation that keeps this spot right now. */
    public Optional<Reservation> holdOn(ParkingSpot spot, Instant now) {
        return reservations.stream()
                .filter(reservation -> reservation.spot().equals(spot) && reservation.holdsAt(now))
                .findFirst();
    }

    /** The reservation this vehicle can use right now. A permanent one comes first. */
    public Optional<Reservation> holdFor(Vehicle vehicle, Instant now) {
        List<Reservation> usable = reservations.stream()
                .filter(reservation -> reservation.isHeldBy(vehicle) && reservation.holdsAt(now))
                .toList();
        return usable.stream()
                .filter(PermanentReservation.class::isInstance)
                .findFirst()
                .or(() -> usable.stream().findFirst());
    }

    /**
     * Moves a booking to the nearest free, unreserved spot of the same type.
     *
     * @return the new spot, or empty if there is none and the booking stays where it was
     */
    public Optional<ParkingSpot> moveToEquivalentSpot(TemporaryReservation booking, ParkingLot lot, Instant now) {
        ParkingSpot original = booking.spot();
        for (ParkingSpot candidate : lot.spotsNearestTo(original)) {
            if (candidate.equals(original) || candidate.type() != original.type()
                    || !candidate.isFree() || holdOn(candidate, now).isPresent()) {
                continue;
            }
            booking.changeSpot(candidate);
            if (reservations.stream().noneMatch(other -> other != booking && other.conflictsWith(booking))) {
                return Optional.of(candidate);
            }
            booking.changeSpot(original);
        }
        return Optional.empty();
    }

    public void expireNoShows(Instant now) {
        for (Reservation reservation : reservations) {
            if (reservation instanceof TemporaryReservation booking) {
                booking.expireIfNoShow(now);
            }
        }
    }
}
