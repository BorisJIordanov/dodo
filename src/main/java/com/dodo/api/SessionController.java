package com.dodo.api;

import com.dodo.common.PersistentEntity;
import com.dodo.payment.ExitService;
import com.dodo.session.RelocationService;
import com.dodo.session.SpotRelease;
import com.dodo.vehicle.PlateNumber;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What an operator sees and corrects while cars are parked. */
@RestController
@RequestMapping("/api")
class SessionController {

    private final SessionReader sessions;
    private final ExitService exits;
    private final RelocationService relocation;
    private final Clock clock;

    SessionController(SessionReader sessions, ExitService exits, RelocationService relocation, Clock clock) {
        this.sessions = sessions;
        this.exits = exits;
        this.relocation = relocation;
        this.clock = clock;
    }

    /** The cars that are inside now. */
    @GetMapping("/lots/{lotId}/sessions")
    List<SessionView> open(@PathVariable UUID lotId) {
        return sessions.open(lotId);
    }

    /** The spots to look at after an uncertain exit. */
    @GetMapping("/lots/{lotId}/spot-checks")
    List<SessionView> spotChecks(@PathVariable UUID lotId) {
        return sessions.spotChecks(lotId);
    }

    /** The latest visits of one car, newest first. */
    @GetMapping("/sessions")
    List<SessionView> latest(@RequestParam String plate) {
        return sessions.latest(new PlateNumber(plate));
    }

    @GetMapping("/sessions/{sessionId}")
    SessionView one(@PathVariable UUID sessionId) {
        return sessions.one(sessionId);
    }

    /** Lets out a car that the operator identified, when the camera could not. */
    @PostMapping("/sessions/{sessionId}/exit")
    GateController.ExitView exit(@PathVariable UUID sessionId) {
        return GateController.ExitView.of(exits.exit(sessionId, SpotRelease.IMMEDIATELY, clock.instant()));
    }

    @PutMapping("/sessions/{sessionId}/spot")
    RelocationView relocate(@PathVariable UUID sessionId, @Valid @RequestBody ActualSpot request) {
        UUID displaced = relocation.relocate(sessionId, request.spotId(), clock.instant())
                .map(PersistentEntity::id)
                .orElse(null);
        return new RelocationView(sessions.one(sessionId), displaced);
    }

    @PostMapping("/sessions/{sessionId}/spot-check")
    SessionView confirmSpotEmpty(@PathVariable UUID sessionId) {
        relocation.confirmSpotEmpty(sessionId);
        return sessions.one(sessionId);
    }

    record ActualSpot(@NotNull UUID spotId) {
    }

    /** @param reservationWithoutSpot a booking that lost its spot and could not be moved, or null */
    record RelocationView(SessionView session, UUID reservationWithoutSpot) {
    }
}
