package com.dodo.payment;

import com.dodo.tariff.Money;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A bank that remembers keys, and can be told to decline or to lose its answer. */
public class FakeGateway implements PaymentGateway {

    public final Map<UUID, Money> charged = new ConcurrentHashMap<>();
    public final Map<UUID, Money> refunded = new ConcurrentHashMap<>();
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

    public void reset() {
        charged.clear();
        refunded.clear();
        declines = false;
        losesAnswer = false;
    }

    private void answer() {
        if (losesAnswer) {
            throw new PaymentOutcomeUnknownException("No answer from the bank");
        }
    }
}
