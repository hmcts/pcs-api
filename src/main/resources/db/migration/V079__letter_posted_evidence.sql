-- A print-ready letter's evidence as posted (the only part of a letter changed for printing), kept as a document on
-- the case, and SHA-256s of the whole letter as posted and of the kept evidence. Empty for letters posted before
-- evidence was kept, posted without evidence, or merged as uploaded.
ALTER TABLE letter
    ADD COLUMN evidence_document_id UUID REFERENCES document (id) ON DELETE SET NULL,
    ADD COLUMN letter_sha256        VARCHAR(64),
    ADD COLUMN evidence_sha256      VARCHAR(64);
