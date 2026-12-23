package com.dodo.payment;

/** The provider did not answer, so the money may or may not have moved. */
public final class PaymentOutcomeUnknownException extends RuntimeException {

    public PaymentOutcomeUnknownException(String message) {
        super(message);
    }
}
