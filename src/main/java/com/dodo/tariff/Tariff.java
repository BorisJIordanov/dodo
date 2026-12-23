package com.dodo.tariff;

import com.dodo.common.InvalidInputException;
import java.time.Duration;

/** Works out the price of a stay. New pricing models are new implementations. */
public interface Tariff {

    Money calculate(Duration parked);

    /** Number of units the stay covers, counting a started unit as a whole one. At least one. */
    static long startedUnits(Duration parked, Duration unit) {
        if (parked.isNegative()) {
            throw new InvalidInputException("Stay cannot be negative");
        }
        long whole = parked.dividedBy(unit);
        boolean exact = unit.multipliedBy(whole).equals(parked);
        return Math.max(1, exact ? whole : whole + 1);
    }

    static Money requireNotNegative(Money rate) {
        if (rate.isNegative()) {
            throw new InvalidInputException("Rate cannot be negative");
        }
        return rate;
    }
}
