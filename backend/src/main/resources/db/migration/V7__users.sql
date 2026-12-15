-- MI-103 production identity schema: real user accounts (PBKDF2-SHA256 hashed passwords)
-- and persistent revoked refresh-token JTIs so rotation/revocation survives backend restarts.

CREATE TABLE user_account (
    id                 uuid        PRIMARY KEY,
    email              text        NOT NULL UNIQUE,
    username           text        NOT NULL UNIQUE,
    display_name       text        NOT NULL,
    role_title         text        NOT NULL DEFAULT 'Hardware & Firmware Engineer',
    organization       text        NOT NULL DEFAULT 'MicroIDE Lab',
    avatar_color_index int         NOT NULL DEFAULT 0,
    password_hash      text        NOT NULL,
    roles              text        NOT NULL DEFAULT 'USER',
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_user_account_email    ON user_account (email);
CREATE INDEX idx_user_account_username ON user_account (username);

CREATE TABLE revoked_refresh_token (
    jti        text        PRIMARY KEY,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_revoked_refresh_expires ON revoked_refresh_token (expires_at);
