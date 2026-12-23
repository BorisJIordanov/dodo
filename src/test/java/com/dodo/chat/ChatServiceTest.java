package com.dodo.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.PostgresTest;
import com.dodo.chat.ChatMessage.Author;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ChatServiceTest extends PostgresTest {

    @Autowired
    private PreparedAnswers prepared;
    @Autowired
    private LotTexts lots;

    @Test
    void afterTheDailyLimitThePreparedAnswersTakeOver() {
        ChatService chat = chatWith((conversation, lotsNow) -> "Здравей от Claude", 2);
        assertThat(ask(chat).prepared()).isFalse();
        assertThat(ask(chat).prepared()).isFalse();
        assertThat(ask(chat).prepared()).isTrue();
        clock.forward(Duration.ofDays(1));
        assertThat(ask(chat).text()).isEqualTo("Здравей от Claude");
    }

    @Test
    void visitorStillGetsAnAnswerWhenClaudeDoesNotReply() {
        ChatService chat = chatWith((conversation, lotsNow) -> {
            throw new AssistantUnavailableException("no connection");
        }, 10);
        assertThat(ask(chat)).isEqualTo(new ChatService.Answer("Още няма добавени паркинги.", true));
    }

    private ChatService chatWith(Assistant assistant, int dailyLimit) {
        ChatLimits limits = new ChatLimits(new ChatProperties("", "", dailyLimit, 100), clock);
        return new ChatService(Optional.of(assistant), prepared, lots, limits);
    }

    private static ChatService.Answer ask(ChatService chat) {
        return chat.answer(List.of(new ChatMessage(Author.VISITOR, "Има ли свободни места?")));
    }
}
