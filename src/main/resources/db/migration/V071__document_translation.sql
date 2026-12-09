-- A document waiting to be translated: pending until its translated document arrives, or it is cancelled because the
-- document no longer goes out.
CREATE TABLE document_translation (
    id                     uuid PRIMARY KEY,
    document_id            uuid        NOT NULL REFERENCES document (id),
    from_language          varchar(20) NOT NULL CHECK (from_language IN ('ENGLISH', 'WELSH', 'ENGLISH_AND_WELSH')),
    to_language            varchar(20) NOT NULL CHECK (to_language IN ('ENGLISH', 'WELSH')),
    translated_document_id uuid UNIQUE REFERENCES document (id),
    requested_at           timestamptz NOT NULL,
    translated_at          timestamptz,
    cancelled_at           timestamptz,
    UNIQUE (document_id, to_language)
);
