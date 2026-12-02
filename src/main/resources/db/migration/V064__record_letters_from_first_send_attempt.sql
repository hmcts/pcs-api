-- A letter is now recorded at its first attempt to send, not only once Send Letter accepts it. The nightly sweep
-- tries again until Send Letter accepts it, and each try is a PACK_SENT/PACK_FAILED attempt at that one letter.
-- send_letter_id is Send Letter's id, empty until it accepts the letter.

ALTER TABLE letter DROP COLUMN claim_activity_log_id;
ALTER TABLE letter RENAME COLUMN letter_id TO send_letter_id;
ALTER TABLE letter DROP CONSTRAINT letter_pkey;
ALTER TABLE letter ALTER COLUMN send_letter_id DROP NOT NULL;
ALTER TABLE letter ADD CONSTRAINT letter_send_letter_id_key UNIQUE (send_letter_id);
ALTER TABLE letter ADD COLUMN id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY;
ALTER TABLE letter
    ADD COLUMN case_id     UUID REFERENCES pcs_case (id),
    ADD COLUMN party_id    UUID REFERENCES party (id),
    ADD COLUMN letter_type VARCHAR,
    -- When PCS first tried to send it.
    ADD COLUMN created_at  TIMESTAMP;

ALTER TABLE claim_activity_log ADD COLUMN letter_id BIGINT REFERENCES letter (id);

-- Each PACK_SENT/PACK_FAILED row is an attempt at the letter its recipient and pack type next got from Send Letter,
-- or, after the last one Send Letter accepted, at a letter not sent yet.
CREATE TEMPORARY TABLE letter_attempt ON COMMIT DROP AS
SELECT id,
       case_id,
       party_id,
       details ->> 'packType' AS letter_type,
       created_at,
       CASE WHEN activity_type = 'PACK_SENT' THEN (details ->> 'letterId')::uuid END AS send_letter_id,
       count(*) FILTER (WHERE activity_type = 'PACK_SENT') OVER (
           PARTITION BY case_id, party_id, details ->> 'packType'
           ORDER BY created_at, id
           ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING) AS sends_before
FROM claim_activity_log
WHERE activity_type IN ('PACK_SENT', 'PACK_FAILED');

CREATE TEMPORARY TABLE letter_attempt_group ON COMMIT DROP AS
SELECT case_id, party_id, letter_type, sends_before,
       min(created_at) AS first_attempt_at,
       (array_agg(send_letter_id) FILTER (WHERE send_letter_id IS NOT NULL))[1] AS send_letter_id
FROM letter_attempt
GROUP BY case_id, party_id, letter_type, sends_before;

-- Letters Send Letter accepted: who and what, from the first attempt at them.
UPDATE letter
SET case_id     = attempt_group.case_id,
    party_id    = attempt_group.party_id,
    letter_type = attempt_group.letter_type,
    created_at  = attempt_group.first_attempt_at
FROM (SELECT DISTINCT ON (send_letter_id) *
      FROM letter_attempt_group
      WHERE send_letter_id IS NOT NULL
      ORDER BY send_letter_id, first_attempt_at) attempt_group
WHERE letter.send_letter_id = attempt_group.send_letter_id;

-- Letters still to be accepted: the failures since each recipient's last accepted letter of that type.
INSERT INTO letter (case_id, party_id, letter_type, created_at, status)
SELECT case_id, party_id, letter_type, first_attempt_at, 'SEND_FAILED'
FROM letter_attempt_group
WHERE send_letter_id IS NULL;

UPDATE claim_activity_log
SET letter_id = letter.id
FROM letter_attempt
JOIN letter_attempt_group attempt_group
    ON attempt_group.case_id = letter_attempt.case_id
    AND attempt_group.party_id IS NOT DISTINCT FROM letter_attempt.party_id
    AND attempt_group.letter_type = letter_attempt.letter_type
    AND attempt_group.sends_before = letter_attempt.sends_before
JOIN letter ON letter.send_letter_id = attempt_group.send_letter_id
WHERE claim_activity_log.id = letter_attempt.id;

UPDATE claim_activity_log
SET letter_id = letter.id
FROM letter_attempt
JOIN letter_attempt_group attempt_group
    ON attempt_group.case_id = letter_attempt.case_id
    AND attempt_group.party_id IS NOT DISTINCT FROM letter_attempt.party_id
    AND attempt_group.letter_type = letter_attempt.letter_type
    AND attempt_group.sends_before = letter_attempt.sends_before
JOIN letter ON letter.send_letter_id IS NULL
    AND letter.case_id = attempt_group.case_id
    AND letter.party_id IS NOT DISTINCT FROM attempt_group.party_id
    AND letter.letter_type = attempt_group.letter_type
WHERE claim_activity_log.id = letter_attempt.id
  AND attempt_group.send_letter_id IS NULL;

ALTER TABLE letter
    ALTER COLUMN case_id SET NOT NULL,
    ALTER COLUMN letter_type SET NOT NULL,
    ALTER COLUMN created_at SET NOT NULL;

-- At most one letter waiting to be accepted per recipient and pack type: the sweep's next attempt is at that one.
CREATE UNIQUE INDEX ux_letter_unsent ON letter (case_id, party_id, letter_type) WHERE send_letter_id IS NULL;
CREATE INDEX idx_letter_case_id ON letter (case_id);
