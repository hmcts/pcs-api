-- Every translation on a case is a row here, linking its source document to its translated document.
-- A translation of something not on the case has no source document, only a description of it.
ALTER TABLE document_translation ADD COLUMN case_id uuid REFERENCES pcs_case (id);
UPDATE document_translation t SET case_id = d.case_id FROM document d WHERE d.id = t.document_id;
ALTER TABLE document_translation ALTER COLUMN case_id SET NOT NULL;
CREATE INDEX idx_document_translation_case_id ON document_translation (case_id);

ALTER TABLE document_translation ALTER COLUMN document_id DROP NOT NULL;
ALTER TABLE document_translation ADD COLUMN source_description varchar(75);
ALTER TABLE document_translation ADD CONSTRAINT document_translation_has_source
    CHECK (document_id IS NOT NULL OR source_description IS NOT NULL);

-- Whether parties see the source document only once it is translated, as for an order. A party's own submission
-- needing translation stays visible to them.
ALTER TABLE document_translation ADD COLUMN withholds_source boolean NOT NULL DEFAULT false;
UPDATE document_translation SET withholds_source = true;
