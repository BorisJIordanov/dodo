package com.dodo.camera;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PlateFormatTest {

    @ParameterizedTest
    @CsvSource({
            "CB1234AB, CB1234AB",
            "C1234AB, C1234AB",
            "CB1234A, CB1234A",
            "CBI234AB, CB1234AB",
            "CB12O4AB, CB1204AB",
            "CB1234A8, CB1234AB",
            "CB1234ABI, CB1234AB",
            "1CB1234AB, CB1234AB",
    })
    void putsLettersAndDigitsWhereTheyBelong(String read, String plate) {
        assertThat(PlateFormat.bulgarian(read)).contains(plate);
    }

    @Test
    void doesNotGuessWhenTooMuchIsWrong() {
        assertThat(PlateFormat.bulgarian("08I234AB")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "CB1234", "ZZ1234AB", "CB1234ZZ", "BMW", "WOB123AB", "CB12345AB"})
    void rejectsWhatIsNotABulgarianPlate(String read) {
        assertThat(PlateFormat.bulgarian(read)).isEmpty();
    }
}
