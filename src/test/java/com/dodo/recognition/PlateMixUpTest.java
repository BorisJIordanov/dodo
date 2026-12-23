package com.dodo.recognition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.ConflictException;
import com.dodo.lot.SpotState;
import com.dodo.payment.CorrectionService;
import com.dodo.payment.Debt;
import com.dodo.payment.DebtBook;
import com.dodo.payment.ExitCorrection;
import com.dodo.payment.ExitCorrectionRepository;
import com.dodo.payment.ExitResult;
import com.dodo.payment.PaymentOutcomeUnknownException;
import com.dodo.payment.PaymentRepository;
import com.dodo.payment.PaymentStatus;
import com.dodo.session.ParkingFixture;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionStatus;
import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ana leaves, but the camera reads a plate that is closer to Boris's car. */
class PlateMixUpTest extends ParkingFixture {

    @Autowired
    private PaymentRepository payments;
    @Autowired
    private DebtBook debts;
    @Autowired
    private ExitGate exitGate;
    @Autowired
    private CorrectionService corrections;
    @Autowired
    private ExitCorrectionRepository savedCorrections;
    @Autowired
    private RecognitionEventRepository events;

    private final PlateNumber ana = car("CB1234AB");
    private final PlateNumber boris = car("CB1288AB");
    private final PlateNumber misread = new PlateNumber("CB1238AB");
    private final PlateNumber badMisread = new PlateNumber("CB1298AB");

    @Test
    void operatorIsNeededWhenBothCarsAreEquallyClose() {
        enter(ana, NOON);
        enter(boris, NOON);
        assertEquals(Optional.empty(), leave(misread, hours(1)));
        assertEquals(0, barrier.exits());
        assertEquals(MatchType.NONE, events.findAll().getFirst().matchType());
    }

    @Test
    void wrongCarIsLetGoAndItsSpotIsNotGivenAway() {
        enter(ana, NOON);
        ParkingSession borisSession = enter(boris, NOON);
        assertEquals(Optional.of(ExitResult.LEFT), leave(badMisread, hours(1)));
        assertEquals(SessionStatus.CLOSED, saved(borisSession).status());
        assertEquals(SpotState.OCCUPIED, stateOf(borisSession.spot()));
    }

    @Test
    void overpaymentIsRefundedAndTheOtherDriverLeavesNormally() {
        ParkingSession borisSession = enter(boris, NOON);
        ParkingSession anaSession = enter(ana, hours(3));
        leave(badMisread, hours(4));

        ExitCorrection correction = corrections.correct(borisSession.id(), anaSession.id(), hours(5));
        assertFalse(isResolved(correction));
        corrections.refund(correction.id(), hours(5));

        assertTrue(isResolved(correction));
        assertEquals(List.of(Money.of("6")), List.copyOf(gateway.refunded.values()));
        assertEquals(Optional.of(hours(4)), saved(anaSession).exitTime());
        assertEquals(SpotState.FREE, stateOf(anaSession.spot()));

        assertEquals(Optional.of(ExitResult.LEFT), leave(boris, hours(6)));
        assertEquals(Money.of("12"), charged(borisSession));
        assertEquals(SpotState.FREE, stateOf(borisSession.spot()));
    }

    @Test
    void underpaymentIsCollectedAtTheNextVisit() {
        ParkingSession anaSession = enter(ana, NOON);
        ParkingSession borisSession = enter(boris, hours(3));
        leave(badMisread, hours(4));

        assertTrue(corrections.correct(borisSession.id(), anaSession.id(), hours(5)).isResolved());
        assertEquals(Money.of("6"), debts.owedBy(ana));

        ParkingSession nextVisit = enter(ana, hours(24));
        leave(ana, hours(25));
        assertEquals(Money.of("8"), charged(nextVisit));
        assertEquals(Money.ZERO, debts.owedBy(ana));
    }

    @Test
    void debtPaidByTheWrongDriverIsOwedAgain() {
        debts.add(new Debt(boris, Money.of("5"), null));
        ParkingSession borisSession = enter(boris, NOON);
        ParkingSession anaSession = enter(ana, NOON);
        leave(badMisread, hours(1));

        ExitCorrection correction = corrections.correct(borisSession.id(), anaSession.id(), hours(2));
        assertEquals(Money.of("5"), correction.refund().orElseThrow().amount());
        assertEquals(Money.of("5"), debts.owedBy(boris));
    }

    @Test
    void refundCanBeRepeatedWhenTheBankDoesNotAnswer() {
        ParkingSession borisSession = enter(boris, NOON);
        ParkingSession anaSession = enter(ana, hours(3));
        leave(badMisread, hours(4));
        ExitCorrection correction = corrections.correct(borisSession.id(), anaSession.id(), hours(5));

        gateway.losesAnswer = true;
        assertThrows(PaymentOutcomeUnknownException.class, () -> corrections.refund(correction.id(), hours(5)));
        assertFalse(isResolved(correction));
        gateway.losesAnswer = false;
        corrections.refund(correction.id(), hours(5));
        assertTrue(isResolved(correction));
        assertEquals(1, gateway.refunded.size());
    }

    @Test
    void cannotBlameACarThatEnteredLater() {
        ParkingSession borisSession = enter(boris, NOON);
        Instant exit = hours(1);
        leave(badMisread, exit);
        ParkingSession later = enter(ana, hours(2));
        assertThrows(ConflictException.class, () -> corrections.correct(borisSession.id(), later.id(), hours(3)));
        assertEquals(SessionStatus.CLOSED, saved(borisSession).status());
    }

    private Optional<ExitResult> leave(PlateNumber read, Instant now) {
        return exitGate.leave(lot.id(), read, null, now);
    }

    private Money charged(ParkingSession session) {
        return payments.findCharge(session, PaymentStatus.SUCCEEDED).orElseThrow().amount();
    }

    private boolean isResolved(ExitCorrection correction) {
        return savedCorrections.findById(correction.id()).orElseThrow().isResolved();
    }
}
