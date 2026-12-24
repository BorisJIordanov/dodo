package com.dodo.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Several copies of dodo side by side. */
@TestPropertySource(properties = "dodo.instance=copy-2")
class InstanceHeaderApiTest extends ApiTest {

    @Test
    void everyAnswerNamesTheCopy() {
        assertThat(get(null, "/api/public/lots")).hasStatus(200).hasHeader("X-Dodo-Instance", "copy-2");
        assertThat(get(null, "/api/lots")).hasStatus(401).hasHeader("X-Dodo-Instance", "copy-2");
    }
}
