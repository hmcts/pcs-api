-- The Notifications tab lists a case's emails; without this each case view scans the whole table.
-- If interrupted, inspect and drop the index with DROP INDEX CONCURRENTLY, repair failed Flyway history if needed,
-- then retry.

CREATE INDEX CONCURRENTLY idx_case_notification_case_id
    ON public.case_notification (case_id);
