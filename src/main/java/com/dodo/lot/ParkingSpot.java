package com.dodo.lot;

import com.dodo.vehicle.Vehicle;
import java.util.Objects;
import java.util.Optional;

/** One parking spot. It guards its own state changes. */
public final class ParkingSpot {

    private final String code;
    private final SpotType type;
    private SpotState state = SpotState.FREE;

    public ParkingSpot(String code, SpotType type) {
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
            throw new IllegalStateException("Spot " + code + " is reserved for someone else");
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
            throw new IllegalStateException("Spot " + code + " is " + state + ", expected " + required);
        }
    }
}
