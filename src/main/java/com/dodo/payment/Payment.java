package com.dodo.payment;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.PersistentEntity;
import com.dodo.session.ParkingSession;
import com.dodo.tariff.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** One charge or refund. The key lets the bank recognise a repeated attempt as the same operation. */
@Entity
public class Payment extends PersistentEntity {

    private UUID idempotencyKey = UUID.randomUUID();
    @Enumerated(EnumType.STRING)
    private PaymentKind kind;
    private Money amount;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "corrects_payment_id")
    private Payment refunded;
    private Instant createdAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private ParkingSession session;
    @Enumerated(EnumType.STRING)
    private PaymentStatus status = PaymentStatus.PENDING;
    private String providerRef;
    private Instant paidAt;

    protected Payment() {
    }

    private Payment(PaymentKind kind, ParkingSession session, Money amount, Payment refunded, Instant createdAt) {
        if (!amount.isPositive()) {
            throw new InvalidInputException("Payment must be above zero");
        }
        this.kind = kind;
        this.session = Objects.requireNonNull(session, "session");
        this.amount = amount;
        this.refunded = refunded;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    static Payment charge(ParkingSession session, Money amount, Instant now) {
        return new Payment(PaymentKind.CHARGE, session, amount, null, now);
    }

    static Payment refundOf(Payment charge, Money amount, Instant now) {
        if (charge.kind() != PaymentKind.CHARGE || charge.status() != PaymentStatus.SUCCEEDED) {
            throw new ConflictException("Only a successful charge can be refunded");
        }
        if (amount.compareTo(charge.amount()) > 0) {
            throw new InvalidInputException("Refund is larger than the charge");
        }
        return new Payment(PaymentKind.REFUND, charge.session(), amount, charge, now);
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
    }

    private void requirePending() {
        if (status != PaymentStatus.PENDING) {
            throw new ConflictException("Payment is already " + status);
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
