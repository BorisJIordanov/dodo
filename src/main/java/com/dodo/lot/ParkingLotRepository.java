package com.dodo.lot;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ParkingLotRepository extends JpaRepository<ParkingLot, UUID> {

    /** Makes other transactions that lock the same lot wait until this one ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from ParkingLot l where l.id = :id")
    Optional<ParkingLot> lock(UUID id);
}
