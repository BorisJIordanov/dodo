package com.dodo.chat;

import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Answers with the assistant when there is one, and with a prepared text otherwise. */
@Service
class ChatService {

    private static final Logger LOG = LoggerFactory.getLogger(ChatService.class);

    private final Optional<Assistant> assistant;
    private final PreparedAnswers prepared;
    private final LotTexts lots;
    private final ChatLimits limits;

    ChatService(Optional<Assistant> assistant, PreparedAnswers prepared, LotTexts lots, ChatLimits limits) {
        this.assistant = assistant;
        this.prepared = prepared;
        this.lots = lots;
        this.limits = limits;
    }

    /** @param conversation starts and ends with the visitor */
    Answer answer(List<ChatMessage> conversation) {
        if (assistant.isPresent() && limits.mayPay()) {
            try {
                return new Answer(assistant.get().answer(conversation, lots.everything()), false);
            } catch (AssistantUnavailableException error) {
                LOG.warn("Using a prepared answer: {}", error.getMessage(), error.getCause());
            }
        }
        return new Answer(prepared.to(conversation.getLast().text()), true);
    }

    /** @param prepared whether the text was written in advance */
    record Answer(String text, boolean prepared) {
    }
}
