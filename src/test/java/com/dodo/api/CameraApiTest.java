package com.dodo.api;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Cameras that play the videos in src/test/resources/camera. No test needs a real camera or the internet. */
@Timeout(value = 60, unit = SECONDS)
class CameraApiTest extends ApiTest {

    /** Stands in for yt-dlp: a script that answers with a local video. */
    @TempDir
    static Path programs;

    private final List<UUID> cameras = new ArrayList<>();
    private UUID lot;

    @DynamicPropertySource
    static void useOurOwnProgram(DynamicPropertyRegistry properties) {
        properties.add("dodo.camera.yt-dlp", () -> programs.resolve("yt-dlp").toString());
    }

    @BeforeEach
    void setUpALot() {
        lot = idOf(post(admin, "/api/lots", """
                {"name": "Center", "timeZone": "Europe/Sofia"}"""));
        UUID zone = idOf(post(admin, "/api/lots/" + lot + "/zones", """
                {"name": "A"}"""));
        for (int code = 1; code <= 3; code++) {
            post(admin, "/api/zones/" + zone + "/spots", """
                    {"code": "%d", "type": "STANDARD"}""".formatted(code));
        }
        post(admin, "/api/lots/" + lot + "/tariff", """
                {"name": "Hourly", "type": "HOURLY", "rate": 2}""");
    }

    @AfterEach
    void switchEverythingOff() {
        cameras.forEach(camera -> power(camera, false));
    }

    @Test
    void carsDriveInAndOutWithoutAnOperator() {
        UUID entry = camera("Entry", "ENTRY", "FILE", video("CB1234AB"));
        assertThat(statusOf(entry).get("state").asString()).isEqualTo("OFF");
        power(entry, true);
        JsonNode entered = waitFor(entry, status -> status.get("state").asString().equals("ENDED"));
        assertThat(entered.get("lastPlate").asString()).isEqualTo("CB1234AB");
        assertThat(entered.get("lastResult").asString()).isEqualTo("Entered");
        assertThat(openSessions()).hasSize(1);

        UUID exit = camera("Exit", "EXIT", "FILE", video("CB1234AB"));
        clock.forward(Duration.ofHours(1));
        power(exit, true);
        assertThat(waitForAPlate(exit).get("lastResult").asString()).isEqualTo("Left");
        assertThat(openSessions()).isEmpty();
        assertThat(gateway.charged).hasSize(1);
        JsonNode recognition = bodyOf(get(operator, "/api/lots/" + lot + "/recognitions")).get(0);
        assertThat(recognition.get("match").asString()).isEqualTo("EXACT");
        assertThat(recognition.get("confidence").asInt()).isBetween(50, 100);
    }

