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
    ('AAA3-ATY', 'Assured tenancy', 'Tenantiaeth sicr', 1, 'Y'),
    ('AAA3-STY', 'Secure tenancy', 'Tenantiaeth ddiogel', 2, 'Y'),
    ('AAA3-ITY', 'Introductory tenancy', 'Tenantiaeth ragarweiniol', 3, 'Y'),
    ('AAA3-FTY', 'Flexible tenancy', 'Tenantiaeth hyblyg', 4, 'Y'),
    ('AAA3-DTY', 'Demoted tenancy', 'Tenantiaeth wedi''i Israddio', 5, 'Y'),
    ('AAA3-SEC', 'Secure contract', 'Tenantiaeth ddiogel', 6, 'Y'),
    ('AAA3-STN', 'Standard contract', 'Tenantiaeth safonol', 7, 'Y'),
    ('AAA3-OTH', 'Other', 'Arall', 8, 'Y')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: seed claimant_type (real AAA3 keys, CRD category claimantType) for
-- claim_party.claimant_type_key.
INSERT INTO claimant_type (key, value_en, value_cy, active) VALUES
    ('AAA3-PLD', 'Private Landlord', 'Landlord Preifat', 'Y'),
    ('AAA3-SHS', 'Social Housing', 'Tai Cymdeithasol', 'Y'),
    ('AAA3-RCL', 'Registered Community Landlord', 'Landlord Cymunedol Cofrestredig', 'Y'),
    ('AAA3-MPL', 'Mortgage Lender', 'Benthyciwr Morgeisi', 'Y'),
    ('AAA3-OTH', 'Other', 'Arall', 'Y')
ON CONFLICT (key) DO NOTHING;

-- HDPI-8826 test scaffolding: seed ground_type (real AAA3 keys from the HDPI-8828 crosswalk) for
-- claim_ground.grounds_type_key.
INSERT INTO ground_type (key, value_en, value_cy, active) VALUES
    ('AAA3-grounds-001', 'Serious rent arrears (ground 8)', NULL, 'Y'),
    ('AAA3-grounds-002', 'Rent arrears (ground 10)', NULL, 'Y'),
    ('AAA3-grounds-003', 'Persistent delay in paying rent (ground 11)', NULL, 'Y'),
    ('AAA3-grounds-004', 'Rent arrears (ground 8)', NULL, 'Y'),
    ('AAA3-grounds-005', 'Sale of dwelling-house under rent-to-buy (ground 1B)', NULL, 'Y'),
    ('AAA3-grounds-006', 'Sale by mortgagee (ground 2)', NULL, 'Y'),
    ('AAA3-grounds-007', 'Possession when superior lease ends (ground 22A)', NULL, 'Y'),
    ('AAA3-grounds-008', 'Possession by superior landlord (ground 22D)', NULL, 'Y'),
    ('AAA3-grounds-009', 'Student accommodation (ground 4)', NULL, 'Y'),
    ('AAA3-grounds-010', 'Other', NULL, 'Y'),
    ('AAA3-grounds-012', 'Ministers of religion (ground 5)', NULL, 'Y'),
    ('AAA3-grounds-013', 'Redevelopment (ground 6)', NULL, 'Y'),
    ('AAA3-grounds-014', 'Death of tenant (ground 7)', NULL, 'Y'),
    ('AAA3-grounds-015', 'Severe anti-social behaviour or criminal behaviour (ground 7A)', NULL, 'Y'),
    ('AAA3-grounds-016', 'No right to rent (ground 7B)', NULL, 'Y'),
    ('AAA3-grounds-017', 'Ground 1: Rent arrears or breach of the tenancy', NULL, 'Y'),
    ('AAA3-grounds-018', 'Ground 2: Nuisance, annoyance, illegal or immoral use of the property', NULL, 'Y'),
    ('AAA3-grounds-019', 'Ground 2A: Domestic violence', NULL, 'Y'),
    ('AAA3-grounds-020', 'Ground 2ZA: Offence during a riot', NULL, 'Y'),
    ('AAA3-grounds-021', 'Ground 3: Deterioration in the condition of the property', NULL, 'Y'),
    ('AAA3-grounds-022', 'Ground 4: Deterioration of furniture', NULL, 'Y'),
    ('AAA3-grounds-023', 'Ground 5: Tenancy obtained by false statement', NULL, 'Y'),
    ('AAA3-grounds-024', 'Ground 6: Premium paid in connection with mutual exchange', NULL, 'Y'),
    ('AAA3-grounds-025', 'Ground 7: Unreasonable conduct in tied accommodation', NULL, 'Y'),
    ('AAA3-grounds-026', 'Ground 8: Refusal to move back to main home after works completed', NULL, 'Y'),
    ('AAA3-grounds-027', 'Ground 9: Overcrowding', NULL, 'Y'),
    ('AAA3-grounds-028', 'Ground 10: Landlord''s works', NULL, 'Y'),
    ('AAA3-grounds-029', 'Ground 10A: Property sold for redevelopment', NULL, 'Y'),
    ('AAA3-grounds-030', 'Ground 11: Charitable landlords', NULL, 'Y'),
    ('AAA3-grounds-031', 'Ground 12: Tied accommodation needed for another employee', NULL, 'Y'),
    ('AAA3-grounds-032', 'Ground 13: Adapted accommodation', NULL, 'Y'),
    ('AAA3-grounds-033', 'Ground 14: Housing special circumstances accommodation', NULL, 'Y'),
    ('AAA3-grounds-034', 'Ground 15: Special needs accommodation', NULL, 'Y'),
    ('AAA3-grounds-035', 'Ground 15A: Underoccupying after succession', NULL, 'Y'),
    ('AAA3-grounds-036', 'Absolute ground for possession for anti-social behaviour', NULL, 'Y'),
    ('AAA3-grounds-037', 'Suitable alternative accommodation (ground 9)', NULL, 'Y'),
    ('AAA3-grounds-038', 'Any rent arrears (ground 10)', NULL, 'Y'),
    ('AAA3-grounds-039', 'Persistent arrears (ground 11)', NULL, 'Y'),
    ('AAA3-grounds-040', 'Breach of tenancy (ground 12)', NULL, 'Y'),
    ('AAA3-grounds-041', 'Deterioration of property (ground 13)', NULL, 'Y'),
    ('AAA3-grounds-042', 'Anti-social behaviour (ground 14)', NULL, 'Y'),
    ('AAA3-grounds-043', 'Domestic abuse (ground 14A)', NULL, 'Y'),
    ('AAA3-grounds-044', 'Rioting (ground 14ZA)', NULL, 'Y'),
    ('AAA3-grounds-045', 'Deterioration of furniture (ground 15)', NULL, 'Y'),
    ('AAA3-grounds-046', 'False statement (ground 17)', NULL, 'Y'),
    ('AAA3-grounds-047', 'Property 16', NULL, 'Y'),
    ('AAA3-grounds-048', 'Demoted tenancy', NULL, 'Y'),
    ('AAA3-grounds-049', 'Introductory tenacy', NULL, 'Y'),
    ('AAA3-grounds-050', 'Estate management grounds (section 160)', NULL, 'Y'),
    ('AAA3-grounds-051', 'Breach of contract (section 157)', NULL, 'Y'),
    ('AAA3-grounds-052', 'Failure to give up possession on date specified in contract-holder’s notice (section 170)', NULL, 'Y'),
    ('AAA3-grounds-053', 'Landlord’s notice given in relation to periodic standard contract AKA "Non-Fault"(section 178)', NULL, 'Y'),
    ('AAA3-grounds-054', 'Contract-holder under a periodic standard contract seriously in arrears with rent (section 181)', NULL, 'Y'),
    ('AAA3-grounds-055', 'Landlord''s notice in connection with end of fixed term given (section 186). Applies to contracts under schedule 9B.', NULL, 'Y'),
    ('AAA3-grounds-056', 'Contract-holder under a fixed term standard contract seriously in arrears with rent (section 187)', NULL, 'Y'),
    ('AAA3-grounds-057', 'Failure to give up possession on date specified in contract-holder’s break clause notice (section 191)', NULL, 'Y'),
    ('AAA3-grounds-058', 'Notice given under a landlord’s break clause (section 199)', NULL, 'Y'),
    ('AAA3-grounds-059', 'Notice given in relation to end of converted fixed term standard contract (para 25B(2) of schedule 12)', NULL, 'Y'),
    ('AAA3-grounds-060', 'Contract-holder’s failure to give up possession (section 165)', NULL, 'Y')
