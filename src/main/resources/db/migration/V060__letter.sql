-- A letter Send Letter accepted, and where it has got to. Each letter belongs to the PACK_SENT activity that
-- created it. Send Letter hands back the same letter for an identical request while that letter is still
-- waiting to be uploaded; that is one letter, so a later PACK_SENT row with the same id gets no letter of its
-- own and links to it only through details ->> 'letterId'.
CREATE TABLE letter (
    letter_id             UUID PRIMARY KEY,
    claim_activity_log_id INTEGER NOT NULL UNIQUE REFERENCES claim_activity_log (id) ON DELETE CASCADE,
    -- Who the letter was addressed to, as sent to Send Letter. Not known for letters sent before this table.
    recipient_name        VARCHAR,
    recipient_address     TEXT[],
    -- LetterStatus: Send Letter's status (CREATED, UPLOADED, POSTED, ABORTED, ...).
    status                VARCHAR NOT NULL,
    sent_to_print_at      TIMESTAMP,
    printed_at            TIMESTAMP,
    last_checked_at       TIMESTAMP
);

CREATE INDEX idx_letter_status ON letter (status);

-- Letters already sent, each against the first PACK_SENT row that got it; the status sync fills in where
-- each one has got to.
INSERT INTO letter (letter_id, claim_activity_log_id, status)
SELECT DISTINCT ON ((details ->> 'letterId')::uuid) (details ->> 'letterId')::uuid, id, 'CREATED'
FROM claim_activity_log
WHERE activity_type = 'PACK_SENT'
  AND status = 'SUCCESS'
  AND details ->> 'letterId' IS NOT NULL
ORDER BY (details ->> 'letterId')::uuid, id;
