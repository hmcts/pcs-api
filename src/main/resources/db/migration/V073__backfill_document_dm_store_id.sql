-- Documents saved without their DM Store id (counterclaim attachments, party uploads and others) were left out of
-- the case bundle, which includes only documents with one. Take it from the document URL, as saving now does.
UPDATE document
SET document_id = substring(url FROM '/documents/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})')::uuid
WHERE document_id IS NULL
  AND url ~ '/documents/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}';

-- Enforcement documents were saved against the enforcement without their case.
UPDATE document d
SET case_id = c.case_id
FROM enf_case ec
JOIN claim c ON c.id = ec.claim_id
WHERE d.case_id IS NULL
  AND d.enf_case_id = ec.id;

UPDATE document d
SET case_id = ea.pcs_case_id
FROM enf_application ea
WHERE d.case_id IS NULL
  AND d.enf_application_id = ea.id;

-- Claim submissions before 9 October 2026 linked each claim to a blank document row instead of the real
-- document. Link those claims to their real documents, then remove the blank rows.
CREATE TEMPORARY TABLE blank_document ON COMMIT DROP AS
SELECT d.id
FROM document d
WHERE d.url IS NULL
  AND d.case_id IS NULL
  AND d.file_name IS NULL
  AND d.claim_id IS NULL
  AND d.party_id IS NULL
  AND d.general_application_id IS NULL
  AND d.counter_claim_id IS NULL
  AND d.defendant_response_id IS NULL
  AND d.enf_case_id IS NULL
  AND d.enf_application_id IS NULL
  AND d.hearing_id IS NULL;

INSERT INTO claim_document (claim_id, document_id)
SELECT DISTINCT d.claim_id, d.id
FROM claim_document cd
JOIN blank_document b ON b.id = cd.document_id
JOIN document d ON d.claim_id = cd.claim_id AND d.url IS NOT NULL
ON CONFLICT DO NOTHING;

DELETE FROM claim_document cd
USING blank_document b
WHERE cd.document_id = b.id;

DELETE FROM document d
USING blank_document b
WHERE d.id = b.id;

ALTER TABLE document
    ALTER COLUMN document_id SET NOT NULL,
    ALTER COLUMN url SET NOT NULL,
    ALTER COLUMN case_id SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_document_document_id ON document (document_id);
