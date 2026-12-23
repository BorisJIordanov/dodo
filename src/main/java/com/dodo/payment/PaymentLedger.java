package com.dodo.payment;

import com.dodo.session.ParkingSession;
import com.dodo.tariff.Money;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Every payment ever attempted. A session cannot be charged twice. */
public final class PaymentLedger {

    private final List<Payment> payments = new ArrayList<>();

    Payment startCharge(ParkingSession session, Money amount, Money collectedDebt, Instant now) {
        if (pendingCharge(session).isPresent() || successfulCharge(session).isPresent()) {
            throw new IllegalStateException("Session is already charged");
        }
        return add(Payment.charge(session, amount, collectedDebt, now));
    }

    Payment startRefund(Payment charge, Money amount, Instant now) {
        return add(Payment.refundOf(charge, amount, now));
    }

    public Optional<Payment> pendingCharge(ParkingSession session) {
        return findCharge(session, PaymentStatus.PENDING);
    }

    public Optional<Payment> successfulCharge(ParkingSession session) {
        return findCharge(session, PaymentStatus.SUCCEEDED);
    }

    public List<Payment> payments() {
        return List.copyOf(payments);
    }

    private Payment add(Payment payment) {
        payments.add(payment);
        return payment;
    }

    private Optional<Payment> findCharge(ParkingSession session, PaymentStatus status) {
        return payments.stream()
                .filter(payment -> payment.kind() == PaymentKind.CHARGE
                        && payment.session() == session && payment.status() == status)
                .findFirst();
    }
}
