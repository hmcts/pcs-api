-- The parts of the case an issued order finally resolves, as court staff say when they issue it, each recorded with
-- what the order decides about that part. A general application it finally resolves is one it disposes of
-- (order_gen_app DISPOSED). A later order may resolve a part again once it is reopened, as when an order is set aside.

-- NULL for an order issued before court staff were asked.
ALTER TABLE order_claim ADD COLUMN finally_resolves BOOLEAN;

CREATE TABLE order_counter_claim (
    order_id         UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    counter_claim_id UUID NOT NULL REFERENCES counter_claim(id),
    PRIMARY KEY (order_id, counter_claim_id)
);

CREATE INDEX order_counter_claim_counter_claim_id_idx ON order_counter_claim(counter_claim_id);

CREATE TABLE order_enf_application (
    order_id   UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    enf_app_id UUID NOT NULL REFERENCES enf_application(id),
    PRIMARY KEY (order_id, enf_app_id)
);

CREATE INDEX order_enf_application_enf_app_id_idx ON order_enf_application(enf_app_id);
