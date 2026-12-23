package com.dodo.reservation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    @Query("""
            select r from Reservation r
            where r.spot.zone.lot.id = :lotId and r.status = ReservationStatus.ACTIVE
            order by r.start
            """)
    List<Reservation> findActive(UUID lotId);

    @Query("select r from Reservation r where r.holder.id = :userId order by r.start desc")
    List<Reservation> findOf(UUID userId);

    @Query("""
            select r from Reservation r join fetch r.spot
            where r.spot.zone.lot.id = :lotId and r.status = ReservationStatus.ACTIVE and r.start <= :moment
            order by r.start
            """)
    List<Reservation> findActiveStartingBy(UUID lotId, Instant moment);

    /** Spots that a reservation claims for some part of the period. */
    @Query("""
            select r.spot.id from Reservation r
            where r.spot.zone.lot.id = :lotId
              and r.status in (ReservationStatus.ACTIVE, ReservationStatus.USED)
              and r.start < :end and (r.end is null or r.end > :start)
            """)
    List<UUID> findSpotIdsClaimed(UUID lotId, Instant start, Instant end);

    /** Spots that another reservation claims for some part of the period. */
    @Query("""
            select r.spot.id from Reservation r
            where r.spot.zone.lot.id = :lotId and r.id <> :exceptReservationId
              and r.status in (ReservationStatus.ACTIVE, ReservationStatus.USED)
              and r.start < :end and (r.end is null or r.end > :start)
            """)
    List<UUID> findSpotIdsClaimedByOthers(UUID lotId, UUID exceptReservationId, Instant start, Instant end);
}
