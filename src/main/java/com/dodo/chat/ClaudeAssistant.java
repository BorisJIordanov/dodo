package com.dodo.chat;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlock;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.MessageCreateParams;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;

/**
 * Answers with Claude. It is told only what the public page shows and has no tools, so it cannot
 * reveal a car, a person or a visit, whatever it is asked.
 */
class ClaudeAssistant implements Assistant {

    /** Room for thinking as well. The guide is what keeps the answers short. */
    private static final long MAX_TOKENS = 4000;

    private final AnthropicClient client;
    private final String model;
    private final String guide;

    ClaudeAssistant(AnthropicClient client, String model) {
        this.client = client;
        this.model = model;
        this.guide = readGuide();
    }

    @Override
    public String answer(List<ChatMessage> conversation, String lotsNow) {
        BetaMessage reply = send(request(conversation, lotsNow));
        String text = reply.content().stream()
                .flatMap(block -> block.text().stream())
                .map(BetaTextBlock::text)
                .collect(Collectors.joining())
                .strip();
        BetaStopReason reason = reply.stopReason().orElse(null);
        if (!BetaStopReason.END_TURN.equals(reason) || text.isEmpty()) {
            throw new AssistantUnavailableException("Claude stopped with " + reason);
        }
        return text;
    }

    private BetaMessage send(MessageCreateParams request) {
        try {
            return client.beta().messages().create(request);
        } catch (AnthropicException error) {
            throw new AssistantUnavailableException("Claude did not answer", error);
        }
    }

    private MessageCreateParams request(List<ChatMessage> conversation, String lotsNow) {
        MessageCreateParams.Builder request = MessageCreateParams.builder()
                .model(model)
                .maxTokens(MAX_TOKENS)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                // Another model answers if this one declines a harmless question by mistake.
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                // The guide never changes, so it is cached. What changes comes after it.
                .systemOfBetaTextBlockParams(List.of(
                        BetaTextBlockParam.builder()
                                .text(guide)
                                .cacheControl(BetaCacheControlEphemeral.builder().build())
                                .build(),
                        BetaTextBlockParam.builder().text(lotsNow).build()));
        for (ChatMessage message : conversation) {
            switch (message.from()) {
                case VISITOR -> request.addUserMessage(message.text());
                case DODO -> request.addAssistantMessage(message.text());
            }
        }
        return request.build();
    }

    private static String readGuide() {
        try {
            return new ClassPathResource("chat/guide.md").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
    }
}
