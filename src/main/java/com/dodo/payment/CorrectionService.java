package com.dodo.payment;

import com.dodo.common.ConflictException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionRepository;
import com.dodo.session.SessionStatus;
import com.dodo.session.SpotRelease;
import com.dodo.tariff.Money;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Repairs the records after a car left on another car's session. */
@Service
public class CorrectionService {

    private final SessionRepository sessions;
    private final ParkingSpotRepository spots;
    private final PaymentRepository payments;
    private final ExitCorrectionRepository corrections;
    private final DebtBook debts;
    private final PaymentGateway gateway;
    private final TransactionTemplate transaction;

    public CorrectionService(SessionRepository sessions, ParkingSpotRepository spots, PaymentRepository payments,
            ExitCorrectionRepository corrections, DebtBook debts, PaymentGateway gateway,
            TransactionTemplate transaction) {
        this.sessions = sessions;
        this.spots = spots;
        this.payments = payments;
        this.corrections = corrections;
        this.debts = debts;
        this.gateway = gateway;
        this.transaction = transaction;
    }

    /**
     * Reopens the session closed by mistake, so its driver can leave normally, and closes the
     * session of the car that really left. That car keeps its payment. Anything it paid too much
     * waits to be refunded with {@link #refund}, and anything it paid too little becomes a debt.
     */
    @Transactional
    public ExitCorrection correct(UUID chargedSessionId, UUID actualSessionId, Instant now) {
        // Always in the same order, so two corrections cannot block each other.
        Stream.of(chargedSessionId, actualSessionId).sorted().forEach(sessions::lock);
        ParkingSession charged = sessions.findById(chargedSessionId).orElseThrow();
        ParkingSession actual = sessions.findById(actualSessionId).orElseThrow();
        requireCorrectable(charged, actual);
        spots.lock(charged.spot(), actual.spot());
        Instant leftAt = charged.exitTime().orElseThrow();

        charged.reopen();
        Money due = actual.requestExit(leftAt);
        Optional<Payment> payment = payments.findCharge(charged, PaymentStatus.SUCCEEDED);
        payment.ifPresent(paid -> {
            paid.transferTo(actual);
            debts.oweAgain(paid);
        });
        actual.markPaid();
        actual.close(leftAt, SpotRelease.IMMEDIATELY);

        Money overpaid = payment.map(Payment::amount).orElse(Money.ZERO).minus(due);
        Payment refund = overpaid.isPositive()
                ? payments.save(Payment.refundOf(payment.orElseThrow(), overpaid, now))
                : null;
        ExitCorrection correction = corrections.save(new ExitCorrection(charged, actual, refund, now));
        if (overpaid.isNegative()) {
            debts.add(new Debt(actual.vehicle().plate(), Money.ZERO.minus(overpaid), correction));
        }
        return correction;
    }

    /** Returns the overpaid amount through the bank. Safe to repeat if the bank did not answer. */
    @Transactional(propagation = Propagation.NEVER)
    public void refund(UUID correctionId, Instant now) {
        Optional<RefundOrder> order = transaction.execute(status -> openRefund(correctionId));
        if (order.isEmpty()) {
            return;
        }
        String refundRef = gateway.refund(order.get().key(), order.get().chargeRef(), order.get().amount());
        transaction.executeWithoutResult(status -> {
            if (openRefund(correctionId).isPresent()) {
                ExitCorrection correction = corrections.findById(correctionId)
                .orElseThrow(() -> new NotFoundException("Correction", correctionId));
                correction.refund().orElseThrow().succeed(refundRef, now);
                correction.resolve(now);
            }
        });
    }

    private Optional<RefundOrder> openRefund(UUID correctionId) {
        ExitCorrection correction = corrections.findById(correctionId)
                .orElseThrow(() -> new NotFoundException("Correction", correctionId));
        if (correction.isResolved()) {
            return Optional.empty();
        }
        Payment refund = correction.refund().orElseThrow();
        String chargeRef = refund.refunded().flatMap(Payment::providerRef).orElseThrow();
        return Optional.of(new RefundOrder(refund.idempotencyKey(), chargeRef, refund.amount()));
    }

    private void requireCorrectable(ParkingSession charged, ParkingSession actual) {
        if (charged.status() != SessionStatus.CLOSED) {
            throw new ConflictException("The charged session is not closed");
        }
        if (!actual.isOpen() || actual.status() == SessionStatus.PAID
                || payments.findCharge(actual, PaymentStatus.PENDING).isPresent()) {
            throw new ConflictException("The car that left must still have an open, unpaid session");
        }
        if (actual.entryTime().isAfter(charged.exitTime().orElseThrow())) {
            throw new ConflictException("The car entered after that exit");
        }
        if (sessions.isInside(charged.vehicle().plate())) {
            throw new ConflictException("Vehicle " + charged.vehicle().plate() + " has entered again since");
        }
    }

    private record RefundOrder(UUID key, String chargeRef, Money amount) {
    }
}
