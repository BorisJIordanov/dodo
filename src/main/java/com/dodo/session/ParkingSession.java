package com.dodo.session;

import com.dodo.lot.ParkingSpot;
import com.dodo.subscription.SubscriptionTariff;
import com.dodo.tariff.Money;
import com.dodo.tariff.PenaltyTariff;
import com.dodo.tariff.Tariff;
import com.dodo.vehicle.Vehicle;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * One stay, from entry to exit. It keeps the tariff that was valid at entry.
 * The spot stays taken until the car has paid and left.
 */
public final class ParkingSession {

    private final Vehicle vehicle;
    private final Instant entryTime;
    private ParkingSpot spot;
    private Tariff tariff;
    private SessionStatus status = SessionStatus.ACTIVE;
    private Money amountDue;
    private Instant exitTime;
    private boolean spotCheckPending;

    /** @param spot a spot that is already occupied by this vehicle */
    public ParkingSession(Vehicle vehicle, ParkingSpot spot, Tariff tariff, Instant entryTime) {
        this.vehicle = Objects.requireNonNull(vehicle, "vehicle");
        this.spot = Objects.requireNonNull(spot, "spot");
        this.tariff = Objects.requireNonNull(tariff, "tariff");
        this.entryTime = Objects.requireNonNull(entryTime, "entryTime");
    }

    /** Works out the price. May be repeated after a declined payment. */
    public Money requestExit(Instant now) {
        requireStillInside();
        amountDue = tariff.calculate(Duration.between(entryTime, now));
        status = SessionStatus.AWAITING_PAYMENT;
        return amountDue;
    }

    public void markPaid() {
        requireStatus(SessionStatus.AWAITING_PAYMENT);
        status = SessionStatus.PAID;
    }

    /** Ends the stay once the car is let out. */
    public void close(Instant now, SpotRelease release) {
        requireStatus(SessionStatus.PAID);
        status = SessionStatus.CLOSED;
        exitTime = now;
        if (release == SpotRelease.IMMEDIATELY) {
            spot.release();
        } else {
            spotCheckPending = true;
        }
    }

    /** An operator has seen that the spot is empty. */
    public void confirmSpotEmpty() {
        if (!spotCheckPending) {
            throw new IllegalStateException("No spot check is pending");
        }
        spotCheckPending = false;
        spot.release();
    }

    /** Undoes an exit that was really made by another car. The original entry time stays. */
    void reopen() {
        requireStatus(SessionStatus.CLOSED);
        if (spotCheckPending) {
            spotCheckPending = false;
        } else {
            spot.occupyDespiteHold();
        }
        status = SessionStatus.ACTIVE;
        exitTime = null;
        amountDue = null;
    }

    /** Records that the car is really standing on another spot. */
    void moveTo(ParkingSpot actualSpot) {
        requireStillInside();
        actualSpot.occupyDespiteHold();
        spot.release();
        spot = actualSpot;
    }

    void applyPenalty(PenaltyTariff penalty) {
        requireStillInside();
        tariff = penalty;
    }

    public boolean isOpen() {
        return status != SessionStatus.CLOSED;
    }

    /** Whether a subscription or a free permanent spot pays for this stay. */
    public boolean isCovered() {
        return tariff instanceof SubscriptionTariff;
    }

    public Vehicle vehicle() {
        return vehicle;
    }

    public ParkingSpot spot() {
        return spot;
    }

    public Tariff tariff() {
        return tariff;
    }

    public Instant entryTime() {
        return entryTime;
    }

    public Optional<Instant> exitTime() {
        return Optional.ofNullable(exitTime);
    }

    public Optional<Money> amountDue() {
        return Optional.ofNullable(amountDue);
    }

    public SessionStatus status() {
        return status;
    }

    private void requireStillInside() {
        if (status != SessionStatus.ACTIVE && status != SessionStatus.AWAITING_PAYMENT) {
            throw new IllegalStateException("Session is " + status);
        }
    }

    private void requireStatus(SessionStatus required) {
        if (status != required) {
            throw new IllegalStateException("Session is " + status + ", expected " + required);
        }
    }
}
