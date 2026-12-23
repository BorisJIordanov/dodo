package com.dodo.session;

import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SessionRepository extends JpaRepository<ParkingSession, UUID> {

    /** Makes other transactions that lock the same session wait until this one ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ParkingSession s where s.id = :id")
    Optional<ParkingSession> findAndLock(UUID id);

    default ParkingSession lock(UUID id) {
        return findAndLock(id).orElseThrow(() -> new NotFoundException("Session", id));
    }

    @Query("""
            select s from ParkingSession s join fetch s.vehicle
            where s.spot.zone.lot = :lot and s.status <> SessionStatus.CLOSED
            """)
    List<ParkingSession> findOpen(ParkingLot lot);

    /** Exits after which an operator still has to look whether the spot is empty. */
    @Query("select s from ParkingSession s where s.spot.zone.lot = :lot and s.spotCheckPending order by s.exitTime")
    List<ParkingSession> findSpotChecks(ParkingLot lot);

    @Query("select s from ParkingSession s where s.vehicle.plate = :plate order by s.entryTime desc")
    List<ParkingSession> findLatest(PlateNumber plate, Limit limit);

    @Query("select s from ParkingSession s where s.vehicle.owner.id = :userId order by s.entryTime desc")
    List<ParkingSession> findLatestOf(UUID userId, Limit limit);

    @Query("""
            select count(s) > 0 from ParkingSession s
            where s.vehicle.plate = :plate and s.status <> SessionStatus.CLOSED
            """)
    boolean isInside(PlateNumber plate);

    @Query("""
            select count(s) > 0 from ParkingSession s
            where s.vehicle.owner = :owner and s.spot.zone.lot = :lot
              and s.status <> SessionStatus.CLOSED and s.pricing = SessionPricing.COVERED
            """)
    boolean hasCoveredCarInside(UserAccount owner, ParkingLot lot);
}
