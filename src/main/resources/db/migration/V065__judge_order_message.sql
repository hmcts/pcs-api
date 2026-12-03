-- The judge's message for court staff, sent with the order they submit for review, is also an entry in a closed
-- thread, on the step that submits it. Which steps carry a message is the application's to say, as it reads each by
-- its state.
ALTER TABLE order_steps DROP CONSTRAINT order_steps_message_check;
