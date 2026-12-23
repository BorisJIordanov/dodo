package com.dodo.lot;

import com.dodo.common.PersistentEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** A parking lot with its zones. Zone names are unique within it. */
@Entity
public class ParkingLot extends PersistentEntity {

    private String name;
    private String clientId;
    private String address;
    private ZoneId timeZone;
    @OneToMany(mappedBy = "lot", cascade = CascadeType.ALL)
    @OrderBy("name")
    private List<Zone> zones = new ArrayList<>();

    protected ParkingLot() {
    }

    public ParkingLot(String name, ZoneId timeZone) {
        this.name = Objects.requireNonNull(name, "name");
        this.timeZone = Objects.requireNonNull(timeZone, "timeZone");
    }

    /** Optional details of the operator's site. */
    public void describe(String newClientId, String newAddress) {
        clientId = newClientId;
        address = newAddress;
    }

    public Zone addZone(String zoneName) {
        if (zones.stream().anyMatch(zone -> zone.name().equals(zoneName))) {
            throw new IllegalArgumentException(name + " already has zone " + zoneName);
        }
        Zone zone = new Zone(this, zoneName);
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

    public Optional<String> clientId() {
        return Optional.ofNullable(clientId);
    }

    public Optional<String> address() {
        return Optional.ofNullable(address);
    }

    public List<Zone> zones() {
        return List.copyOf(zones);
    }
}
