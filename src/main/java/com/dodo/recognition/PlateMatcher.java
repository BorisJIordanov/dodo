package com.dodo.recognition;

import com.dodo.session.ParkingSession;
import com.dodo.vehicle.PlateNumber;
import java.util.List;

/** Finds which car inside the lot a plate read at the exit belongs to. */
public final class PlateMatcher {

    public static final int MAX_DISTANCE = 2;

    public PlateMatch match(PlateNumber read, List<ParkingSession> openSessions) {
        int closest = MAX_DISTANCE + 1;
        ParkingSession candidate = null;
        boolean tie = false;
        for (ParkingSession session : openSessions) {
            int distance = read.distanceTo(session.vehicle().plate());
            if (distance < closest) {
                closest = distance;
                candidate = session;
                tie = false;
            } else if (distance == closest) {
                tie = true;
            }
        }
        if (candidate == null || tie) {
            return PlateMatch.none();
        }
        return PlateMatch.of(closest == 0 ? MatchType.EXACT : MatchType.CLOSEST, candidate);
    }
}
