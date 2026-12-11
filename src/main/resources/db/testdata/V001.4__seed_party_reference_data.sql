-- HDPI-8826 test scaffolding (NOT a deliverable): seed entity_role_code and claimant_type reference-data
-- caches for local dev so claim_party.entity_role_code_key / claimant_type_key (FKs) can be written and
-- resolved. Ticket HDPI-9562's sync owns the real data. Keys are the real AAA3 MRD keys, except
-- UNDERLESSEE_OR_MORTGAGEE which has no AAA3 EntityRoleCode catalogue key yet (placeholder).
INSERT INTO entity_role_code (key, value_en, value_cy, active) VALUES
    ('CLAI', 'Claimant', 'Hawlydd', 'YES'),
    ('DEFE', 'Defendant', 'Diffynnydd', 'YES'),
    ('LIFR', 'Litigation Friend', 'Cyfaill cyfreitha', 'YES'),
    ('TODO-entityRoleCode-UNDERLESSEE_OR_MORTGAGEE', 'Underlessee or mortgagee', 'Is-lesddeiliad neu forgeisai', 'YES')
ON CONFLICT (key) DO NOTHING;

INSERT INTO claimant_type (key, value_en, value_cy, active) VALUES
    ('AAA3-PLD', 'Private Landlord', 'Landlord Preifat', 'YES'),
    ('AAA3-SHS', 'Social Housing', 'Tai Cymdeithasol', 'YES'),
    ('AAA3-RCL', 'Registered Community Landlord', 'Landlord Cymunedol Cofrestredig', 'YES'),
    ('AAA3-MPL', 'Mortgage Lender', 'Benthyciwr Morgeisi', 'YES'),
    ('AAA3-OTH', 'Other', 'Arall', 'YES')
ON CONFLICT (key) DO NOTHING;
