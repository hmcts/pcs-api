-- Each DM Store file is recorded once. The unique index serves the lookups that V074's index did.
-- If interrupted, inspect and drop uq_document_document_id with DROP INDEX CONCURRENTLY, repair failed Flyway history
-- if needed, then retry.

CREATE UNIQUE INDEX CONCURRENTLY uq_document_document_id
    ON public.document (document_id);

DROP INDEX CONCURRENTLY IF EXISTS public.idx_document_document_id;
