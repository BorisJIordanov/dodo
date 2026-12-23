package com.dodo.subscription;

import com.dodo.vehicle.UserAccount;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** All subscriptions of a lot. A user has at most one at a time. */
public final class SubscriptionBook {

    private final List<Subscription> subscriptions = new ArrayList<>();

    public void add(Subscription subscription) {
        if (subscriptions.stream().anyMatch(subscription::overlaps)) {
            throw new IllegalStateException("User already has a subscription for that period");
        }
        subscriptions.add(subscription);
    }

    public boolean hasActive(UserAccount user, LocalDate day) {
        return subscriptions.stream()
                .anyMatch(subscription -> subscription.user().equals(user) && subscription.covers(day));
    }
}
