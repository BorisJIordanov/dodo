package com.dodo.api;

import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.reservation.DriverBooking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Drivers book and cancel for themselves. Whose booking it is comes from the token, never from the request. */
@RestController
@RequestMapping("/api/me")
class MyReservationController {

    private final DriverBooking booking;

    MyReservationController(DriverBooking booking) {
        this.booking = booking;
    }

    /** The best spot is first. It is the one a booking without a chosen spot gets. */
    @GetMapping("/bookable-spots")
    @Transactional(readOnly = true)
    public List<BookableSpot> bookableSpots(@RequestParam UUID lotId, @RequestParam SpotType type,
            @RequestParam Instant start, @RequestParam Instant end) {
        return booking.freeSpots(lotId, type, start, end).stream().map(BookableSpot::of).toList();
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ReservationView book(@AuthenticationPrincipal Jwt token, @Valid @RequestBody OwnBooking request) {
        return ReservationView.of(booking.book(userId(token), request.lotId(), request.type(), request.spotId(),
                request.start(), request.end()));
    }

    @PostMapping("/reservations/{reservationId}/cancellation")
    @Transactional
    public ReservationView cancel(@AuthenticationPrincipal Jwt token, @PathVariable UUID reservationId) {
        return ReservationView.of(booking.cancel(userId(token), reservationId));
    }

    private static UUID userId(Jwt token) {
        return UUID.fromString(token.getSubject());
    }

    /** @param spotId null to get the best free spot */
    record OwnBooking(@NotNull UUID lotId, @NotNull SpotType type, UUID spotId, @NotNull Instant start,
            @NotNull Instant end) {
    }

    record BookableSpot(UUID id, String zone, String code) {

        static BookableSpot of(ParkingSpot spot) {
            return new BookableSpot(spot.id(), spot.zone().name(), spot.code());
        }
    }
}
