package com.dodo.chat;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ChatProperties.class)
class ChatConfig {

    /** A visitor will not wait longer than this. */
    private static final Duration PATIENCE = Duration.ofSeconds(25);

    @Bean
    @ConditionalOnExpression("!'${dodo.chat.api-key:}'.isBlank()")
    Assistant claude(ChatProperties properties) {
        AnthropicClient client = AnthropicOkHttpClient.builder()
                .apiKey(properties.apiKey().strip())
                .timeout(PATIENCE)
                .maxRetries(1)
                .build();
        return new ClaudeAssistant(client, properties.model());
    }
}
