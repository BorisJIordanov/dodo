package com.dodo.tariff;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.PersistentEntity;
import com.dodo.lot.ParkingLot;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** The prices of a lot over time. */
@Entity
@Table(name = "tariff")
public class TariffPlan extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;
    private String name;
    @Enumerated(EnumType.STRING)
    private TariffType type;
    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL)
    private List<TariffVersion> versions = new ArrayList<>();

    protected TariffPlan() {
    }

    public TariffPlan(ParkingLot lot, String name, TariffType type, Instant validFrom, Money rate) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.name = Objects.requireNonNull(name, "name");
        this.type = Objects.requireNonNull(type, "type");
        versions.add(new TariffVersion(this, validFrom, rate));
    }

    /** Announces a price change. It may start now or later, never in the past. */
    public void scheduleChange(Instant validFrom, Money rate, Instant now) {
        if (validFrom.isBefore(now)) {
            throw new InvalidInputException("A price change cannot start in the past");
        }
        if (versions.stream().anyMatch(version -> version.validFrom().equals(validFrom))) {
            throw new ConflictException(name + " already has a version starting at " + validFrom);
        }
        versions.add(new TariffVersion(this, validFrom, rate));
    }

    public TariffVersion versionAt(Instant moment) {
        return versions.stream()
                .filter(version -> !version.validFrom().isAfter(moment))
                .max(Comparator.comparing(TariffVersion::validFrom))
                .orElseThrow(() -> new ConflictException(name + " has no price at " + moment));
    }

    /** Every price, oldest first. */
    public List<TariffVersion> versions() {
        return versions.stream().sorted(Comparator.comparing(TariffVersion::validFrom)).toList();
    }

    public ParkingLot lot() {
        return lot;
    }

    public String name() {
        return name;
    }

    public TariffType type() {
        return type;
    }
}
