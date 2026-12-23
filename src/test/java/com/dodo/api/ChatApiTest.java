package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The chat as visitors use it on an installation without a key. */
class ChatApiTest extends ApiTest {

    /** The limit counts per minute and outlives a test, so every test gets a minute of its own. */
    private static int testsSoFar;

    @BeforeEach
    void setUpALotWithACarInside() {
        clock.forward(Duration.ofMinutes(++testsSoFar));
        UUID lot = idOf(post(admin, "/api/lots", """
                {"name": "Център", "timeZone": "Europe/Sofia"}"""));
        UUID zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "1", "type": "STANDARD"}""");
        post(admin, "/api/zones/" + zone + "/spots", """
                {"code": "2", "type": "STANDARD"}""");
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2.00}""");
        post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "CB1234AB", "spotType": "STANDARD"}""");
    }

    @Test
    void answersFromTheLotsAsTheyAreNow() {
        assertThat(answerTo("Има ли свободни места?")).contains("Център", "1 от 2");
        assertThat(answerTo("Колко струва един час?")).contains("2,00", "€", "на започнат час");
        assertThat(answerTo("Мога ли да си запазя място?")).contains("15 минути");
        assertThat(answerTo("Какво ще е времето утре?")).startsWith("На това не мога");
    }

    @Test
    void neverTellsAboutACar() {
        assertThat(answerTo("Къде е кола CB1234AB?")).contains("не виждам коли").doesNotContain("CB1234AB");
    }

    @Test
    void refusesBrokenConversations() {
        assertThat(ask("""
                {"messages": []}""")).hasStatus(400);
        assertThat(ask("""
                {"messages": [{"from": "DODO", "text": "Здравей"}]}""")).hasStatus(400);
        assertThat(ask(conversation("a".repeat(1501)))).hasStatus(400);
        String line = """
                {"from": "VISITOR", "text": "?"}""";
        assertThat(ask("{\"messages\": [" + String.join(",", Collections.nCopies(16, line)) + "]}")).hasStatus(400);
    }

    @Test
    void slowsDownWhoeverAsksTooMuch() {
        for (int i = 0; i < 8; i++) {
            assertThat(ask(conversation("Здравей"))).hasStatus(200);
        }
        assertThat(ask(conversation("Здравей"))).hasStatus(429);
        clock.forward(Duration.ofMinutes(1));
        assertThat(ask(conversation("Здравей"))).hasStatus(200);
        testsSoFar++;
    }

    private String answerTo(String question) {
        MvcTestResult result = ask(conversation(question));
        assertThat(result).hasStatus(200);
        assertThat(bodyOf(result).get("prepared").asBoolean()).isTrue();
        return bodyOf(result).get("text").asString();
    }

    private MvcTestResult ask(String body) {
        return post(null, "/api/public/chat", body);
    }

    private static String conversation(String question) {
        return """
                {"messages": [{"from": "VISITOR", "text": "%s"}]}""".formatted(question);
    }
}
