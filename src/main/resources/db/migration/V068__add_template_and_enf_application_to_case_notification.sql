-- Record which email each notification is, and the enforcement application it is about, so scheduled jobs
-- (such as the draft enforcement reminder) can tell whether an email has already been sent.
-- Emails sent before this have no template recorded.
ALTER TABLE public.case_notification
    ADD COLUMN template VARCHAR(100),
    ADD COLUMN enf_application_id UUID,
    ADD CONSTRAINT case_notification_enf_application_id_fkey
        FOREIGN KEY (enf_application_id) REFERENCES public.enf_application (id) ON DELETE SET NULL;

CREATE INDEX idx_case_notification_enf_application_id ON public.case_notification (enf_application_id);
