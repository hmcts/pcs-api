INSERT INTO postcode_court_mapping (postcode, epims_id, legislative_country, effective_from, effective_to, audit)
VALUES ('W3 7RX', 20262, 'England', '2025-01-01', '2035-04-01', '{}'::jsonb),
       ('W3 6RS', 36791, 'England', '2025-02-01', NULL, '{}'::jsonb),
       ('W3 6RT', 36791, 'England', '2025-02-01', '2025-07-01', '{}'::jsonb),
       ('RH14', 20262, 'England', '2025-01-01', '2035-04-01', '{}'::jsonb),
       ('CF61 1ZH', 28837, 'Wales', '2035-01-01', NULL, '{}'::jsonb),
       ('RH13', 20262, 'England', '2025-01-01', '2035-04-01', '{}'::jsonb),
       ('RH13', 36791, 'England', '2025-02-01', NULL, '{}'::jsonb),
       ('M13 9PL', 144641, 'England', '2025-04-01', '2035-04-01', '{}'::jsonb),
       ('TST1 9BC', 1000, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('tst2 9BC', 1000, 'England', '2025-01-01', '2025-12-31', '{}'::jsonb),
       (' TsT3    9 B C ', 1000, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('SY132LH', 20262, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('SY132LH', 28837, 'Wales', '2025-01-01', NULL, '{}'::jsonb),
       ('TD151', 144641, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('TD151', 425094, 'Scotland', '2025-01-01', NULL, '{}'::jsonb),
       ('CH14Q', 20262, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('CH14Q', 99999, 'Wales', '2025-01-01', NULL, '{}'::jsonb),
       ('CH14QJ', 20262, 'England', '2025-01-01', '2025-07-14', '{}'::jsonb),
       ('CH14QJ', 99999, 'Wales', '2025-01-01', NULL, '{}'::jsonb),
       ('TD151UU', 212121, 'England', '2025-01-01', '2025-07-13', '{}'::jsonb),
       ('TD151UU', 313131, 'Scotland', '2025-01-01', NULL, '{}'::jsonb),
       ('DN551P', 40001, 'Wales', '2025-01-01', NULL, '{}'::jsonb),
       ('DN551P', 40003, 'Wales', '2025-01-01', NULL, '{}'::jsonb),
       ('DN551P', 999985, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('DN551P', 999984, 'England', '2025-01-01', NULL, '{}'::jsonb),
       ('SY10', 28837, 'Wales', '2025-01-01', '2025-06-01', '{}'::jsonb),
       ('SY10', 46246, 'England', '2025-01-01', '2025-06-01', '{}'::jsonb),
       ('LD7', 28837, 'Wales', '2035-01-01', '2035-06-01', '{}'::jsonb),
       ('LD7', 46246, 'England', '2025-01-01', '2025-06-01', '{}'::jsonb)
ON CONFLICT (postcode, epims_id) DO NOTHING;


INSERT INTO eligibility_whitelisted_epim (epims_id, eligible_from, audit) VALUES
    (20262, '2025-07-14', '{}'::jsonb),
    (36791, '2025-07-14', '{}'::jsonb),
    (28837, '2025-07-14', '{}'::jsonb),
    (425094, '2025-07-14', '{}'::jsonb)
ON CONFLICT (epims_id) DO NOTHING;


-- HDPI-8826 test scaffolding (NOT a deliverable): seed the tenancy_type reference-data cache so that
-- tenancy_licence.tenancy_type_key (a FK) can be written and resolved. Ticket HDPI-9562's sync populates
-- these tables for real; it does not run in tests. Keys are the real AAA3 MRD keys (CRD category tenancyType).
INSERT INTO tenancy_type (key, value_en, value_cy, lov_order, active) VALUES
    ('AAA3-ATY', 'Assured tenancy', 'Tenantiaeth sicr', 1, 'YES'),
    ('AAA3-STY', 'Secure tenancy', 'Tenantiaeth ddiogel', 2, 'YES'),
    ('AAA3-ITY', 'Introductory tenancy', 'Tenantiaeth ragarweiniol', 3, 'YES'),
    ('AAA3-FTY', 'Flexible tenancy', 'Tenantiaeth hyblyg', 4, 'YES'),
    ('AAA3-DTY', 'Demoted tenancy', 'Tenantiaeth wedi''i Israddio', 5, 'YES'),
    ('AAA3-SEC', 'Secure contract', 'Tenantiaeth ddiogel', 6, 'YES'),
    ('AAA3-STN', 'Standard contract', 'Tenantiaeth safonol', 7, 'YES'),
    ('AAA3-OTH', 'Other', 'Arall', 8, 'YES')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: seed entity_role_code (real AAA3 keys, CRD category EntityRoleCode) for
-- claim_party.entity_role_code_key. UNDERLESSEE_OR_MORTGAGEE has no AAA3 catalogue key yet (placeholder).
INSERT INTO entity_role_code (key, value_en, value_cy, active) VALUES
    ('CLAI', 'Claimant', 'Hawlydd', 'YES'),
    ('DEFE', 'Defendant', 'Diffynnydd', 'YES'),
    ('LIFR', 'Litigation Friend', 'Cyfaill cyfreitha', 'YES'),
    ('TODO-entityRoleCode-UNDERLESSEE_OR_MORTGAGEE', 'Underlessee or mortgagee', 'Is-lesddeiliad neu forgeisai', 'YES')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: seed claimant_type (real AAA3 keys, CRD category claimantType) for
-- claim_party.claimant_type_key.
INSERT INTO claimant_type (key, value_en, value_cy, active) VALUES
    ('AAA3-PLD', 'Private Landlord', 'Landlord Preifat', 'YES'),
    ('AAA3-SHS', 'Social Housing', 'Tai Cymdeithasol', 'YES'),
    ('AAA3-RCL', 'Registered Community Landlord', 'Landlord Cymunedol Cofrestredig', 'YES'),
    ('AAA3-MPL', 'Mortgage Lender', 'Benthyciwr Morgeisi', 'YES'),
    ('AAA3-OTH', 'Other', 'Arall', 'YES')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: the real AAA3 hearing_type rows (AAA3-FPH/APP/AFP) already exist from V038.
-- HearingType.OTHER has no AAA3 catalogue key yet, so seed just that placeholder for the FK.
INSERT INTO hearing_type (key, value_en, value_cy, lov_order, active) VALUES
    ('TODO-hearingType-OTHER', 'Other', 'Arall', 99, 'YES')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: seed claim_type (real AAA3 keys, CRD category claimType) for claim.claim_type_key.
INSERT INTO claim_type (key, value_en, value_cy, lov_order, active) VALUES
    ('AAA3-PLD', 'Standard Possession Claim (Private Landlord - England)', NULL, 1, 'YES'),
    ('AAA3-WPL', 'Standard Possession Claim (Private Landlord - Wales)', NULL, 2, 'YES'),
    ('AAA3-SLD', 'Standard Possession Claim (Social Landlord - England)', NULL, 3, 'YES'),
    ('AAA3-WSL', 'Standard Possession Claim (Social Landlord - Wales)', NULL, 4, 'YES'),
    ('AAA3-MOR', 'Standard Possession Claim (Mortgage)', NULL, 5, 'YES')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: seed ground_type + ground_subtype (real AAA3 keys from the HDPI-8828
-- crosswalk) for claim_ground.grounds_type_key and the claim_ground_subtype join table.
INSERT INTO ground_type (key, value_en, value_cy, active) VALUES
    ('AAA3-grounds-001', 'Serious rent arrears (ground 8)', NULL, 'YES'),
    ('AAA3-grounds-010', 'Owner occupier (ground 1)', NULL, 'YES'),
    ('AAA3-grounds-017', 'Ground 1: Rent arrears or breach of the tenancy', NULL, 'YES'),
    ('AAA3-grounds-028', 'Landlord works', NULL, 'YES'),
    ('AAA3-grounds-038', 'Any rent arrears (ground 10)', NULL, 'YES'),
    ('AAA3-grounds-039', 'Persistent delay in paying rent (ground 11)', NULL, 'YES'),
    ('AAA3-grounds-040', 'Breach of tenancy (ground 12)', NULL, 'YES'),
    ('AAA3-grounds-041', 'Deterioration of property (ground 13)', NULL, 'YES'),
    ('AAA3-grounds-042', 'Anti-social behaviour (ground 14)', NULL, 'YES'),
    ('AAA3-grounds-051', 'Breach of contract (section 157)', NULL, 'YES')
ON CONFLICT (key) DO NOTHING;

INSERT INTO ground_subtype (key, value_en, value_cy, parent_category, parent_key, active) VALUES
    ('AAA3-sub-grounds-001', 'Rent arrears', NULL, 'GroundsType', 'AAA3-grounds-017', 'YES'),
    ('AAA3-sub-grounds-002', 'Breach of tenancy', NULL, 'GroundsType', 'AAA3-grounds-017', 'YES')
ON CONFLICT (key) DO NOTHING;
