package com.dodo.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** One line of a conversation. The browser keeps the conversation, the server saves none of it. */
record ChatMessage(@NotNull Author from, @NotBlank @Size(max = 1500) String text) {

    enum Author {
        VISITOR,
        DODO
    }
}
