package com.dodo.subscription;

import com.dodo.common.PersistentEntity;
import com.dodo.lot.ParkingLot;
import com.dodo.vehicle.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.LocalDate;
import java.util.Objects;

/** A subscription for one lot, bought for whole months. The end date is the first day it no longer covers. */
@Entity
public class Subscription extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserAccount user;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;
    @Column(name = "start_date")
    private LocalDate start;
    @Column(name = "end_date")
    private LocalDate end;

    protected Subscription() {
    }

    private Subscription(UserAccount user, ParkingLot lot, LocalDate start, LocalDate end) {
        this.user = Objects.requireNonNull(user, "user");
        this.lot = Objects.requireNonNull(lot, "lot");
        this.start = Objects.requireNonNull(start, "start");
        this.end = Objects.requireNonNull(end, "end");
    }

    public static Subscription monthly(UserAccount user, ParkingLot lot, LocalDate start, int months) {
        if (months < 1) {
            throw new IllegalArgumentException("Subscription needs at least one month");
        }
        return new Subscription(user, lot, start, start.plusMonths(months));
    }

    public boolean covers(LocalDate day) {
        return !day.isBefore(start) && day.isBefore(end);
    }

    boolean overlaps(Subscription other) {
        return user.equals(other.user()) && lot.equals(other.lot())
                && start.isBefore(other.end()) && other.start().isBefore(end);
    }

    public UserAccount user() {
        return user;
    }

    public ParkingLot lot() {
        return lot;
    }

    public LocalDate start() {
        return start;
    }

    public LocalDate end() {
        return end;
    }
}
