package com.dodo.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.PostgresTest;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.recognition.MatchType;
import com.dodo.recognition.PlateMatch;
import com.dodo.recognition.RecognitionEvent;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.session.ParkingSession;
import com.dodo.subscription.Subscription;
import com.dodo.tariff.HourlyTariff;
import com.dodo.tariff.Money;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffType;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import com.dodo.vehicle.Vehicle;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/** Saves each class and reads it back from the database as a fresh object. */
@Transactional
class OrmMappingTest extends PostgresTest {

    private static final Instant NOON = Instant.parse("2027-01-15T12:00:00Z");

    @Autowired
    private EntityManager entities;

    private final UserAccount ana = new UserAccount("Ana", "ana@example.com", UserRole.DRIVER);
    private final Vehicle car = new Vehicle(new PlateNumber("CB1111AA"));
    private final Vehicle otherCar = new Vehicle(new PlateNumber("CB2222BB"));
    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    private final ParkingSpot spot1 = lot.addZone("A").addSpot("1", SpotType.STANDARD);
    private final ParkingSpot spot2 = lot.addZone("B").addSpot("1", SpotType.EV);
    private final TariffPlan tariffs = new TariffPlan(lot, "Hourly", TariffType.HOURLY, Instant.EPOCH, Money.of("2"));

    @BeforeEach
    void saveTheBasics() {
        car.registerOwner(ana);
        List.of(ana, car, otherCar, lot, tariffs).forEach(entities::persist);
    }

    @Test
    void lotsVehiclesAndTariffs() {
        tariffs.scheduleChange(NOON, Money.of("3.50"), NOON);
        startFresh();

        ParkingLot savedLot = entities.find(ParkingLot.class, lot.id());
        assertEquals(List.of(spot1, spot2), savedLot.spots());
        assertEquals(LocalDate.of(2027, 1, 15), savedLot.localDate(NOON));

        Vehicle savedCar = entities.find(Vehicle.class, car.id());
        assertEquals(new PlateNumber("CB1111AA"), savedCar.plate());
        assertEquals("ana@example.com", savedCar.owner().orElseThrow().email());
        assertTrue(savedCar.isOwnedBy(ana));

        TariffPlan savedTariffs = entities.find(TariffPlan.class, tariffs.id());
        assertEquals(new HourlyTariff(Money.of("3.50")), savedTariffs.versionAt(NOON).tariff());
    }

    @Test
    void reservationsKeepTheirClass() {
        Reservation booking = new TemporaryReservation(ana, spot1, NOON, NOON.plus(Duration.ofHours(2)));
        Reservation permanent = new PermanentReservation(ana, spot2, NOON, null, PermanentBilling.FREE);
        entities.persist(booking);
        entities.persist(permanent);
        startFresh();

        Reservation savedBooking = entities.find(Reservation.class, booking.id());
        assertInstanceOf(TemporaryReservation.class, savedBooking);
        assertEquals(booking.end(), savedBooking.end());
        Reservation savedPermanent = entities.find(Reservation.class, permanent.id());
        assertEquals(PermanentBilling.FREE,
                assertInstanceOf(PermanentReservation.class, savedPermanent).billing());
        assertEquals(Optional.empty(), savedPermanent.end());
    }

    @Test
    void subscriptionsSessionsAndPayments() {
        Subscription subscription = Subscription.monthly(ana, lot, LocalDate.of(2027, 1, 1), 1);
        ParkingSession session = new ParkingSession(car, spot1, tariffs.versionAt(NOON), false, NOON);
        ParkingSession otherSession = new ParkingSession(otherCar, spot2, tariffs.versionAt(NOON), true, NOON);
        session.requestExit(NOON.plus(Duration.ofHours(2)));
        Payment charge = Payment.charge(session, Money.of("4"), NOON);
        charge.succeed("bank-1", NOON);
        Payment refund = Payment.refundOf(charge, Money.of("1"), NOON);
        ExitCorrection correction = new ExitCorrection(session, otherSession, refund, NOON);
        Debt debt = new Debt(car.plate(), Money.of("5"), correction);
        debt.collectWith(charge);
        PlateMatch match = new PlateMatch(MatchType.CLOSEST, Optional.of(session));
        RecognitionEvent event = new RecognitionEvent(lot, new PlateNumber("CB1112AA"), 87, match, NOON);
        List.of(subscription, session, otherSession, charge, refund, correction, debt, event)
                .forEach(entities::persist);
        startFresh();

        assertTrue(entities.find(Subscription.class, subscription.id()).covers(LocalDate.of(2027, 1, 31)));
        ParkingSession savedSession = entities.find(ParkingSession.class, session.id());
        assertEquals(Optional.of(Money.of("4")), savedSession.amountDue());
        assertEquals(new HourlyTariff(Money.of("2")), savedSession.tariff());
        assertTrue(entities.find(ParkingSession.class, otherSession.id()).isCovered());
        Payment savedRefund = entities.find(Payment.class, refund.id());
        assertEquals(Optional.of("bank-1"), savedRefund.refunded().flatMap(Payment::providerRef));
        assertEquals(Optional.of(savedRefund), entities.find(ExitCorrection.class, correction.id()).refund());
        assertEquals(Optional.of(charge), entities.find(Debt.class, debt.id()).collectedBy());
        assertEquals(Optional.of(car.plate()), entities.find(RecognitionEvent.class, event.id()).plateMatched());
    }

    private void startFresh() {
        entities.flush();
        entities.clear();
    }
}
