package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** What people see before they sign in. */
class WebsiteApiTest extends ApiTest {

    private UUID lot;

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia", "clientId": "secret-client", "address": "1 Main St"}"""));
        UUID zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        addSpot(zone, "1", "STANDARD");
        addSpot(zone, "2", "STANDARD");
        addSpot(zone, "3", "EV");
    }

    @Test
    void showsFreeSpotsAndPricesToEverybody() {
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2.00}""");
        post(admin, "/api/lots/" + lot + "/tariff/changes", """
                {"validFrom": "%s", "rate": 3.00}""".formatted(clock.instant().plus(Duration.ofDays(2))));
        post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "CB1234AB", "spotType": "STANDARD"}""");

        MvcTestResult result = get(null, "/api/public/lots");
        assertThat(result).hasStatus(200).doesNotContainHeader("X-Dodo-Instance");
        assertThat(bodyOf(result).get("currency").asString()).isEqualTo("EUR");
        JsonNode center = bodyOf(result).get("lots").get(0);
        assertThat(center.get("standard").get("free").asInt()).isEqualTo(1);
        assertThat(center.get("standard").get("total").asInt()).isEqualTo(2);
        assertThat(center.get("ev").get("free").asInt()).isEqualTo(1);
        assertThat(center.get("price").get("rate").decimalValue()).isEqualByComparingTo("2");
        assertThat(center.get("price").get("nextChange").get("rate").decimalValue()).isEqualByComparingTo("3");
        assertThat(result).bodyText().doesNotContain("CB1234AB", "secret-client");
    }

    @Test
    void lotWithoutATariffHasNoPrice() {
        assertThat(bodyOf(get(null, "/api/public/lots")).get("lots").get(0).get("price").isNull()).isTrue();
    }

    @Test
    void pagesAreOpenButOnlyRunOurOwnScripts() {
        MvcTestResult logo = get(null, "/brand/logo.svg");
        assertThat(logo).hasStatus(200);
        assertThat(logo.getResponse().getHeader("Content-Security-Policy")).startsWith("default-src 'self'");
        assertThat(get(null, "/")).hasStatus(200);
        assertThat(get(null, "/console/index.html")).hasStatus(200);
        assertThat(get(null, "/anything-else")).hasStatus(401);
    }

    private void addSpot(UUID zone, String code, String type) {
        assertThat(post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "%s", "type": "%s"}""".formatted(code, type))).hasStatus(201);
    }
}
