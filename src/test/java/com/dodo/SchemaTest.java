package com.dodo;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** The database itself refuses records that contradict each other. */
class SchemaTest extends PostgresTest {

    private final UUID user = UUID.randomUUID();
    private final UUID lot = UUID.randomUUID();
    private final UUID spot1 = UUID.randomUUID();
    private final UUID spot2 = UUID.randomUUID();
    private final UUID car1 = UUID.randomUUID();
    private final UUID car2 = UUID.randomUUID();
    private final UUID tariffVersion = UUID.randomUUID();

    @BeforeEach
    void createALot() {
        UUID zone = UUID.randomUUID();
        UUID tariff = UUID.randomUUID();
        jdbc.update("INSERT INTO user_account VALUES (?, 0, 'Ana', 'ana@example.com', 'DRIVER')", user);
        jdbc.update("INSERT INTO parking_lot VALUES (?, 0, 'Center', NULL, NULL, 'Europe/Sofia')", lot);
        jdbc.update("INSERT INTO zone VALUES (?, 0, ?, 'A')", zone, lot);
        jdbc.update("INSERT INTO parking_spot VALUES (?, 0, ?, '1', 'STANDARD', 'FREE')", spot1, zone);
        jdbc.update("INSERT INTO parking_spot VALUES (?, 0, ?, '2', 'STANDARD', 'FREE')", spot2, zone);
        jdbc.update("INSERT INTO vehicle VALUES (?, 0, 'CB1111AA', NULL)", car1);
        jdbc.update("INSERT INTO vehicle VALUES (?, 0, 'CB2222BB', NULL)", car2);
        jdbc.update("INSERT INTO tariff VALUES (?, 0, ?, 'Hourly', 'HOURLY')", tariff, lot);
        jdbc.update("INSERT INTO tariff_version VALUES (?, 0, ?, '2027-01-01Z', 2)", tariffVersion, tariff);
    }

    @Test
    void spotAndVehicleHaveOneOpenSessionEach() {
        openSession(car1, spot1);
        assertRefused(() -> openSession(car2, spot1));
        assertRefused(() -> openSession(car1, spot2));
        jdbc.update("UPDATE parking_session SET status = 'CLOSED', exit_time = '2027-01-15 11:00Z'");
        assertDoesNotThrow(() -> openSession(car1, spot1));
    }

    @Test
    void reservationsOfASpotDoNotOverlap() {
        booking(spot1, "2027-01-15 10:00Z", "2027-01-15 12:00Z");
        assertRefused(() -> booking(spot1, "2027-01-15 11:00Z", "2027-01-15 13:00Z"));
        assertDoesNotThrow(() -> booking(spot1, "2027-01-15 12:00Z", "2027-01-15 13:00Z"));
        assertDoesNotThrow(() -> booking(spot2, "2027-01-15 11:00Z", "2027-01-15 13:00Z"));
    }

    @Test
    void permanentReservationBlocksEverythingAfterIt() {
        jdbc.update("INSERT INTO reservation VALUES (?, 0, 'PERMANENT', ?, ?, '2027-01-01Z', NULL, 'FREE', 'ACTIVE')",
                UUID.randomUUID(), user, spot1);
        assertRefused(() -> booking(spot1, "2040-01-15 10:00Z", "2040-01-15 12:00Z"));
    }

    @Test
    void sessionIsChargedOnce() {
        UUID session = openSession(car1, spot1);
        charge(session, "FAILED");
        charge(session, "PENDING");
        assertRefused(() -> charge(session, "PENDING"));
    }

    @Test
    void userHasOneSubscriptionAtATime() {
        subscription("2027-01-01", "2027-02-01");
        assertRefused(() -> subscription("2027-01-31", "2027-02-28"));
        assertDoesNotThrow(() -> subscription("2027-02-01", "2027-03-01"));
    }

    private UUID openSession(UUID car, UUID spot) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO parking_session VALUES "
                + "(?, 0, ?, ?, ?, 'NORMAL', NULL, 'ACTIVE', '2027-01-15 10:00Z', NULL, NULL, false)",
                id, car, spot, tariffVersion);
        return id;
    }

    private void booking(UUID spot, String start, String end) {
        jdbc.update("INSERT INTO reservation VALUES "
                + "(?, 0, 'TEMPORARY', ?, ?, ?::timestamptz, ?::timestamptz, NULL, 'ACTIVE')",
                UUID.randomUUID(), user, spot, start, end);
    }

    private void charge(UUID session, String status) {
        jdbc.update("INSERT INTO payment VALUES (?, 0, ?, NULL, 'CHARGE', ?, 2, ?, NULL, now(), NULL)",
                UUID.randomUUID(), session, status, UUID.randomUUID());
    }

    private void subscription(String start, String end) {
        jdbc.update("INSERT INTO subscription VALUES (?, 0, ?, ?, ?::date, ?::date)",
                UUID.randomUUID(), user, lot, start, end);
    }

    private static void assertRefused(Runnable insert) {
        assertThrows(DataIntegrityViolationException.class, insert::run);
    }
}
