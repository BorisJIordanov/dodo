-- Lets the overlap constraints below combine "same spot" with "overlapping period".
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE user_account (
    id         uuid PRIMARY KEY,
    version    bigint NOT NULL,
    name       text   NOT NULL,
    email      text   NOT NULL UNIQUE,
    role       text   NOT NULL CHECK (role IN ('DRIVER', 'OPERATOR', 'ADMIN'))
);

CREATE TABLE vehicle (
    id            uuid PRIMARY KEY,
    version       bigint NOT NULL,
    plate_number  text   NOT NULL UNIQUE,
    owner_user_id uuid REFERENCES user_account ON DELETE RESTRICT
);
CREATE INDEX vehicle_owner_idx ON vehicle (owner_user_id);

CREATE TABLE parking_lot (
    id        uuid PRIMARY KEY,
    version   bigint NOT NULL,
    name      text   NOT NULL,
    client_id text,
    address   text,
    time_zone text   NOT NULL
);

CREATE TABLE zone (
    id      uuid PRIMARY KEY,
    version bigint NOT NULL,
    lot_id  uuid   NOT NULL REFERENCES parking_lot ON DELETE RESTRICT,
    name    text   NOT NULL,
    UNIQUE (lot_id, name)
);

CREATE TABLE parking_spot (
    id      uuid PRIMARY KEY,
    version bigint NOT NULL,
    zone_id uuid   NOT NULL REFERENCES zone ON DELETE RESTRICT,
    code    text   NOT NULL,
    type    text   NOT NULL CHECK (type IN ('STANDARD', 'EV')),
    state   text   NOT NULL CHECK (state IN ('FREE', 'OCCUPIED', 'OUT_OF_SERVICE')),
    UNIQUE (zone_id, code)
);

CREATE TABLE tariff (
    id      uuid PRIMARY KEY,
    version bigint NOT NULL,
    lot_id  uuid   NOT NULL UNIQUE REFERENCES parking_lot ON DELETE RESTRICT,
    name    text   NOT NULL,
    type    text   NOT NULL CHECK (type IN ('HOURLY', 'DAILY', 'FLAT_RATE'))
);

CREATE TABLE tariff_version (
    id         uuid PRIMARY KEY,
    version    bigint         NOT NULL,
    tariff_id  uuid           NOT NULL REFERENCES tariff ON DELETE RESTRICT,
    valid_from timestamptz    NOT NULL,
    rate       numeric(10, 2) NOT NULL CHECK (rate >= 0),
    UNIQUE (tariff_id, valid_from)
);

CREATE TABLE subscription (
    id         uuid PRIMARY KEY,
    version    bigint NOT NULL,
    user_id    uuid   NOT NULL REFERENCES user_account ON DELETE RESTRICT,
    lot_id     uuid   NOT NULL REFERENCES parking_lot ON DELETE RESTRICT,
    start_date date   NOT NULL,
    end_date   date   NOT NULL,
    CHECK (end_date > start_date),
    CONSTRAINT subscription_no_overlap
        EXCLUDE USING gist (user_id WITH =, lot_id WITH =, daterange(start_date, end_date) WITH &&)
);

CREATE TABLE reservation (
    id         uuid PRIMARY KEY,
    version    bigint      NOT NULL,
    kind       text        NOT NULL CHECK (kind IN ('TEMPORARY', 'PERMANENT')),
    user_id    uuid        NOT NULL REFERENCES user_account ON DELETE RESTRICT,
    spot_id    uuid        NOT NULL REFERENCES parking_spot ON DELETE RESTRICT,
    start_time timestamptz NOT NULL,
    end_time   timestamptz,
    billing    text CHECK (billing IN ('FREE', 'SUBSCRIPTION')),
    status     text        NOT NULL CHECK (status IN ('ACTIVE', 'USED', 'CANCELLED', 'EXPIRED')),
    CHECK (end_time > start_time),
    CHECK (kind = 'PERMANENT' OR end_time IS NOT NULL),
    CHECK ((kind = 'PERMANENT') = (billing IS NOT NULL)),
    -- A missing end means the period never ends, so this also covers permanent reservations.
    CONSTRAINT reservation_no_overlap
        EXCLUDE USING gist (spot_id WITH =, tstzrange(start_time, end_time) WITH &&)
        WHERE (status IN ('ACTIVE', 'USED'))
);
CREATE INDEX reservation_active_idx ON reservation (start_time) WHERE status = 'ACTIVE';

