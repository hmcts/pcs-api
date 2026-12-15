-- Give every reference-data table the same shape as an entry in the CRD list-of-values
-- response, so a single sync can write all of them without per-table column handling.
--
-- Shape after this migration:
--   key, value_en, value_cy, lov_order, parent_category, parent_key,
--   active (NOT NULL), created_date, last_modified_date
--
-- active changes from yes_no to VARCHAR(1) and holds 'Y' or 'N'.
-- Seeded rows are all 'YES' and become 'Y'; anything else becomes 'N' until the next sync.
-- entity_role_code is already VARCHAR(1) holding 'Y' / 'N' (V070), so 'Y' is kept as well.
-- active is cast to text because the yes_no enum can't be compared with 'Y'.

-- hearing_subchannel is the only table that spelt the parent columns without underscores.
ALTER TABLE public.hearing_subchannel RENAME COLUMN parentcategory TO parent_category;
ALTER TABLE public.hearing_subchannel RENAME COLUMN parentkey TO parent_key;

DO $$
DECLARE
  ref_table text;
BEGIN
  FOREACH ref_table IN ARRAY ARRAY[
    'actual_cancellation_reason', 'actual_part_heard_reason', 'additional_roles',
    'auto_list_change_reasons', 'case_management_cancellation_reason', 'change_reasons',
    'claim_type', 'claimant_type', 'custody_status', 'entity_role_code', 'facilities',
    'ground_subtype', 'ground_type', 'hearing_case_subtype', 'hearing_case_type',
    'hearing_channel', 'hearing_priority', 'hearing_subchannel', 'hearing_type',
    'interpreter_language', 'judge_type', 'listing_status', 'party_relationship_type',
    'sign_language', 'tenancy_type', 'unavailable_type'
  ]
  LOOP
    EXECUTE format(
      'ALTER TABLE public.%I
         ADD COLUMN IF NOT EXISTS value_cy           VARCHAR(128),
         ADD COLUMN IF NOT EXISTS lov_order          INTEGER,
         ADD COLUMN IF NOT EXISTS parent_category    VARCHAR(64),
         ADD COLUMN IF NOT EXISTS parent_key         VARCHAR(64),
         ADD COLUMN IF NOT EXISTS created_date       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
         ADD COLUMN IF NOT EXISTS last_modified_date TIMESTAMP WITHOUT TIME ZONE,
         ALTER COLUMN active TYPE VARCHAR(1)
           USING CASE WHEN active::text IN (''YES'', ''Y'') THEN ''Y'' ELSE ''N'' END,
         ALTER COLUMN active SET NOT NULL',
      ref_table);
  END LOOP;
END
$$;
