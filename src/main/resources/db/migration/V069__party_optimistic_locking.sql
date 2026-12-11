-- Hibernate requires a non-null version for existing parties.
UPDATE public.party SET version = 0 WHERE version IS NULL;

ALTER TABLE public.party
    ALTER COLUMN version SET DEFAULT 0,
    ALTER COLUMN version SET NOT NULL;
