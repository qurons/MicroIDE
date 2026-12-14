-- MI-142: immutable project version snapshots for version history and restore-as-copy.
CREATE TABLE project_snapshot (
    id                uuid         PRIMARY KEY,
    project_id        uuid         NOT NULL REFERENCES project (id) ON DELETE CASCADE,
    version           bigint       NOT NULL,
    source_sha256     text         NOT NULL,
    source_object_key text         NOT NULL,
    size_bytes        bigint       NOT NULL,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (project_id, version)
);

CREATE INDEX idx_project_snapshot_project ON project_snapshot (project_id, version DESC);
