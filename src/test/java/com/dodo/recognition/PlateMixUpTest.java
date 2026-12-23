package com.dodo.recognition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.lot.SpotState;
import com.dodo.payment.CorrectionService;
import com.dodo.payment.Debt;
import com.dodo.payment.DebtBook;
import com.dodo.payment.ExitCorrection;
import com.dodo.payment.ExitResult;
import com.dodo.payment.ExitService;
import com.dodo.payment.FakeGateway;
import com.dodo.payment.PaymentLedger;
import com.dodo.payment.PaymentOutcomeUnknownException;
import com.dodo.session.ParkingFixture;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionStatus;
import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.Vehicle;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Ana leaves, but the camera reads a plate that is closer to Boris's car. */
class PlateMixUpTest extends ParkingFixture {

    private final PaymentLedger ledger = new PaymentLedger();
    private final DebtBook debts = new DebtBook();
    private final FakeGateway gateway = new FakeGateway();
    private final ExitService exits = new ExitService(ledger, debts, gateway, barrier);
    private final ExitGate gate = new ExitGate(new PlateMatcher(), sessions, exits);
    private final CorrectionService corrections = new CorrectionService(sessions, ledger, debts, gateway);

    private final Vehicle ana = car("CB1234AB");
    private final Vehicle boris = car("CB1288AB");
    private final PlateNumber misread = new PlateNumber("CB1238AB");
    private final PlateNumber badMisread = new PlateNumber("CB1298AB");

    @Test
    void operatorIsNeededWhenBothCarsAreEquallyClose() {
        enter(ana, NOON);
        enter(boris, NOON);
        assertEquals(Optional.empty(), gate.leave(misread, hours(1)));
        assertEquals(0, barrier.exits);
    }

    @Test
    void wrongCarIsLetGoAndItsSpotIsNotGivenAway() {
        enter(ana, NOON);
        ParkingSession borisSession = enter(boris, NOON);
        assertEquals(Optional.of(ExitResult.LEFT), gate.leave(badMisread, hours(1)));
        assertEquals(SessionStatus.CLOSED, borisSession.status());
        assertEquals(SpotState.OCCUPIED, borisSession.spot().state());
    }

    @Test
    void overpaymentIsRefundedAndTheOtherDriverLeavesNormally() {
        ParkingSession borisSession = enter(boris, NOON);
        ParkingSession anaSession = enter(ana, hours(3));
        gate.leave(badMisread, hours(4));

        ExitCorrection correction = corrections.correct(borisSession, anaSession, hours(5));
        assertFalse(correction.isResolved());
        corrections.refund(correction, hours(5));

        assertTrue(correction.isResolved());
        assertEquals(List.of(Money.of("6")), List.copyOf(gateway.refunded.values()));
        assertEquals(Optional.of(hours(4)), anaSession.exitTime());
        assertEquals(SpotState.FREE, anaSession.spot().state());

        assertEquals(Optional.of(ExitResult.LEFT), gate.leave(boris.plate(), hours(6)));
        assertEquals(Money.of("12"), ledger.successfulCharge(borisSession).orElseThrow().amount());
        assertEquals(SpotState.FREE, borisSession.spot().state());
    }

    @Test
    void underpaymentIsCollectedAtTheNextVisit() {
        ParkingSession anaSession = enter(ana, NOON);
        ParkingSession borisSession = enter(boris, hours(3));
        gate.leave(badMisread, hours(4));

        assertTrue(corrections.correct(borisSession, anaSession, hours(5)).isResolved());
        assertEquals(Money.of("6"), debts.owedBy(ana.plate()));

        ParkingSession nextVisit = enter(ana, hours(24));
        gate.leave(ana.plate(), hours(25));
        assertEquals(Money.of("8"), ledger.successfulCharge(nextVisit).orElseThrow().amount());
        assertEquals(Money.ZERO, debts.owedBy(ana.plate()));
    }

    @Test
    void debtPaidByTheWrongDriverIsOwedAgain() {
        debts.add(new Debt(boris.plate(), Money.of("5"), null));
        ParkingSession borisSession = enter(boris, NOON);
        ParkingSession anaSession = enter(ana, NOON);
        gate.leave(badMisread, hours(1));

        ExitCorrection correction = corrections.correct(borisSession, anaSession, hours(2));
        assertEquals(Money.of("5"), correction.refund().orElseThrow().amount());
        assertEquals(Money.of("5"), debts.owedBy(boris.plate()));
    }

    @Test
    void refundCanBeRepeatedWhenTheBankDoesNotAnswer() {
        ParkingSession borisSession = enter(boris, NOON);
        ParkingSession anaSession = enter(ana, hours(3));
        gate.leave(badMisread, hours(4));
        ExitCorrection correction = corrections.correct(borisSession, anaSession, hours(5));

        gateway.losesAnswer = true;
        assertThrows(PaymentOutcomeUnknownException.class, () -> corrections.refund(correction, hours(5)));
        assertFalse(correction.isResolved());
        gateway.losesAnswer = false;
        corrections.refund(correction, hours(5));
        assertTrue(correction.isResolved());
        assertEquals(1, gateway.refunded.size());
    }

    @Test
    void cannotBlameACarThatEnteredLater() {
        ParkingSession borisSession = enter(boris, NOON);
        Instant exit = hours(1);
        gate.leave(badMisread, exit);
        ParkingSession later = enter(ana, hours(2));
        assertThrows(IllegalStateException.class, () -> corrections.correct(borisSession, later, hours(3)));
        assertEquals(SessionStatus.CLOSED, borisSession.status());
    }
}
