-- V078 records each DM Store file once. Test environments hold many document rows that share a file, because
-- the e2e suite used to attach one upload to every case it created; prod has none. On a test environment, keep
-- the first row recorded for each file and delete the others, unlinking what points at them. Elsewhere, stop
-- if any file is shared, before V078 tries to build its index.
DO $$
BEGIN
    IF NOT ('${deploymentEnvironment}' IN ('aat', 'demo', 'perftest', 'ithc', 'local')
            OR '${deploymentEnvironment}' LIKE 'pcs-api-pr-%') THEN
        IF EXISTS (SELECT 1 FROM document WHERE document_id IS NOT NULL GROUP BY document_id HAVING count(*) > 1) THEN
            RAISE EXCEPTION 'document rows share a DM Store file in %; resolve them before V078',
                '${deploymentEnvironment}';
        END IF;
        RETURN;
    END IF;

    CREATE TEMPORARY TABLE shared_document ON COMMIT DROP AS
    SELECT id
    FROM (
        SELECT id, row_number() OVER (PARTITION BY document_id ORDER BY submitted_date, id) AS position
        FROM document
        WHERE document_id IS NOT NULL
    ) d
    WHERE position > 1;
    ALTER TABLE shared_document ADD PRIMARY KEY (id);

    -- Without these, deleting each row would scan both tables for references to it.
    CREATE INDEX tmp_general_application_submission_document_id
        ON general_application (submission_document_id);
    CREATE INDEX tmp_party_attribute_assertion_evidence_document_id
        ON party_attribute_assertion (evidence_document_id);

    DELETE FROM claim_document cd USING shared_document s WHERE cd.document_id = s.id;
    UPDATE claim SET claim_form_document_id = NULL
        WHERE claim_form_document_id IN (SELECT id FROM shared_document);
    UPDATE defendant_response SET submission_document_id = NULL
        WHERE submission_document_id IN (SELECT id FROM shared_document);
    UPDATE general_application SET submission_document_id = NULL
        WHERE submission_document_id IN (SELECT id FROM shared_document);
    UPDATE party_attribute_assertion SET evidence_document_id = NULL
        WHERE evidence_document_id IN (SELECT id FROM shared_document);
    UPDATE orders SET document_id = NULL
        WHERE document_id IN (SELECT id FROM shared_document);
    DELETE FROM document d USING shared_document s WHERE d.id = s.id;

    DROP INDEX tmp_general_application_submission_document_id;
    DROP INDEX tmp_party_attribute_assertion_evidence_document_id;
END
$$;
