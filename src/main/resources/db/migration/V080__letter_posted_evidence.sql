-- A letter's evidence as posted (the only part of a letter changed for printing), kept as a document on the case.
-- Only letters posted with evidence have a row; what else a letter carried is in its PACK_SENT activity.
CREATE TABLE letter_posted_evidence (
    letter_id   UUID PRIMARY KEY REFERENCES letter (letter_id) ON DELETE CASCADE,
    document_id UUID NOT NULL UNIQUE REFERENCES document (id) ON DELETE CASCADE
);
