package com.dodo.api;

import com.dodo.vehicle.Vehicle;
import java.util.UUID;

record VehicleView(UUID id, String plate) {

    static VehicleView of(Vehicle vehicle) {
        return new VehicleView(vehicle.id(), vehicle.plate().value());
    }
}
