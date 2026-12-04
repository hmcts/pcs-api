-- Court staff say, when they issue an order, whether it finally resolves any part of the case and which: its main
-- claim, a general application, a counterclaim or an enforcement application. Each answer is kept on the row linking
-- the order to that part, beside what the order decides about it. The answer is court staff's and the decision the
-- judge's, so an order may finally resolve a part it decides nothing about. A later order may resolve a part again
-- once it is reopened, as when an order is set aside.

-- Whether the order finally resolves any part. NULL for an order issued before court staff were asked.
ALTER TABLE orders ADD COLUMN final_order BOOLEAN;

-- finally_resolves is NULL where court staff were not asked. An order that makes no order on the claim has a row
-- only if it finally resolves it, with no kind. Court staff say whether enforcement transfers to the High Court only
-- for an order for outright possession.
ALTER TABLE order_claim
    ADD COLUMN finally_resolves BOOLEAN,
    ADD COLUMN enforcement_transferred BOOLEAN,
    ALTER COLUMN kind DROP NOT NULL,
    ADD CONSTRAINT order_claim_says_something_check CHECK (kind IS NOT NULL OR finally_resolves IS TRUE),
    ADD CONSTRAINT order_claim_enforcement_transferred_check
        CHECK (enforcement_transferred IS NULL OR kind IS NOT DISTINCT FROM 'OUTRIGHT_POSSESSION');

-- An order that does not deal with an application has a row only if it finally resolves it, with no decision.
ALTER TABLE order_gen_app
    ADD COLUMN finally_resolves BOOLEAN,
    ALTER COLUMN decision DROP NOT NULL,
    ADD CONSTRAINT order_gen_app_says_something_check CHECK (decision IS NOT NULL OR finally_resolves IS TRUE);

CREATE INDEX order_gen_app_gen_app_id_idx ON order_gen_app(gen_app_id);

-- Orders record nothing else about a counterclaim or an enforcement application yet, so a row says the order finally
-- resolves it.
CREATE TABLE order_counter_claim (
    order_id         UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    counter_claim_id UUID NOT NULL REFERENCES counter_claim(id),
    PRIMARY KEY (order_id, counter_claim_id)
);

CREATE INDEX order_counter_claim_counter_claim_id_idx ON order_counter_claim(counter_claim_id);

CREATE TABLE order_enf_application (
    order_id           UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    enf_application_id UUID NOT NULL REFERENCES enf_application(id),
    PRIMARY KEY (order_id, enf_application_id)
);

CREATE INDEX order_enf_application_enf_application_id_idx ON order_enf_application(enf_application_id);
