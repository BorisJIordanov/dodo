package com.dodo.payment;

import com.dodo.session.ParkingSession;
import com.dodo.tariff.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** One charge or refund. The key lets the bank recognise a repeated attempt as the same operation. */
public final class Payment {

    private final UUID idempotencyKey = UUID.randomUUID();
    private final PaymentKind kind;
    private final Money amount;
    private final Payment refunded;
    private final Instant createdAt;
    private ParkingSession session;
    private Money collectedDebt;
    private PaymentStatus status = PaymentStatus.PENDING;
    private String providerRef;
    private Instant paidAt;

    private Payment(PaymentKind kind, ParkingSession session, Money amount, Money collectedDebt,
            Payment refunded, Instant createdAt) {
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Payment must be above zero");
        }
        this.kind = kind;
        this.session = Objects.requireNonNull(session, "session");
        this.amount = amount;
        this.collectedDebt = collectedDebt;
        this.refunded = refunded;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    /** @param collectedDebt the part of the amount that settles an old debt of the vehicle */
    static Payment charge(ParkingSession session, Money amount, Money collectedDebt, Instant now) {
        return new Payment(PaymentKind.CHARGE, session, amount, collectedDebt, null, now);
    }

    static Payment refundOf(Payment charge, Money amount, Instant now) {
        if (charge.kind != PaymentKind.CHARGE || charge.status != PaymentStatus.SUCCEEDED) {
            throw new IllegalStateException("Only a successful charge can be refunded");
        }
        if (amount.compareTo(charge.amount) > 0) {
            throw new IllegalArgumentException("Refund is larger than the charge");
        }
        return new Payment(PaymentKind.REFUND, charge.session, amount, Money.ZERO, charge, now);
    }

    void succeed(String newProviderRef, Instant now) {
        requirePending();
        providerRef = Objects.requireNonNull(newProviderRef, "providerRef");
        paidAt = now;
        status = PaymentStatus.SUCCEEDED;
    }

    void fail() {
        requirePending();
        status = PaymentStatus.FAILED;
    }

    /** Assigns a mistaken charge to the session of the car that really paid it. */
    void transferTo(ParkingSession actualSession) {
        session = Objects.requireNonNull(actualSession, "actualSession");
        collectedDebt = Money.ZERO;
    }

    private void requirePending() {
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException("Payment is already " + status);
        }
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public PaymentKind kind() {
        return kind;
    }

    public PaymentStatus status() {
        return status;
    }

    public ParkingSession session() {
        return session;
    }

    public Money amount() {
        return amount;
    }

    public Money collectedDebt() {
        return collectedDebt;
    }

    public Optional<Payment> refunded() {
        return Optional.ofNullable(refunded);
    }

    /** The bank's reference. Card details are never stored. */
    public Optional<String> providerRef() {
        return Optional.ofNullable(providerRef);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Optional<Instant> paidAt() {
        return Optional.ofNullable(paidAt);
    }
}
