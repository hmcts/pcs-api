-- The parts of the case an issued final order finally resolves, each a record of the case: its main claim, a general
-- application, a counterclaim or an enforcement application. An order recorded as final with no rows was issued before
-- court staff said which parts. The generated columns let the database check each part exists.
CREATE TABLE order_final_part (
    order_id         UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    kind             TEXT NOT NULL CHECK (kind IN ('MAIN_CLAIM', 'GENERAL_APPLICATION', 'COUNTERCLAIM', 'ENFORCEMENT')),
    part_id          UUID NOT NULL,
    claim_id         UUID GENERATED ALWAYS AS (CASE WHEN kind = 'MAIN_CLAIM' THEN part_id END) STORED
                         REFERENCES claim(id),
    gen_app_id       UUID GENERATED ALWAYS AS (CASE WHEN kind = 'GENERAL_APPLICATION' THEN part_id END) STORED
                         REFERENCES general_application(id),
    counter_claim_id UUID GENERATED ALWAYS AS (CASE WHEN kind = 'COUNTERCLAIM' THEN part_id END) STORED
                         REFERENCES counter_claim(id),
    enf_app_id       UUID GENERATED ALWAYS AS (CASE WHEN kind = 'ENFORCEMENT' THEN part_id END) STORED
                         REFERENCES enf_application(id),
    PRIMARY KEY (order_id, kind, part_id)
);

-- One order finally resolves a part, as one order disposes of an application.
CREATE UNIQUE INDEX order_final_part_resolved_once_idx ON order_final_part(kind, part_id);
