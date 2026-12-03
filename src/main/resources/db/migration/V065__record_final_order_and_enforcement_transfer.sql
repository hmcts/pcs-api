-- NULL preserves an unrecorded answer on historical orders or a question that did not apply.
ALTER TABLE orders ADD COLUMN final_order BOOLEAN,
    ADD COLUMN enforcement_transferred BOOLEAN;
