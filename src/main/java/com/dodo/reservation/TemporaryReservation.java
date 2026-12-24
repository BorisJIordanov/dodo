package com.dodo.reservation;

import com.dodo.common.ConflictException;
import com.dodo.lot.ParkingSpot;
import com.dodo.vehicle.UserAccount;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** A customer's booking for a fixed period. Its spot may be swapped for an equivalent one. */
@Entity
@DiscriminatorValue("TEMPORARY")
public class TemporaryReservation extends Reservation {

    public static final Duration HELD_BEFORE_START = Duration.ofMinutes(15);
    public static final Duration NO_SHOW_AFTER_START = Duration.ofMinutes(30);

    protected TemporaryReservation() {
    }

    public TemporaryReservation(UserAccount holder, ParkingSpot spot, Instant start, Instant end) {
        super(holder, spot, start, Objects.requireNonNull(end, "end"));
    }

    @Override
    public boolean holdsAt(Instant now) {
        return status() == ReservationStatus.ACTIVE
                && !now.isBefore(heldFrom())
                && now.isBefore(heldUntil());
    }

    /** Whether the holder may still come. */
    public boolean isUpcoming(Instant now) {
        return status() == ReservationStatus.ACTIVE && now.isBefore(heldUntil());
    }

    /** Marks the reservation as used when its holder arrives. */
    public void use(Instant now) {
        if (!holdsAt(now)) {
            throw new ConflictException("Reservation is not in force");
        }
        changeStatus(ReservationStatus.USED);
    }

    /** Expires the reservation if the holder did not arrive in time. */
    public void expireIfNoShow(Instant now) {
        if (status() == ReservationStatus.ACTIVE && !now.isBefore(heldUntil())) {
            changeStatus(ReservationStatus.EXPIRED);
        }
    }

    public Instant heldFrom() {
        return start().minus(HELD_BEFORE_START);
    }

    /** After this moment the holder is considered absent. */
    public Instant heldUntil() {
        Instant noShow = start().plus(NO_SHOW_AFTER_START);
        return end().filter(noShow::isAfter).orElse(noShow);
    }
}
