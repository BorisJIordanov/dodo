package com.dodo.reservation;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotState;
import com.dodo.lot.SpotType;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import com.dodo.vehicle.VehicleRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets drivers book for themselves. They pay nothing for a booking, so the limits here keep one
 * person from holding many spots.
 */
@Service
@Transactional
public class DriverBooking {

    public static final int MAX_UPCOMING = 3;
    public static final Duration MAX_LENGTH = Duration.ofDays(7);
    public static final Duration MAX_AHEAD = Duration.ofDays(30);

    /** Lets "from now" work although the request needs a moment to arrive. */
    private static final Duration LATE_REQUEST = Duration.ofMinutes(5);
    /** A car that is on the spot now has most likely left after this long. */
    private static final Duration LIKELY_STAY = Duration.ofHours(24);

    private final ReservationBook book;
    private final ReservationRepository reservations;
    private final ParkingLotRepository lots;
    private final UserAccountRepository users;
    private final VehicleRepository vehicles;
    private final Clock clock;

    DriverBooking(ReservationBook book, ReservationRepository reservations, ParkingLotRepository lots,
            UserAccountRepository users, VehicleRepository vehicles, Clock clock) {
        this.book = book;
        this.reservations = reservations;
        this.lots = lots;
        this.users = users;
        this.vehicles = vehicles;
        this.clock = clock;
    }

    /** The spots nobody has claimed for any part of the period, the best one first. */
    @Transactional(readOnly = true)
    public List<ParkingSpot> freeSpots(UUID lotId, SpotType type, Instant start, Instant end) {
        ParkingLot lot = lots.findById(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
        Instant now = clock.instant();
        checkPeriod(start, end, now);
        return freeSpots(lot, type, start, end, now);
    }

    /** Empty when the driver may book. */
    @Transactional(readOnly = true)
    public Optional<BookingObstacle> obstacleFor(UUID driverId, Instant now) {
        if (vehicles.findByOwnerIdOrderByPlate(driverId).isEmpty()) {
            return Optional.of(BookingObstacle.NO_CAR);
        }
        long upcoming = reservations.findOf(driverId).stream()
                .filter(reservation -> isUpcoming(reservation, now))
                .count();
        return upcoming >= MAX_UPCOMING ? Optional.of(BookingObstacle.LIMIT_REACHED) : Optional.empty();
    }

    /** @param spotId the spot the driver picked, or null to get the best one */
    public Reservation book(UUID driverId, UUID lotId, SpotType type, UUID spotId, Instant start, Instant end) {
        Instant now = clock.instant();
        checkPeriod(start, end, now);
        // Two requests of one driver wait for each other here, so together they cannot pass the limit.
        UserAccount driver = users.lock(driverId).orElseThrow(() -> new NotFoundException("User", driverId));
        obstacleFor(driverId, now).ifPresent(obstacle -> {
            throw new ConflictException(switch (obstacle) {
                case NO_CAR -> "The entrance recognises drivers by their car, and you have no car yet";
                case LIMIT_REACHED -> "You already have " + MAX_UPCOMING + " upcoming reservations";
            });
        });
        // Drivers who book in the same lot take turns, so two of them are not given the same best spot.
        ParkingLot lot = lots.lock(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
        book.expireNoShows(lot, now);
        ParkingSpot spot = freeSpots(lot, type, start, end, now).stream()
                .filter(free -> spotId == null || free.id().equals(spotId))
                .findFirst()
                .orElseThrow(() -> new ConflictException(spotId == null
                        ? "No spot is free for the whole period" : "This spot is not free for the whole period"));
        return book.add(new TemporaryReservation(driver, spot, start, end));
    }

    /** Somebody else's reservation looks the same as one that does not exist. */
    public Reservation cancel(UUID driverId, UUID reservationId) {
        Reservation reservation = reservations.findById(reservationId)
                .filter(found -> found.holder().id().equals(driverId))
                .orElseThrow(() -> new NotFoundException("Reservation", reservationId));
        if (!(reservation instanceof TemporaryReservation)) {
            throw new ConflictException("Only an administrator cancels a permanent reservation");
        }
        reservation.cancel();
        return reservation;
    }

    /**
     * The best spot is one without a car on it, if the booking starts soon. Among those it is the
     * nearest to the entrance, or without a map the first by zone and code. The entrance hands out
     * spots in the same order.
     */
    private List<ParkingSpot> freeSpots(ParkingLot lot, SpotType type, Instant start, Instant end, Instant now) {
        Set<UUID> claimed = new HashSet<>(reservations.findSpotIdsClaimed(lot.id(), start, end));
        boolean heldAtOnce = !now.isBefore(start.minus(TemporaryReservation.HELD_BEFORE_START));
        boolean soon = start.isBefore(now.plus(LIKELY_STAY));
        return lot.spots().stream()
                .filter(spot -> spot.type() == type && spot.state() != SpotState.OUT_OF_SERVICE)
                .filter(spot -> spot.isFree() || !heldAtOnce)
                .filter(spot -> !claimed.contains(spot.id()))
                .sorted(Comparator.comparing((ParkingSpot spot) -> soon && !spot.isFree())
                        .thenComparing(ParkingSpot::stepsFromEntrance)
                        .thenComparing(spot -> spot.zone().name())
                        .thenComparing(ParkingSpot::code))
                .toList();
    }

    private static boolean isUpcoming(Reservation reservation, Instant now) {
        return reservation instanceof TemporaryReservation booking && booking.isUpcoming(now);
    }

    private static void checkPeriod(Instant start, Instant end, Instant now) {
        if (!end.isAfter(start)) {
            throw new InvalidInputException("Reservation must end after it starts");
        }
        if (start.isBefore(now.minus(LATE_REQUEST))) {
            throw new InvalidInputException("Reservation cannot start in the past");
        }
        if (start.isAfter(now.plus(MAX_AHEAD))) {
            throw new InvalidInputException("Reservation can start at most " + MAX_AHEAD.toDays() + " days from now");
        }
        if (Duration.between(start, end).compareTo(MAX_LENGTH) > 0) {
            throw new InvalidInputException("Reservation can last at most " + MAX_LENGTH.toDays() + " days");
        }
    }
}
