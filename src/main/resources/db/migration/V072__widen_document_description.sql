-- A translated document's description holds the "Other" text a caseworker types, which can be up to 75 characters.
ALTER TABLE document ALTER COLUMN description TYPE varchar(100);
