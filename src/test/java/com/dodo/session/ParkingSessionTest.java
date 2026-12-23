package com.dodo.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.ConflictException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotState;
import com.dodo.lot.SpotType;
import com.dodo.tariff.Money;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffType;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.Vehicle;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ParkingSessionTest {

    private static final Instant ENTRY = Instant.parse("2027-01-15T10:00:00Z");

    private final Vehicle vehicle = new Vehicle(new PlateNumber("CB1234AB"));
    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    private final ParkingSpot spot = lot.addZone("A").addSpot("1", SpotType.STANDARD);
    private final TariffPlan tariffs = new TariffPlan(lot, "Hourly", TariffType.HOURLY, ENTRY, Money.of("2"));
    private ParkingSession session;

    @BeforeEach
    void parkTheCar() {
        spot.occupy(vehicle, Optional.empty());
        session = new ParkingSession(vehicle, spot, tariffs.versionAt(ENTRY), false, ENTRY);
    }

    @Test
    void spotStaysTakenUntilTheCarHasPaidAndLeft() {
        assertEquals(Money.of("4"), session.requestExit(hoursLater(2)));
        assertEquals(SpotState.OCCUPIED, spot.state());
        session.markPaid();
        assertEquals(SpotState.OCCUPIED, spot.state());
        session.close(hoursLater(2), SpotRelease.IMMEDIATELY);
        assertEquals(SpotState.FREE, spot.state());
        assertEquals(Optional.of(hoursLater(2)), session.exitTime());
    }

    @Test
    void cannotSkipSteps() {
        assertThrows(ConflictException.class, session::markPaid);
        assertThrows(ConflictException.class, () -> session.close(ENTRY, SpotRelease.IMMEDIATELY));
        leave(SpotRelease.IMMEDIATELY);
        assertThrows(ConflictException.class, () -> session.requestExit(hoursLater(3)));
    }

    @Test
    void priceIsWorkedOutAgainWhenPaymentIsRetriedLater() {
        session.requestExit(hoursLater(1));
        assertEquals(Money.of("6"), session.requestExit(hoursLater(3)));
    }

    @Test
    void uncertainExitKeepsTheSpotUntilAnOperatorChecksIt() {
        leave(SpotRelease.AFTER_CHECK);
        assertFalse(session.isOpen());
        assertEquals(SpotState.OCCUPIED, spot.state());
        session.confirmSpotEmpty();
        assertEquals(SpotState.FREE, spot.state());
        assertThrows(ConflictException.class, session::confirmSpotEmpty);
    }

    @Test
    void reopenedSessionKeepsItsEntryTimeAndSpot() {
        for (SpotRelease release : SpotRelease.values()) {
            leave(release);
            session.reopen();
            assertTrue(session.isOpen());
            assertEquals(SpotState.OCCUPIED, spot.state());
            assertEquals(Money.of("10"), session.requestExit(hoursLater(5)));
        }
    }

    private void leave(SpotRelease release) {
        session.requestExit(hoursLater(1));
        session.markPaid();
        session.close(hoursLater(1), release);
    }

    private static Instant hoursLater(int hours) {
        return ENTRY.plus(Duration.ofHours(hours));
    }
}
