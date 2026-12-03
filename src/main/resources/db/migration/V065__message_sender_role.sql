-- The role each entry's sender wrote as, so closing a message can name whom its task is for. Empty for entries
-- written before it was kept, and for a judge whose roles give no rank.
ALTER TABLE case_message_entry
    ADD COLUMN sender_role TEXT CHECK (sender_role IN ('COURT_STAFF', 'DISTRICT_JUDGE', 'CIRCUIT_JUDGE',
                                                       'DEPUTY_DISTRICT_JUDGE'));
