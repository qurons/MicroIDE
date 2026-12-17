-- P1-07: Persist locked library dependencies on build_job so workers link the exact declared versions.
ALTER TABLE build_job
    ADD COLUMN IF NOT EXISTS locked_dependencies_json text NOT NULL DEFAULT '[]';
