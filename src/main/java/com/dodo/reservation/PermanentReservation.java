package com.dodo.reservation;

import com.dodo.lot.ParkingSpot;
import com.dodo.vehicle.UserAccount;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.Objects;

/** A spot that always belongs to its holder. It is never given to others or swapped. */
@Entity
@DiscriminatorValue("PERMANENT")
public class PermanentReservation extends Reservation {

    @Enumerated(EnumType.STRING)
    private PermanentBilling billing;

    protected PermanentReservation() {
    }

    /** @param end when the holder gives up the spot, or null if that is not known */
    public PermanentReservation(UserAccount holder, ParkingSpot spot, Instant start, Instant end,
            PermanentBilling billing) {
        super(holder, spot, start, end);
        this.billing = Objects.requireNonNull(billing, "billing");
    }

    @Override
    public boolean holdsAt(Instant now) {
        return status() == ReservationStatus.ACTIVE
                && !now.isBefore(start())
                && end().map(now::isBefore).orElse(true);
    }

    public PermanentBilling billing() {
        return billing;
    }
}
