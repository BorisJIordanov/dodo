package com.dodo.reservation;

import com.dodo.lot.ParkingSpot;
import com.dodo.vehicle.UserAccount;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** A spot that always belongs to its holder. It is never given to others or swapped. */
public final class PermanentReservation extends Reservation {

    private final Instant end;
    private final PermanentBilling billing;

    /** @param end when the holder gives up the spot, or null if that is not known */
    public PermanentReservation(UserAccount holder, ParkingSpot spot, Instant start, Instant end,
            PermanentBilling billing) {
        super(holder, spot, start, end);
        this.end = end;
        this.billing = Objects.requireNonNull(billing, "billing");
    }

    @Override
    public Optional<Instant> end() {
        return Optional.ofNullable(end);
    }

    @Override
    public boolean holdsAt(Instant now) {
        return status() == ReservationStatus.ACTIVE
                && !now.isBefore(start())
                && (end == null || now.isBefore(end));
    }

    public PermanentBilling billing() {
        return billing;
    }
}
