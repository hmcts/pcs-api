ALTER TABLE public.party
  ADD COLUMN IF NOT EXISTS entity_role_code_key VARCHAR(64) CONSTRAINT party_entity_role_code_key_fk REFERENCES public.entity_role_code (key);

ALTER TABLE public.claim_party
  DROP COLUMN IF EXISTS entity_role_code_key;

ALTER TABLE public.entity_role_code
  ADD COLUMN IF NOT EXISTS lov_order INTEGER;

INSERT INTO public.entity_role_code (key, value_en, value_cy, lov_order, active)
VALUES
  ('APEL', 'Appellant', 'Apelydd', NULL, 'YES'),
  ('BARR', 'Barrister', 'Bargyfreithiwr', NULL, 'YES'),
  ('CLAI', 'Claimant', 'Hawlydd', NULL, 'YES'),
  ('DEFE', 'Defendant', 'Diffynnydd', NULL, 'YES'),
  ('DUTA', 'Duty Advisor', NULL, NULL, 'YES'),
  ('EXPR', 'Expert', NULL, NULL, 'YES'),
  ('INTP', 'Interpreter', 'Cyfieithydd ar y Pryd', NULL, 'YES'),
  ('LGRP', 'Legal Representative', 'Cynrychiolydd Cyfreithiol', NULL, 'YES'),
  ('LIFR', 'Litigation Friend', 'Cyfaill cyfreitha', NULL, 'YES'),
  ('OTPA', 'Other Party', 'Parti Arall', NULL, 'YES'),
  ('PART', 'Party', 'Parti', NULL, 'YES'),
  ('WITN', 'Witness', 'Tyst', NULL, 'YES')
ON CONFLICT (key) DO NOTHING;