package com.dodo.subscription;

import com.dodo.lot.ParkingLot;
import com.dodo.vehicle.UserAccount;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    @Query("select s from Subscription s where s.user.id = :userId order by s.start desc")
    List<Subscription> findOf(UUID userId);

    @Query("""
            select count(s) > 0 from Subscription s
            where s.user = :user and s.lot = :lot and s.start <= :day and s.end > :day
            """)
    boolean covers(UserAccount user, ParkingLot lot, LocalDate day);
}
