package com.dodo.website;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.PostgresTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@AutoConfigureMockMvc
class DriverAppTest extends PostgresTest {

    @Autowired
    private MockMvcTester http;

    @Test
    void opensBeforeSignIn() {
        assertThat(http.get().uri("/app/")).hasStatus(200);
        assertThat(http.get().uri("/app/index.html")).hasStatus(200);
    }

    /** One missing file is enough for the browser to keep none of them, and then nothing opens offline. */
    @Test
    void everyFileKeptForOfflineUseExists() throws Exception {
        String worker = new ClassPathResource("static/app/sw.js").getContentAsString(StandardCharsets.UTF_8);
        String list = worker.substring(worker.indexOf('['), worker.indexOf(']'));
        List<String> files = Pattern.compile("'([^']+)'").matcher(list).results()
                .map(match -> match.group(1))
                .filter(file -> !file.equals("./"))
                .toList();
        assertThat(files).contains("app.js", "../brand/brand.css");
        for (String file : files) {
            String address = file.startsWith("../") ? file.substring(2) : "/app/" + file;
            assertThat(http.get().uri(address)).as(address).hasStatus(200);
        }
    }
}
