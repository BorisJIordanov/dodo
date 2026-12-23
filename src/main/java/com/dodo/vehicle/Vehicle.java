package com.dodo.vehicle;

import java.util.Objects;
import java.util.Optional;

/** A vehicle, identified by its plate. The owner is unknown until a user registers it. */
public final class Vehicle {

    private final PlateNumber plate;
    private UserAccount owner;

    public Vehicle(PlateNumber plate) {
        this.plate = Objects.requireNonNull(plate, "plate");
    }

    public void registerOwner(UserAccount newOwner) {
        Objects.requireNonNull(newOwner, "newOwner");
        if (owner != null && !owner.equals(newOwner)) {
            throw new IllegalStateException("Vehicle " + plate + " already has an owner");
        }
        owner = newOwner;
    }

    public PlateNumber plate() {
        return plate;
    }

    public Optional<UserAccount> owner() {
        return Optional.ofNullable(owner);
    }

    public boolean isOwnedBy(UserAccount user) {
        return user.equals(owner);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Vehicle vehicle && plate.equals(vehicle.plate);
    }

    @Override
    public int hashCode() {
        return plate.hashCode();
    }
}
