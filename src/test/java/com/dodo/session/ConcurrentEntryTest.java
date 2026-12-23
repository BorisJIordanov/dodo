package com.dodo.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.dodo.reservation.PermanentBilling;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;

/** Several cars arrive at the same moment, each in its own transaction. */
class ConcurrentEntryTest extends ParkingFixture {

    @RepeatedTest(5)
    void neverGivesOneSpotToTwoCars() throws Exception {
        List<PlateNumber> cars = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            cars.add(car("CB100" + i + "AA"));
        }
        List<ParkingSession> inside = enterTogether(cars);
        assertEquals(3, inside.size());
        assertEquals(3, inside.stream().map(session -> session.spot().id()).distinct().count());
        assertEquals(3, sessions.findOpen(lot).size());
    }

    @RepeatedTest(5)
    void coversOnlyOneOfTwoCarsOfTheSameOwner() throws Exception {
        UserAccount boss = user("boss");
        givePermanentSpot(boss, spot1, PermanentBilling.FREE);
        List<ParkingSession> inside = enterTogether(List.of(carOf(boss, "CB1111AA"), carOf(boss, "CB2222BB")));
        assertEquals(2, inside.size());
        assertEquals(1, inside.stream().filter(ParkingSession::isCovered).count());
    }

    /** @return the sessions of the cars that found a spot */
    private List<ParkingSession> enterTogether(List<PlateNumber> cars) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ParkingSession>> attempts = new ArrayList<>();
        try (ExecutorService gates = Executors.newFixedThreadPool(cars.size())) {
            for (PlateNumber plate : cars) {
                attempts.add(gates.submit(() -> {
                    start.await();
                    return enter(plate, NOON);
                }));
            }
            start.countDown();
        }
        List<ParkingSession> inside = new ArrayList<>();
        for (Future<ParkingSession> attempt : attempts) {
            try {
                inside.add(attempt.get());
            } catch (ExecutionException refused) {
                assertInstanceOf(NoFreeSpotException.class, refused.getCause());
            }
        }
        return inside;
    }
}
