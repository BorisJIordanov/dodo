package com.dodo.payment;

import com.dodo.common.InvalidInputException;
import com.dodo.common.PersistentEntity;
import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;
import java.util.Optional;

/** An unpaid amount of one plate. It is owed until a payment collects it. */
@Entity
public class Debt extends PersistentEntity {

    @Column(name = "plate_number")
    private PlateNumber plate;
    private Money amount;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "correction_id")
    private ExitCorrection correction;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "collected_by_payment_id")
    private Payment collectedBy;

    protected Debt() {
    }

    /** @param correction the mix-up that caused the debt, or null if it has another reason */
    public Debt(PlateNumber plate, Money amount, ExitCorrection correction) {
        if (!amount.isPositive()) {
            throw new InvalidInputException("Debt must be above zero");
        }
        this.plate = Objects.requireNonNull(plate, "plate");
        this.amount = amount;
        this.correction = correction;
    }

    void collectWith(Payment payment) {
        collectedBy = Objects.requireNonNull(payment, "payment");
    }

    /** The payment failed or belonged to another car, so the amount is owed again. */
    void oweAgain() {
        collectedBy = null;
    }

    public PlateNumber plate() {
        return plate;
    }

    public Money amount() {
        return amount;
    }

    public Optional<ExitCorrection> correction() {
        return Optional.ofNullable(correction);
    }

    public Optional<Payment> collectedBy() {
        return Optional.ofNullable(collectedBy);
    }
}
