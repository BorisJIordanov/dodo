package com.dodo.api;

import com.dodo.session.ParkingSession;
import com.dodo.session.SessionPricing;
import com.dodo.session.SessionStatus;
import com.dodo.tariff.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * @param amount    what the stay costs, or null before the car asks to leave
 * @param costSoFar what the stay would cost if the car left now, or null once it has paid
 */
record SessionView(UUID id, String plate, UUID lotId, String lot, UUID spotId, String zone, String spot, SessionStatus status,
        SessionPricing pricing, Instant entryTime, Instant exitTime, BigDecimal amount, BigDecimal costSoFar,
        boolean spotCheckPending) {

    /** For people who prove only that they know the visit, not that the car is theirs. */
    SessionView withoutPlate() {
        return new SessionView(id, null, lotId, lot, spotId, zone, spot, status, pricing, entryTime, exitTime, amount,
                costSoFar, spotCheckPending);
    }

    /** Must be called inside a transaction. */
    static SessionView of(ParkingSession session, Instant now) {
        boolean unpaid = session.status() == SessionStatus.ACTIVE
                || session.status() == SessionStatus.AWAITING_PAYMENT;
        return new SessionView(session.id(), session.vehicle().plate().value(),
                session.spot().zone().lot().id(), session.spot().zone().lot().name(), session.spot().id(),
                session.spot().zone().name(), session.spot().code(), session.status(), session.pricing(),
                session.entryTime(), session.exitTime().orElse(null),
                session.amountDue().map(Money::amount).orElse(null),
                unpaid ? session.costAt(now).amount() : null, session.isSpotCheckPending());
    }
}
