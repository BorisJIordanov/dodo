package com.dodo.lot;

import com.dodo.common.ConflictException;
import com.dodo.common.PersistentEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A part of a parking lot. Spot codes are unique within it. */
@Entity
public class Zone extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;
    private String name;
    @OneToMany(mappedBy = "zone", cascade = CascadeType.ALL)
    @OrderBy("code")
    private List<ParkingSpot> spots = new ArrayList<>();

    protected Zone() {
    }

    Zone(ParkingLot lot, String name) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.name = Objects.requireNonNull(name, "name");
    }

    public ParkingSpot addSpot(String code, SpotType type) {
        if (spots.stream().anyMatch(spot -> spot.code().equals(code))) {
            throw new ConflictException("Zone " + name + " already has spot " + code);
        }
        ParkingSpot spot = new ParkingSpot(this, code, type);
        spots.add(spot);
        return spot;
    }

    public ParkingLot lot() {
        return lot;
    }

    public String name() {
        return name;
    }

    public List<ParkingSpot> spots() {
        return List.copyOf(spots);
    }
}
