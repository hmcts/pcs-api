-- With public.hearing already audited, this records who was added to or removed from a hearing's notice recipients
-- in each case event, so the Case hearings tab can show every amendment from ccd.audit_log.
CALL ccd.attach_case_event_auditing_v1('public.hearing_notice_party'::regclass);
