package com.dodo.tariff;

/** The pricing models an administrator can choose from. */
public enum TariffType {
    HOURLY,
    DAILY,
    FLAT_RATE;

    Tariff withRate(Money rate) {
        return switch (this) {
            case HOURLY -> new HourlyTariff(rate);
            case DAILY -> new DailyTariff(rate);
            case FLAT_RATE -> new FlatRateTariff(rate);
        };
    }
}
