package com.dodo.demo;

import com.dodo.payment.PaymentGateway;
import com.dodo.tariff.Money;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Accepts every payment without moving money. Exists only in the demo profile. */
@Component
@Profile("demo")
class SimulatedBank implements PaymentGateway {

    private static final Logger LOG = LoggerFactory.getLogger(SimulatedBank.class);

    @Override
    public Optional<String> charge(UUID idempotencyKey, Money amount) {
        LOG.info("Simulated charge of {}", amount.amount());
        return Optional.of("demo-charge-" + idempotencyKey);
    }

    @Override
    public String refund(UUID idempotencyKey, String chargeRef, Money amount) {
        LOG.info("Simulated refund of {}", amount.amount());
        return "demo-refund-" + idempotencyKey;
    }
}
