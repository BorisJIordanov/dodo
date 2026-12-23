package com.dodo.reservation;

import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotHold;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.Vehicle;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Keeps a spot for one user during a period of time. */
public abstract sealed class Reservation implements SpotHold
        permits TemporaryReservation, PermanentReservation {

    private final UserAccount holder;
    private final Instant start;
    private ParkingSpot spot;
    private ReservationStatus status = ReservationStatus.ACTIVE;

    protected Reservation(UserAccount holder, ParkingSpot spot, Instant start, Instant end) {
        this.holder = Objects.requireNonNull(holder, "holder");
        this.spot = Objects.requireNonNull(spot, "spot");
        this.start = Objects.requireNonNull(start, "start");
        if (end != null && !end.isAfter(start)) {
            throw new IllegalArgumentException("Reservation must end after it starts");
        }
    }

    /** Empty when the reservation has no end date. */
    public abstract Optional<Instant> end();

    /** Whether the spot must be kept for the holder at this moment. */
    public abstract boolean holdsAt(Instant now);

    @Override
    public boolean isHeldBy(Vehicle vehicle) {
        return vehicle.isOwnedBy(holder);
    }

    public void cancel() {
        requireActive();
        status = ReservationStatus.CANCELLED;
    }

    /** Whether both reservations claim the same spot for some common moment. */
    boolean conflictsWith(Reservation other) {
        return spot == other.spot && claimsSpot() && other.claimsSpot()
                && startsBefore(other.end()) && other.startsBefore(end());
    }

    private boolean claimsSpot() {
        return status == ReservationStatus.ACTIVE || status == ReservationStatus.USED;
    }

    private boolean startsBefore(Optional<Instant> moment) {
        return moment.isEmpty() || start.isBefore(moment.get());
    }

    void changeStatus(ReservationStatus newStatus) {
        requireActive();
        status = newStatus;
    }

    void changeSpot(ParkingSpot newSpot) {
        requireActive();
        spot = newSpot;
    }

    private void requireActive() {
        if (status != ReservationStatus.ACTIVE) {
            throw new IllegalStateException("Reservation is " + status);
        }
    }

    public UserAccount holder() {
        return holder;
    }

    public ParkingSpot spot() {
        return spot;
    }

    public Instant start() {
        return start;
    }

    public ReservationStatus status() {
        return status;
    }
}
