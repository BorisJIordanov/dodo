package com.dodo.payment;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExitCorrectionRepository extends JpaRepository<ExitCorrection, UUID> {

    List<ExitCorrection> findByStatusOrderByDetectedAt(CorrectionStatus status);
}
