-- MI-110 / MI-114 / MI-115: durable PostgreSQL tables for cloud build jobs and ordered build logs.
CREATE TABLE build_job (
    id                 text         PRIMARY KEY,
    owner_id           text         NOT NULL,
    board_fqbn         text         NOT NULL,
    source_ref         text         NOT NULL,
    status             text         NOT NULL,
    idempotency_key    text,
    created_at         timestamptz  NOT NULL,
    started_at         timestamptz,
    finished_at        timestamptz,
    artifact_object_id text,
    error              text,
    correlation_id     text
);

CREATE UNIQUE INDEX idx_build_job_owner_idempotency
    ON build_job (owner_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX idx_build_job_owner_created ON build_job (owner_id, created_at DESC);

CREATE TABLE build_log (
    build_id   text         NOT NULL REFERENCES build_job (id) ON DELETE CASCADE,
    seq        bigint       NOT NULL,
    at         timestamptz  NOT NULL,
    level      text         NOT NULL,
    message    text         NOT NULL,
    PRIMARY KEY (build_id, seq)
);
