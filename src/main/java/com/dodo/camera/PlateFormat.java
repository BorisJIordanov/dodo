package com.dodo.camera;

import java.util.Optional;
import java.util.Set;

/**
 * Knows what Bulgarian plates look like: a region, four digits and a series of one or two letters.
 * A character that cannot stand in its place is replaced by the one it is usually confused with.
 */
final class PlateFormat {

    private static final Set<String> REGIONS = Set.of("A", "B", "BH", "BP", "BT", "C", "CA", "CB", "CC", "CH", "CM",
            "CO", "CT", "E", "EA", "EB", "EH", "H", "K", "KH", "M", "OB", "P", "PA", "PB", "PK", "PP", "T", "TX",
            "X", "Y");
    private static final String LETTERS = "ABEKMHOPCTYX";
    private static final int DIGITS = 4;
    private static final int MAX_CORRECTIONS = 2;

    private static final String MISREAD_LETTERS = "ODQILZSGB";
    private static final String DIGITS_FOR_LETTERS = "000112568";
    private static final String MISREAD_DIGITS = "08DQGRNWV";
    private static final String LETTERS_FOR_DIGITS = "OBOOCAHMY";

    private PlateFormat() {
    }

    /** @return the plate as it should be written, or empty if the text is not a Bulgarian plate */
    static Optional<String> bulgarian(String text) {
        return fitted(text)
                // The edge of the plate can look like one more thin character.
                .or(() -> text.matches(".+[I1]") ? fitted(text.substring(0, text.length() - 1)) : Optional.empty())
                .or(() -> text.matches("[I1].+") ? fitted(text.substring(1)) : Optional.empty());
    }

    private static Optional<String> fitted(String text) {
        String best = null;
        int fewest = MAX_CORRECTIONS + 1;
        for (int region = 1; region <= 2; region++) {
            int series = text.length() - region - DIGITS;
            if (series < 1 || series > 2) {
                continue;
            }
            String corrected = correct(text, region);
            int corrections = differences(text, corrected);
            if (corrections < fewest && isValid(corrected, region)) {
                best = corrected;
                fewest = corrections;
            }
        }
        return Optional.ofNullable(best);
    }

    private static String correct(String text, int region) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            boolean digitExpected = i >= region && i < region + DIGITS;
            char c = text.charAt(i);
            int index = (digitExpected ? MISREAD_LETTERS : MISREAD_DIGITS).indexOf(c);
            result.append(index < 0 ? c : (digitExpected ? DIGITS_FOR_LETTERS : LETTERS_FOR_DIGITS).charAt(index));
        }
        return result.toString();
    }

    private static boolean isValid(String plate, int region) {
        return REGIONS.contains(plate.substring(0, region))
                && plate.substring(region, region + DIGITS).chars().allMatch(c -> c >= '0' && c <= '9')
                && plate.substring(region + DIGITS).chars().allMatch(c -> LETTERS.indexOf(c) >= 0);
    }

    private static int differences(String a, String b) {
        int count = 0;
        for (int i = 0; i < a.length(); i++) {
            if (a.charAt(i) != b.charAt(i)) {
                count++;
            }
        }
        return count;
    }
}
