package com.dodo.lot;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A parking lot with its zones. Zone names are unique within it. */
public final class ParkingLot {

    private final String name;
    private final ZoneId timeZone;
    private final List<Zone> zones = new ArrayList<>();

    public ParkingLot(String name, ZoneId timeZone) {
        this.name = Objects.requireNonNull(name, "name");
        this.timeZone = Objects.requireNonNull(timeZone, "timeZone");
    }

    public Zone addZone(String zoneName) {
        if (zones.stream().anyMatch(zone -> zone.name().equals(zoneName))) {
            throw new IllegalArgumentException(name + " already has zone " + zoneName);
        }
        Zone zone = new Zone(zoneName);
        zones.add(zone);
        return zone;
    }

    /** All spots, starting with those in the same zone as the given spot. */
    public List<ParkingSpot> spotsNearestTo(ParkingSpot spot) {
        List<ParkingSpot> sameZone = new ArrayList<>();
        List<ParkingSpot> otherZones = new ArrayList<>();
        for (Zone zone : zones) {
            (zone.spots().contains(spot) ? sameZone : otherZones).addAll(zone.spots());
        }
        sameZone.addAll(otherZones);
        return sameZone;
    }

    public List<ParkingSpot> spots() {
        return zones.stream().flatMap(zone -> zone.spots().stream()).toList();
    }

    public LocalDate localDate(Instant instant) {
        return LocalDate.ofInstant(instant, timeZone);
    }

    public String name() {
        return name;
    }

    public List<Zone> zones() {
        return List.copyOf(zones);
    }
}
