package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.vehicle.UserRole;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** What the car asks for. The clock starts at 2027-01-15 12:00 UTC. */
class CarScreenApiTest extends ApiTest {

    private UUID lot;

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia", "address": "Example 1"}"""));
        UUID zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        for (int code = 1; code <= 4; code++) {
            post(admin, "/api/zones/" + zone + "/spots", """
                    {"code": "%d", "type": "STANDARD"}""".formatted(code));
        }
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2}""");
    }

    @Test
    void showsTheLotsWithTheirPlace() {
        assertThat(screen().get("lots").get(0).get("location").isNull()).isTrue();
        assertThat(locate(admin, "42.5", "23.25")).hasStatus(200);
        post(admin, "/api/lots", """
                {"name": "Without a price", "timeZone": "Europe/Sofia"}""");

        JsonNode lots = screen().get("lots");
        assertThat(lots.size()).isEqualTo(1);
        assertThat(lots.get(0).get("standard").get("free").asInt()).isEqualTo(4);
        assertThat(lots.get(0).get("location").get("latitude").asDouble()).isEqualTo(42.5);
        assertThat(lots.get(0).get("location").get("longitude").asDouble()).isEqualTo(23.25);
    }

    @Test
    void onlyAdministratorsSayWhereALotIs() {
        assertThat(locate(operator, "42.5", "23.25")).hasStatus(403);
        assertThat(locate(admin, "90.1", "23.25")).hasStatus(400);
        assertThat(locate(admin, "null", "23.25")).hasStatus(400);
    }

    @Test
    void saysWhyTheDriverCannotBook() {
        assertThat(screen().get("obstacle").asString()).isEqualTo("NO_CAR");
        registerCar();
        assertThat(screen().get("obstacle").isNull()).isTrue();
        for (int i = 0; i < 3; i++) {
            assertThat(bookNow()).hasStatus(201);
        }
        assertThat(screen().get("obstacle").asString()).isEqualTo("LIMIT_REACHED");
    }

    @Test
    void showsABookingWhileItsSpotIsKept() {
        registerCar();
        bookNow();
        JsonNode booking = screen().get("bookings").get(0);
        assertThat(booking.get("spot").asString()).isEqualTo("1");
        assertThat(booking.get("heldFrom").asString()).isEqualTo("2027-01-15T11:45:00Z");
        assertThat(booking.get("heldUntil").asString()).isEqualTo("2027-01-15T12:30:00Z");
        clock.forward(Duration.ofMinutes(30));
        assertThat(screen().get("bookings").size()).isZero();
    }

    @Test
    void showsTheCarOnlyWhileItIsInside() {
        registerCar();
        bookNow();
        post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "CB1111AA", "spotType": "STANDARD"}""");
        JsonNode inside = screen();
        assertThat(inside.get("bookings").size()).isZero();
        assertThat(inside.get("parked").get(0).get("spot").asString()).isEqualTo("1");
        post(operator, "/api/lots/" + lot + "/exits", """
                {"plate": "CB1111AA"}""");
        assertThat(screen().get("parked").size()).isZero();
    }

    @Test
    void showsNothingOfOtherDrivers() {
        registerCar();
        bookNow();
        accounts.create("Petar", "petar@example.com", UserRole.DRIVER, PASSWORD);
        JsonNode other = bodyOf(get(accounts.signIn("petar@example.com", PASSWORD).value(), "/api/me/car-screen"));
        assertThat(other.get("bookings").size()).isZero();
        assertThat(other.get("parked").size()).isZero();
        assertThat(get(null, "/api/me/car-screen")).hasStatus(401);
    }

    private JsonNode screen() {
        MvcTestResult answer = get(driver, "/api/me/car-screen");
        assertThat(answer).hasStatus(200);
        return bodyOf(answer);
    }

    private MvcTestResult locate(String token, String latitude, String longitude) {
        return put(token, "/api/lots/" + lot + "/location", """
                {"latitude": %s, "longitude": %s}""".formatted(latitude, longitude));
    }

    private MvcTestResult bookNow() {
        return post(driver, "/api/me/reservations", """
                {"lotId": "%s", "type": "STANDARD", "start": "2027-01-15T12:00:00Z", "end": "2027-01-15T14:00:00Z"}"""
                .formatted(lot));
    }

    private void registerCar() {
        post(operator, "/api/users/" + driverAccount.id() + "/vehicles", """
                {"plate": "CB1111AA"}""");
    }
}
