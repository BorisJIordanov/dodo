package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Sets up a lot and runs it through the API only. */
class ParkingApiTest extends ApiTest {

    private UUID lot;
    private UUID zone;
    private UUID spot1;
    private UUID spot2;

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia"}"""));
        zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        spot1 = addSpot("1");
        spot2 = addSpot("2");
        assertThat(post(admin, tariffPath(), """
                {"name": "Hourly", "type": "HOURLY", "rate": 2.00}""")).hasStatus(201);
    }

    @Test
    void carEntersPaysAndLeaves() {
        MvcTestResult entry = enter("CB 1234 AB");
        assertThat(entry).hasStatus(201);
        JsonNode session = bodyOf(entry);
        assertThat(session.get("plate").asString()).isEqualTo("CB1234AB");
        assertThat(session.get("spotId").asString()).isEqualTo(spot1.toString());
        assertThat(stateOf(0)).isEqualTo("OCCUPIED");
        assertThat(barrier.entries()).isEqualTo(1);

        clock.forward(Duration.ofMinutes(90));
        assertThat(exitResult("CB1234AB")).isEqualTo("LEFT");
        JsonNode closed = bodyOf(get(operator, "/api/sessions/" + session.get("id").asString()));
        assertThat(closed.get("status").asString()).isEqualTo("CLOSED");
        assertThat(closed.get("amount").decimalValue()).isEqualByComparingTo("4.00");
        assertThat(stateOf(0)).isEqualTo("FREE");
        assertThat(bodyOf(get(operator, "/api/lots/" + lot + "/sessions"))).isEmpty();
        assertThat(bodyOf(get(operator, "/api/sessions?plate=CB1234AB"))).hasSize(1);
    }

    @Test
    void refusesADuplicateEntryAndAFullLot() {
        enter("CB1111AA");
        assertThat(enter("CB1111AA")).hasStatus(409);
        enter("CB2222BB");
        MvcTestResult full = enter("CB3333CC");
        assertThat(full).hasStatus(409);
        assertThat(bodyOf(full).get("detail").asString()).isEqualTo("There is no free spot");
    }

    @Test
    void declinedCardAndSilentBank() {
        enter("CB1111AA");
        gateway.declines = true;
        assertThat(exitResult("CB1111AA")).isEqualTo("PAYMENT_DECLINED");
        gateway.declines = false;
        gateway.losesAnswer = true;
        assertThat(exit("CB1111AA")).hasStatus(502);
        gateway.losesAnswer = false;
        assertThat(exitResult("CB1111AA")).isEqualTo("LEFT");
        assertThat(gateway.charged).hasSize(1);
    }

    @Test
    void operatorIdentifiesACarTheCameraCannot() {
        UUID session = idOf(enter("CB1111AA"));
        assertThat(exitResult("XX9999ZZ")).isEqualTo("OPERATOR_NEEDED");
        assertThat(bodyOf(post(operator, "/api/sessions/" + session + "/exit", null)).get("result").asString())
                .isEqualTo("LEFT");
    }

    @Test
    void uncertainExitWaitsForASpotCheck() {
        UUID session = idOf(enter("CB1111AA"));
        assertThat(exitResult("C81111AA")).isEqualTo("LEFT");
        assertThat(bodyOf(get(operator, "/api/lots/" + lot + "/spot-checks"))).hasSize(1);
        assertThat(stateOf(0)).isEqualTo("OCCUPIED");
        assertThat(post(operator, "/api/sessions/" + session + "/spot-check", null)).hasStatus(200);
        assertThat(stateOf(0)).isEqualTo("FREE");
        assertThat(bodyOf(get(operator, "/api/lots/" + lot + "/spot-checks"))).isEmpty();
    }

    @Test
    void settlesAMixUpWithARefund() {
        UUID charged = idOf(enter("CB1288AB"));
        clock.forward(Duration.ofHours(3));
        UUID actual = idOf(enter("CB1234AB"));
        clock.forward(Duration.ofHours(1));
        exit("CB1298AB");

        MvcTestResult correction = post(operator, "/api/corrections", """
                {"chargedSessionId": "%s", "actualSessionId": "%s"}""".formatted(charged, actual));
        assertThat(correction).hasStatus(201);
        assertThat(bodyOf(correction).get("refundAmount").decimalValue()).isEqualByComparingTo("6.00");
        assertThat(bodyOf(get(operator, "/api/corrections"))).hasSize(1);
        MvcTestResult refund = post(operator, "/api/corrections/" + idOf(correction) + "/refund", null);
        assertThat(bodyOf(refund).get("status").asString()).isEqualTo("RESOLVED");
        assertThat(bodyOf(get(operator, "/api/corrections"))).isEmpty();
    }

    @Test
    void movesASessionToTheSpotTheCarIsOn() {
        UUID session = idOf(enter("CB1111AA"));
        MvcTestResult moved = put(operator, "/api/sessions/" + session + "/spot", """
                {"spotId": "%s"}""".formatted(spot2));
        assertThat(moved).hasStatus(200);
        assertThat(bodyOf(moved).get("session").get("spot").asString()).isEqualTo("2");
        assertThat(stateOf(0)).isEqualTo("FREE");
        assertThat(stateOf(1)).isEqualTo("OCCUPIED");
    }

    @Test
    void spotOutOfServiceIsNotGivenAway() {
        assertThat(put(admin, "/api/spots/" + spot1 + "/service", """
                {"inService": false}""")).hasStatus(200);
        assertThat(bodyOf(enter("CB1111AA")).get("spot").asString()).isEqualTo("2");
    }

    @Test
    void priceChangeAppliesToLaterCarsOnly() {
        assertThat(post(admin, tariffPath() + "/changes", """
                {"validFrom": "2027-01-15T13:00:00Z", "rate": 5}""")).hasStatus(201);
        assertThat(bodyOf(get(operator, tariffPath())).get("prices")).hasSize(2);
        UUID before = idOf(enter("CB1111AA"));
        clock.forward(Duration.ofHours(1));
        UUID after = idOf(enter("CB2222BB"));
        clock.forward(Duration.ofHours(1));
        exit("CB1111AA");
        exit("CB2222BB");
        assertThat(amountOf(before)).isEqualTo("4.00");
        assertThat(amountOf(after)).isEqualTo("5.00");
        assertThat(post(admin, tariffPath() + "/changes", """
                {"validFrom": "2027-01-15T13:30:00Z", "rate": 1}""")).hasStatus(400);
    }

    @Test
    void rejectsBadInputAndUnknownIds() {
        assertThat(enter(" - ")).hasStatus(400);
        assertThat(post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "CB1111AA", "spotType": "PLANE"}""")).hasStatus(400);
        assertThat(post(admin, "/api/lots", """
                {"name": "X", "timeZone": "Mars/Base"}""")).hasStatus(400);
        assertThat(get(operator, "/api/lots/" + UUID.randomUUID())).hasStatus(404);
        assertThat(get(operator, "/api/lots/not-an-id")).hasStatus(400);
        assertThat(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}""")).hasStatus(409);
    }

    @Test
    void driversCannotRunTheLotAndOperatorsCannotChangeIt() {
        assertThat(get(driver, "/api/lots")).hasStatus(403);
        assertThat(post(driver, "/api/lots/" + lot + "/entries", """
                {"plate": "CB1111AA", "spotType": "STANDARD"}""")).hasStatus(403);
        String[][] adminOnly = {
                {"POST", "/api/lots", "{\"name\": \"B\", \"timeZone\": \"UTC\"}"},
                {"POST", "/api/lots/" + lot + "/zones", "{\"name\": \"B\"}"},
                {"POST", "/api/zones/" + zone + "/spots", "{\"code\": \"9\", \"type\": \"EV\"}"},
                {"PUT", "/api/spots/" + spot1 + "/service", "{\"inService\": false}"},
                {"POST", tariffPath(), "{\"name\": \"X\", \"type\": \"DAILY\", \"rate\": 1}"},
                {"POST", tariffPath() + "/changes", "{\"validFrom\": \"2028-01-01T00:00:00Z\", \"rate\": 1}"},
        };
        for (String[] request : adminOnly) {
            assertThat(call(operator, HttpMethod.valueOf(request[0]), request[1], request[2]))
                    .as(request[0] + " " + request[1])
                    .hasStatus(403);
        }
    }

    private UUID addSpot(String code) {
        return idOf(post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "%s", "type": "STANDARD"}""".formatted(code)));
    }

    private MvcTestResult enter(String plate) {
        return post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "%s", "spotType": "STANDARD"}""".formatted(plate));
    }

    private MvcTestResult exit(String plate) {
        return post(operator, "/api/lots/" + lot + "/exits", """
                {"plate": "%s"}""".formatted(plate));
    }

    private String exitResult(String plate) {
        return bodyOf(exit(plate)).get("result").asString();
    }

    private String stateOf(int spotIndex) {
        return bodyOf(get(operator, "/api/lots/" + lot))
                .get("zones").get(0).get("spots").get(spotIndex).get("state").asString();
    }

    private String amountOf(UUID session) {
        return bodyOf(get(operator, "/api/sessions/" + session)).get("amount").decimalValue()
                .setScale(2).toPlainString();
    }

    private String tariffPath() {
        return "/api/lots/" + lot + "/tariff";
    }
}
