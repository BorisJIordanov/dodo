package com.dodo.tariff;

import java.time.Duration;

/** Charges the same amount for any stay. */
public record FlatRateTariff(Money price) implements Tariff {

    public FlatRateTariff {
        Tariff.requireNotNegative(price);
    }

    @Override
    public Money calculate(Duration parked) {
        return price;
    }
}
