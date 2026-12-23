package com.dodo.lot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ParkingLotTest {

    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));

    @Test
    void rejectsDuplicateZoneNamesAndSpotCodes() {
        Zone zone = lot.addZone("A");
        zone.addSpot("1", SpotType.STANDARD);
        assertThrows(IllegalArgumentException.class, () -> lot.addZone("A"));
        assertThrows(IllegalArgumentException.class, () -> zone.addSpot("1", SpotType.EV));
    }

    @Test
    void listsSpotsOfTheSameZoneFirst() {
        ParkingSpot a1 = lot.addZone("A").addSpot("1", SpotType.STANDARD);
        Zone b = lot.addZone("B");
        ParkingSpot b1 = b.addSpot("1", SpotType.STANDARD);
        ParkingSpot b2 = b.addSpot("2", SpotType.STANDARD);
        assertEquals(List.of(b1, b2, a1), lot.spotsNearestTo(b2));
    }

    @Test
    void usesItsOwnTimeZoneForDates() {
        assertEquals(LocalDate.of(2027, 1, 1), lot.localDate(Instant.parse("2026-12-31T22:30:00Z")));
    }
}
