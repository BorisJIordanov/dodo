package com.dodo.recognition;

import com.dodo.session.ParkingSession;
import java.util.Optional;

public record PlateMatch(MatchType type, Optional<ParkingSession> session) {

    static PlateMatch of(MatchType type, ParkingSession session) {
        return new PlateMatch(type, Optional.of(session));
    }

    static PlateMatch none() {
        return new PlateMatch(MatchType.NONE, Optional.empty());
    }
}
