-- MI-101 baseline migration. Flyway applies this on a fresh database.
-- Table/column choices are a starting point for MI-140 (project backend CRUD); owner is a plain reference
-- until the identity/auth model (MI-103) fixes the user key type.

CREATE TABLE project (
    id         uuid         PRIMARY KEY,
    owner_id   text         NOT NULL,
    name       text         NOT NULL,
    board_fqbn text,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX idx_project_owner   ON project (owner_id);
CREATE INDEX idx_project_created ON project (created_at DESC);
