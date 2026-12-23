package com.dodo.payment;

import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import java.util.ArrayList;
import java.util.List;

/** Unpaid amounts per plate, collected when the car next leaves. */
public final class DebtBook {

    private final List<Debt> debts = new ArrayList<>();

    public void add(Debt debt) {
        debts.add(debt);
    }

    public Money owedBy(PlateNumber plate) {
        return owed(plate).stream().map(Debt::amount).reduce(Money.ZERO, Money::plus);
    }

    /** Ties everything the plate owes to a payment that includes it. */
    void collect(PlateNumber plate, Payment payment) {
        owed(plate).forEach(debt -> debt.collectWith(payment));
    }

    void oweAgain(Payment payment) {
        debts.stream()
                .filter(debt -> debt.collectedBy().filter(payment::equals).isPresent())
                .forEach(Debt::oweAgain);
    }

    private List<Debt> owed(PlateNumber plate) {
        return debts.stream()
                .filter(debt -> debt.plate().equals(plate) && debt.collectedBy().isEmpty())
                .toList();
    }
}
