-- An application closes when an issued order disposes of it. Close those already disposed of.
UPDATE general_application
SET state = 'GEN_APP_CLOSED'
WHERE state = 'GEN_APP_ISSUED'
  AND id IN (SELECT gen_app_id FROM order_gen_app WHERE decision = 'DISPOSED');

-- An issued order records what it decided about an application, where the judge's answers say: dismissed, struck out,
-- or granted by adjourning the hearing or suspending enforcement. One whose own wording alone says how it is dealt
-- with stays DISPOSED. Every decision but listing it for a hearing disposes of the application, once.
DROP INDEX order_gen_app_decided_once_idx;
ALTER TABLE order_gen_app DROP CONSTRAINT order_gen_app_decision_check;
ALTER TABLE order_gen_app ADD CONSTRAINT order_gen_app_decision_check
    CHECK (decision IN ('DISPOSED', 'DISMISSED', 'STRUCK_OUT', 'HEARING_ADJOURNED', 'ENFORCEMENT_SUSPENDED', 'LISTED'));
CREATE UNIQUE INDEX order_gen_app_decided_once_idx ON order_gen_app(gen_app_id) WHERE decision <> 'LISTED';

-- An order adjourning the claim, to a further hearing or generally, records that it did. An order that makes no order
-- on the claim still has no row.
ALTER TABLE order_claim DROP CONSTRAINT order_claim_kind_check;
ALTER TABLE order_claim ADD CONSTRAINT order_claim_kind_check
    CHECK (kind IN ('OUTRIGHT_POSSESSION', 'SUSPENDED_POSSESSION', 'STRUCK_OUT', 'DISMISSED', 'ADJOURNED_TO_HEARING',
                    'ADJOURNED_GENERALLY', 'OTHER'));

-- Whether an issued order transfers enforcement of the possession order to the High Court (County Courts Act 1984,
-- section 42), which a writ of possession needs.
ALTER TABLE orders ADD COLUMN high_court_enforcement BOOLEAN;
