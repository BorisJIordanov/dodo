package com.dodo.chat;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Keeps one visitor from flooding the chat and the day from costing more than planned. The counts are
 * in memory, so they start again with the application.
 */
@Component
class ChatLimits {

    private final ChatProperties properties;
    private final Clock clock;
    private final Map<String, Integer> questionsThisMinute = new HashMap<>();
    private Instant minute = Instant.EPOCH;
    private Instant day = Instant.EPOCH;
    private int paidToday;

    ChatLimits(ChatProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** @return false when this address has asked too much in the current minute */
    synchronized boolean mayAsk(String address) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MINUTES);
        if (!now.equals(minute)) {
            minute = now;
            questionsThisMinute.clear();
        }
        return questionsThisMinute.merge(address, 1, Integer::sum) <= properties.questionsPerMinute();
    }

    /** @return false when the answers for today are used up */
    synchronized boolean mayPay() {
        Instant today = clock.instant().truncatedTo(ChronoUnit.DAYS);
        if (!today.equals(day)) {
            day = today;
            paidToday = 0;
        }
        if (paidToday >= properties.dailyLimit()) {
            return false;
        }
        paidToday++;
        return true;
    }
}
