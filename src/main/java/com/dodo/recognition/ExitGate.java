package com.dodo.recognition;

import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.payment.ExitResult;
import com.dodo.payment.ExitService;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionRepository;
import com.dodo.session.SpotRelease;
import com.dodo.vehicle.PlateNumber;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Handles a car at the exit camera. */
@Service
public class ExitGate {

    private final PlateMatcher matcher = new PlateMatcher();
    private final ParkingLotRepository lots;
    private final SessionRepository sessions;
    private final RecognitionEventRepository events;
    private final ExitService exits;

    public ExitGate(ParkingLotRepository lots, SessionRepository sessions, RecognitionEventRepository events,
            ExitService exits) {
        this.lots = lots;
        this.sessions = sessions;
        this.events = events;
        this.exits = exits;
    }

    /**
     * @param confidence how sure the camera was, from 0 to 100, or null if a person gave the plate
     * @return the result of the exit, or empty when an operator has to identify the car
     */
    public Optional<ExitResult> leave(UUID lotId, PlateNumber read, Integer confidence, Instant now) {
        ParkingLot lot = lots.findById(lotId)
                .orElseThrow(() -> new NotFoundException("Parking lot", lotId));
        PlateMatch match = matcher.match(read, sessions.findOpen(lot));
        events.save(new RecognitionEvent(lot, read, confidence, match, now));
        SpotRelease release = match.type() == MatchType.EXACT
                ? SpotRelease.IMMEDIATELY
                : SpotRelease.AFTER_CHECK;
        return match.session().map(ParkingSession::id).map(id -> exits.exit(id, release, now));
    }
}
