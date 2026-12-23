package com.dodo.subscription;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.common.InvalidInputException;
import com.dodo.lot.ParkingLot;
import com.dodo.tariff.Money;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class SubscriptionTest {

    private static final LocalDate START = LocalDate.of(2027, 1, 15);

    private final UserAccount ana = new UserAccount("Ana", "ana@example.com", UserRole.DRIVER);
    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));

    @Test
    void coversWholeMonthsFromTheStartDate() {
        Subscription subscription = Subscription.monthly(ana, lot, START, 1);
        assertFalse(subscription.covers(START.minusDays(1)));
        assertTrue(subscription.covers(START));
        assertTrue(subscription.covers(LocalDate.of(2027, 2, 14)));
        assertFalse(subscription.covers(LocalDate.of(2027, 2, 15)));
    }

    @Test
    void needsAtLeastOneMonth() {
        assertThrows(InvalidInputException.class, () -> Subscription.monthly(ana, lot, START, 0));
    }

    @Test
    void coveredStayCostsNothing() {
        assertEquals(Money.ZERO, new SubscriptionTariff().calculate(Duration.ofDays(30)));
    }
}
