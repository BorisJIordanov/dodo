package com.dodo.tariff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.common.InvalidInputException;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TariffTest {

    @ParameterizedTest
    @CsvSource({"PT0S, 2.00", "PT1M, 2.00", "PT1H, 2.00", "PT1H0.001S, 4.00", "PT2H30M, 6.00"})
    void hourlyTariffChargesStartedHours(Duration parked, String expected) {
        assertEquals(Money.of(expected), new HourlyTariff(Money.of("2")).calculate(parked));
    }

    @ParameterizedTest
    @CsvSource({"PT1H, 15.00", "PT24H, 15.00", "PT25H, 30.00"})
    void dailyTariffChargesStartedDays(Duration parked, String expected) {
        assertEquals(Money.of(expected), new DailyTariff(Money.of("15")).calculate(parked));
    }

    @Test
    void flatRateDoesNotDependOnTheStay() {
        assertEquals(Money.of("5"), new FlatRateTariff(Money.of("5")).calculate(Duration.ofDays(3)));
    }

    @Test
    void penaltyMultipliesTheNormalPrice() {
        Tariff hourly = new HourlyTariff(Money.of("2"));
        assertEquals(Money.of("8"), new PenaltyTariff(hourly).calculate(Duration.ofHours(2)));
        assertEquals(Money.of("6"), new PenaltyTariff(hourly, new BigDecimal("1.5")).calculate(Duration.ofHours(2)));
        assertThrows(InvalidInputException.class, () -> new PenaltyTariff(hourly, new BigDecimal("0.5")));
    }

    @Test
    void rejectsNegativeRatesAndStays() {
        assertThrows(InvalidInputException.class, () -> new HourlyTariff(Money.of("-1")));
        assertThrows(InvalidInputException.class,
                () -> new HourlyTariff(Money.of("1")).calculate(Duration.ofMinutes(-1)));
    }
}
