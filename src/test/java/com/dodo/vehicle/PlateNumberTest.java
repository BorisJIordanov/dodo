package com.dodo.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dodo.common.InvalidInputException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlateNumberTest {

    @ParameterizedTest
    @ValueSource(strings = {"CB1234AB", "cb 1234 ab", "CB-1234-AB", "СВ1234АВ", " св 1234 ав "})
    void differentSpellingsAreTheSamePlate(String raw) {
        assertEquals(new PlateNumber("CB1234AB"), new PlateNumber(raw));
    }

    @Test
    void rejectsAnEmptyPlate() {
        assertThrows(InvalidInputException.class, () -> new PlateNumber(" - "));
    }

    @Test
    void distanceCountsMisreadMissingAndExtraCharacters() {
        PlateNumber plate = new PlateNumber("CB1234AB");
        assertEquals(0, plate.distanceTo(new PlateNumber("CB1234AB")));
        assertEquals(1, plate.distanceTo(new PlateNumber("C81234AB")));
        assertEquals(1, plate.distanceTo(new PlateNumber("CB123AB")));
        assertEquals(2, plate.distanceTo(new PlateNumber("C81234A8")));
    }
}
