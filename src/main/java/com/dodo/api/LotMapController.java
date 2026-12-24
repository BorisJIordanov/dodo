package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.lot.LotMap;
import com.dodo.lot.MapCell;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotState;
import com.dodo.lot.SpotType;
import com.dodo.reservation.ReservationBook;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The lot from above. Drivers see it too, so it says which spots are taken but never by whom. */
@RestController
@RequestMapping("/api/lots/{lotId}/map")
class LotMapController {

    private final ParkingLotRepository lots;
    private final ReservationBook reservations;
    private final Clock clock;

    LotMapController(ParkingLotRepository lots, ReservationBook reservations, Clock clock) {
        this.lots = lots;
        this.reservations = reservations;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public MapView see(@PathVariable UUID lotId) {
        return view(lots.findById(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId)));
    }

    /** Replaces the whole map. Spots that are left out are not on it any more. */
    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public MapView arrange(@PathVariable UUID lotId, @Valid @RequestBody Arrangement request) {
        ParkingLot lot = lots.lock(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
        lot.arrange(request.entrance().cell(), request.spots().stream()
                .map(place -> new ParkingLot.Placement(place.id(), new MapCell(place.row(), place.column())))
                .toList());
        return view(lot);
    }

    private MapView view(ParkingLot lot) {
        LotMap map = LotMap.of(lot);
        Set<UUID> held = reservations.heldSpotIds(lot, clock.instant());
        return new MapView(lot.id(), lot.name(), map.arranged(), Cell.of(map.entrance()), lot.spots().stream()
                .map(spot -> SpotOnMap.of(spot, map.cells().get(spot.id()), held))
                .toList());
    }

    record Arrangement(@NotNull @Valid Cell entrance, @NotNull List<@NotNull @Valid Place> spots) {
    }

    record Place(@NotNull UUID id, @NotNull Integer row, @NotNull Integer column) {
    }

    record Cell(@NotNull Integer row, @NotNull Integer column) {

        static Cell of(MapCell cell) {
            return cell == null ? null : new Cell(cell.row(), cell.column());
        }

        MapCell cell() {
            return new MapCell(row, column);
        }
    }

    /** @param arranged false for a scheme that does not show where things really are */
    record MapView(UUID lotId, String lot, boolean arranged, Cell entrance, List<SpotOnMap> spots) {
    }

    /**
     * @param state  FREE, OCCUPIED, RESERVED (free, but kept for somebody at this moment) or OUT_OF_SERVICE
     * @param row    null for a spot that is not on the map, and so is the column
     */
    record SpotOnMap(UUID id, String zone, String code, SpotType type, String state, Integer row, Integer column) {

        static SpotOnMap of(ParkingSpot spot, MapCell cell, Set<UUID> held) {
            String state = spot.state() == SpotState.FREE && held.contains(spot.id()) ? "RESERVED" : spot.state().name();
            return new SpotOnMap(spot.id(), spot.zone().name(), spot.code(), spot.type(), state,
                    cell == null ? null : cell.row(), cell == null ? null : cell.column());
        }
    }
}
