package com.dodo.lot;

/** Locking that Spring Data cannot express with an annotation. */
interface SpotLocks {

    /**
     * Waits until no other transaction is changing these spots, then reloads them, so their state
     * is current. Always locks in the same order, so two transactions cannot block each other.
     */
    void lock(ParkingSpot... spots);
}
