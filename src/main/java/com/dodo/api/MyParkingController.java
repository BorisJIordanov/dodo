package com.dodo.api;

import com.dodo.reservation.ReservationRepository;
import com.dodo.subscription.SubscriptionRepository;
import com.dodo.vehicle.VehicleRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What drivers see about their own cars. Whose data it is comes from the token, never from the request. */
@RestController
@RequestMapping("/api/me")
class MyParkingController {

    private final SessionReader sessions;
    private final VehicleRepository vehicles;
    private final ReservationRepository reservations;
    private final SubscriptionRepository subscriptions;

    MyParkingController(SessionReader sessions, VehicleRepository vehicles, ReservationRepository reservations,
            SubscriptionRepository subscriptions) {
        this.sessions = sessions;
        this.vehicles = vehicles;
        this.reservations = reservations;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/vehicles")
    List<VehicleView> vehicles(@AuthenticationPrincipal Jwt token) {
        return vehicles.findByOwnerIdOrderByPlate(userId(token)).stream().map(VehicleView::of).toList();
    }

    /** The latest visits, newest first. */
    @GetMapping("/sessions")
    List<SessionView> sessions(@AuthenticationPrincipal Jwt token) {
        return sessions.latestOf(userId(token));
    }

    @GetMapping("/reservations")
    @Transactional(readOnly = true)
    public List<ReservationView> reservations(@AuthenticationPrincipal Jwt token) {
        return reservations.findOf(userId(token)).stream().map(ReservationView::of).toList();
    }

    @GetMapping("/subscriptions")
    @Transactional(readOnly = true)
    public List<SubscriptionView> subscriptions(@AuthenticationPrincipal Jwt token) {
        return subscriptions.findOf(userId(token)).stream().map(SubscriptionView::of).toList();
    }

    private static UUID userId(Jwt token) {
        return UUID.fromString(token.getSubject());
    }
}
