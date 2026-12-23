package com.dodo.payment;

import com.dodo.common.ConflictException;
import com.dodo.common.PersistentEntity;
import com.dodo.session.ParkingSession;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** A mix-up at the exit: one car left on the session of another. */
@Entity
public class ExitCorrection extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "charged_session_id")
    private ParkingSession chargedSession;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actual_session_id")
    private ParkingSession actualSession;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_payment_id")
    private Payment refund;
    @Enumerated(EnumType.STRING)
    private CorrectionStatus status;
    private Instant detectedAt;
    private Instant resolvedAt;

    protected ExitCorrection() {
    }

    /** @param refund what the driver paid too much, or null if there is nothing to return */
    ExitCorrection(ParkingSession chargedSession, ParkingSession actualSession, Payment refund, Instant now) {
        this.chargedSession = Objects.requireNonNull(chargedSession, "chargedSession");
        this.actualSession = Objects.requireNonNull(actualSession, "actualSession");
        this.refund = refund;
        this.detectedAt = Objects.requireNonNull(now, "now");
        this.status = CorrectionStatus.OPEN;
        if (refund == null) {
            resolve(now);
        }
    }

    void resolve(Instant now) {
        if (isResolved()) {
            throw new ConflictException("Correction is already resolved");
        }
        status = CorrectionStatus.RESOLVED;
        resolvedAt = now;
    }

    public CorrectionStatus status() {
        return status;
    }

    public boolean isResolved() {
        return status == CorrectionStatus.RESOLVED;
    }

    /** The session closed by mistake, now open again. */
    public ParkingSession chargedSession() {
        return chargedSession;
    }

    /** The session of the car that really left. */
    public ParkingSession actualSession() {
        return actualSession;
    }

    public Optional<Payment> refund() {
        return Optional.ofNullable(refund);
    }

    public Instant detectedAt() {
        return detectedAt;
    }

    public Optional<Instant> resolvedAt() {
        return Optional.ofNullable(resolvedAt);
    }
}
