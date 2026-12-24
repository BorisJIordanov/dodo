package com.dodo.lot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Where the spots of a lot are drawn.
 *
 * @param arranged whether somebody arranged the map. Otherwise it is only a scheme, zone by zone,
 *                 and says nothing about where things really are
 * @param entrance null in a scheme
 * @param cells    by spot id. Spots added after the map was arranged are missing
 */
public record LotMap(boolean arranged, MapCell entrance, Map<UUID, MapCell> cells) {

    /** Fits the width of a phone. */
    private static final int SCHEME_COLUMNS = 6;

    public static LotMap of(ParkingLot lot) {
        return lot.entrance().map(entrance -> arranged(lot, entrance)).orElseGet(() -> scheme(lot));
    }

    private static LotMap arranged(ParkingLot lot, MapCell entrance) {
        Map<UUID, MapCell> cells = new HashMap<>();
        for (ParkingSpot spot : lot.spots()) {
            Optional<MapCell> cell = spot.cell();
            cell.ifPresent(known -> cells.put(spot.id(), known));
        }
        return new LotMap(true, entrance, cells);
    }

    private static LotMap scheme(ParkingLot lot) {
        Map<UUID, MapCell> cells = new HashMap<>();
        int row = 0;
        for (Zone zone : lot.zones()) {
            List<ParkingSpot> spots = zone.spots();
            for (int i = 0; i < spots.size() && row + i / SCHEME_COLUMNS < MapCell.MAX_ROWS; i++) {
                cells.put(spots.get(i).id(), new MapCell(row + i / SCHEME_COLUMNS, i % SCHEME_COLUMNS));
            }
            // An empty row keeps the zones apart.
            row += (spots.size() + SCHEME_COLUMNS - 1) / SCHEME_COLUMNS + 1;
        }
        return new LotMap(false, null, cells);
    }
}
