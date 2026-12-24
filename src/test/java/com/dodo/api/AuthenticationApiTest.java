package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.vehicle.UserRole;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class AuthenticationApiTest extends ApiTest {

    @Test
    void signsInAndUsesTheToken() {
        MvcTestResult login = login("ANA@example.com", PASSWORD);
        assertThat(login).hasStatus(200);
        MvcTestResult me = get(bodyOf(login).get("token").asString(), "/api/me");
        assertThat(me).hasStatus(200);
        assertThat(bodyOf(me).get("email").asString()).isEqualTo("ana@example.com");
        assertThat(bodyOf(me).get("role").asString()).isEqualTo("DRIVER");
        assertThat(me).bodyText().doesNotContainIgnoringCase("password");
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() {
        MvcTestResult wrongPassword = login("ana@example.com", "something else");
        MvcTestResult unknownEmail = login("nobody@example.com", PASSWORD);
        assertThat(wrongPassword).hasStatus(401);
        assertThat(unknownEmail).hasStatus(401);
        assertThat(bodyOf(wrongPassword)).isEqualTo(bodyOf(unknownEmail));
    }

    @Test
    void accountWithoutAPasswordCannotSignIn() {
        accounts.create("Boss", "boss@example.com", UserRole.DRIVER, null);
        assertThat(login("boss@example.com", "null")).hasStatus(401);
    }

    @Test
    void missingAndForgedTokensAreRefused() {
        assertThat(get(null, "/api/me")).hasStatus(401);
        assertThat(get(driver.substring(0, driver.lastIndexOf('.') + 1) + "AAAA", "/api/me")).hasStatus(401);
    }

    @Test
    void unlistedPathsAreClosedToDrivers() {
        assertThat(get(driver, "/api/anything")).hasStatus(403);
        assertThat(get(operator, "/api/anything")).hasStatus(404);
    }

    @Test
    void changesThePasswordOnlyWithTheCurrentOne() {
        assertThat(changePassword("wrong password", "a new long password")).hasStatus(400);
        assertThat(changePassword(PASSWORD, "short")).hasStatus(400);
        assertThat(changePassword(PASSWORD, "a new long password")).hasStatus(204);
        assertThat(login("ana@example.com", PASSWORD)).hasStatus(401);
        assertThat(login("ana@example.com", "a new long password")).hasStatus(200);
    }

    @Test
    void namesTheFieldsThatAreMissing() {
        MvcTestResult result = post(null, "/api/auth/login", "{}");
        assertThat(result).hasStatus(400);
        assertThat(bodyOf(result).get("fields").propertyNames()).containsExactly("email", "password");
    }

    @Test
    void aPhoneStaysSignedIn() {
        MvcTestResult signIn = signInPhone("ana@example.com");
        assertThat(signIn).hasStatus(201);
        assertThat(get(bodyOf(signIn).get("token").asString(), "/api/me")).hasStatus(200);
        String phone = bodyOf(signIn).get("deviceToken").asString();
        for (int i = 0; i < 3; i++) {
            clock.forward(Duration.ofDays(60));
            MvcTestResult renewed = renew(phone);
            assertThat(renewed).hasStatus(200);
            assertThat(get(bodyOf(renewed).get("token").asString(), "/api/me")).hasStatus(200);
        }
        clock.forward(Duration.ofDays(90));
        assertThat(renew(phone)).hasStatus(401);
    }

    @Test
    void theDatabaseDoesNotKeepThePhonesToken() {
        String phone = bodyOf(signInPhone("ana@example.com")).get("deviceToken").asString();
        assertThat(jdbc.queryForObject("SELECT token_hash FROM device_sign_in", String.class)).isNotEqualTo(phone);
    }

    @Test
    void signingOutEndsOnePhoneAndANewPasswordEndsAll() {
        String first = bodyOf(signInPhone("ana@example.com")).get("deviceToken").asString();
        String second = bodyOf(signInPhone("ana@example.com")).get("deviceToken").asString();
        String third = bodyOf(signInPhone("ana@example.com")).get("deviceToken").asString();
        assertThat(post(null, "/api/auth/devices/sign-out", device(first))).hasStatus(204);
        assertThat(post(null, "/api/auth/devices/sign-out", device(first))).hasStatus(204);
        assertThat(renew(first)).hasStatus(401);
        assertThat(renew(second)).hasStatus(200);
        assertThat(changePassword("wrong password", "a new long password")).hasStatus(400);
        assertThat(renew(second)).hasStatus(200);
        assertThat(changePassword(PASSWORD, "a new long password")).hasStatus(204);
        assertThat(renew(second)).hasStatus(401);
        assertThat(renew(third)).hasStatus(401);
    }

    @Test
    void staffAndWrongPasswordsDoNotStaySignedIn() {
        assertThat(signInPhone("operator@example.com")).hasStatus(409);
        assertThat(signInPhone("nobody@example.com")).hasStatus(401);
        assertThat(renew("made up")).hasStatus(401);
    }

    private MvcTestResult signInPhone(String email) {
        return post(null, "/api/auth/devices", """
                {"email": "%s", "password": "%s"}""".formatted(email, PASSWORD));
    }

    private MvcTestResult renew(String deviceToken) {
        return post(null, "/api/auth/devices/token", device(deviceToken));
    }

    private static String device(String deviceToken) {
        return """
                {"deviceToken": "%s"}""".formatted(deviceToken);
    }

    private MvcTestResult login(String email, String password) {
        return post(null, "/api/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    private MvcTestResult changePassword(String current, String next) {
        return put(driver, "/api/me/password", """
                {"currentPassword": "%s", "newPassword": "%s"}""".formatted(current, next));
    }
}
