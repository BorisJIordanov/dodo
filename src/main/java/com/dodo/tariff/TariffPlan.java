package com.dodo.tariff;

import java.time.Instant;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/** The prices of a lot over time. Each version applies from its start date and is never edited. */
public final class TariffPlan {

    private final String name;
    private final NavigableMap<Instant, Tariff> versions = new TreeMap<>();

    public TariffPlan(String name, Instant validFrom, Tariff first) {
        this.name = Objects.requireNonNull(name, "name");
        versions.put(validFrom, Objects.requireNonNull(first, "first"));
    }

    /** Announces a price change. It may start now or later, never in the past. */
    public void scheduleChange(Instant validFrom, Tariff tariff, Instant now) {
        Objects.requireNonNull(tariff, "tariff");
        if (validFrom.isBefore(now)) {
            throw new IllegalArgumentException("A price change cannot start in the past");
        }
        if (versions.putIfAbsent(validFrom, tariff) != null) {
            throw new IllegalStateException(name + " already has a version starting at " + validFrom);
        }
    }

    public Tariff tariffAt(Instant moment) {
        Map.Entry<Instant, Tariff> version = versions.floorEntry(moment);
        if (version == null) {
            throw new IllegalStateException(name + " has no price at " + moment);
        }
        return version.getValue();
    }

    public String name() {
        return name;
    }
}
