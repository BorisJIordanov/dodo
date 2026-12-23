package com.dodo.api;

import com.dodo.PostgresTest;
import com.dodo.security.AccountService;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the API the way another program would: with JSON and a real token. */
@AutoConfigureMockMvc
abstract class ApiTest extends PostgresTest {

    protected static final String PASSWORD = "correct horse battery";

    @Autowired
    protected MockMvcTester http;
    @Autowired
    protected AccountService accounts;
    @Autowired
    private JsonMapper json;

    protected UserAccount driverAccount;
    protected String driver;
    protected String operator;
    protected String admin;

    @BeforeEach
    void createAnAccountForEachRole() {
        driverAccount = accounts.create("Ana", "ana@example.com", UserRole.DRIVER, PASSWORD);
        accounts.create("Oleg", "operator@example.com", UserRole.OPERATOR, PASSWORD);
        accounts.create("Ada", "admin@example.com", UserRole.ADMIN, PASSWORD);
        driver = accounts.signIn("ana@example.com", PASSWORD).value();
        operator = accounts.signIn("operator@example.com", PASSWORD).value();
        admin = accounts.signIn("admin@example.com", PASSWORD).value();
    }

    /** @param token null to call without signing in, @param body null for no body */
    protected MvcTestResult call(String token, HttpMethod method, String path, String body) {
        MockMvcTester.MockMvcRequestBuilder request = http.method(method).uri(path);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    protected MvcTestResult get(String token, String path) {
        return call(token, HttpMethod.GET, path, null);
    }

    protected MvcTestResult post(String token, String path, String body) {
        return call(token, HttpMethod.POST, path, body);
    }

    protected MvcTestResult put(String token, String path, String body) {
        return call(token, HttpMethod.PUT, path, body);
    }

    protected JsonNode bodyOf(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    protected UUID idOf(MvcTestResult result) {
        return UUID.fromString(bodyOf(result).get("id").asString());
    }
}
