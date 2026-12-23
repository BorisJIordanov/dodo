package com.dodo.tariff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TariffPlanTest {

    private static final Instant JANUARY = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant FEBRUARY = Instant.parse("2027-02-01T00:00:00Z");

    private final Tariff oldPrice = new HourlyTariff(Money.of("2"));
    private final Tariff newPrice = new HourlyTariff(Money.of("3"));
    private final TariffPlan plan = new TariffPlan("Hourly", JANUARY, oldPrice);

    @Test
    void newPriceAppliesFromItsStartDate() {
        plan.scheduleChange(FEBRUARY, newPrice, JANUARY);
        assertEquals(oldPrice, plan.tariffAt(FEBRUARY.minus(Duration.ofSeconds(1))));
        assertEquals(newPrice, plan.tariffAt(FEBRUARY));
    }

    @Test
    void cannotChangePastOrExistingPrices() {
        assertThrows(IllegalArgumentException.class, () -> plan.scheduleChange(JANUARY, newPrice, FEBRUARY));
        plan.scheduleChange(FEBRUARY, newPrice, JANUARY);
        assertThrows(IllegalStateException.class, () -> plan.scheduleChange(FEBRUARY, oldPrice, JANUARY));
    }

    @Test
    void hasNoPriceBeforeTheFirstVersion() {
        assertThrows(IllegalStateException.class, () -> plan.tariffAt(JANUARY.minus(Duration.ofSeconds(1))));
    }
}
