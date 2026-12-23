package com.dodo.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param apiKey             opens the Claude API. Empty when the chat has only prepared texts
 * @param dailyLimit         how many answers from Claude the installation pays for in a day
 * @param questionsPerMinute how many questions one address may ask
 */
@ConfigurationProperties("dodo.chat")
record ChatProperties(String apiKey, String model, int dailyLimit, int questionsPerMinute) {

    /** Keeps the key out of logs. */
    @Override
    public String toString() {
        return "ChatProperties[model=" + model + "]";
    }
}
