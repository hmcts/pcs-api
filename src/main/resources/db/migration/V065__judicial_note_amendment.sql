-- Who last amended a judicial note's text, and when, kept apart from the judge who created it.
ALTER TABLE judicial_note
    ADD COLUMN amended_by_user_id INTEGER REFERENCES user_name(id),
    ADD COLUMN amended_on TIMESTAMPTZ;
