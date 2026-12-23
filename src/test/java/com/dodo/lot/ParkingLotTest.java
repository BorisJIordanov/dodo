package com.dodo.lot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.common.ConflictException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ParkingLotTest {

    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));

    @Test
    void rejectsDuplicateZoneNamesAndSpotCodes() {
        Zone zone = lot.addZone("A");
        zone.addSpot("1", SpotType.STANDARD);
        assertThrows(ConflictException.class, () -> lot.addZone("A"));
        assertThrows(ConflictException.class, () -> zone.addSpot("1", SpotType.EV));
    }

    @Test
    void usesItsOwnTimeZoneForDates() {
        assertEquals(LocalDate.of(2027, 1, 1), lot.localDate(Instant.parse("2026-12-31T22:30:00Z")));
    }
}
