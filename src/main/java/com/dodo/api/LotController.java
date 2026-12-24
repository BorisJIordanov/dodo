package com.dodo.api;

import com.dodo.common.InvalidInputException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.GeoPoint;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.lot.SpotState;
import com.dodo.lot.SpotType;
import com.dodo.lot.Zone;
import com.dodo.lot.ZoneRepository;
import com.dodo.reservation.ReservationBook;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Parking lots with their zones and spots. Operators look, administrators change. */
@RestController
@RequestMapping("/api")
class LotController {

    private final ParkingLotRepository lots;
    private final ZoneRepository zones;
    private final ParkingSpotRepository spots;
    private final ReservationBook reservations;
    private final Clock clock;

    LotController(ParkingLotRepository lots, ZoneRepository zones, ParkingSpotRepository spots,
            ReservationBook reservations, Clock clock) {
        this.lots = lots;
        this.zones = zones;
        this.spots = spots;
        this.reservations = reservations;
        this.clock = clock;
    }

    @GetMapping("/lots")
    List<LotSummary> all() {
        return lots.findAll().stream().map(LotSummary::of).toList();
    }

    @GetMapping("/lots/{lotId}")
    @Transactional(readOnly = true)
    public LotView one(@PathVariable UUID lotId) {
        ParkingLot lot = findLot(lotId);
        Set<UUID> held = reservations.heldSpotIds(lot, clock.instant());
        List<ZoneView> zoneViews = lot.zones().stream()
                .map(zone -> new ZoneView(zone.id(), zone.name(),
                        zone.spots().stream().map(spot -> SpotView.of(spot, held)).toList()))
                .toList();
        return new LotView(LotSummary.of(lot), zoneViews);
    }

    @PostMapping("/lots")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public LotSummary createLot(@Valid @RequestBody NewLot request) {
        ParkingLot lot = new ParkingLot(request.name(), parseTimeZone(request.timeZone()));
        lot.describe(request.clientId(), request.address());
        return LotSummary.of(lots.save(lot));
    }

    @PutMapping("/lots/{lotId}/location")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public LotSummary locate(@PathVariable UUID lotId, @Valid @RequestBody Location request) {
        ParkingLot lot = findLot(lotId);
        lot.locate(new GeoPoint(request.latitude(), request.longitude()));
        return LotSummary.of(lot);
    }

    @PostMapping("/lots/{lotId}/zones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ZoneView addZone(@PathVariable UUID lotId, @Valid @RequestBody NewZone request) {
        Zone zone = findLot(lotId).addZone(request.name());
        return new ZoneView(zone.id(), zone.name(), List.of());
    }

    @PostMapping("/zones/{zoneId}/spots")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public SpotView addSpot(@PathVariable UUID zoneId, @Valid @RequestBody NewSpot request) {
        Zone zone = zones.findById(zoneId).orElseThrow(() -> new NotFoundException("Zone", zoneId));
        return SpotView.of(zone.addSpot(request.code(), request.type()), Set.of());
    }

    @PutMapping("/spots/{spotId}/service")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public SpotView changeService(@PathVariable UUID spotId, @Valid @RequestBody ServiceChange request) {
        ParkingSpot spot = spots.findById(spotId).orElseThrow(() -> new NotFoundException("Spot", spotId));
        spots.lock(spot);
        if (request.inService()) {
            spot.returnToService();
        } else {
            spot.takeOutOfService();
        }
        return SpotView.of(spot, reservations.heldSpotIds(spot.zone().lot(), clock.instant()));
    }

    private ParkingLot findLot(UUID lotId) {
        return lots.findById(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
    }

    private static ZoneId parseTimeZone(String timeZone) {
        try {
            return ZoneId.of(timeZone);
        } catch (DateTimeException unknown) {
            throw new InvalidInputException("Unknown time zone " + timeZone);
        }
    }

    record NewLot(@NotBlank String name, @NotBlank String timeZone, String clientId, String address) {
    }

    record Location(@NotNull Double latitude, @NotNull Double longitude) {
    }

    record NewZone(@NotBlank String name) {
    }

    record NewSpot(@NotBlank String code, @NotNull SpotType type) {
    }

    record ServiceChange(@NotNull Boolean inService) {
    }

    record LotSummary(UUID id, String name, String timeZone, String clientId, String address,
            GeoPoint location) {

        static LotSummary of(ParkingLot lot) {
            return new LotSummary(lot.id(), lot.name(), lot.timeZone().getId(),
                    lot.clientId().orElse(null), lot.address().orElse(null), lot.location().orElse(null));
        }
    }

    record LotView(LotSummary lot, List<ZoneView> zones) {
    }

    record ZoneView(UUID id, String name, List<SpotView> spots) {
    }

    /** @param reserved whether a reservation keeps the spot at this moment */
    record SpotView(UUID id, String code, SpotType type, SpotState state, boolean reserved) {

        static SpotView of(ParkingSpot spot, Set<UUID> held) {
            return new SpotView(spot.id(), spot.code(), spot.type(), spot.state(), held.contains(spot.id()));
        }
    }
}
