package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.session.SessionStatus;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * One visit, for a driver without an account who scanned the code at the entrance. The random id in
 * the link is the only key, so the answer leaves out the plate and ends when the car has left.
 */
@RestController
@RequestMapping("/api/public/visits")
class VisitController {

    private final SessionReader sessions;
    private final LotMapController maps;

    VisitController(SessionReader sessions, LotMapController maps) {
        this.sessions = sessions;
        this.maps = maps;
    }

    @GetMapping("/{visitId}")
    @Transactional(readOnly = true)
    public VisitView see(@PathVariable UUID visitId) {
        SessionView session = sessions.one(visitId);
        if (session.status() == SessionStatus.CLOSED) {
            throw new NotFoundException("Visit", visitId);
        }
        return new VisitView(session.withoutPlate(), maps.see(session.lotId()));
    }

    record VisitView(SessionView session, LotMapController.MapView map) {
    }
}
