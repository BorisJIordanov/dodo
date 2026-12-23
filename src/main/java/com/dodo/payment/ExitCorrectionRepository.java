package com.dodo.payment;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExitCorrectionRepository extends JpaRepository<ExitCorrection, UUID> {
}
