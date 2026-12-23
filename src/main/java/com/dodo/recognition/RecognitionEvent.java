package com.dodo.recognition;

import com.dodo.common.PersistentEntity;
import com.dodo.lot.ParkingLot;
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
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;
    private PlateNumber plateRead;
    private PlateNumber plateMatched;
    @Enumerated(EnumType.STRING)
    private MatchType matchType;
    private Integer confidence;
    private Instant capturedAt;

    protected RecognitionEvent() {
    }

    /** @param confidence how sure the camera was, from 0 to 100, or null if a person gave the plate */
    public RecognitionEvent(ParkingLot lot, PlateNumber plateRead, Integer confidence, PlateMatch match,
            Instant capturedAt) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.confidence = confidence;
        this.plateRead = Objects.requireNonNull(plateRead, "plateRead");
        this.session = match.session().orElse(null);
        this.plateMatched = match.session().map(matched -> matched.vehicle().plate()).orElse(null);
        this.matchType = match.type();
        this.capturedAt = Objects.requireNonNull(capturedAt, "capturedAt");
    }

    public Optional<ParkingSession> session() {
        return Optional.ofNullable(session);
    }

    /** Empty for events from before the cameras. */
    public Optional<ParkingLot> lot() {
        return Optional.ofNullable(lot);
    }

    public Optional<Integer> confidence() {
        return Optional.ofNullable(confidence);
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
