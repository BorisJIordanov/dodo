package com.dodo.api;

import com.dodo.lot.SpotType;
import com.dodo.payment.ExitResult;
import com.dodo.recognition.ExitGate;
import com.dodo.session.EntryService;
import com.dodo.vehicle.PlateNumber;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cars arriving and leaving, as the cameras report them. */
@RestController
@RequestMapping("/api/lots/{lotId}")
class GateController {

    private final EntryService entries;
    private final ExitGate exits;
    private final SessionReader sessions;
    private final Clock clock;

    GateController(EntryService entries, ExitGate exits, SessionReader sessions, Clock clock) {
        this.entries = entries;
        this.exits = exits;
        this.sessions = sessions;
        this.clock = clock;
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    SessionView enter(@PathVariable UUID lotId, @Valid @RequestBody Arrival request) {
        PlateNumber plate = new PlateNumber(request.plate());
        return sessions.one(entries.enter(lotId, plate, request.spotType(), clock.instant()).id());
    }

    @PostMapping("/exits")
    ExitView leave(@PathVariable UUID lotId, @Valid @RequestBody Departure request) {
        return exits.leave(lotId, new PlateNumber(request.plate()), null, clock.instant())
                .map(ExitView::of)
                .orElse(ExitView.OPERATOR_NEEDED);
    }

    record Arrival(@NotBlank String plate, @NotNull SpotType spotType) {
    }

    record Departure(@NotBlank String plate) {
    }

    /** @param result LEFT, PAYMENT_DECLINED or OPERATOR_NEEDED */
    record ExitView(String result) {

        static final ExitView OPERATOR_NEEDED = new ExitView("OPERATOR_NEEDED");

        static ExitView of(ExitResult result) {
            return new ExitView(result.name());
        }
    }
}
