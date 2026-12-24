package com.dodo.lot;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

public interface ParkingSpotRepository extends JpaRepository<ParkingSpot, UUID>, SpotLocks {

    String SKIP_LOCKED = "-2";
    /** More than any two cells of a map can be apart. The query below repeats it. */
    int UNKNOWN_DISTANCE = 1000;

    /**
     * Free spots, starting with those in the preferred zone and then nearest to the entrance. Without
     * a map they follow their zones and codes. The result is locked, and spots that another car is
     * being given at this moment are skipped (FOR UPDATE SKIP LOCKED).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SKIP_LOCKED))
    @Query("""
            select s from ParkingSpot s
            where s.zone.lot.id = :lotId and s.type = :type and s.state = SpotState.FREE
              and s.id not in :excluded
            order by case when s.zone.id = :preferredZoneId then 0 else 1 end,
              coalesce(abs(s.mapRow - s.zone.lot.entranceRow) + abs(s.mapColumn - s.zone.lot.entranceColumn), 1000),
              s.zone.name, s.code
            """)
    List<ParkingSpot> lockFree(UUID lotId, SpotType type, Collection<UUID> excluded, UUID preferredZoneId, Limit limit);
}
