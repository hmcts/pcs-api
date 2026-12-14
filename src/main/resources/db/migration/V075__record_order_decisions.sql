-- An application closes when an issued order disposes of it. Close those already disposed of.
UPDATE general_application
SET state = 'GEN_APP_CLOSED'
WHERE state = 'GEN_APP_ISSUED'
  AND id IN (SELECT gen_app_id FROM order_gen_app WHERE decision = 'DISPOSED');

-- An order adjourning the claim, to a further hearing or generally, records that it did. An order that makes no order
-- on the claim still has no row.
ALTER TABLE order_claim DROP CONSTRAINT order_claim_kind_check;
ALTER TABLE order_claim ADD CONSTRAINT order_claim_kind_check
    CHECK (kind IN ('OUTRIGHT_POSSESSION', 'SUSPENDED_POSSESSION', 'STRUCK_OUT', 'DISMISSED', 'ADJOURNED_TO_HEARING',
                    'ADJOURNED_GENERALLY', 'OTHER'));

-- Whether an issued order transfers enforcement of the possession order to the High Court (County Courts Act 1984,
-- section 42), which a writ of possession needs.
ALTER TABLE orders ADD COLUMN high_court_enforcement BOOLEAN;

-- What an order says about costs is in its form, not recorded apart; costs are not a money judgment. Orders are not
-- live, so judgments that were only costs go.
ALTER TABLE orders DROP COLUMN costs;

DELETE FROM money_judgment WHERE arrears IS NULL AND other_amount IS NULL;
ALTER TABLE money_judgment DROP CONSTRAINT money_judgment_sum_check;
ALTER TABLE money_judgment DROP COLUMN costs;
ALTER TABLE money_judgment ADD CONSTRAINT money_judgment_sum_check CHECK (num_nonnulls(arrears, other_amount) > 0);
