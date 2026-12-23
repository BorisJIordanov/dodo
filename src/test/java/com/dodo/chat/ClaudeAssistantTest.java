package com.dodo.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.dodo.chat.ChatMessage.Author;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Talks to a stand-in for the Claude API, so it needs no key and costs nothing. */
class ClaudeAssistantTest {

    private static final String LOTS = "- Център. Свободни: 3 от 10 обикновени места.";

    private HttpServer api;
    private Assistant assistant;
    private String received;
    private int status = 200;
    private String reply = reply("end_turn", """
            {"type": "thinking", "thinking": "", "signature": "s"}, {"type": "text", "text": "Да, три."}""");

    @BeforeEach
    void startTheStandIn() throws IOException {
        api = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        api.createContext("/v1/messages", exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        api.start();
        assistant = new ClaudeAssistant(AnthropicOkHttpClient.builder()
                .apiKey("not-a-real-key")
                .baseUrl("http://127.0.0.1:" + api.getAddress().getPort())
                .maxRetries(0)
                .build(), "claude-opus-5-6");
    }

    @AfterEach
    void stopTheStandIn() {
        api.stop(0);
    }

    @Test
    void sendsTheGuideTheLotsAndTheConversation() {
        String answer = assistant.answer(List.of(
                new ChatMessage(Author.VISITOR, "Здравей"),
                new ChatMessage(Author.DODO, "Здрасти!"),
                new ChatMessage(Author.VISITOR, "Има ли места?")), LOTS);

        assertThat(answer).isEqualTo("Да, три.");
        JsonNode request = JsonMapper.shared().readTree(received);
        assertThat(request.get("model").asString()).isEqualTo("claude-opus-5-6");
        assertThat(request.get("system").get(0).get("text").asString()).startsWith("Ти си dodo");
        assertThat(request.get("system").get(0).get("cache_control").get("type").asString()).isEqualTo("ephemeral");
        assertThat(request.get("system").get(1).get("text").asString()).isEqualTo(LOTS);
        assertThat(request.get("messages")).hasSize(3);
        assertThat(request.get("messages").get(1).get("role").asString()).isEqualTo("assistant");
        assertThat(request.has("tools")).isFalse();
    }

    @Test
    void anythingButAFinishedAnswerIsUnavailable() {
        reply = reply("refusal", "");
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class);
        reply = reply("max_tokens", """
                {"type": "text", "text": "Да, т"}""");
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class);
        status = 401;
        reply = """
                {"type": "error", "error": {"type": "authentication_error", "message": "invalid x-api-key"}}""";
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class);
    }

    private String ask() {
        return assistant.answer(List.of(new ChatMessage(Author.VISITOR, "Има ли места?")), LOTS);
    }

    private static String reply(String stopReason, String content) {
        return """
                {"id": "msg_1", "type": "message", "role": "assistant", "model": "claude-opus-5-6",
                 "content": [%s], "stop_reason": "%s", "stop_sequence": null,
                 "usage": {"input_tokens": 10, "output_tokens": 5}}""".formatted(content, stopReason);
    }
}
