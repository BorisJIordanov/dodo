package com.dodo.vehicle;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    Optional<Vehicle> findByPlate(PlateNumber plate);

    List<Vehicle> findByOwnerIdOrderByPlate(UUID ownerId);
}
