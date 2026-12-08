-- HDPI-2544: draft enforcement application reminder email.

-- Record which email each notification is, and the enforcement application it is about.
-- Emails sent before this have no template recorded.
-- The foreign key is NOT VALID so adding it does not scan case_notification under this migration's lock:
-- every existing row has a null enf_application_id, and new rows are still checked.
-- The index on enf_application_id is built concurrently in V070.
ALTER TABLE public.case_notification
    ADD COLUMN template VARCHAR(100),
    ADD COLUMN enf_application_id UUID,
    ADD CONSTRAINT case_notification_enf_application_id_fkey
        FOREIGN KEY (enf_application_id) REFERENCES public.enf_application (id) ON DELETE SET NULL NOT VALID;

-- Who last saved or submitted the application, so the reminder goes to them (a legal rep if one saved it),
-- and when the reminder was last sent, so it is sent once per save.
ALTER TABLE public.enf_application
    ADD COLUMN last_saved_by_user_id VARCHAR(64),
    ADD COLUMN last_saved_by_email VARCHAR(255),
    ADD COLUMN last_saved_by_first_name VARCHAR(255),
    ADD COLUMN last_saved_by_last_name VARCHAR(255),
    ADD COLUMN draft_reminder_sent_at TIMESTAMP WITHOUT TIME ZONE;
