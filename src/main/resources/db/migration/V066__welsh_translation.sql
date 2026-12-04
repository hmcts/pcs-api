-- An order or hearing notice issued on a case needing Welsh is held for the Welsh Language Unit (AWAITING) until the
-- unit uploads its Welsh version, which releases both (RELEASED). The Welsh version points at what it translates.
ALTER TABLE document ADD COLUMN welsh_translation varchar(20);
ALTER TABLE document ADD CONSTRAINT document_welsh_translation_check
    CHECK (welsh_translation IN ('AWAITING', 'RELEASED'));
ALTER TABLE document ADD COLUMN translation_of uuid REFERENCES document (id);
CREATE INDEX idx_document_translation_of ON document (translation_of);
