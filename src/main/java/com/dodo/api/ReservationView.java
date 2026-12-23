package com.dodo.api;

import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * @param end     null when a permanent reservation has no end date
 * @param billing how a permanent holder pays, or null for a temporary reservation
 */
record ReservationView(UUID id, String kind, UUID userId, String userName, UUID lotId, String lot, UUID spotId,
        String zone, String spot, Instant start, Instant end, ReservationStatus status, PermanentBilling billing) {

    /** Must be called inside a transaction. */
    static ReservationView of(Reservation reservation) {
        PermanentBilling billing = reservation instanceof PermanentReservation permanent ? permanent.billing() : null;
        return new ReservationView(reservation.id(), billing == null ? "TEMPORARY" : "PERMANENT",
                reservation.holder().id(), reservation.holder().name(), reservation.spot().zone().lot().id(),
                reservation.spot().zone().lot().name(),
                reservation.spot().id(), reservation.spot().zone().name(), reservation.spot().code(),
                reservation.start(), reservation.end().orElse(null), reservation.status(), billing);
    }
}
