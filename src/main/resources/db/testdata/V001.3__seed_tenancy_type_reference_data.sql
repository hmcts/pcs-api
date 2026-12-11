-- HDPI-8826 test scaffolding (NOT a deliverable): seed the tenancy_type reference-data cache for local
-- dev so tenancy_licence.tenancy_type_key (a FK) can be written and resolved to a label. Ticket HDPI-9562's
-- sync owns the real data; it does not run locally. Keys are the real AAA3 MRD keys (CRD category tenancyType).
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
