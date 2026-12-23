package com.dodo.payment;

import com.dodo.tariff.Money;
import com.dodo.vehicle.PlateNumber;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Unpaid amounts per plate, collected when the car next leaves. */
@Service
@Transactional
public class DebtBook {

    private final DebtRepository debts;

    public DebtBook(DebtRepository debts) {
        this.debts = debts;
    }

    public void add(Debt debt) {
        debts.save(debt);
    }

    public Money owedBy(PlateNumber plate) {
        return debts.findByPlateAndCollectedByIsNull(plate).stream()
                .map(Debt::amount)
                .reduce(Money.ZERO, Money::plus);
    }

    /** Ties everything the plate owes to a payment that includes it. */
    void collect(PlateNumber plate, Payment payment) {
        debts.findByPlateAndCollectedByIsNull(plate).forEach(debt -> debt.collectWith(payment));
    }

    void oweAgain(Payment payment) {
        debts.findByCollectedBy(payment).forEach(Debt::oweAgain);
    }
}
