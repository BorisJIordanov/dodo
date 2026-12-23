package com.dodo.subscription;

import com.dodo.tariff.Money;
import com.dodo.tariff.Tariff;
import java.time.Duration;

/** A stay that is already covered, so nothing is due at the exit. */
public record SubscriptionTariff() implements Tariff {

    @Override
    public Money calculate(Duration parked) {
        return Money.ZERO;
    }
}
