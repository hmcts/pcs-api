-- What a print-ready letter carried after its coversheet, covering letter and access code letters, kept as a
-- document on the case (never the access code letters themselves), and SHA-256s of the letter as posted and of
-- the kept contents. Empty for letters posted before contents were kept, or merged as uploaded.
ALTER TABLE letter
    ADD COLUMN contents_document_id UUID REFERENCES document (id),
    ADD COLUMN letter_sha256        VARCHAR(64),
    ADD COLUMN contents_sha256      VARCHAR(64);
