package com.dodo.lot;

import com.dodo.common.InvalidInputException;

/** A place on the map of a lot: rows go down and columns go right, both from 0. */
public record MapCell(int row, int column) {

    public static final int MAX_ROWS = 60;
    public static final int MAX_COLUMNS = 40;

    public MapCell {
        if (row < 0 || row >= MAX_ROWS || column < 0 || column >= MAX_COLUMNS) {
            throw new InvalidInputException(
                    "The map has at most " + MAX_ROWS + " rows and " + MAX_COLUMNS + " columns");
        }
    }

    /** Steps along the rows and columns. Walls and one-way lanes are not known. */
    int stepsTo(MapCell other) {
        return Math.abs(row - other.row) + Math.abs(column - other.column);
    }
}
