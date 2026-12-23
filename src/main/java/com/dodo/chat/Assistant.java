package com.dodo.chat;

import java.util.List;

/** Something that can hold a conversation. */
interface Assistant {

    /**
     * @param conversation starts and ends with the visitor
     * @param lotsNow      the parking lots as they are at this moment
     * @throws AssistantUnavailableException when there is no answer this time
     */
    String answer(List<ChatMessage> conversation, String lotsNow);
}
