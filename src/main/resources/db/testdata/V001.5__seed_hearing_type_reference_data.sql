-- HDPI-8826 test scaffolding (NOT a deliverable): the real AAA3 hearing_type rows (AAA3-FPH/APP/AFP)
-- already exist from migration V038. HearingType.OTHER has no AAA3 catalogue key yet, so seed just that
-- placeholder so hearing.hearing_type_key (a FK) can be written for the "Other" case. Ticket HDPI-9562's
-- sync owns the real data.
INSERT INTO hearing_type (key, value_en, value_cy, lov_order, active) VALUES
    ('TODO-hearingType-OTHER', 'Other', 'Arall', 99, 'YES')
ON CONFLICT (key) DO NOTHING;
