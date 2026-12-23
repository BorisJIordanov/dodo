package com.dodo.lot;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A part of a parking lot. Spot codes are unique within it. */
public final class Zone {

    private final String name;
    private final List<ParkingSpot> spots = new ArrayList<>();

    public Zone(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public ParkingSpot addSpot(String code, SpotType type) {
        if (spots.stream().anyMatch(spot -> spot.code().equals(code))) {
            throw new IllegalArgumentException("Zone " + name + " already has spot " + code);
        }
        ParkingSpot spot = new ParkingSpot(code, type);
        spots.add(spot);
        return spot;
    }

    public String name() {
        return name;
    }

    public List<ParkingSpot> spots() {
        return List.copyOf(spots);
    }
}
