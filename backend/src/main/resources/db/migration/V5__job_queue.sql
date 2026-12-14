-- MI-113: durable PostgreSQL job queue with atomic FOR UPDATE SKIP LOCKED claims and lease expiry recovery.
CREATE TABLE job_queue (
    id               text         PRIMARY KEY,
    type             text         NOT NULL,
    payload          text         NOT NULL,
    state            text         NOT NULL,
    attempts         integer      NOT NULL DEFAULT 0,
    max_attempts     integer      NOT NULL,
    worker_id        text,
    lease_expires_at timestamptz,
    last_error       text,
    created_at       timestamptz  NOT NULL,
    updated_at       timestamptz  NOT NULL
);

CREATE INDEX idx_job_queue_queued ON job_queue (created_at ASC, id ASC) WHERE state = 'QUEUED';
CREATE INDEX idx_job_queue_leased ON job_queue (lease_expires_at ASC) WHERE state = 'LEASED';
