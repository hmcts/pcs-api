-- Record the enforcement type of an application in its own column. It is set when the application is submitted
-- and stays null while the application is a draft.
ALTER TABLE public.enf_application ADD COLUMN type VARCHAR(30);

-- The application no longer writes the enforcement_order JSON. The column is kept, nullable, so instances still
-- running the previous release can load the table during the rollout. It is dropped in a later migration.
ALTER TABLE public.enf_application ALTER COLUMN enforcement_order DROP NOT NULL;
