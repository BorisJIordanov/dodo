package com.dodo.payment;

import com.dodo.session.BarrierController;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionRepository;
import com.dodo.session.SessionStatus;
import com.dodo.session.SpotRelease;
import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Takes payment and lets the car out. A database transaction cannot undo a bank charge, so the
 * charge happens between two transactions: the first saves what is about to be charged, the second
 * saves the payment and the session together. A declined card or a lost connection leaves the car
 * inside with its session open, and the exit can be tried again.
 */
@Service
public class ExitService {

    private final SessionRepository sessions;
    private final PaymentRepository payments;
    private final DebtBook debts;
    private final PaymentGateway gateway;
    private final BarrierController barrier;
    private final TransactionTemplate transaction;

    public ExitService(SessionRepository sessions, PaymentRepository payments, DebtBook debts,
            PaymentGateway gateway, BarrierController barrier, TransactionTemplate transaction) {
        this.sessions = sessions;
        this.payments = payments;
        this.debts = debts;
        this.gateway = gateway;
        this.barrier = barrier;
        this.transaction = transaction;
    }

    @Transactional(propagation = Propagation.NEVER)
    public ExitResult exit(UUID sessionId, SpotRelease release, Instant now) {
        Optional<Payment> payment = transaction.execute(status -> preparePayment(sessionId, now));
        if (payment.isPresent()) {
            // An unknown outcome throws here. The payment stays pending and the next try repeats the same key.
            Optional<String> providerRef = gateway.charge(payment.get().idempotencyKey(), payment.get().amount());
            transaction.executeWithoutResult(
                    status -> recordOutcome(sessionId, payment.get().id(), providerRef, now));
            if (providerRef.isEmpty()) {
                return ExitResult.PAYMENT_DECLINED;
            }
        }
        barrier.openExit();
        transaction.executeWithoutResult(
                status -> sessions.lock(sessionId).orElseThrow().close(now, release));
        return ExitResult.LEFT;
    }

    /** @return the payment to charge, or empty when nothing is due */
    private Optional<Payment> preparePayment(UUID sessionId, Instant now) {
        ParkingSession session = sessions.lock(sessionId).orElseThrow();
        if (session.status() == SessionStatus.PAID) {
            return Optional.empty();
        }
        Optional<Payment> pending = payments.findCharge(session, PaymentStatus.PENDING);
        if (pending.isPresent()) {
            return pending;
        }
        PlateNumber plate = session.vehicle().plate();
        Money total = session.requestExit(now).plus(debts.owedBy(plate));
        if (!total.isPositive()) {
            session.markPaid();
            return Optional.empty();
        }
        Payment payment = payments.save(Payment.charge(session, total, now));
        debts.collect(plate, payment);
        return Optional.of(payment);
    }

    private void recordOutcome(UUID sessionId, UUID paymentId, Optional<String> providerRef, Instant now) {
        ParkingSession session = sessions.lock(sessionId).orElseThrow();
        Payment payment = payments.findById(paymentId).orElseThrow();
        if (payment.status() != PaymentStatus.PENDING) {
            // A repeated attempt for the same payment has already recorded the answer.
            return;
        }
        if (providerRef.isPresent()) {
            payment.succeed(providerRef.get(), now);
            session.markPaid();
        } else {
            payment.fail();
            debts.oweAgain(payment);
        }
    }
}
