package com.dodo.camera;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.vehicle.PlateNumber;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlateVotesTest {

    private static final Instant START = Instant.parse("2027-01-15T12:00:00Z");

    private final PlateVotes votes = new PlateVotes();

    @Test
    void needsTheSameReadingThreeTimes() {
        assertThat(read("CB1234AB", 80, 0)).isEmpty();
        assertThat(read("CB1284AB", 95, 1)).isEmpty();
        assertThat(read("CB1234AB", 91, 2)).isEmpty();
        assertThat(read("CB1234AB", 85, 3))
                .contains(new PlateReading(new PlateNumber("CB1234AB"), 91));
    }

    @Test
    void reportsAWaitingCarOnce() {
        recognise("CB1234AB", 0);
        for (int second = 3; second < 60; second++) {
            assertThat(read(second % 2 == 0 ? "CB1234AB" : "CB1284AB", 90, second)).isEmpty();
        }
    }

    @Test
    void reportsTheSameCarAgainAfterItWasGone() {
        recognise("CB1234AB", 0);
        recognise("CB1234AB", 20);
    }

    @Test
    void reportsTheNextCarAtOnce() {
        recognise("CB1234AB", 0);
        recognise("PB7788KM", 3);
    }

    @Test
    void forgetsOldReadings() {
        read("CB1234AB", 90, 0);
        read("CB1234AB", 90, 1);
        assertThat(read("CB1234AB", 90, 30)).isEmpty();
    }

    private void recognise(String plate, int second) {
        assertThat(read(plate, 90, second)).isEmpty();
        assertThat(read(plate, 90, second + 1)).isEmpty();
        assertThat(read(plate, 90, second + 2)).isPresent();
    }

    private Optional<PlateReading> read(String plate, int confidence, int second) {
        return votes.add(new PlateReading(new PlateNumber(plate), confidence), START.plusSeconds(second));
    }
}
