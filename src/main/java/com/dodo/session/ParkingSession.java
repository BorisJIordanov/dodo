package com.dodo.session;

import com.dodo.common.ConflictException;
import com.dodo.common.PersistentEntity;
import com.dodo.lot.ParkingSpot;
import com.dodo.subscription.SubscriptionTariff;
import com.dodo.tariff.Money;
import com.dodo.tariff.PenaltyTariff;
import com.dodo.tariff.Tariff;
import com.dodo.tariff.TariffVersion;
import com.dodo.vehicle.Vehicle;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * One stay, from entry to exit. It keeps the tariff that was valid at entry.
 * The spot stays taken until the car has paid and left.
 */
@Entity
public class ParkingSession extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private Vehicle vehicle;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "spot_id")
    private ParkingSpot spot;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tariff_version_id")
    private TariffVersion tariffVersion;
    @Enumerated(EnumType.STRING)
    private SessionPricing pricing;
    private BigDecimal penaltyMultiplier;
    private Instant entryTime;
    @Enumerated(EnumType.STRING)
    private SessionStatus status = SessionStatus.ACTIVE;
    @Column(name = "total_amount")
    private Money amountDue;
    private Instant exitTime;
    private boolean spotCheckPending;

    protected ParkingSession() {
    }

    /**
     * @param spot    a spot that is already occupied by this vehicle
     * @param covered whether a subscription or a free permanent spot pays for the stay
     */
    public ParkingSession(Vehicle vehicle, ParkingSpot spot, TariffVersion tariffVersion, boolean covered,
            Instant entryTime) {
        this.vehicle = Objects.requireNonNull(vehicle, "vehicle");
        this.spot = Objects.requireNonNull(spot, "spot");
        this.tariffVersion = Objects.requireNonNull(tariffVersion, "tariffVersion");
        this.pricing = covered ? SessionPricing.COVERED : SessionPricing.NORMAL;
        this.entryTime = Objects.requireNonNull(entryTime, "entryTime");
    }

    /** Works out the price. May be repeated after a declined payment. */
    public Money requestExit(Instant now) {
        requireStillInside();
        amountDue = costAt(now);
        status = SessionStatus.AWAITING_PAYMENT;
        return amountDue;
    }

    /** What the stay would cost if the car left at this moment, without debts from earlier stays. */
    public Money costAt(Instant now) {
        return tariff().calculate(Duration.between(entryTime, now));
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
            throw new ConflictException("No spot check is pending");
        }
        spotCheckPending = false;
        spot.release();
    }

    /** Undoes an exit that was really made by another car. The original entry time stays. */
    public void reopen() {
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

    void applyPenalty(BigDecimal multiplier) {
        requireStillInside();
        pricing = SessionPricing.PENALTY;
        penaltyMultiplier = multiplier;
    }

    public boolean isOpen() {
        return status != SessionStatus.CLOSED;
    }

    /** Whether a subscription or a free permanent spot pays for this stay. */
    public boolean isCovered() {
        return pricing == SessionPricing.COVERED;
    }

    public Vehicle vehicle() {
        return vehicle;
    }

    public ParkingSpot spot() {
        return spot;
    }

    public Tariff tariff() {
        return switch (pricing) {
            case NORMAL -> tariffVersion.tariff();
            case COVERED -> new SubscriptionTariff();
            case PENALTY -> new PenaltyTariff(tariffVersion.tariff(), penaltyMultiplier);
        };
    }

    public SessionPricing pricing() {
        return pricing;
    }

    public boolean isSpotCheckPending() {
        return spotCheckPending;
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
            throw new ConflictException("Session is " + status);
        }
    }

    private void requireStatus(SessionStatus required) {
        if (status != required) {
            throw new ConflictException("Session is " + status + ", expected " + required);
        }
    }
}
