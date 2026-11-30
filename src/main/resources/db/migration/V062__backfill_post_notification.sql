-- Letters posted before post_notification existed. A PACK_SENT row without a pack type or a well-formed
-- Send Letter id is left out rather than failing the migration. Safe to run again: a row already listed is skipped.
INSERT INTO post_notification (activity_log_id, case_id, party_id, letter_type, send_letter_id, sent_at)
SELECT id, case_id, party_id, details ->> 'packType', (details ->> 'letterId')::uuid, created_at
FROM claim_activity_log
WHERE activity_type = 'PACK_SENT'
  AND status = 'SUCCESS'
  AND details ->> 'packType' IS NOT NULL
  AND details ->> 'letterId' ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
ON CONFLICT (activity_log_id) DO NOTHING;
