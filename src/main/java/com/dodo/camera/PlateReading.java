package com.dodo.camera;

import com.dodo.vehicle.PlateNumber;
import java.util.Objects;

/** @param confidence how sure the reader is, from 0 to 100 */
public record PlateReading(PlateNumber plate, int confidence) {

    public PlateReading {
        Objects.requireNonNull(plate, "plate");
    }
}
