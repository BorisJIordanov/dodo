package com.dodo.lot;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Comparator;
import java.util.stream.Stream;

class SpotLocksImpl implements SpotLocks {

    private final EntityManager entities;

    SpotLocksImpl(EntityManager entities) {
        this.entities = entities;
    }

    @Override
    public void lock(ParkingSpot... spots) {
        entities.flush();
        Stream.of(spots)
                .distinct()
                .sorted(Comparator.comparing(ParkingSpot::id))
                .forEach(spot -> entities.refresh(spot, LockModeType.PESSIMISTIC_WRITE));
    }
}
