-- The case bundle and document lookups find documents by their DM Store id.
-- If interrupted, inspect and drop the index with DROP INDEX CONCURRENTLY, repair failed Flyway history if needed,
-- then retry.

CREATE INDEX CONCURRENTLY idx_document_document_id
    ON public.document (document_id);
