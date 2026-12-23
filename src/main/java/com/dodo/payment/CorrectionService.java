package com.dodo.payment;

import com.dodo.session.ParkingSession;
import com.dodo.session.SessionRegistry;
import com.dodo.session.SessionStatus;
import com.dodo.session.SpotRelease;
import com.dodo.tariff.Money;
import java.time.Instant;
import java.util.Optional;

/** Repairs the records after a car left on another car's session. */
public final class CorrectionService {

    private final SessionRegistry sessions;
    private final PaymentLedger ledger;
    private final DebtBook debts;
    private final PaymentGateway gateway;

    public CorrectionService(SessionRegistry sessions, PaymentLedger ledger, DebtBook debts, PaymentGateway gateway) {
        this.sessions = sessions;
        this.ledger = ledger;
        this.debts = debts;
        this.gateway = gateway;
    }

    /**
     * Reopens the session closed by mistake, so its driver can leave normally, and closes the
     * session of the car that really left. That car keeps its payment. Anything it paid too much
     * waits to be refunded with {@link #refund}, and anything it paid too little becomes a debt.
     */
    public ExitCorrection correct(ParkingSession charged, ParkingSession actual, Instant now) {
        requireCorrectable(charged, actual);
        Instant leftAt = charged.exitTime().orElseThrow();

        sessions.reopen(charged);
        Money due = actual.requestExit(leftAt);
        Money paid = transferPayment(charged, actual);
        actual.markPaid();
        actual.close(leftAt, SpotRelease.IMMEDIATELY);

        Money overpaid = paid.minus(due);
        Payment refund = overpaid.isPositive()
                ? ledger.startRefund(ledger.successfulCharge(actual).orElseThrow(), overpaid, now)
                : null;
        ExitCorrection correction = new ExitCorrection(charged, actual, refund, now);
        if (overpaid.isNegative()) {
            debts.add(new Debt(actual.vehicle().plate(), due.minus(paid), correction));
        }
        return correction;
    }

    /** Returns the overpaid amount through the bank. Safe to repeat if the bank did not answer. */
    public void refund(ExitCorrection correction, Instant now) {
        if (correction.isResolved()) {
            return;
        }
        Payment refund = correction.refund().orElseThrow();
        String chargeRef = refund.refunded().flatMap(Payment::providerRef).orElseThrow();
        refund.succeed(gateway.refund(refund.idempotencyKey(), chargeRef, refund.amount()), now);
        correction.resolve(now);
    }

    private void requireCorrectable(ParkingSession charged, ParkingSession actual) {
        if (charged.status() != SessionStatus.CLOSED) {
            throw new IllegalStateException("The charged session is not closed");
        }
        if (!actual.isOpen() || actual.status() == SessionStatus.PAID || ledger.pendingCharge(actual).isPresent()) {
            throw new IllegalStateException("The car that left must still have an open, unpaid session");
        }
        if (actual.entryTime().isAfter(charged.exitTime().orElseThrow())) {
            throw new IllegalStateException("The car entered after that exit");
        }
    }

    /** Moves the payment to the car that made it. Another car's debt it settled is owed again. */
    private Money transferPayment(ParkingSession charged, ParkingSession actual) {
        Optional<Payment> payment = ledger.successfulCharge(charged);
        if (payment.isEmpty()) {
            return Money.ZERO;
        }
        debts.oweAgain(payment.get());
        payment.get().transferTo(actual);
        return payment.get().amount();
    }
}
