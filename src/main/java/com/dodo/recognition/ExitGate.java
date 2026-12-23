package com.dodo.recognition;

import com.dodo.payment.ExitResult;
import com.dodo.payment.ExitService;
import com.dodo.session.SessionRegistry;
import com.dodo.session.SpotRelease;
import com.dodo.vehicle.PlateNumber;
import java.time.Instant;
import java.util.Optional;

/** Handles a car at the exit camera. */
public final class ExitGate {

    private final PlateMatcher matcher;
    private final SessionRegistry sessions;
    private final ExitService exits;

    public ExitGate(PlateMatcher matcher, SessionRegistry sessions, ExitService exits) {
        this.matcher = matcher;
        this.sessions = sessions;
        this.exits = exits;
    }

    /** @return the result of the exit, or empty when an operator has to identify the car */
    public Optional<ExitResult> leave(PlateNumber read, Instant now) {
        PlateMatch match = matcher.match(read, sessions.openSessions());
        SpotRelease release = match.type() == MatchType.EXACT
                ? SpotRelease.IMMEDIATELY
                : SpotRelease.AFTER_CHECK;
        return match.session().map(session -> exits.exit(session, release, now));
    }
}
