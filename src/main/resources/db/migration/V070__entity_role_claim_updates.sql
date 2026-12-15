ALTER TABLE public.entity_role_code
  ADD COLUMN IF NOT EXISTS lov_order INTEGER,
  ALTER COLUMN active TYPE VARCHAR(1)
    USING CASE active WHEN 'YES' THEN 'Y' WHEN 'NO' THEN 'N' END,
  ADD CONSTRAINT entity_role_code_active_check CHECK (active IN ('Y', 'N'));

INSERT INTO public.entity_role_code (key, value_en, value_cy, lov_order, active)
VALUES
  ('APEL', 'Appellant', 'Apelydd', NULL, 'Y'),
  ('BARR', 'Barrister', 'Bargyfreithiwr', NULL, 'Y'),
  ('CLAI', 'Claimant', 'Hawlydd', NULL, 'Y'),
  ('DEFE', 'Defendant', 'Diffynnydd', NULL, 'Y'),
  ('DUTA', 'Duty Advisor', NULL, NULL, 'Y'),
  ('EXPR', 'Expert', NULL, NULL, 'Y'),
  ('INTP', 'Interpreter', 'Cyfieithydd ar y Pryd', NULL, 'Y'),
  ('LGRP', 'Legal Representative', 'Cynrychiolydd Cyfreithiol', NULL, 'Y'),
  ('LIFR', 'Litigation Friend', 'Cyfaill cyfreitha', NULL, 'Y'),
  ('OTPA', 'Other Party', 'Parti Arall', NULL, 'Y'),
  ('PART', 'Party', 'Parti', NULL, 'Y'),
  ('WITN', 'Witness', 'Tyst', NULL, 'Y')
ON CONFLICT (key) DO NOTHING;