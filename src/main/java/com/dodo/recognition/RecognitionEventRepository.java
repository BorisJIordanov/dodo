package com.dodo.recognition;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecognitionEventRepository extends JpaRepository<RecognitionEvent, UUID> {
}
