package com.dodo.session;

import com.dodo.vehicle.Vehicle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** All sessions. A vehicle has at most one open session. */
public final class SessionRegistry {

    private final List<ParkingSession> sessions = new ArrayList<>();

    public void add(ParkingSession session) {
        requireNoOpenSession(session.vehicle());
        sessions.add(session);
    }

    public void reopen(ParkingSession session) {
        requireNoOpenSession(session.vehicle());
        session.reopen();
    }

    public List<ParkingSession> openSessions() {
        return sessions.stream().filter(ParkingSession::isOpen).toList();
    }

    public Optional<ParkingSession> openSessionOf(Vehicle vehicle) {
        return openSessions().stream().filter(session -> session.vehicle().plate().equals(vehicle.plate())).findFirst();
    }

    void requireNoOpenSession(Vehicle vehicle) {
        if (openSessionOf(vehicle).isPresent()) {
            throw new IllegalStateException("Vehicle " + vehicle.plate() + " is already inside");
        }
    }
}
