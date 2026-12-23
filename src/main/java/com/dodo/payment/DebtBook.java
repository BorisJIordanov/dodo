package com.dodo.payment;

import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import java.util.HashMap;
import java.util.Map;

/** Unpaid amounts per plate, collected when the car next leaves. */
public final class DebtBook {

    private final Map<PlateNumber, Money> debts = new HashMap<>();

    public Money owedBy(PlateNumber plate) {
        return debts.getOrDefault(plate, Money.ZERO);
    }

    public void add(PlateNumber plate, Money amount) {
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Debt must be above zero");
        }
        debts.merge(plate, amount, Money::plus);
    }

    void settle(PlateNumber plate, Money amount) {
        Money left = owedBy(plate).minus(amount);
        if (left.isNegative()) {
            throw new IllegalArgumentException("Vehicle " + plate + " owes less than that");
        }
        debts.put(plate, left);
    }
}
