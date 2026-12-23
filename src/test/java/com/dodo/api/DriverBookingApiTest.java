package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.vehicle.UserRole;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Drivers booking for themselves. The clock starts at 2027-01-15 12:00 UTC. */
class DriverBookingApiTest extends ApiTest {

    private static final String TOMORROW = "2027-01-16T10:00:00Z";
    private static final String TOMORROW_LATER = "2027-01-16T12:00:00Z";
    private static final String IN_THREE_DAYS = "2027-01-18T10:00:00Z";
    private static final String IN_THREE_DAYS_LATER = "2027-01-18T12:00:00Z";

    private UUID lot;
    private UUID a1;
    private UUID a2;
    private UUID b1;

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia"}"""));
        UUID zoneB = addZone("B");
        UUID zoneA = addZone("A");
        b1 = addSpot(zoneB, "1", "STANDARD");
        a2 = addSpot(zoneA, "2", "STANDARD");
        a1 = addSpot(zoneA, "1", "STANDARD");
        addSpot(zoneA, "3", "EV");
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2}""");
        registerCar(driverAccount.id(), "CB1111AA");
    }

    @Test
    void givesTheFirstFreeSpotByZoneAndCode() {
        assertThat(free(TOMORROW, TOMORROW_LATER)).containsExactly("A1", "A2", "B1");
        assertThat(spotOf(book(driver, null, TOMORROW, TOMORROW_LATER))).isEqualTo("A1");
        assertThat(spotOf(book(driver, null, TOMORROW, TOMORROW_LATER))).isEqualTo("A2");
        assertThat(free(TOMORROW, TOMORROW_LATER)).containsExactly("B1");
        assertThat(free(TOMORROW_LATER, "2027-01-16T14:00:00Z")).containsExactly("A1", "A2", "B1");
    }

    @Test
    void driverPicksASpot() {
        MvcTestResult booking = book(driver, b1, TOMORROW, TOMORROW_LATER);
        assertThat(booking).hasStatus(201);
        assertThat(spotOf(booking)).isEqualTo("B1");
        assertThat(book(driver, b1, "2027-01-16T11:00:00Z", "2027-01-16T13:00:00Z")).hasStatus(409);
    }

    @Test
    void electricSpotsAreBookedOnlyWhenAskedFor() {
        MvcTestResult booking = post(driver, "/api/me/reservations", """
                {"lotId": "%s", "type": "EV", "start": "%s", "end": "%s"}"""
                .formatted(lot, TOMORROW, TOMORROW_LATER));
        assertThat(spotOf(booking)).isEqualTo("A3");
    }

    @Test
    void permanentAndBrokenSpotsCannotBeBooked() {
        post(admin, "/api/reservations/permanent", """
                {"userId": "%s", "spotId": "%s", "start": "2027-01-01T00:00:00Z", "billing": "FREE"}"""
                .formatted(accounts.create("Boss", "boss@example.com", UserRole.DRIVER, null).id(), a1));
        put(admin, "/api/spots/" + a2 + "/service", """
                {"inService": false}""");
        assertThat(free(TOMORROW, TOMORROW_LATER)).containsExactly("B1");
        assertThat(book(driver, a1, TOMORROW, TOMORROW_LATER)).hasStatus(409);
        assertThat(book(driver, a2, TOMORROW, TOMORROW_LATER)).hasStatus(409);
    }

    @Test
    void aSpotWithACarOnItComesLastWhenTheBookingIsSoon() {
        enter("CB9999XX");
        assertThat(free("2027-01-15T18:00:00Z", "2027-01-15T20:00:00Z")).containsExactly("A2", "B1", "A1");
        assertThat(free(IN_THREE_DAYS, IN_THREE_DAYS_LATER)).containsExactly("A1", "A2", "B1");
        assertThat(free("2027-01-15T12:10:00Z", "2027-01-15T14:00:00Z")).containsExactly("A2", "B1");
    }

    @Test
    void theBookedSpotWaitsForTheDriver() {
        book(driver, b1, "2027-01-15T12:00:00Z", "2027-01-15T15:00:00Z");
        assertThat(enter("CB1111AA")).isEqualTo("B1");
    }

    @Test
    void aMissedBookingFreesTheSpotAndTheLimit() {
        for (UUID spot : List.of(a1, a2, b1)) {
            assertThat(book(driver, spot, "2027-01-15T12:00:00Z", "2027-01-15T20:00:00Z")).hasStatus(201);
        }
        assertThat(book(driver, null, IN_THREE_DAYS, IN_THREE_DAYS_LATER)).hasStatus(409);
        clock.forward(Duration.ofMinutes(31));
        assertThat(book(driver, a1, "2027-01-15T13:00:00Z", "2027-01-15T14:00:00Z")).hasStatus(201);
    }

    @Test
    void refusesImpossiblePeriods() {
        assertThat(book(driver, null, TOMORROW_LATER, TOMORROW)).hasStatus(400);
        assertThat(book(driver, null, "2027-01-15T11:00:00Z", TOMORROW)).hasStatus(400);
        assertThat(book(driver, null, TOMORROW, "2027-01-23T10:01:00Z")).hasStatus(400);
        assertThat(book(driver, null, "2027-02-15T12:00:00Z", "2027-02-15T13:00:00Z")).hasStatus(400);
        assertThat(book(driver, null, "2027-01-15T11:58:00Z", TOMORROW)).hasStatus(201);
    }

    @Test
    void needsACarAndASignIn() {
        accounts.create("Petar", "petar@example.com", UserRole.DRIVER, PASSWORD);
        String petar = accounts.signIn("petar@example.com", PASSWORD).value();
        assertThat(book(petar, null, TOMORROW, TOMORROW_LATER)).hasStatus(409);
        assertThat(book(null, null, TOMORROW, TOMORROW_LATER)).hasStatus(401);
    }

    @Test
    void driversCancelOnlyTheirOwnTemporaryBookings() {
        UUID mine = idOf(book(driver, a1, TOMORROW, TOMORROW_LATER));
        accounts.create("Petar", "petar@example.com", UserRole.DRIVER, PASSWORD);
        String petar = accounts.signIn("petar@example.com", PASSWORD).value();
        assertThat(cancel(petar, mine)).hasStatus(404);
        assertThat(cancel(driver, mine)).hasStatus(200);
        assertThat(cancel(driver, mine)).hasStatus(409);
        assertThat(free(TOMORROW, TOMORROW_LATER)).contains("A1");

        UUID permanent = idOf(post(admin, "/api/reservations/permanent", """
                {"userId": "%s", "spotId": "%s", "start": "2027-01-01T00:00:00Z", "billing": "FREE"}"""
                .formatted(driverAccount.id(), a2)));
        assertThat(cancel(driver, permanent)).hasStatus(409);
    }

    @RepeatedTest(3)
    void driversWhoBookTogetherGetDifferentSpots() throws Exception {
        List<String> drivers = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            String email = "driver" + i + "@example.com";
            registerCar(accounts.create("Driver", email, UserRole.DRIVER, PASSWORD).id(), "CB200" + i + "AA");
            drivers.add(accounts.signIn(email, PASSWORD).value());
        }
        List<MvcTestResult> answers = together(drivers);
        assertThat(answers.stream().filter(answer -> answer.getResponse().getStatus() == 201).map(this::spotOf))
                .containsExactlyInAnyOrder("A1", "A2", "B1");
        assertThat(answers.stream().filter(answer -> answer.getResponse().getStatus() == 409)).hasSize(2);
    }

    @Test
    void oneDriverCannotPassTheLimitWithSimultaneousRequests() throws Exception {
        book(driver, null, IN_THREE_DAYS, IN_THREE_DAYS_LATER);
        List<MvcTestResult> answers = together(List.of(driver, driver, driver));
        assertThat(answers.stream().filter(answer -> answer.getResponse().getStatus() == 201)).hasSize(2);
    }

    private List<MvcTestResult> together(List<String> tokens) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> attempts = new ArrayList<>();
        try (ExecutorService phones = Executors.newFixedThreadPool(tokens.size())) {
            for (String token : tokens) {
                attempts.add(phones.submit(() -> {
                    start.await();
                    return book(token, null, TOMORROW, TOMORROW_LATER);
                }));
            }
            start.countDown();
        }
        List<MvcTestResult> answers = new ArrayList<>();
        for (Future<MvcTestResult> attempt : attempts) {
            answers.add(attempt.get());
        }
        return answers;
    }

    private MvcTestResult book(String token, UUID spot, String start, String end) {
        return post(token, "/api/me/reservations", """
                {"lotId": "%s", "type": "STANDARD", "spotId": %s, "start": "%s", "end": "%s"}"""
                .formatted(lot, spot == null ? null : "\"" + spot + "\"", start, end));
    }

    private MvcTestResult cancel(String token, UUID reservation) {
        return post(token, "/api/me/reservations/" + reservation + "/cancellation", null);
    }

    private List<String> free(String start, String end) {
        MvcTestResult answer = get(driver, "/api/me/bookable-spots?lotId=" + lot + "&type=STANDARD&start=" + start
                + "&end=" + end);
        assertThat(answer).hasStatus(200);
        return StreamSupport.stream(bodyOf(answer).spliterator(), false)
                .map(spot -> spot.get("zone").asString() + spot.get("code").asString())
                .toList();
    }

    private String spotOf(MvcTestResult booking) {
        return bodyOf(booking).get("zone").asString() + bodyOf(booking).get("spot").asString();
    }

    private String enter(String plate) {
        MvcTestResult entry = post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "%s", "spotType": "STANDARD"}""".formatted(plate));
        return bodyOf(entry).get("zone").asString() + bodyOf(entry).get("spot").asString();
    }

    private void registerCar(UUID owner, String plate) {
        post(operator, "/api/users/" + owner + "/vehicles", """
                {"plate": "%s"}""".formatted(plate));
    }

    private UUID addZone(String name) {
        return idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "%s"}""".formatted(name)));
    }

    private UUID addSpot(UUID zone, String code, String type) {
        return idOf(post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "%s", "type": "%s"}""".formatted(code, type)));
    }
}
