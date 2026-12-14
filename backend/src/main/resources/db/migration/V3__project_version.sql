-- MI-140 / MI-141: monotonic per-project version for mobile sync conflict detection.
ALTER TABLE project ADD COLUMN version bigint NOT NULL DEFAULT 1;
