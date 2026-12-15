-- Each DM Store file is recorded once.
-- If interrupted, inspect and drop the index with DROP INDEX CONCURRENTLY, repair failed Flyway history if needed,
-- then retry.

CREATE UNIQUE INDEX CONCURRENTLY uq_document_document_id
    ON public.document (document_id);
