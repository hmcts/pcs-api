-- HDPI-9995 AC2: link the domain tables to the reference tables created in V080. The columns are
-- nullable; existing rows are backfilled in a separate change.

ALTER TABLE public.claim
  ADD COLUMN claim_outcome_type_key VARCHAR(64)
    CONSTRAINT claim_claim_outcome_type_key_fk REFERENCES public.claim_outcome_type (key);

ALTER TABLE public.general_application
  ADD COLUMN general_application_type_key VARCHAR(64)
    CONSTRAINT general_application_general_application_type_key_fk REFERENCES public.general_application_type (key);

ALTER TABLE public.enf_application
  ADD COLUMN enforcement_type_key VARCHAR(64)
    CONSTRAINT enf_application_enforcement_type_key_fk REFERENCES public.enforcement_type (key);
