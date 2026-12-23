package com.dodo.payment;

import com.dodo.session.BarrierController;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionStatus;
import com.dodo.session.SpotRelease;
import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import java.time.Instant;
import java.util.Optional;

/**
 * Takes payment and lets the car out. A declined card or a lost connection leaves the car inside
 * with its session open, and the exit can be tried again.
 */
public final class ExitService {

    private final PaymentLedger ledger;
    private final DebtBook debts;
    private final PaymentGateway gateway;
    private final BarrierController barrier;

    public ExitService(PaymentLedger ledger, DebtBook debts, PaymentGateway gateway, BarrierController barrier) {
        this.ledger = ledger;
        this.debts = debts;
        this.gateway = gateway;
        this.barrier = barrier;
    }

    public ExitResult exit(ParkingSession session, SpotRelease release, Instant now) {
        if (session.status() != SessionStatus.PAID && !pay(session, now)) {
            return ExitResult.PAYMENT_DECLINED;
        }
        barrier.openExit();
        session.close(now, release);
        return ExitResult.LEFT;
    }

    private boolean pay(ParkingSession session, Instant now) {
        Payment payment = ledger.pendingCharge(session).orElse(null);
        if (payment == null) {
            PlateNumber plate = session.vehicle().plate();
            Money debt = debts.owedBy(plate);
            Money total = session.requestExit(now).plus(debt);
            if (!total.isPositive()) {
                session.markPaid();
                return true;
            }
            payment = ledger.startCharge(session, total, debt, now);
        }
        // An unknown outcome throws here. The payment stays pending and the next try repeats the same key.
        Optional<String> providerRef = gateway.charge(payment.idempotencyKey(), payment.amount());
        if (providerRef.isEmpty()) {
            payment.fail();
            return false;
        }
        payment.succeed(providerRef.get(), now);
        debts.settle(session.vehicle().plate(), payment.collectedDebt());
        session.markPaid();
        return true;
    }
}
