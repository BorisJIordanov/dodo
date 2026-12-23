package com.dodo.tariff;

import com.dodo.lot.ParkingLot;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TariffPlanRepository extends JpaRepository<TariffPlan, UUID> {

    Optional<TariffPlan> findByLot(ParkingLot lot);
}
