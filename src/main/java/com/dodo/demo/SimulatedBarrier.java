package com.dodo.demo;

import com.dodo.session.BarrierController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Writes to the log instead of moving a barrier. Exists only in the demo profile. */
@Component
@Profile("demo")
class SimulatedBarrier implements BarrierController {

    private static final Logger LOG = LoggerFactory.getLogger(SimulatedBarrier.class);

    @Override
    public void openEntry() {
        LOG.info("Entry barrier opened");
    }

    @Override
    public void openExit() {
        LOG.info("Exit barrier opened");
    }
}
