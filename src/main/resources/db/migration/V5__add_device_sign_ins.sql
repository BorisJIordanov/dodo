-- Phones that stay signed in. Only a hash is kept, so this table cannot be used to sign in.
CREATE TABLE device_sign_in (
    id         uuid PRIMARY KEY,
    version    bigint      NOT NULL,
    user_id    uuid        NOT NULL REFERENCES user_account ON DELETE CASCADE,
    token_hash text        NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX device_sign_in_user_idx ON device_sign_in (user_id);
