-- Each organisation is held once, so concurrent links for it share one row rather than each inserting
-- their own. Linking inserts with ON CONFLICT (organisation_id), which needs this index.
-- If interrupted, inspect and drop uq_organisation_organisation_id with DROP INDEX CONCURRENTLY, repair failed
-- Flyway history if needed, then retry.

CREATE UNIQUE INDEX CONCURRENTLY uq_organisation_organisation_id
    ON public.organisation (organisation_id);
