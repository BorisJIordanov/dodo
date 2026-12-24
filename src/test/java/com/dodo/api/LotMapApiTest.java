package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** The lot from above, and the spots nearest to the entrance. */
class LotMapApiTest extends ApiTest {

    private UUID lot;
    private UUID zone;
    private UUID spot1;
    private UUID spot2;
    private UUID spot3;

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia"}"""));
        zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        spot1 = addSpot("1");
        spot2 = addSpot("2");
        spot3 = addSpot("3");
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2}""");
    }

    @Test
    void isASchemeUntilSomebodyArrangesIt() {
        JsonNode map = seenBy(driver);
        assertThat(map.get("arranged").asBoolean()).isFalse();
        assertThat(map.get("entrance").isNull()).isTrue();
        assertThat(cells(map)).containsExactly("1:0,0", "2:0,1", "3:0,2");
    }

    @Test
    void showsTheArrangement() {
        assertThat(arrange(admin, place(spot1, 5, 5), place(spot3, 0, 1))).hasStatus(200);
        JsonNode map = seenBy(driver);
        assertThat(map.get("arranged").asBoolean()).isTrue();
        assertThat(map.get("entrance").get("row").asInt()).isZero();
        assertThat(cells(map)).containsExactly("1:5,5", "2:null,null", "3:0,1");
    }

    @Test
    void carsAndBookingsGetTheSpotNearestToTheEntrance() {
        arrange(admin, place(spot1, 5, 5), place(spot2, 0, 2), place(spot3, 0, 1));
        post(operator, "/api/users/" + driverAccount.id() + "/vehicles", """
                {"plate": "CB1111AA"}""");
        MvcTestResult booking = post(driver, "/api/me/reservations", """
                {"lotId": "%s", "type": "STANDARD", "start": "2027-01-15T12:00:00Z", "end": "2027-01-15T14:00:00Z"}"""
                .formatted(lot));
        assertThat(bodyOf(booking).get("spot").asString()).isEqualTo("3");
        assertThat(spotOfEntry("CB9999XX")).isEqualTo("2");
        assertThat(spotOfEntry("CB8888XX")).isEqualTo("1");
    }

    @Test
    void aSpotThatIsNotOnTheMapIsGivenLast() {
        arrange(admin, place(spot3, 9, 9), place(spot2, 0, 1));
        assertThat(List.of(spotOfEntry("CB1000XX"), spotOfEntry("CB2000XX"), spotOfEntry("CB3000XX")))
                .containsExactly("2", "3", "1");
    }

    @Test
    void marksTakenReservedAndClosedSpots() {
        spotOfEntry("CB9999XX");
        post(admin, "/api/reservations/permanent", """
                {"userId": "%s", "spotId": "%s", "start": "2027-01-01T00:00:00Z", "billing": "FREE"}"""
                .formatted(driverAccount.id(), spot2));
        put(admin, "/api/spots/" + spot3 + "/service", """
                {"inService": false}""");
        MvcTestResult answer = get(driver, "/api/lots/" + lot + "/map");
        assertThat(StreamSupport.stream(bodyOf(answer).get("spots").spliterator(), false)
                .map(spot -> spot.get("state").asString()))
                .containsExactly("OCCUPIED", "RESERVED", "OUT_OF_SERVICE");
        assertThat(answer).bodyText().doesNotContain("9999", "Ana", "ana@");
    }

    @Test
    void aVisitorWithoutAnAccountSeesTheirSpotUntilTheyLeave() {
        MvcTestResult entry = post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "CB9999XX", "spotType": "STANDARD"}""");
        String visit = "/api/public/visits/" + idOf(entry);
        MvcTestResult seen = get(null, visit);
        assertThat(seen).hasStatus(200);
        assertThat(bodyOf(seen).get("session").get("spotId").asString()).isEqualTo(spot1.toString());
        assertThat(cells(bodyOf(seen).get("map"))).hasSize(3);
        assertThat(seen).bodyText().doesNotContain("CB9999XX");

        post(operator, "/api/lots/" + lot + "/exits", """
                {"plate": "CB9999XX"}""");
        assertThat(get(null, visit)).hasStatus(404);
        assertThat(get(null, "/api/public/visits/" + UUID.randomUUID())).hasStatus(404);
    }

    @Test
    void refusesImpossibleMaps() {
        assertThat(arrange(admin, place(spot1, 1, 1), place(spot2, 1, 1))).hasStatus(400);
        assertThat(arrange(admin, place(spot1, 0, 0))).hasStatus(400);
        assertThat(arrange(admin, place(spot1, 1, 1), place(spot1, 1, 2))).hasStatus(400);
        assertThat(arrange(admin, place(UUID.randomUUID(), 1, 1))).hasStatus(400);
        assertThat(arrange(admin, place(spot1, -1, 1))).hasStatus(400);
        assertThat(arrange(admin, place(spot1, 1, 40))).hasStatus(400);
        assertThat(seenBy(admin).get("arranged").asBoolean()).isFalse();
    }

    @Test
    void onlyAdministratorsArrangeAndOnlySignedInPeopleLook() {
        assertThat(arrange(driver, place(spot1, 1, 1))).hasStatus(403);
        assertThat(arrange(operator, place(spot1, 1, 1))).hasStatus(403);
        assertThat(get(null, "/api/lots/" + lot + "/map")).hasStatus(401);
        assertThat(get(driver, "/api/lots/" + lot)).hasStatus(403);
        assertThat(get(driver, "/api/lots/" + UUID.randomUUID() + "/map")).hasStatus(404);
    }

    private JsonNode seenBy(String token) {
        return bodyOf(get(token, "/api/lots/" + lot + "/map"));
    }

    private static List<String> cells(JsonNode map) {
        return StreamSupport.stream(map.get("spots").spliterator(), false)
                .map(spot -> spot.get("code").asString() + ":" + spot.get("row") + "," + spot.get("column"))
                .toList();
    }

    /** The entrance is always in the upper left corner. */
    private MvcTestResult arrange(String token, String... places) {
        return put(token, "/api/lots/" + lot + "/map", """
                {"entrance": {"row": 0, "column": 0}, "spots": [%s]}""".formatted(String.join(",", places)));
    }

    private static String place(UUID spot, int row, int column) {
        return """
                {"id": "%s", "row": %d, "column": %d}""".formatted(spot, row, column);
    }

    private UUID addSpot(String code) {
        return idOf(post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "%s", "type": "STANDARD"}""".formatted(code)));
    }

    private String spotOfEntry(String plate) {
        return bodyOf(post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "%s", "spotType": "STANDARD"}""".formatted(plate))).get("spot").asString();
    }
}
