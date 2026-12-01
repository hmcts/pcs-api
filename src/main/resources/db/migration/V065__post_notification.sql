-- A letter PCS posted to a party through bulk print: one row per envelope per recipient, copied from the
-- PACK_SENT row written when Send Letter accepted it (activity_log_id). That row also lists the documents enclosed.
--
-- No foreign keys, on purpose: adding one locks the table it points at against writes, and claim_activity_log is
-- written to straight after a letter is posted. Rows are only ever copied from claim_activity_log, which has them.
CREATE TABLE post_notification (
    activity_log_id INTEGER PRIMARY KEY,
    case_id         UUID NOT NULL,
    party_id        UUID,
    letter_type     VARCHAR NOT NULL,
    -- Send Letter's id for the letter. Not unique: it answers an identical request with the letter it already has.
    send_letter_id  UUID NOT NULL,
    sent_at         TIMESTAMP NOT NULL
);

CREATE INDEX idx_post_notification_case_id ON post_notification (case_id);
