-- Letters posted before post_notification existed. This is the statement the bulk print sweep runs after each
-- run (ClaimActivityLogRepository.listPostedPacks), so anything this misses is listed by the next sweep. For that
-- reason it gives up after a minute, and a failure is reported and passed over rather than stopping the release.
SET LOCAL statement_timeout = '60s';

DO $$
BEGIN
    INSERT INTO post_notification (activity_log_id, case_id, party_id, letter_type, send_letter_id, sent_at)
    SELECT sent.id, sent.case_id, sent.party_id, sent.details ->> 'packType',
           (sent.details ->> 'letterId')::uuid, sent.created_at
    FROM claim_activity_log sent
    WHERE sent.activity_type = 'PACK_SENT'
      AND sent.status = 'SUCCESS'
      AND sent.details ->> 'packType' IS NOT NULL
      AND sent.details ->> 'letterId' ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
      AND NOT EXISTS (SELECT 1 FROM post_notification listed WHERE listed.activity_log_id = sent.id)
    ON CONFLICT (activity_log_id) DO NOTHING;
EXCEPTION WHEN query_canceled OR OTHERS THEN
    RAISE WARNING 'post_notification backfill skipped (%), the bulk print sweep will list these letters', SQLSTATE;
END
$$;
