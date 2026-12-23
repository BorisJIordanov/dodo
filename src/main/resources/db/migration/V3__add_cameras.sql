CREATE TABLE camera (
    id             uuid PRIMARY KEY,
    version        bigint  NOT NULL,
    lot_id         uuid    NOT NULL REFERENCES parking_lot ON DELETE RESTRICT,
    name           text    NOT NULL,
    direction      text    NOT NULL CHECK (direction IN ('ENTRY', 'EXIT')),
    source_kind    text    NOT NULL CHECK (source_kind IN ('WEBCAM', 'STREAM', 'FILE', 'YOUTUBE')),
    source_address text    NOT NULL,
    switched_on    boolean NOT NULL,
    UNIQUE (lot_id, name)
);

-- Empty for events from before the cameras, and the confidence also when a person typed the plate.
ALTER TABLE recognition_event
    ADD COLUMN lot_id uuid REFERENCES parking_lot ON DELETE RESTRICT,
    ADD COLUMN confidence integer CHECK (confidence BETWEEN 0 AND 100);
CREATE INDEX recognition_event_lot_idx ON recognition_event (lot_id, captured_at);
