-- Local dev only (classpath:db/testdata is only on the dev profile). Seeds the reference data tables that pcs-api
-- writes keys into, so the key columns (foreign keys) can be saved locally. In AAT and prod the HDPI-9562 sync fills
-- these tables from MRD. entity_role_code and hearing_type are already seeded by V070 and V038.
-- A repeatable migration, so it runs after all the versioned ones, once the tables exist in their final shape.

INSERT INTO tenancy_type (key, value_en, value_cy, lov_order, active) VALUES
    ('AAA3-ATY', 'Assured tenancy', 'Tenantiaeth sicr', 1, 'Y'),
    ('AAA3-STY', 'Secure tenancy', 'Tenantiaeth ddiogel', 2, 'Y'),
    ('AAA3-ITY', 'Introductory tenancy', 'Tenantiaeth ragarweiniol', 3, 'Y'),
    ('AAA3-FTY', 'Flexible tenancy', 'Tenantiaeth hyblyg', 4, 'Y'),
    ('AAA3-DTY', 'Demoted tenancy', 'Tenantiaeth wedi''i Israddio', 5, 'Y'),
    ('AAA3-SEC', 'Secure contract', 'Tenantiaeth ddiogel', 6, 'Y'),
    ('AAA3-STN', 'Standard contract', 'Tenantiaeth safonol', 7, 'Y'),
    ('AAA3-OTH', 'Other', 'Arall', 8, 'Y')
ON CONFLICT (key) DO NOTHING;

INSERT INTO claimant_type (key, value_en, value_cy, active) VALUES
    ('AAA3-PLD', 'Private Landlord', 'Landlord Preifat', 'Y'),
    ('AAA3-SHS', 'Social Housing', 'Tai Cymdeithasol', 'Y'),
    ('AAA3-RCL', 'Registered Community Landlord', 'Landlord Cymunedol Cofrestredig', 'Y'),
    ('AAA3-MPL', 'Mortgage Lender', 'Benthyciwr Morgeisi', 'Y'),
    ('AAA3-OTH', 'Other', 'Arall', 'Y')
ON CONFLICT (key) DO NOTHING;

INSERT INTO ground_type (key, value_en, value_cy, active) VALUES
    ('AAA3-grounds-001', 'Serious rent arrears (ground 8)', NULL, 'Y'),
    ('AAA3-grounds-010', 'Owner occupier (ground 1)', NULL, 'Y'),
    ('AAA3-grounds-017', 'Ground 1: Rent arrears or breach of the tenancy', NULL, 'Y'),
    ('AAA3-grounds-028', 'Landlord works', NULL, 'Y'),
    ('AAA3-grounds-038', 'Any rent arrears (ground 10)', NULL, 'Y'),
    ('AAA3-grounds-039', 'Persistent delay in paying rent (ground 11)', NULL, 'Y'),
    ('AAA3-grounds-040', 'Breach of tenancy (ground 12)', NULL, 'Y'),
    ('AAA3-grounds-041', 'Deterioration of property (ground 13)', NULL, 'Y'),
    ('AAA3-grounds-042', 'Anti-social behaviour (ground 14)', NULL, 'Y'),
    ('AAA3-grounds-051', 'Breach of contract (section 157)', NULL, 'Y')
ON CONFLICT (key) DO NOTHING;

INSERT INTO claim_type (key, value_en, value_cy, lov_order, active) VALUES
    ('AAA3-PLD', 'Standard Possession Claim (Private Landlord - England)', NULL, 1, 'Y'),
    ('AAA3-WPL', 'Standard Possession Claim (Private Landlord - Wales)', NULL, 2, 'Y'),
    ('AAA3-SLD', 'Standard Possession Claim (Social Landlord - England)', NULL, 3, 'Y'),
    ('AAA3-WSL', 'Standard Possession Claim (Social Landlord - Wales)', NULL, 4, 'Y'),
    ('AAA3-MOR', 'Standard Possession Claim (Mortgage)', NULL, 5, 'Y')
ON CONFLICT (key) DO NOTHING;

INSERT INTO ground_subtype (key, value_en, value_cy, parent_category, parent_key, active) VALUES
    ('AAA3-sub-grounds-001', 'Rent arrears', NULL, 'GroundsType', 'AAA3-grounds-017', 'Y'),
    ('AAA3-sub-grounds-002', 'Breach of tenancy', NULL, 'GroundsType', 'AAA3-grounds-017', 'Y')
ON CONFLICT (key) DO NOTHING;
