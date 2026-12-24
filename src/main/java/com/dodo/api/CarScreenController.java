package com.dodo.api;

import com.dodo.reservation.BookingObstacle;
import com.dodo.reservation.DriverBooking;
import com.dodo.reservation.ReservationRepository;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.session.SessionStatus;
import com.dodo.website.PublicLots;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Everything Android Auto and CarPlay show, in one answer. A moving car often has a weak signal, and
 * the two apps do not have to repeat the rules about reservations.
 */
@RestController
class CarScreenController {

    private final SessionReader sessions;
    private final ReservationRepository reservations;
    private final DriverBooking booking;
    private final PublicLots lots;
    private final Clock clock;

    CarScreenController(SessionReader sessions, ReservationRepository reservations, DriverBooking booking,
            PublicLots lots, Clock clock) {
        this.sessions = sessions;
        this.reservations = reservations;
        this.booking = booking;
        this.lots = lots;
        this.clock = clock;
    }

    @GetMapping("/api/me/car-screen")
    @Transactional(readOnly = true)
    public CarScreen see(@AuthenticationPrincipal Jwt token) {
        UUID driver = UUID.fromString(token.getSubject());
        Instant now = clock.instant();
        return new CarScreen(
                sessions.latestOf(driver).stream()
                        .filter(session -> session.status() != SessionStatus.CLOSED)
                        .toList(),
                reservations.findOf(driver).stream()
                        .filter(TemporaryReservation.class::isInstance)
                        .map(TemporaryReservation.class::cast)
                        .filter(reservation -> reservation.isUpcoming(now))
                        .sorted(Comparator.comparing(TemporaryReservation::start))
                        .map(Booking::of)
                        .toList(),
                booking.obstacleFor(driver, now).orElse(null),
                lots.all().stream().filter(lot -> lot.price() != null).toList());
    }

    /**
     * @param parked   the driver's cars that are inside now, the latest first
     * @param bookings the ones that can still be used, the nearest first
     * @param obstacle why the driver cannot book, or null
     * @param lots     the ones that accept cars
     */
    record CarScreen(List<SessionView> parked, List<Booking> bookings, BookingObstacle obstacle,
            List<PublicLots.PublicLot> lots) {
    }

    /** @param heldUntil when the spot goes to somebody else, if the car has not come */
    record Booking(UUID id, UUID lotId, String lot, String zone, String spot, Instant start, Instant end,
            Instant heldFrom, Instant heldUntil) {

        static Booking of(TemporaryReservation reservation) {
            ReservationView view = ReservationView.of(reservation);
            return new Booking(view.id(), view.lotId(), view.lot(), view.zone(), view.spot(), view.start(), view.end(),
                    reservation.heldFrom(), reservation.heldUntil());
        }
    }
}
