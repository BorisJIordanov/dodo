package com.dodo.vehicle;

import com.dodo.common.ConflictException;
import com.dodo.common.PersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;
import java.util.Optional;

/** A vehicle with a unique plate. The owner is unknown until a user registers it. */
@Entity
public class Vehicle extends PersistentEntity {

    @Column(name = "plate_number")
    private PlateNumber plate;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id")
    private UserAccount owner;

    protected Vehicle() {
    }

    public Vehicle(PlateNumber plate) {
        this.plate = Objects.requireNonNull(plate, "plate");
    }

    public void registerOwner(UserAccount newOwner) {
        Objects.requireNonNull(newOwner, "newOwner");
        if (owner != null && !owner.equals(newOwner)) {
            throw new ConflictException("Vehicle " + plate + " already has an owner");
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
}
