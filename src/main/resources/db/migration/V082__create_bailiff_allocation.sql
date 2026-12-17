-- Keep allocation independent of scheduling: a bailiff is assigned before the eviction date is known.
CREATE TABLE public.bailiff_allocation (
    id                INTEGER NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    enf_warrant_id    INTEGER NOT NULL REFERENCES public.enf_warrant (id),
    allocated_bailiff TEXT NOT NULL,
    bailiff_name      TEXT NOT NULL,
    bailiff_email     TEXT,
    bailiff_role      TEXT NOT NULL,
    start_date        TIMESTAMP WITH TIME ZONE NOT NULL,
    end_date          TIMESTAMP WITH TIME ZONE,
    CONSTRAINT bailiff_allocation_valid_dates CHECK (end_date IS NULL OR end_date >= start_date)
);

CREATE INDEX idx_bailiff_allocation_enf_warrant_id ON public.bailiff_allocation (enf_warrant_id);
CREATE UNIQUE INDEX bailiff_allocation_one_active_per_warrant
    ON public.bailiff_allocation (enf_warrant_id) WHERE end_date IS NULL;

ALTER TABLE public.enf_application
    ALTER COLUMN state TYPE VARCHAR(50);
