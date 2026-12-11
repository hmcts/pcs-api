-- Sub-grounds are stored in claim_ground_subtype (V069). This column stopped being mapped in the
-- release that added that table, and is dropped only now so that pods still running the
-- previous release never select a column that has gone.
ALTER TABLE public.claim_ground
  DROP COLUMN grounds_subtype_key;
