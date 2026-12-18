-- Set the default first so ALTER TABLE holds its lock throughout the Flyway transaction.
ALTER TABLE public.party ALTER COLUMN version SET DEFAULT 0;

-- Hibernate does not initialise a null version on an existing party.
UPDATE public.party SET version = 0 WHERE version IS NULL;

-- Complete deferred constraint checks before changing the table definition.
SET CONSTRAINTS ALL IMMEDIATE;

ALTER TABLE public.party ALTER COLUMN version SET NOT NULL;