CREATE TABLE parking_session (
    id                 uuid PRIMARY KEY,
    version            bigint      NOT NULL,
    vehicle_id         uuid        NOT NULL REFERENCES vehicle ON DELETE RESTRICT,
    spot_id            uuid        NOT NULL REFERENCES parking_spot ON DELETE RESTRICT,
    tariff_version_id  uuid        NOT NULL REFERENCES tariff_version ON DELETE RESTRICT,
    pricing            text        NOT NULL CHECK (pricing IN ('NORMAL', 'COVERED', 'PENALTY')),
    penalty_multiplier numeric(5, 2) CHECK (penalty_multiplier >= 1),
    status             text        NOT NULL CHECK (status IN ('ACTIVE', 'AWAITING_PAYMENT', 'PAID', 'CLOSED')),
    entry_time         timestamptz NOT NULL,
    exit_time          timestamptz,
    total_amount       numeric(10, 2) CHECK (total_amount >= 0),
    spot_check_pending boolean     NOT NULL,
    CHECK (exit_time >= entry_time),
    CHECK ((status = 'CLOSED') = (exit_time IS NOT NULL)),
    CHECK ((pricing = 'PENALTY') = (penalty_multiplier IS NOT NULL))
);
CREATE UNIQUE INDEX one_open_session_per_spot ON parking_session (spot_id) WHERE status <> 'CLOSED';
CREATE UNIQUE INDEX one_open_session_per_vehicle ON parking_session (vehicle_id) WHERE status <> 'CLOSED';

CREATE TABLE payment (
    id                  uuid PRIMARY KEY,
    version             bigint         NOT NULL,
    session_id          uuid           NOT NULL REFERENCES parking_session ON DELETE RESTRICT,
    corrects_payment_id uuid REFERENCES payment ON DELETE RESTRICT,
    kind                text           NOT NULL CHECK (kind IN ('CHARGE', 'REFUND')),
    status              text           NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    amount              numeric(10, 2) NOT NULL CHECK (amount > 0),
    idempotency_key     uuid           NOT NULL UNIQUE,
    provider_ref        text,
    created_at          timestamptz    NOT NULL,
    paid_at             timestamptz,
    CHECK ((kind = 'REFUND') = (corrects_payment_id IS NOT NULL)),
    CHECK ((status = 'SUCCEEDED') = (paid_at IS NOT NULL AND provider_ref IS NOT NULL))
);
CREATE UNIQUE INDEX one_charge_per_session ON payment (session_id)
    WHERE kind = 'CHARGE' AND status IN ('PENDING', 'SUCCEEDED');

CREATE TABLE exit_correction (
    id                 uuid PRIMARY KEY,
    version            bigint      NOT NULL,
    charged_session_id uuid        NOT NULL REFERENCES parking_session ON DELETE RESTRICT,
    actual_session_id  uuid        NOT NULL REFERENCES parking_session ON DELETE RESTRICT,
    refund_payment_id  uuid REFERENCES payment ON DELETE RESTRICT,
    status             text        NOT NULL CHECK (status IN ('OPEN', 'RESOLVED')),
    detected_at        timestamptz NOT NULL,
    resolved_at        timestamptz,
    CHECK (charged_session_id <> actual_session_id),
    CHECK ((status = 'RESOLVED') = (resolved_at IS NOT NULL))
);

CREATE TABLE debt (
    id                      uuid PRIMARY KEY,
    version                 bigint         NOT NULL,
    plate_number            text           NOT NULL,
    amount                  numeric(10, 2) NOT NULL CHECK (amount > 0),
    correction_id           uuid REFERENCES exit_correction ON DELETE RESTRICT,
    collected_by_payment_id uuid REFERENCES payment ON DELETE RESTRICT
);
CREATE INDEX debt_plate_idx ON debt (plate_number);
CREATE INDEX debt_collected_by_idx ON debt (collected_by_payment_id);

CREATE TABLE recognition_event (
    id            uuid PRIMARY KEY,
    version       bigint      NOT NULL,
    session_id    uuid REFERENCES parking_session ON DELETE RESTRICT,
    plate_read    text        NOT NULL,
    plate_matched text,
    match_type    text        NOT NULL CHECK (match_type IN ('EXACT', 'CLOSEST', 'NONE')),
    captured_at   timestamptz NOT NULL
);
