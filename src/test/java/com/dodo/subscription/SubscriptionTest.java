package com.dodo.subscription;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dodo.tariff.Money;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SubscriptionTest {

    private static final LocalDate START = LocalDate.of(2027, 1, 15);

    private final UserAccount ana = new UserAccount("Ana", "ana@example.com", UserRole.DRIVER);
    private final UserAccount ivan = new UserAccount("Ivan", "ivan@example.com", UserRole.DRIVER);
    private final SubscriptionBook book = new SubscriptionBook();

    @Test
    void coversWholeMonthsFromTheStartDate() {
        book.add(Subscription.monthly(ana, START, 1));
        assertFalse(book.hasActive(ana, START.minusDays(1)));
        assertTrue(book.hasActive(ana, START));
        assertTrue(book.hasActive(ana, LocalDate.of(2027, 2, 14)));
        assertFalse(book.hasActive(ana, LocalDate.of(2027, 2, 15)));
        assertFalse(book.hasActive(ivan, START));
    }

    @Test
    void canBeRenewedButNotDoubled() {
        book.add(Subscription.monthly(ana, START, 1));
        assertThrows(IllegalStateException.class,
                () -> book.add(Subscription.monthly(ana, START.plusDays(10), 1)));
        book.add(Subscription.monthly(ana, START.plusMonths(1), 1));
        book.add(Subscription.monthly(ivan, START, 1));
    }

    @Test
    void needsAtLeastOneMonth() {
        assertThrows(IllegalArgumentException.class, () -> Subscription.monthly(ana, START, 0));
    }

    @Test
    void coveredStayCostsNothing() {
        assertEquals(Money.ZERO, new SubscriptionTariff().calculate(Duration.ofDays(30)));
    }
}
