package com.dodo.tariff;

import java.time.Duration;

/** Charges every started period of 24 hours. */
public record DailyTariff(Money ratePerDay) implements Tariff {

    public DailyTariff {
        Tariff.requireNotNegative(ratePerDay);
    }

    @Override
    public Money calculate(Duration parked) {
        return ratePerDay.times(Tariff.startedUnits(parked, Duration.ofDays(1)));
    }
}
