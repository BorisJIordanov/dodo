package com.dodo.api;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.lot.SpotState;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.ReservationRepository;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Spots kept for people. Operators book for customers, administrators give permanent spots. */
@RestController
@RequestMapping("/api")
class ReservationController {

    private final ReservationBook book;
    private final ReservationRepository reservations;
    private final ParkingLotRepository lots;
    private final ParkingSpotRepository spots;
    private final UserAccountRepository users;
    private final Clock clock;

    ReservationController(ReservationBook book, ReservationRepository reservations, ParkingLotRepository lots,
            ParkingSpotRepository spots, UserAccountRepository users, Clock clock) {
        this.book = book;
        this.reservations = reservations;
        this.lots = lots;
        this.spots = spots;
        this.users = users;
        this.clock = clock;
    }

    /** Reservations in force now or later. */
    @GetMapping("/lots/{lotId}/reservations")
    @Transactional(readOnly = true)
    public List<ReservationView> active(@PathVariable UUID lotId) {
        if (!lots.existsById(lotId)) {
            throw new NotFoundException("Parking lot", lotId);
        }
        return reservations.findActive(lotId).stream().map(ReservationView::of).toList();
    }

    @PostMapping("/reservations/temporary")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ReservationView book(@Valid @RequestBody Booking request) {
        if (request.start().isBefore(clock.instant())) {
            throw new InvalidInputException("Reservation cannot start in the past");
        }
        return ReservationView.of(book.add(new TemporaryReservation(
                findUser(request.userId()), findUsableSpot(request.spotId()), request.start(), request.end())));
    }

    @PostMapping("/reservations/permanent")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ReservationView givePermanentSpot(@Valid @RequestBody PermanentSpot request) {
        return ReservationView.of(book.add(new PermanentReservation(findUser(request.userId()),
                findUsableSpot(request.spotId()), request.start(), request.end(), request.billing())));
    }

    @PostMapping("/reservations/{reservationId}/cancellation")
    @Transactional
    public ReservationView cancel(@PathVariable UUID reservationId, HttpServletRequest caller) {
        Reservation reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new NotFoundException("Reservation", reservationId));
        if (reservation instanceof PermanentReservation && !caller.isUserInRole("ADMIN")) {
            throw new AccessDeniedException("Only an administrator cancels a permanent reservation");
        }
        reservation.cancel();
        return ReservationView.of(reservation);
    }

    private UserAccount findUser(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
    }

    private ParkingSpot findUsableSpot(UUID spotId) {
        ParkingSpot spot = spots.findById(spotId).orElseThrow(() -> new NotFoundException("Spot", spotId));
        if (spot.state() == SpotState.OUT_OF_SERVICE) {
            throw new ConflictException("Spot " + spot.code() + " is out of service");
        }
        return spot;
    }

    record Booking(@NotNull UUID userId, @NotNull UUID spotId, @NotNull Instant start, @NotNull Instant end) {
    }

    /** @param end null when it is not known */
    record PermanentSpot(@NotNull UUID userId, @NotNull UUID spotId, @NotNull Instant start, Instant end,
            @NotNull PermanentBilling billing) {
    }
}
