package com.dodo.tariff;

import java.time.Duration;

/** Charges every started hour. */
public record HourlyTariff(Money ratePerHour) implements Tariff {

    public HourlyTariff {
        Tariff.requireNotNegative(ratePerHour);
    }

    @Override
    public Money calculate(Duration parked) {
        return ratePerHour.times(Tariff.startedUnits(parked, Duration.ofHours(1)));
    }
}
