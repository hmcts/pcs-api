-- HDPI-8826 test scaffolding (NOT a deliverable): seed claim_type reference-data cache for local dev so
-- claim.claim_type_key (a FK) can be written. Keys are the real AAA3 MRD keys (CRD category claimType).
-- Ticket HDPI-9562's sync owns the real data.
INSERT INTO claim_type (key, value_en, value_cy, lov_order, active) VALUES
    ('AAA3-PLD', 'Standard Possession Claim (Private Landlord - England)', NULL, 1, 'YES'),
    ('AAA3-WPL', 'Standard Possession Claim (Private Landlord - Wales)', NULL, 2, 'YES'),
    ('AAA3-SLD', 'Standard Possession Claim (Social Landlord - England)', NULL, 3, 'YES'),
    ('AAA3-WSL', 'Standard Possession Claim (Social Landlord - Wales)', NULL, 4, 'YES'),
    ('AAA3-MOR', 'Standard Possession Claim (Mortgage)', NULL, 5, 'YES')
ON CONFLICT (key) DO NOTHING;
