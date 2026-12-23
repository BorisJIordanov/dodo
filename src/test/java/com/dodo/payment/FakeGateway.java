package com.dodo.payment;

import com.dodo.tariff.Money;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** A bank that remembers keys, and can be told to decline or to lose its answer. */
public class FakeGateway implements PaymentGateway {

    public final Map<UUID, Money> charged = new HashMap<>();
    public final Map<UUID, Money> refunded = new HashMap<>();
    public boolean declines;
    public boolean losesAnswer;

    @Override
    public Optional<String> charge(UUID key, Money amount) {
        if (declines) {
            return Optional.empty();
        }
        charged.put(key, amount);
        answer();
        return Optional.of("charge-" + key);
    }

    @Override
    public String refund(UUID key, String chargeRef, Money amount) {
        refunded.put(key, amount);
        answer();
        return "refund-" + key;
    }

    private void answer() {
        if (losesAnswer) {
            throw new PaymentOutcomeUnknownException("No answer from the bank");
        }
    }
}
