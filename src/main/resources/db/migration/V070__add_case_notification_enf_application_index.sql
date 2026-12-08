-- Lets the enforcement application's notifications be looked up without scanning case_notification.
-- If interrupted, inspect and drop the index with DROP INDEX CONCURRENTLY, repair failed Flyway history if needed,
-- then retry.

CREATE INDEX CONCURRENTLY idx_case_notification_enf_application_id
    ON public.case_notification (enf_application_id);
