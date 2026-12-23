package com.dodo.lot;

import com.dodo.vehicle.Vehicle;

/** A claim that keeps a spot for certain vehicles only. */
public interface SpotHold {

    boolean isHeldBy(Vehicle vehicle);
}
