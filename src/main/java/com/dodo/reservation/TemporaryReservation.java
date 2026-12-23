package com.dodo.reservation;

import com.dodo.lot.ParkingSpot;
import com.dodo.vehicle.UserAccount;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** A customer's booking for a fixed period. Its spot may be swapped for an equivalent one. */
public final class TemporaryReservation extends Reservation {

    public static final Duration HELD_BEFORE_START = Duration.ofMinutes(15);
    public static final Duration NO_SHOW_AFTER_START = Duration.ofMinutes(30);

    private final Instant end;

    public TemporaryReservation(UserAccount holder, ParkingSpot spot, Instant start, Instant end) {
        super(holder, spot, start, Objects.requireNonNull(end, "end"));
        this.end = end;
    }

    @Override
    public Optional<Instant> end() {
        return Optional.of(end);
    }

    @Override
    public boolean holdsAt(Instant now) {
        return status() == ReservationStatus.ACTIVE
                && !now.isBefore(start().minus(HELD_BEFORE_START))
                && now.isBefore(holdEnds());
    }

    /** Marks the reservation as used when its holder arrives. */
    public void use(Instant now) {
        if (!holdsAt(now)) {
            throw new IllegalStateException("Reservation is not in force");
        }
        changeStatus(ReservationStatus.USED);
    }

    /** Expires the reservation if the holder did not arrive in time. */
    public void expireIfNoShow(Instant now) {
        if (status() == ReservationStatus.ACTIVE && !now.isBefore(holdEnds())) {
            changeStatus(ReservationStatus.EXPIRED);
        }
    }

    private Instant holdEnds() {
        Instant noShow = start().plus(NO_SHOW_AFTER_START);
        return noShow.isBefore(end) ? noShow : end;
    }
}
