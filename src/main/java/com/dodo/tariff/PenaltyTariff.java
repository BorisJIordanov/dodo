package com.dodo.tariff;

import com.dodo.common.InvalidInputException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;

/** The normal price multiplied, for a car that stays on someone else's permanent spot. */
public record PenaltyTariff(Tariff normal, BigDecimal multiplier) implements Tariff {

    public static final BigDecimal DEFAULT_MULTIPLIER = BigDecimal.TWO;

    public PenaltyTariff {
        Objects.requireNonNull(normal, "normal");
        if (multiplier.compareTo(BigDecimal.ONE) < 0) {
            throw new InvalidInputException("Penalty cannot be cheaper than the normal price");
        }
    }

    public PenaltyTariff(Tariff normal) {
        this(normal, DEFAULT_MULTIPLIER);
    }

    @Override
    public Money calculate(Duration parked) {
        return normal.calculate(parked).times(multiplier);
    }
}
