package com.dodo.lot;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.PersistentEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** A parking lot with its zones. Zone names are unique within it. */
@Entity
public class ParkingLot extends PersistentEntity {

    private String name;
    private String clientId;
    private String address;
    private ZoneId timeZone;
    private Double latitude;
    private Double longitude;
    private Integer entranceRow;
    private Integer entranceColumn;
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

    /** @param entrance where a driver should be led to, or null when it is not known */
    public void locate(GeoPoint entrance) {
        latitude = entrance == null ? null : entrance.latitude();
        longitude = entrance == null ? null : entrance.longitude();
    }

    public Optional<GeoPoint> location() {
        return latitude == null ? Optional.empty() : Optional.of(new GeoPoint(latitude, longitude));
    }

    public Zone addZone(String zoneName) {
        if (zones.stream().anyMatch(zone -> zone.name().equals(zoneName))) {
            throw new ConflictException(name + " already has zone " + zoneName);
        }
        Zone zone = new Zone(this, zoneName);
        zones.add(zone);
        return zone;
    }

    /** Draws the map anew. Spots that are left out are not on it any more. */
    public void arrange(MapCell entrance, List<Placement> placements) {
        Map<UUID, MapCell> cells = new HashMap<>();
        Set<MapCell> used = new HashSet<>(Set.of(entrance));
        for (Placement placement : placements) {
            if (!used.add(placement.cell())) {
                throw new InvalidInputException("Two things are on the same place of the map");
            }
            if (cells.put(placement.spotId(), placement.cell()) != null) {
                throw new InvalidInputException("A spot is on the map twice");
            }
        }
        List<ParkingSpot> all = spots();
        if (!all.stream().map(ParkingSpot::id).collect(Collectors.toSet()).containsAll(cells.keySet())) {
            throw new InvalidInputException("A spot on the map is not from " + name);
        }
        all.forEach(spot -> spot.placeAt(cells.get(spot.id())));
        entranceRow = entrance.row();
        entranceColumn = entrance.column();
    }

    /** Empty until somebody arranges the map. */
    public Optional<MapCell> entrance() {
        return entranceRow == null ? Optional.empty() : Optional.of(new MapCell(entranceRow, entranceColumn));
    }

    public record Placement(UUID spotId, MapCell cell) {
    }

    public List<ParkingSpot> spots() {
        return zones.stream().flatMap(zone -> zone.spots().stream()).toList();
    }

    public LocalDate localDate(Instant instant) {
        return LocalDate.ofInstant(instant, timeZone);
    }

    public ZoneId timeZone() {
        return timeZone;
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
