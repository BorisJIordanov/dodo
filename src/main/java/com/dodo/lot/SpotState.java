package com.dodo.lot;

/** Stored state of a spot. "Reserved" is not here: it follows from the active reservations. */
public enum SpotState {
    FREE,
    OCCUPIED,
    OUT_OF_SERVICE
}