ON CONFLICT (key) DO NOTHING;

INSERT INTO ground_subtype (key, value_en, value_cy, parent_category, parent_key, active) VALUES
    ('AAA3-sub-grounds-001', 'Rent arrears', NULL, 'GroundsType', 'AAA3-grounds-017', 'Y'),
    ('AAA3-sub-grounds-002', 'Breach of tenancy', NULL, 'GroundsType', 'AAA3-grounds-017', 'Y'),
    ('AAA3-sub-grounds-003', 'Condition 1 of section 84A of the housing act 1985', NULL, 'GroundsType', 'AAA3-grounds-036', 'Y'),
    ('AAA3-sub-grounds-004', 'Condition 2 of section 84A of the housing act 1985', NULL, 'GroundsType', 'AAA3-grounds-036', 'Y'),
    ('AAA3-sub-grounds-005', 'Condition 3 of section 84A of the housing act 1985', NULL, 'GroundsType', 'AAA3-grounds-036', 'Y'),
    ('AAA3-sub-grounds-006', 'Condition 4 of section 84A of the housing act 1985', NULL, 'GroundsType', 'AAA3-grounds-036', 'Y'),
    ('AAA3-sub-grounds-007', 'Condition 5 of section 84A of the housing act 1985', NULL, 'GroundsType', 'AAA3-grounds-036', 'Y'),
    ('AAA3-sub-grounds-008', 'Ground A: Building works', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-009', 'Ground B: Redevelopment schemes', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-010', 'Ground C: Charities', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-011', 'Ground D: Dwelling suitable for disabled people', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-012', 'Ground E: Housing associations and housing trusts – people difficult to house', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-013', 'Ground F: Groups of dwellings for people with special needs', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-014', 'Ground G: Reserve successors', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-015', 'Ground H: Joint contract-holders', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y'),
    ('AAA3-sub-grounds-016', 'Ground I: Other estate management reasons', NULL, 'GroundsType', 'AAA3-grounds-050', 'Y')
ON CONFLICT (key) DO NOTHING;

INSERT INTO claim_type (key, value_en, value_cy, lov_order, active) VALUES
    ('AAA3-PLD', 'Standard Possession Claim (Private Landlord - England)', NULL, 1, 'Y'),
    ('AAA3-WPL', 'Standard Possession Claim (Private Landlord - Wales)', NULL, 2, 'Y'),
    ('AAA3-SLD', 'Standard Possession Claim (Social Landlord - England)', NULL, 3, 'Y'),
    ('AAA3-WSL', 'Standard Possession Claim (Social Landlord - Wales)', NULL, 4, 'Y'),
    ('AAA3-MOR', 'Standard Possession Claim (Mortgage)', NULL, 5, 'Y')
ON CONFLICT (key) DO NOTHING;
