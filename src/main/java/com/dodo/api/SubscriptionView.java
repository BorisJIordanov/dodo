package com.dodo.api;

import com.dodo.subscription.Subscription;
import java.time.LocalDate;
import java.util.UUID;

/** @param end the first day the subscription no longer covers */
record SubscriptionView(UUID id, UUID userId, UUID lotId, String lot, LocalDate start, LocalDate end) {

    /** Must be called inside a transaction. */
    static SubscriptionView of(Subscription subscription) {
        return new SubscriptionView(subscription.id(), subscription.user().id(), subscription.lot().id(),
                subscription.lot().name(), subscription.start(), subscription.end());
    }
}
