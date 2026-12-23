package com.dodo.lot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.common.ConflictException;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.Vehicle;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ParkingSpotTest {

    private final ParkingSpot spot = new ParkingLot("Center", ZoneId.of("Europe/Sofia")).addZone("A").addSpot("1", SpotType.STANDARD);
    private final Vehicle holder = new Vehicle(new PlateNumber("CB1111AA"));
    private final Vehicle stranger = new Vehicle(new PlateNumber("CB2222BB"));
    private final Optional<SpotHold> hold = Optional.of(holder::equals);

    @Test
    void goesFromFreeToOccupiedAndBack() {
        spot.occupy(stranger, Optional.empty());
        assertEquals(SpotState.OCCUPIED, spot.state());
        spot.release();
        assertEquals(SpotState.FREE, spot.state());
    }

    @Test
    void cannotBeOccupiedTwice() {
        spot.occupy(stranger, Optional.empty());
        assertThrows(ConflictException.class, () -> spot.occupy(holder, Optional.empty()));
    }

    @Test
    void reservedSpotAcceptsItsHolder() {
        spot.occupy(holder, hold);
        assertEquals(SpotState.OCCUPIED, spot.state());
    }

    @Test
    void reservedSpotRefusesOtherVehicles() {
        assertThrows(ConflictException.class, () -> spot.occupy(stranger, hold));
        assertEquals(SpotState.FREE, spot.state());
    }

    @Test
    void operatorCanRecordAStrangerWhoIsAlreadyThere() {
        spot.occupyDespiteHold();
        assertEquals(SpotState.OCCUPIED, spot.state());
    }

    @Test
    void outOfServiceSpotCannotBeOccupiedOrReleased() {
        spot.takeOutOfService();
        assertThrows(ConflictException.class, () -> spot.occupy(stranger, Optional.empty()));
        assertThrows(ConflictException.class, spot::release);
        spot.returnToService();
        assertEquals(SpotState.FREE, spot.state());
    }

    @Test
    void occupiedSpotCannotGoOutOfService() {
        spot.occupy(stranger, Optional.empty());
        assertThrows(ConflictException.class, spot::takeOutOfService);
    }
}
