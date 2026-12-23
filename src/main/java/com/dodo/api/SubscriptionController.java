package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.subscription.Subscription;
import com.dodo.subscription.SubscriptionRepository;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Records subscriptions that a customer has bought from an operator. */
@RestController
@RequestMapping("/api/subscriptions")
class SubscriptionController {

    private final SubscriptionRepository subscriptions;
    private final UserAccountRepository users;
    private final ParkingLotRepository lots;

    SubscriptionController(SubscriptionRepository subscriptions, UserAccountRepository users,
            ParkingLotRepository lots) {
        this.subscriptions = subscriptions;
        this.users = users;
        this.lots = lots;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public SubscriptionView create(@Valid @RequestBody NewSubscription request) {
        UserAccount user = users.findById(request.userId())
                .orElseThrow(() -> new NotFoundException("User", request.userId()));
        ParkingLot lot = lots.findById(request.lotId())
                .orElseThrow(() -> new NotFoundException("Parking lot", request.lotId()));
        Subscription subscription = Subscription.monthly(user, lot, request.start(), request.months());
        // The database refuses a second subscription for the same days.
        return SubscriptionView.of(subscriptions.saveAndFlush(subscription));
    }

    record NewSubscription(@NotNull UUID userId, @NotNull UUID lotId, @NotNull LocalDate start,
            @Min(1) @Max(60) int months) {
    }
}
