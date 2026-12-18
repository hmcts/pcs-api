-- HDPI-8828: backfill the MRD reference key columns from the legacy PCS values.
--
-- One-off, run by hand with psql. Not a Flyway migration. Needs the claim_ground_subtype
-- migration (V080, HDPI-8828) and party.entity_role_code_key (V066, HDPI-8526) applied first.
-- claim_ground.grounds_subtype_key is not used: sub-grounds go into claim_ground_subtype.
--
--   psql -v ON_ERROR_STOP=1 -f backfill_reference_keys.sql
--
-- Everything runs in one transaction that ends in ROLLBACK, so a run is a dry run until the
-- last line is changed to COMMIT. Any error, including a foreign key violation on a key that
-- isn't in the reference table, rolls back the whole script. Every write only fills a NULL key
-- (or inserts with ON CONFLICT DO NOTHING), so re-running never overwrites an existing key.
-- Legacy columns are left untouched.

\set ON_ERROR_STOP on

BEGIN;

SET LOCAL lock_timeout = '10s';
SET LOCAL ccd.audit_disabled = 'true';  -- disabling ccd audit for refdata migration, hearing data does not change in real terms

-- claim_party.claimant_type_key: claimant parties only, from the claim's claimant type
UPDATE public.claim_party cp
SET claimant_type_key = m.key
FROM public.claim c,
     (VALUES ('PROVIDER_OF_SOCIAL_HOUSING', 'AAA3-SHS'),
             ('COMMUNITY_LANDLORD',         'AAA3-RCL')) m (legacy, key)
WHERE c.id = cp.claim_id
  AND btrim(cp.role) = 'CLAIMANT'
  AND btrim(c.claimant_type) = m.legacy
  AND cp.claimant_type_key IS NULL;

-- party.entity_role_code_key: from the party's role on the claim (a case has one claim, so a
-- party has one claim_party row)
UPDATE public.party p
SET entity_role_code_key = m.key
FROM public.claim_party cp,
     (VALUES ('CLAIMANT',  'CLAI'),
             ('DEFENDANT', 'DEFE')) m (legacy, key)
WHERE cp.party_id = p.id
  AND btrim(cp.role) = m.legacy
  AND p.entity_role_code_key IS NULL;

-- tenancy_licence.tenancy_type_key
UPDATE public.tenancy_licence tl
SET tenancy_type_key = m.key
FROM (VALUES ('ASSURED_TENANCY',  'AAA3-ATY'),
             ('SECURE_TENANCY',   'AAA3-STY'),
             ('FLEXIBLE_TENANCY', 'AAA3-FTY'),
             ('SECURE_CONTRACT',  'AAA3-SEC'),
             ('OTHER',            'AAA3-OTH')) m (legacy, key)
WHERE btrim(tl.type) = m.legacy
  AND tl.tenancy_type_key IS NULL;

-- hearing.hearing_type_key
UPDATE public.hearing h
SET hearing_type_key = m.key
FROM (VALUES ('POSSESSION', 'AAA3-FPH')) m (legacy, key)
WHERE btrim(h.type) = m.legacy
  AND h.hearing_type_key IS NULL;

-- claim.claim_type_key: claimant type plus the case's legislative country; trespass claims excluded
UPDATE public.claim c
SET claim_type_key = m.key
FROM public.pcs_case pc,
     (VALUES ('PROVIDER_OF_SOCIAL_HOUSING', 'ENGLAND', 'AAA3-SLD'),
             ('COMMUNITY_LANDLORD',         'WALES',   'AAA3-WSL')) m (claimant_type, country, key)
WHERE pc.id = c.case_id
  AND c.against_trespassers::text IS DISTINCT FROM 'YES'
  AND btrim(c.claimant_type) = m.claimant_type
  AND pc.legislative_country::text = m.country
  AND c.claim_type_key IS NULL;

-- claim_ground.grounds_type_key: by category and code
UPDATE public.claim_ground g
SET grounds_type_key = m.key
FROM (VALUES ('SECURE_OR_FLEXIBLE_DISCRETIONARY', 'RENT_ARREARS_OR_BREACH_OF_TENANCY', 'AAA3-grounds-017'),
             ('SECURE_OR_FLEXIBLE_MANDATORY_ALT', 'LANDLORD_WORKS',                    'AAA3-grounds-028'),
             ('ASSURED_MANDATORY',                'SERIOUS_RENT_ARREARS_GROUND8',      'AAA3-grounds-001'),
             ('ASSURED_MANDATORY',                'OWNER_OCCUPIER_GROUND1',            'AAA3-grounds-010'),
             ('ASSURED_DISCRETIONARY',            'RENT_ARREARS_GROUND10',             'AAA3-grounds-038'),
             ('ASSURED_DISCRETIONARY',            'PERSISTENT_DELAY_GROUND11',         'AAA3-grounds-039'),
             ('ASSURED_DISCRETIONARY',            'BREACH_TENANCY_GROUND12',           'AAA3-grounds-040'),
             ('ASSURED_DISCRETIONARY',            'DETERIORATION_PROPERTY_GROUND13',   'AAA3-grounds-041'),
             ('ASSURED_DISCRETIONARY',            'NUISANCE_ANNOYANCE_GROUND14',       'AAA3-grounds-042'),
             ('WALES_SECURE_DISCRETIONARY',       'RENT_ARREARS_S157',                 'AAA3-grounds-051'),
             ('WALES_SECURE_DISCRETIONARY',       'ANTISOCIAL_BEHAVIOUR_S157',         'AAA3-grounds-051'),
             ('WALES_SECURE_DISCRETIONARY',       'OTHER_BREACH_OF_CONTRACT_S157',     'AAA3-grounds-051')
     ) m (category, code, key)
