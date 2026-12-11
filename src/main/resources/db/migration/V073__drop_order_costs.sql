-- What an order says about costs is in its form, not recorded apart; costs are not a money judgment. Orders are not
-- live, so judgments that were only costs go.
ALTER TABLE orders DROP COLUMN costs;

DELETE FROM money_judgment WHERE arrears IS NULL AND other_amount IS NULL;
ALTER TABLE money_judgment DROP CONSTRAINT money_judgment_sum_check;
ALTER TABLE money_judgment DROP COLUMN costs;
ALTER TABLE money_judgment ADD CONSTRAINT money_judgment_sum_check CHECK (num_nonnulls(arrears, other_amount) > 0);
