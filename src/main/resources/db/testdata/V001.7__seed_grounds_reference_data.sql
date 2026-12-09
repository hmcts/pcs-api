-- HDPI-8826 test scaffolding (NOT a deliverable): seed ground_type + ground_subtype caches for local dev
-- so claim_ground.grounds_type_key and the claim_ground_subtype join table (FKs) can be written. Keys are
-- the real AAA3 MRD keys from the HDPI-8828 crosswalk. Ticket HDPI-9562's sync owns the real data.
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
