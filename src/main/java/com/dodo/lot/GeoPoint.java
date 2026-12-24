package com.dodo.lot;

import com.dodo.common.InvalidInputException;

/** A place on Earth, in degrees. */
public record GeoPoint(double latitude, double longitude) {

    public GeoPoint {
        // Written so that NaN is refused too.
        if (!(Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180)) {
            throw new InvalidInputException("Latitude goes from -90 to 90 and longitude from -180 to 180");
        }
    }
}
