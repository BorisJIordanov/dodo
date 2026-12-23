package com.dodo.payment;

import com.dodo.tariff.Money;
import java.util.Optional;
import java.util.UUID;

/**
 * The bank or payment provider. Repeating a call with the same key must not move money twice.
 * Both methods throw {@link PaymentOutcomeUnknownException} when no clear answer arrives.
 */
public interface PaymentGateway {

    /** @return the provider's reference, or empty when the card is declined */
    Optional<String> charge(UUID idempotencyKey, Money amount);

    /** @return the provider's reference for the refund */
    String refund(UUID idempotencyKey, String chargeRef, Money amount);
}