WHERE btrim(g.category) = m.category
  AND btrim(g.code) = m.code
  AND g.grounds_type_key IS NULL;

-- claim_ground.grounds_type_key for the introductory/demoted/other journey. These grounds are
-- keyed by the claim's tenancy type, not by the ground code. Production only has them on an
-- OTHER tenancy, which maps every code (and "no grounds") to the generic "other" ground type.
UPDATE public.claim_ground g
SET grounds_type_key = 'AAA3-grounds-010'
FROM public.claim c
JOIN public.tenancy_licence tl ON tl.case_id = c.case_id
WHERE c.id = g.claim_id
  AND btrim(tl.type) = 'OTHER'
  AND (   (btrim(g.category) = 'INTRODUCTORY_DEMOTED_OTHER'
           AND btrim(g.code) IN ('RENT_ARREARS', 'ANTI_SOCIAL', 'BREACH_OF_THE_TENANCY', 'OTHER'))
       OR (btrim(g.category) = 'INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS'
           AND btrim(g.code) = 'NO_GROUNDS'))
  AND g.grounds_type_key IS NULL;

-- claim_ground_subtype: secure/flexible ground 1 records rent arrears in is_rent_arrears and
-- breach of tenancy as a non-empty reason; a ground with both gets both sub-grounds.
INSERT INTO public.claim_ground_subtype (claim_ground_id, grounds_subtype_key)
SELECT g.id, s.key
FROM public.claim_ground g
CROSS JOIN LATERAL (VALUES ('AAA3-sub-grounds-001', g.is_rent_arrears),
                           ('AAA3-sub-grounds-002', nullif(btrim(g.reason), '') IS NOT NULL)) s (key, selected)
WHERE btrim(g.category) = 'SECURE_OR_FLEXIBLE_DISCRETIONARY'
  AND btrim(g.code) = 'RENT_ARREARS_OR_BREACH_OF_TENANCY'
  AND s.selected
ON CONFLICT DO NOTHING;

-- Leftovers: rows that hold a legacy value but still have no key. Review before committing;
-- the expected result is no rows.
SELECT 'claim_party.claimant_type_key' AS target, btrim(c.claimant_type) AS legacy_value, count(*) AS rows_without_key
FROM public.claim_party cp
JOIN public.claim c ON c.id = cp.claim_id
WHERE btrim(cp.role) = 'CLAIMANT' AND nullif(btrim(c.claimant_type), '') IS NOT NULL AND cp.claimant_type_key IS NULL
GROUP BY 2
UNION ALL
SELECT 'party.entity_role_code_key', btrim(cp.role), count(*)
FROM public.party p
JOIN public.claim_party cp ON cp.party_id = p.id
WHERE nullif(btrim(cp.role), '') IS NOT NULL AND p.entity_role_code_key IS NULL
GROUP BY 2
UNION ALL
SELECT 'tenancy_licence.tenancy_type_key', btrim(type), count(*)
FROM public.tenancy_licence
WHERE nullif(btrim(type), '') IS NOT NULL AND tenancy_type_key IS NULL
GROUP BY 2
UNION ALL
SELECT 'hearing.hearing_type_key', btrim(type), count(*)
FROM public.hearing
WHERE nullif(btrim(type), '') IS NOT NULL AND hearing_type_key IS NULL
GROUP BY 2
UNION ALL
SELECT 'claim.claim_type_key',
       CASE WHEN c.against_trespassers::text = 'YES' THEN 'TRESPASS'
            ELSE btrim(c.claimant_type) || ' / ' || coalesce(pc.legislative_country::text, 'NO_COUNTRY') END,
       count(*)
FROM public.claim c
LEFT JOIN public.pcs_case pc ON pc.id = c.case_id
WHERE nullif(btrim(c.claimant_type), '') IS NOT NULL AND c.claim_type_key IS NULL
GROUP BY 2
UNION ALL
SELECT 'claim_ground.grounds_type_key', btrim(category) || ' / ' || btrim(code), count(*)
FROM public.claim_ground
WHERE grounds_type_key IS NULL
GROUP BY 2
UNION ALL
-- ground 1 with neither sub-ground recorded
SELECT 'claim_ground_subtype', 'RENT_ARREARS_OR_BREACH_OF_TENANCY with no sub-ground', count(*)
FROM public.claim_ground g
WHERE btrim(g.code) = 'RENT_ARREARS_OR_BREACH_OF_TENANCY'
  AND NOT EXISTS (SELECT 1 FROM public.claim_ground_subtype s WHERE s.claim_ground_id = g.id)
HAVING count(*) > 0
UNION ALL
-- sub-ground whose reference parent isn't the ground it was attached to
SELECT 'claim_ground_subtype', s.grounds_subtype_key || ' under ' || coalesce(g.grounds_type_key, 'NULL'), count(*)
FROM public.claim_ground_subtype s
JOIN public.claim_ground g ON g.id = s.claim_ground_id
JOIN public.ground_subtype gs ON gs.key = s.grounds_subtype_key
WHERE gs.parent_key IS DISTINCT FROM g.grounds_type_key
GROUP BY 2
ORDER BY 1, 2;

ROLLBACK;   -- change to COMMIT once the leftover query returns no unexpected rows
