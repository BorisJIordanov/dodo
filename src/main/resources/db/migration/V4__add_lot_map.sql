-- Where things are in the lot, as cells of a grid seen from above. Empty until somebody arranges the map.
ALTER TABLE parking_lot
    ADD COLUMN entrance_row    integer CHECK (entrance_row >= 0),
    ADD COLUMN entrance_column integer CHECK (entrance_column >= 0),
    ADD CHECK ((entrance_row IS NULL) = (entrance_column IS NULL));

ALTER TABLE parking_spot
    ADD COLUMN map_row    integer CHECK (map_row >= 0),
    ADD COLUMN map_column integer CHECK (map_column >= 0),
    ADD CHECK ((map_row IS NULL) = (map_column IS NULL));