    @Test
    void sourceIsSwitchedWhileTheCameraRuns() throws IOException {
        HttpServer phone = phoneShowing("PB7788KM");
        try {
            UUID camera = camera("Entry", "ENTRY", "FILE", video("CB1234AB"));
            power(camera, true);
            waitForAPlate(camera);

            assertThat(put(admin, "/api/cameras/" + camera + "/source", """
                    {"kind": "STREAM", "address": "http://localhost:%d/video"}"""
                    .formatted(phone.getAddress().getPort()))).hasStatus(200);
            assertThat(waitForAPlate(camera).get("lastPlate").asString()).isEqualTo("PB7788KM");
            assertThat(statusOf(camera).get("state").asString()).isEqualTo("WATCHING");
            assertThat(openSessions()).hasSize(2);

            power(camera, false);
            assertThat(statusOf(camera).get("state").asString()).isEqualTo("OFF");
        } finally {
            phone.stop(0);
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void playsTheVideoBehindAYoutubeLink() throws IOException {
        Path program = programs.resolve("yt-dlp");
        Files.writeString(program, "#!/bin/sh\necho '" + video("CB1234AB") + "'\n");
        assertThat(program.toFile().setExecutable(true)).isTrue();
        UUID camera = camera("Entry", "ENTRY", "YOUTUBE", "https://youtu.be/abc");
        power(camera, true);
        assertThat(waitForAPlate(camera).get("lastPlate").asString()).isEqualTo("CB1234AB");
        Files.delete(program);
    }

    @Test
    void saysWhyASourceDoesNotWork() {
        UUID camera = camera("Entry", "ENTRY", "FILE", "/nowhere/video.mp4");
        power(camera, true);
        assertThat(waitForAFailure(camera)).contains("no such video file");
        put(admin, "/api/cameras/" + camera + "/source", """
                {"kind": "YOUTUBE", "address": "https://youtu.be/abc"}""");
        power(camera, true);
        assertThat(waitForAFailure(camera)).contains("yt-dlp");
        put(admin, "/api/cameras/" + camera + "/source", """
                {"kind": "STREAM", "address": "http://user:secret@localhost:1/video"}""");
        power(camera, true);
        assertThat(waitForAFailure(camera)).isEqualTo("The source does not answer");
    }

    @Test
    void carThatCannotEnterDoesNotStopTheCamera() {
        post(operator, "/api/lots/" + lot + "/entries", """
                {"plate": "CB1234AB", "spotType": "STANDARD"}""");
        UUID camera = camera("Entry", "ENTRY", "FILE", video("CB1234AB"));
        power(camera, true);
        assertThat(waitForAPlate(camera).get("lastResult").asString()).isNotEqualTo("Entered");
        waitFor(camera, status -> status.get("state").asString().equals("ENDED"));
        assertThat(openSessions()).hasSize(1);
    }

    @Test
    void readsAPhotoWithoutLettingAnyoneIn() throws IOException {
        assertThat(bodyOf(photo(operator, "CB1234AB")).get("plate").asString()).isEqualTo("CB1234AB");
        assertThat(bodyOf(photo(operator, "no-plate")).get("plate").isNull()).isTrue();
        assertThat(photo(driver, "CB1234AB")).hasStatus(403);
        assertThat(openSessions()).isEmpty();
    }

    @Test
    void onlyAdministratorsChooseAndSeeTheAddress() {
        UUID camera = camera("Entry", "ENTRY", "STREAM", "rtsp://user:secret@192.168.1.20/live");
        String path = "/api/lots/" + lot + "/cameras";
        assertThat(bodyOf(get(admin, path)).get(0).get("sourceAddress").asString()).contains("secret");
        assertThat(bodyOf(get(operator, path)).toString()).doesNotContain("secret");
        String source = "{\"kind\": \"WEBCAM\", \"address\": \"0\"}";
        assertThat(put(operator, "/api/cameras/" + camera + "/source", source)).hasStatus(403);
        assertThat(post(operator, path, """
                {"name": "X", "direction": "EXIT", "source": %s}""".formatted(source))).hasStatus(403);
        assertThat(get(driver, path)).hasStatus(403);
        assertThat(get(driver, "/api/lots/" + lot + "/recognitions")).hasStatus(403);
        assertThat(put(driver, "/api/cameras/" + camera + "/power", "{\"on\": true}")).hasStatus(403);
        assertThat(put(operator, "/api/cameras/" + UUID.randomUUID() + "/power", "{\"on\": true}")).hasStatus(404);
        assertThat(put(admin, "/api/cameras/" + camera + "/source", """
                {"kind": "WEBCAM", "address": "front"}""")).hasStatus(400);
    }

    private UUID camera(String name, String direction, String kind, String address) {
        UUID camera = idOf(post(admin, "/api/lots/" + lot + "/cameras", """
                {"name": "%s", "direction": "%s", "source": {"kind": "%s", "address": "%s"}}"""
                .formatted(name, direction, kind, address.replace("\\", "\\\\"))));
        cameras.add(camera);
        return camera;
    }

    private void power(UUID camera, boolean on) {
        assertThat(put(operator, "/api/cameras/" + camera + "/power", "{\"on\": " + on + "}")).hasStatus(200);
    }

    private JsonNode statusOf(UUID camera) {
        for (JsonNode view : bodyOf(get(operator, "/api/lots/" + lot + "/cameras"))) {
            if (view.get("id").asString().equals(camera.toString())) {
                return view.get("status");
            }
        }
        throw new AssertionError("No camera " + camera);
    }

    private JsonNode waitForAPlate(UUID camera) {
        return waitFor(camera, status -> !status.get("lastPlate").isNull());
    }

    private String waitForAFailure(UUID camera) {
        return waitFor(camera, status -> status.get("state").asString().equals("FAILED")).get("problem").asString();
    }

    private JsonNode waitFor(UUID camera, Predicate<JsonNode> condition) {
        Instant limit = Instant.now().plusSeconds(20);
        JsonNode status = statusOf(camera);
        while (!condition.test(status)) {
            assertThat(Instant.now()).as("still waiting, last status " + status).isBefore(limit);
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            status = statusOf(camera);
        }
        return status;
    }

    private JsonNode openSessions() {
        return bodyOf(get(operator, "/api/lots/" + lot + "/sessions"));
    }

    private MvcTestResult photo(String token, String name) throws IOException {
        byte[] picture = new ClassPathResource("camera/" + name + ".jpg").getContentAsByteArray();
        return http.post().uri("/api/plate-readings").multipart()
                .file(new MockMultipartFile("photo", name + ".jpg", "image/jpeg", picture))
                .header("Authorization", "Bearer " + token)
                .exchange();
    }

    private static String video(String plate) {
        try {
            return new ClassPathResource("camera/" + plate + ".mp4").getFile().getAbsolutePath();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Sends one picture after another in one endless answer, as phone camera apps do. */
    private static HttpServer phoneShowing(String plate) throws IOException {
        byte[] picture = new ClassPathResource("camera/" + plate + ".jpg").getContentAsByteArray();
        HttpServer phone = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        phone.setExecutor(Executors.newCachedThreadPool(task -> Thread.ofPlatform().daemon().unstarted(task)));
        phone.createContext("/video", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "multipart/x-mixed-replace; boundary=frame");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                while (true) {
                    body.write(("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: " + picture.length
                            + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    body.write(picture);
                    body.write("\r\n".getBytes(StandardCharsets.US_ASCII));
                    body.flush();
                    Thread.sleep(100);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        phone.start();
        return phone;
    }
}
