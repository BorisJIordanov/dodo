package com.dodo.payment;

import com.dodo.vehicle.PlateNumber;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DebtRepository extends JpaRepository<Debt, UUID> {

    List<Debt> findByPlateAndCollectedByIsNull(PlateNumber plate);

    List<Debt> findByCollectedBy(Payment payment);
}
