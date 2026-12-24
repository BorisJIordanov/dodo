package com.dodo.lot;

import com.dodo.common.ConflictException;
import com.dodo.common.PersistentEntity;
import com.dodo.vehicle.Vehicle;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;
import java.util.Optional;

/** One parking spot. It guards its own state changes. */
@Entity
public class ParkingSpot extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id")
    private Zone zone;
    private String code;
    @Enumerated(EnumType.STRING)
    private SpotType type;
    @Enumerated(EnumType.STRING)
    private SpotState state = SpotState.FREE;
    private Integer mapRow;
    private Integer mapColumn;

    protected ParkingSpot() {
    }

    ParkingSpot(Zone zone, String code, SpotType type) {
        this.zone = Objects.requireNonNull(zone, "zone");
        this.code = Objects.requireNonNull(code, "code");
        this.type = Objects.requireNonNull(type, "type");
    }

    /**
     * Takes the spot for a vehicle.
     *
     * @param hold the reservation in force for this spot right now, if there is one
     */
    public void occupy(Vehicle vehicle, Optional<? extends SpotHold> hold) {
        requireState(SpotState.FREE);
        if (hold.isPresent() && !hold.get().isHeldBy(vehicle)) {
            throw new ConflictException("Spot " + code + " is reserved for someone else");
        }
        state = SpotState.OCCUPIED;
    }

    /** Records a car that is already standing here, even if the spot is reserved for someone else. */
    public void occupyDespiteHold() {
        requireState(SpotState.FREE);
        state = SpotState.OCCUPIED;
    }

    public void release() {
        requireState(SpotState.OCCUPIED);
        state = SpotState.FREE;
    }

    public void takeOutOfService() {
        requireState(SpotState.FREE);
        state = SpotState.OUT_OF_SERVICE;
    }

    public void returnToService() {
        requireState(SpotState.OUT_OF_SERVICE);
        state = SpotState.FREE;
    }

    public boolean isFree() {
        return state == SpotState.FREE;
    }

    /** @param cell null to take the spot off the map */
    void placeAt(MapCell cell) {
        mapRow = cell == null ? null : cell.row();
        mapColumn = cell == null ? null : cell.column();
    }

    /** Empty while the spot is not on the map. */
    public Optional<MapCell> cell() {
        return mapRow == null ? Optional.empty() : Optional.of(new MapCell(mapRow, mapColumn));
    }

    /** Spots with an unknown distance come after all others. ParkingSpotRepository orders in the same way. */
    public int stepsFromEntrance() {
        return zone.lot().entrance()
                .flatMap(entrance -> cell().map(entrance::stepsTo))
                .orElse(ParkingSpotRepository.UNKNOWN_DISTANCE);
    }

    public Zone zone() {
        return zone;
    }

    public String code() {
        return code;
    }

    public SpotType type() {
        return type;
    }

    public SpotState state() {
        return state;
    }

    private void requireState(SpotState required) {
        if (state != required) {
            throw new ConflictException("Spot " + code + " is " + state + ", expected " + required);
        }
    }
}
