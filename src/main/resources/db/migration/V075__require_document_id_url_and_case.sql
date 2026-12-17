-- Every document is a DM Store file on a case. V073 filled in the missing ids and cases and removed the blank
-- rows; saving has set all three since that release, so make them required.
ALTER TABLE document
    ALTER COLUMN document_id SET NOT NULL,
    ALTER COLUMN url SET NOT NULL,
    ALTER COLUMN case_id SET NOT NULL;
