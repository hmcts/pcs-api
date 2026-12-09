-- Replaces the index of the unique constraint that V068 drops.
-- If interrupted, inspect and drop the index with DROP INDEX CONCURRENTLY, repair failed Flyway history if needed,
-- then retry.

CREATE INDEX CONCURRENTLY idx_case_bundles_case_id_case_revision
    ON public.case_bundles (case_id, case_revision);
