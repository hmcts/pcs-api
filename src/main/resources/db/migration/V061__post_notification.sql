-- A letter PCS posted to a party through bulk print: one row per envelope per recipient. Filled from the
-- PACK_SENT row written when Send Letter accepts the letter; that row also lists the documents enclosed.
CREATE TABLE post_notification (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    activity_log_id INTEGER NOT NULL UNIQUE REFERENCES claim_activity_log (id) ON DELETE CASCADE,
    case_id         UUID NOT NULL REFERENCES pcs_case (id),
    party_id        UUID REFERENCES party (id),
    letter_type     VARCHAR NOT NULL,
    -- Send Letter's id for the letter. Not unique: it answers an identical request with the letter it already has.
    send_letter_id  UUID NOT NULL,
    sent_at         TIMESTAMP NOT NULL
);

CREATE INDEX idx_post_notification_case_id ON post_notification (case_id);
CREATE INDEX idx_post_notification_send_letter_id ON post_notification (send_letter_id);
