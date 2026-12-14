-- MI-140: source-artifact tracking columns on the project table created in V1.
ALTER TABLE project ADD COLUMN source_sha256 text;
ALTER TABLE project ADD COLUMN source_object_key text;
