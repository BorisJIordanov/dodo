package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.session.ParkingSession;
import com.dodo.session.SessionRepository;
import com.dodo.vehicle.PlateNumber;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads sessions for the API. */
@Service
@Transactional(readOnly = true)
class SessionReader {

    private static final Limit LATEST = Limit.of(20);

    private final SessionRepository sessions;
    private final ParkingLotRepository lots;
    private final Clock clock;

    SessionReader(SessionRepository sessions, ParkingLotRepository lots, Clock clock) {
        this.sessions = sessions;
        this.lots = lots;
        this.clock = clock;
    }

    public SessionView one(UUID sessionId) {
        return sessions.findById(sessionId)
                .map(this::view)
                .orElseThrow(() -> new NotFoundException("Session", sessionId));
    }

    public List<SessionView> open(UUID lotId) {
        return sessions.findOpen(findLot(lotId)).stream().map(this::view).toList();
    }

    public List<SessionView> spotChecks(UUID lotId) {
        return sessions.findSpotChecks(findLot(lotId)).stream().map(this::view).toList();
    }

    public List<SessionView> latest(PlateNumber plate) {
        return sessions.findLatest(plate, LATEST).stream().map(this::view).toList();
    }

    public List<SessionView> latestOf(UUID userId) {
        return sessions.findLatestOf(userId, LATEST).stream().map(this::view).toList();
    }

    private SessionView view(ParkingSession session) {
        return SessionView.of(session, clock.instant());
    }

    private ParkingLot findLot(UUID lotId) {
        return lots.findById(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
    }
}
