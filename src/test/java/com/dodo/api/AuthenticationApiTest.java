package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.vehicle.UserRole;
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

    private MvcTestResult login(String email, String password) {
        return post(null, "/api/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    private MvcTestResult changePassword(String current, String next) {
        return put(driver, "/api/me/password", """
                {"currentPassword": "%s", "newPassword": "%s"}""".formatted(current, next));
    }
}
