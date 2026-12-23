package com.dodo.session;

import java.util.concurrent.atomic.AtomicInteger;

/** Counts how often each barrier opened. */
public class CountingBarrier implements BarrierController {

    private final AtomicInteger entries = new AtomicInteger();
    private final AtomicInteger exits = new AtomicInteger();

    @Override
    public void openEntry() {
        entries.incrementAndGet();
    }

    @Override
    public void openExit() {
        exits.incrementAndGet();
    }

    public int entries() {
        return entries.get();
    }

    public int exits() {
        return exits.get();
    }

    public void reset() {
        entries.set(0);
        exits.set(0);
    }
}
