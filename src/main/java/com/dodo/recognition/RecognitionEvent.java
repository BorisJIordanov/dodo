package com.dodo.recognition;

import com.dodo.common.PersistentEntity;
import com.dodo.session.ParkingSession;
import com.dodo.vehicle.PlateNumber;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** What the camera read, and which car the system took it for. */
@Entity
public class RecognitionEvent extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private ParkingSession session;
    private PlateNumber plateRead;
    private PlateNumber plateMatched;
    @Enumerated(EnumType.STRING)
    private MatchType matchType;
    private Instant capturedAt;

    protected RecognitionEvent() {
    }

    public RecognitionEvent(PlateNumber plateRead, PlateMatch match, Instant capturedAt) {
        this.plateRead = Objects.requireNonNull(plateRead, "plateRead");
        this.session = match.session().orElse(null);
        this.plateMatched = match.session().map(matched -> matched.vehicle().plate()).orElse(null);
        this.matchType = match.type();
        this.capturedAt = Objects.requireNonNull(capturedAt, "capturedAt");
    }

    public Optional<ParkingSession> session() {
        return Optional.ofNullable(session);
    }

    public PlateNumber plateRead() {
        return plateRead;
    }

    public Optional<PlateNumber> plateMatched() {
        return Optional.ofNullable(plateMatched);
    }

    public MatchType matchType() {
        return matchType;
    }

    public Instant capturedAt() {
        return capturedAt;
    }
}
