package com.dodo.recognition;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RecognitionEventRepository extends JpaRepository<RecognitionEvent, UUID> {

    @Query("select e from RecognitionEvent e where e.lot.id = :lotId order by e.capturedAt desc")
    List<RecognitionEvent> findLatest(UUID lotId, Limit limit);
}
