package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.vehicle.UserRole;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Users, cars, reservations and subscriptions. The clock starts at 2027-01-15 12:00 UTC. */
class CustomerApiTest extends ApiTest {

    private UUID lot;
    private UUID spot1;
    private UUID spot2;
    private UUID ana;

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia"}"""));
        UUID zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        spot1 = addSpot(zone, "1");
        spot2 = addSpot(zone, "2");
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2}""");
        ana = driverAccount.id();
    }

    @Test
    void operatorCreatesDriversAndOnlyAdministratorsCreateStaff() {
        MvcTestResult created = post(operator, "/api/users", user("Boris", "Boris@Example.com", "DRIVER"));
        assertThat(created).hasStatus(201);
        assertThat(bodyOf(created).get("canSignIn").asBoolean()).isFalse();
        assertThat(bodyOf(get(operator, "/api/users?email=boris@example.com")).get(0).get("id").asString())
                .isEqualTo(idOf(created).toString());
        assertThat(bodyOf(get(operator, "/api/users?email=nobody@example.com"))).isEmpty();
        assertThat(get(operator, "/api/users/" + idOf(created))).hasStatus(200);

        assertThat(post(operator, "/api/users", user("X", "x@example.com", "OPERATOR"))).hasStatus(403);
        assertThat(post(operator, "/api/users", user("X", "x@example.com", "ADMIN"))).hasStatus(403);
        assertThat(post(admin, "/api/users", user("X", "x@example.com", "OPERATOR"))).hasStatus(201);
        assertThat(post(admin, "/api/users", user("X", "X@example.com", "DRIVER"))).hasStatus(409);
        assertThat(post(admin, "/api/users", user("X", "no-at-sign", "DRIVER"))).hasStatus(400);
        assertThat(post(operator, "/api/users", """
                {"name": "X", "email": "y@example.com"}""")).hasStatus(400);
    }

    @Test
    void carHasOneOwner() {
        assertThat(registerCar(ana, "CB 1111 AA")).hasStatus(201);
        assertThat(registerCar(ana, "CB1111AA")).hasStatus(201);
        assertThat(bodyOf(get(operator, "/api/users/" + ana + "/vehicles"))).hasSize(1);
        UUID other = accounts.create("Petar", "petar@example.com", UserRole.DRIVER, null).id();
        assertThat(registerCar(other, "CB1111AA")).hasStatus(409);
        assertThat(registerCar(UUID.randomUUID(), "CB2222BB")).hasStatus(404);
    }

    @Test
    void bookedSpotWaitsForItsCustomer() {
        registerCar(ana, "CB1111AA");
        MvcTestResult booking = book(spot1, "2027-01-15T12:10:00Z", "2027-01-15T15:00:00Z");
        assertThat(booking).hasStatus(201);
        assertThat(bodyOf(booking).get("lot").asString()).isEqualTo("Center");
        assertThat(spotOfEntry("CB9999XX")).isEqualTo("2");
        assertThat(spotOfEntry("CB1111AA")).isEqualTo("1");
        assertThat(bodyOf(get(driver, "/api/me/reservations")).get(0).get("status").asString()).isEqualTo("USED");
    }

    @Test
    void refusesImpossibleBookings() {
        assertThat(book(spot1, "2027-01-16T10:00:00Z", "2027-01-16T12:00:00Z")).hasStatus(201);
        assertThat(book(spot1, "2027-01-16T11:00:00Z", "2027-01-16T13:00:00Z")).hasStatus(409);
        assertThat(book(spot1, "2027-01-14T11:00:00Z", "2027-01-16T09:00:00Z")).hasStatus(400);
        assertThat(book(spot1, "2027-01-17T11:00:00Z", "2027-01-17T10:00:00Z")).hasStatus(400);
        put(admin, "/api/spots/" + spot2 + "/service", """
                {"inService": false}""");
        assertThat(book(spot2, "2027-01-16T10:00:00Z", "2027-01-16T12:00:00Z")).hasStatus(409);
    }

    @Test
    void cancelledBookingFreesTheSpot() {
        UUID booking = idOf(book(spot1, "2027-01-16T10:00:00Z", "2027-01-16T12:00:00Z"));
        assertThat(bodyOf(get(operator, "/api/lots/" + lot + "/reservations"))).hasSize(1);
        assertThat(cancel(operator, booking)).hasStatus(200);
        assertThat(cancel(operator, booking)).hasStatus(409);
        assertThat(bodyOf(get(operator, "/api/lots/" + lot + "/reservations"))).isEmpty();
        assertThat(book(spot1, "2027-01-16T10:00:00Z", "2027-01-16T12:00:00Z")).hasStatus(201);
    }

    @Test
    void onlyAdministratorsHandlePermanentSpots() {
        assertThat(permanent(operator, "FREE")).hasStatus(403);
        MvcTestResult given = permanent(admin, "FREE");
        assertThat(given).hasStatus(201);
        assertThat(bodyOf(given).get("kind").asString()).isEqualTo("PERMANENT");
        JsonNode firstSpot = bodyOf(get(operator, "/api/lots/" + lot))
                .get("zones").get(0).get("spots").get(0);
        assertThat(firstSpot.get("reserved").asBoolean()).isTrue();
        assertThat(cancel(operator, idOf(given))).hasStatus(403);
        assertThat(cancel(admin, idOf(given))).hasStatus(200);
    }

    @Test
    void subscriberParksWithoutPaying() {
        registerCar(ana, "CB1111AA");
        assertThat(subscribe("2027-01-01", 1)).hasStatus(201);
        assertThat(subscribe("2027-01-31", 1)).hasStatus(409);
        assertThat(subscribe("2027-02-01", 1)).hasStatus(201);
        assertThat(subscribe("2027-06-01", 0)).hasStatus(400);

        spotOfEntry("CB1111AA");
        clock.forward(Duration.ofHours(5));
        assertThat(post(operator, "/api/lots/" + lot + "/exits", """
                {"plate": "CB1111AA"}""")).hasStatus(200);
        assertThat(gateway.charged).isEmpty();
        assertThat(bodyOf(get(driver, "/api/me/subscriptions"))).hasSize(2);
    }

    @Test
    void driversSeeOnlyTheirOwnParking() {
        registerCar(ana, "CB1111AA");
        spotOfEntry("CB1111AA");
        spotOfEntry("CB2222BB");
        JsonNode mine = bodyOf(get(driver, "/api/me/sessions"));
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("plate").asString()).isEqualTo("CB1111AA");
        assertThat(mine.get(0).get("lot").asString()).isEqualTo("Center");
        assertThat(bodyOf(get(driver, "/api/me/vehicles"))).hasSize(1);

        accounts.create("Petar", "petar@example.com", UserRole.DRIVER, PASSWORD);
        String petar = accounts.signIn("petar@example.com", PASSWORD).value();
        for (String path : new String[] {"vehicles", "sessions", "reservations", "subscriptions"}) {
            assertThat(bodyOf(get(petar, "/api/me/" + path))).as(path).isEmpty();
            assertThat(get(null, "/api/me/" + path)).as(path).hasStatus(401);
        }
    }

    @Test
    void driverSeesTheCostGrowUntilTheCarLeaves() {
        registerCar(ana, "CB1111AA");
        spotOfEntry("CB1111AA");
        clock.forward(Duration.ofMinutes(90));
        JsonNode parked = bodyOf(get(driver, "/api/me/sessions")).get(0);
        assertThat(parked.get("costSoFar").decimalValue()).isEqualByComparingTo("4");
        assertThat(parked.get("amount").isNull()).isTrue();

        post(operator, "/api/lots/" + lot + "/exits", """
                {"plate": "CB1111AA"}""");
        JsonNode left = bodyOf(get(driver, "/api/me/sessions")).get(0);
        assertThat(left.get("costSoFar").isNull()).isTrue();
        assertThat(left.get("amount").decimalValue()).isEqualByComparingTo("4");
    }

    @Test
    void driversCannotUseTheStaffEndpoints() {
        assertThat(get(driver, "/api/users/" + ana)).hasStatus(403);
        assertThat(get(driver, "/api/users?email=ana@example.com")).hasStatus(403);
        assertThat(get(driver, "/api/lots/" + lot + "/reservations")).hasStatus(403);
        assertThat(post(driver, "/api/users", user("X", "x@example.com", "DRIVER"))).hasStatus(403);
        assertThat(post(driver, "/api/users/" + ana + "/vehicles", """
                {"plate": "CB1111AA"}""")).hasStatus(403);
        assertThat(cancel(driver, UUID.randomUUID())).hasStatus(403);
        assertThat(permanent(driver, "FREE")).hasStatus(403);
        assertThat(post(driver, "/api/reservations/temporary", "{}")).hasStatus(403);
        assertThat(post(driver, "/api/subscriptions", "{}")).hasStatus(403);
    }

    private UUID addSpot(UUID zone, String code) {
        return idOf(post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "%s", "type": "STANDARD"}""".formatted(code)));
    }

    private static String user(String name, String email, String role) {
        return """
                {"name": "%s", "email": "%s", "role": "%s"}""".formatted(name, email, role);
    }

    private MvcTestResult registerCar(UUID owner, String plate) {
        return post(operator, "/api/users/" + owner + "/vehicles", """
                {"plate": "%s"}""".formatted(plate));
    }

    private MvcTestResult book(UUID spot, String start, String end) {
        return post(operator, "/api/reservations/temporary", """
                {"userId": "%s", "spotId": "%s", "start": "%s", "end": "%s"}""".formatted(ana, spot, start, end));
    }

    private MvcTestResult permanent(String token, String billing) {
        return post(token, "/api/reservations/permanent", """
                {"userId": "%s", "spotId": "%s", "start": "2027-01-01T00:00:00Z", "billing": "%s"}"""
                .formatted(ana, spot1, billing));
    }

    private MvcTestResult cancel(String token, UUID reservation) {
        return post(token, "/api/reservations/" + reservation + "/cancellation", null);
    }

    private MvcTestResult subscribe(String start, int months) {
        return post(operator, "/api/subscriptions", """
                {"userId": "%s", "lotId": "%s", "start": "%s", "months": %d}""".formatted(ana, lot, start, months));
    }

    private String spotOfEntry(String plate) {
        return bodyOf(post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "%s", "spotType": "STANDARD"}""".formatted(plate))).get("spot").asString();
    }
}
