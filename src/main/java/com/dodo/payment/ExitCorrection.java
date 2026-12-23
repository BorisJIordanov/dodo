package com.dodo.payment;

import com.dodo.session.ParkingSession;
import java.util.Optional;

/** A mix-up at the exit: one car left on the session of another. */
public final class ExitCorrection {

    private final ParkingSession chargedSession;
    private final ParkingSession actualSession;
    private final Payment refund;

    ExitCorrection(ParkingSession chargedSession, ParkingSession actualSession, Payment refund) {
        this.chargedSession = chargedSession;
        this.actualSession = actualSession;
        this.refund = refund;
    }

    /** Resolved once there is nothing left to return to the driver. */
    public boolean isResolved() {
        return refund == null || refund.status() == PaymentStatus.SUCCEEDED;
    }

    /** The session closed by mistake, now open again. */
    public ParkingSession chargedSession() {
        return chargedSession;
    }

    /** The session of the car that really left. */
    public ParkingSession actualSession() {
        return actualSession;
    }

    public Optional<Payment> refund() {
        return Optional.ofNullable(refund);
    }
}
