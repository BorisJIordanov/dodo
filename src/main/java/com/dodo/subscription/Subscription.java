package com.dodo.subscription;

import com.dodo.vehicle.UserAccount;
import java.time.LocalDate;
import java.util.Objects;

/** A subscription bought for whole months. The end date is the first day it no longer covers. */
public record Subscription(UserAccount user, LocalDate start, LocalDate end) {

    public Subscription {
        Objects.requireNonNull(user, "user");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Subscription must end after it starts");
        }
    }

    public static Subscription monthly(UserAccount user, LocalDate start, int months) {
        return new Subscription(user, start, start.plusMonths(months));
    }

    public boolean covers(LocalDate day) {
        return !day.isBefore(start) && day.isBefore(end);
    }

    boolean overlaps(Subscription other) {
        return user.equals(other.user) && start.isBefore(other.end) && other.start.isBefore(end);
    }
}
