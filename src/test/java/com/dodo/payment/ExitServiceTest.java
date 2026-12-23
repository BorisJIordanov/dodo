package com.dodo.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.lot.SpotState;
import com.dodo.reservation.PermanentBilling;
import com.dodo.session.ParkingFixture;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionStatus;
import com.dodo.session.SpotRelease;
import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ExitServiceTest extends ParkingFixture {

    @Autowired
    private PaymentRepository payments;
    @Autowired
    private DebtBook debts;
    @Autowired
    private ExitService exit;
    private final PlateNumber vehicle = car("CB1111AA");

    @Test
    void payingLetsTheCarOutAndFreesTheSpot() {
        ParkingSession session = enter(vehicle, NOON);
        assertEquals(ExitResult.LEFT, leave(session, hours(2)));
        assertEquals(List.of(Money.of("4")), List.copyOf(gateway.charged.values()));
        assertEquals(SessionStatus.CLOSED, saved(session).status());
        assertEquals(SpotState.FREE, stateOf(spot1));
        assertEquals(1, barrier.exits());
    }

    @Test
    void declinedCardChangesNothingAndCanBeRetried() {
        ParkingSession session = enter(vehicle, NOON);
        gateway.declines = true;
        assertEquals(ExitResult.PAYMENT_DECLINED, leave(session, hours(1)));
        assertEquals(SessionStatus.AWAITING_PAYMENT, saved(session).status());
        assertEquals(SpotState.OCCUPIED, stateOf(spot1));
        assertEquals(0, barrier.exits());

        gateway.declines = false;
        assertEquals(ExitResult.LEFT, leave(session, hours(1)));
        assertEquals(List.of(PaymentStatus.FAILED, PaymentStatus.SUCCEEDED),
                payments.findAllByOrderByCreatedAt().stream().map(Payment::status).toList());
    }

    @Test
    void lostAnswerIsRetriedWithoutChargingTwice() {
        ParkingSession session = enter(vehicle, NOON);
        gateway.losesAnswer = true;
        assertThrows(PaymentOutcomeUnknownException.class, () -> leave(session, hours(1)));
        assertEquals(SessionStatus.AWAITING_PAYMENT, saved(session).status());
        assertEquals(0, barrier.exits());

        gateway.losesAnswer = false;
        assertEquals(ExitResult.LEFT, leave(session, hours(3)));
        assertEquals(1, gateway.charged.size());
        assertEquals(1, payments.findAllByOrderByCreatedAt().size());
    }

    @Test
    void coveredCarLeavesWithoutAPayment() {
        UserAccount boss = user("boss");
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        ParkingSession session = enter(carOf(boss, "CB2222BB"), NOON);
        assertEquals(ExitResult.LEFT, leave(session, hours(5)));
        assertTrue(payments.findAllByOrderByCreatedAt().isEmpty());
    }

    @Test
    void oldDebtIsCollectedAtTheNextExit() {
        debts.add(new Debt(vehicle, Money.of("3"), null));
        leave(enter(vehicle, NOON), hours(1));
        assertEquals(List.of(Money.of("5")), List.copyOf(gateway.charged.values()));
        assertEquals(Money.ZERO, debts.owedBy(vehicle));
    }

    @Test
    void declinedCardKeepsTheDebt() {
        debts.add(new Debt(vehicle, Money.of("3"), null));
        gateway.declines = true;
        leave(enter(vehicle, NOON), hours(1));
        assertEquals(Money.of("3"), debts.owedBy(vehicle));
    }

    @Test
    void twoExitAttemptsAtOnceChargeOnce() throws Exception {
        ParkingSession session = enter(vehicle, NOON);
        try (ExecutorService attempts = Executors.newFixedThreadPool(2)) {
            attempts.submit(() -> leave(session, hours(1)));
            attempts.submit(() -> leave(session, hours(1)));
        }
        assertEquals(1, gateway.charged.size());
        assertEquals(1, payments.count());
        assertEquals(SessionStatus.CLOSED, saved(session).status());
        assertEquals(SpotState.FREE, stateOf(spot1));
    }

    private ExitResult leave(ParkingSession session, Instant now) {
        return exit.exit(session.id(), SpotRelease.IMMEDIATELY, now);
    }
}
