package com.dodo.camera;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CameraRepository extends JpaRepository<Camera, UUID> {

    @Query("select c from Camera c where c.lot.id = :lotId order by c.name")
    List<Camera> findOf(UUID lotId);

    @Query("select c from Camera c join fetch c.lot where c.id = :id")
    Optional<Camera> findWithLot(UUID id);

    @Query("select c from Camera c join fetch c.lot where c.switchedOn")
    List<Camera> findSwitchedOn();
}
