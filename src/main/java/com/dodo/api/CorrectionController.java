package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.payment.CorrectionService;
import com.dodo.payment.CorrectionStatus;
import com.dodo.payment.ExitCorrection;
import com.dodo.payment.ExitCorrectionRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Exits that were charged to the wrong car. */
@RestController
@RequestMapping("/api/corrections")
class CorrectionController {

    private final CorrectionService corrections;
    private final ExitCorrectionRepository savedCorrections;
    private final TransactionTemplate transaction;
    private final Clock clock;

    CorrectionController(CorrectionService corrections, ExitCorrectionRepository savedCorrections,
            TransactionTemplate transaction, Clock clock) {
        this.corrections = corrections;
        this.savedCorrections = savedCorrections;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Corrections whose refund the bank has not confirmed. */
    @GetMapping
    List<CorrectionView> open() {
        return transaction.execute(status -> savedCorrections
                .findByStatusOrderByDetectedAt(CorrectionStatus.OPEN).stream().map(CorrectionView::of).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CorrectionView correct(@Valid @RequestBody MixUp request) {
        return view(corrections.correct(
                request.chargedSessionId(), request.actualSessionId(), clock.instant()).id());
    }

    /** Safe to repeat if the bank did not answer. */
    @PostMapping("/{correctionId}/refund")
    CorrectionView refund(@PathVariable UUID correctionId) {
        corrections.refund(correctionId, clock.instant());
        return view(correctionId);
    }

    private CorrectionView view(UUID correctionId) {
        return transaction.execute(status -> savedCorrections.findById(correctionId)
                .map(CorrectionView::of)
                .orElseThrow(() -> new NotFoundException("Correction", correctionId)));
    }

    /**
     * @param chargedSessionId the session that was closed by mistake
     * @param actualSessionId  the session of the car that really left
     */
    record MixUp(@NotNull UUID chargedSessionId, @NotNull UUID actualSessionId) {
    }

    /** @param refundAmount what goes back to the driver who paid too much, or null */
    record CorrectionView(UUID id, UUID chargedSessionId, UUID actualSessionId, CorrectionStatus status,
            BigDecimal refundAmount, Instant detectedAt, Instant resolvedAt) {

        static CorrectionView of(ExitCorrection correction) {
            return new CorrectionView(correction.id(), correction.chargedSession().id(),
                    correction.actualSession().id(), correction.status(),
                    correction.refund().map(refund -> refund.amount().amount()).orElse(null),
                    correction.detectedAt(), correction.resolvedAt().orElse(null));
        }
    }
}
