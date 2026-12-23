package com.dodo.tariff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.lot.ParkingLot;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class TariffPlanTest {

    private static final Instant JANUARY = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant FEBRUARY = Instant.parse("2027-02-01T00:00:00Z");

    private final Money oldPrice = Money.of("2");
    private final Money newPrice = Money.of("3");
    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    private final TariffPlan plan = new TariffPlan(lot, "Hourly", TariffType.HOURLY, JANUARY, oldPrice);

    @Test
    void newPriceAppliesFromItsStartDate() {
        plan.scheduleChange(FEBRUARY, newPrice, JANUARY);
        assertEquals(oldPrice, plan.versionAt(FEBRUARY.minus(Duration.ofSeconds(1))).rate());
        assertEquals(newPrice, plan.versionAt(FEBRUARY).rate());
        assertEquals(new HourlyTariff(newPrice), plan.versionAt(FEBRUARY).tariff());
    }

    @Test
    void cannotChangePastOrExistingPrices() {
        assertThrows(InvalidInputException.class, () -> plan.scheduleChange(JANUARY, newPrice, FEBRUARY));
        plan.scheduleChange(FEBRUARY, newPrice, JANUARY);
        assertThrows(ConflictException.class, () -> plan.scheduleChange(FEBRUARY, oldPrice, JANUARY));
    }

    @Test
    void hasNoPriceBeforeTheFirstVersion() {
        assertThrows(ConflictException.class, () -> plan.versionAt(JANUARY.minus(Duration.ofSeconds(1))));
    }
}
