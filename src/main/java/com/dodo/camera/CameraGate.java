package com.dodo.camera;

import com.dodo.lot.SpotType;
import com.dodo.payment.ExitResult;
import com.dodo.recognition.ExitGate;
import com.dodo.session.EntryService;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Lets a recognised car in or out. */
@Component
class CameraGate {

    private final EntryService entries;
    private final ExitGate exits;
    private final Clock clock;

    CameraGate(EntryService entries, ExitGate exits, Clock clock) {
        this.entries = entries;
        this.exits = exits;
        this.clock = clock;
    }

    /** @return what happened, in words for the staff */
    String handle(UUID lotId, CameraDirection direction, PlateReading reading) {
        return switch (direction) {
            case ENTRY -> {
                entries.enter(lotId, reading.plate(), SpotType.STANDARD, clock.instant());
                yield "Entered";
            }
            case EXIT -> exits.leave(lotId, reading.plate(), reading.confidence(), clock.instant())
                    .map(result -> result == ExitResult.LEFT ? "Left" : "The payment was declined")
                    .orElse("No matching car, an operator has to identify it");
        };
    }
}
