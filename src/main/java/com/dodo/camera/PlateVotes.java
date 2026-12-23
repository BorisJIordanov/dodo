package com.dodo.camera;

import com.dodo.vehicle.PlateNumber;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Turns readings of many pictures into one decision for each car. A plate counts once it was read the same way
 * several times, and does not count again until the car has gone.
 */
final class PlateVotes {

    private static final int REMEMBERED = 7;
    private static final int NEEDED = 3;
    private static final Duration GONE_AFTER = Duration.ofSeconds(10);

    private final Deque<Seen> recent = new ArrayDeque<>();
    private PlateNumber handled;
    private Instant handledLastSeen;

    /** @return the plate of a car that has just been recognised, with its best reading */
    Optional<PlateReading> add(PlateReading reading, Instant now) {
        if (handled != null && now.isAfter(handledLastSeen.plus(GONE_AFTER))) {
            handled = null;
        }
        // One wrong character is the same car read badly, not a new one.
        if (handled != null && handled.distanceTo(reading.plate()) <= 1) {
            handledLastSeen = now;
            return Optional.empty();
        }
        recent.removeIf(seen -> now.isAfter(seen.at().plus(GONE_AFTER)));
        recent.addLast(new Seen(reading, now));
        if (recent.size() > REMEMBERED) {
            recent.removeFirst();
        }
        List<PlateReading> same = recent.stream()
                .map(Seen::reading)
                .filter(earlier -> earlier.plate().equals(reading.plate()))
                .toList();
        if (same.size() < NEEDED) {
            return Optional.empty();
        }
        handled = reading.plate();
        handledLastSeen = now;
        recent.clear();
        return same.stream().max(Comparator.comparingInt(PlateReading::confidence));
    }

    private record Seen(PlateReading reading, Instant at) {
    }
}
