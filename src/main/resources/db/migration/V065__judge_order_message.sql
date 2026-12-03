-- The judge's message for court staff, sent with the order they submit for review, is also an entry in a closed
-- thread, on the step that submits it.
ALTER TABLE order_steps DROP CONSTRAINT order_steps_message_check,
    ADD CONSTRAINT order_steps_message_check
        CHECK (message_entry_id IS NULL OR state IN ('RETURNED_TO_JUDGE', 'SUBMITTED_FOR_REVIEW'));
