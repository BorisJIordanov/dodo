package com.dodo.chat;

import com.dodo.chat.ChatMessage.Author;
import com.dodo.common.InvalidInputException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The chat on the public page. Open to everybody, so it knows only what the page itself shows. */
@RestController
@RequestMapping("/api/public/chat")
class ChatController {

    private final ChatService chat;
    private final ChatLimits limits;

    ChatController(ChatService chat, ChatLimits limits) {
        this.chat = chat;
        this.limits = limits;
    }

    @PostMapping
    ChatService.Answer ask(@Valid @RequestBody Conversation request, HttpServletRequest caller) {
        List<ChatMessage> messages = request.messages();
        if (messages.getFirst().from() != Author.VISITOR || messages.getLast().from() != Author.VISITOR) {
            throw new InvalidInputException("A conversation starts and ends with the visitor");
        }
        if (!limits.mayAsk(caller.getRemoteAddr())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many questions, wait a minute");
        }
        return chat.answer(messages);
    }

    record Conversation(@NotEmpty @Size(max = 15) List<@Valid ChatMessage> messages) {
    }
}
