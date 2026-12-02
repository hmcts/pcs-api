-- The email as GOV.UK Notify sent it. Notify returns these when it accepts an email and only keeps them for its
-- retention period, so emails sent before this have none.
ALTER TABLE case_notification
    ADD COLUMN subject TEXT,
    ADD COLUMN body    TEXT;
