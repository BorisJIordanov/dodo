package com.dodo.tariff;

import com.dodo.common.PersistentEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.Objects;

/** A price that applies from its start date. It is never edited. */
@Entity
public class TariffVersion extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tariff_id")
    private TariffPlan plan;
    private Instant validFrom;
    private Money rate;

    protected TariffVersion() {
    }

    TariffVersion(TariffPlan plan, Instant validFrom, Money rate) {
        this.plan = Objects.requireNonNull(plan, "plan");
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        this.rate = Tariff.requireNotNegative(rate);
    }

    public Tariff tariff() {
        return plan.type().withRate(rate);
    }

    public Instant validFrom() {
        return validFrom;
    }

    public Money rate() {
        return rate;
    }
}
