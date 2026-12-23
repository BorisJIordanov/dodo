package com.dodo.vehicle;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.ConflictException;
import org.junit.jupiter.api.Test;

class VehicleTest {

    private final Vehicle vehicle = new Vehicle(new PlateNumber("CB1234AB"));
    private final UserAccount ana = new UserAccount("Ana", "ana@example.com", UserRole.DRIVER);
    private final UserAccount ivan = new UserAccount("Ivan", "ivan@example.com", UserRole.DRIVER);

    @Test
    void hasNoOwnerUntilRegistered() {
        assertTrue(vehicle.owner().isEmpty());
        assertFalse(vehicle.isOwnedBy(ana));
    }

    @Test
    void cannotBeClaimedByASecondUser() {
        vehicle.registerOwner(ana);
        assertTrue(vehicle.isOwnedBy(ana));
        assertThrows(ConflictException.class, () -> vehicle.registerOwner(ivan));
    }
}
