package com.dodo.vehicle;

import com.dodo.common.InvalidInputException;
import java.util.Locale;
import java.util.Objects;

/**
 * A registration number in one canonical form: upper case, no spaces or dashes,
 * and Cyrillic letters replaced by the Latin letters they look like.
 */
public record PlateNumber(String value) {

    private static final String CYRILLIC = "АВЕКМНОРСТУХ";
    private static final String LATIN = "ABEKMHOPCTYX";

    public PlateNumber {
        Objects.requireNonNull(value, "value");
        value = normalise(value);
        if (value.isEmpty()) {
            throw new InvalidInputException("Plate number is empty");
        }
    }

    /** Number of single-character edits that turn this plate into the other one (Levenshtein). */
    public int distanceTo(PlateNumber other) {
        String a = value;
        String b = other.value;
        int[] previous = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int[] current = new int[b.length() + 1];
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j], current[j - 1]) + 1);
            }
            previous = current;
        }
        return previous[b.length()];
    }

    @Override
    public String toString() {
        return value;
    }

    private static String normalise(String raw) {
        StringBuilder result = new StringBuilder();
        for (char c : raw.toUpperCase(Locale.ROOT).toCharArray()) {
            if (Character.isWhitespace(c) || c == '-') {
                continue;
            }
            int index = CYRILLIC.indexOf(c);
            result.append(index >= 0 ? LATIN.charAt(index) : c);
        }
        return result.toString();
    }
}
